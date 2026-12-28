package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import kotlin.math.roundToInt

/**
 * The Moon itself, [size] across, in [phase]: tonight's by default ([rememberShownMoon]). One of sixteen pictures lit
 * from NASA's maps of its real ground, leaning as it does in a northern evening sky. By day it is the same moon in
 * porcelain, its night side a shade on the page. It is the light of a page: one large one, behind the words, half out of
 * the frame, never a row of them.
 */
@Composable
fun RealMoon(size: Dp, modifier: Modifier = Modifier, phase: MoonPhase = rememberShownMoon(), contentDescription: String? = null) {
    val day = !Theme[colors][groundColor].luminanceBelowHalf()
    val picture = rememberLunaPicture(moonPicture(phase, small = size <= SMALL_MOON, day = day), size)
    Canvas(modifier.size(size).named(contentDescription)) { drawMoon(picture, phase, day) }
}

/**
 * [alpha] of what is drawn, each stroke by itself. `Modifier.alpha` puts it on a layer of its own first, which ends at the
 * edges of what it is on: the light or shade round a moon, which reaches past them, would be cut off square.
 */
fun Modifier.faint(alpha: Float): Modifier = graphicsLayer {
    this.alpha = alpha
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/**
 * The Moon in the Earth's shadow, copper, in its own faint light: the sign that something waits for the user. Large on a
 * page about it, small at the top of an approval. Its light reaches about a third of its size beyond it.
 */
@Composable
fun EclipsedMoon(size: Dp, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val picture = rememberLunaPicture("moon_eclipse", size)
    val glowing = LocalGlow.current
    val night = Theme[colors][groundColor].luminanceBelowHalf()
    Canvas(modifier.size(size).named(contentDescription)) {
        val r = this.size.minDimension / 2
        if (glowing) drawCircle(softLight(Copper.fade(if (night) 0.42f else 0.20f), center, r * COPPER_REACH, from = 0.94f / COPPER_REACH), radius = r * COPPER_REACH)
        if (picture == null) drawCircle(Color(0xFFA8431F), radius = r) else drawTilted(picture)
    }
}

/**
 * The Moon's own horizon from low orbit, its lit limb against black, craters and all: for a page that is only itself
 * (welcome, a new chat). The picture is dark at its foot, where the page's controls stand. Night only: it has its own
 * black sky.
 */
@Composable
fun LunarLimb(modifier: Modifier = Modifier, alignment: Alignment = Alignment.TopCenter) {
    val picture = rememberLunaPicture("limb") ?: return
    Image(picture, contentDescription = null, modifier = modifier, alignment = alignment, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
}

/** Which of the sixteen pictures shows [phase]: they run from new (0) through full (8) by a sixteenth of a month. */
internal fun moonPictureIndex(phase: MoonPhase): Int = (phase.ageDays / MoonPhase.SYNODIC_DAYS * MOON_PICTURES).roundToInt() % MOON_PICTURES

/** That picture's name: the [day]'s set is porcelain, and the [small] ones have bolder seas. */
internal fun moonPicture(phase: MoonPhase, small: Boolean, day: Boolean): String {
    val set = if (day) (if (small) "moon_ds_" else "moon_d_") else (if (small) "moon_s_" else "moon_")
    return set + moonPictureIndex(phase).toString().padStart(2, '0')
}

/** The moon of [phase] filling this canvas, by [day] on its own soft shadow; a plain phase where its picture can't be had. */
internal fun DrawScope.drawMoon(picture: ImageBitmap?, phase: MoonPhase, day: Boolean) {
    val r = size.minDimension / 2
    if (day) drawCircle(moonShadow(center.copy(y = center.y + r * 0.05f), r), radius = r * 1.24f, center = center.copy(y = center.y + r * 0.05f))
    if (picture != null) return drawTilted(picture)
    val lit = if (day) Color(0xFF6E737D) else Color(0xFFE9E2D2)
    drawCircle(lit.fade(0.14f), radius = r)
    rotate(MOON_LEAN) { drawPath(Path().apply { phase(phase.litFraction.toFloat(), center, r, waning = !phase.waxing) }, lit) }
}

/** What a moon by day rests on: the faintest shade round it, so that its white edge shows on a pale page. */
private fun moonShadow(center: Offset, r: Float) = Brush.radialGradient(
    0f to DayShade.fade(0.17f), 0.79f to DayShade.fade(0.17f), 0.86f to DayShade.fade(0.08f), 0.94f to DayShade.fade(0.02f), 1f to DayShade.fade(0f),
    center = center, radius = r * 1.24f,
)

private val DayShade = Color(0xFF283040)

private fun DrawScope.drawTilted(picture: ImageBitmap) = rotate(MOON_LEAN) {
    drawImage(picture, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
}

/** How far the light of the Moon in the Earth's shadow goes, in its radii. */
private const val COPPER_REACH = 1.9f

private val Copper = Color(0xFFE97846)

/**
 * A lit corona round the dark disc of [radius] at [center]: white-hot at the rim, warming and thinning over [reach]
 * radii. [strength] is how bright it burns. The disc itself is drawn over it in [disc].
 */
internal fun DrawScope.drawCorona(center: Offset, radius: Float, reach: Float, strength: Float, core: Color, warm: Color, disc: Color) {
    val whole = radius * (1f + reach)
    val stops = CoronaFall.map { (d, a) -> (radius * (1f + d * reach) / whole) to lerp(core, warm, (d * 2.2f).coerceAtMost(1f)).fade((a * strength).coerceIn(0f, 1f)) }
    drawCircle(Brush.radialGradient(0f to Color.Transparent, (radius * 0.96f / whole) to core.fade(strength.coerceIn(0f, 1f)), *stops.toTypedArray(), center = center, radius = whole), radius = whole, center = center)
    drawCircle(disc, radius = radius, center = center)
}

/** How a corona thins out: how far beyond the rim (of its reach), and how bright it still is. */
private val CoronaFall = listOf(0f to 1f, 0.008f to 0.96f, 0.03f to 0.70f, 0.08f to 0.46f, 0.17f to 0.27f, 0.32f to 0.13f, 0.54f to 0.05f, 0.78f to 0.015f, 1f to 0f)

private fun Modifier.named(description: String?): Modifier =
    if (description != null) semantics { contentDescription = description } else this

private const val MOON_PICTURES = 16

/** Up to this size the small set is sharp enough; above it, the large one. */
private val SMALL_MOON = 56.dp

/** How far the Moon leans, in degrees: every moon in the app leans the same way. */
internal const val MOON_LEAN = -24f
