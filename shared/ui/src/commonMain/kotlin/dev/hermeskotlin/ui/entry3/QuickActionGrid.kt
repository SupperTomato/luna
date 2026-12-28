package dev.hermeskotlin.ui.entry3

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.settings.lunaRowWords

/** One thing Hermes can do at once with what was shared or selected. */
internal class QuickAction(val icon: ImageVector, val words: String, val onClick: () -> Unit)

/**
 * [actions] on the bare sheet, two beside each other, each a mark and its words, as the menu's smaller pages stand. Where a
 * word would have to break they stand one under the other.
 */
@Composable
internal fun QuickActionGrid(actions: List<QuickAction>, modifier: Modifier = Modifier) {
    val longest = widestWord(actions.map { it.words })
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = PageCardSide)) {
        val columns = quickActionColumns(maxWidth, longest)
        Column(Modifier.fillMaxWidth()) {
            for (row in actions.chunked(columns)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CellGap), verticalAlignment = Alignment.CenterVertically) {
                    for (action in row) QuickActionCell(action, Modifier.weight(1f))
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** How many actions stand beside each other in [width] when the [longest] word on one may not break: two, or one. */
internal fun quickActionColumns(width: Dp, longest: Dp): Int =
    if ((width - CellGap) / 2 >= CellInset * 2 + GlyphSize + GlyphGap + longest) 2 else 1

@Composable
private fun QuickActionCell(action: QuickAction, modifier: Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button, onClick = action.onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = CellInset, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(GlyphGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(action.icon.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(GlyphSize))
        Text(action.words, style = lunaRowWords, color = Theme[colors][textColor], modifier = Modifier.weight(1f))
    }
}

/** How wide the longest word of [names] is in a cell's type. */
@Composable
private fun widestWord(names: List<String>): Dp {
    val measurer = rememberTextMeasurer()
    val style = lunaRowWords
    val density = LocalDensity.current
    return remember(measurer, style, density, names) {
        val widest = names.flatMap { it.split(' ') }.maxOfOrNull { measurer.measure(it, style = style, maxLines = 1, softWrap = false).size.width } ?: 0
        // A pixel over, for the rounding.
        with(density) { (widest + 1).toDp() }
    }
}

/** A cell's words stand on the sheet's margin and its light reaches the panes' side: the same two margins as a page's. */
private val CellInset = SheetGutter - PageCardSide
private val CellGap = 4.dp
private val GlyphSize = 24.dp
private val GlyphGap = 12.dp
