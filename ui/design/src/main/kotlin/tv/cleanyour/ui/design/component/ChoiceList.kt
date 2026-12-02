package tv.cleanyour.ui.design.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import tv.cleanyour.ui.design.icon.CytIcons
import tv.cleanyour.ui.design.theme.CytMotion
import tv.cleanyour.ui.design.theme.CytTheme
import tv.cleanyour.ui.design.theme.glass

// DESIGN-SYSTEM 5.1 "Glass highlight": one glass shape that slides between the options of a
// single-choice list on spring(0.58, 260), drawn behind the rows' content and only on the
// selected option, with the 3-ring outer glow. Under reduced motion it snaps.
// The unselected rows' plates (surface.1 with the outline) are drawn here too, in a layer under
// the glass, so the glass slides over every row on its way instead of passing behind the plate
// the row it left gets back (device test 2026-10-20). Rows themselves draw no background.
@Composable
fun HighlightColumn(
    count: Int,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    gap: Dp = 10.dp,
    row: @Composable (index: Int, selected: Boolean) -> Unit,
) {
    val reduced = CytTheme.reducedMotion
    val bounds = remember(count) { mutableStateListOf<Pair<Float, Float>?>().apply { repeat(count) { add(null) } } }
    val pos = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val height = remember { Animatable(0f) }
    var placed by remember { mutableStateOf(false) }
    val target = bounds.getOrNull(selectedIndex)
    LaunchedEffect(selectedIndex, target, reduced) {
        val t = target ?: return@LaunchedEffect
        if (!placed || reduced) {
            pos.snapTo(Offset(0f, t.first))
            height.snapTo(t.second)
            placed = true
        } else {
            coroutineScope {
                launch { pos.animateTo(Offset(0f, t.first), CytMotion.highlight) }
                launch { height.animateTo(t.second, CytMotion.highlightFloat) }
            }
        }
    }
    val density = LocalDensity.current
    val c = CytTheme.colors
    val shape = CytTheme.shapes.row
    Box(modifier.fillMaxWidth()) {
        for (i in 0 until count) key(i) {
            val plate by animateFloatAsState(if (i == selectedIndex) 0f else 1f, tween(if (reduced) 0 else 200), label = "plate")
            val b = bounds[i]
            if (b != null) {
                Box(
                    Modifier.offset { IntOffset(0, b.first.roundToInt()) }.fillMaxWidth()
                        .height(with(density) { b.second.toDp() })
                        .graphicsLayer { alpha = plate }
                        .background(c.surface1, shape).border(1.dp, c.outline, shape),
                )
            }
        }
        if (placed && selectedIndex in 0 until count) {
            Box(
                Modifier.offset { IntOffset(0, pos.value.y.roundToInt()) }.fillMaxWidth()
                    .height(with(density) { height.value.toDp() })
                    .glass(CytTheme.shapes.row, CytTheme.highlight),
            )
        }
        Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (i in 0 until count) {
                Box(Modifier.fillMaxWidth().onPlaced { bounds[i] = it.positionInParent().y to it.size.height.toFloat() }) {
                    row(i, i == selectedIndex)
                }
            }
        }
    }
}

@Immutable
data class ChoiceOption(val key: String, val title: String, val subtitle: String? = null, val icon: ImageVector? = CytIcons.Tv)

// Screen S1b "Which TV?": rows "Mi TV 4A / Living room · Android TV 9". Unselected rows sit on
// surface.1; the selected one is under the glass highlight with a check and text.primary.
@Composable
fun ChoiceList(options: List<ChoiceOption>, selectedKey: String?, onSelect: (ChoiceOption) -> Unit, modifier: Modifier = Modifier) {
    val selected = options.indexOfFirst { it.key == selectedKey }
    HighlightColumn(options.size, selected, modifier) { i, isSelected ->
        val o = options[i]
        ChoiceRow(o, isSelected) { onSelect(o) }
    }
}

@Composable
private fun ChoiceRow(option: ChoiceOption, selected: Boolean, onClick: () -> Unit) {
    val c = CytTheme.colors
    val shape = CytTheme.shapes.row
    val reduced = CytTheme.reducedMotion
    val titleColor by animateColorAsState(if (selected) c.textPrimary else c.textSecondary, tween(if (reduced) 0 else 200), label = "choiceTitle")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (option.icon != null) {
            IconTile(option.icon, tint = if (selected) c.textPrimary else c.textSecondary, fill = if (selected) c.textPrimary.copy(alpha = 0.10f) else c.surface3)
        }
        Column(Modifier.weight(1f)) {
            Text(option.title, color = titleColor, style = CytTheme.type.titleMedium)
            if (option.subtitle != null) Text(option.subtitle, color = if (selected) c.textSecondary else c.textTertiary, style = CytTheme.type.bodySmall)
        }
        if (selected) CytIcon(CytIcons.Check, null, tint = c.textPrimary)
    }
}

// A launcher theme: id, name, a one-line description and the colours its preview tile shows.
@Immutable
data class ThemeOption(val id: String, val name: String, val description: String, val swatch: List<Color>)

// The preview colours of the three launcher themes by id (background, glow, then dock tiles): a
// picture of the TV's theme (D-W7-5), not phone UI colours. Shared by S3a and M2 so the two
// pickers look the same (R4-W8). Unknown ids get the Default picture.
fun themeSwatch(id: String): List<Color> = when (id) {
    "aurora" -> listOf(Color(0xFF070A14), Color(0xFF1FA597), Color(0xFF0B5E57), Color(0xFF1D4FBF))
    "six-columns" -> listOf(Color.Black, Color(0xFFB9C2CC), Color(0xFF3B3B40), Color(0xFF76767D))
    "minimal" -> listOf(Color(0xFF0E0F12), Color(0xFF3A3F46), Color(0xFF23262B), Color(0xFF2E3238))
    "onyx" -> listOf(Color(0xFF0E0F12), Color(0xFF6E6E76), Color(0xFF1A1B1F), Color(0xFF232428))
    "dock-glass" -> listOf(Color(0xFF05070C), Color(0xFF7FA8C9), Color(0xFF141A24), Color(0xFF2A3644))
    "glass" -> listOf(Color(0xFF090C14), Color(0xFF57C6C0), Color(0xFF2B3A6B), Color(0xFF7C5CD6))
    "cinematic" -> listOf(Color(0xFF090C14), Color(0xFFD9B26A), Color(0xFF1B2230), Color(0xFF3C4A63))
    "orba" -> listOf(Color(0xFF000628), Color(0xFF38D2E8), Color(0xFF3A5BD9), Color(0xFF8A4BD6))
    "red-rain" -> listOf(Color(0xFF050304), Color(0xFFC23A3A), Color(0xFF2A1010), Color(0xFF7A1F1F))
    "ruska" -> listOf(Color(0xFF07080D), Color(0xFFD08A3E), Color(0xFF3A2A18), Color(0xFF6B4A22))
    "dussehra" -> listOf(Color(0xFF120809), Color(0xFFE0A028), Color(0xFF3A2410), Color(0xFF8A5A18))
    "blocky" -> listOf(Color(0xFF414756), Color(0xFF4E7885), Color(0xFF475B76), Color(0xFF1F1F1E))
    "glass-gallery" -> listOf(Color(0xFF08141F), Color(0xFF0F3144), Color(0xFF0C2131), Color(0xFF0E4254))
    "ridgelines" -> listOf(Color(0xFF0D0A1A), Color(0xFF4C3950), Color(0xFF976E79), Color(0xFF231C39))
    "scenes" -> listOf(Color(0xFF3A295C), Color(0xFF211C43), Color(0xFF613B71), Color(0xFFC0747D))
    "retro" -> listOf(Color(0xFF06131C), Color(0xFF9DA6AC), Color(0xFF3F6381), Color(0xFF143654))
    "weeb" -> listOf(Color(0xFF000000), Color(0xFF1F1108), Color(0xFF010000), Color(0xFF030201))
    "ambient-glass" -> listOf(Color(0xFF2A3431), Color(0xFF457DB2), Color(0xFF719CCA), Color(0xFF3E5560))
    "stockholm" -> listOf(Color(0xFF1E1E32), Color(0xFF0C0F1C), Color(0xFF3B334A), Color(0xFF604A61))
    "sweden" -> listOf(Color(0xFF2A3736), Color(0xFF0F1414), Color(0xFF212C2D), Color(0xFF4B664D))
    "storm" -> listOf(Color(0xFF7668B6), Color(0xFF322766), Color(0xFF030109), Color(0xFF140E33))
    "twilight" -> listOf(Color(0xFF1B284C), Color(0xFF2D3963), Color(0xFF0D1427), Color(0xFF434D81))
    "istanbul" -> listOf(Color(0xFF120C08), Color(0xFF1D110A), Color(0xFF28180C), Color(0xFF090706))
    "istanbul_v2" -> listOf(Color(0xFF252532), Color(0xFF14161F), Color(0xFF353751), Color(0xFF4E4864))
    "midnight-glass" -> listOf(Color(0xFF010006), Color(0xFF01010F), Color(0xFF100737), Color(0xFF2E197C))
    "nature-calm" -> listOf(Color(0xFF222B25), Color(0xFF3B4648), Color(0xFF6D757D), Color(0xFF999CA2))
    "aerial" -> listOf(Color(0xFF0D070A), Color(0xFF120D11), Color(0xFF070507), Color(0xFF211F23))
    "diwali" -> listOf(Color(0xFF391508), Color(0xFF78310C), Color(0xFF9C5217), Color(0xFFC06F24))
    "halloween" -> listOf(Color(0xFF1C1134), Color(0xFF0E0921), Color(0xFF090615), Color(0xFF140C2B))
    "christmas" -> listOf(Color(0xFF142237), Color(0xFF060C1E), Color(0xFF1C2B3E), Color(0xFF0F182B))
    "new-year" -> listOf(Color(0xFF29101A), Color(0xFF100A13), Color(0xFF5B2F34), Color(0xFF3A1C23))
    "family" -> listOf(Color(0xFF170903), Color(0xFF0B0401), Color(0xFF2C1007), Color(0xFF491C0C))
    else -> listOf(Color.Black, Color(0xFF5B6CFF), Color(0xFF2A2A2E), Color(0xFF3A86E8))
}

// The theme picker (S3a "Look", M2): a row per theme with a small preview of the home screen in the
// theme's colours, the name and one line; the glass highlight springs to the chosen one.
// guardObscured = true where a tap applies the theme to the TV at once (M2); the hint after a
// dropped tap shows under the list (rejectObscuredTouches).
@Composable
fun ThemePicker(options: List<ThemeOption>, selectedId: String?, onSelect: (ThemeOption) -> Unit, modifier: Modifier = Modifier, guardObscured: Boolean = false) {
    val selected = options.indexOfFirst { it.id == selectedId }
    Guarded(modifier, guardObscured) { outer, guard ->
        HighlightColumn(options.size, selected, outer) { i, isSelected ->
            val o = options[i]
            val c = CytTheme.colors
            val shape = CytTheme.shapes.row
            Row(
                Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(shape)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(o) }
                    .then(guard)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ThemeSwatch(o.swatch)
                Column(Modifier.weight(1f)) {
                    Text(o.name, color = if (isSelected) c.textPrimary else c.textSecondary, style = CytTheme.type.titleMedium)
                    Text(o.description, color = if (isSelected) c.textSecondary else c.textTertiary, style = CytTheme.type.bodySmall)
                }
                if (isSelected) CytIcon(CytIcons.Check, null, tint = c.textPrimary)
            }
        }
    }
}

// A tiny home screen: the theme's background with a glow and a dock of four tiles.
@Composable
private fun ThemeSwatch(colors: List<Color>) {
    val bg = colors.getOrElse(0) { Color.Black }
    val glow = colors.getOrElse(1) { Color(0xFF5B6CFF) }
    val tiles = colors.drop(2).ifEmpty { listOf(Color(0xFF2A2A2E)) }
    Box(
        Modifier.size(64.dp, 40.dp).clip(CytTheme.shapes.small)
            .background(Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), bg), center = Offset(18f, 14f), radius = 140f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CytTheme.shapes.small),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(Modifier.padding(5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(4) { k -> Box(Modifier.size(11.dp, 8.dp).background(tiles[k % tiles.size], androidx.compose.foundation.shape.RoundedCornerShape(2.dp))) }
        }
    }
}
