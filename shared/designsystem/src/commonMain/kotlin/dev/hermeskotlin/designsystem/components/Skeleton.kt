package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3

/**
 * A stand-in for content on its way: a bar a step off its card, with a slow neutral light crossing it. Screen readers
 * skip it; the screen says it's loading some other way. A plain bar with reduced motion or in battery saver.
 */
@Composable
fun Skeleton(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(Theme[radii][radiusXSmall])) {
    val (bar, light) = skeletonTones(
        Theme[colors][surface2],
        Theme[colors][surface3],
        night = Theme[colors][background].luminanceBelowHalf(),
    )
    val sweep by if (lunaMotionAllowed()) {
        rememberInfiniteTransition(label = "skeleton").animateFloat(
            initialValue = -1f,
            targetValue = SWEEP_PAST,
            animationSpec = infiniteRepeatable(tween(SWEEP_MILLIS, easing = LinearEasing), RepeatMode.Restart),
            label = "sweep",
        )
    } else {
        remember { mutableFloatStateOf(SWEEP_PAST) }
    }
    Box(
        modifier
            .clearAndSetSemantics {}
            .clip(shape)
            .drawWithCache {
                // The light is half as wide again as the bar and made once per size; each frame only moves it.
                val width = (size.width * 1.5f).coerceAtLeast(1f)
                val brush = Brush.horizontalGradient(listOf(bar, light, bar), startX = 0f, endX = width)
                onDrawBehind {
                    val at = size.width * (sweep - 1f)
                    translate(left = at) { drawRect(brush, topLeft = Offset(-at, 0f), size = size) }
                }
            },
    )
}

/**
 * A resting bar and the light that crosses it, always the lighter of the two. At night the bar is a faint pane and the
 * light the step above it; on paper the bar is a shade of ink and the light a weaker one.
 */
internal fun skeletonTones(surface2: Color, surface3: Color, night: Boolean): Pair<Color, Color> =
    if (night) surface2.fade(0.75f) to surface3.fade(0.9f) else surface3 to surface3.fade(0.45f)

/** Where the light has left the bar behind: the end of a sweep, and where it stays when it may not move. */
private const val SWEEP_PAST = 2f

private const val SWEEP_MILLIS = 2200
