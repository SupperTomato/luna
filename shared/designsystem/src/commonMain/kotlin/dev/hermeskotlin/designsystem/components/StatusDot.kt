package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.earthshine
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.moonDark
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning

enum class Status { Ok, Working, Warning, Error, Neutral }

/**
 * A state in words with its small moon before them, for a connection or something's health: full and lit when all is
 * well, half and cool while it is on its way, half in the warning's colour for something to look at, dark in the danger's
 * for what broke, and dark and quiet where there is nothing to report yet. The words say the state; the moon repeats it.
 * It sits level with the middle of the words' first line, however many lines or how large a font. What stands under the
 * words begins [StatusWordsStart] in.
 */
@Composable
fun StatusDot(status: Status, text: String, modifier: Modifier = Modifier) {
    val ink = when (status) {
        Status.Ok -> Theme[colors][accent]
        Status.Working -> Theme[colors][earthshine]
        Status.Warning -> Theme[colors][warning]
        Status.Error -> Theme[colors][danger]
        Status.Neutral -> Theme[colors][textTertiary]
    }
    val lit = when (status) {
        Status.Ok -> 1f
        Status.Working, Status.Warning -> 0.5f
        Status.Error, Status.Neutral -> 0f
    }
    // What isn't lit has to be found by its edge: a firm ring where something broke, a fine one where nothing is yet.
    val dark = if (status == Status.Error) ink.fade(BROKEN) else Theme[colors][moonDark]
    val rim = ink.fade(if (status == Status.Error) 1f else UNLIT_RIM)
    val style = Theme[typography][bodySmall]
    val overBaseline = with(LocalDensity.current) { (style.fontSize * HALF_SMALL_LETTER).roundToPx() }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(StatusWordsStart - MARK)) {
        Spacer(
            Modifier
                .alignBy { it.measuredHeight / 2 + overBaseline }
                .size(MARK)
                .drawWithCache {
                    val middle = Offset(size.width / 2, size.height / 2)
                    val line = RIM.toPx()
                    val r = (size.minDimension - line) / 2
                    val face = Path().apply { phase(lit, middle, r) }
                    onDrawBehind {
                        drawCircle(dark, r, middle)
                        drawCircle(rim, r, middle, style = Stroke(line))
                        if (lit > 0f) drawPath(face, ink)
                    }
                },
        )
        Text(text, style = style, color = Theme[colors][textSecondary], modifier = Modifier.alignByBaseline())
    }
}

/** How far in the words of a [StatusDot] begin, for a line that belongs under them. */
val StatusWordsStart = 20.dp

private val MARK = 12.dp
private val RIM = 1.25.dp
private const val UNLIT_RIM = 0.9f

/** The dark side of a moon that says something broke: a shade of its own colour, not the night's. */
private const val BROKEN = 0.28f

/** How far over the baseline the middle of a small letter is, of the font's size. */
private const val HALF_SMALL_LETTER = 0.27f
