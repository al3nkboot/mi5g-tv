@file:OptIn(ExperimentalMaterial3Api::class)

package tv.cleanyour.feature.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import tv.cleanyour.ui.design.component.rejectObscuredTouches
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import tv.cleanyour.core.engine.PauseReason
import tv.cleanyour.core.flows.OverlayCorner
import tv.cleanyour.core.flows.PrayerCities
import tv.cleanyour.core.flows.PrayerMethod
import tv.cleanyour.core.flows.PrayerTvSettings
import tv.cleanyour.core.flows.PrayerAlert
import tv.cleanyour.core.flows.PrayerSound
import tv.cleanyour.core.flows.FajrSound
import tv.cleanyour.core.flows.after
import tv.cleanyour.core.flows.AppConfirm
import tv.cleanyour.core.flows.AppSettingsIntent
import tv.cleanyour.core.flows.AppSettingsState
import tv.cleanyour.core.flows.AuditChange
import tv.cleanyour.core.flows.AuditIntent
import tv.cleanyour.core.flows.AuditState
import tv.cleanyour.core.flows.LeftoversIntent
import tv.cleanyour.core.flows.LeftoversState
import tv.cleanyour.core.flows.PrivacyKind
import tv.cleanyour.core.flows.ManageIntent
import tv.cleanyour.core.flows.ManageSection
import tv.cleanyour.core.flows.ManageState
import tv.cleanyour.core.flows.Confirmations
import tv.cleanyour.core.flows.OpenWrite
import tv.cleanyour.core.flows.OpenWriteAction
import tv.cleanyour.core.flows.Reach
import tv.cleanyour.core.flows.SwitchedOffIntent
import tv.cleanyour.core.flows.SwitchedOffState
import tv.cleanyour.core.flows.TvSettingsIntent
import tv.cleanyour.core.flows.AnimationScaleStatus
import tv.cleanyour.core.flows.CastMediaStatus
import tv.cleanyour.core.flows.CastUrlStatus
import tv.cleanyour.core.flows.PowerToolStatus
import tv.cleanyour.core.flows.RemoteStatus
import tv.cleanyour.core.flows.ScreenshotStatus
import tv.cleanyour.core.flows.OpenShelf
import tv.cleanyour.core.flows.SideloadStatus
import tv.cleanyour.core.flows.SpeedBoostStatus
import tv.cleanyour.core.flows.TvAppActionKind
import tv.cleanyour.core.flows.TvAppActionStatus
import tv.cleanyour.core.flows.TvAppFilter
import tv.cleanyour.core.flows.TvAppManagerIntent
import tv.cleanyour.core.flows.TvAppManagerState
import tv.cleanyour.core.flows.TvBatchAction
import tv.cleanyour.core.flows.TvBatchPlan
import tv.cleanyour.core.flows.TvInstalledApp
import tv.cleanyour.core.flows.TvSettingsState
import tv.cleanyour.core.flows.TvToolsIntent
import tv.cleanyour.core.flows.TvToolsState
import tv.cleanyour.core.flows.shouldShowLauncherUpdateBanner
import tv.cleanyour.core.model.DebugState
import tv.cleanyour.core.model.TvAnimationScale
import tv.cleanyour.core.model.TvKeyEvent
import tv.cleanyour.ui.design.component.AppTile
import tv.cleanyour.ui.design.component.ConfirmQuestion
import tv.cleanyour.core.flows.UpdateCheck
import tv.cleanyour.core.model.Level
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.planner.PlanKind
import tv.cleanyour.core.spec.BundledSafetyTiers
import tv.cleanyour.core.spec.SafetyTier
import tv.cleanyour.ui.design.component.ActionColumn
import tv.cleanyour.ui.design.component.Banner
import tv.cleanyour.ui.design.component.BannerTone
import tv.cleanyour.ui.design.component.CheckLine
import tv.cleanyour.ui.design.component.ChoiceList
import tv.cleanyour.ui.design.component.ChoiceOption
import tv.cleanyour.ui.design.component.CytBottomSheet
import tv.cleanyour.ui.design.component.CytIconButton
import tv.cleanyour.ui.design.component.CytTextField
import tv.cleanyour.ui.design.component.CytTopBar
import tv.cleanyour.ui.design.component.DiffGroup
import tv.cleanyour.ui.design.component.DiffGroupSection
import tv.cleanyour.ui.design.component.DiffItem
import tv.cleanyour.ui.design.component.GlassChip
import tv.cleanyour.ui.design.component.Gap
import tv.cleanyour.ui.design.component.Lead
import tv.cleanyour.ui.design.component.LinkRow
import tv.cleanyour.ui.design.component.ListDivider
import tv.cleanyour.ui.design.component.ListGroup
import tv.cleanyour.ui.design.component.ListRow
import tv.cleanyour.ui.design.component.MonospaceBlock
import tv.cleanyour.ui.design.component.PrimaryButton
import tv.cleanyour.ui.design.component.ProgressBar
import tv.cleanyour.ui.design.component.ScreenScaffold
import tv.cleanyour.ui.design.component.ScreenTitle
import tv.cleanyour.ui.design.component.SecondaryButton
import tv.cleanyour.ui.design.component.SheetHeader
import tv.cleanyour.ui.design.component.SmallGlassButton
import tv.cleanyour.ui.design.component.Spinner
import tv.cleanyour.ui.design.component.StepCard
import tv.cleanyour.ui.design.component.StopCard
import tv.cleanyour.ui.design.component.SwitchRow
import tv.cleanyour.ui.design.component.TertiaryButton
import tv.cleanyour.ui.design.component.TvCard
import tv.cleanyour.ui.design.component.TvStatus
import tv.cleanyour.ui.design.component.TvStatusChip
import tv.cleanyour.ui.design.icon.CytIcons
import tv.cleanyour.ui.design.theme.CytTheme
import tv.cleanyour.ui.design.theme.Glow
import tv.cleanyour.ui.design.theme.LocalCardScale
import tv.cleanyour.core.flows.PowerFailStep
import tv.cleanyour.core.flows.QUICK_START_VIDEO_URL

// Screens M1, M1a, M4, M5, M7 and M8 (PRODUCT-SPEC 4, UX 4.3, 4.11, 4.13, 6.1), built from the
// :ui:design components (ui/design/API.md). Each sheet keeps its body in an internal *Content
// composable, so the screenshot tests can draw it on SheetSurface (a modal window is not captured).

fun shortDate(ms: Long, locale: java.util.Locale): String = SimpleDateFormat("d MMM", locale).format(Date(ms))
fun shortDateTime(ms: Long, locale: java.util.Locale): String = SimpleDateFormat("d MMM, HH:mm", locale).format(Date(ms))

// Safety tiers (v3): the tier table from :core:spec, shown in the app manager and the
// switched-off list. An UNSAFE package is locked: no freeze, disable or removal, and
// no batch tick, until the person explicitly unlocks that one package on its page.
internal fun safetyTierOf(pkg: PackageName): SafetyTier? = BundledSafetyTiers.shared.tier(pkg)
internal fun unsafeLocked(pkg: PackageName, unlocked: Set<PackageName>): Boolean =
    safetyTierOf(pkg) == SafetyTier.UNSAFE && pkg !in unlocked

@Composable
internal fun safetyTierLabel(tier: SafetyTier): String = stringResource(when (tier) {
    SafetyTier.RECOMMENDED -> R.string.tier_recommended
    SafetyTier.ADVANCED -> R.string.tier_advanced
    SafetyTier.EXPERT -> R.string.tier_expert
    SafetyTier.UNSAFE -> R.string.tier_unsafe
})

private val titleTop = Modifier.padding(top = 20.dp)

// M1 Manage: the app's home once a TV exists. Nothing is more than two taps away.
@Composable
fun ManageScreen(state: ManageState, onIntent: (ManageIntent) -> Unit, modifier: Modifier = Modifier) {
    val tv = state.current
    val locale = LocalConfiguration.current.locales[0]
    var showQuickStart by rememberSaveable { mutableStateOf(false) }
    ScreenScaffold(Glow.Tv, modifier, topBar = {
        CytTopBar(
            center = { if (tv != null) TvStatusChip(tv.name, tv.chip.toTvStatus()) },
            trailing = { CytIconButton(CytIcons.Settings, stringResource(R.string.manage_settings_cd), { onIntent(ManageIntent.AppSettings) }) },
        )
    }) {
        ScreenTitle(stringResource(R.string.manage_title), titleTop)
        // Arranged home (2026-12-22): status first, then the TV and its health, then the
        // everyday TV sections, maintenance with the heavy actions last, other TVs, and help.
        // Same rows and behaviour as before; only the order, labels and spacing changed.
        if (state.offline) {
            StopCard(
                stringResource(R.string.manage_unreachable_title), stringResource(R.string.manage_unreachable_body), Modifier.padding(top = 16.dp),
                icon = CytIcons.WifiOff,
                primaryLabel = if (state.reconnecting) null else stringResource(R.string.manage_reconnect),
                onPrimary = { onIntent(ManageIntent.Reconnect) }, primaryGuarded = false,
                busyText = if (state.reconnecting) stringResource(R.string.manage_reconnecting) else null,
            )
            if (state.reconnecting) LiveLine(stringResource(R.string.manage_reconnecting))
        }
        if (tv != null) {
            val room = tv.room
            val stateWord = stringResource(if (tv.clean) R.string.manage_state_clean else R.string.manage_state_original)
            val checked = msg(R.string.manage_checked, "date" to shortDate(tv.checkedAtMs, locale))
            TvCard(
                name = if (room != null) msg(R.string.manage_tv_title, "tv" to tv.name, "room" to room) else msg(R.string.manage_tv_title_noroom, "tv" to tv.name),
                statusLine = "$stateWord. $checked.",
                thumbnail = rememberPng(tv.thumbnail),
                thumbnailDescription = msg(R.string.manage_thumbnail_cd, "tv" to tv.name),
                modifier = Modifier.padding(top = 16.dp),
                level = stringResource(if (tv.level == Level.CUSTOM) R.string.manage_level_custom else R.string.manage_level_simple),
                onClick = { onIntent(ManageIntent.RefreshThumbnail) },
            )
            // 1.6 item 1: the health dashboard holds the single clean button (navigation into the
            // wizard, whose own "Make it clean" is the guarded action, R5-W8 O1).
            HealthDashboard(state, tv, onIntent)
            // 0.3.2 B1: an unlisted TV (no exact profile) invites the person to help add it.
            if (tv.helpAddTv) {
                Banner(stringResource(R.string.manage_help_add_tv_banner), BannerTone.INFO, Modifier.padding(top = 16.dp),
                    actionLabel = stringResource(R.string.manage_help_add_tv), onAction = { onIntent(ManageIntent.HelpAddTv) })
            }
            // M5: the TV's installed home screen is older than the bundled one, while the phone is connected.
            if (tv.online && shouldShowLauncherUpdateBanner(tv.launcherVersionCode, tv.pinnedLauncherVersionCode)) {
                Banner(stringResource(R.string.manage_launcher_update_banner), BannerTone.INFO, Modifier.padding(top = 16.dp),
                    actionLabel = stringResource(R.string.manage_launcher_update_action),
                    onAction = { onIntent(ManageIntent.UpdateHomeScreen) })
            }
            SectionLabel(stringResource(R.string.manage_section_tv))
            ListGroup {
                // 0.3.3 D2: without the new home screen there is no dock to name; the row opens the reason.
                ListRow(stringResource(R.string.manage_row_home),
                    subtitle = if (tv.ownHome) stringResource(R.string.manage_row_home_own) else tv.dockNames.joinToString(", ").ifEmpty { null },
                    onClick = { onIntent(ManageIntent.Open(ManageSection.HOME_SCREEN)) })
                ListDivider()
                ListRow(stringResource(R.string.manage_row_apps), subtitle = stringResource(R.string.manage_row_apps_sub),
                    onClick = { onIntent(ManageIntent.Open(ManageSection.TV_APPS)) })
                ListDivider()
                ListRow(stringResource(R.string.manage_row_tools), subtitle = stringResource(R.string.manage_row_tools_sub),
                    onClick = { onIntent(ManageIntent.Open(ManageSection.TV_TOOLS)) })
                // STORES-PLAN 1: the Play build has no add-ons, so no row that leads to them.
                if (state.addOns) {
                    ListDivider()
                    ListRow(stringResource(R.string.manage_row_cards), onClick = { onIntent(ManageIntent.Open(ManageSection.MODULES)) })
                }
                ListDivider()
                ListRow(stringResource(R.string.manage_row_tvsettings), onClick = { onIntent(ManageIntent.Open(ManageSection.TV_SETTINGS)) })
            }
            SectionLabel(stringResource(R.string.manage_section_maintenance))
            ListGroup {
                ListRow(msg(R.string.manage_row_switched_off, "count" to tv.switchedOff), subtitle = stringResource(R.string.manage_row_switched_off_sub),
                    onClick = { onIntent(ManageIntent.Open(ManageSection.SWITCHED_OFF)) })
                ListDivider()
                ListRow(stringResource(R.string.manage_row_leftovers), subtitle = stringResource(R.string.manage_row_leftovers_sub),
                    onClick = { onIntent(ManageIntent.Open(ManageSection.LEFTOVERS)) })
                ListDivider()
                ListRow(stringResource(R.string.manage_row_audit), subtitle = stringResource(R.string.manage_row_audit_sub),
                    onClick = { onIntent(ManageIntent.Open(ManageSection.AUDIT)) })
                ListDivider()
                ListRow(stringResource(R.string.manage_row_restore), subtitle = tv.restorePointAtMs?.let { msg(R.string.manage_row_restore_sub, "date" to shortDateTime(it, locale)) },
                    onClick = { onIntent(ManageIntent.Open(ManageSection.RESTORE_POINT)) })
                // M4 item 35: the two one-tap maintenance actions (each still shows what it will do
                // and asks) sit last in maintenance, below the everyday checks.
                ListDivider()
                ListRow(stringResource(R.string.manage_row_resetup), subtitle = stringResource(R.string.manage_row_resetup_sub),
                    onClick = { onIntent(ManageIntent.ReSetupAfterUpdate) })
                ListDivider()
                ListRow(stringResource(R.string.manage_row_fullrestore), subtitle = stringResource(R.string.manage_row_fullrestore_sub),
                    onClick = { onIntent(ManageIntent.FullRestore) })
            }
        }
        val others = state.cards.filter { it.id != tv?.id }
        SectionLabel(stringResource(R.string.manage_section_tvs))
        ListGroup {
            others.forEach { other ->
                ListRow(other.name, subtitle = other.room, onClick = { onIntent(ManageIntent.Select(other.id)) })
                ListDivider()
            }
            LinkRow(stringResource(R.string.manage_add_tv), { onIntent(ManageIntent.SetUpAnother) }, chevron = false, minHeight = 56.dp)
        }
        SectionLabel(stringResource(R.string.manage_section_help))
        ListGroup(Modifier.padding(bottom = 16.dp)) {
            ListRow(stringResource(R.string.quick_start_title), onClick = { showQuickStart = true })
        }
    }
    if (showQuickStart) CytBottomSheet({ showQuickStart = false }) { QuickStartContent() }
}

// M1a: the debugging step for a returning write; it advances on its own when the port opens
// (UX 4.3). The app lays it over whatever screen asked (TvAccess.reach).
@Composable
fun DebugStepSheet(reach: Reach, onCancel: () -> Unit) {
    val name = when (reach) {
        is Reach.NeedsDebugging -> reach.tvName
        is Reach.Connecting -> reach.tvName
        is Reach.AwaitingAllow -> reach.tvName
        is Reach.WrongNetwork -> reach.tvName
        Reach.Idle -> return
    }
    CytBottomSheet(onCancel) { DebugStepContent(name, connecting = reach is Reach.Connecting, onCancel) }
}

@Composable
internal fun ColumnScope.DebugStepContent(tvName: String, connecting: Boolean, onCancel: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) { TvStatusChip(tvName, TvStatus.WAITING) }
    StepCard(stringResource(R.string.debugstep_title), stringResource(R.string.debugstep_body), Modifier.padding(top = 16.dp))
    Body(stringResource(R.string.debugstep_note), Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp))
    LiveLine(stringResource(if (connecting) R.string.debugstep_connecting else R.string.debugstep_waiting))
    TertiaryButton(stringResource(R.string.action_cancel), onCancel, Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp), quiet = true)
}

// A Manage write that paused left its run open (R5-W8 O2): every later write on that TV would be
// refused, so the app lays this card over whatever screen asked. A setup run opens the wizard's
// resume card instead, which owns the home screen check.
@Composable
fun OpenWriteSheet(open: OpenWrite, onAction: (OpenWriteAction) -> Unit, onOpenSetup: () -> Unit, onDismiss: () -> Unit, onReport: () -> Unit = {}) {
    CytBottomSheet(onDismiss, scrollable = false) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            OpenWriteContent(open, onAction, onOpenSetup, onDismiss, onReport = onReport)
        }
    }
}

@Composable
internal fun ColumnScope.OpenWriteContent(
    open: OpenWrite, onAction: (OpenWriteAction) -> Unit, onOpenSetup: () -> Unit, onDismiss: () -> Unit,
    initiallyAsking: OpenWriteAction? = null, onReport: () -> Unit = {},
) {
    val setup = open.kind == PlanKind.SETUP
    val body = when {
        open.notTaken -> stringResource(R.string.openwrite_not_taken)
        setup -> msg(R.string.openwrite_body_setup, "tv" to open.tvName)
        open.reason == PauseReason.CONNECTION_LOST -> stringResource(R.string.openwrite_body_lost)
        else -> stringResource(R.string.openwrite_body)
    }
    val title = msg(R.string.openwrite_title, "tv" to open.tvName)
    Gap(8.dp)
    if (setup) {
        StopCard(title, body,
            primaryLabel = stringResource(R.string.openwrite_open_setup), onPrimary = onOpenSetup,
            tertiaryLabel = stringResource(R.string.openwrite_later), onTertiary = onDismiss,
            // 0.3.2 B2: a setup that would not finish is worth a report (issue #2).
            detailsLabel = stringResource(R.string.openwrite_report), onDetails = onReport,
            primaryGuarded = false)   // navigation: it only opens the wizard's resume card
    } else {
        // "Undo what we did" and "Stop here" ask first, in this same sheet; the action is sent on yes.
        var asking by rememberSaveable(open.planId.value) { mutableStateOf(initiallyAsking) }
        val pending = asking
        val question = pending?.let { Confirmations.forOpenWrite(it) }
        if (pending != null && question != null && !open.busy) {
            ConfirmQuestionFor(question, onConfirm = { asking = null; onAction(pending) }, onCancel = { asking = null })
            return
        }
        fun act(a: OpenWriteAction) { if (Confirmations.forOpenWrite(a) != null) asking = a else onAction(a) }
        StopCard(title, body,
            primaryLabel = if (open.busy) null else stringResource(R.string.openwrite_carry_on), onPrimary = { act(OpenWriteAction.CARRY_ON) },
            secondaryLabel = if (open.busy) null else stringResource(R.string.openwrite_undo), onSecondary = { act(OpenWriteAction.UNDO) },
            tertiaryLabel = if (open.busy) null else stringResource(R.string.openwrite_stop), onTertiary = { act(OpenWriteAction.STOP_HERE) },
            busyText = if (open.busy) stringResource(R.string.openwrite_busy) else null)
    }
}

// M4 Switched off: "Put back" is one op with a 5 s undo snackbar (the app shows the snackbar).
@Composable
fun SwitchedOffScreen(state: SwitchedOffState, onIntent: (SwitchedOffIntent) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(Glow.Tv, modifier, topBar = { CytTopBar(onBack = onBack) }) {
        ScreenTitle(msg(R.string.switchedoff_title, "count" to state.count), titleTop)
        if (state.loading) {
            Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) { Spinner(size = 24.dp) }
            return@ScreenScaffold
        }
        if (state.groups.isEmpty() && state.askGroups.isEmpty()) {
            Lead(stringResource(R.string.switchedoff_empty), Modifier.padding(top = 12.dp))
            Body(stringResource(R.string.switchedoff_empty_sub), Modifier.padding(top = 8.dp))
        } else {
            Lead(stringResource(R.string.switchedoff_intro), Modifier.padding(top = 12.dp))
        }
        state.groups.forEach { g ->
            SectionLabel(g.title.ifEmpty { stringResource(R.string.switchedoff_group_other) })
            ListGroup {
                g.rows.forEachIndexed { i, r ->
                    if (i > 0) ListDivider()
                    val cd = msg(R.string.switchedoff_put_back_cd, "name" to r.name)
                    val tier = safetyTierOf(r.pkg)
                    val subtitle = listOfNotNull(r.description, tier?.let { safetyTierLabel(it) }).joinToString(" · ")
                    ListRow(r.name, subtitle = subtitle, trailing = {
                        if (state.busy == r.pkg) Box(Modifier.padding(horizontal = 16.dp)) { Spinner() }
                        else TertiaryButton(stringResource(R.string.switchedoff_put_back), { onIntent(SwitchedOffIntent.PutBack(r.pkg)) },
                            Modifier.semantics { contentDescription = cd }, enabled = state.busy == null)
                    })
                }
            }
        }
        // Custom adds the ask groups with Off / Kept pills and the package names in grey (D2).
        state.askGroups.forEach { g ->
            val group = DiffGroup(g.id, g.title, g.rows.map { row ->
                val tier = safetyTierOf(row.pkg)
                val desc = listOfNotNull(row.description, tier?.let { safetyTierLabel(it) }).joinToString(" · ")
                // A locked unsafe row cannot flip off here; one already off can still come back.
                DiffItem(row.pkg.value, row.name, desc, row.pkg.value, row.off, fixed = tier == SafetyTier.UNSAFE && !row.off)
            })
            DiffGroupSection(
                group, { item -> if (state.busy == null) onIntent(SwitchedOffIntent.SetOff(PackageName(item.key), !item.off)) },
                Modifier.padding(top = 20.dp), showPackageNames = true,
            )
        }
        Gap(24.dp)
    }
}

// M5 Check for leftovers (D22).
@Composable
fun LeftoversScreen(state: LeftoversState, onIntent: (LeftoversIntent) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val bottom: (@Composable ColumnScope.() -> Unit)? = when (state) {
        is LeftoversState.Found -> ({
            ActionColumn {
                PrimaryButton(stringResource(R.string.leftovers_switch_off), { onIntent(LeftoversIntent.SwitchOff) })
                TertiaryButton(stringResource(R.string.leftovers_not_now), { onIntent(LeftoversIntent.NotNow) })
            }
        })
        LeftoversState.Failed -> ({ SecondaryButton(stringResource(R.string.leftovers_title), { onIntent(LeftoversIntent.CheckAgain) }) })
        else -> null
    }
    ScreenScaffold(Glow.Tv, modifier, topBar = { CytTopBar(onBack = onBack) }, bottomBar = bottom) {
        ScreenTitle(stringResource(R.string.leftovers_title), titleTop)
        when (state) {
            LeftoversState.Checking -> LiveLine(stringResource(R.string.leftovers_checking))
            is LeftoversState.Found -> {
                Lead(msg(R.string.leftovers_found, "count" to state.names.size), Modifier.padding(top = 12.dp))
                ListGroup(Modifier.padding(top = 20.dp)) {
                    state.names.forEachIndexed { i, name ->
                        if (i > 0) ListDivider()
                        ListRow(name)
                    }
                }
            }
            LeftoversState.Nothing -> Lead(stringResource(R.string.leftovers_none), Modifier.padding(top = 12.dp))
            is LeftoversState.Working -> {
                LiveLine(stringResource(R.string.leftovers_checking))
                ProgressBar(state.percent / 100f, Modifier.padding(top = 16.dp))
            }
            is LeftoversState.Done -> CheckLine(stringResource(R.string.leftovers_done), Modifier.padding(top = 20.dp, start = 4.dp))
            LeftoversState.Failed -> Lead(stringResource(R.string.leftovers_error), Modifier.padding(top = 12.dp))
        }
    }
}

// Post-update check + privacy audit: a report first; switching off is always an explicit tap.
@Composable
fun AuditScreen(state: AuditState, onIntent: (AuditIntent) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val report = state as? AuditState.Report
    val bottom: (@Composable ColumnScope.() -> Unit)? = when {
        state is AuditState.Failed -> ({ SecondaryButton(stringResource(R.string.audit_check_again), { onIntent(AuditIntent.CheckAgain) }) })
        report != null && report.reEnabled.isNotEmpty() && !report.working -> ({
            ActionColumn {
                PrimaryButton(stringResource(R.string.audit_reapply), { onIntent(AuditIntent.Reapply) })
                TertiaryButton(stringResource(R.string.audit_check_again), { onIntent(AuditIntent.CheckAgain) })
            }
        })
        else -> null
    }
    ScreenScaffold(Glow.Tv, modifier, topBar = { CytTopBar(onBack = onBack) }, bottomBar = bottom) {
        ScreenTitle(stringResource(R.string.audit_title), titleTop)
        when (state) {
            AuditState.Checking -> LiveLine(stringResource(R.string.audit_checking))
            AuditState.Failed -> Lead(stringResource(R.string.audit_error), Modifier.padding(top = 12.dp))
            is AuditState.Report -> {
                if (state.working) LiveLine(stringResource(R.string.audit_working))
                if (state.done) CheckLine(stringResource(R.string.audit_done), Modifier.padding(top = 16.dp, start = 4.dp))
                if (state.failed) Lead(stringResource(R.string.audit_failed), Modifier.padding(top = 12.dp))
                SectionLabel(stringResource(R.string.audit_changes_title))
                when {
                    state.changes.isEmpty() -> Lead(stringResource(R.string.audit_nothing_recorded), Modifier.padding(top = 8.dp))
                    !state.hasChanges -> Lead(stringResource(R.string.audit_no_changes), Modifier.padding(top = 8.dp))
                    else -> ListGroup(Modifier.padding(top = 8.dp)) {
                        state.changes.filter { it.change != AuditChange.UNCHANGED }.forEachIndexed { i, row ->
                            if (i > 0) ListDivider()
                            val label = stringResource(when (row.change) {
                                AuditChange.RE_ENABLED -> R.string.audit_re_enabled
                                AuditChange.REMOVED -> R.string.audit_removed
                                AuditChange.VERSION_CHANGED -> R.string.audit_version_changed
                                AuditChange.PROTECTED -> R.string.audit_protected
                                AuditChange.UNCHANGED -> R.string.audit_unchanged
                            })
                            ListRow(row.name, subtitle = listOfNotNull(label, row.detail?.takeIf { row.change == AuditChange.VERSION_CHANGED })
                                .joinToString(" · "))
                        }
                    }
                }
                if (state.reEnabled.isNotEmpty()) Body(stringResource(R.string.audit_reapply_note), Modifier.padding(top = 12.dp))
                SectionLabel(stringResource(R.string.audit_privacy_title))
                Body(stringResource(R.string.audit_privacy_note), Modifier.padding(top = 4.dp))
                if (state.privacy.isEmpty()) {
                    Lead(stringResource(R.string.audit_privacy_empty), Modifier.padding(top = 12.dp))
                } else {
                    ListGroup(Modifier.padding(top = 12.dp)) {
                        state.privacy.forEachIndexed { i, row ->
                            if (i > 0) ListDivider()
                            val kindLabels = mapOf(
                                PrivacyKind.ACR to stringResource(R.string.audit_kind_acr),
                                PrivacyKind.MICROPHONE to stringResource(R.string.audit_kind_microphone),
                                PrivacyKind.CAMERA to stringResource(R.string.audit_kind_camera),
                                PrivacyKind.LOCATION to stringResource(R.string.audit_kind_location),
                            )
                            val grantedLabel = stringResource(R.string.audit_granted)
                            val kinds = row.kinds.sorted().joinToString(" · ") { kind ->
                                if (kind in row.granted) "${kindLabels.getValue(kind)} ($grantedLabel)" else kindLabels.getValue(kind)
                            }
                            ListRow(row.name, subtitle = kinds,
                                value = stringResource(if (row.enabled) R.string.audit_on else R.string.audit_off),
                                trailing = if (row.canSwitchOff) ({ TertiaryButton(stringResource(R.string.audit_switch_off),
                                    { onIntent(AuditIntent.SwitchOffPrivacy(row.pkg)) }, enabled = !state.working) }) else null)
                        }
                    }
                }
                Gap(24.dp)
            }
        }
    }
}

// M7 TV settings (D46; "Keep debugging on" is Expert, 0.2, and absent). The level choice carries
// the one-line explanation of each level.
@Composable
fun TvSettingsScreen(state: TvSettingsState, onIntent: (TvSettingsIntent) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    var name by rememberSaveable(state.name) { mutableStateOf(state.name) }
    var room by rememberSaveable(state.room) { mutableStateOf(state.room.orEmpty()) }
    ScreenScaffold(Glow.Tv, modifier, topBar = { CytTopBar(onBack = onBack) }) {
        ScreenTitle(stringResource(R.string.tvsettings_title), titleTop)
        SectionLabel(stringResource(R.string.tvsettings_name_room))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CytTextField(name, { name = it.take(40) }, stringResource(R.string.tvsettings_name_label))
            CytTextField(room, { room = it.take(40) }, stringResource(R.string.tvsettings_room_label))
        }
        if (name != state.name || room != state.room.orEmpty()) {
            SecondaryButton(stringResource(R.string.action_done), { onIntent(TvSettingsIntent.Rename(name, room)) }, Modifier.padding(top = 12.dp), enabled = name.isNotBlank())
        }
        SectionLabel(stringResource(R.string.tvsettings_level_label))
        ChoiceList(
            listOf(
                ChoiceOption(Level.SIMPLE.name, stringResource(R.string.tvsettings_level_simple), stringResource(R.string.manage_level_simple_note), icon = null),
                ChoiceOption(Level.CUSTOM.name, stringResource(R.string.tvsettings_level_custom), stringResource(R.string.manage_level_custom_note), icon = null),
            ),
            state.level.name,
            { onIntent(TvSettingsIntent.SetLevel(Level.valueOf(it.key))) },
        )
        Body(stringResource(R.string.tvsettings_level_note), Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))
        ListGroup(Modifier.padding(top = 20.dp)) {
            ListRow(
                stringResource(R.string.tvsettings_remote_access),
                subtitle = stringResource(
                    when (state.debugging) {
                        DebugState.ON -> R.string.tvsettings_remote_access_on
                        DebugState.OFF -> R.string.tvsettings_remote_access_off
                        DebugState.UNKNOWN -> R.string.tvsettings_remote_access_unknown
                    },
                ),
                value = null,
            )
        }
        if (state.debugging == DebugState.ON || state.turningOff) {
            PrimaryButton(
                if (state.turningOff) stringResource(R.string.tvsettings_remote_access_turning_off) else stringResource(R.string.tvsettings_remote_access_turn_off),
                { onIntent(TvSettingsIntent.DebugOff) },
                Modifier.padding(top = 12.dp),
                enabled = !state.turningOff,
            )
            Body(stringResource(R.string.tvsettings_remote_access_note), Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp))
        }
        ListGroup(Modifier.padding(top = 20.dp)) {
            ListRow(stringResource(R.string.tvsettings_address), subtitle = state.lastSeenAtMs?.let { msg(R.string.tvsettings_last_seen, "date" to shortDateTime(it, locale)) },
                value = state.address)
        }
        SecondaryButton(stringResource(R.string.tvsettings_forget), { onIntent(TvSettingsIntent.AskForget) }, Modifier.padding(top = 24.dp), enabled = !state.forgetting)
        Body(stringResource(R.string.tvsettings_forget_explain), Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp, bottom = 24.dp))
    }
    if (state.confirmingForget) CytBottomSheet({ onIntent(TvSettingsIntent.CancelForget) }) { ForgetContent(state.name, onIntent) }
}

@Composable
internal fun ColumnScope.ForgetContent(tvName: String, onIntent: (TvSettingsIntent) -> Unit) {
    SheetHeader(msg(R.string.tvsettings_forget_title, "tv" to tvName))
    Body(stringResource(R.string.tvsettings_forget_explain), Modifier.padding(top = 8.dp))
    ActionColumn(Modifier.padding(top = 20.dp)) {
        PrimaryButton(stringResource(R.string.tvsettings_forget_confirm), { onIntent(TvSettingsIntent.Forget) })
        TertiaryButton(stringResource(R.string.action_cancel), { onIntent(TvSettingsIntent.CancelForget) }, quiet = true)
    }
}

// Licensing (2.6.1): one theme of the bundle's pictures with the author's own CREDITS.md beside it.
// The name is the picker's Arabic name; the text is never edited, only shown.
data class ThemeCredit(val name: String, val text: String)

// M8 App settings (D12, F2, F13). The Reset my key confirmation is FLAG_SECURE (D35, set by the app).
@Composable
fun AppSettingsScreen(
    state: AppSettingsState,
    onIntent: (AppSettingsIntent) -> Unit,
    onBack: () -> Unit,
    onOpenRelease: () -> Unit,
    modifier: Modifier = Modifier,
    onSupportPayPal: (() -> Unit)? = null,
    onOpenDeveloper: (() -> Unit)? = null,
    language: String = "ar",
    onLanguage: ((String) -> Unit)? = null,
    onUpdateNow: ((String) -> Unit)? = null,
    // 2.0.2: this device has no screen that installs an APK (many TV boxes): say so instead of silence.
    updateInstallBlocked: Boolean = false,
    // 2.6.1: the pictures each theme ships and who took them; empty in the Play build only if the
    // app did not hand any over.
    themeCredits: List<ThemeCredit> = emptyList(),
) {
    var licences by rememberSaveable { mutableStateOf(false) }
    var privacy by rememberSaveable { mutableStateOf(false) }
    var quickStart by rememberSaveable { mutableStateOf(false) }
    var credits by rememberSaveable { mutableStateOf(false) }
    ScreenScaffold(Glow.Tv, modifier, topBar = { CytTopBar(onBack = onBack) }) {
        ScreenTitle(stringResource(R.string.appsettings_title), titleTop)
        ListGroup(Modifier.padding(top = 20.dp)) {
            SwitchRow(stringResource(R.string.appsettings_large_text), state.prefs.largeTextFollowsSystem, { onIntent(AppSettingsIntent.SetLargeText(it)) },
                subtitle = stringResource(R.string.appsettings_large_text_note))
            ListDivider()
            SwitchRow(stringResource(R.string.appsettings_haptics), state.prefs.haptics, { onIntent(AppSettingsIntent.SetHaptics(it)) },
                subtitle = stringResource(R.string.appsettings_haptics_note))
        }
        SectionLabel(stringResource(R.string.card_size_title))
        ChoiceList(listOf(
            ChoiceOption("SMALL", stringResource(R.string.card_size_small), icon = null),
            ChoiceOption("MEDIUM", stringResource(R.string.card_size_medium), icon = null),
            ChoiceOption("LARGE", stringResource(R.string.card_size_large), icon = null),
        ), state.prefs.cardSize.name, { onIntent(AppSettingsIntent.SetCardSize(tv.cleanyour.core.flows.CardSize.valueOf(it.key))) })
        ListGroup(Modifier.padding(top = 12.dp)) { ListRow(stringResource(R.string.quick_start_title), onClick = { quickStart = true }) }
        // 1.6: in-app language. Arabic by default; English as an extra choice.
        if (onLanguage != null) {
            SectionLabel(stringResource(R.string.appsettings_language))
            ChoiceList(
                listOf(
                    ChoiceOption("ar", stringResource(R.string.appsettings_language_ar), icon = null),
                    ChoiceOption("en", stringResource(R.string.appsettings_language_en), icon = null),
                    ChoiceOption("system", stringResource(R.string.appsettings_language_system), icon = null),
                ),
                selectedKey = language,
                onSelect = { onLanguage(it.key) },
            )
        }
        SectionLabel(stringResource(R.string.appsettings_about))
        ListGroup {
            ListRow(msg(R.string.appsettings_version, "version" to state.version))
            ListDivider()
            ListRow(stringResource(R.string.appsettings_launcher_pin_label))
            MonospaceBlock(
                listOf(msg(R.string.appsettings_launcher_pin_line, "package" to state.launcherPkg, "version" to state.launcherVersion, "digest" to state.launcherDigest)),
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
            ListDivider()
            ListRow(stringResource(R.string.appsettings_key_label), subtitle = stringResource(when (state.keyBacking) {
                "STRONGBOX" -> R.string.appsettings_key_strongbox
                "TEE" -> R.string.appsettings_key_tee
                else -> R.string.appsettings_key_wrapped
            }))
            if (state.keyFingerprint.isNotEmpty()) MonospaceBlock(listOf(state.keyFingerprint), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
            // STORES-PLAN 1: the Play build is updated by Google Play and has no update check.
            if (state.updateCheck) {
                ListDivider()
                val update = state.update
                val help = stringResource(R.string.appsettings_update_help)
                ListRow(stringResource(R.string.appsettings_check_updates), subtitle = when (update) {
                    UpdateCheck.Checking -> stringResource(R.string.appsettings_checking)
                    is UpdateCheck.Available -> msg(R.string.appsettings_update_available, "version" to update.version)
                    UpdateCheck.Latest -> stringResource(R.string.appsettings_up_to_date) + "\n" + help
                    UpdateCheck.Failed -> stringResource(R.string.appsettings_update_error)
                    UpdateCheck.RateLimited -> stringResource(R.string.appsettings_update_rate_limited)
                    UpdateCheck.Idle -> help
                }, trailing = if (update == UpdateCheck.Checking) ({ Spinner() }) else null,
                    onClick = { if (update is UpdateCheck.Available) onOpenRelease() else onIntent(AppSettingsIntent.CheckUpdates) })
                // 2.0.1: one update item; when the check fails, the releases page is the fallback.
                if (update == UpdateCheck.Failed || update == UpdateCheck.RateLimited) {
                    ListDivider()
                    ListRow(stringResource(R.string.appsettings_open_releases),
                        subtitle = stringResource(R.string.appsettings_open_releases_note), onClick = onOpenRelease)
                }
                // M4 item 34: the new APK straight from the release; Android installs it over this one
                // only when it carries the same signature (the browser downloads it; the app holds no
                // install permission, SECURITY 4.2).
                if (update is UpdateCheck.Available && onUpdateNow != null) {
                    ListDivider()
                    ListRow(msg(R.string.appsettings_update_now, "version" to update.version),
                        subtitle = stringResource(R.string.appsettings_update_now_note), onClick = { onUpdateNow(update.version) })
                }
                if (update is UpdateCheck.Available && updateInstallBlocked) {
                    ListDivider()
                    ListRow(stringResource(R.string.appsettings_update_cannot_install),
                        subtitle = stringResource(R.string.appsettings_update_cannot_install_note), onClick = onOpenRelease)
                }
            }
        }
        ListGroup(Modifier.padding(top = 12.dp)) {
            if (onSupportPayPal != null) {
                ListRow(
                    stringResource(R.string.appsettings_support_paypal),
                    subtitle = stringResource(R.string.appsettings_support_paypal_note),
                    onClick = onSupportPayPal,
                )
                ListDivider()
            }
            if (onOpenDeveloper != null) {
                ListRow(
                    stringResource(R.string.appsettings_developer_x),
                    subtitle = "x.com/midroid5G",
                    onClick = onOpenDeveloper,
                )
                ListDivider()
            }
            ListRow(stringResource(R.string.appsettings_licences), onClick = { licences = true })
            if (themeCredits.isNotEmpty()) {
                ListDivider()
                ListRow(stringResource(R.string.appsettings_theme_credits),
                    subtitle = msg(R.string.appsettings_theme_credits_note, "count" to themeCredits.size),
                    onClick = { credits = true })
            }
            ListDivider()
            ListRow(stringResource(R.string.appsettings_privacy), onClick = { privacy = true })
            ListDivider()
            ListRow(stringResource(R.string.appsettings_report), subtitle = stringResource(R.string.appsettings_report_note),
                onClick = { onIntent(AppSettingsIntent.ReportProblem) })
        }
        ListGroup(Modifier.padding(top = 12.dp, bottom = 24.dp)) {
            ListRow(stringResource(R.string.appsettings_reset_key), subtitle = stringResource(R.string.appsettings_reset_key_note),
                onClick = { onIntent(AppSettingsIntent.Ask(AppConfirm.RESET_KEY)) })
            ListDivider()
            ListRow(stringResource(R.string.appsettings_delete_all), subtitle = stringResource(R.string.appsettings_delete_all_note),
                onClick = { onIntent(AppSettingsIntent.Ask(AppConfirm.DELETE_EVERYTHING)) })
        }
    }
    if (licences) CytBottomSheet({ licences = false }) { LicencesContent() }
    if (credits) CytBottomSheet({ credits = false }) { ThemeCreditsContent(themeCredits) }
    if (privacy) CytBottomSheet({ privacy = false }) { PrivacyContent(online = state.updateCheck || state.addOns) }
    if (quickStart) CytBottomSheet({ quickStart = false }) { QuickStartContent() }
    state.confirm?.let { what ->
        CytBottomSheet({ onIntent(AppSettingsIntent.CancelConfirm) }) { ConfirmContent(what, state.working, onIntent) }
    }
}


@Composable
internal fun QuickStartContent() {
    val context = androidx.compose.ui.platform.LocalContext.current
    SheetHeader(stringResource(R.string.quick_start_title))
    listOf(R.string.quick_start_step1, R.string.quick_start_step2, R.string.quick_start_step3, R.string.quick_start_step4, R.string.quick_start_step5).forEachIndexed { i, line ->
        Body("${i + 1}. ${stringResource(line)}", Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))
    }
    PrimaryButton(stringResource(R.string.quick_start_video), {
        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(QUICK_START_VIDEO_URL))) }   // no browser: nothing to open
    }, Modifier.padding(top = 16.dp), guardObscured = false)
}

@Composable
internal fun ColumnScope.LicencesContent() {
    SheetHeader(stringResource(R.string.appsettings_licences))
    ListGroup(Modifier.padding(top = 16.dp)) {
        listOf(
            R.string.appsettings_licence_app, R.string.appsettings_licence_launcher, R.string.appsettings_licence_tvos,
            R.string.appsettings_licence_omarchy, R.string.appsettings_licence_talkies, R.string.appsettings_licence_vibehack,
            R.string.appsettings_licence_aerial,
            R.string.appsettings_licence_adhan, R.string.appsettings_licence_streams, R.string.appsettings_licence_font,
            R.string.appsettings_licence_apache, R.string.appsettings_licence_bouncycastle, R.string.appsettings_licence_full,
        )
            .forEachIndexed { i, id ->
                if (i > 0) ListDivider()
                ListRow(stringResource(id))
            }
    }
}

// 2.6.1: the attribution each picture of the bundle needs. The text is the theme author's own
// CREDITS.md, bundled beside the pictures and shown unchanged: a licence is met by copying it, not
// by paraphrasing it. Only themes that ship pictures are listed.
@Composable
internal fun ColumnScope.ThemeCreditsContent(credits: List<ThemeCredit>) {
    SheetHeader(stringResource(R.string.appsettings_theme_credits))
    Body(stringResource(R.string.appsettings_theme_credits_intro), Modifier.padding(top = 8.dp))
    credits.forEach { credit ->
        SectionLabel(credit.name)
        MonospaceBlock(credit.text.lines(), Modifier.padding(bottom = 12.dp))
    }
}

@Composable
internal fun ColumnScope.PrivacyContent(online: Boolean = true) {
    SheetHeader(stringResource(R.string.appsettings_privacy))
    // `online`: the build checks GitHub for updates or downloads add-ons from it (STORES-PLAN 1).
    Body(stringResource(if (online) R.string.appsettings_privacy_text else R.string.appsettings_privacy_text_offline), Modifier.padding(top = 8.dp),
        color = CytTheme.colors.textPrimary)
}

@Composable
internal fun ColumnScope.ConfirmContent(what: AppConfirm, working: Boolean, onIntent: (AppSettingsIntent) -> Unit) {
    val reset = what == AppConfirm.RESET_KEY
    SheetHeader(stringResource(if (reset) R.string.appsettings_reset_key_title else R.string.appsettings_delete_all_title))
    Body(stringResource(if (reset) R.string.appsettings_reset_key_note else R.string.appsettings_delete_all_note), Modifier.padding(top = 8.dp))
    ActionColumn(Modifier.padding(top = 20.dp)) {
        PrimaryButton(stringResource(if (reset) R.string.appsettings_reset_key_confirm else R.string.appsettings_delete_all_confirm),
            { onIntent(if (reset) AppSettingsIntent.ResetKey else AppSettingsIntent.DeleteEverything) }, enabled = !working)
        TertiaryButton(stringResource(R.string.action_cancel), { onIntent(AppSettingsIntent.CancelConfirm) }, quiet = true)
    }
}

// M9 TV remote and tools (v1.1.0 / v1.3.0 / v1.5.0): Bundled cards quick launch, Speed boost, Downloader codes & SmartTube, Button Mapper, Force Landscape, TV Banner, Quick Cast, D-Pad remote, screenshot, and APK sideloader.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvToolsScreen(state: TvToolsState, onIntent: (TvToolsIntent) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier, onRemote: () -> Unit = {}) {
    val sending = state.remoteStatus is RemoteStatus.Sending
    val boosting = state.speedBoostStatus is SpeedBoostStatus.Boosting
    val applyingScale = state.animationScaleStatus is AnimationScaleStatus.Applying
    val powerWorking = state.powerToolStatus is PowerToolStatus.Working
    ScreenScaffold(Glow.Tv, modifier, topBar = { CytTopBar(onBack = onBack) }) {
        ScreenTitle(stringResource(R.string.tvtools_title), titleTop)

        when (val ps = state.powerToolStatus) {
            is PowerToolStatus.Working -> LiveLine(msg(R.string.tvtools_power_working, "name" to powerLabel(ps.label)))
            is PowerToolStatus.Done -> CheckLine(msg(R.string.tvtools_power_done, "name" to powerLabel(ps.label)), Modifier.padding(top = 8.dp, start = 4.dp))
            is PowerToolStatus.Failed -> Column {
                Body(msg(R.string.tvtools_power_failed, "name" to powerLabel(ps.label)), Modifier.padding(top = 8.dp, start = 4.dp), color = CytTheme.colors.danger)
                ps.step?.let { step ->
                    Body(stringResource(when (step) {
                        PowerFailStep.UNREACHABLE -> R.string.manage_unreachable_body
                        PowerFailStep.NO_APK -> R.string.tvtools_fail_no_apk
                        PowerFailStep.INSTALL -> R.string.tvtools_fail_install
                        PowerFailStep.LAUNCH -> R.string.tvtools_fail_launch
                    }), Modifier.padding(top = 6.dp, start = 4.dp), color = CytTheme.colors.danger)
                }
                ps.tvSaid?.let { Body(stringResource(R.string.tvtools_fail_tv_said) + " " + it, Modifier.padding(top = 4.dp, start = 4.dp)) }
            }
            PowerToolStatus.Idle -> {}
        }

        // Quick Launch Bundled Mi5G TV Cards (solves Xiaomi TV Stick / Stock Launcher)
        SectionLabel(stringResource(R.string.tvtools_cards_section))
        Body(stringResource(R.string.tvtools_cards_note), Modifier.padding(bottom = 8.dp, start = 4.dp, end = 4.dp))
        PrimaryButton(
            text = stringResource(R.string.tvtools_install_all),
            onClick = { if (!powerWorking) onIntent(TvToolsIntent.InstallAllMi5gApps) },
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
        val bundledCards = listOf(
            Triple("tv-matches", "com.midroid.mi5gtv.matches", stringResource(R.string.tvtools_card_matches)),
            Triple("prayer-weather", "com.midroid.mi5gtv.prayer", stringResource(R.string.tvtools_card_prayer)),
            Triple("adguard-dns", "com.midroid.mi5gtv.dns", stringResource(R.string.tvtools_card_dns)),
            Triple("tv-files", "com.midroid.mi5gtv.files", stringResource(R.string.tvtools_card_files)),
            Triple("tv-speedtest", "com.midroid.mi5gtv.speedtest", stringResource(R.string.tvtools_card_speed)),
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            bundledCards.forEach { (modId, pkg, label) ->
                GlassChip(
                    text = label,
                    onClick = { if (!powerWorking) onIntent(TvToolsIntent.LaunchBundledCard(modId, pkg, label)) },
                )
            }
        }

        SectionLabel(stringResource(R.string.tvtools_perf_section))
        val perf = state.performanceStats
        if (perf != null) {
            ListGroup(Modifier.padding(bottom = 12.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = msg(R.string.tvtools_ram_status, "used" to perf.ramUsedGb, "total" to perf.ramTotalGb),
                        color = CytTheme.colors.textPrimary,
                        style = CytTheme.type.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    )
                    ProgressBar(perf.ramFraction)
                    Gap(4.dp)
                    Text(
                        text = msg(R.string.tvtools_storage_status, "free" to perf.storageFreeGb, "total" to perf.storageTotalGb),
                        color = CytTheme.colors.textPrimary,
                        style = CytTheme.type.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    )
                    ProgressBar(perf.storageUsedFraction)
                }
            }
        }
        PrimaryButton(
            text = stringResource(R.string.tvtools_speed_boost_btn),
            onClick = { onIntent(TvToolsIntent.RunSpeedBoost) },
            enabled = !boosting,
            loading = boosting,
            guardObscured = false,
        )
        when (val sb = state.speedBoostStatus) {
            SpeedBoostStatus.Boosting -> LiveLine(stringResource(R.string.tvtools_speed_boosting))
            is SpeedBoostStatus.Boosted -> CheckLine(
                msg(R.string.tvtools_speed_boosted, "count" to sb.stoppedApps),
                Modifier.padding(top = 8.dp, start = 4.dp),
            )
            SpeedBoostStatus.Failed -> Body(
                stringResource(R.string.tvtools_speed_failed),
                Modifier.padding(top = 8.dp, start = 4.dp),
                color = CytTheme.colors.danger,
            )
            SpeedBoostStatus.Idle -> {}
        }

        Body(stringResource(R.string.tvtools_anim_label), Modifier.padding(top = 14.dp, bottom = 8.dp, start = 4.dp, end = 4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RemoteActionKey(
                text = stringResource(R.string.tvtools_anim_fast),
                onClick = { onIntent(TvToolsIntent.SetAnimationScale(TvAnimationScale.FAST_0_5X)) },
                modifier = Modifier.weight(1f),
                enabled = !applyingScale,
                accented = state.animationScale == TvAnimationScale.FAST_0_5X,
            )
            RemoteActionKey(
                text = stringResource(R.string.tvtools_anim_off),
                onClick = { onIntent(TvToolsIntent.SetAnimationScale(TvAnimationScale.OFF_0X)) },
                modifier = Modifier.weight(1f),
                enabled = !applyingScale,
                accented = state.animationScale == TvAnimationScale.OFF_0X,
            )
            RemoteActionKey(
                text = stringResource(R.string.tvtools_anim_default),
                onClick = { onIntent(TvToolsIntent.SetAnimationScale(TvAnimationScale.DEFAULT_1X)) },
                modifier = Modifier.weight(1f),
                enabled = !applyingScale,
                accented = state.animationScale == TvAnimationScale.DEFAULT_1X,
            )
        }
        when (state.animationScaleStatus) {
            AnimationScaleStatus.Applying -> LiveLine(stringResource(R.string.tvtools_anim_applying))
            is AnimationScaleStatus.Applied -> CheckLine(
                stringResource(R.string.tvtools_anim_applied),
                Modifier.padding(top = 8.dp, start = 4.dp),
            )
            AnimationScaleStatus.Failed -> Body(
                stringResource(R.string.tvtools_anim_failed),
                Modifier.padding(top = 8.dp, start = 4.dp),
                color = CytTheme.colors.danger,
            )
            AnimationScaleStatus.Idle -> {}
        }

        // Downloader: the person types the code or APK link that suits them; no preset list.
        // OpenInDownloader falls back to the TV browser when Downloader is not installed.
        SectionLabel(stringResource(R.string.tvtools_downloader_section))
        Body(stringResource(R.string.tvtools_downloader_note), Modifier.padding(bottom = 8.dp, start = 4.dp, end = 4.dp))
        CytTextField(
            value = state.downloaderInput,
            onValueChange = { onIntent(TvToolsIntent.UpdateDownloaderInput(it)) },
            label = stringResource(R.string.tvtools_downloader_label),
        )
        ActionColumn(Modifier.padding(top = 12.dp)) {
            PrimaryButton(
                stringResource(R.string.tvtools_downloader_open_btn),
                { onIntent(TvToolsIntent.OpenInDownloader()) },
                enabled = state.downloaderInput.isNotBlank() && !powerWorking,
            )
            SecondaryButton(
                stringResource(R.string.tvtools_downloader_install_btn),
                { onIntent(TvToolsIntent.DownloadAndInstallUrlApk(state.downloaderInput.trim(), "tv-app.apk")) },
                enabled = state.downloaderInput.isNotBlank() && !powerWorking && state.sideloadStatus !is SideloadStatus.Installing,
                guardObscured = true,
            )
        }
        Banner(stringResource(R.string.tvtools_smarttube_tip), BannerTone.INFO, Modifier.padding(top = 12.dp))
        // 2.4 M3 (backlog 17): the mini store beside the Downloader codes.
        MiniStoreSection(enabled = !powerWorking, onIntent = onIntent)

        // M7: Open Shelf, an external optional app store. Nothing downloads until Install is tapped.
        ListGroup(Modifier.padding(top = 12.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.tvtools_openshelf_label), color = CytTheme.colors.textPrimary, style = CytTheme.type.titleMedium)
                Body(stringResource(R.string.tvtools_openshelf_caption))
                Body(stringResource(R.string.tvtools_openshelf_credit))
                ActionColumn(Modifier.padding(top = 4.dp)) {
                    PrimaryButton(
                        stringResource(R.string.tvtools_openshelf_install),
                        { onIntent(TvToolsIntent.InstallOpenShelf) },
                        enabled = !powerWorking && state.sideloadStatus !is SideloadStatus.Installing && state.sideloadStatus !is SideloadStatus.Downloading,
                        guardObscured = true,
                    )
                    TertiaryButton(
                        stringResource(R.string.tvtools_openshelf_open),
                        { onIntent(TvToolsIntent.OpenOpenShelfPage) },
                        guardObscured = false,
                    )
                }
                when (val st = state.sideloadStatus) {
                    is SideloadStatus.Downloading -> if (st.fileName == OpenShelf.FILE_NAME) {
                        LiveLine(msg(R.string.tvtools_openshelf_downloading, "name" to st.fileName, "percent" to st.percent))
                        ProgressBar(st.percent / 100f, Modifier.padding(top = 8.dp))
                    }
                    is SideloadStatus.Installing -> if (st.fileName == OpenShelf.FILE_NAME) {
                        LiveLine(msg(R.string.tvtools_apk_installing, "name" to st.fileName, "percent" to st.percent))
                        ProgressBar(st.percent / 100f, Modifier.padding(top = 8.dp))
                    }
                    is SideloadStatus.Installed -> if (st.fileName == OpenShelf.FILE_NAME) {
                        CheckLine(msg(R.string.tvtools_apk_installed, "name" to st.fileName), Modifier.padding(top = 8.dp, start = 4.dp))
                    }
                    is SideloadStatus.Failed -> if (st.fileName == OpenShelf.FILE_NAME) {
                        val isAr = LocalConfiguration.current.locales[0].language == "ar"
                        val mapped = st.detail?.let { tv.cleanyour.core.flows.PmInstallErrors.format(it, isAr) }
                        val errorMsg = mapped ?: (msg(R.string.tvtools_apk_failed, "name" to st.fileName) + (st.detail?.let { "\n$it" } ?: ""))
                        Body(errorMsg, Modifier.padding(top = 8.dp, start = 4.dp), color = CytTheme.colors.danger)
                    }
                    else -> {}
                }
            }
        }

        // The mapper and screensaver actions remain available through their next home surfaces.
        ActionColumn {
            SecondaryButton(
                stringResource(R.string.tvtools_quiet_night),
                { onIntent(TvToolsIntent.ApplyQuietNightVolume) },
                enabled = !powerWorking,
            )
            SecondaryButton(
                stringResource(R.string.tvtools_hdmi_switch),
                { onIntent(TvToolsIntent.SwitchHdmiInput) },
                enabled = !powerWorking,
            )
        }

        // Items 25/26: lock Home to Mi5G, and the always-available way back.
        SectionLabel(stringResource(R.string.tvtools_home_section))
        Body(stringResource(R.string.tvtools_home_note), Modifier.padding(bottom = 8.dp, start = 4.dp, end = 4.dp))
        ActionColumn {
            PrimaryButton(
                stringResource(R.string.tvtools_keep_home),
                { onIntent(TvToolsIntent.KeepMi5gHome) },
                enabled = !powerWorking,
            )
            // 2.4: Keep Alive (Xiaomi PatchWall, Mi Box S): put Mi5G back as Home without switching anything off.
            SecondaryButton(
                stringResource(R.string.tvtools_reapply_home),
                { onIntent(TvToolsIntent.ReapplyHome) },
                enabled = !powerWorking,
            )
            // 2.4 (v1.7 item 5): the Play Store stops running in the background; it still opens and updates apps.
            SecondaryButton(
                stringResource(R.string.tvtools_play_store_bg_stop),
                { onIntent(TvToolsIntent.PlayStoreBackground(stop = true)) },
                enabled = !powerWorking,
            )
            TertiaryButton(
                stringResource(R.string.tvtools_play_store_bg_allow),
                { onIntent(TvToolsIntent.PlayStoreBackground(stop = false)) },
                enabled = !powerWorking,
            )
            SecondaryButton(
                stringResource(R.string.tvtools_stock_home),
                { onIntent(TvToolsIntent.ReturnToStockHome) },
                enabled = !powerWorking,
            )
            // Mi5G 2.0.1: arrange the launcher's Home from this phone (QR on the TV, same network only).
            SecondaryButton(
                stringResource(R.string.tvtools_arrange_home),
                { onIntent(TvToolsIntent.ArrangeHomeFromPhone) },
                enabled = !powerWorking,
            )
        }

        // M3 item 27: مواقيتي on the TV — every choice here is sent as settings.json over ADB.
        SectionLabel(stringResource(R.string.tvtools_prayer_section))
        Body(stringResource(R.string.tvtools_prayer_note), Modifier.padding(bottom = 8.dp, start = 4.dp, end = 4.dp))
        val p = state.prayer
        val set: (PrayerTvSettings) -> Unit = { onIntent(TvToolsIntent.UpdatePrayer(it)) }
        val on = stringResource(R.string.tvtools_prayer_on)
        val off = stringResource(R.string.tvtools_prayer_off)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val cities = PrayerCities.ALL
            GlassChip(text = "◀", onClick = { set(p.copy(city = cities.asReversed().after(p.city))) })
            GlassChip(text = "🏙️ " + p.city.ar + " · " + p.city.countryAr, onClick = { set(p.copy(city = cities.after(p.city))) })
            GlassChip(text = "▶", onClick = { set(p.copy(city = cities.after(p.city))) })
            GlassChip(text = stringResource(if (p.hanafi) R.string.prayer_asr_hanafi else R.string.prayer_asr_shafi), onClick = { set(p.copy(hanafi = !p.hanafi)) })
            GlassChip(text = "🧭 " + p.method.ar, onClick = { set(p.copy(method = PrayerMethod.entries.after(p.method))) })
            GlassChip(
                text = stringResource(R.string.tvtools_prayer_forced) + ": " + if (p.forcedAdhan) on else off,
                onClick = { set(p.copy(forcedAdhan = !p.forcedAdhan)) },
            )
            GlassChip(
                text = msg(R.string.tvtools_prayer_volume, "percent" to p.forcedVolume),
                onClick = { set(p.copy(forcedVolume = PrayerTvSettings.VOLUMES.after(p.forcedVolume))) },
            )
            GlassChip(
                text = msg(R.string.tvtools_prayer_pre, "minutes" to p.preMinutes),
                onClick = { set(p.copy(preMinutes = PrayerTvSettings.PRE_MINUTES.after(p.preMinutes))) },
            )
            GlassChip(
                text = stringResource(R.string.tvtools_prayer_overlay) + ": " + if (p.overlay) on else off,
                onClick = { set(p.copy(overlay = !p.overlay)) },
            )
            if (p.overlay) {
                GlassChip(text = "📍 " + p.corner.ar, onClick = { set(p.copy(corner = OverlayCorner.entries.after(p.corner))) })
                GlassChip(
                    text = msg(R.string.tvtools_prayer_size, "percent" to p.overlaySize),
                    onClick = { set(p.copy(overlaySize = PrayerTvSettings.SIZES.after(p.overlaySize))) },
                )
                GlassChip(
                    text = msg(R.string.tvtools_prayer_opacity, "percent" to p.overlayOpacity),
                    onClick = { set(p.copy(overlayOpacity = PrayerTvSettings.OPACITIES.after(p.overlayOpacity))) },
                )
            }
            GlassChip(
                text = stringResource(R.string.tvtools_prayer_kahf) + ": " + if (p.kahf) on else off,
                onClick = { set(p.copy(kahf = !p.kahf)) },
            )
            // 2.4 M5: Keep Alive for the prayer module (re-arms itself; Mi5G Home wakes it too).
            GlassChip(
                text = stringResource(R.string.tvtools_prayer_keep_alive) + ": " + if (p.keepAlive) on else off,
                onClick = { set(p.copy(keepAlive = !p.keepAlive)) },
            )
        }
        // 2.4 M5: per prayer, what happens at its time and a minute offset; then the adhan recordings.
        Body(stringResource(R.string.tvtools_prayer_each_note), Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp, end = 4.dp))
        val prayerNames = listOf(
            R.string.tvtools_prayer_name_fajr, R.string.tvtools_prayer_name_sunrise, R.string.tvtools_prayer_name_dhuhr,
            R.string.tvtools_prayer_name_asr, R.string.tvtools_prayer_name_maghrib, R.string.tvtools_prayer_name_isha,
        )
        for (i in 0 until PrayerTvSettings.PRAYERS) {
            val alert = p.alertAt(i)
            val offset = p.offsetAt(i)
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassChip(
                    text = stringResource(prayerNames[i]) + ": " + stringResource(
                        when (alert) {
                            PrayerAlert.OFF -> R.string.tvtools_prayer_alert_off
                            PrayerAlert.BANNER -> R.string.tvtools_prayer_alert_banner
                            PrayerAlert.ADHAN -> R.string.tvtools_prayer_alert_adhan
                        },
                    ),
                    onClick = { set(p.withNextAlert(i)) },
                )
                GlassChip(
                    text = msg(R.string.tvtools_prayer_offset, "offset" to (if (offset > 0) "+$offset" else offset.toString())),
                    onClick = { set(p.withNextOffset(i)) },
                )
            }
        }
        Body(stringResource(R.string.tvtools_prayer_sound_note), Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp, end = 4.dp))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val adhanFile = state.prayerAdhanFile
            GlassChip(
                text = msg(R.string.tvtools_prayer_sound, "name" to if (p.adhanSound == PrayerSound.CUSTOM)
                    (adhanFile?.fileName ?: stringResource(R.string.tvtools_prayer_sound_on_tv)) else stringResource(R.string.tvtools_prayer_sound_default)),
                onClick = { onIntent(TvToolsIntent.PickPrayerSound(fajr = false)) },
            )
            if (p.adhanSound == PrayerSound.CUSTOM) {
                GlassChip(text = stringResource(R.string.tvtools_prayer_sound_use_default), onClick = { onIntent(TvToolsIntent.ClearPrayerSound(fajr = false)) })
            }
            val fajrFile = state.prayerFajrFile
            GlassChip(
                text = msg(R.string.tvtools_prayer_fajr_sound, "name" to when (p.fajrSound) {
                    FajrSound.SAME -> stringResource(R.string.tvtools_prayer_fajr_same)
                    FajrSound.DEFAULT -> stringResource(R.string.tvtools_prayer_sound_default)
                    FajrSound.CUSTOM -> fajrFile?.fileName ?: stringResource(R.string.tvtools_prayer_sound_on_tv)
                }),
                onClick = {
                    // Same → built-in → pick a file; a picked file goes back to "same".
                    when (p.fajrSound) {
                        FajrSound.SAME -> set(p.copy(fajrSound = FajrSound.DEFAULT))
                        FajrSound.DEFAULT -> onIntent(TvToolsIntent.PickPrayerSound(fajr = true))
                        FajrSound.CUSTOM -> onIntent(TvToolsIntent.ClearPrayerSound(fajr = true))
                    }
                },
            )
        }
        ActionColumn {
            PrimaryButton(
                stringResource(R.string.tvtools_prayer_send),
                { onIntent(TvToolsIntent.SendPrayerSettings) },
                enabled = !powerWorking,
            )
        }

        // 3) Instant TV Notification / Toast Banner
        SectionLabel(stringResource(R.string.tvtools_banner_section))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CytTextField(
                value = state.tvBannerInput,
                onValueChange = { onIntent(TvToolsIntent.UpdateTvBannerInput(it)) },
                label = stringResource(R.string.tvtools_banner_label),
                modifier = Modifier.weight(1f),
            )
            SmallGlassButton(
                stringResource(R.string.tvtools_banner_send),
                { onIntent(TvToolsIntent.SendTvBanner()) },
                enabled = state.tvBannerInput.isNotBlank() && !powerWorking,
            )
        }
        val bannerPresets = listOf(
            "🕌 تنبيه وقت الصلاة" to "تنبيه وقت الصلاة",
            "🍽️ Dinner is Ready" to "Dinner is ready",
            "🔉 Lower TV Volume" to "Please lower the TV volume",
        )
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            bannerPresets.forEach { (chipLabel, msgVal) ->
                GlassChip(
                    text = chipLabel,
                    onClick = { if (!powerWorking) onIntent(TvToolsIntent.SendTvBanner(msgVal)) },
                )
            }
        }

        // 2.4 M3 (backlog 32): a live message or drawing on the TV.
        LiveBoardSection(enabled = !powerWorking, onIntent = onIntent)

        SectionLabel(stringResource(R.string.tvtools_cast_section))
        Body(stringResource(R.string.tvtools_cast_url_note), Modifier.padding(bottom = 8.dp, start = 4.dp, end = 4.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CytTextField(
                value = state.castUrlInput,
                onValueChange = { onIntent(TvToolsIntent.UpdateCastUrl(it)) },
                label = stringResource(R.string.tvtools_cast_url_label),
                modifier = Modifier.weight(1f),
            )
            SmallGlassButton(
                stringResource(R.string.tvtools_cast_url_open),
                { onIntent(TvToolsIntent.OpenUrlOnTv) },
                enabled = state.castUrlInput.isNotBlank() && state.castUrlStatus !is CastUrlStatus.Opening,
            )
        }
        when (state.castUrlStatus) {
            CastUrlStatus.Opening -> LiveLine(stringResource(R.string.tvtools_cast_url_opening))
            is CastUrlStatus.Opened -> CheckLine(
                stringResource(R.string.tvtools_cast_url_opened),
                Modifier.padding(top = 8.dp, start = 4.dp),
            )
            CastUrlStatus.InvalidUrl -> Body(
                stringResource(R.string.tvtools_cast_url_invalid),
                Modifier.padding(top = 8.dp, start = 4.dp),
                color = CytTheme.colors.danger,
            )
            CastUrlStatus.Failed -> Body(
                stringResource(R.string.tvtools_cast_url_failed),
                Modifier.padding(top = 8.dp, start = 4.dp),
                color = CytTheme.colors.danger,
            )
            CastUrlStatus.Idle -> {}
        }

        Body(stringResource(R.string.tvtools_cast_media_title), Modifier.padding(top = 14.dp, bottom = 8.dp, start = 4.dp, end = 4.dp))
        SecondaryButton(
            stringResource(R.string.tvtools_cast_media_pick),
            { onIntent(TvToolsIntent.PickCastMedia) },
            enabled = state.castMediaStatus !is CastMediaStatus.Casting,
            guardObscured = true,
        )
        when (val cm = state.castMediaStatus) {
            is CastMediaStatus.Casting -> {
                LiveLine(msg(R.string.tvtools_cast_media_casting, "name" to cm.fileName, "percent" to cm.percent))
                ProgressBar(cm.percent / 100f, Modifier.padding(top = 12.dp))
            }
            is CastMediaStatus.CastDone -> CheckLine(
                msg(R.string.tvtools_cast_media_done, "name" to cm.fileName),
                Modifier.padding(top = 8.dp, start = 4.dp),
            )
            is CastMediaStatus.Failed -> Body(
                msg(R.string.tvtools_cast_media_failed, "name" to cm.fileName),
                Modifier.padding(top = 8.dp, start = 4.dp),
                color = CytTheme.colors.danger,
            )
            CastMediaStatus.Idle -> {}
        }

        SectionLabel(stringResource(R.string.tvtools_remote_section))
        SecondaryButton(stringResource(R.string.remote_title), onRemote, Modifier.fillMaxWidth().padding(bottom = 8.dp))
        val upLabel = stringResource(R.string.tvtools_dpad_up)
        val downLabel = stringResource(R.string.tvtools_dpad_down)
        val leftLabel = stringResource(R.string.tvtools_dpad_left)
        val rightLabel = stringResource(R.string.tvtools_dpad_right)
        val okLabel = stringResource(R.string.tvtools_dpad_ok)
        val chassisShape = RoundedCornerShape(32.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(chassisShape)
                .background(CytTheme.colors.surface1)
                .border(1.dp, CytTheme.colors.outline, chassisShape)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Circular D-Pad ring: physical directions stay fixed in LTR (Left on left, Right on right).
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(
                    Modifier
                        .size(204.dp)
                        .clip(CircleShape)
                        .background(CytTheme.colors.surface2)
                        .border(1.5.dp, CytTheme.colors.outline, CircleShape),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(140.dp)
                            .border(1.dp, CytTheme.colors.outline.copy(alpha = 0.45f), CircleShape),
                    )
                    DpadSegmentButton(
                        symbol = "▲",
                        label = upLabel,
                        onClick = { onIntent(TvToolsIntent.PressKey(TvKeyEvent.DPAD_UP)) },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
                        enabled = !sending,
                    )
                    DpadSegmentButton(
                        symbol = "▼",
                        label = downLabel,
                        onClick = { onIntent(TvToolsIntent.PressKey(TvKeyEvent.DPAD_DOWN)) },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                        enabled = !sending,
                    )
                    DpadSegmentButton(
                        symbol = "◀",
                        label = leftLabel,
                        onClick = { onIntent(TvToolsIntent.PressKey(TvKeyEvent.DPAD_LEFT)) },
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp),
                        enabled = !sending,
                    )
                    DpadSegmentButton(
                        symbol = "▶",
                        label = rightLabel,
                        onClick = { onIntent(TvToolsIntent.PressKey(TvKeyEvent.DPAD_RIGHT)) },
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
                        enabled = !sending,
                    )
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(CytTheme.colors.accent.copy(alpha = 0.22f))
                            .border(1.5.dp, CytTheme.colors.accent, CircleShape)
                            .clickable(enabled = !sending, role = Role.Button) {
                                onIntent(TvToolsIntent.PressKey(TvKeyEvent.DPAD_CENTER))
                            }
                            .rejectObscuredTouches(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = okLabel,
                            color = if (!sending) CytTheme.colors.textPrimary else CytTheme.colors.textTertiary,
                            style = CytTheme.type.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }
                }
            }

            // Row 1: Back, Home (accented center button), Menu
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RemoteActionKey(
                    text = stringResource(R.string.tvtools_btn_back),
                    onClick = { onIntent(TvToolsIntent.PressKey(TvKeyEvent.BACK)) },
                    modifier = Modifier.weight(1f),
                    enabled = !sending,
                )
                RemoteActionKey(
                    text = stringResource(R.string.tvtools_btn_home),
                    onClick = { onIntent(TvToolsIntent.PressKey(TvKeyEvent.HOME)) },
                    modifier = Modifier.weight(1f),
                    enabled = !sending,
                    accented = true,
                )
                RemoteActionKey(
                    text = stringResource(R.string.tvtools_btn_menu),
                    onClick = { onIntent(TvToolsIntent.PressKey(TvKeyEvent.MENU)) },
                    modifier = Modifier.weight(1f),
                    enabled = !sending,
                )
            }

            // Row 2: Settings, Play/Pause, Mute
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RemoteActionKey(
                    text = stringResource(R.string.tvtools_btn_settings),
                    onClick = { onIntent(TvToolsIntent.OpenTvSettings) },
                    modifier = Modifier.weight(1f),
                    enabled = !sending,
                )
                RemoteActionKey(
                    text = stringResource(R.string.tvtools_btn_play_pause),
                    onClick = { onIntent(TvToolsIntent.PressKey(TvKeyEvent.PLAY_PAUSE)) },
                    modifier = Modifier.weight(1f),
                    enabled = !sending,
                )
                RemoteActionKey(
                    text = stringResource(R.string.tvtools_btn_mute),
                    onClick = { onIntent(TvToolsIntent.PressKey(TvKeyEvent.VOLUME_MUTE)) },
                    modifier = Modifier.weight(1f),
                    enabled = !sending,
                )
            }

            // Row 3: Unified equal-height Volume Rocker Pill (never wraps onto 2 lines)
            val rockerShape = RoundedCornerShape(999.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(rockerShape)
                    .background(CytTheme.colors.surface2)
                    .border(1.dp, CytTheme.colors.outline, rockerShape),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(enabled = !sending, role = Role.Button) {
                            onIntent(TvToolsIntent.PressKey(TvKeyEvent.VOLUME_UP))
                        }
                        .rejectObscuredTouches()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.tvtools_btn_vol_up),
                        color = if (!sending) CytTheme.colors.textPrimary else CytTheme.colors.textTertiary,
                        style = CytTheme.type.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.width(1.dp).height(24.dp).background(CytTheme.colors.outline))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(enabled = !sending, role = Role.Button) {
                            onIntent(TvToolsIntent.PressKey(TvKeyEvent.VOLUME_DOWN))
                        }
                        .rejectObscuredTouches()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.tvtools_btn_vol_down),
                        color = if (!sending) CytTheme.colors.textPrimary else CytTheme.colors.textTertiary,
                        style = CytTheme.type.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        when (state.remoteStatus) {
            RemoteStatus.Sending -> LiveLine(stringResource(R.string.tvtools_remote_sending))
            RemoteStatus.Sent -> CheckLine(stringResource(R.string.tvtools_remote_sent), Modifier.padding(top = 8.dp, start = 4.dp))
            RemoteStatus.Failed -> Body(stringResource(R.string.tvtools_remote_failed), Modifier.padding(top = 8.dp, start = 4.dp), color = CytTheme.colors.danger)
            RemoteStatus.Idle -> {}
        }

        SectionLabel(stringResource(R.string.tvtools_text_section))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CytTextField(
                value = state.textInput,
                onValueChange = { onIntent(TvToolsIntent.UpdateText(it)) },
                label = stringResource(R.string.tvtools_text_label),
                modifier = Modifier.weight(1f),
            )
            SmallGlassButton(
                stringResource(R.string.tvtools_text_send),
                { onIntent(TvToolsIntent.SendText) },
                enabled = state.textInput.isNotBlank() && !sending,
            )
        }

        SectionLabel(stringResource(R.string.tvtools_screenshot_section))
        Body(stringResource(R.string.tvtools_screenshot_note), Modifier.padding(bottom = 8.dp, start = 4.dp, end = 4.dp))
        SecondaryButton(
            stringResource(R.string.tvtools_screenshot_take),
            { onIntent(TvToolsIntent.TakeScreenshot) },
            enabled = state.screenshotStatus !is ScreenshotStatus.Capturing,
            guardObscured = true,
        )
        when (state.screenshotStatus) {
            ScreenshotStatus.Capturing -> LiveLine(stringResource(R.string.tvtools_screenshot_capturing))
            is ScreenshotStatus.Captured -> {
                CheckLine(stringResource(R.string.tvtools_screenshot_captured), Modifier.padding(top = 8.dp, start = 4.dp))
                TertiaryButton(stringResource(R.string.tvtools_screenshot_share), { onIntent(TvToolsIntent.ShareScreenshot) }, Modifier.padding(top = 4.dp))
            }
            ScreenshotStatus.Failed -> Body(stringResource(R.string.tvtools_screenshot_failed), Modifier.padding(top = 8.dp, start = 4.dp), color = CytTheme.colors.danger)
            ScreenshotStatus.Idle -> {}
        }

        SectionLabel(stringResource(R.string.tvtools_apk_section))
        Body(stringResource(R.string.tvtools_apk_note), Modifier.padding(bottom = 8.dp, start = 4.dp, end = 4.dp))
        when (val s = state.sideloadStatus) {
            SideloadStatus.Idle -> {
                SecondaryButton(stringResource(R.string.tvtools_apk_pick), { onIntent(TvToolsIntent.PickApk) })
            }
            is SideloadStatus.Downloading -> {
                LiveLine(msg(R.string.tvtools_openshelf_downloading, "name" to s.fileName, "percent" to s.percent))
                ProgressBar(s.percent / 100f, Modifier.padding(top = 12.dp))
            }
            is SideloadStatus.Ready -> {
                val mb = ((s.sizeBytes + 1024L * 1024L - 1L) / (1024L * 1024L)).coerceAtLeast(1L)
                ListGroup {
                    ListRow(msg(R.string.tvtools_apk_selected, "name" to s.fileName, "size" to mb))
                }
                ActionColumn(Modifier.padding(top = 12.dp)) {
                    PrimaryButton(stringResource(R.string.tvtools_apk_install), { onIntent(TvToolsIntent.InstallApk) })
                    TertiaryButton(stringResource(R.string.tvtools_apk_change), { onIntent(TvToolsIntent.ClearApk) })
                }
            }
            is SideloadStatus.Installing -> {
                LiveLine(msg(R.string.tvtools_apk_installing, "name" to s.fileName, "percent" to s.percent))
                ProgressBar(s.percent / 100f, Modifier.padding(top = 12.dp))
            }
            is SideloadStatus.Installed -> {
                CheckLine(msg(R.string.tvtools_apk_installed, "name" to s.fileName), Modifier.padding(top = 8.dp, start = 4.dp))
                SecondaryButton(stringResource(R.string.tvtools_apk_pick), { onIntent(TvToolsIntent.PickApk) }, Modifier.padding(top = 12.dp))
            }
            is SideloadStatus.Failed -> {
                val isAr = LocalConfiguration.current.locales[0].language == "ar"
                val mapped = s.detail?.let { tv.cleanyour.core.flows.PmInstallErrors.format(it, isAr) }
                val errorMsg = mapped ?: (msg(R.string.tvtools_apk_failed, "name" to s.fileName) + (s.detail?.let { "\n$it" } ?: ""))
                Body(errorMsg, Modifier.padding(top = 8.dp, start = 4.dp), color = CytTheme.colors.danger)
                SecondaryButton(stringResource(R.string.tvtools_apk_pick), { onIntent(TvToolsIntent.PickApk) }, Modifier.padding(top = 12.dp))
            }
        }
        Gap(48.dp)
    }
}

@Composable
private fun DpadSegmentButton(
    symbol: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(
        modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .rejectObscuredTouches()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = symbol,
            color = if (enabled) CytTheme.colors.accent else CytTheme.colors.textTertiary,
            style = CytTheme.type.bodySmall,
            maxLines = 1,
        )
        Text(
            text = label,
            color = if (enabled) CytTheme.colors.textPrimary else CytTheme.colors.textTertiary,
            style = CytTheme.type.bodySmall,
            maxLines = 1,
        )
    }
}

@Composable
private fun RemoteActionKey(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accented: Boolean = false,
) {
    val shape = RoundedCornerShape(999.dp)
    val bg = if (accented) CytTheme.colors.accent.copy(alpha = 0.14f) else CytTheme.colors.surface2
    val border = if (accented) CytTheme.colors.accent.copy(alpha = 0.6f) else CytTheme.colors.outline
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .rejectObscuredTouches()
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) CytTheme.colors.textPrimary else CytTheme.colors.textTertiary,
            style = CytTheme.type.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}


// M10 Full TV App Manager and APK backup puller (v1.3.0 / v1.5.0: System bloatware toggle + 7 full actions).
@Composable
fun TvAppManagerScreen(
    state: TvAppManagerState,
    onIntent: (TvAppManagerIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardScale = LocalCardScale.current
    ScreenScaffold(Glow.Tv, modifier, topBar = { CytTopBar(onBack = onBack) }) {
        ScreenTitle(stringResource(R.string.tvapps_title), titleTop)

        CytTextField(
            value = state.searchQuery,
            onValueChange = { onIntent(TvAppManagerIntent.UpdateSearch(it)) },
            label = stringResource(R.string.tvapps_search_label),
            modifier = Modifier.padding(top = 14.dp),
        )

        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1.6 item 8: «تطبيقاتي» and «المصنع» are two lists.
            RemoteActionKey(
                text = stringResource(R.string.v16_mine),
                onClick = { onIntent(TvAppManagerIntent.SetFilter(TvAppFilter.USER)) },
                modifier = Modifier.weight(1f),
                accented = state.filter == TvAppFilter.USER,
            )
            RemoteActionKey(
                text = stringResource(R.string.v16_factory),
                onClick = { onIntent(TvAppManagerIntent.SetFilter(TvAppFilter.SYSTEM)) },
                modifier = Modifier.weight(1f),
                accented = state.filter == TvAppFilter.SYSTEM,
            )
            if (state.suggested.isNotEmpty()) RemoteActionKey(
                text = stringResource(R.string.tvapps_suggested),
                onClick = { onIntent(TvAppManagerIntent.SetFilter(TvAppFilter.SUGGESTED)) },
                modifier = Modifier.weight(1f),
                accented = state.filter == TvAppFilter.SUGGESTED,
            )
            RemoteActionKey(
                text = stringResource(R.string.tvapps_refresh),
                onClick = { onIntent(TvAppManagerIntent.Refresh) },
                modifier = Modifier.weight(1f),
                enabled = !state.loading,
            )
        }

        // M4 item 33: the profile the TV's model picked, and what it suggests switching off.
        state.profileName?.let { name ->
            Body(msg(R.string.tvapps_profile_detected, "device" to name, "count" to state.suggested.size), Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp),
                color = CytTheme.colors.textPrimary)
        }
        Body(stringResource(when (state.filter) {
            TvAppFilter.USER -> R.string.v16_mine_hint
            TvAppFilter.SYSTEM -> R.string.v16_factory_hint
            TvAppFilter.SUGGESTED -> R.string.tvapps_suggested_hint
        }), Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))

        // Batch multi-select: tick several apps, one confirmed action for all of them.
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RemoteActionKey(
                text = stringResource(if (state.selectionMode) R.string.tvapps_batch_done_selecting else R.string.tvapps_batch_select),
                onClick = { onIntent(TvAppManagerIntent.SetSelectionMode(!state.selectionMode)) },
                modifier = Modifier.weight(1f),
                enabled = !state.batchBusy,
                accented = state.selectionMode,
            )
            if (state.selectionMode) {
                RemoteActionKey(
                    text = stringResource(R.string.tvapps_batch_select_all),
                    onClick = { onIntent(TvAppManagerIntent.SelectAllVisible) },
                    modifier = Modifier.weight(1f),
                    enabled = !state.batchBusy,
                )
                RemoteActionKey(
                    text = stringResource(R.string.tvapps_batch_clear),
                    onClick = { onIntent(TvAppManagerIntent.ClearChecked) },
                    modifier = Modifier.weight(1f),
                    enabled = !state.batchBusy && state.checked.isNotEmpty(),
                )
            }
        }
        if (state.selectionMode) {
            Body(stringResource(R.string.tvapps_batch_hint), Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))
            if (state.checked.isNotEmpty()) {
                Body(
                    msg(R.string.tvapps_batch_selected_count, "count" to state.checked.size),
                    Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                    color = CytTheme.colors.textPrimary,
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RemoteActionKey(
                        text = stringResource(R.string.tvapps_batch_disable),
                        onClick = { onIntent(TvAppManagerIntent.AskBatch(TvBatchAction.DISABLE)) },
                        modifier = Modifier.weight(1f),
                        enabled = !state.batchBusy && state.batchPlan(TvBatchAction.DISABLE).let { it.targets.isNotEmpty() || it.protectedExcluded.isNotEmpty() },
                    )
                    RemoteActionKey(
                        text = stringResource(R.string.tvapps_batch_enable),
                        onClick = { onIntent(TvAppManagerIntent.AskBatch(TvBatchAction.ENABLE)) },
                        modifier = Modifier.weight(1f),
                        enabled = !state.batchBusy && state.batchPlan(TvBatchAction.ENABLE).targets.isNotEmpty(),
                    )
                    RemoteActionKey(
                        text = stringResource(R.string.tvapps_batch_uninstall),
                        onClick = { onIntent(TvAppManagerIntent.AskBatch(TvBatchAction.UNINSTALL)) },
                        modifier = Modifier.weight(1f),
                        enabled = !state.batchBusy && state.batchPlan(TvBatchAction.UNINSTALL).let { it.targets.isNotEmpty() || it.protectedExcluded.isNotEmpty() },
                    )
                }
            }
        }

        AppActionFeedback(state.actionStatus)

        if (state.loading) {
            Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                Spinner(size = 24.dp)
            }
            return@ScreenScaffold
        }

        val visible = state.filteredApps
        if (visible.isEmpty()) {
            Lead(stringResource(R.string.tvapps_empty), Modifier.padding(top = 20.dp))
        } else {
            ListGroup(Modifier.padding(top = 16.dp)) {
                visible.forEachIndexed { i, app ->
                    if (i > 0) ListDivider()
                    val statusText = if (!app.canDisable) stringResource(R.string.v16_protected_detail)
                        else if (app.system && !app.enabled) stringResource(R.string.v16_frozen)
                        else stringResource(
                        when {
                            !app.system && app.enabled -> R.string.tvapps_status_user_active
                            !app.system && !app.enabled -> R.string.tvapps_status_user_off
                            app.system && app.enabled -> R.string.tvapps_status_system_active
                            else -> R.string.tvapps_status_system_off
                        },
                    )
                    val tier = safetyTierOf(app.pkg)
                    val tierText = tier?.let { safetyTierLabel(it) + if (it == SafetyTier.UNSAFE) " · " + stringResource(R.string.tier_locked) else "" }
                    ListRow(
                        title = app.name,
                        subtitle = listOfNotNull("${app.pkg.value} · $statusText", tierText).joinToString(" · "),
                        leading = { AppTile(app.name, size = 40.dp * cardScale) },
                        trailing = if (state.selectionMode) {
                            {
                                Checkbox(
                                    checked = app.pkg in state.checked,
                                    onCheckedChange = { onIntent(TvAppManagerIntent.ToggleChecked(app.pkg)) },
                                    // Locked unsafe apps take no batch tick; unlock on the app page.
                                    enabled = !state.batchBusy && tier != SafetyTier.UNSAFE,
                                    modifier = Modifier.semantics { contentDescription = app.name },
                                )
                            }
                        } else null,
                        onClick = {
                            if (state.selectionMode && tier != SafetyTier.UNSAFE) onIntent(TvAppManagerIntent.ToggleChecked(app.pkg))
                            else onIntent(TvAppManagerIntent.SelectApp(app))
                        },
                    )
                }
            }
        }
        Gap(48.dp)
    }

    state.pendingPlan?.let { plan ->
        CytBottomSheet({ onIntent(TvAppManagerIntent.CancelBatch) }, scrollable = true) {
            BatchConfirmContent(
                plan = plan,
                uninstallWord = state.uninstallWord,
                hasRestorePoint = state.hasRestorePoint,
                onIntent = onIntent,
            )
        }
    }

    state.selectedApp?.let { selected ->
        CytBottomSheet({ onIntent(TvAppManagerIntent.DismissApp) }, scrollable = false) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                TvAppActionsContent(
                    app = selected,
                    confirmingUninstall = state.confirmingUninstall,
                    actionStatus = state.actionStatus,
                    uninstallWord = state.uninstallWord,
                    hasRestorePoint = state.hasRestorePoint,
                    onIntent = onIntent,
                )
            }
        }
    }
}

@Composable
internal fun ColumnScope.BatchConfirmContent(
    plan: TvBatchPlan,
    uninstallWord: String,
    hasRestorePoint: Boolean,
    onIntent: (TvAppManagerIntent) -> Unit,
) {
    val titleRes = when (plan.action) {
        TvBatchAction.DISABLE -> R.string.tvapps_batch_confirm_disable_title
        TvBatchAction.ENABLE -> R.string.tvapps_batch_confirm_enable_title
        TvBatchAction.UNINSTALL -> R.string.tvapps_batch_confirm_uninstall_title
    }
    val bodyRes = when (plan.action) {
        TvBatchAction.DISABLE -> R.string.tvapps_batch_confirm_disable_body
        TvBatchAction.ENABLE -> R.string.tvapps_batch_confirm_enable_body
        TvBatchAction.UNINSTALL -> R.string.tvapps_batch_confirm_uninstall_body
    }
    SheetHeader(title = msg(titleRes, "count" to plan.targets.size))
    Body(stringResource(bodyRes), Modifier.padding(top = 12.dp))
    plan.targets.forEach { app ->
        val tier = safetyTierOf(app.pkg)
        Body("• ${app.name}" + (tier?.let { " · " + safetyTierLabel(it) } ?: ""), Modifier.padding(top = 6.dp, start = 4.dp), color = CytTheme.colors.textPrimary)
    }
    // Safety tiers: a locked unsafe app in the targets (ticked by Select all) stops
    // the batch; it is unlocked one by one on its own page, never in bulk.
    val lockedUnsafe = if (plan.action == TvBatchAction.ENABLE) emptyList()
        else plan.targets.filter { safetyTierOf(it.pkg) == SafetyTier.UNSAFE }
    if (lockedUnsafe.isNotEmpty()) {
        Banner(
            msg(R.string.tier_batch_locked, "names" to lockedUnsafe.joinToString("، ") { it.name }),
            BannerTone.INFO,
            Modifier.padding(top = 12.dp),
        )
    }
    if (plan.protectedExcluded.isNotEmpty()) {
        Banner(
            msg(R.string.tvapps_batch_protected_title, "count" to plan.protectedExcluded.size) +
                ": " + plan.protectedExcluded.joinToString("، ") { it.name },
            BannerTone.INFO,
            Modifier.padding(top = 12.dp),
        )
    }
    if (plan.alreadyInState.isNotEmpty()) {
        Body(
            msg(R.string.tvapps_batch_already_title, "count" to plan.alreadyInState.size) +
                ": " + plan.alreadyInState.joinToString("، ") { it.name },
            Modifier.padding(top = 12.dp),
        )
    }
    if (plan.action == TvBatchAction.UNINSTALL) {
        // Same gate as removing one app: restore point plus the typed word «احذف».
        Body(
            stringResource(if (hasRestorePoint) R.string.v16_uninstall_has_restore else R.string.v16_uninstall_no_restore),
            Modifier.padding(top = 12.dp),
        )
        CytTextField(
            value = uninstallWord,
            onValueChange = { onIntent(TvAppManagerIntent.UpdateUninstallWord(it)) },
            label = stringResource(R.string.v16_uninstall_field),
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    ActionColumn(Modifier.padding(top = 12.dp)) {
        PrimaryButton(
            stringResource(
                if (plan.action == TvBatchAction.UNINSTALL && !hasRestorePoint) R.string.v16_uninstall_need_restore
                else R.string.tvapps_batch_confirm_btn,
            ),
            { onIntent(TvAppManagerIntent.ConfirmBatch) },
            enabled = plan.targets.isNotEmpty() && lockedUnsafe.isEmpty() &&
                (plan.action != TvBatchAction.UNINSTALL ||
                    tv.cleanyour.core.flows.uninstallUnlocked(uninstallWord, hasRestorePoint)),
        )
        TertiaryButton(stringResource(R.string.action_cancel), { onIntent(TvAppManagerIntent.CancelBatch) }, quiet = true)
    }
}

@Composable
internal fun ColumnScope.TvAppActionsContent(
    app: TvInstalledApp,
    confirmingUninstall: Boolean,
    actionStatus: TvAppActionStatus,
    onIntent: (TvAppManagerIntent) -> Unit,
    uninstallWord: String = "",
    hasRestorePoint: Boolean = false,
) {
    val working = actionStatus is TvAppActionStatus.Working || actionStatus is TvAppActionStatus.BatchWorking
    if (confirmingUninstall && !working) {
        // 1.6 item 3: permanent removal needs this TV's restore point and the typed word «احذف».
        SheetHeader(title = msg(R.string.v16_uninstall_title, "name" to app.name), subtitle = app.pkg.value)
        Body(
            stringResource(R.string.v16_uninstall_body) + " " +
                stringResource(if (hasRestorePoint) R.string.v16_uninstall_has_restore else R.string.v16_uninstall_no_restore),
            Modifier.padding(top = 12.dp),
        )
        CytTextField(
            value = uninstallWord,
            onValueChange = { onIntent(TvAppManagerIntent.UpdateUninstallWord(it)) },
            label = stringResource(R.string.v16_uninstall_field),
            modifier = Modifier.padding(top = 12.dp),
        )
        ActionColumn(Modifier.padding(top = 12.dp)) {
            PrimaryButton(
                stringResource(if (hasRestorePoint) R.string.v16_uninstall_confirm else R.string.v16_uninstall_need_restore),
                { onIntent(TvAppManagerIntent.UninstallApp(app.pkg)) },
                enabled = tv.cleanyour.core.flows.uninstallUnlocked(uninstallWord, hasRestorePoint),
            )
            TertiaryButton(stringResource(R.string.action_cancel), { onIntent(TvAppManagerIntent.CancelUninstall) }, quiet = true)
        }
        return
    }
    SheetHeader(title = app.name, subtitle = app.pkg.value)
    if (app.protectedStreaming) Banner(stringResource(R.string.v16_protected_note), BannerTone.INFO, Modifier.padding(top = 12.dp))
    // Safety tiers (v3): show the tier; an unsafe app is locked until unlocked here,
    // explicitly, for this one package. The unlock lives only in this sheet.
    val tier = safetyTierOf(app.pkg)
    var unlocked by rememberSaveable(app.pkg.value) { mutableStateOf(false) }
    val locked = tier == SafetyTier.UNSAFE && app.enabled && !unlocked
    if (tier != null) Body(safetyTierLabel(tier), Modifier.padding(top = 12.dp, start = 4.dp), color = CytTheme.colors.textPrimary)
    if (locked) {
        Banner(stringResource(R.string.tier_unsafe_note), BannerTone.INFO, Modifier.padding(top = 12.dp))
        ActionColumn(Modifier.padding(top = 12.dp)) {
            SecondaryButton(stringResource(R.string.tier_unlock), { unlocked = true }, enabled = !working)
        }
    } else if (tier == SafetyTier.UNSAFE && unlocked) {
        Body(stringResource(R.string.tier_unlocked_note), Modifier.padding(top = 8.dp, start = 4.dp))
    }
    AppActionFeedback(actionStatus)
    ActionColumn(Modifier.padding(top = 16.dp)) {
        // 1.6 item 3: for factory apps, freezing is the default action, shown first.
        if (app.system && app.canDisable) {
            PrimaryButton(
                text = stringResource(if (app.enabled) R.string.v16_freeze else R.string.v16_unfreeze),
                onClick = { onIntent(if (app.enabled) TvAppManagerIntent.DisableApp(app.pkg) else TvAppManagerIntent.EnableApp(app.pkg)) },
                enabled = !working && !locked,
            )
        }
        // 1. Launch on TV
        PrimaryButton(
            text = stringResource(R.string.tvapps_action_launch),
            onClick = { onIntent(TvAppManagerIntent.LaunchApp(app.pkg)) },
            enabled = !working,
        )
        // 2. Force Stop
        SecondaryButton(
            text = stringResource(R.string.tvapps_action_force_stop),
            onClick = { onIntent(TvAppManagerIntent.ForceStopApp(app.pkg)) },
            enabled = !working && app.canForceStop,
            guardObscured = true,
        )
        // 3. Restrict Background Work
        SecondaryButton(
            text = stringResource(R.string.tvapps_action_restrict_bg),
            onClick = { onIntent(TvAppManagerIntent.RestrictBackgroundApp(app.pkg)) },
            enabled = !working && app.canForceStop,
            guardObscured = true,
        )
        // 4. Freeze / Disable (user apps; factory apps have it first, above)
        if (app.canDisable && !app.system) {
            SecondaryButton(
                text = stringResource(R.string.tvapps_action_disable),
                onClick = { onIntent(TvAppManagerIntent.DisableApp(app.pkg)) },
                enabled = !working && !locked,
                guardObscured = true,
            )
        }
        // 5. Unfreeze / Enable & Restore
        if (!app.system) SecondaryButton(
            text = stringResource(R.string.tvapps_action_enable),
            onClick = { onIntent(TvAppManagerIntent.EnableApp(app.pkg)) },
            enabled = !working,
            guardObscured = true,
        )
        // 6. Pull APK Backup to Phone
        SecondaryButton(
            text = stringResource(R.string.tvapps_action_pull_apk),
            onClick = { onIntent(TvAppManagerIntent.PullApk(app.pkg)) },
            enabled = !working,
            guardObscured = true,
        )
        // Extra: Clear Cache & Data
        SecondaryButton(
            text = stringResource(R.string.tvapps_action_clear_data),
            onClick = { onIntent(TvAppManagerIntent.ClearAppData(app.pkg)) },
            enabled = !working && app.canClearData,
            guardObscured = true,
        )
        // 7. Permanent Uninstall for User (works for user apps and preloaded bloatware like Netflix/Prime)
        if (app.canUninstall) {
            TertiaryButton(
                text = stringResource(R.string.v16_uninstall_btn),
                onClick = { onIntent(TvAppManagerIntent.AskUninstall) },
                enabled = !working && !locked,
            )
        }
        TertiaryButton(
            text = stringResource(R.string.action_cancel),
            onClick = { onIntent(TvAppManagerIntent.DismissApp) },
            quiet = true,
        )
    }
}

@Composable
private fun AppActionFeedback(status: TvAppActionStatus) {
    when (status) {
        TvAppActionStatus.Idle -> {}
        is TvAppActionStatus.Working -> {
            val resId = when (status.kind) {
                TvAppActionKind.LAUNCH -> R.string.tvapps_working_launch
                TvAppActionKind.FORCE_STOP -> R.string.tvapps_working_force_stop
                TvAppActionKind.RESTRICT_BG -> R.string.tvapps_working_restrict_bg
                TvAppActionKind.DISABLE_APP -> R.string.tvapps_working_disable
                TvAppActionKind.ENABLE_APP -> R.string.tvapps_working_enable
                TvAppActionKind.CLEAR_DATA -> R.string.tvapps_working_clear_data
                TvAppActionKind.UNINSTALL -> R.string.tvapps_working_uninstall
                TvAppActionKind.PULL_APK -> R.string.tvapps_working_pull_apk
            }
            LiveLine(msg(resId, "name" to status.appName))
        }
        is TvAppActionStatus.Done -> {
            val resId = when (status.kind) {
                TvAppActionKind.LAUNCH -> R.string.tvapps_done_launch
                TvAppActionKind.FORCE_STOP -> R.string.tvapps_done_force_stop
                TvAppActionKind.RESTRICT_BG -> R.string.tvapps_done_restrict_bg
                TvAppActionKind.DISABLE_APP -> R.string.tvapps_done_disable
                TvAppActionKind.ENABLE_APP -> R.string.tvapps_done_enable
                TvAppActionKind.CLEAR_DATA -> R.string.tvapps_done_clear_data
                TvAppActionKind.UNINSTALL -> R.string.tvapps_done_uninstall
                TvAppActionKind.PULL_APK -> R.string.tvapps_done_pull_apk
            }
            CheckLine(msg(resId, "name" to status.appName), Modifier.padding(top = 12.dp, start = 4.dp))
        }
        is TvAppActionStatus.BatchWorking -> {
            LiveLine(msg(R.string.tvapps_batch_working, "done" to status.done, "total" to status.total, "name" to status.currentName))
        }
        is TvAppActionStatus.BatchFinished -> {
            val r = status.result
            Column(Modifier.padding(top = 12.dp, start = 4.dp)) {
                when {
                    r.failed.isEmpty() -> CheckLine(msg(R.string.tvapps_batch_result_ok, "count" to r.succeeded.size))
                    r.succeeded.isNotEmpty() -> Body(
                        msg(R.string.tvapps_batch_result_partial, "ok" to r.succeeded.size, "count" to r.failed.size,
                            "names" to r.failed.joinToString("، ") { it.name }),
                        color = CytTheme.colors.danger,
                    )
                    else -> Body(
                        msg(R.string.tvapps_batch_result_failed, "count" to r.failed.size,
                            "names" to r.failed.joinToString("، ") { it.name }),
                        color = CytTheme.colors.danger,
                    )
                }
                if (r.protectedExcluded.isNotEmpty()) {
                    Body(msg(R.string.tvapps_batch_result_skipped, "names" to r.protectedExcluded.joinToString("، ") { it.name }),
                        Modifier.padding(top = 6.dp))
                }
            }
        }
        is TvAppActionStatus.Failed -> {
            Body(
                msg(R.string.tvapps_failed_action, "name" to status.appName),
                Modifier.padding(top = 12.dp, start = 4.dp),
                color = CytTheme.colors.danger,
            )
        }
    }
}

// Power-tool labels from the machine: "@id" ids are localized here; anything else is shown as is.
@Composable
private fun powerLabel(raw: String): String = when {
    raw == "@settings_overlay" -> stringResource(R.string.tvtools_label_settings_overlay)
    raw == "@arrange_home" -> stringResource(R.string.tvtools_label_arrange_home)
    raw == "@landscape" -> stringResource(R.string.tvtools_label_landscape)
    raw == "@rotation_auto" -> stringResource(R.string.tvtools_label_rotation_auto)
    raw == "@screensaver" -> stringResource(R.string.tvtools_label_screensaver)
    raw == "@quiet_hours" -> stringResource(R.string.tvtools_label_quiet_hours)
    raw == "@hdmi" -> stringResource(R.string.tvtools_label_hdmi)
    raw == "@banner" -> stringResource(R.string.tvtools_label_banner)
    raw == "@keep_home" -> stringResource(R.string.tvtools_label_keep_home)
    raw == "@reapply_home" -> stringResource(R.string.tvtools_label_reapply_home)
    raw == "@play_store_bg_stop" -> stringResource(R.string.tvtools_label_play_store_bg_stop)
    raw == "@store_open" -> stringResource(R.string.tvtools_label_store_open)
    raw == "@live_board" -> stringResource(R.string.tvtools_label_live_board)
    raw == "@live_board_close" -> stringResource(R.string.tvtools_label_live_board_close)
    raw == "@play_store_bg_allow" -> stringResource(R.string.tvtools_label_play_store_bg_allow)
    raw == "@prayer" -> stringResource(R.string.tvtools_label_prayer)
    raw == "@install_all" -> stringResource(R.string.tvtools_label_install_all)
    raw == "@stock_home" -> stringResource(R.string.tvtools_label_stock_home)
    raw.startsWith("@open:") -> msg(R.string.tvtools_label_open, "target" to raw.removePrefix("@open:"))
    else -> raw
}
