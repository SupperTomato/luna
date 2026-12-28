package dev.hermeskotlin.wear

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/*
 * The Moon's own edge at the foot of a page. At rest it is a wide dark ground with a fine line of light on its curve, and
 * the page's one key stands on it. While one talks it has come up close, a black disc before the light, and what goes on
 * is told by that light: how far it reaches, what colour it is, how much of the edge it lies on.
 */

/** How the edge is lit. */
internal class RimLight(
    /** The line of light on the edge itself. */
    val core: Color,
    /** What the light warms (or cools) to as it thins out beyond the edge. */
    val far: Color,
    /** How bright it burns beyond the edge, 0 to 1, and how far it reaches, as a share of the dial. */
    val strength: Float,
    val reach: Float,
    /** How much of the line's light is left at its two ends. */
    val ends: Float = 0.8f,
    /** Lit from one side only, as a moon half lit is. */
    val half: Boolean = false,
)

/**
 * The light for [mood]. [fill] is the colour of the page's lit key, moonlight or the phone's accent; states that aren't a
 * voice keep their own colour. [voice], 0 to 1, is how loud the voice is that the light answers to.
 */
internal fun rimLight(mood: WatchMood, fill: Color, voice: Float = 0f): RimLight {
    val own = fill == Moonlight
    val core = if (own) RimCore else lerp(fill, Color.White, 0.5f)
    val far = if (own) RimFar else fill
    return when (mood) {
        WatchMood.Idle -> RimLight(if (own) Limb else core, far, strength = 0f, reach = 0f, ends = 0f)
        WatchMood.Listening -> RimLight(core, far, strength = 0.76f + 0.24f * voice, reach = 0.18f + 0.18f * voice)
        WatchMood.Speaking -> RimLight(core, far, strength = 0.92f + 0.08f * voice, reach = 0.29f + 0.14f * voice, ends = 1f)
        WatchMood.Working -> RimLight(Earthshine, Earthshine, strength = 0.40f, reach = 0.36f, half = true)
        WatchMood.Waiting -> RimLight(Eclipse, Eclipse, strength = 0.50f, reach = 0.16f)
        WatchMood.Muted -> RimLight(InkQuiet.copy(alpha = 0.5f), InkQuiet, strength = 0f, reach = 0f, ends = 0.5f)
        WatchMood.Failed -> RimLight(Danger, Danger, strength = 0.30f, reach = 0.12f, ends = 0f)
    }
}

/** Where the edge lies on a dial: how far down its highest point is, and the radius of its curve. */
internal class RimPlace(val top: Float, val radius: Float)

/**
 * Where it lies on a dial [width] by [height]. With [near] 0 it is the wide ground at the foot of a list, with 1 the dark
 * disc that has come up close.
 */
internal fun rimPlace(width: Float, height: Float, near: Float): RimPlace =
    RimPlace(top = height * rimTop(near), radius = width * (REST_RADIUS + (NEAR_RADIUS - REST_RADIUS) * near))

/** How far down the dial the edge's highest point is, of its height. */
internal fun rimTop(near: Float): Float = REST_TOP + (NEAR_TOP - REST_TOP) * near

/** What a page [height] tall keeps clear at its foot for the edge and its key. */
internal fun footRoom(height: Dp, near: Float): Dp = height * (1f - rimTop(near)) + 6.dp

/**
 * The edge, lit for [mood], over the whole page. It moves only while [moving] ([lightMoves]: the microphone or speaker in
 * use, on screen): with [level], the voice it hears, or in a calm swell while Hermes speaks, whose voice has no level
 * here. Otherwise it is drawn still and asks for no frames, which spares the battery. With a [veil], what scrolls under it
 * goes dark before the edge is reached, so that the curve never runs through a line of words.
 */
@Composable
internal fun MoonRim(
    mood: WatchMood,
    modifier: Modifier = Modifier,
    level: Float = 0f,
    moving: Boolean = false,
    near: Float = 0f,
    veil: Boolean = false,
) {
    val fill = MaterialTheme.colorScheme.primaryContainer
    // Square root, so a watch microphone's quiet range still visibly moves it.
    val heard = animateFloatAsState(
        if (moving && mood == WatchMood.Listening) sqrt((level * 4f).coerceIn(0f, 1f)) else 0f,
        if (moving) spring(stiffness = Spring.StiffnessMediumLow) else snap(),
        label = "voice",
    )
    val close = animateFloatAsState(near, if (moving) tween(NEAR_MILLIS) else snap(), label = "near")
    // One turn is one swell, dark to bright and back, so it goes on smoothly as the clock starts over.
    val clock = remember { Animatable(0f) }
    LaunchedEffect(moving, mood) {
        if (!moving || mood != WatchMood.Speaking) return@LaunchedEffect
        while (true) {
            clock.animateTo(1f, tween(((1f - clock.value) * SWELL_MILLIS).toInt().coerceAtLeast(1), easing = LinearEasing))
            clock.snapTo(0f)
        }
    }
    Spacer(
        modifier.fillMaxSize().drawBehind {
            val voice = if (mood == WatchMood.Speaking) (1f - cos(2f * PI.toFloat() * clock.value)) / 2f else heard.value
            drawRim(rimLight(mood, fill, voice), close.value, veil)
        },
    )
}

private fun DrawScope.drawRim(light: RimLight, near: Float, veil: Boolean) {
    val place = rimPlace(size.width, size.height, near)
    val centre = Offset(size.width / 2, place.top + place.radius)
    if (veil) {
        val above = VEIL.toPx()
        drawRect(
            Brush.verticalGradient(
                0f to WatchNight.copy(alpha = 0f), 0.5f to WatchNight.copy(alpha = 0.72f), 1f to WatchNight,
                startY = place.top - above, endY = place.top,
            ),
            topLeft = Offset(0f, place.top - above), size = Size(size.width, above),
        )
        drawRect(WatchNight, topLeft = Offset(0f, place.top), size = Size(size.width, size.height - place.top))
    }
    if (light.half) drawHalfLight(light, centre, place.radius) else if (light.strength > 0f) drawCorona(light, centre, place.radius)
    // At rest a ground in the night's warm black; up close the disc itself, which is black.
    val ground = Brush.verticalGradient(
        0f to lerp(HorizonHigh, WatchNight, near), 0.45f to lerp(HorizonMid, WatchNight, near), 1f to WatchNight,
        startY = place.top, endY = size.height,
    )
    drawCircle(ground, radius = place.radius, center = centre)
    val end = light.core.copy(alpha = light.core.alpha * light.ends)
    val edge = if (light.half) {
        Brush.horizontalGradient(0.30f to light.core.copy(alpha = 0f), 0.72f to light.core, 1f to light.core.copy(alpha = 0.35f), startX = 0f, endX = size.width)
    } else {
        Brush.horizontalGradient(0.06f to end, 0.42f to light.core, 0.94f to end, startX = 0f, endX = size.width)
    }
    drawCircle(edge, radius = place.radius, center = centre, style = Stroke(EDGE.toPx()))
}

/** Light all along the edge: white-hot at the line, warming and thinning as it goes out. The disc is drawn over its inside. */
private fun DrawScope.drawCorona(light: RimLight, centre: Offset, radius: Float) {
    val reach = size.width * light.reach
    val whole = radius + reach
    val stops = CoronaFall.map { (beyond, bright) ->
        val at = (radius + beyond * reach) / whole
        val colour = lerp(light.core, light.far, (beyond * 2.2f).coerceAtMost(1f))
        at to colour.copy(alpha = (bright * light.strength).coerceIn(0f, 1f))
    }
    drawCircle(Brush.radialGradient(*stops.toTypedArray(), center = centre, radius = whole), radius = whole, center = centre)
}

/** Light from one side, as before a rise: brightest a little right of the middle and gone before it gets there. */
private fun DrawScope.drawHalfLight(light: RimLight, centre: Offset, radius: Float) {
    val across = size.width * 0.22f
    val at = Offset(centre.x + across, centre.y - sqrt(radius * radius - across * across))
    val reach = size.width * light.reach
    drawCircle(
        Brush.radialGradient(
            0f to light.far.copy(alpha = light.strength), 0.35f to light.far.copy(alpha = light.strength * 0.35f), 1f to light.far.copy(alpha = 0f),
            center = at, radius = reach,
        ),
        radius = reach, center = at,
    )
}

/** The one key at the foot of a page: its sign, what a screen reader says for it, and whether it is the [lit] one. */
internal class FootKey(@DrawableRes val icon: Int, val label: String, val lit: Boolean, val onClick: () -> Unit)

/**
 * The foot of a page: the edge, lit for [mood], and its [key]. [level], [moving] and [near] are [MoonRim]'s. One that
 * doesn't [stay][stays] sets while its page is read, and is back at the page's beginning and end.
 */
internal class WatchFoot(
    val key: FootKey,
    val mood: WatchMood = WatchMood.Idle,
    val level: Float = 0f,
    val moving: Boolean = false,
    val near: Float = 0f,
    val stays: Boolean = true,
)

/** [foot] over the page that [scroll] moves. */
@Composable
internal fun BoxScope.MoonFoot(foot: WatchFoot, scroll: ScrollableState, veil: Boolean = true) {
    val up = foot.stays || !scroll.canScrollForward || !scroll.canScrollBackward
    val rise by animateFloatAsState(if (up) 1f else 0f, tween(FOOT_MILLIS), label = "foot")
    if (rise == 0f) return
    Box(Modifier.matchParentSize().graphicsLayer { translationY = (1f - rise) * size.height * FOOT_SHARE }) {
        MoonRim(foot.mood, level = foot.level, moving = foot.moving, near = foot.near, veil = veil)
        // A finger that starts here scrolls the page as well, and a tap beside the key opens nothing that lies under it.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(FOOT_SHARE)
                .scrollable(scroll, Orientation.Vertical, reverseDirection = true),
        )
        MoonKey(
            foot.key.icon, foot.key.label, foot.key.onClick,
            Modifier.align(Alignment.BottomCenter).padding(bottom = footMargin()),
            look = if (foot.key.lit) KeyLook.Lit else KeyLook.Soft,
        )
    }
}

/** How far a key at the foot stands off the lower edge, clear of a flat chin. */
@Composable
internal fun footMargin(): Dp {
    val chin = with(LocalDensity.current) { WindowInsets.safeDrawing.getBottom(this).toDp() }
    return maxOf(9.dp.onDial, chin)
}

/**
 * Tonight's Moon, half risen behind the edge at the foot, for a page that is only itself. It goes as soon as the page is
 * scrolled ([scroll]), and what comes up from below has the page to itself.
 */
@Composable
internal fun BoxScope.MoonRise(scroll: ScrollableState) {
    val shown by animateFloatAsState(if (scroll.canScrollBackward) 0f else 1f, tween(FOOT_MILLIS), label = "moonrise")
    RealMoon(
        Modifier
            // Its own size is a share of the dial, so this puts its middle just above the edge on every one.
            .align(BiasAlignment(0f, 0.77f))
            .fillMaxWidth(0.48f)
            .aspectRatio(1f)
            .graphicsLayer { alpha = shown },
    )
}

/** How a corona thins out: how far beyond the edge (of its reach), and how bright it still is. */
private val CoronaFall = listOf(0f to 1f, 0.03f to 0.74f, 0.08f to 0.48f, 0.17f to 0.28f, 0.32f to 0.14f, 0.54f to 0.055f, 0.78f to 0.016f, 1f to 0f)

private val Limb = Color(0xFFFFF1D2)
private val RimCore = Color(0xFFFFF6E2)
private val RimFar = Color(0xFFFFDEAA)
private val HorizonHigh = Color(0xFF23211D)
private val HorizonMid = Color(0xFF121110)

private const val REST_TOP = 0.68f
private const val REST_RADIUS = 1.4f
private const val NEAR_TOP = 0.645f
private const val NEAR_RADIUS = 0.703f

/** The share of the page the foot stands on, for what a finger there does and how far it sets. */
private const val FOOT_SHARE = 0.32f

private val VEIL = 26.dp
private val EDGE = 1.4.dp

private const val NEAR_MILLIS = 450
private const val SWELL_MILLIS = 2_600
private const val FOOT_MILLIS = 260
