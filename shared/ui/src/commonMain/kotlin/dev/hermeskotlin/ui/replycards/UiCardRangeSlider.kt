package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.MinTouchTarget

/**
 * A value one sets by sliding: what it is, the value at the line's end, and under both a thin line with a moon to move
 * along it. It fills from where one starts to read.
 */
@Composable
internal fun UiCardRangeSlider(caption: String, shown: String, fraction: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    val currentChange by rememberUpdatedState(onChange)
    val track = Theme[colors][surface3]
    val lit = Theme[colors][if (enabled) accent else textMuted]
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(Modifier.fillMaxWidth()) {
        Beside(
            start = { CardQuiet(caption) },
            end = { Text(shown, style = cardRowStyle().tabularFigures(), color = Theme[colors][text]) },
            modifier = Modifier.fillMaxWidth(),
        )
        fun at(x: Float, width: Int): Float = (x / width).coerceIn(0f, 1f).let { if (mirrored) 1f - it else it }
        val control = if (!enabled) Modifier else Modifier
            .semantics { setProgress { currentChange(it.coerceIn(0f, 1f)); true } }
            .pointerInput(mirrored) { detectTapGestures { if (size.width > 0) currentChange(at(it.x, size.width)) } }
            .pointerInput(mirrored) {
                // Only sideways: a finger that scrolls the chat past the card moves nothing here.
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) currentChange(at(change.position.x, size.width))
                }
            }
        Canvas(Modifier.fillMaxWidth().height(MinTouchTarget).progressSemantics(fraction).then(control)) {
            val moon = 9.dp.toPx()
            val y = size.height / 2
            // The moon stays whole at both ends of the line.
            val along = moon + (size.width - 2 * moon) * fraction.coerceIn(0f, 1f)
            val x = if (mirrored) size.width - along else along
            val from = if (mirrored) size.width else 0f
            drawLine(track, Offset(0f, y), Offset(size.width, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            drawLine(lit, Offset(from, y), Offset(x, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(lit, moon, Offset(x, y))
        }
    }
}
