package dev.hermeskotlin.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Two things on one line, [end] at its far end, their words on one baseline ([onBaseline]; else both in the middle).
 * Where they don't fit side by side (large text, a long language) [end] goes under [start], so that neither is cut short.
 */
@Composable
fun Beside(start: @Composable () -> Unit, end: @Composable () -> Unit, modifier: Modifier = Modifier, gap: Dp = 14.dp, onBaseline: Boolean = true) {
    Layout(contents = listOf(start, end), modifier = modifier) { (starts, ends), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val first = starts.firstOrNull()
        val second = ends.firstOrNull()
        val air = gap.roundToPx()
        val need = (first?.maxIntrinsicWidth(Constraints.Infinity) ?: 0) + (second?.maxIntrinsicWidth(Constraints.Infinity) ?: 0) + air
        val fits = !constraints.hasBoundedWidth || need <= constraints.maxWidth
        val tail = second?.measure(loose)
        val head = first?.measure(if (fits && tail != null && constraints.hasBoundedWidth) loose.copy(maxWidth = (constraints.maxWidth - tail.width - air).coerceAtLeast(0)) else loose)
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else need
        if (head == null || tail == null || tail.width == 0) {
            val height = maxOf(head?.height ?: 0, tail?.height ?: 0, constraints.minHeight)
            return@Layout layout(width, height) {
                head?.placeRelative(0, (height - head.height) / 2)
                tail?.placeRelative(width - tail.width, (height - tail.height) / 2)
            }
        }
        if (!fits) {
            val height = maxOf(head.height + tail.height, constraints.minHeight)
            return@Layout layout(width, height) {
                head.placeRelative(0, 0)
                tail.placeRelative(0, head.height)
            }
        }
        val headLine = head[FirstBaseline]
        val tailLine = tail[FirstBaseline]
        val level = onBaseline && headLine != AlignmentLine.Unspecified && tailLine != AlignmentLine.Unspecified
        val drop = if (level) headLine - tailLine else 0
        val height = maxOf(if (level) maxOf(head.height, tail.height + drop) else maxOf(head.height, tail.height), constraints.minHeight)
        layout(width, height) {
            val top = if (level) (height - head.height) / 2 else 0
            head.placeRelative(0, if (level) top else (height - head.height) / 2)
            tail.placeRelative(width - tail.width, if (level) top + drop else (height - tail.height) / 2)
        }
    }
}
