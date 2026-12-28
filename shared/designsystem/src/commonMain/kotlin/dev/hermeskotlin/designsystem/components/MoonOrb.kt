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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentGlow
import dev.hermeskotlin.designsystem.accentHigh
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.text
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** What the assistant's moon is doing. */
@Immutable
sealed interface MoonOrbState {
    /** Resting: lit as tonight's moon (or the phase given to [MoonOrb]). */
    data object Idle : MoonOrbState

    /** Working on a reply: a small satellite goes round the moon, behind it and before it. */
    data object Thinking : MoonOrbState

    /** Listening in a voice chat: the moon in total eclipse, its corona reaching out with [level] (0..1). */
    data class Listening(val level: Float = 0.5f) : MoonOrbState

    /** Speaking in a voice chat: the same eclipse, its corona burning brighter with [level] (0..1). */
    data class Speaking(val level: Float = 0.5f) : MoonOrbState

    /** Simply full. */
    data object Full : MoonOrbState
}

/**
 * The moon that stands for Hermes: the real one ([RealMoon]), lit as it is tonight (Settings › Real moon) or as a calm
 * crescent, [size] across. While Hermes works a satellite circles it; in a voice chat it goes dark and its corona
 * answers to the voice. The satellite's path and the corona draw outside [size]: leave room round it, a third of its
 * size for the path and up to its whole size for the corona, which has faded to almost nothing by then. Motion stops
 * with reduced motion and in battery saver ([lunaMotionAllowed]).
 *
 * [contentDescription] names it for screen readers (null: decorative). [craters] is kept for callers; the ground is the
 * Moon's own.
 */
@Composable
fun MoonOrb(
    size: Dp,
    state: MoonOrbState = MoonOrbState.Idle,
    modifier: Modifier = Modifier,
    phase: MoonPhase? = null,
    @Suppress("UNUSED_PARAMETER") craters: Boolean = true,
    contentDescription: String? = null,
) {
    val eclipsed = state is MoonOrbState.Listening || state is MoonOrbState.Speaking
    val shown = if (state is MoonOrbState.Full) MoonPhase.Full else phase ?: rememberShownMoon()
    val night = Theme[colors][groundColor].luminanceBelowHalf()
    val picture = if (eclipsed) null else rememberLunaPicture(moonPicture(shown, small = size <= 56.dp, day = !night), size)
    val ink = Theme[colors][if (night) text else accent]
    val core = Theme[colors][accentHigh]
    val warm = Theme[colors][accentGlow].copy(alpha = 1f)
    val glowing = LocalGlow.current
    val thinking = state is MoonOrbState.Thinking
    val turn: State<Float> = if (thinking && lunaMotionAllowed()) {
        rememberInfiniteTransition(label = "satellite").animateFloat(
            0f, 1f, infiniteRepeatable(tween(ORBIT_MILLIS, easing = LinearEasing), RepeatMode.Restart), label = "turn",
        )
    } else {
        // Still, it rests before the moon, low on the right.
        remember { mutableFloatStateOf(0.09f) }
    }
    val level = when (state) {
        is MoonOrbState.Listening -> state.level.coerceIn(0f, 1f)
        is MoonOrbState.Speaking -> state.level.coerceIn(0f, 1f)
        else -> 0f
    }
    val speaking = state is MoonOrbState.Speaking
    Canvas(
        modifier
            .size(size)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
    ) {
        val r = this.size.minDimension / 2
        if (eclipsed) {
            val strength = (if (speaking) 0.82f else 0.62f) + 0.38f * level
            val reach = (if (speaking) 0.75f else 0.55f) + 0.45f * level
            if (night) drawCorona(center, r, reach, strength, core, warm, Color.Black) else drawDarkMoon(r, ink, strength)
        } else {
            if (glowing && night) drawCircle(softLight(warm.fade(0.17f * shown.litFraction.toFloat()), center, r * GLOW_REACH, from = 0.94f / GLOW_REACH), radius = r * GLOW_REACH)
            if (thinking) drawSatellite(turn.value, r, ink, behind = true)
            drawMoon(picture, shown, day = !night)
            if (thinking) drawSatellite(turn.value, r, ink, behind = false)
        }
    }
}

/** How far the faint light round the moon goes, in its radii. It is stronger the fuller the moon is. */
private const val GLOW_REACH = 1.8f

/** An eclipse by day: an ink disc in rings that thin out with the voice. */
private fun DrawScope.drawDarkMoon(r: Float, ink: Color, strength: Float) {
    for (ring in 1..3) drawCircle(ink.fade(0.20f * strength / ring), radius = r * (1f + 0.16f * ring * strength), style = Stroke(1.dp.toPx()))
    drawCircle(ink, radius = r)
}

/** The half of the satellite's path [behind] the moon, or the half before it, and the satellite when it is on that half. */
private fun DrawScope.drawSatellite(turn: Float, r: Float, ink: Color, behind: Boolean) {
    val wide = r * 1.34f
    val tall = r * 0.42f
    val angle = turn * 2f * PI.toFloat()
    rotate(-18f) {
        drawArc(
            ink.fade(if (behind) 0.16f else 0.34f), startAngle = if (behind) 180f else 0f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(center.x - wide, center.y - tall), size = Size(wide * 2, tall * 2), style = Stroke(0.9.dp.toPx()),
        )
        if (sin(angle) < 0f == behind) {
            val at = Offset(center.x + wide * cos(angle), center.y + tall * sin(angle))
            drawCircle(ink.fade(if (behind) 0.6f else 1f), radius = (r * 0.13f).coerceIn(1.5.dp.toPx(), 5.dp.toPx()), center = at)
        }
    }
}

/**
 * The moon to show at rest: tonight's real one (worked out again every hour) while Settings › Real moon is on, else the
 * calm crescent.
 */
@Composable
fun rememberShownMoon(): MoonPhase {
    if (!LocalLunaSky.current.realMoon) return MoonPhase.CalmCrescent
    var now by remember { mutableStateOf(MoonPhase.at(lunaNowMillis())) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60 * 60 * 1000L)
            now = MoonPhase.at(lunaNowMillis())
        }
    }
    return now
}

/** The wall clock in epoch milliseconds, for tonight's moon ([MoonPhase.at]). */
expect fun lunaNowMillis(): Long

private const val ORBIT_MILLIS = 3_200
