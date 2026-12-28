package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.skyBottom
import dev.hermeskotlin.designsystem.skyGlow
import dev.hermeskotlin.designsystem.skyMid
import dev.hermeskotlin.designsystem.skyTop
import dev.hermeskotlin.designsystem.text
import kotlin.math.max
import kotlin.math.pow

/**
 * Luna's sky settings (Settings › Appearance): [stars] stand behind the pages that ask for them, [glow] is the light
 * round the moon and the day's soft light at the top of a page, and the moon follows tonight's real phase ([realMoon];
 * off, a calm crescent). The app provides them from its settings; the defaults are its defaults.
 */
@Immutable
data class LunaSky(val stars: Boolean = true, val glow: Boolean = true, val realMoon: Boolean = true)

/** The [LunaSky] settings in force here. */
val LocalLunaSky = staticCompositionLocalOf { LunaSky() }

/**
 * Whether Luna's slow decorative motion (the satellite, the corona, shimmers) may run: null asks the platform
 * ([lunaMotionAllowed]); a test or a preview sets false to draw it still.
 */
val LocalLunaMotion = compositionLocalOf<Boolean?> { null }

/**
 * Whether decorative motion may run here: not with the system's animations off (reduced motion, animator scale 0) or
 * in battery saver, nor where [LocalLunaMotion] says no.
 */
@Composable
fun lunaMotionAllowed(): Boolean = LocalLunaMotion.current ?: platformLunaMotionAllowed()

/** The platform's answer for [lunaMotionAllowed]: Android reads the animator scale and battery saver. */
@Composable
internal expect fun platformLunaMotionAllowed(): Boolean

/**
 * Draws the current sky behind [content]: at night true black, with [stars] where asked for; by day a silver page with
 * a little light from the top right. Schemes without a sky use their own background and halo settings.
 */
@Composable
fun SkyBackground(modifier: Modifier = Modifier, stars: Boolean = false, content: @Composable BoxScope.() -> Unit = {}) {
    Box(modifier.skyBackground(stars), content = content)
}

/** Paints [SkyBackground]'s sky behind this element. Brushes and stars are made once per size; nothing moves. */
@Composable
fun Modifier.skyBackground(stars: Boolean = false): Modifier {
    val glowColor = Theme[colors][skyGlow]
    if (glowColor.alpha == 0f) return this.halo(lunaSky = false)
    val ground = Theme[colors][groundColor]
    val top = Theme[colors][skyTop]
    val mid = Theme[colors][skyMid]
    val bottom = Theme[colors][skyBottom]
    val sky = LocalLunaSky.current
    val glowing = sky.glow && LocalGlow.current
    val starry = stars && sky.stars && ground.luminanceBelowHalf()
    val starlight = Theme[colors][text]
    return drawWithCache {
        val field = if (starry) starField(size.width / density, FIELD_HEIGHT) else emptyList()
        val page = Brush.verticalGradient(0f to top, 0.5f to mid, 1f to bottom)
        val light = softLight(glowColor, center = Offset(size.width * 0.86f, 0f), radius = max(size.width * 1.1f, 1f))
        onDrawBehind {
            if (top == ground && bottom == ground) drawRect(ground) else drawRect(page)
            if (glowing && ground != Color.Black) drawRect(light)
            field.forEach { drawPoints(it.at.map { p -> Offset(p.x * density, p.y * density) }, PointMode.Points, starlight.copy(alpha = it.light), strokeWidth = it.size * density, cap = StrokeCap.Round) }
        }
    }
}

/** Stars of one brightness: where they stand and how large they are, in dp. */
internal class StarBand(val at: List<Offset>, val light: Float, val size: Float)

/**
 * The stars over a page [width] by [height] dp: many faint ones and a few bright, as in a real sky, thinning out toward
 * its foot. The same sky for the same width, so nothing jumps between two visits.
 */
internal fun starField(width: Float, height: Float): List<StarBand> {
    val bands = List(STAR_BANDS) { mutableListOf<Offset>() }
    var seed = 88_172_645_463_325_252L
    fun next(): Float {
        // xorshift64: small, and the same on every platform.
        seed = seed xor (seed shl 13)
        seed = seed xor (seed ushr 7)
        seed = seed xor (seed shl 17)
        return ((seed ushr 40) and 0xFFFFFF).toFloat() / 0x1000000
    }
    repeat((width * height * STARS_PER_DP2).toInt().coerceAtMost(900)) {
        val at = Offset(next() * width, next() * height)
        // The count of stars falls off steeply with their brightness.
        val bright = (0.14f * (1f - next()).coerceAtLeast(1e-4f).pow(-0.55f)).coerceAtMost(1f) * ((height - at.y) / (height * 0.6f)).coerceIn(0f, 1f)
        if (bright > 0.06f) bands[(bright * (STAR_BANDS - 1)).toInt().coerceIn(0, STAR_BANDS - 1)] += at
    }
    return bands.mapIndexedNotNull { i, stars ->
        val light = (i + 0.7f) / STAR_BANDS
        if (stars.isEmpty()) null else StarBand(stars, light * 0.85f, 0.85f + 0.95f * light)
    }
}

private const val FIELD_HEIGHT = 440f
private const val STARS_PER_DP2 = 0.00135f
private const val STAR_BANDS = 7

/** Whether a ground is dark (its luminance under a half). */
internal fun Color.luminanceBelowHalf(): Boolean = (0.2126f * red + 0.7152f * green + 0.0722f * blue) < 0.5f
