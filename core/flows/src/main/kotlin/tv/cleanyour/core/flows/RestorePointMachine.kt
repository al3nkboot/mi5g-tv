package tv.cleanyour.core.flows

import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tv.cleanyour.core.backup.SettingsDecode
import tv.cleanyour.core.backup.SettingsExport
import tv.cleanyour.core.backup.SettingsExportCodec
import tv.cleanyour.core.backup.SettingsImportError
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.Platform
import tv.cleanyour.core.model.TvId
import tv.cleanyour.core.model.WizardDraft
import tv.cleanyour.core.planner.Plan
import tv.cleanyour.core.planner.PlanRequest
import tv.cleanyour.core.planner.SwitchOffRule
import tv.cleanyour.core.spec.DecodeResult
import tv.cleanyour.core.spec.DockLayers
import tv.cleanyour.core.spec.LauncherConfigCodec
import tv.cleanyour.core.spec.LauncherConfigDoc
import tv.cleanyour.core.spec.withoutSecretKeys

// M6 Restore point (UX 4.13, F10): Undo everything with its preview, the one outlined danger button
// inside its confirmation sheet, the credential prompt, narration, and the end line; "Save a copy"
// as a SAF zip; "Before a factory reset" on Google TV.
data class UndoPreview(val plan: Plan, val thingsBack: Int, val stockName: String?, val wizardBack: Boolean, val removeLauncher: Boolean)

sealed interface RestorePhase {
    data object Idle : RestorePhase
    data object Previewing : RestorePhase
    data class Preview(val preview: UndoPreview, val confirming: Boolean) : RestorePhase
    data class Working(val kind: String, val percent: Int, val lines: List<String>) : RestorePhase   // kind: "undo" or "factory"
    data class Finished(val kind: String, val atMs: Long) : RestorePhase
    data object Failed : RestorePhase
}

// Settings export/import review: nothing is applied from the file until ConfirmImport, and the
// switch-offs shown here are only those the planner's own rule allows on the last snapshot
// (installed, not protected/launcher/Arabic-streaming); the rest are named as skipped. The
// planner and the engine check again with live facts when the plan runs.
data class SettingsImportPreview(
    val export: SettingsExport,
    val switchOff: List<PackageName>,
    val switchOffNames: List<String>,
    val skippedNames: List<String>,
    val keptNames: List<String>,
    val dockNames: List<String>,
    val launcherInstalled: Boolean,
    val refused: List<String> = emptyList(),
)

sealed interface SettingsPhase {
    data object Idle : SettingsPhase
    data class Preview(val preview: SettingsImportPreview) : SettingsPhase
    data object Working : SettingsPhase
    data object Done : SettingsPhase
    data class Rejected(val error: SettingsImportError) : SettingsPhase
    data object Failed : SettingsPhase
}

data class RestorePointState(
    val tvName: String = "",
    val baselineAtMs: Long? = null,
    val latestAtMs: Long? = null,
    val googleTv: Boolean = false,
    val phase: RestorePhase = RestorePhase.Idle,
    val exporting: Boolean = false,
    val settings: SettingsPhase = SettingsPhase.Idle,
)

sealed interface RestorePointIntent {
    data object PreviewUndo : RestorePointIntent
    data class RemoveLauncher(val remove: Boolean) : RestorePointIntent
    data object Confirm : RestorePointIntent           // opens the confirmation sheet
    data object PutEverythingBack : RestorePointIntent
    data object Cancel : RestorePointIntent
    data object SaveCopy : RestorePointIntent
    data object BeforeFactoryReset : RestorePointIntent
    data object CleanAgain : RestorePointIntent
    data object ExportSettings : RestorePointIntent
    data object ImportSettings : RestorePointIntent
    data object ConfirmImport : RestorePointIntent
    data object DismissSettings : RestorePointIntent
}

class RestorePointMachine(
    private val d: ManageDeps,
    scope: CoroutineScope,
    private val tvId: TvId,
    // M4 item 35: "one-tap full restore" opens straight on the confirmation of putting everything back.
    private val auto: Boolean = false,
) : Machine<RestorePointState, RestorePointIntent, ManageEffect>(RestorePointState(), scope) {

    private val writer = TvWriter(d)
    private var autoConfirm = false
    private data class Loaded(val name: String, val baseline: Long?, val latest: Long?, val google: Boolean)
    private data class Phase(val p: RestorePhase)
    private data class Exporting(val on: Boolean)
    private data class Settings(val p: SettingsPhase)

    init {
        scope.launch {
            load()
            if (auto) { autoConfirm = true; send(RestorePointIntent.PreviewUndo) }
        }
    }

    override fun reduce(state: RestorePointState, event: Any): RestorePointState = when (event) {
        is Loaded -> state.copy(tvName = event.name, baselineAtMs = event.baseline, latestAtMs = event.latest, googleTv = event.google)
        is Phase -> state.copy(phase = event.p)
        is Exporting -> state.copy(exporting = event.on)
        is Settings -> state.copy(settings = event.p)
        RestorePointIntent.DismissSettings -> state.copy(settings = SettingsPhase.Idle)
        RestorePointIntent.PreviewUndo -> state.copy(phase = RestorePhase.Previewing)
        RestorePointIntent.Confirm -> (state.phase as? RestorePhase.Preview)?.let { state.copy(phase = it.copy(confirming = true)) } ?: state
        RestorePointIntent.Cancel -> state.copy(phase = RestorePhase.Idle)
        else -> state
    }

    override fun handle(event: Any, before: RestorePointState, after: RestorePointState) {
        when (event) {
            RestorePointIntent.PreviewUndo -> scope.launch { preview(removeLauncher = false) }
            is RestorePointIntent.RemoveLauncher -> if (before.phase is RestorePhase.Preview) scope.launch { preview(event.remove) }
            RestorePointIntent.PutEverythingBack -> (before.phase as? RestorePhase.Preview)?.let { p -> if (p.confirming) scope.launch { undoEverything(p.preview) } }
            RestorePointIntent.SaveCopy -> if (!before.exporting) d.tv(tvId)?.let { tv ->
                val date = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(java.util.Date(d.clock.nowMs()))
                val model = tv.facts.model.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').lowercase()
                effect(ManageEffect.CreateDocument("cleanyourtv-restore-$model-$date.zip"))
            }
            RestorePointIntent.ExportSettings -> if (!before.exporting) d.tv(tvId)?.let { tv ->
                val date = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(java.util.Date(d.clock.nowMs()))
                effect(ManageEffect.CreateSettingsDocument(SettingsExportCodec.fileName(tv.facts.model, date)))
            }
            RestorePointIntent.ImportSettings -> effect(ManageEffect.PickSettingsDocument)
            RestorePointIntent.ConfirmImport -> (before.settings as? SettingsPhase.Preview)?.let { pv -> scope.launch { applySettings(pv.preview) } }
            RestorePointIntent.BeforeFactoryReset -> scope.launch { factoryReset() }
            RestorePointIntent.CleanAgain -> effect(ManageEffect.Navigate("setup/${tvId.value}"))
            else -> {}
        }
    }

    private suspend fun load() {
        val tv = d.tv(tvId) ?: return
        val profile = d.profileOf(tv)
        send(Loaded(tv.nickname, d.snapshots.baseline(tvId)?.takenAtMs, d.snapshots.latest(tvId)?.takenAtMs, profile?.platform == Platform.GOOGLE_TV))
    }

    // The inverse is computed from the journals, never from "enable everything disabled", so things
    // the owner switched off before the app stay off (ARCHITECTURE 2.4).
    private suspend fun preview(removeLauncher: Boolean) {
        val changes = d.ledger.changes(tvId)
        val plan = writer.preview(tvId, PlanRequest.UndoEverything(changes, removeLauncher)) ?: return send(Phase(RestorePhase.Failed))
        val tv = d.tv(tvId)
        val profile = tv?.let { d.profileOf(it) }
        val stock = profile?.stockLaunchers?.firstOrNull()?.pkg
        val wraith = profile?.setupWraith
        val back = plan.steps.count { it.op is Op.Enable || it.op is Op.DefaultState }
        val wizard = wraith != null && plan.steps.any { (it.op as? Op.Enable)?.pkg == wraith }
        send(Phase(RestorePhase.Preview(UndoPreview(plan, back, stock?.let { d.nameOf(it) }, wizard, removeLauncher), confirming = false)))
        if (autoConfirm) { autoConfirm = false; send(RestorePointIntent.Confirm) }
    }

    private suspend fun undoEverything(p: UndoPreview) {
        send(Phase(RestorePhase.Working("undo", 0, emptyList())))
        val r = writer.write(tvId, PlanRequest.UndoEverything(d.ledger.changes(tvId), p.removeLauncher)) { b ->
            if (b is Busy.Working) send(Phase(RestorePhase.Working("undo", b.percent, b.lines)))
        }
        when (r) {
            is WriteResult.Done -> {
                d.tv(tvId)?.let { d.tvs.upsert(it.copy(launcher = if (p.removeLauncher) null else it.launcher)) }
                send(Phase(RestorePhase.Finished("undo", d.snapshots.baseline(tvId)?.takenAtMs ?: d.clock.nowMs())))
                effect(ManageEffect.HapticDouble)
            }
            WriteResult.GateCancelled, WriteResult.NoTv, is WriteResult.Paused -> send(Phase(RestorePhase.Preview(p, confirming = false)))   // Paused: the open-run card (O2)
            else -> send(Phase(RestorePhase.Failed))
        }
        load()
    }

    private suspend fun factoryReset() {
        send(Phase(RestorePhase.Working("factory", 0, emptyList())))
        val r = writer.write(tvId, PlanRequest.BeforeFactoryReset) { b -> if (b is Busy.Working) send(Phase(RestorePhase.Working("factory", b.percent, b.lines))) }
        send(Phase(if (r is WriteResult.Done) RestorePhase.Finished("factory", d.clock.nowMs()) else if (r is WriteResult.GateCancelled || r is WriteResult.NoTv || r is WriteResult.Paused) RestorePhase.Idle else RestorePhase.Failed))
    }

    // Called by the app with the stream SAF opened for the CreateDocument effect.
    suspend fun writeBundle(sink: OutputStream): Boolean {
        val tv = d.tv(tvId) ?: return false
        send(Exporting(true))
        val ok = attempt {
            val baseline = d.snapshots.baseline(tvId) ?: d.snapshots.latest(tvId) ?: error("no restore point yet")
            d.bundleWriter.write(tv, baseline, d.ledger.changes(tvId), overlay = null, wallpaper = null, sink = sink)
        }.isSuccess
        send(Exporting(false))
        effect(ManageEffect.Snackbar(if (ok) SnackKind.EXPORT_SAVED else SnackKind.EXPORT_FAILED, "", false))
        return ok
    }

    // Called by the app with the stream SAF opened for the CreateSettingsDocument effect.
    suspend fun writeSettings(sink: OutputStream): Boolean {
        val tv = d.tv(tvId) ?: return false
        send(Exporting(true))
        val ok = attempt { sink.write(SettingsExportCodec.encode(currentSettings(tv))); sink.flush() }.isSuccess
        send(Exporting(false))
        effect(ManageEffect.Snackbar(if (ok) SnackKind.SETTINGS_EXPORTED else SnackKind.SETTINGS_EXPORT_FAILED, "", false))
        return ok
    }

    // What this TV's settings are, from what the app already keeps: the wizard's plan choices, the
    // net switch-offs this app made (journal), the dock/theme/cards choice, and the launcher
    // config last read from the TV (canonicalised; a theme's doc when no overlay was read).
    private suspend fun currentSettings(tv: tv.cleanyour.core.model.Tv): SettingsExport {
        val wizard = tv.wizard
        val home = d.homePrefs.load(tvId)
        val kept = wizard?.kept.orEmpty()
        val netOff = LinkedHashSet<PackageName>()
        for (change in d.ledger.changes(tvId)) when (val op = change.op) {
            is Op.Disable -> netOff += op.pkg
            is Op.Enable -> netOff -= op.pkg
            is Op.DefaultState -> netOff -= op.pkg
            else -> {}
        }
        val extraOff = (wizard?.extraOff.orEmpty() + netOff - kept).sortedBy { it.value }
        val dock = home?.dock?.takeIf { it.isNotEmpty() } ?: wizard?.dock.orEmpty()
        val themeId = home?.themeId ?: wizard?.themeId
        val overlay = d.snapshots.latest(tvId)?.launcherOverlay
        val overlayDoc = overlay?.let { (LauncherConfigCodec.decode(it) as? DecodeResult.Ok)?.doc }
        val theme = themeId?.let { id -> d.themes.bundled().firstOrNull { it.id == id } }
        val baseDoc = overlayDoc ?: when {
            theme != null -> DockLayers.applyTo(theme.doc, dock).copy(moduleCards = home?.cards ?: theme.doc.moduleCards)
            dock.isNotEmpty() -> DockLayers.applyTo(LauncherConfigDoc(), dock).copy(moduleCards = home?.cards)
            else -> null
        }
        // The parental choice this phone keeps rides in the export's config (RFC-PARENTAL-1), so
        // a restore brings the switches, locked apps and windows back. The PIN never does: it is
        // not in the choice, and a secret-named key read from the TV is dropped here.
        val doc = baseDoc?.let { (home?.parental?.applyTo(it) ?: it).withoutSecretKeys() }
            ?: home?.parental?.applyTo(LauncherConfigDoc())
        return SettingsExport(
            kept = kept.sortedBy { it.value }, extraOff = extraOff, dock = dock,
            themeId = themeId, cards = home?.cards ?: doc?.moduleCards,
            level = wizard?.level ?: tv.level, curtain = wizard?.curtain, launcherConfig = doc,
        )
    }

    // Called by the app with the picked file's bytes. A rejected file changes nothing; a good one
    // only opens the review sheet.
    suspend fun importSettings(bytes: ByteArray) {
        when (val r = SettingsExportCodec.decode(bytes)) {
            is SettingsDecode.Rejected -> send(Settings(SettingsPhase.Rejected(r.error)))
            is SettingsDecode.Ok -> send(Settings(SettingsPhase.Preview(review(r.export))))
        }
    }

    private suspend fun review(export: SettingsExport): SettingsImportPreview {
        val tv = d.tv(tvId)
        val profile = tv?.let { d.profileOf(it) }
        val snapshot = d.snapshots.latest(tvId)
        fun name(pkg: PackageName) = d.nameOf(pkg, snapshot?.packages?.get(pkg)?.label)
        val (off, skipped) = if (snapshot == null) export.extraOff to emptyList() else export.extraOff.partition { pkg ->
            pkg in snapshot.packages &&
                SwitchOffRule.reason(pkg, snapshot.packages[pkg], profile, snapshot, profile?.stockLaunchers.orEmpty()) == null
        }
        return SettingsImportPreview(
            export = export, switchOff = off, switchOffNames = off.map(::name), skippedNames = skipped.map(::name),
            keptNames = export.kept.map(::name), dockNames = export.dock.map(::name),
            launcherInstalled = snapshot == null || SwitchOffRule.OUR_LAUNCHER in snapshot.packages,
        )
    }

    // The reviewed import, through the existing guarded plans only: SwitchOff (the planner refuses
    // protected/launcher/Arabic-streaming packages and the engine re-checks live) and ApplyTheme.
    // Kept packages are only recorded, never switched back on. Local choices are saved last, so a
    // refused or failed plan leaves this TV's stored choices as they were.
    private suspend fun applySettings(pv: SettingsImportPreview) {
        send(Settings(SettingsPhase.Working))
        if (pv.switchOff.isNotEmpty()) {
            when (val r = writer.write(tvId, PlanRequest.SwitchOff(pv.switchOff.toSet()))) {
                is WriteResult.Done -> {}
                is WriteResult.Refused -> return send(Settings(SettingsPhase.Preview(pv.copy(refused = r.reasons))))
                WriteResult.GateCancelled, WriteResult.NoTv, is WriteResult.Paused ->
                    return send(Settings(SettingsPhase.Preview(pv)))
                else -> return send(Settings(SettingsPhase.Failed))
            }
        }
        val doc = pv.export.launcherConfig?.withoutSecretKeys()
        if (doc != null) {
            val bytes = attempt { d.encoder.encode(doc) }.getOrElse { return send(Settings(SettingsPhase.Failed)) }
            val config = d.blobs.putBytes(bytes)
            when (val r = writer.write(tvId, PlanRequest.ApplyTheme(doc, config, wallpaper = null))) {
                is WriteResult.Done -> rememberPushedLook(d, tvId, sha256Of(bytes))
                is WriteResult.Refused -> return send(Settings(SettingsPhase.Preview(pv.copy(refused = r.reasons))))
                WriteResult.GateCancelled, WriteResult.NoTv, is WriteResult.Paused ->
                    return send(Settings(SettingsPhase.Preview(pv)))
                else -> return send(Settings(SettingsPhase.Failed))
            }
        }
        saveChoices(pv.export)
        send(Settings(SettingsPhase.Done))
        effect(ManageEffect.HapticDouble)
    }

    private suspend fun saveChoices(export: SettingsExport) {
        val tv = d.tv(tvId) ?: return
        val wizard = tv.wizard ?: WizardDraft(step = 3, level = export.level ?: tv.level, kept = emptySet(),
            extraOff = emptySet(), dock = null, themeId = null, keepDebuggingOn = false, planId = null, updatedAtMs = d.clock.nowMs())
        d.tvs.upsert(tv.copy(
            level = export.level ?: tv.level,
            wizard = wizard.copy(
                level = export.level ?: wizard.level, kept = export.kept.toSet(), extraOff = export.extraOff.toSet(),
                dock = export.dock.takeIf { it.isNotEmpty() } ?: wizard.dock, themeId = export.themeId ?: wizard.themeId,
                curtain = export.curtain ?: wizard.curtain, updatedAtMs = d.clock.nowMs(),
            ),
        ))
        val dock = export.dock.takeIf { it.isNotEmpty() } ?: export.launcherConfig?.dockApps.orEmpty()
        val old = d.homePrefs.load(tvId)
        // An imported config with parental keys becomes this phone's choice for the TV; without
        // them the kept choice stands (the import changed nothing about parental control).
        val parental = ParentalChoice.fromDoc(export.launcherConfig) ?: old?.parental
        if (dock.isNotEmpty() || export.themeId != null || export.cards != null || parental != null) {
            d.homePrefs.save(tvId, HomeChoice(dock.ifEmpty { old?.dock.orEmpty() }, export.themeId ?: old?.themeId,
                export.cards ?: old?.cards, parental = parental))
        }
    }
}
