package dev.hermeskotlin.ui.workspace

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageGutter

/** One word of a [WordLine]: what it's picked by ([key]), its [name], and how many things it holds (null: nothing to say). */
internal data class LineWord(val key: String, val name: String, val count: Int? = null)

/**
 * The parts of a page as one line of words in the serif ("To do 4, Running 2, Done"): the one shown in full ink, the
 * others quiet. The lanes of a board, the lists of a repository and the two faces of a vault are these. Words that don't
 * fit go on past the page's side; the picked one is brought to the margin, with the end of the word before it in sight.
 */
@Composable
internal fun WordLine(
    words: List<LineWord>,
    picked: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Where the first word starts. */
    gutter: Dp = PageGutter,
) {
    val scroll = rememberScrollState()
    val motion = lunaMotionAllowed()
    val at = words.indexOfFirst { it.key == picked }
    // Each word's width as laid out: what stands before the picked one, whichever way the line reads.
    val widths = remember(words.size) { mutableStateListOf<Int>().apply { repeat(words.size) { add(0) } } }
    val before = if (at > 0) widths.take(at).sum() else 0
    val peek = with(LocalDensity.current) { WORD_PEEK.roundToPx() }
    val shown = remember(words.size) { booleanArrayOf(false) }
    LaunchedEffect(before, scroll.maxValue) {
        if (scroll.maxValue == 0 || scroll.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        val to = (before - if (at > 0) peek else 0).coerceIn(0, scroll.maxValue)
        if (motion && shown[0]) scroll.animateScrollTo(to) else scroll.scrollTo(to)
        shown[0] = true
    }
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val hover = rememberHoverIndication(Theme[colors][text], shape)
    val style = Theme[typography][if (LocalDesktopLayout.current) section else heading]
    Row(
        modifier
            .fillMaxWidth()
            .fadeWhereMore(scroll, sideways = true)
            .horizontalScroll(scroll)
            .selectableGroup()
            .padding(horizontal = gutter - WORD_SIDE),
    ) {
        words.forEachIndexed { i, word ->
            Box(
                Modifier
                    .onSizeChanged { if (i < widths.size) widths[i] = it.width }
                    .heightIn(min = MinTouchTarget)
                    .clip(shape)
                    .handCursor()
                    .selectable(selected = i == at, interactionSource = null, indication = hover, role = Role.Tab, onClick = { onPick(word.key) })
                    .padding(horizontal = WORD_SIDE),
                contentAlignment = Alignment.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(word.name, style = style, color = Theme[colors][if (i == at) text else textMuted], singleLine = true, modifier = Modifier.alignByBaseline())
                    if (word.count != null) {
                        Text("${word.count}", style = Theme[typography][caption], color = Theme[colors][if (i == at) textTertiary else textMuted], singleLine = true, modifier = Modifier.alignByBaseline())
                    }
                }
            }
        }
    }
}

/** The room on either side of a word, which lights up with it. Two of them are the air between words. */
private val WORD_SIDE = 11.dp

/** How much of the word before the picked one stays in sight. */
private val WORD_PEEK = 36.dp
