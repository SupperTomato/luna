package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import com.composeunstyled.theme.ThemeToken
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentContrast
import dev.hermeskotlin.designsystem.accentHigh
import dev.hermeskotlin.designsystem.accentLow
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.input
import dev.hermeskotlin.designsystem.inverse
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.onInverse
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.surface
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.thumb
import dev.hermeskotlin.designsystem.well
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/*
 * How Luna's controls are finished, in one place, so that a button, a chip, a field and a card read as one material:
 *
 *  - What can be touched is a soft pane, a few percent of moonlight (of ink by day), with no outline round it. A look
 *    that outlines things, such as high contrast or E Ink, gets its outlines back ([ControlColors.outlined]).
 *  - What is lit is the thing to do, or the one picked: moonlight on the whole of it and dark words. One lit key a page.
 *  - A press takes the whole face a step deeper at once and lets it back up slowly.
 *  - What is off lies flat and quiet, with none of the accent.
 *
 * A control's look is a plain function of [ControlColors] (buttonLook, chipLook, segmentLook, fieldLook), so
 * LunaControlsTest can hold each to every palette the app can be drawn in.
 */

/** The theme's colours the controls are drawn from, read together ([controlColors]). */
@Immutable
internal class ControlColors(
    val ground: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val well: Color,
    val thumb: Color,
    val input: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val accentHigh: Color,
    val accentLow: Color,
    val inverse: Color,
    val onInverse: Color,
    val danger: Color,
    val stroke: Color,
    val strokeStrong: Color,
) {
    /** Whether this look draws round things (high contrast, E Ink): its strong hairline is more line than tint. */
    val outlined: Boolean get() = strokeStrong.alpha >= OUTLINES

    /** The outline a soft control wears in such a look, and nothing in the others. */
    val outline: Color get() = if (outlined) strokeStrong else Color.Transparent
}

private const val OUTLINES = 0.45f

/** [ControlColors] from wherever [of] looks a token up: the theme in force, or a palette in a test. */
internal inline fun controlColorsFrom(of: (ThemeToken<Color>) -> Color): ControlColors = ControlColors(
    ground = of(groundColor),
    surface = of(surface),
    surface2 = of(surface2),
    surface3 = of(surface3),
    well = of(well),
    thumb = of(thumb),
    input = of(input),
    text = of(text),
    text2 = of(textSecondary),
    text3 = of(textTertiary),
    accent = of(accent),
    onAccent = of(onAccent),
    accentText = of(accentText),
    accentHigh = of(accentHigh),
    accentLow = of(accentLow),
    inverse = of(inverse),
    onInverse = of(onInverse),
    danger = of(danger),
    stroke = of(stroke),
    strokeStrong = of(strokeStrong),
)

/** The [ControlColors] of the theme in force. */
@Composable
internal fun controlColors(): ControlColors = controlColorsFrom { Theme[colors][it] }

// ── Ink ─────────────────────────────────────────────────────────────────────────────────────────────────────────────

/** The contrast words need on what they sit on, and a line needs to be seen at all (WCAG AA). */
private const val WORDS_READ = 4.5f
private const val LINE_SHOWS = 3f

/**
 * The ink for words on an opaque [fill]: whichever of [a] and [b] reads better there, taken on toward black or white
 * until it reads at 4.5:1 when neither does (a user's own palette can bring any pair).
 */
internal fun controlInk(fill: Color, a: Color, b: Color): Color {
    val best = if (accentContrast(a, fill) >= accentContrast(b, fill)) a else b
    if (accentContrast(best, fill) >= WORDS_READ) return best
    val pole = if (best.luminance() < fill.luminance()) Color.Black else Color.White
    for (step in 1..INK_STEPS) {
        val ink = lerp(best, pole, step / INK_STEPS.toFloat())
        if (accentContrast(ink, fill) >= WORDS_READ) return ink
    }
    // The fill sits too near that pole, and then the other one always reads.
    return if (pole == Color.Black) Color.White else Color.Black
}

private const val INK_STEPS = 10

/** The accent as a line that has to be seen on [ground]: itself, else its shade, else its text colour, which always reads. */
internal fun controlAccentLine(ground: Color, accent: Color, accentLow: Color, accentText: Color): Color = when {
    accentContrast(accent, ground) >= LINE_SHOWS -> accent
    accentContrast(accentLow, ground) >= LINE_SHOWS -> accentLow
    else -> accentText
}

/**
 * [from] taken toward [to] by [most] of the way, or only as far as words in [ink] still read on it: how a lit key's
 * light and shade are found for any accent, whichever colour its words are in.
 */
internal fun litStep(from: Color, to: Color, ink: Color, most: Float): Color {
    for (step in LIT_STEPS downTo 1) {
        val fill = lerp(from, to, most * step / LIT_STEPS)
        if (accentContrast(ink, fill) >= WORDS_READ) return fill
    }
    return from
}

private const val LIT_STEPS = 5

// ── Face and shape ──────────────────────────────────────────────────────────────────────────────────────────────────

/** A key's face: [top] at its head running to [foot], or one flat colour where they are the same; [rim] round it if any. */
internal fun Modifier.keyFace(top: Color, foot: Color, shape: Shape, rim: Color = Color.Transparent): Modifier =
    (if (top == foot) background(top, shape) else background(Brush.verticalGradient(listOf(top, foot)), shape))
        .then(if (rim.alpha > 0f) Modifier.border(1.dp, rim, shape) else Modifier)

/**
 * The corners that keys, fields and tracks share: a third of the height, up to [most] (the theme's medium step). So a
 * compact button is no pill, and a label that takes a second line doesn't turn its button into one. [inset] is how far
 * this shape lies inside such a one, for a curve that runs parallel to it.
 */
@Immutable
data class ControlKeyShape(val most: Dp, val inset: Dp = 0.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = with(density) { controlCorner(size.height, most.toPx(), inset.toPx()) }
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner)))
    }
}

/** The corner of a [ControlKeyShape] [height] tall, in pixels. */
internal fun controlCorner(height: Float, most: Float, inset: Float = 0f): Float =
    (minOf((height + inset * 2) / 3f, most) - inset).coerceAtLeast(0f)

// ── Press ───────────────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * How far in a control is pressed: 0 at rest, 1 all the way. Its indication moves it ([rememberControlIndication]) and
 * [settlesWith] and [pressedFace] follow it. Read it only while drawing: it changes every frame of a press.
 */
@Stable
internal class ControlPress {
    var depth by mutableFloatStateOf(0f)
}

/**
 * What touching a control shows: the app's hover tint and keyboard ring ([rememberHoverIndication]) and, on a phone,
 * the press, through [press]. Under a mouse the hover tint already deepens as the button goes down, so a desktop's
 * control takes the plain indication.
 */
@Composable
internal fun rememberControlIndication(press: ControlPress, ink: Color, ring: Color, shape: Shape): IndicationNodeFactory {
    val hover = rememberHoverIndication(ink, ring, shape)
    val still = LocalLunaMotion.current == false
    return if (LocalDesktopLayout.current) hover else remember(hover, press, still) { ControlIndication(hover, press, still) }
}

/** The press on the control's face: [ink] over all of it, as strong as the press is deep. Goes inside the control's clip. */
@Composable
internal fun Modifier.pressedFace(press: ControlPress, ink: Color): Modifier {
    if (LocalDesktopLayout.current) return this
    val tint = ink.fade(PRESS_TINT)
    return drawWithContent {
        drawContent()
        if (press.depth > 0f) drawRect(tint, alpha = press.depth)
    }
}

/**
 * Lets the whole control sink a hair under the finger. Only its drawing: its place, its touch target and what a screen
 * reader hears stay as they are. Still where motion is off, and under a mouse.
 */
@Composable
internal fun Modifier.settlesWith(press: ControlPress): Modifier {
    if (LocalDesktopLayout.current || LocalLunaMotion.current == false) return this
    return drawWithContent {
        val sunk = 1f - (1f - settledScale(size, SETTLE.toPx())) * press.depth
        if (sunk == 1f) drawContent() else scale(scaleX = sunk, scaleY = sunk) { this@drawWithContent.drawContent() }
    }
}

/** The scale that brings the longer sides of a control of [size] in by [by] each, so a wide key moves no more than a narrow one. */
internal fun settledScale(size: Size, by: Float): Float {
    val longest = maxOf(size.width, size.height)
    return if (longest <= 0f) 1f else (1f - 2f * by / longest).coerceIn(LEAST_SCALE, 1f)
}

/** How strong the ink's tint is on a face pressed all the way in. */
private const val PRESS_TINT = 0.12f

/** How far each side of a pressed control comes in. */
private val SETTLE = 1.dp

/** The most a small control may shrink: a 48dp icon button gives up its 1dp a side and no more. */
private const val LEAST_SCALE = 0.95f

/** Down at once, as a key is; up slowly enough that a quick tap is seen to have landed. */
private const val PRESS_IN_MILLIS = 70
private const val PRESS_OUT_MILLIS = 220

private class ControlIndication(
    private val hover: IndicationNodeFactory,
    private val press: ControlPress,
    private val still: Boolean,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        ControlIndicationNode(interactionSource, hover.create(interactionSource), press, still)

    override fun equals(other: Any?) = other is ControlIndication && other.hover == hover && other.press === press && other.still == still

    override fun hashCode() = 31 * (31 * hover.hashCode() + press.hashCode()) + still.hashCode()
}

/** Draws what [hover] draws, and moves [press] with the finger. */
private class ControlIndicationNode(
    private val interactions: InteractionSource,
    hover: DelegatableNode,
    private val press: ControlPress,
    private val still: Boolean,
) : DelegatingNode() {
    // The press on the control now: letting go of one this node never saw (a theme change remakes it) moves nothing.
    private var held: PressInteraction.Press? = null
    private var moving: Job? = null

    init {
        delegate(hover)
    }

    override fun onAttach() {
        coroutineScope.launch {
            interactions.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        held = interaction
                        move { ease(1f, PRESS_IN_MILLIS) }
                    }
                    is PressInteraction.Release -> if (letGo(interaction.press)) {
                        move {
                            // A list reports a quick tap only as it ends, down and up at once: it still shows.
                            press.depth = 1f
                            ease(0f, PRESS_OUT_MILLIS)
                        }
                    }
                    is PressInteraction.Cancel -> if (letGo(interaction.press)) move { ease(0f, PRESS_OUT_MILLIS) }
                }
            }
        }
    }

    override fun onDetach() {
        // What would let it back up ends with the node: a button that turned off under the finger mustn't stay pressed in.
        held = null
        press.depth = 0f
    }

    private fun letGo(which: PressInteraction.Press): Boolean = (which === held).also { if (it) held = null }

    private fun move(how: suspend () -> Unit) {
        moving?.cancel()
        moving = coroutineScope.launch { how() }
    }

    private suspend fun ease(to: Float, millis: Int) {
        if (still) press.depth = to else animate(press.depth, to, animationSpec = tween(millis)) { value, _ -> press.depth = value }
    }
}
