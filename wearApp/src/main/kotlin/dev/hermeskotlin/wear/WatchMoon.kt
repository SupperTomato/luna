package dev.hermeskotlin.wear

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The moon on a given day, as the phone's design system works it out (designsystem `MoonPhase`): its [litFraction]
 * (0 new, 1 full) and whether it is [waxing]. The watch has no design system, so the few lines it needs live here.
 */
internal data class WatchMoonPhase(val litFraction: Double, val waxing: Boolean) {

    /** Which of the [MoonPictures] shows this moon: from new (0) through full (8), a sixteenth of a month apart. */
    val picture: Int
        get() {
            val half = acos((1 - 2 * litFraction).coerceIn(-1.0, 1.0)) / (2 * PI)
            return ((if (waxing) half else 1 - half) * MoonPictures.size).roundToInt() % MoonPictures.size
        }

    companion object {
        /**
         * The moon at [epochMillis] (UTC), from the sun's and the moon's mean positions with the six largest periodic
         * terms (Meeus, Astronomical Algorithms, ch. 48–49): the same sum as the phone's, so both show one moon.
         */
        fun at(epochMillis: Long): WatchMoonPhase {
            val jd = epochMillis / 86_400_000.0 + 2_440_587.5
            val t = (jd - 2_451_545.0) / 36_525.0
            val d = deg(297.8501921 + 445_267.1114034 * t)
            val m = deg(357.5291092 + 35_999.0502909 * t)
            val mp = deg(134.9633964 + 477_198.8675055 * t)
            val i = 180 - d -
                6.289 * sinDeg(mp) + 2.100 * sinDeg(m) - 1.274 * sinDeg(2 * d - mp) -
                0.658 * sinDeg(2 * d) - 0.214 * sinDeg(2 * mp) - 0.110 * sinDeg(d)
            val elongation = deg(180 - i)
            return WatchMoonPhase((1 + cos(i * PI / 180)) / 2, elongation < 180)
        }

        private fun deg(x: Double): Double = ((x % 360) + 360) % 360

        private fun sinDeg(x: Double): Double = sin(x * PI / 180)
    }
}

/** Tonight's moon, worked out again every hour while it shows. */
@Composable
internal fun rememberTonightsMoon(): WatchMoonPhase {
    var now by remember { mutableStateOf(WatchMoonPhase.at(System.currentTimeMillis())) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60 * 60 * 1000L)
            now = WatchMoonPhase.at(System.currentTimeMillis())
        }
    }
    return now
}

/** The Moon in sixteen phases, new to new: small copies of the phone's pictures, lit from NASA's maps of its real ground. */
internal val MoonPictures = intArrayOf(
    R.drawable.moon_00, R.drawable.moon_01, R.drawable.moon_02, R.drawable.moon_03,
    R.drawable.moon_04, R.drawable.moon_05, R.drawable.moon_06, R.drawable.moon_07,
    R.drawable.moon_08, R.drawable.moon_09, R.drawable.moon_10, R.drawable.moon_11,
    R.drawable.moon_12, R.drawable.moon_13, R.drawable.moon_14, R.drawable.moon_15,
)

/**
 * The Moon itself in [phase], tonight's by default, as large as [modifier] makes it: for a page that has little else on
 * it. It leans as it does in a northern evening sky, as every moon in the app does.
 */
@Composable
internal fun RealMoon(modifier: Modifier = Modifier, phase: WatchMoonPhase = rememberTonightsMoon()) {
    Image(painterResource(MoonPictures[phase.picture]), contentDescription = null, modifier = modifier.rotate(MOON_LEAN))
}

/** The Moon in the Earth's shadow, in its own faint copper light: something waits for the user. */
@Composable
internal fun EclipsedMoon(modifier: Modifier = Modifier) {
    Image(
        painterResource(R.drawable.moon_eclipse),
        contentDescription = null,
        modifier = modifier
            .drawBehind {
                val reach = size.minDimension * 0.9f
                drawCircle(
                    Brush.radialGradient(
                        0f to Copper.copy(alpha = 0.5f), 0.54f to Copper.copy(alpha = 0.5f), 0.70f to Copper.copy(alpha = 0.21f),
                        0.86f to Copper.copy(alpha = 0.06f), 1f to Copper.copy(alpha = 0f), center = center, radius = reach,
                    ),
                    radius = reach,
                )
            }
            .rotate(MOON_LEAN),
    )
}

/** What the small moon at the end of a line says. [lit] is how much of it is, so that it reads without colour too. */
internal enum class MoonState(val lit: Float) {
    /** Picked: the chat the watch talks in, the gateway in use. */
    Lit(1f),

    /** Under way: Hermes works there, or a call is on. */
    Working(0.5f),

    /** It waits for the user. */
    NeedsYou(1f),

    /** Out of reach. */
    Gone(0f),
}

/** The watch's one state mark, a small moon ([MoonState]). It only repeats what the line beside it says in words. */
@Composable
internal fun StateMoon(state: MoonState, modifier: Modifier = Modifier, size: Dp = 11.dp.onDial) {
    val ink = when (state) {
        MoonState.Lit -> MaterialTheme.colorScheme.primaryContainer
        MoonState.Working -> Earthshine
        MoonState.NeedsYou -> Eclipse
        MoonState.Gone -> Danger
    }
    Canvas(modifier.size(size)) {
        val ring = 1.dp.toPx()
        val radius = (this.size.minDimension - ring) / 2
        drawCircle(MoonDark, radius = radius)
        // A dark moon is told by its ring alone.
        drawCircle(ink.copy(alpha = if (state.lit > 0f) 0.42f else 0.9f), radius = radius, style = Stroke(ring))
        if (state.lit > 0f) drawPath(Path().apply { phase(state.lit, center, radius) }, ink)
    }
}

/**
 * The lit part of a moon of [radius] at [center], [lit] of its face: lit from the right while it waxes, from the left
 * when [waning]. The line between day and night on it is half an ellipse, as on the real one.
 */
internal fun Path.phase(lit: Float, center: Offset, radius: Float, waning: Boolean = false) {
    val limb = Rect(center, radius)
    if (lit >= 0.996f) {
        addOval(limb)
        return
    }
    val half = abs(1f - 2f * lit) * radius
    val line = Rect(center.x - half, limb.top, center.x + half, limb.bottom)
    val side = if (waning) -1f else 1f
    // Down the lit limb, then back up the line of shade: bulging toward the light on a crescent, away from it on a gibbous moon.
    arcTo(limb, -90f, 180f * side, true)
    arcTo(line, 90f, (if (lit < 0.5f) -180f else 180f) * side, false)
    close()
}

/** The dark side of a small moon, a step off the ground so that the whole disc shows. */
private val MoonDark = Color(0xFF1C1B19)
private val Copper = Color(0xFFE97846)

/** How far the Moon leans, in degrees. */
private const val MOON_LEAN = -24f
