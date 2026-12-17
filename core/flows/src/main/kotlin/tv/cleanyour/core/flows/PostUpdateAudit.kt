package tv.cleanyour.core.flows

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.model.Profile
import tv.cleanyour.core.model.Snapshot
import tv.cleanyour.core.model.TvId
import tv.cleanyour.core.ops.Denylist
import tv.cleanyour.core.ops.ShellRenderer
import tv.cleanyour.core.planner.PlanRequest
import tv.cleanyour.core.probe.TvShellRunner
import tv.cleanyour.core.spec.PackageFacts

// Post-update check + privacy audit (Mi5G feature 4, after upstream CleanYourTV check.py --fix and
// privacy.py, reimplemented in-app): one fresh read of the TV, compared with what this phone
// switched off, plus the packages that can watch or listen. The check itself changes nothing;
// switching anything off again is an explicit tap that goes through the usual plan path
// (PlanRequest.Leftovers / SwitchOff, planner + engine gates, restore point first and after).

enum class AuditChange { RE_ENABLED, REMOVED, VERSION_CHANGED, UNCHANGED, PROTECTED }

data class AuditRow(
    val pkg: PackageName,
    val name: String,
    val change: AuditChange,
    val detail: String? = null,   // e.g. "12 → 13" for a version change, or the protection reason
)

enum class PrivacyKind { ACR, MICROPHONE, CAMERA, LOCATION }

data class PrivacyRow(
    val pkg: PackageName,
    val name: String,
    val kinds: Set<PrivacyKind>,
    val enabled: Boolean,
    val granted: Set<PrivacyKind> = emptySet(),  // runtime permissions read over ADB; empty = none read/granted
    val canSwitchOff: Boolean = false,           // false for protected/launcher/Arabic-streaming packages
)

object PostUpdateAudit {
    private fun isOff(state: PackageState?) =
        state?.enabled == EnabledState.DISABLED_USER || state?.enabled == EnabledState.DISABLED

    // What a system update did to the packages this phone switched off. [before] is the newest
    // stored snapshot (may be null), [now] the fresh one. A protected package is reported as
    // PROTECTED and never offered for switching off again, even if it came back on.
    fun changes(
        expectedOff: Set<PackageName>,
        before: Snapshot?,
        now: Snapshot,
        profile: Profile?,
        nameOf: (PackageName) -> String,
    ): List<AuditRow> = expectedOff.sortedBy { it.value }.map { pkg ->
        val state = now.packages[pkg]
        val protected = Denylist.reason(pkg, now, profile)
        when {
            state == null -> AuditRow(pkg, nameOf(pkg), AuditChange.REMOVED)
            protected != null && !isOff(state) -> AuditRow(pkg, nameOf(pkg), AuditChange.PROTECTED, protected)
            !isOff(state) -> AuditRow(pkg, nameOf(pkg), AuditChange.RE_ENABLED)
            else -> {
                val was = before?.packages?.get(pkg)?.versionCode ?: 0L
                if (was > 0 && state.versionCode > 0 && was != state.versionCode)
                    AuditRow(pkg, nameOf(pkg), AuditChange.VERSION_CHANGED, "$was → ${state.versionCode}")
                else AuditRow(pkg, nameOf(pkg), AuditChange.UNCHANGED)
            }
        }
    }

    // Privacy classification from the bundled facts (name/description/category) and the package
    // name itself. Deliberately narrow: a plain tracking package is not listed unless it is
    // content recognition or can reach the microphone, camera or location.
    fun kindsOf(pkg: PackageName, facts: PackageFacts?): Set<PrivacyKind> {
        val text = listOf(pkg.value, facts?.friendlyName.orEmpty(), facts?.description.orEmpty())
            .joinToString(" ").lowercase()
        val segments = pkg.value.lowercase().split('.', '_', '-').toSet()
        val kinds = mutableSetOf<PrivacyKind>()
        if ("acr" in segments || "content recognition" in text || "recognis" in text && "what" in text ||
            "recogniz" in text && "what" in text || "enhanced viewing" in text || "inscape" in segments ||
            "anoki" in segments || "alphonso" in segments || "samba" in segments
        ) kinds += PrivacyKind.ACR
        if (facts?.category == "voice" || "microphone" in text || "voice assistant" in text ||
            "voice" in segments || "mic" in segments
        ) kinds += PrivacyKind.MICROPHONE
        if ("camera" in text || "camera" in segments) kinds += PrivacyKind.CAMERA
        if ("location" in segments && facts?.category != "system") kinds += PrivacyKind.LOCATION
        return kinds
    }

    // Granted runtime permissions from one `dumpsys package <pkg>` dump. Only the four sensitive
    // permissions are read; anything unparsable yields an empty set (shown as "not read").
    fun grantedFromDump(dump: String): Set<PrivacyKind> {
        val granted = mutableSetOf<PrivacyKind>()
        for (line in dump.lineSequence()) {
            if ("granted=true" !in line) continue
            when {
                "android.permission.RECORD_AUDIO" in line -> granted += PrivacyKind.MICROPHONE
                "android.permission.CAMERA" in line -> granted += PrivacyKind.CAMERA
                "android.permission.ACCESS_FINE_LOCATION" in line ||
                    "android.permission.ACCESS_COARSE_LOCATION" in line -> granted += PrivacyKind.LOCATION
            }
        }
        return granted
    }

    fun privacyRows(
        now: Snapshot,
        profile: Profile?,
        factsOf: (PackageName) -> PackageFacts?,
        nameOf: (PackageName) -> String,
        granted: Map<PackageName, Set<PrivacyKind>> = emptyMap(),
    ): List<PrivacyRow> = now.packages.entries.mapNotNull { (pkg, state) ->
        val kinds = kindsOf(pkg, factsOf(pkg)) + (granted[pkg] ?: emptySet())
        if (kinds.isEmpty()) return@mapNotNull null
        PrivacyRow(
            pkg = pkg, name = nameOf(pkg), kinds = kinds, enabled = !isOff(state),
            granted = granted[pkg] ?: emptySet(),
            canSwitchOff = !isOff(state) && Denylist.reason(pkg, now, profile) == null,
        )
    }.sortedWith(compareByDescending<PrivacyRow> { it.enabled }.thenBy { it.name.lowercase() })
}

sealed interface AuditState {
    data object Checking : AuditState
    data class Report(
        val changes: List<AuditRow>,
        val privacy: List<PrivacyRow>,
        val working: Boolean = false,
        val done: Boolean = false,
        val failed: Boolean = false,
    ) : AuditState {
        val reEnabled get() = changes.filter { it.change == AuditChange.RE_ENABLED }
        val hasChanges get() = changes.any { it.change != AuditChange.UNCHANGED }
    }
    data object Failed : AuditState
}

sealed interface AuditIntent {
    data object CheckAgain : AuditIntent
    data object Reapply : AuditIntent                      // switch the re-enabled ones off again
    data class SwitchOffPrivacy(val pkg: PackageName) : AuditIntent
}

class PostUpdateAuditMachine(
    private val d: ManageDeps,
    scope: CoroutineScope,
    private val tvId: TvId,
) : Machine<AuditState, AuditIntent, ManageEffect>(AuditState.Checking, scope) {

    private data class Show(val s: AuditState)

    init { scope.launch { check() } }

    override fun reduce(state: AuditState, event: Any): AuditState = when (event) {
        is Show -> event.s
        AuditIntent.CheckAgain -> AuditState.Checking
        else -> state
    }

    override fun handle(event: Any, before: AuditState, after: AuditState) {
        when (event) {
            AuditIntent.CheckAgain -> scope.launch { check() }
            AuditIntent.Reapply -> if (before is AuditState.Report && !before.working && before.reEnabled.isNotEmpty())
                scope.launch { write(before, PlanRequest.Leftovers(d.ledger.switchedOffByUs(tvId).toSet())) }
            is AuditIntent.SwitchOffPrivacy -> if (before is AuditState.Report && !before.working &&
                before.privacy.any { it.pkg == event.pkg && it.canSwitchOff }
            ) scope.launch { write(before, PlanRequest.SwitchOff(setOf(event.pkg))) }
            else -> {}
        }
    }

    private suspend fun check() {
        val tv = d.tv(tvId) ?: return send(Show(AuditState.Failed))
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
            ?: return send(Show(AuditState.Failed))
        val report = attempt {
            val before = d.snapshots.latest(tvId)
            val now = d.runner.freshSnapshot(session)
            val profile = d.profileOf(tv)
            val expected = d.ledger.switchedOffByUs(tvId).toSet()
            fun nameOf(pkg: PackageName) = d.nameOf(pkg, now.packages[pkg]?.label)
            // Permission probe only for the classified candidates, capped so a TV full of voice
            // packages cannot turn the audit into a long dump session.
            val candidates = PostUpdateAudit.privacyRows(now, profile, d.facts::lookup, ::nameOf)
            val granted = candidates.take(MAX_PERMISSION_PROBES).mapNotNull { row ->
                val r = attempt { TvShellRunner.run(session, ShellRenderer.packageDumpLine(row.pkg)) }.getOrNull()
                if (r == null || r.exit != 0) null
                else row.pkg to PostUpdateAudit.grantedFromDump(r.stdout)
            }.toMap()
            AuditState.Report(
                changes = PostUpdateAudit.changes(expected, before, now, profile, ::nameOf),
                privacy = PostUpdateAudit.privacyRows(now, profile, d.facts::lookup, ::nameOf, granted),
            )
        }.getOrNull() ?: return send(Show(AuditState.Failed))
        send(Show(report))
    }

    // Explicit user action only. A restore point is written before the plan runs (and TvWriter
    // writes the usual one after), then the report is re-read from the TV.
    private suspend fun write(report: AuditState.Report, request: PlanRequest) {
        send(Show(report.copy(working = true, done = false, failed = false)))
        val tv = d.tv(tvId)
        val session = (d.access.session(tvId) as? AccessResult.Ok)?.session
        if (tv != null && session != null) {
            attempt { d.restorePoint.write(tv, session, d.profileOf(tv)) }
        }
        when (val r = TvWriter(d).write(tvId, request, fresh = true)) {
            is WriteResult.Done -> { check(); (state.value as? AuditState.Report)?.let { send(Show(it.copy(done = true))) } }
            WriteResult.GateCancelled, WriteResult.NoTv, is WriteResult.Paused -> send(Show(report))
            else -> send(Show(report.copy(working = false, failed = true)))
        }
    }

    companion object { const val MAX_PERMISSION_PROBES = 24 }
}
