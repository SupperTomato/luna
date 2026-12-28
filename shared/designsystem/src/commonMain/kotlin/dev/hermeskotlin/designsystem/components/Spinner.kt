package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesignWords
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentLow
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import kotlin.math.PI
import kotlin.math.cos
import dev.hermeskotlin.designsystem.background as groundColor

/**
 * The one loader: a small moon going through its month, new to full and back, lit from the right as it waxes and from
 * the left as it wanes. A mark this small has to stand out to be seen, so on paper it takes the accent's shade
 * ([controlAccentLine]). It keeps going with reduced motion on: it is the only thing that says a screen is loading, and
 * nothing in it moves across the page.
 */
@Composable
fun Spinner(
    modifier: Modifier = Modifier.size(20.dp),
    color: Color = controlAccentLine(Theme[colors][groundColor], Theme[colors][accent], Theme[colors][accentLow], Theme[colors][accentText]),
) {
    val month = rememberInfiniteTransition(label = "spinner").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(MONTH_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "month",
    )
    val loading = LocalDesignWords.current.loading
    val face = remember { Path() }
    Canvas(modifier.semantics { contentDescription = loading }) {
        val at = month.value
        val lit = spinnerLit(at)
        val r = size.minDimension / 2 * 0.92f
        face.rewind()
        face.phase(lit, center, r, waning = at > 0.5f)
        rotate(-24f) { drawPhase(face, lit, color, color.fade(0.12f), r) }
    }
}

/** How much of the loader's moon is lit at [at] of its month (0 new, a half full, 1 new again). */
internal fun spinnerLit(at: Float): Float = (1f - cos(2f * PI.toFloat() * at)) / 2f

private const val MONTH_MILLIS = 2_600
