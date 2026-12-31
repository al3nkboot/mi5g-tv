// CytBottomSheet takes the Material 3 sheet state, which is still marked experimental.
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package tv.cleanyour.feature.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import tv.cleanyour.core.engine.RunState
import tv.cleanyour.core.flows.AppChoice
import tv.cleanyour.core.flows.ChipState
import tv.cleanyour.core.flows.Confirmations
import tv.cleanyour.core.flows.Finishing
import tv.cleanyour.core.flows.HomeBlock
import tv.cleanyour.core.flows.NothingWhy
import tv.cleanyour.core.flows.Reconnect
import tv.cleanyour.core.flows.RestartState
import tv.cleanyour.core.flows.SetupActions
import tv.cleanyour.core.flows.SetupExtras
import tv.cleanyour.core.flows.SetupIntent
import tv.cleanyour.core.flows.SetupState
import tv.cleanyour.core.flows.Sheet
import tv.cleanyour.core.flows.StopAction
import tv.cleanyour.core.flows.StopCase
import tv.cleanyour.core.model.Level
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.planner.GroupSummary
import tv.cleanyour.core.planner.RowSummary
import tv.cleanyour.core.planner.switchOffCount
import tv.cleanyour.ui.design.component.ActionColumn
import tv.cleanyour.ui.design.component.Banner
import tv.cleanyour.ui.design.component.BannerTone
import tv.cleanyour.ui.design.component.CheckLine
import tv.cleanyour.ui.design.component.CheckState
import tv.cleanyour.ui.design.component.CollapsedGroupsCard
import tv.cleanyour.ui.design.component.CountdownConfirm
import tv.cleanyour.ui.design.component.CytBottomSheet
import tv.cleanyour.ui.design.component.CytTopBar
import tv.cleanyour.ui.design.component.DiffGroup
import tv.cleanyour.ui.design.component.DiffGroupSection
import tv.cleanyour.ui.design.component.DiffItem
import tv.cleanyour.ui.design.component.DockApp
import tv.cleanyour.ui.design.component.DockEditor
import tv.cleanyour.ui.design.component.DockEditorState
import tv.cleanyour.ui.design.component.Gap
import tv.cleanyour.ui.design.component.GlassCheckMark
import tv.cleanyour.ui.design.component.GroupTone
import tv.cleanyour.ui.design.component.Lead
import tv.cleanyour.ui.design.component.ListDivider
import tv.cleanyour.ui.design.component.ListGroup
import tv.cleanyour.ui.design.component.ListRow
import tv.cleanyour.ui.design.component.MonospaceBlock
import tv.cleanyour.ui.design.component.NarrationLine
import tv.cleanyour.ui.design.component.NarrationState
import tv.cleanyour.ui.design.component.NumeralHeadline
import tv.cleanyour.ui.design.component.Overline
import tv.cleanyour.ui.design.component.PlanSummaryCard
import tv.cleanyour.ui.design.component.PrimaryButton
import tv.cleanyour.ui.design.component.ProgressBar
import tv.cleanyour.ui.design.component.ProgressNarration
import tv.cleanyour.ui.design.component.ProtectedGroupSection
import tv.cleanyour.ui.design.component.SafetyLine
import tv.cleanyour.ui.design.component.SecondaryButton
import tv.cleanyour.ui.design.component.ScreenScaffold
import tv.cleanyour.ui.design.component.ScreenTitle
import tv.cleanyour.ui.design.component.SheetHeader
import tv.cleanyour.ui.design.component.SmallGlassButton
import tv.cleanyour.ui.design.component.Spinner
import tv.cleanyour.ui.design.component.StopCard
import tv.cleanyour.ui.design.component.SummaryGroup
import tv.cleanyour.ui.design.component.SwitchRow
import tv.cleanyour.ui.design.component.TertiaryButton
import tv.cleanyour.ui.design.component.TextActionRow
import tv.cleanyour.ui.design.component.ThemeOption
import tv.cleanyour.ui.design.component.ThemePicker
import tv.cleanyour.ui.design.component.TitleSize
import tv.cleanyour.ui.design.component.TvStatusChip
import tv.cleanyour.ui.design.component.TvThumbnail
import tv.cleanyour.ui.design.component.themeSwatch
import tv.cleanyour.ui.design.component.UndoSnackbarHost
import tv.cleanyour.ui.design.component.UndoSnackbarState
import tv.cleanyour.ui.design.component.rememberEmphasis
import tv.cleanyour.ui.design.component.rememberUndoSnackbarState
import tv.cleanyour.ui.design.theme.CytTheme
import tv.cleanyour.ui.design.theme.Glow
import tv.cleanyour.core.engine.NarrationState as EngineNarration

// Screens S2d probing, S3, S3a, S3b, S4a, S4b, S4c to S4e and S5 (PRODUCT-SPEC 4, UX 2 screens 3 to 5,
// UX 4.7, 4.8, 4.14), built from the :ui:design components. Stateless over SetupState and
// SetupExtras.
@Composable
fun SetupFlow(
    state: SetupState,
    extras: SetupExtras,
    actions: SetupActions,
    modifier: Modifier = Modifier,
    onCopyCommands: (String) -> Unit = {},
    nowMs: () -> Long = System::currentTimeMillis,
    // 0.3.2 B1, B2: the report preview is the app's own screen; these open it ("report/tv/<id>",
    // "report/problem/<id>").
    onRoute: (String) -> Unit = {},
) {
    when (state) {
        is SetupState.Probing -> ProbingScreen(state, extras, modifier, onSkip = { actions.intent(SetupIntent.SkipClean) })
        is SetupState.Found -> FoundScreen(state, extras, actions, modifier, onCopyCommands, onHelpAddTv = { onRoute("report/tv/${state.tvId.value}") })
        is SetupState.Working -> WorkingScreen(state, extras, actions, modifier)
        is SetupState.Check -> CheckScreen(state, extras, actions, modifier, nowMs)
        is SetupState.Stopped -> StoppedScreen(state, extras, actions, modifier, onReport = { onRoute("report/problem/${state.tvId.value}") })
        is SetupState.Done -> DoneScreen(state, extras, actions, modifier)
        else -> {}
    }
}


@Composable
private fun TopBar(extras: SetupExtras, onBack: (() -> Unit)? = null) =
    CytTopBar(onBack = onBack, center = { extras.tvName?.let { TvStatusChip(it, (extras.chip ?: ChipState.CONNECTED).toTvStatus()) } })

fun dateTime(ms: Long, locale: java.util.Locale): String = SimpleDateFormat("d MMM, HH:mm", locale).format(Date(ms))

// S2d to S3: the probe's progress while the summary fills in.
@Composable
fun ProbingScreen(state: SetupState.Probing, extras: SetupExtras, modifier: Modifier = Modifier, onSkip: () -> Unit = {}) {
    ScreenScaffold(Glow.Tv, modifier, topBar = { TopBar(extras) }) {
        StatusLine(stringResource(R.string.probing_line), Modifier.padding(start = 4.dp, top = 20.dp))
        val stages = tv.cleanyour.core.probe.ProbeStage.entries
        val probingCd = stringResource(R.string.probing_progress_cd)
        ProgressBar((stages.indexOf(state.stage) + 1f) / stages.size, Modifier.padding(top = 16.dp).semantics { contentDescription = probingCd })
        // 2.2.1: a TV already saved need not wait for the read to finish.
        if (extras.canSkipClean) SkipCleanButton(onSkip, Modifier.align(Alignment.CenterHorizontally).padding(top = 24.dp))
    }
}

// 2.2.1 "Skip cleanup": straight to this TV's Manage (remote, prayer times, matches, tools), still
// connected. The clean stays on Manage's health card; the choice is remembered for this TV.
@Composable
internal fun SkipCleanButton(onSkip: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val hint = stringResource(R.string.found_skip_clean_hint)
    SecondaryButton(stringResource(R.string.found_skip_clean), onSkip,
        modifier.semantics { contentDescription = hint }, enabled = enabled)
}

// S3 What we found (D4, D17 grey line, UX 2 rules behind the numbers, UX 4.6).
@Composable
fun FoundScreen(
    state: SetupState.Found, extras: SetupExtras, actions: SetupActions, modifier: Modifier = Modifier, onCopyCommands: (String) -> Unit = {},
    onHelpAddTv: () -> Unit = {},
) {
    val summary = state.plan.summary
    // Every switch-off of the plan, the home screen switch's own included (round 3).
    val off = summary.switchOffCount
    ScreenScaffold(
        Glow.Tv, modifier,
        topBar = { TopBar(extras, onBack = { actions.back() }) },
        bottomBar = {
            // UX 7.3 rule 8: the safety sentence sits above the button that needs it, so it is
            // pinned with the button rather than scrolled under it (R4-W8).
            // D36 (RF-LAUNCHER-240 F1): replacing a home screen app signed with another key erases what
            // it kept, so S3 says so right above the button; the credential prompt after it is the
            // confirmation. Pinned with the button, so it cannot be scrolled past unseen.
            if (summary.replacesLauncher) Banner(stringResource(R.string.found_replaces_launcher), BannerTone.INFO, Modifier.padding(bottom = 12.dp))
            // 2.0 item 4: pinned too, so nobody types a "TV password" into the phone's lock prompt.
            if (!extras.noScreenLock) Body(stringResource(R.string.found_lock_note), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp))
            SafetyLine(stringResource(R.string.found_safety), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp))
            ActionColumn {
                PrimaryButton(stringResource(R.string.found_make_clean), { actions.intent(SetupIntent.MakeItClean) }, loading = extras.starting)
                // 2.2.1: the remote, prayer times and the rest do not need a clean first.
                if (extras.canSkipClean) SkipCleanButton({ actions.intent(SetupIntent.SkipClean) }, enabled = !extras.starting)
                TertiaryButton(stringResource(R.string.found_customise), { actions.intent(SetupIntent.Open(Sheet.CUSTOMISE)) })
            }
        },
    ) {
        Overline(stringResource(R.string.found_overline), Modifier.padding(top = 8.dp))
        if (off > 0) {
            NumeralHeadline(off, msg(if (extras.unknownModel) R.string.found_unknown_headline else R.string.found_headline, "count" to off), Modifier.padding(top = 6.dp))
        } else {
            ScreenTitle(msg(if (extras.unknownModel) R.string.found_unknown_title else R.string.found_title, "count" to 0), Modifier.padding(top = 8.dp))
            if (!extras.unknownModel) Body(stringResource(R.string.found_zero_body), Modifier.padding(start = 4.dp, top = 8.dp))
            // 2.3 (cleanyourtv-app 0.4.9, #1222): an empty plan can still have rows left on to choose.
            if (summary.hasChoices) Body(stringResource(R.string.found_zero_choices), Modifier.padding(start = 4.dp, top = 8.dp))
        }
        if (extras.unknownModel) {
            // What the app read off this TV, so a person can tell which set it is and say so.
            extras.tvFacts?.takeIf { it.isNotBlank() }?.let {
                Text(it, Modifier.padding(start = 4.dp, top = 12.dp), color = CytTheme.colors.textSecondary, style = CytTheme.type.bodySmall)
            }
            Body(stringResource(R.string.found_unknown_body), Modifier.padding(start = 4.dp, top = 12.dp))
            // 0.3.2 B1: careful mode invites the person to help, next to the sentence that explains it.
            TertiaryButton(stringResource(R.string.found_help_add_tv), onHelpAddTv)
        }
        PlanSummaryCard(
            summary.groups.filter { it.off > 0 }.map { SummaryGroup(it.id, it.title, it.off) },
            stringResource(R.string.found_see_list), { actions.intent(SetupIntent.Open(Sheet.LIST)) }, Modifier.padding(top = 20.dp),
        )
        val fixed = stringResource(R.string.found_keep_fixed)
        val apps = summary.keepNames.joinToString(", ")
        val keep = if (summary.keepNames.isEmpty()) msg(R.string.found_keep_paragraph_no_apps, "fixed" to fixed)
        else msg(R.string.found_keep_paragraph, "apps" to apps, "fixed" to fixed)
        Text(
            rememberEmphasis(keep, apps), Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp),
            color = CytTheme.colors.textSecondary, style = CytTheme.type.bodyMedium,
        )
        if (extras.homePossible && summary.homeScreenPossible) {
            // The dock's apps by name, and how many more sit in the rows under it.
            val all = summary.dock.ifEmpty { extras.dock.map { it.name } }
            val dock = all.take(extras.dockColumns).joinToString(", ")
            val below = (all.size - extras.dockColumns).coerceAtLeast(0)
            // An empty dock never shows "Home screen:" with nothing after it.
            val row = when {
                dock.isEmpty() -> stringResource(R.string.found_home_row_empty)
                below > 0 -> msg(R.string.found_home_row_rows, "dock" to dock, "count" to below)
                else -> msg(R.string.found_home_row, "dock" to dock)
            }
            TextActionRow(row, stringResource(R.string.found_home_change), { actions.intent(SetupIntent.Open(Sheet.DOCK)) }, Modifier.padding(top = 8.dp))
        } else {
            // RF-PROFILES-63 P1, P2: an older Android, or a home screen we do not know, says so plainly;
            // RF-SAFETY-250: so does a switch skipped up front for safety.
            val line = when (extras.homeBlock) {
                HomeBlock.OLD_ANDROID -> stringResource(R.string.found_home_old_android)
                HomeBlock.UNKNOWN_HOME -> stringResource(R.string.found_home_unknown_stock)
                HomeBlock.HOME_CHANGED -> stringResource(R.string.found_home_changed)
                HomeBlock.STOCK_HOME_PRIORITY -> stringResource(R.string.found_home_stock_priority)
                // A TV no exact profile knows keeps its wizard on whoever saved the Wi-Fi, so the
                // "forget and re-add the network" advice would not help there.
                HomeBlock.WIZARD_WIFI -> stringResource(if (extras.unknownModel) R.string.found_home_wizard_wifi_unlisted else R.string.found_home_wizard_wifi)
                HomeBlock.WIZARD_WIFI_UNKNOWN -> stringResource(R.string.found_home_wizard_wifi_unknown)
                HomeBlock.CASTING -> stringResource(R.string.found_home_casting)
                HomeBlock.BOOT_LOOP -> stringResource(R.string.found_home_boot_loop)
                HomeBlock.WIZARD_STAYS_ON -> stringResource(R.string.found_home_wizard_stays_on)
                // Issue #2: a Fire TV Edition set is named for Fire OS, not its panel's brand.
                else -> msg(R.string.stop_tv_refuses_home_body, "brand" to (if (extras.fireTv) stringResource(R.string.fire_tv_name) else extras.tvName ?: ""))
            }
            Banner(line, BannerTone.INFO, Modifier.padding(top = 16.dp))
        }
        if (extras.canForceHome) {
            ListGroup(Modifier.padding(top = 12.dp)) {
                SwitchRow(
                    stringResource(R.string.found_force_home_title),
                    extras.forceHome,
                    { actions.intent(SetupIntent.InstallHomeAnyway(it)) },
                    subtitle = stringResource(R.string.found_force_home_sub),
                )
            }
        }
        if (extras.noScreenLock) Body(stringResource(R.string.found_no_lock), Modifier.padding(start = 4.dp, top = 12.dp))
        Gap(8.dp)
    }
    when (state.sheet) {
        Sheet.LIST, Sheet.CUSTOMISE -> CustomiseSheet(state, extras, actions, onCopyCommands)
        Sheet.DOCK -> DockSheet(extras.dock, extras.apps, extras.dockColumns, onDone = { actions.intent(SetupIntent.SetDock(it)); actions.intent(SetupIntent.Open(null)) },
            onDismiss = { actions.intent(SetupIntent.Open(null)) })
        Sheet.THEME -> CytBottomSheet({ actions.intent(SetupIntent.Open(null)) }) { ThemeContent(extras, actions) }
        else -> {}
    }
}

// S3a See the list / Customise (D2, D3, D21, D22): a modal sheet that scrolls, with its own undo
// snackbar inside the sheet window.
@Composable
fun CustomiseSheet(state: SetupState.Found, extras: SetupExtras, actions: SetupActions, onCopyCommands: (String) -> Unit = {}) {
    val undo = rememberUndoSnackbarState()
    var why by remember { mutableStateOf(false) }
    CytBottomSheet({ actions.intent(SetupIntent.Open(null)) }, scrollable = false) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CustomiseContent(state, extras, actions, undo, onWhy = { why = true }, onCopyCommands = onCopyCommands)
            }
            UndoSnackbarHost(undo, Modifier.align(Alignment.BottomCenter))
        }
    }
    if (why) CytBottomSheet({ why = false }) { WhyContent(state) }
}

@Composable
internal fun ColumnScope.CustomiseContent(
    state: SetupState.Found,
    extras: SetupExtras,
    actions: SetupActions,
    undo: UndoSnackbarState,
    onWhy: () -> Unit,
    onCopyCommands: (String) -> Unit,
    initiallyOpen: List<String>? = null,
) {
    val summary = state.plan.summary
    val total = summary.groups.sumOf { it.total }
    val off = summary.switchOffCount
    val custom = state.level == Level.CUSTOM
    val keptText = stringResource(R.string.customise_snackbar_kept)
    val offText = stringResource(R.string.customise_snackbar_off)
    // The configuration is the observable source of the app's locale; the locale list is never empty.
    val locale = LocalConfiguration.current.locales[0]
    SheetHeader(
        stringResource(R.string.customise_title),
        trailing = rememberEmphasis(msg(R.string.customise_live, "total" to total, "off" to off), "$off"),
        subtitle = stringResource(R.string.customise_nothing_deleted),
    )
    // "We keep these" holds the protected rows that stay on; a protected row that is off is part of
    // the home screen switch and stays in its group, shown Off with nothing to flip. A locked unsafe
    // row gets its own explicit per-package unlock.
    val protectedRows = summary.groups.flatMap { g -> g.rows.filter { it.kept() } }
    val lockedUnsafeRows = summary.groups.flatMap { g -> g.rows.filter { it.unsafeLocked } }
    val groups = summary.groups.map { g -> g.copy(rows = g.rows.filterNot { it.kept() || it.unsafeLocked }) }.filter { it.rows.isNotEmpty() }
    // The first group opens; the others wait collapsed until tapped (DESIGN-SYSTEM 8.4, mockup 08).
    // Groups keep their order: an opened group expands where it was tapped, and the closed groups
    // around it stay in cards above and below it (device test 2026-10-20: it jumped to the top).
    var open by rememberSaveable { mutableStateOf(initiallyOpen ?: listOfNotNull(groups.firstOrNull()?.id)) }
    // Runs of closed groups between the open ones, in list order.
    val segments = mutableListOf<List<GroupSummary>>()
    for (g in groups) {
        val last = segments.lastOrNull()
        if (g.id !in open && last != null && last.first().id !in open) segments[segments.lastIndex] = last + g else segments += listOf(g)
    }
    for (seg in segments) key(seg.first().id) {
        val g = seg.first()
        if (g.id in open) {
            GroupSection(g, custom, onCollapse = { open = open - g.id }) { row ->
                actions.intent(SetupIntent.Keep(row.pkg, keep = row.off))
                val text = android.icu.text.MessageFormat(if (row.off) keptText else offText, locale).format(mapOf("name" to row.friendlyName))
                undo.show(text) { actions.intent(SetupIntent.Keep(row.pkg, keep = !row.off)) }
            }
        } else {
            CollapsedGroupsCard(seg.map { c -> DiffGroup(c.id, c.title, c.rows.map { it.toItem(locale.language == "ar") }) }, { open = open + it.key }, Modifier.padding(top = 10.dp))
        }
    }
    if (lockedUnsafeRows.isNotEmpty()) {
        val arabic = locale.language == "ar"
        Overline(stringResource(R.string.customise_unsafe_title), Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))
        ListGroup {
            lockedUnsafeRows.forEachIndexed { i, row ->
                if (i > 0) ListDivider()
                ListRow(
                    title = row.friendlyName,
                    subtitle = row.desc(arabic),
                    trailing = {
                        SecondaryButton(
                            stringResource(R.string.customise_unsafe_unlock),
                            { actions.intent(SetupIntent.UnlockUnsafe(row.pkg)) },
                        )
                    },
                )
            }
        }
    }
    if (protectedRows.isNotEmpty()) {
        ProtectedGroupSection(stringResource(R.string.customise_protected_title), protectedRows.map { it.toItem(locale.language == "ar") }, onWhy, Modifier.padding(top = 16.dp), showPackageNames = custom)
    }
    Overline(stringResource(R.string.customise_group_home), Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))
    ListGroup {
        val inDock = extras.dock.take(extras.dockColumns).joinToString(", ") { it.name }
        val below = (extras.dock.size - extras.dockColumns).coerceAtLeast(0)
        val dockRow = when {
            extras.dock.isEmpty() -> stringResource(R.string.customise_dock_row_empty)
            below > 0 -> msg(R.string.customise_dock_row_rows, "names" to inDock, "count" to below,
                "rows" to (below + extras.dockColumns - 1) / extras.dockColumns.coerceAtLeast(1))
            else -> msg(R.string.customise_dock_row, "names" to inDock)
        }
        ListRow(dockRow, onClick = { actions.intent(SetupIntent.Open(Sheet.DOCK)) })
        ListDivider()
        val theme = extras.themes.firstOrNull { it.id == extras.draft?.themeId }?.name ?: stringResource(R.string.theme_default)
        ListRow(msg(R.string.customise_look_row, "theme" to theme), onClick = { actions.intent(SetupIntent.Open(Sheet.THEME)) })
    }
    if (custom) {
        // RFC-CURTAIN-1: Custom only, on by default; Simple always shows the progress on the TV.
        Overline(stringResource(R.string.customise_group_tv), Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))
        ListGroup {
            SwitchRow(
                stringResource(R.string.customise_show_on_tv), extras.draft?.curtain ?: true,
                { actions.intent(SetupIntent.ShowOnTv(it)) }, subtitle = stringResource(R.string.customise_show_on_tv_note),
            )
        }
    }
    Overline(stringResource(R.string.customise_group_afterwards), Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))
    ListGroup {
        SwitchRow(
            stringResource(R.string.customise_keep_debugging), extras.draft?.keepDebuggingOn == true,
            { actions.intent(SetupIntent.KeepDebuggingOn(it)) }, subtitle = stringResource(R.string.customise_keep_debugging_warning), warning = true,
        )
    }
    Overline(stringResource(R.string.customise_group_commands), Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp))
    Body(stringResource(R.string.customise_commands_intro), Modifier.padding(start = 4.dp))
    MonospaceBlock(
        extras.commands, Modifier.padding(top = 8.dp),
        copyLabel = stringResource(R.string.customise_copy_commands), onCopy = { onCopyCommands(extras.commands.joinToString("\n")) },
    )
}

// Safety tiers (v3): the plan list shows each row's tier; a locked unsafe row has
// nothing to flip (the planner keeps it on until it is explicitly unlocked).
private fun RowSummary.desc(arabic: Boolean) =
    listOfNotNull(description.ifEmpty { null }, safetyTier?.label(arabic)).joinToString(" · ")

private fun RowSummary.toItem(arabic: Boolean): DiffItem =
    DiffItem(pkg.value, friendlyName, desc(arabic), pkg.value, off, fixed = (protected && off) || unsafeLocked)

// A protected row that stays on: the "We keep these" group (locked unsafe rows have their own section).
private fun RowSummary.kept() = protected && !off && !unsafeLocked

// A group of the full list: all rows when there are six or fewer, otherwise four and "Show n more".
@Composable
private fun GroupSection(g: GroupSummary, custom: Boolean, onCollapse: () -> Unit, onToggle: (RowSummary) -> Unit) {
    var expanded by rememberSaveable(g.id) { mutableStateOf(false) }
    val visible = if (expanded || g.rows.size <= 6) g.rows.size else 4
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    DiffGroupSection(
        DiffGroup(g.id, g.title, g.rows.map { it.toItem(arabic) }),
        onToggle = { item -> g.rows.firstOrNull { it.pkg.value == item.key && !it.protected }?.let(onToggle) },
        modifier = Modifier.padding(top = 16.dp), showPackageNames = custom, visibleCount = visible, onShowMore = { expanded = true },
        onCollapse = onCollapse,
    )
}

// "Why?" on the protected group: one reason per row.
@Composable
internal fun WhyContent(state: SetupState.Found) {
    SheetHeader(stringResource(R.string.customise_protected_why_title))
    state.plan.summary.groups.flatMap { g -> g.rows.filter { it.kept() } }.forEach { r ->
        Text(r.friendlyName, Modifier.padding(top = 16.dp), color = CytTheme.colors.textPrimary, style = CytTheme.type.titleMedium)
        Body(r.whyProtected ?: r.description, Modifier.padding(top = 4.dp))
    }
}

// S3b Your dock: the dock and the rows under it (DockEditor). Hold and drag to reorder; the up and
// down buttons stay for motor access (UX 7.1). Done hands back the one ordered list.
@Composable
fun DockSheet(current: List<AppChoice>, apps: List<AppChoice>, columns: Int, onDone: (List<PackageName>) -> Unit, onDismiss: () -> Unit) {
    val state = remember(current, columns) { DockEditorState(current.map { it.toDockApp() }, columns) }
    val scroll = rememberScrollState()
    val undo = rememberUndoSnackbarState()
    CytBottomSheet(onDismiss, scrollable = false) {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.verticalScroll(scroll)) {
                DockContent(state, apps, onDone = { onDone(state.apps.map { PackageName(it.key) }) }, scroll, undo)
            }
            UndoSnackbarHost(undo, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
internal fun DockContent(state: DockEditorState, apps: List<AppChoice>, onDone: () -> Unit, scroll: ScrollState? = null, undo: UndoSnackbarState? = null) {
    SheetHeader(stringResource(R.string.dock_title), subtitle = msg(R.string.dock_body, "count" to state.columns))
    DockEditor(state, remember(apps) { apps.map { it.toDockApp() } }, scroll = scroll, undo = undo)
    PrimaryButton(stringResource(R.string.action_done), onDone, Modifier.padding(top = 20.dp), guardObscured = false) // 2.4: non-destructive setup sheet
}

internal fun AppChoice.toDockApp() = DockApp(pkg.value, name)

// The look picker (S3a "Look: Default >"): Default, Aurora, Six columns.
@Composable
internal fun ThemeContent(extras: SetupExtras, actions: SetupActions) {
    SheetHeader(stringResource(R.string.theme_title))
    // The same picker as M2 (ThemePicker with the preview tiles), so the look reads the same in
    // the wizard and on Manage (R4-W8). A tap here only changes the draft, so it is not guarded.
    val options = listOf(ThemeOption("default", stringResource(R.string.theme_default), stringResource(R.string.theme_default_desc), themeSwatch("default"))) +
        extras.themes.filter { it.id != "default" }.map {
            ThemeOption(it.id, themeName(it.id) ?: it.name, themeDescription(it.id) ?: it.description, themeSwatch(it.id))
        }
    ThemePicker(options, extras.draft?.themeId ?: "default", { actions.intent(SetupIntent.SetTheme(it.id)) }, Modifier.padding(top = 16.dp))
}

// The Arabic name of every theme we ship, as a resource id, so a screen outside the wizard (the
// theme credits in App settings) shows the same name the picker does from one table, not two.
fun themeNameRes(id: String): Int? = when (id) {
    "minimal" -> R.string.theme_minimal
    "onyx" -> R.string.theme_onyx
    "six-columns" -> R.string.theme_six_columns
    "dock-glass" -> R.string.theme_dock_glass
    "aurora" -> R.string.theme_aurora
    "glass" -> R.string.theme_glass
    "cinematic" -> R.string.theme_cinematic
    "orba" -> R.string.theme_orba
    "red-rain" -> R.string.theme_red_rain
    "ruska" -> R.string.theme_ruska
    "dussehra" -> R.string.theme_dussehra
    "blocky" -> R.string.theme_blocky
    "glass-gallery" -> R.string.theme_glass_gallery
    "ridgelines" -> R.string.theme_ridgelines
    "scenes" -> R.string.theme_scenes
    "retro" -> R.string.theme_retro
    "weeb" -> R.string.theme_weeb
    "ambient-glass" -> R.string.theme_ambient_glass
    "stockholm" -> R.string.theme_stockholm
    "sweden" -> R.string.theme_sweden
    "storm" -> R.string.theme_storm
    "twilight" -> R.string.theme_twilight
    "istanbul" -> R.string.theme_istanbul
    "istanbul_v2" -> R.string.theme_istanbul_v2
    "midnight-glass" -> R.string.theme_midnight_glass
    "nature-calm" -> R.string.theme_nature_calm
    "aerial" -> R.string.theme_aerial
    "diwali" -> R.string.theme_diwali
    "halloween" -> R.string.theme_halloween
    "christmas" -> R.string.theme_christmas
    "new-year" -> R.string.theme_new_year
    "family" -> R.string.theme_family
    else -> null
}

@Composable
private fun themeName(id: String): String? {
    val res = themeNameRes(id) ?: return null
    return stringResource(res)
}

@Composable
private fun themeDescription(id: String): String? = when (id) {
    "minimal" -> stringResource(R.string.theme_minimal_desc)
    "onyx" -> stringResource(R.string.theme_onyx_desc)
    "six-columns" -> stringResource(R.string.theme_six_columns_desc)
    "dock-glass" -> stringResource(R.string.theme_dock_glass_desc)
    "aurora" -> stringResource(R.string.theme_aurora_desc)
    "glass" -> stringResource(R.string.theme_glass_desc)
    "cinematic" -> stringResource(R.string.theme_cinematic_desc)
    "orba" -> stringResource(R.string.theme_orba_desc)
    "red-rain" -> stringResource(R.string.theme_red_rain_desc)
    "ruska" -> stringResource(R.string.theme_ruska_desc)
    "dussehra" -> stringResource(R.string.theme_dussehra_desc)
    "blocky" -> stringResource(R.string.theme_blocky_desc)
    "glass-gallery" -> stringResource(R.string.theme_glass_gallery_desc)
    "ridgelines" -> stringResource(R.string.theme_ridgelines_desc)
    "scenes" -> stringResource(R.string.theme_scenes_desc)
    "retro" -> stringResource(R.string.theme_retro_desc)
    "weeb" -> stringResource(R.string.theme_weeb_desc)
    "ambient-glass" -> stringResource(R.string.theme_ambient_glass_desc)
    "stockholm" -> stringResource(R.string.theme_stockholm_desc)
    "sweden" -> stringResource(R.string.theme_sweden_desc)
    "storm" -> stringResource(R.string.theme_storm_desc)
    "twilight" -> stringResource(R.string.theme_twilight_desc)
    "istanbul" -> stringResource(R.string.theme_istanbul_desc)
    "istanbul_v2" -> stringResource(R.string.theme_istanbul_v2_desc)
    "midnight-glass" -> stringResource(R.string.theme_midnight_glass_desc)
    "nature-calm" -> stringResource(R.string.theme_nature_calm_desc)
    "aerial" -> stringResource(R.string.theme_aerial_desc)
    "diwali" -> stringResource(R.string.theme_diwali_desc)
    "halloween" -> stringResource(R.string.theme_halloween_desc)
    "christmas" -> stringResource(R.string.theme_christmas_desc)
    "new-year" -> stringResource(R.string.theme_new_year_desc)
    "family" -> stringResource(R.string.theme_family_desc)
    else -> null
}

// S4a Making it clean: narration, live thumbnail, the quiet "Stop and undo" (UX 4a, D18, D32).
@Composable
fun WorkingScreen(state: SetupState.Working, extras: SetupExtras, actions: SetupActions, modifier: Modifier = Modifier) {
    val run = state.run
    // "Stop and undo" asks first; the run carries on until the answer is yes.
    var asking by rememberSaveable { mutableStateOf(false) }
    ScreenScaffold(
        Glow.Tv, modifier,
        topBar = { TopBar(extras) },
        bottomBar = {
            ActionColumn {
                TertiaryButton(
                    stringResource(if (extras.rollingBack) R.string.working_stopping else R.string.working_stop), { asking = true },
                    quiet = !extras.highlightStop, enabled = !extras.rollingBack,
                )
            }
        },
    ) {
        ProgressNarration(stringResource(R.string.working_title), run.percent, run.narration.toLines(), Modifier.padding(top = 8.dp))
        if (extras.rollingBack) StatusLine(stringResource(R.string.working_putting_back), Modifier.padding(start = 4.dp, top = 16.dp))
        TvThumbnail(
            rememberPng(state.thumbnail ?: run.thumbnail), stringResource(R.string.working_thumbnail_cd), Modifier.padding(top = 20.dp),
            label = stringResource(R.string.working_thumbnail_caption),
        )
        Body(stringResource(R.string.working_keep_on), Modifier.padding(start = 4.dp, top = 16.dp))
    }
    ConfirmSheetFor(if (asking && !extras.rollingBack) Confirmations.stopAndUndo else null,
        onConfirm = { asking = false; actions.intent(SetupIntent.StopAndUndo) }, onCancel = { asking = false })
}

// The engine's five line states on the design system's four: a step that did not work is shown as
// skipped (it is named on Done, UX 4.14).
private fun List<tv.cleanyour.core.engine.NarrationLine>.toLines(): List<NarrationLine> = mapIndexed { i, l ->
    NarrationLine(
        "$i:${l.text}", l.text,
        when (l.state) {
            EngineNarration.DOING -> NarrationState.DOING
            EngineNarration.DONE -> NarrationState.DONE
            EngineNarration.UPCOMING -> NarrationState.UPCOMING
            EngineNarration.SKIPPED, EngineNarration.FAILED -> NarrationState.SKIPPED
        },
    )
}

// S4b Can you see it? (DESIGN-SYSTEM 8.6, D23): the ring counts down from the engine's deadline;
// the ring itself tells TalkBack at 60, 30 and 10 seconds.
@Composable
fun CheckScreen(state: SetupState.Check, extras: SetupExtras, actions: SetupActions, modifier: Modifier = Modifier, nowMs: () -> Long = System::currentTimeMillis) {
    val run = state.run
    var now by remember { mutableLongStateOf(nowMs()) }
    // Ticks once a second until the deadline; a clock that stands still (tests) stops the loop.
    LaunchedEffect(run.deadlineMs) {
        while (now < run.deadlineMs) {
            delay(1_000)
            val t = nowMs()
            if (t == now) break
            now = t
        }
    }
    val remaining = (run.deadlineMs - now).coerceAtLeast(0)
    val total = run.section.confirmWindowMs.coerceAtLeast(1)
    val shot = rememberPng(state.thumbnail ?: run.thumbnail)
    val locale = LocalConfiguration.current.locales[0]
    // "Netflix, YouTube, Prime Video and Live TV" in the person's language: the dock's own apps,
    // the ones along the bottom (the rows under it are not in the sentence).
    val inDock = state.dockNames.take(extras.dockColumns)
    val names = remember(inDock, locale) { android.icu.text.ListFormatter.getInstance(locale).format(inDock) }
    val dock = if (inDock.isEmpty()) stringResource(R.string.check_dock_sentence_empty)
    else msg(R.string.check_dock_sentence, "dock" to names)
    ScreenScaffold(Glow.Tv, modifier, scrollable = false, topBar = { TopBar(extras) }) {
        CountdownConfirm(
            overline = stringResource(R.string.check_overline),
            title = stringResource(R.string.check_title),
            thumbnail = shot,
            thumbnailDescription = msg(R.string.check_thumbnail_cd, "count" to inDock.size),
            sentence = dock + " " + stringResource(R.string.check_thumbnail_note),
            instruction = stringResource(R.string.check_press_home),
            liveCheck = stringResource(R.string.check_live_ok),
            liveCheckPassed = run.homeCheck == true,
            remainingMs = remaining, totalMs = total,
            timeoutSentence = stringResource(R.string.check_countdown_text),
            yesLabel = stringResource(R.string.check_yes), noLabel = stringResource(R.string.check_no),
            onYes = { actions.intent(SetupIntent.YesISeeIt) }, onNo = { actions.intent(SetupIntent.NoPutItBack) },
            noThumbnailSentence = dock + " " + stringResource(R.string.check_no_thumbnail_note),
        )
    }
}

// The stops worth a report: a step the TV refused, an install that failed, a probe that failed, a run
// cut off by the app closing, and the old home screen put back after a lost connection. The cards
// whose own button already opens the report (home screen unknown, "Something looked wrong", "Help
// me") are not in it.
private val REPORT_CASES = setOf(StopCase.STEP_FAILED, StopCase.INSTALL_FAILED, StopCase.PROBE_FAILED, StopCase.RESUME_AFTER_DEATH, StopCase.HOME_PUT_BACK)

// The home cases: their card offers "Show details" with the run's lines (D21).
private val HOME_CASES = setOf(
    StopCase.HOME_SETUPWRAITH, StopCase.HOME_OTHER_LAUNCHER, StopCase.HOME_UNKNOWN, StopCase.HOME_USER_SAID_NO,
    StopCase.HOME_TIMED_OUT, StopCase.UNDONE, StopCase.HOME_PUT_BACK,
)

// S4c, S4d, S4e: stop cards with a grey icon and the way out on the card (UX 4).
@Composable
fun StoppedScreen(state: SetupState.Stopped, extras: SetupExtras, actions: SetupActions, modifier: Modifier = Modifier, onReport: () -> Unit = {}) {
    val c = state.card
    var details by rememberSaveable { mutableStateOf(false) }
    // "Stop here" and "Undo what we did" ask first (Confirmations); the others act at once.
    var asking by rememberSaveable(c.case) { mutableStateOf<StopAction?>(null) }
    fun act(action: StopAction) {
        if (Confirmations.forStopAction(c.case, action) != null) asking = action else actions.intent(SetupIntent.StopAction(action))
    }
    ScreenScaffold(Glow.Tv, modifier, topBar = { TopBar(extras) }) {
        val body = if (c.case == StopCase.CONNECTION_LOST && extras.reconnect == Reconnect.GAVE_UP) stringResource(R.string.stop_connection_lost_gone_body) else c.body
        StopCard(
            c.title, body, Modifier.padding(top = 24.dp),
            primaryLabel = c.primary, onPrimary = { act(StopAction.PRIMARY) },
            secondaryLabel = c.secondary, onSecondary = { act(StopAction.SECONDARY) },
            tertiaryLabel = c.tertiary, onTertiary = { act(StopAction.TERTIARY) },
            detailsLabel = if (c.case in HOME_CASES && extras.commands.isNotEmpty()) stringResource(R.string.stop_show_details) else null, onDetails = { details = true },
            busyText = when {
                c.case == StopCase.CONNECTION_LOST && extras.reconnect == Reconnect.TRYING -> stringResource(R.string.stop_connection_lost_reconnecting)
                extras.rollingBack -> stringResource(R.string.stop_home_wait_hint)
                else -> null
            },
            primaryGuarded = c.case.primaryActs(),
            secondaryGuarded = c.case.secondaryActs(),
            tertiaryGuarded = c.case.tertiaryActs(),
        )
        if (c.case == StopCase.CONNECTION_LOST && extras.reconnect == Reconnect.BACK) {
            Banner(stringResource(R.string.stop_connection_lost_back), BannerTone.SUCCESS, Modifier.padding(top = 16.dp))
        }
        // 0.3.2 B2: a stop the person did not cause offers the report preview under the card.
        if (c.case in REPORT_CASES) {
            TertiaryButton(stringResource(R.string.stop_report), onReport, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
        }
        // 2.2.1: a read or plan that failed does not lock the person out of the app's other tools.
        if (c.case == StopCase.PROBE_FAILED && extras.canSkipClean) {
            SkipCleanButton({ actions.intent(SetupIntent.SkipClean) }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
        }
    }
    if (details) CytBottomSheet({ details = false }) { DetailsContent(extras.commands) }
    val pending = asking
    ConfirmSheetFor(pending?.let { Confirmations.forStopAction(c.case, it) },
        onConfirm = { asking = null; pending?.let { actions.intent(SetupIntent.StopAction(it)) } }, onCancel = { asking = null })
}

@Composable
internal fun DetailsContent(lines: List<String>) {
    SheetHeader(stringResource(R.string.stop_show_details))
    MonospaceBlock(lines, Modifier.padding(top = 16.dp))
}

// S5 Done (D7, D24, D31, UX 4.8 restart flow).
@Composable
fun DoneScreen(state: SetupState.Done, extras: SetupExtras, actions: SetupActions, modifier: Modifier = Modifier) {
    val s = state.summary
    val locale = LocalConfiguration.current.locales[0]
    val finishing = extras.finishing
    ScreenScaffold(
        Glow.Done, modifier,
        topBar = { TopBar(extras) },
        bottomBar = {
            PrimaryButton(
                when (finishing) { Finishing.SWITCHING -> stringResource(R.string.done_finishing); Finishing.DONE -> stringResource(R.string.done_finished); null -> stringResource(R.string.done_finish) },
                { actions.intent(SetupIntent.Finish) }, loading = finishing == Finishing.SWITCHING, enabled = finishing == null,
                guardObscured = false, // 2.4: non-destructive navigation to manage
            )
        },
    ) {
        val doneCd = stringResource(R.string.done_hero_cd)
        Box(Modifier.padding(top = 16.dp, start = 6.dp).semantics { contentDescription = doneCd }) { GlassCheckMark() }
        // Issue #15: a run that changed nothing says so, never "Your TV is ready" over "0 things".
        val nothing = extras.doneNothing
        ScreenTitle(stringResource(if (nothing) R.string.done_title_nothing else R.string.done_title), Modifier.padding(top = 22.dp), size = TitleSize.DISPLAY)
        val lead = when {
            // "We weren't sure about anything" only when nothing was planned on a TV without an exact list.
            nothing -> stringResource(when {
                extras.doneNothingWhy == NothingWhy.KEPT_ON -> R.string.done_body_nothing_kept
                extras.doneNothingWhy == NothingWhy.STOPPED -> R.string.done_body_nothing_stopped
                extras.unknownModel -> R.string.done_body_nothing_unknown
                else -> R.string.done_body_nothing
            })
            s.homeScreenOn -> msg(R.string.done_body, "count" to s.switchedOff)
            else -> msg(R.string.done_body_no_home, "count" to s.switchedOff)
        }
        Lead(lead, Modifier.padding(top = 8.dp))
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CheckLine(msg(R.string.done_restore_saved, "date" to dateTime(s.restorePointAtMs, locale)))
            CheckLine(
                stringResource(if (finishing == Finishing.DONE) R.string.done_finished else R.string.done_debug_note),
                state = if (finishing == Finishing.SWITCHING) CheckState.PENDING else CheckState.DONE,
            )
        }
        for (name in extras.doneKept) Body(msg(R.string.kept_tv_input, "name" to name), Modifier.padding(start = 4.dp, top = 12.dp))
        when {
            s.skipped.size == 1 -> Body(msg(R.string.done_skipped, "name" to s.skipped.single()), Modifier.padding(start = 4.dp, top = 12.dp))
            s.skipped.size > 1 -> Body(msg(R.string.done_skipped_many, "count" to s.skipped.size), Modifier.padding(start = 4.dp, top = 12.dp))
        }
        // Nothing changed, so there is nothing a restart could check.
        if (!nothing) RestartCard(state, extras, actions)
        extras.card?.takeIf { it.case == StopCase.NOT_BACK_AFTER_RESTART }?.let { c ->
            // The card is the news: scroll it into view when it appears instead of leaving it
            // under the pinned Finish (R4-W8).
            val bring = remember { BringIntoViewRequester() }
            // The request waits for the card's first placement: a request made before layout is a no-op.
            var placed by remember(c.case) { mutableStateOf(false) }
            LaunchedEffect(placed) { if (placed) bring.bringIntoView() }
            StopCard(
                c.title, c.body, Modifier.padding(top = 10.dp).bringIntoViewRequester(bring).onGloballyPositioned { placed = true },
                primaryLabel = c.primary, onPrimary = { actions.intent(SetupIntent.StopAction(StopAction.PRIMARY)) },
                secondaryLabel = c.secondary, onSecondary = { actions.intent(SetupIntent.StopAction(StopAction.SECONDARY)) },
                primaryGuarded = c.case.primaryActs(),
            )
        }
        ListGroup(Modifier.padding(top = 10.dp)) {
            // STORES-PLAN 1: the Play build has no add-ons, so Done offers no card to add.
            if (extras.addOns) {
                ListRow(stringResource(R.string.done_add_card_title), subtitle = stringResource(R.string.done_add_card_body), onClick = { actions.intent(SetupIntent.AddCard) })
                ListDivider()
            }
            ListRow(stringResource(R.string.done_note_title), onClick = { actions.intent(SetupIntent.SaveRestoreNote) })
        }
        Gap(16.dp)
    }
}

// "Restart the TV to check it all sticks" with "Restart" (D24), then the UX 4.8 flow inline.
@Composable
private fun RestartCard(state: SetupState.Done, extras: SetupExtras, actions: SetupActions) {
    val r = state.restartState
    val title = stringResource(R.string.restart_card_title)
    val note = stringResource(if (state.summary.restartRecommended) R.string.restart_card_recommended else R.string.restart_card_optional)
    ListGroup(Modifier.padding(top = 18.dp), tone = GroupTone.RAISED) {
        when (r) {
            null, is RestartState.NotBack -> ListRow(
                title, subtitle = note,
                trailing = if (r == null) ({ SmallGlassButton(stringResource(R.string.restart_button), { actions.intent(SetupIntent.Restart) }) }) else null,
            )
            is RestartState.Restarting -> {
                ListRow(title, subtitle = stringResource(R.string.restart_intro), trailing = { Spinner() })
                if (extras.restartSlow) Body(stringResource(R.string.restart_slow), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
            }
            is RestartState.Back -> {
                ListRow(title)
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckLine(stringResource(R.string.restart_progress_home))
                    if (extras.restartReenabled > 0) CheckLine(msg(R.string.restart_came_back, "count" to extras.restartReenabled))
                    CheckLine(stringResource(R.string.restart_progress_good))
                }
            }
        }
    }
}

// 2.3 (cleanyourtv-app 797279c, #1222): a row the person can switch off in Customise, neither off
// nor protected (left on to ask, or kept by an earlier choice).
internal val tv.cleanyour.core.planner.PlanSummary.hasChoices: Boolean get() = groups.any { g -> g.rows.any { !it.off && !it.protected } }
