package dev.hermeskotlin.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.horizonHigh
import dev.hermeskotlin.designsystem.horizonLow
import dev.hermeskotlin.designsystem.horizonMid
import dev.hermeskotlin.designsystem.lift
import dev.hermeskotlin.designsystem.limb
import dev.hermeskotlin.designsystem.stroke

/** How much higher a horizon stands in its middle than at its ends. */
val HorizonRise = 20.dp

/**
 * A ground whose top edge curves away as the Moon's does, [rise] higher in the middle than at the ends. It is the shape
 * of everything that comes up from the bottom of the screen: the bar, the composer, a sheet. What stands on it starts
 * [HorizonRise] and a step down.
 */
@Immutable
data class HorizonShape(val rise: Dp = HorizonRise) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(Path().apply { horizonGround(size, with(density) { rise.toPx() }) })
}

internal fun Path.horizonGround(size: Size, rise: Float) {
    horizonEdge(size.width, rise)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** The curve alone, from the left end to the right: at its middle it touches the top. */
internal fun Path.horizonEdge(width: Float, rise: Float) {
    moveTo(0f, rise)
    quadraticTo(width / 2, -rise, width, rise)
}

/**
 * Draws a horizon behind this element ([HorizonShape]): dark ground in the scheme's warm black, the light that catches
 * its curve, brightest left of the middle and gone at both ends, and a little of that light falling on the ground below.
 * With a [veil], what scrolls under it goes dark over that distance before it reaches the curve, so no line of text is
 * cut by the edge. By day it is white paper in a hairline, on a soft shadow.
 */
@Composable
fun Modifier.horizon(rise: Dp = HorizonRise, veil: Dp = 0.dp): Modifier {
    val ground = Theme[colors][groundColor]
    val high = Theme[colors][horizonHigh]
    val mid = Theme[colors][horizonMid]
    val low = Theme[colors][horizonLow]
    val light = Theme[colors][limb]
    val rim = Theme[colors][stroke]
    val night = ground.luminanceBelowHalf()
    val shadow = if (night) Modifier else Modifier.outerShadow(HorizonShape(rise), Shadow(radius = 26.dp, color = Theme[colors][lift].fade(0.62f), offset = DpOffset(0.dp, (-5).dp)))
    val veiled = if (veil > 0.dp) {
        Modifier.drawWithCache {
            val above = veil.toPx()
            val foot = rise.toPx()
            // Dark by the time the curve is reached, so its edge never runs through a line of words.
            val dark = Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.45f to ground.fade(0.66f), 0.92f to ground, startY = -above, endY = 0f)
            onDrawBehind { drawRect(dark, topLeft = Offset(0f, -above), size = Size(size.width, above + foot + 1f)) }
        }
    } else {
        Modifier
    }
    return this.then(veiled).then(shadow).drawWithCache {
        val up = rise.toPx()
        val body = Path().apply { horizonGround(size, up) }
        val edge = Path().apply { horizonEdge(size.width, up) }
        val fall = Brush.verticalGradient(0f to high, 1f to mid, startY = 0f, endY = minOf(size.height * 0.36f, 180.dp.toPx()))
        val foot = Brush.verticalGradient(0f to mid.copy(alpha = 0f), 1f to low, startY = minOf(size.height * 0.36f, 180.dp.toPx()), endY = size.height)
        val source = Offset(size.width * 0.42f, 0f)
        val spread = minOf(size.width * 0.62f, 460.dp.toPx())
        val reach = (size.height * 0.19f).coerceIn(28.dp.toPx(), 130.dp.toPx())
        val wash = softLight(light.fade(0.18f), center = source, radius = spread)
        val glint = Brush.horizontalGradient(0f to light.copy(alpha = 0f), 0.30f to light.fade(0.95f), 0.62f to light.fade(0.45f), 1f to light.copy(alpha = 0f), startX = 0f, endX = size.width)
        val line = Stroke(1.4.dp.toPx())
        onDrawBehind {
            drawPath(body, fall)
            drawPath(body, foot)
            if (!night) {
                drawPath(edge, rim, style = Stroke(1.dp.toPx()))
            } else if (light.alpha > 0f) {
                clipPath(body) { scale(scaleX = 1f, scaleY = reach / spread, pivot = source) { drawCircle(wash, radius = spread, center = source) } }
                drawPath(edge, glint, style = line)
            }
        }
    }
}

/** [horizon]'s colours are opaque: what lies under one never shows through. */
internal fun Color.isOpaque(): Boolean = alpha >= 1f
