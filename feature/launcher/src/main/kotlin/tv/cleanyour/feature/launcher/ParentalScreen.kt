@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package tv.cleanyour.feature.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import tv.cleanyour.core.flows.HomeScreenState
import tv.cleanyour.core.flows.ParentalChoice
import tv.cleanyour.core.flows.ParentalWindow
import tv.cleanyour.ui.design.component.LinkRow
import tv.cleanyour.ui.design.component.ListDivider
import tv.cleanyour.ui.design.component.ListGroup
import tv.cleanyour.ui.design.component.ListRow
import tv.cleanyour.ui.design.component.PrimaryButton
import tv.cleanyour.ui.design.component.SheetHeader
import tv.cleanyour.ui.design.component.SwitchRow
import tv.cleanyour.ui.design.component.TertiaryButton
import tv.cleanyour.ui.design.theme.CytTheme
import java.util.Locale
import kotlin.math.roundToInt

// M2 Parental control sheet (RFC-PARENTAL-1): on/off, lock every app, the locked apps from the
// TV's own apps, and the allowed times as day chips and sliders (no typing numbers). The draft
// lives here; Save sends the whole choice to the TV as one config.json push. The PIN is set on
// the TV and never appears on this phone, which the note at the top says.
@Composable
internal fun ColumnScope.ParentalContent(state: HomeScreenState, onSave: (ParentalChoice) -> Unit) {
    var draft by remember(state.parental) { mutableStateOf(state.parental) }
    // The window being edited: its index in the draft (-1 for a new one) and its working copy.
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<ParentalWindow?>(null) }

    SheetHeader(stringResource(R.string.parental_title))
    Body(stringResource(R.string.parental_note), Modifier.padding(top = 8.dp))

    ListGroup(Modifier.padding(top = 16.dp)) {
        SwitchRow(
            stringResource(R.string.parental_enabled), draft.enabled,
            { draft = draft.copy(enabled = it) },
            subtitle = stringResource(R.string.parental_enabled_note),
        )
        ListDivider()
        SwitchRow(
            stringResource(R.string.parental_lock_every), draft.lockEveryApp,
            { draft = draft.copy(lockEveryApp = it) },
            subtitle = stringResource(R.string.parental_lock_every_note),
            enabled = draft.enabled,
        )
    }

    SectionLabel(stringResource(R.string.parental_locked_apps))
    Body(stringResource(R.string.parental_locked_apps_note), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp))
    // A locked app the TV no longer lists stays visible (by package name) so it can be unlocked.
    val missing = draft.lockedApps.filter { pkg -> state.apps.none { it.pkg == pkg } }
    if (state.apps.isEmpty() && missing.isEmpty()) {
        Body(stringResource(R.string.parental_no_apps), Modifier.padding(start = 4.dp, end = 4.dp))
    } else {
        ListGroup {
            val rows = state.apps.map { it.pkg to it.name } + missing.map { it to it.value }
            rows.forEachIndexed { i, (pkg, name) ->
                if (i > 0) ListDivider()
                SwitchRow(name, pkg in draft.lockedApps, { on ->
                    draft = draft.copy(lockedApps = if (on) draft.lockedApps + pkg else draft.lockedApps - pkg)
                }, enabled = draft.enabled && !draft.lockEveryApp)
            }
        }
    }

    SectionLabel(stringResource(R.string.parental_allowed_times))
    Body(stringResource(R.string.parental_allowed_times_note), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp))
    if (draft.schedule.isEmpty()) {
        Body(stringResource(R.string.parental_no_times), Modifier.padding(start = 4.dp, end = 4.dp))
    } else {
        ListGroup {
            draft.schedule.forEachIndexed { i, window ->
                if (i > 0) ListDivider()
                ListRow(
                    daysLabel(window),
                    subtitle = timeRange(window),
                    onClick = { editingIndex = i; editing = window },
                )
            }
        }
    }
    val window = editing
    if (window == null) {
        if (draft.schedule.size < ParentalChoice.MAX_WINDOWS) {
            LinkRow(stringResource(R.string.parental_add_time), onClick = {
                editingIndex = -1
                editing = ParentalWindow((1..7).toSet(), 16 * 60, 18 * 60)
            }, Modifier.padding(top = 8.dp))
        }
    } else {
        WindowEditor(
            window = window,
            isNew = editingIndex == -1,
            onChange = { editing = it },
            onDone = {
                val i = editingIndex ?: -1
                draft = draft.copy(
                    schedule = if (i >= 0) draft.schedule.mapIndexed { k, w -> if (k == i) window else w }
                    else draft.schedule + window,
                )
                editing = null; editingIndex = null
            },
            onRemove = {
                val i = editingIndex ?: -1
                if (i >= 0) draft = draft.copy(schedule = draft.schedule.filterIndexed { k, _ -> k != i })
                editing = null; editingIndex = null
            },
            onCancel = { editing = null; editingIndex = null },
        )
    }

    PrimaryButton(
        stringResource(R.string.parental_save),
        { onSave(draft.normalized()) },
        Modifier.padding(top = 20.dp),
        enabled = editing == null,
    )
}

// One allowed time: the days as chips, the start and end as sliders in quarter hours, so no
// number is ever typed. An end before the start crosses midnight (the launcher's reading), and
// the line under the sliders says so; the same start and end cannot be saved.
@Composable
private fun ColumnScope.WindowEditor(
    window: ParentalWindow,
    isNew: Boolean,
    onChange: (ParentalWindow) -> Unit,
    onDone: () -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    val dayNames = listOf(
        R.string.parental_day_mon, R.string.parental_day_tue, R.string.parental_day_wed,
        R.string.parental_day_thu, R.string.parental_day_fri, R.string.parental_day_sat,
        R.string.parental_day_sun,
    )
    ListGroup(Modifier.padding(top = 12.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(
                stringResource(R.string.parental_edit_time),
                color = CytTheme.colors.textPrimary, style = CytTheme.type.titleMedium,
            )
            FlowRow(
                Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                dayNames.forEachIndexed { i, id ->
                    val day = i + 1
                    FilterChip(
                        selected = day in window.days,
                        onClick = {
                            val days = if (day in window.days) window.days - day else window.days + day
                            if (days.isNotEmpty()) onChange(window.copy(days = days))
                        },
                        label = { Text(stringResource(id)) },
                    )
                }
            }
            TimeSlider(stringResource(R.string.parental_from), window.startMinute) {
                if (it != window.endMinute) onChange(window.copy(startMinute = it))
            }
            TimeSlider(stringResource(R.string.parental_until), window.endMinute) {
                if (it != window.startMinute) onChange(window.copy(endMinute = it))
            }
            if (window.endMinute < window.startMinute) {
                Body(stringResource(R.string.parental_crosses_midnight), Modifier.padding(top = 4.dp))
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TertiaryButton(stringResource(R.string.action_cancel), onCancel, quiet = true)
                if (!isNew) TertiaryButton(stringResource(R.string.parental_remove_time), onRemove)
                TertiaryButton(stringResource(R.string.action_done), onDone)
            }
        }
    }
}

@Composable
private fun TimeSlider(label: String, minute: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = CytTheme.colors.textSecondary, style = CytTheme.type.bodyMedium)
        Text(
            timeLabel(minute),
            color = CytTheme.colors.textPrimary,
            style = CytTheme.type.bodyMedium.copy(fontFeatureSettings = "tnum"),
        )
    }
    Slider(
        value = minute.toFloat(),
        onValueChange = { onChange((it / 15).roundToInt() * 15) },
        valueRange = 0f..1425f,
        steps = 94,   // quarter hours across the day
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun daysLabel(window: ParentalWindow): String {
    if (window.days.size == 7) return stringResource(R.string.parental_every_day)
    val dayNames = listOf(
        R.string.parental_day_mon, R.string.parental_day_tue, R.string.parental_day_wed,
        R.string.parental_day_thu, R.string.parental_day_fri, R.string.parental_day_sat,
        R.string.parental_day_sun,
    )
    val names = window.days.sorted().map { stringResource(dayNames[it - 1]) }
    return names.joinToString(if (isArabic()) "، " else ", ")
}

@Composable
private fun isArabic(): Boolean =
    androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "ar"

private fun timeLabel(minute: Int): String = String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)

// Kept left-to-right as one range even in Arabic, so "16:00 – 18:30" never reads backwards.
private fun timeRange(window: ParentalWindow): String =
    "\u2066${timeLabel(window.startMinute)} – ${timeLabel(window.endMinute)}\u2069"
