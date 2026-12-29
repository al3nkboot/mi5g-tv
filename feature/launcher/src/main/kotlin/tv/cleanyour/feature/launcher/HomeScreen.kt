@file:OptIn(ExperimentalMaterial3Api::class)

package tv.cleanyour.feature.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import tv.cleanyour.ui.design.component.UndoSnackbarHost
import tv.cleanyour.ui.design.component.UndoSnackbarState
import tv.cleanyour.ui.design.component.rememberUndoSnackbarState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import tv.cleanyour.core.flows.AppChoice
import tv.cleanyour.core.flows.Busy
import tv.cleanyour.core.flows.HomeScreenIntent
import tv.cleanyour.core.flows.HomeScreenState
import tv.cleanyour.core.flows.HomeBlock
import tv.cleanyour.core.flows.NotOnTv
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.planner.Plan
import tv.cleanyour.ui.design.component.ActionColumn
import tv.cleanyour.ui.design.component.Banner
import tv.cleanyour.ui.design.component.BannerTone
import tv.cleanyour.ui.design.component.CheckLine
import tv.cleanyour.ui.design.component.CheckState
import tv.cleanyour.ui.design.component.CytBottomSheet
import tv.cleanyour.ui.design.component.CytTopBar
import tv.cleanyour.ui.design.component.DockApp
import tv.cleanyour.ui.design.component.DockEditor
import tv.cleanyour.ui.design.component.DockEditorState
import tv.cleanyour.ui.design.component.Lead
import tv.cleanyour.ui.design.component.ListDivider
import tv.cleanyour.ui.design.component.ListGroup
import tv.cleanyour.ui.design.component.ListRow
import tv.cleanyour.ui.design.component.PrimaryButton
import tv.cleanyour.ui.design.component.ProgressBar
import tv.cleanyour.ui.design.component.ScreenScaffold
import tv.cleanyour.ui.design.component.ScreenTitle
import tv.cleanyour.ui.design.component.SheetHeader
import tv.cleanyour.ui.design.component.TertiaryButton
import tv.cleanyour.ui.design.component.ThemeOption
import tv.cleanyour.ui.design.component.ThemePicker
import tv.cleanyour.ui.design.component.themeSwatch
import tv.cleanyour.ui.design.icon.CytIcons
import tv.cleanyour.ui.design.theme.Glow

// M2 Home screen: Dock (S3b), Look (theme picker), "Use the TV's own home screen" with its preview,
// and the drift banner with "Restore mine" (D15). Each sheet keeps its body in an internal *Content
// composable, so the screenshot tests can draw it on SheetSurface.
@Composable
fun HomeScreen(state: HomeScreenState, onIntent: (HomeScreenIntent) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val notOnTv = state.notOnTv
    if (notOnTv != null) { NotOnTvScreen(state.tvName, notOnTv, state.busy, onIntent, onBack, modifier); return }
    var dockOpen by rememberSaveable { mutableStateOf(false) }
    var lookOpen by rememberSaveable { mutableStateOf(false) }
    var parentalOpen by rememberSaveable { mutableStateOf(false) }
    val busy = state.busy
    ScreenScaffold(Glow.Tv, modifier, topBar = { CytTopBar(onBack = onBack) }) {
        ScreenTitle(stringResource(R.string.home_title), Modifier.padding(top = 20.dp))
        if (state.drift) {
            Banner(stringResource(R.string.home_drift_banner), BannerTone.WARNING, Modifier.padding(top = 16.dp),
                actionLabel = stringResource(R.string.home_drift_restore), onAction = { onIntent(HomeScreenIntent.RestoreMine) }, guardAction = true)
        }
        if (busy != null) {
            LiveLine(stringResource(R.string.home_applying))
            if (busy is Busy.Working) ProgressBar(busy.percent / 100f, Modifier.padding(top = 16.dp))
        }
        ListGroup(Modifier.padding(top = 20.dp)) {
            // The dock's apps by name, and how many more sit in the rows under it.
            val inDock = state.dock.take(state.columns).joinToString(", ") { it.name }
            val below = (state.dock.size - state.columns).coerceAtLeast(0)
            val dockLine = if (below > 0) msg(R.string.home_row_dock_rows, "names" to inDock, "count" to below) else inDock
            ListRow(stringResource(R.string.home_row_dock), subtitle = dockLine.ifEmpty { null },
                onClick = if (busy == null) ({ dockOpen = true }) else null)
            ListDivider()
            val theme = state.themes.firstOrNull { it.id == state.themeId }?.name ?: stringResource(R.string.theme_default)
            ListRow(stringResource(R.string.home_row_look), subtitle = theme, onClick = if (busy == null) ({ lookOpen = true }) else null)
            ListDivider()
            // RFC-PARENTAL-1: the parental sheet (on/off, locked apps, allowed times). The PIN
            // itself is set on the TV; the sheet says so.
            val parental = state.parental
            val parentalLine = when {
                !parental.enabled -> stringResource(R.string.home_row_parental_off)
                parental.lockEveryApp -> stringResource(R.string.home_row_parental_on_every)
                else -> msg(R.string.home_row_parental_on_apps, "count" to parental.lockedApps.size)
            }
            ListRow(stringResource(R.string.home_row_parental), subtitle = parentalLine,
                onClick = if (busy == null) ({ parentalOpen = true }) else null)
        }
        // Launcher 2.4: Launcher settings on the TV can override what the phone sent; the phone
        // cannot read them, so the rows above show what config.json says. Launcher 2.5 also edits the
        // dock on the TV (files/order.txt, kept while dock_apps stays the same), so the note says what
        // a new look and a new dock do to it.
        // Only for a launcher that has those settings (2.4 and later; RF-LAUNCHER-240 F16).
        if (state.tvSideSettings) Body(stringResource(R.string.home_tv_changes_note), Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp))
        state.updateTo?.let { version ->
            ListGroup(Modifier.padding(top = 12.dp)) {
                ListRow(stringResource(R.string.home_row_update), subtitle = msg(R.string.home_row_update_note, "version" to version),
                    onClick = if (busy == null) ({ onIntent(HomeScreenIntent.PreviewUpdate) }) else null)
            }
        }
        if (state.stock != null && state.homeScreenOurs) {
            ListGroup(Modifier.padding(top = 12.dp)) {
                ListRow(stringResource(R.string.home_row_stock), subtitle = stringResource(R.string.home_row_stock_note),
                    onClick = if (busy == null) ({ onIntent(HomeScreenIntent.PreviewStock) }) else null)
            }
        }
    }
    if (dockOpen) DockSheet(state.dock, state.apps, state.columns, onDone = { onIntent(HomeScreenIntent.SetDock(it)); dockOpen = false }, onDismiss = { dockOpen = false })
    if (lookOpen) CytBottomSheet({ lookOpen = false }) {
        LookContent(state) { onIntent(HomeScreenIntent.SetTheme(it)); lookOpen = false }
    }
    if (parentalOpen) CytBottomSheet({ parentalOpen = false }) {
        ParentalContent(state) { onIntent(HomeScreenIntent.SetParental(it)); parentalOpen = false }
    }
    state.stockPreview?.let { plan ->
        CytBottomSheet({ onIntent(HomeScreenIntent.CancelPreview) }) { StockPreviewContent(plan, onIntent) }
    }
    state.updatePreview?.let { plan ->
        CytBottomSheet({ onIntent(HomeScreenIntent.CancelPreview) }) { UpdatePreviewContent(plan, state.updateTo.orEmpty(), onIntent) }
    }
}

// 0.3.3 D2 (issue #3): the new home screen isn't on this TV, so no Dock or Look rows (a tap there
// was refused and said "We stopped"). Why, from what Setup recorded, and the next step when there
// is one: Setup again (the reason can change) or Help add this TV (a list is what is missing).
// Both buttons only navigate; nothing here writes to the TV.
@Composable
private fun NotOnTvScreen(tvName: String, n: NotOnTv, busy: Busy?, onIntent: (HomeScreenIntent) -> Unit, onBack: () -> Unit, modifier: Modifier) {
    val secondary = when {
        n.setupAgain -> R.string.home_run_setup_again to HomeScreenIntent.RunSetupAgain
        n.helpAddTv -> R.string.home_help_add_tv to HomeScreenIntent.HelpAddTv
        else -> null
    }
    val hasBottom = n.canInstall || secondary != null
    ScreenScaffold(
        Glow.Tv, modifier,
        topBar = { CytTopBar(onBack = onBack) },
        bottomBar = if (!hasBottom) null else ({
            ActionColumn {
                if (n.canInstall) {
                    PrimaryButton(
                        stringResource(R.string.home_install_now),
                        { onIntent(HomeScreenIntent.InstallHomeScreen) },
                        enabled = busy == null,
                        loading = busy != null,
                    )
                }
                if (secondary != null) {
                    if (n.canInstall) {
                        TertiaryButton(stringResource(secondary.first), { onIntent(secondary.second) }, enabled = busy == null)
                    } else {
                        PrimaryButton(stringResource(secondary.first), { onIntent(secondary.second) }, guardObscured = false)
                    }
                }
            }
        }),
    ) {
        ScreenTitle(stringResource(R.string.home_title), Modifier.padding(top = 20.dp))
        Lead(msg(R.string.home_not_on_tv_lead, "tv" to tvName), Modifier.padding(top = 12.dp))
        if (busy != null) {
            LiveLine(stringResource(R.string.home_installing))
            if (busy is Busy.Working) ProgressBar(busy.percent / 100f, Modifier.padding(top = 16.dp))
        }
        val why = when (n.reason) {
            HomeBlock.TV_REFUSES -> msg(R.string.home_not_on_tv_refuses, "brand" to (if (n.fireTv) stringResource(R.string.home_fire_tv_name) else n.brand))
            HomeBlock.OLD_ANDROID -> stringResource(R.string.home_not_on_tv_old_android)
            HomeBlock.UNKNOWN_HOME -> stringResource(R.string.home_not_on_tv_unknown_home)
            HomeBlock.WIZARD_WIFI -> stringResource(if (n.unlisted) R.string.home_not_on_tv_wizard_wifi_unlisted else R.string.home_not_on_tv_wizard_wifi)
            HomeBlock.WIZARD_WIFI_UNKNOWN -> stringResource(R.string.home_not_on_tv_wizard_wifi_unknown)
            HomeBlock.CASTING -> stringResource(R.string.home_not_on_tv_casting)
            HomeBlock.BOOT_LOOP -> stringResource(R.string.home_not_on_tv_boot_loop)
            HomeBlock.WIZARD_STAYS_ON -> stringResource(R.string.home_not_on_tv_wizard_stays_on)
            HomeBlock.HOME_CHANGED -> stringResource(R.string.home_not_on_tv_home_changed)
            HomeBlock.STOCK_HOME_PRIORITY -> stringResource(R.string.home_not_on_tv_stock_priority)
            HomeBlock.NONE, null -> stringResource(R.string.home_not_on_tv_none)
        }
        Banner(why, BannerTone.INFO, Modifier.padding(top = 16.dp), icon = CytIcons.Info)
        val next = when {
            n.helpAddTv -> R.string.home_not_on_tv_next_list
            !n.setupAgain -> if (n.canInstall) R.string.home_not_on_tv_next_install else null
            n.reason == HomeBlock.WIZARD_WIFI -> R.string.home_not_on_tv_next_wifi
            n.reason == HomeBlock.WIZARD_WIFI_UNKNOWN -> R.string.home_not_on_tv_next_check
            n.reason == HomeBlock.HOME_CHANGED -> R.string.home_not_on_tv_next_home_changed
            else -> R.string.home_not_on_tv_next_setup
        }
        next?.let { Body(stringResource(it), Modifier.padding(top = 16.dp, start = 4.dp, end = 4.dp)) }
        if (n.canInstall && next != R.string.home_not_on_tv_next_install) {
            Body(stringResource(R.string.home_not_on_tv_next_install), Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp))
        }
    }
}

// The launcher themes with their one-line descriptions; the preview tile colours come from
// :ui:design (themeSwatch), shared with the wizard's picker.
// Every bundled theme has a name and a line in the resources, so the Look sheet reads in the
// phone's language. A theme the resources do not know keeps the catalogue's own words.
private val themeNames = mapOf(
    "default" to R.string.theme_default,
    "minimal" to R.string.theme_minimal,
    "onyx" to R.string.theme_onyx,
    "six-columns" to R.string.theme_six_columns,
    "dock-glass" to R.string.theme_dock_glass,
    "aurora" to R.string.theme_aurora,
    "glass" to R.string.theme_glass,
    "cinematic" to R.string.theme_cinematic,
    "orba" to R.string.theme_orba,
    "red-rain" to R.string.theme_red_rain,
    "ruska" to R.string.theme_ruska,
    "dussehra" to R.string.theme_dussehra,
    "blocky" to R.string.theme_blocky,
    "glass-gallery" to R.string.theme_glass_gallery,
    "ridgelines" to R.string.theme_ridgelines,
    "scenes" to R.string.theme_scenes,
    "retro" to R.string.theme_retro,
    "weeb" to R.string.theme_weeb,
    "ambient-glass" to R.string.theme_ambient_glass,
    "stockholm" to R.string.theme_stockholm,
    "sweden" to R.string.theme_sweden,
    "storm" to R.string.theme_storm,
    "twilight" to R.string.theme_twilight,
    "istanbul" to R.string.theme_istanbul,
    "istanbul_v2" to R.string.theme_istanbul_v2,
    "midnight-glass" to R.string.theme_midnight_glass,
    "nature-calm" to R.string.theme_nature_calm,
    "aerial" to R.string.theme_aerial,
    "diwali" to R.string.theme_diwali,
    "halloween" to R.string.theme_halloween,
    "christmas" to R.string.theme_christmas,
    "new-year" to R.string.theme_new_year,
    "family" to R.string.theme_family,
)

private val themeDescriptions = mapOf(
    "default" to R.string.theme_default_desc,
    "minimal" to R.string.theme_minimal_desc,
    "onyx" to R.string.theme_onyx_desc,
    "six-columns" to R.string.theme_six_columns_desc,
    "dock-glass" to R.string.theme_dock_glass_desc,
    "aurora" to R.string.theme_aurora_desc,
    "glass" to R.string.theme_glass_desc,
    "cinematic" to R.string.theme_cinematic_desc,
    "orba" to R.string.theme_orba_desc,
    "red-rain" to R.string.theme_red_rain_desc,
    "ruska" to R.string.theme_ruska_desc,
    "dussehra" to R.string.theme_dussehra_desc,
    "blocky" to R.string.theme_blocky_desc,
    "glass-gallery" to R.string.theme_glass_gallery_desc,
    "ridgelines" to R.string.theme_ridgelines_desc,
    "scenes" to R.string.theme_scenes_desc,
    "retro" to R.string.theme_retro_desc,
    "weeb" to R.string.theme_weeb_desc,
    "ambient-glass" to R.string.theme_ambient_glass_desc,
    "stockholm" to R.string.theme_stockholm_desc,
    "sweden" to R.string.theme_sweden_desc,
    "storm" to R.string.theme_storm_desc,
    "twilight" to R.string.theme_twilight_desc,
    "istanbul" to R.string.theme_istanbul_desc,
    "istanbul_v2" to R.string.theme_istanbul_v2_desc,
    "midnight-glass" to R.string.theme_midnight_glass_desc,
    "nature-calm" to R.string.theme_nature_calm_desc,
    "aerial" to R.string.theme_aerial_desc,
    "diwali" to R.string.theme_diwali_desc,
    "halloween" to R.string.theme_halloween_desc,
    "christmas" to R.string.theme_christmas_desc,
    "new-year" to R.string.theme_new_year_desc,
    "family" to R.string.theme_family_desc,
)

// A tap here applies the look to the TV, so the rows are guarded like a primary (R4-W8).
@Composable
internal fun ColumnScope.LookContent(state: HomeScreenState, onSelect: (String) -> Unit) {
    SheetHeader(stringResource(R.string.theme_title))
    val options = state.themes.map { t ->
        ThemeOption(
            t.id,
            themeNames[t.id]?.let { stringResource(it) } ?: t.name,
            themeDescriptions[t.id]?.let { stringResource(it) } ?: t.description,
            themeSwatch(t.id),
        )
    }
    ThemePicker(options, state.themeId ?: "default", { onSelect(it.id) }, Modifier.padding(top = 16.dp), guardObscured = true)
}

@Composable
internal fun ColumnScope.StockPreviewContent(plan: Plan, onIntent: (HomeScreenIntent) -> Unit) {
    SheetHeader(stringResource(R.string.home_stock_preview_title))
    Body(stringResource(R.string.home_stock_preview_body), Modifier.padding(top = 8.dp))
    Column(Modifier.padding(top = 16.dp, start = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.steps.map { it.narration }.distinct().forEach { CheckLine(it, state = CheckState.NONE) }
    }
    ActionColumn(Modifier.padding(top = 20.dp)) {
        PrimaryButton(stringResource(R.string.home_stock_confirm), { onIntent(HomeScreenIntent.UseStock) })
        TertiaryButton(stringResource(R.string.action_cancel), { onIntent(HomeScreenIntent.CancelPreview) }, quiet = true)
    }
}

// D4: "Update the home screen?", the plan's steps as the list, like the stock preview. Update is a
// guarded primary (R4-W8): a tap through another app's overlay is dropped.
@Composable
internal fun ColumnScope.UpdatePreviewContent(plan: Plan, version: String, onIntent: (HomeScreenIntent) -> Unit) {
    SheetHeader(stringResource(R.string.home_update_preview_title))
    Body(msg(R.string.home_update_preview_body, "version" to version), Modifier.padding(top = 8.dp))
    Column(Modifier.padding(top = 16.dp, start = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.steps.map { it.narration }.filter { it.isNotBlank() }.distinct().forEach { CheckLine(it, state = CheckState.NONE) }
    }
    ActionColumn(Modifier.padding(top = 20.dp)) {
        PrimaryButton(stringResource(R.string.home_update_confirm), { onIntent(HomeScreenIntent.UpdateHomeScreen) })
        TertiaryButton(stringResource(R.string.action_cancel), { onIntent(HomeScreenIntent.CancelPreview) }, quiet = true)
    }
}

// S3b on Manage: the dock and the rows under it (DockEditor), held and dragged to order, with up
// and down buttons for the UX 7.1 motor rule. Done applies the one ordered list to the TV.
@Composable
fun DockSheet(current: List<AppChoice>, apps: List<AppChoice>, columns: Int, onDone: (List<PackageName>) -> Unit, onDismiss: () -> Unit) {
    val state = remember(current, columns) { DockEditorState(current.map { it.toDockApp() }, columns) }
    val scroll = rememberScrollState()
    val undo = rememberUndoSnackbarState()
    CytBottomSheet(onDismiss, scrollable = false) {
        // Three rows and the other apps can be taller than the screen; the sheet scrolls, also by
        // itself while an app is dragged near its edge.
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.verticalScroll(scroll)) { DockContent(state, apps, { onDone(state.apps.map { PackageName(it.key) }) }, scroll, undo) }
            UndoSnackbarHost(undo, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
internal fun ColumnScope.DockContent(state: DockEditorState, apps: List<AppChoice>, onDone: () -> Unit, scroll: ScrollState? = null, undo: UndoSnackbarState? = null) {
    SheetHeader(stringResource(R.string.dock_title), subtitle = msg(R.string.dock_body, "count" to state.columns))
    DockEditor(state, remember(apps) { apps.map { it.toDockApp() } }, scroll = scroll, undo = undo)
    PrimaryButton(stringResource(R.string.action_done), onDone, Modifier.padding(top = 20.dp))
}

internal fun AppChoice.toDockApp() = DockApp(pkg.value, name)
