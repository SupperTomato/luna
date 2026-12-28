package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.cardShadow
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.highlight
import dev.hermeskotlin.designsystem.lift
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.sheen
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.surface
import dev.hermeskotlin.designsystem.surfaceElevated

/**
 * Panels: a pane of dark glass at the card radius, lit from above. No outline at night: a line of light along its top
 * and the brightness that falls away under it are what raise it off the black. By day it is white paper on a soft
 * shadow. [elevated] is for floating panels only (dialogs, popovers): opaque, in a rim, lifted on its shadow.
 */
@Composable
fun Surface(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    color: Color = if (elevated) Theme[colors][surfaceElevated] else Theme[colors][surface],
    /** It lies over the moon: the glass is smoked, so its words read whatever shines behind them. */
    overMoon: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusLarge])
    Box(modifier = modifier.glass(shape, color, floating = elevated, overMoon = overMoon), content = content)
}

/**
 * Luna's glass on any shape: [color] (the surface by default) with light falling on it from above ([litFromAbove]), and
 * under it the day's card shadow, or the floating lift when [floating]. Shadows fall only outside the shape
 * ([outerShadow]), so they never grey the glass. [overMoon] smokes it, for a card with the moon behind it. For cards and
 * panels that aren't a [Surface].
 */
@Composable
fun Modifier.glass(shape: Shape, color: Color = Theme[colors][surface], floating: Boolean = false, overMoon: Boolean = false): Modifier {
    val under = if (floating) Theme[colors][lift] else Theme[colors][cardShadow]
    val rim = glassRim(
        Theme[colors][stroke],
        Theme[colors][strokeStrong],
        night = Theme[colors][groundColor].luminanceBelowHalf(),
        floating = floating,
        // Paper is the only scheme with a card shadow.
        paper = !floating && under.alpha > 0f,
    )
    val shadow = when {
        under.alpha == 0f -> Modifier
        floating -> Modifier.outerShadow(shape, Shadow(radius = 38.dp, color = under, offset = DpOffset(0.dp, 14.dp)))
        // A contact line, then a wide low one: the card rests on the page rather than hovering over it.
        else -> Modifier
            .outerShadow(shape, Shadow(radius = 32.dp, color = under.fade(0.9f), offset = DpOffset(0.dp, 14.dp)))
            .outerShadow(shape, Shadow(radius = 2.dp, color = under.fade(0.6f), offset = DpOffset(0.dp, 1.dp)))
    }
    return this
        .then(shadow)
        .clip(shape)
        .then(if (overMoon) Modifier.background(Theme[colors][groundColor].copy(alpha = SMOKE)) else Modifier)
        .background(color)
        .litFromAbove()
        .then(if (rim.alpha > 0f) Modifier.border(1.dp, rim, shape) else Modifier)
}

/**
 * The light on a pane: the scheme's sheen fading out by two thirds of the way down, and along the top a hairline of
 * light, brightest a quarter of the way in and gone before the corners. Goes inside the pane's clip. What is under 40dp
 * tall gets the sheen alone: a line on every small control would only be noise.
 */
@Composable
internal fun Modifier.litFromAbove(light: Color = Theme[colors][highlight]): Modifier {
    val fall = Theme[colors][sheen]
    if (fall.alpha == 0f && light.alpha == 0f) return this
    return drawWithCache {
        val shine = Brush.verticalGradient(0f to fall, 1f to fall.copy(alpha = 0f), startY = 0f, endY = minOf(size.height * SHEEN_REACH, SHEEN_MOST.toPx()).coerceAtLeast(1f))
        val inset = minOf(EDGE_INSET.toPx(), size.width * 0.2f)
        val edge = topLight(light, inset, size.width - inset)
        val lined = light.alpha > 0f && size.height >= EDGE_FROM.toPx()
        val hair = 1.dp.toPx()
        onDrawBehind {
            drawRect(shine)
            if (lined) drawRect(edge, topLeft = Offset(inset, 0f), size = Size(size.width - inset * 2, hair))
        }
    }
}

/** The same line of light along the top of a pane [width] wide drawn at [topLeft], starting [inset] in from its corners. */
internal fun DrawScope.drawTopLight(light: Color, topLeft: Offset, width: Float, inset: Float) {
    val lit = width - inset * 2
    if (light.alpha == 0f || lit <= 0f) return
    val from = topLeft.x + inset
    drawRect(topLight(light, from, from + lit), topLeft = Offset(from, topLeft.y), size = Size(lit, 1.dp.toPx()))
}

private fun topLight(light: Color, from: Float, to: Float): Brush = Brush.horizontalGradient(
    0f to light.copy(alpha = 0f), 0.28f to light, 0.72f to light.fade(0.26f), 1f to light.copy(alpha = 0f), startX = from, endX = to,
)

/** How much of what is behind it a smoked pane holds back. */
private const val SMOKE = 0.78f

private const val SHEEN_REACH = 0.62f
private val SHEEN_MOST = 220.dp
private val EDGE_INSET = 16.dp
private val EDGE_FROM = 40.dp

/**
 * The rim of a card, or of a [floating] panel, which at [night] takes the firmer [strong] hairline, as its shadow can't
 * show there. A card at night has none: light raises it. On [paper] it keeps the hairline.
 */
internal fun glassRim(line: Color, strong: Color, night: Boolean, floating: Boolean, paper: Boolean): Color = when {
    floating && night -> strong.fade(0.7f)
    floating || paper -> line.fade(0.7f)
    // A look that outlines things keeps a card's outline too.
    strong.alpha >= 0.45f -> strong
    else -> Color.Transparent
}
