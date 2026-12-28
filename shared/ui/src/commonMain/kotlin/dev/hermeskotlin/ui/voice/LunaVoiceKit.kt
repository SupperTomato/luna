package dev.hermeskotlin.ui.voice

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.look4.Look4LipSync
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.home.lunaNight
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.voice_muted
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.jetbrains.compose.resources.stringResource

/*
 * Luna's voice kit: what the voice chat, live calls, the call screens, Live notes and the assistant panel share. The Moon's
 * edge that rises from the foot of a voice screen and whose light is the voice, the line that says what goes on, the words
 * over the edge and the keys under it. Everything is drawn from the theme's tokens, so the same screen holds on a black sky
 * and on the day's paper.
 */

/** What [LunaVoicePage] measured of its window: its [layout], its [height] without the system bars, and how wide its words run ([across]). */
@Immutable
internal data class VoicePage(val layout: VoiceLayout, val height: Dp, val across: Dp)

/**
 * The page every voice stands on (the voice screen, a call that rings, a call on the line): a still sky, [top] as its first
 * line, [middle] under it in a column no wider than a book's, and at the foot [ground], the Moon's, which runs from side to
 * side of the window and under its system bars. The first and the last are measured before the middle, so they stay whatever
 * it holds, and the ground's light falls behind it.
 */
@Composable
internal fun LunaVoicePage(
    modifier: Modifier = Modifier,
    top: @Composable (VoicePage) -> Unit,
    middle: @Composable ColumnScope.(VoicePage) -> Unit,
    ground: @Composable (VoicePage) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize().voiceSky()) {
        val safe = WindowInsets.safeDrawing
        val bars = safe.asPaddingValues()
        val direction = LocalLayoutDirection.current
        val height = maxHeight - bars.calculateTopPadding() - bars.calculateBottomPadding()
        val width = maxWidth - bars.calculateLeftPadding(direction) - bars.calculateRightPadding(direction)
        val page = VoicePage(voiceLayout(maxWidth, height, LocalDensity.current.fontScale), height, across = minOf(width, VOICE_COLUMN) - PageGutter * 2)
        val column = Modifier.windowInsetsPadding(safe.only(WindowInsetsSides.Horizontal)).widthIn(max = VOICE_COLUMN).fillMaxWidth()
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(column.padding(top = bars.calculateTopPadding()).heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) { top(page) }
            Column(column.weight(1f)) { middle(page) }
            Box(Modifier.zIndex(-1f)) { ground(page) }
        }
    }
}

/**
 * The sky over a voice. By day it is deepest overhead and pales toward the Moon, as a clear one does: the light on the
 * Moon's edge is then the brightest thing on the page, and with the light out the page is dim.
 */
@Composable
private fun Modifier.voiceSky(): Modifier {
    if (lunaNight()) return skyBackground(stars = true)
    val ground = Theme[colors][groundColor]
    val shade = dayShade()
    return background(Brush.verticalGradient(0f to lerp(ground, shade, 0.21f), 1f to lerp(ground, shade, 0.15f)))
}

/** What a day's sky and the Moon before it are shaded with: ink with the sky's blue in it. */
@Composable
private fun dayShade(): Color = lerp(Theme[colors][text], Theme[colors][earthshine], 0.86f)

/** The widest a voice's words, the line over them and what stands under them get. */
private val VOICE_COLUMN = 640.dp

/** A phone mic's quiet range, opened up so that the light still visibly moves with it. */
internal fun lunaVoiceLevel(level: Float): Float = sqrt((level * 4f).coerceIn(0f, 1f))

/** What the light on the Moon's edge says ([LunaVoiceHorizon]); [voiceRim] finds it for a [VoiceSign]. */
internal enum class VoiceRim {
    /** The microphone is open: a thin line that swells as loud as you speak. */
    Listening,

    /** It connects, writes your words down or works on them: a point of light goes slowly along the line. */
    Working,

    /** Hermes speaks: the light spreads and warms with its voice. */
    Speaking,

    /** The microphone waits for a press: a thin, even line. */
    Ready,

    /** Muted, held by a phone call, or over: a dim grey line that gives no light. */
    Dark,
    ;

    /** It follows something, so it is drawn anew with every frame. */
    val moves: Boolean get() = this == Listening || this == Working || this == Speaking
}

internal fun voiceRim(sign: VoiceSign): VoiceRim = when (sign) {
    VoiceSign.Listening, VoiceSign.Hearing -> VoiceRim.Listening
    VoiceSign.Connecting, VoiceSign.Working -> VoiceRim.Working
    VoiceSign.Speaking -> VoiceRim.Speaking
    VoiceSign.Ready -> VoiceRim.Ready
    VoiceSign.Muted, VoiceSign.Paused, VoiceSign.Off -> VoiceRim.Dark
}

/** What went wrong and still stands. A note that nothing was heard is no trouble: it has a line of its own (Voice4VoiceNote). */
internal val VoiceChatState.trouble: String? get() = error?.takeUnless { it == voice4Note }

/**
 * The Moon's edge across a ground [width] pixels wide, [drop] lower at the sides than in the middle: a piece of a circle far
 * wider than the screen, whose highest point is at the top of the ground.
 */
@Immutable
internal class HorizonEdge(width: Float, drop: Float) {
    private val half = (width / 2).coerceAtLeast(1f)

    /** How far down the edge is where it leaves the ground. */
    val fall: Float = drop.coerceIn(1f, half)
    val radius: Float = (half * half + fall * fall) / (2 * fall)
    val centre: Offset = Offset(half, radius)

    /** Half of the arc that shows, in degrees. */
    val sweep: Float = asin((half / radius).coerceAtMost(1f)) * 180f / PI.toFloat()

    /** How far under its highest point the edge is, [x] from the middle. */
    fun below(x: Float): Float = radius - sqrt((radius * radius - x * x).coerceAtLeast(0f))
}

/**
 * What moves in the light: how loud the voice has been over the last moment, newest first, so that a swell starts over the
 * middle of the edge and runs out to both sides; how far the light spreads while Hermes speaks; and where the point of
 * light is while it works. Stepped once a frame and read only while drawing, so a voice costs a redraw and no more.
 */
@Stable
internal class RimVoice {
    private val trace = FloatArray(RIM_SAMPLES + 1)
    private val shape = FloatArray(RIM_SAMPLES + 1)
    private var loud = 0f
    private var part = 0f
    private var time = 0f

    /** Counts the steps. Drawing reads it, which is what draws each step. */
    var frame by mutableIntStateOf(0)
        private set

    /** How far the light spreads with Hermes's voice, 0..1. */
    var spread = 0f
        private set

    /** How bright the point of light is, 0..1; where it stands along the edge, -1..1, is [pointAt]. */
    var point = 0f
        private set

    /** The same [ago] ms before now. */
    fun pointAt(ago: Float = 0f): Float = sin((time - ago) / RIM_POINT_MS * 2f * PI.toFloat()) * RIM_POINT_REACH

    /** The highest the swell stands anywhere. */
    val highest: Float get() = maxOf(loud, trace.max())

    /** Everything has gone out, so there is nothing left to draw anew. */
    val resting: Boolean get() = highest < RIM_NOTHING && spread < RIM_NOTHING && point < RIM_NOTHING

    /** [ms] go by with [rim] as it is, and [level] (0..1) the voice that is heard. */
    fun step(ms: Float, rim: VoiceRim, level: Float) {
        time += ms
        val heard = if (rim == VoiceRim.Listening || rim == VoiceRim.Speaking) level.coerceIn(0f, 1f) else 0f
        loud += (heard - loud) * eased(ms, if (heard > loud) RIM_RISE_MS else RIM_FALL_MS)
        part += ms / RIM_SAMPLE_MS
        while (part >= 1f) {
            part -= 1f
            for (i in trace.lastIndex downTo 1) trace[i] = trace[i - 1]
            trace[0] = loud
        }
        shape()
        spread += ((if (rim == VoiceRim.Speaking) 0.35f + 0.65f * loud else 0f) - spread) * eased(ms, RIM_SPREAD_MS)
        point += ((if (rim == VoiceRim.Working) 1f else 0f) - point) * eased(ms, RIM_SPREAD_MS)
        frame++
    }

    /** How high the swell stands [i] samples out from the middle, 0..1: it dies away toward the sides. */
    fun at(i: Int): Float = shape[i]

    /** The [trace] as it stands now, smoothed, so that its two halves run into each other over the middle without a point. */
    private fun shape() {
        for (i in shape.indices) {
            val newer = if (i == 0) loud else trace[i - 1]
            val out = i.toFloat() / RIM_SAMPLES
            val left = 1f - out * out
            shape[i] = (trace[i] + (newer - trace[i]) * part) * left * left
        }
        repeat(RIM_SMOOTHED) {
            var before = shape[1]
            for (i in 0 until shape.lastIndex) {
                val here = shape[i]
                shape[i] = 0.25f * before + 0.5f * here + 0.25f * shape[i + 1]
                before = here
            }
        }
    }

    private fun eased(ms: Float, over: Float): Float = 1f - exp(-ms / over)
}

/**
 * How loud a voice may be at [ms] whose loudness isn't known here (a live call's comes over WebRTC): it rises and falls in
 * phrases and syllables, as speech does.
 */
internal fun speechSwell(ms: Float): Float {
    val t = ms / 1_000f
    val phrase = 0.55f + 0.45f * sin(t * 1.3f)
    val syllable = 0.5f + 0.5f * sin(t * 11f + 2f * sin(t * 3.1f))
    return 0.16f + 0.62f * phrase * syllable
}

/** [RimVoice] stepped with the screen's frames for as long as [rim] moves; null where motion is off, and the light stands even. */
@Composable
private fun rememberRimVoice(rim: VoiceRim, level: Float): RimVoice? {
    if (!lunaMotionAllowed()) return null
    val voice = remember { RimVoice() }
    val heard by rememberUpdatedState(lunaVoiceLevel(level))
    // The player says how loud a reply is only while someone watches.
    DisposableEffect(Unit) {
        Look4LipSync.watch()
        onDispose { Look4LipSync.unwatch() }
    }
    LaunchedEffect(voice, rim) {
        var last = withInfiniteAnimationFrameNanos { it }
        var spoken = 0f
        while (rim.moves || !voice.resting) {
            val now = withInfiniteAnimationFrameNanos { it }
            val ms = ((now - last) / 1_000_000f).coerceIn(0f, RIM_LONGEST_STEP_MS)
            last = now
            spoken += ms
            voice.step(ms, rim, if (rim == VoiceRim.Speaking) Look4LipSync.level() ?: speechSwell(spoken) else heard)
        }
    }
    return voice
}

/** The inks of the edge and its light: the [line] itself, the light [near] it and [far] from it, and the [warm] one of a voice. */
@Immutable
private data class RimInks(val line: Color, val near: Color, val far: Color, val warm: Color)

@Composable
private fun rimInks(rim: VoiceRim, night: Boolean, trouble: Boolean, tint: Color?): RimInks {
    val copper = Theme[colors][eclipse]
    val line = when {
        trouble -> copper
        rim == VoiceRim.Dark -> Theme[colors][textMuted]
        else -> Theme[colors][limb]
    }
    if (!night) {
        // White, and warm as a low sun while Hermes speaks; what a tint colours is that part of it.
        val white = Theme[colors][limb]
        if (trouble) return RimInks(line, lerp(white, copper, 0.16f), lerp(white, copper, 0.3f), lerp(white, copper, 0.3f))
        return RimInks(line, white, white, if (tint == null) DaySun else lerp(white, tint, 0.38f))
    }
    if (trouble) return RimInks(line, copper, copper, copper)
    val far = Theme[colors][accentLow]
    return RimInks(line, Theme[colors][accentHigh], if (tint == null) far else lerp(far, tint, 0.5f), tint ?: lerp(far, copper, 0.25f))
}

/** The warm part of the light by day. */
private val DaySun = Color(0xFFFFE8D0)

/**
 * The foot of a voice screen: the Moon's edge, wider than the screen, its body dark and its rim lit. The light on the rim is
 * the voice ([rim]): it swells with [level] while the microphone is open, spreads and warms while Hermes speaks, runs along
 * the edge as a point while it works, and is grey and dark while nothing is heard. In [trouble] it takes the copper of an
 * eclipse. The mood of a reply may lend it a [tint]. By day the same light stands on a silver sky, and the Moon before it
 * is silver too, darkest right under its edge.
 *
 * The edge touches the top of this box in its middle and stands [drop] lower at the sides; the light falls on what is above
 * it, for [reach] of its full distance, so the box goes behind the words (`Modifier.zIndex(-1f)`). [held] lights the ground
 * under a finger, where the whole foot is a key. Without motion ([lunaMotionAllowed]) the light stands even, and the words
 * say the rest.
 */
@Composable
internal fun LunaVoiceHorizon(
    rim: VoiceRim,
    level: Float,
    drop: Dp,
    modifier: Modifier = Modifier,
    reach: Float = 1f,
    trouble: Boolean = false,
    tint: Color? = null,
    held: Boolean = false,
    contentAlignment: Alignment = Alignment.BottomCenter,
    content: @Composable BoxScope.() -> Unit,
) {
    val night = lunaNight()
    val glowing = LocalGlow.current
    val voice = rememberRimVoice(rim, level)
    val inks = rimInks(rim, night, trouble, tint)
    val still = voice == null
    val line = animateColorAsState(inks.line, if (still) snap() else tween(RIM_FADE_MS), label = "rim")
    val strength = animateFloatAsState(rimLight(rim), if (still) snap() else tween(RIM_FADE_MS), label = "light")
    val ground = Theme[colors][groundColor]
    val press = Theme[colors][surface2]
    val shade = dayShade()
    val drawing = Modifier.drawWithCache {
        val edge = HorizonEdge(size.width, drop.toPx())
        val unit = 1.dp.toPx() * reach
        val falls = if (night) NightFalls else DayFalls
        val near = falls.near.light(inks.near, edge, unit)
        val far = falls.far.light(inks.far, edge, unit)
        val warm = falls.warm.light(inks.warm, edge, unit)
        // Where the light breaks through, as at the end of an eclipse: over the edge and on the Moon's ground.
        val flare = Brush.radialGradient(
            0f to inks.near, 0.05f to inks.near.copy(alpha = 0.92f), 0.13f to inks.near.copy(alpha = 0.55f), 0.28f to inks.near.copy(alpha = 0.24f),
            0.55f to inks.near.copy(alpha = 0.07f), 1f to inks.near.copy(alpha = 0f),
            center = Offset.Zero, radius = 1f,
        )
        val core = lerp(inks.near, Color.White, 0.7f)
        val body = Path().apply {
            moveTo(0f, edge.fall)
            arcTo(Rect(edge.centre, edge.radius), -90f - edge.sweep, 2 * edge.sweep, false)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        // By day the Moon stands before its light: silver, in its own shade right under the edge.
        val silver = if (night) null else silverGround(ground, shade, edge, 1.dp.toPx())
        val swell = Path()
        val fine = Stroke(1.6.dp.toPx())
        val dim = Stroke(1.2.dp.toPx())
        val soft = Stroke(5.dp.toPx())
        onDrawBehind {
            val light = strength.value
            val moving = voice?.takeIf { it.frame > 0 }
            val spread = moving?.spread ?: if (rim == VoiceRim.Speaking) RIM_STILL_SPREAD else 0f
            if (glowing) {
                if (light > 0f) drawFall(far, falls.far, edge, unit, light)
                if (spread > 0f) drawFall(warm, falls.warm, edge, unit, spread)
                if (light > 0f) drawFall(near, falls.near, edge, unit, light)
            }
            if (moving != null && moving.highest > RIM_NOTHING) drawSwell(moving, edge, swell, inks.near, RIM_SWELL * unit, falls.swell)
            val flares = moving?.takeIf { it.point > RIM_NOTHING }
            if (flares != null && glowing) drawFlare(flares, edge, flare, RIM_FLARE * unit)
            if (silver == null) drawPath(body, ground) else drawPath(body, silver)
            if (held) drawPath(body, press)
            if (glowing) drawEdge(edge, line.value, (if (night) 0.22f else 0.4f) * light, soft)
            drawEdge(edge, line.value, if (rim != VoiceRim.Dark) 0.95f else if (night) 0.75f else 0.32f, if (rim == VoiceRim.Dark) dim else fine)
            if (flares != null) {
                drawTrail(flares, edge, line.value)
                if (glowing) drawFlare(flares, edge, flare, RIM_FLARE * unit * if (night) 0.34f else 0.6f)
                drawCircle(core, radius = 2.6.dp.toPx(), center = flares.pointOn(edge), alpha = flares.point)
            }
        }
    }
    Box(modifier.fillMaxWidth().then(drawing), contentAlignment = contentAlignment, content = content)
}

/**
 * The Moon's ground at the foot of a [LunaVoicePage]: [LunaVoiceHorizon] with the [keys] at the bottom, clear of the system
 * bars, and [between] in the middle of what is left over them. It takes [least] of the height, more where they need it.
 * What is [under] them fills the ground: the key that all of it is in push to talk.
 */
@Composable
internal fun LunaVoiceGround(
    rim: VoiceRim,
    level: Float,
    layout: VoiceLayout,
    modifier: Modifier = Modifier,
    least: Dp = layout.ground,
    trouble: Boolean = false,
    tint: Color? = null,
    held: Boolean = false,
    under: @Composable BoxScope.() -> Unit = {},
    between: @Composable () -> Unit = {},
    keys: @Composable () -> Unit,
) {
    LunaVoiceHorizon(rim, level, layout.drop, modifier, trouble = trouble, tint = tint, held = held) {
        under()
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .heightIn(min = least)
                .padding(start = 12.dp, end = 12.dp, top = if (layout.roomy) 28.dp else 14.dp, bottom = if (layout.roomy) 32.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Nothing, first: the air over what is in the middle is then as much as under it.
            Spacer(Modifier)
            between()
            keys()
        }
    }
}

/** How much light the edge gives in each state, of what an open microphone does. */
private fun rimLight(rim: VoiceRim): Float = when (rim) {
    VoiceRim.Listening, VoiceRim.Speaking -> 1f
    VoiceRim.Working -> 0.72f
    VoiceRim.Ready -> 0.6f
    VoiceRim.Dark -> 0f
}

/** How a light falls off outside the edge: pairs of a distance in dp and how much of the light is left there. */
private class RimFall(vararg val steps: Float) {
    val to: Float get() = steps[steps.size - 2]

    fun light(ink: Color, edge: HorizonEdge, unit: Float): Brush {
        val end = edge.radius + to * unit
        val stops = Array(steps.size / 2) { i -> Pair((edge.radius + steps[2 * i] * unit) / end, ink.copy(alpha = steps[2 * i + 1])) }
        return Brush.radialGradient(*stops, center = edge.centre, radius = end)
    }
}

/** The lights round the edge: close to it, far from it, and the warm one of a voice; [swell] is how strongly a swell is drawn. */
private class RimFalls(val near: RimFall, val far: RimFall, val warm: RimFall, val swell: Float)

/** At night the light reaches far up a black sky. */
private val NightFalls = RimFalls(
    near = RimFall(0f, 0.48f, 3f, 0.40f, 6f, 0.32f, 12f, 0.18f, 20f, 0.063f, 30f, 0.01f, 36f, 0f),
    far = RimFall(0f, 0.38f, 3f, 0.37f, 12f, 0.32f, 30f, 0.235f, 47f, 0.165f, 70f, 0.10f, 100f, 0.057f, 150f, 0.026f, 200f, 0.012f, 260f, 0.005f, 320f, 0f),
    warm = RimFall(0f, 0.24f, 40f, 0.19f, 90f, 0.12f, 160f, 0.055f, 260f, 0.018f, 380f, 0f),
    swell = 1f,
)

/** By day it is as close to the edge, white on a pale sky, with a haze over it that shows a swell. */
private val DayFalls = RimFalls(
    near = RimFall(0f, 0.82f, 3f, 0.68f, 8f, 0.43f, 16f, 0.21f, 28f, 0.075f, 44f, 0.012f, 56f, 0f),
    far = RimFall(0f, 0.46f, 20f, 0.42f, 50f, 0.345f, 95f, 0.25f, 150f, 0.16f, 215f, 0.09f, 290f, 0.04f, 370f, 0.012f, 460f, 0f),
    warm = RimFall(0f, 0.86f, 30f, 0.76f, 70f, 0.58f, 120f, 0.37f, 180f, 0.19f, 260f, 0.07f, 350f, 0.015f, 430f, 0f),
    swell = 1.45f,
)

/** The Moon's ground by day: in [shade] under the edge, clearing over [SILVER_CLEARS] dp to a silver lighter than the page's. */
private fun silverGround(ground: Color, shade: Color, edge: HorizonEdge, dp: Float): Brush {
    val light = lerp(ground, Color.White, 0.25f)
    val far = (SILVER_CLEARS * dp / edge.radius).coerceAtMost(0.9f)
    val stops = Array(SILVER_STOPS + 1) { i ->
        val along = i / SILVER_STOPS.toFloat()
        (1f - far * (1f - along)) to lerp(light, shade, 0.10f * along + 0.22f * along * along * along)
    }
    return Brush.radialGradient(*stops, center = edge.centre, radius = edge.radius)
}

private const val SILVER_STOPS = 8

private const val SILVER_CLEARS = 150f

private fun DrawScope.drawFall(light: Brush, fall: RimFall, edge: HorizonEdge, unit: Float, alpha: Float) {
    val up = fall.to * unit
    drawRect(light, topLeft = Offset(0f, -up), size = Size(size.width, up + edge.fall + 1f), alpha = alpha.coerceIn(0f, 1f))
}

/** Where on [edge] the point of light is, or was [ago] ms before now. */
private fun RimVoice.pointOn(edge: HorizonEdge, ago: Float = 0f): Offset {
    val x = pointAt(ago) * edge.centre.x
    return Offset(edge.centre.x + x, edge.below(x))
}

/** The [flare] of the point of light, [radius] across the edge and longer along it. */
private fun DrawScope.drawFlare(voice: RimVoice, edge: HorizonEdge, flare: Brush, radius: Float) {
    val at = voice.pointOn(edge)
    withTransform({
        translate(at.x, at.y)
        rotate(asin((at.x - edge.centre.x) / edge.radius) * 180f / PI.toFloat(), Offset.Zero)
        scale(1.7f * radius, radius, Offset.Zero)
    }) { drawCircle(flare, radius = 1f, center = Offset.Zero, alpha = voice.point) }
}

/** What the point of light leaves of itself on the line behind it: more, the quicker it goes. */
private fun DrawScope.drawTrail(voice: RimVoice, edge: HorizonEdge, ink: Color) {
    var from = voice.pointOn(edge)
    for (i in 1..TRAIL_STEPS) {
        val to = voice.pointOn(edge, i * TRAIL_STEP_MS)
        val left = 1f - i / (TRAIL_STEPS + 1f)
        drawLine(ink, from, to, strokeWidth = (1.6f + 2.4f * left).dp.toPx(), alpha = voice.point * left * left)
        from = to
    }
}

private fun DrawScope.drawEdge(edge: HorizonEdge, ink: Color, alpha: Float, stroke: Stroke) {
    drawArc(
        ink, startAngle = -90f - edge.sweep, sweepAngle = 2 * edge.sweep, useCenter = false, topLeft = Offset(edge.centre.x - edge.radius, 0f),
        size = Size(edge.radius * 2, edge.radius * 2), alpha = alpha.coerceIn(0f, 1f), style = stroke,
    )
}

/**
 * The voice's swell on the edge, [high] pixels at its loudest: light that is brightest at the line and gone at the swell's
 * top, laid on in layers too thin to be seen as such.
 */
private fun DrawScope.drawSwell(voice: RimVoice, edge: HorizonEdge, path: Path, ink: Color, high: Float, strength: Float) {
    val half = size.width / 2
    // The Moon's ground covers what is under the edge.
    val foot = edge.fall + 1f
    for (layer in SwellLayers) {
        path.reset()
        var lastX = 0f
        var lastY = 0f
        for (j in -RIM_SAMPLES..RIM_SAMPLES) {
            val out = half * j / RIM_SAMPLES
            val down = edge.below(out)
            // Straight up from the Moon's ground, which leans outward toward the sides.
            val up = voice.at(abs(j)) * high * layer.height / edge.radius
            val x = half + out * (1f + up)
            val y = down + (down - edge.radius) * up
            if (j == -RIM_SAMPLES) path.moveTo(x, y) else path.quadraticTo(lastX, lastY, (lastX + x) / 2, (lastY + y) / 2)
            lastX = x
            lastY = y
        }
        path.lineTo(lastX, lastY)
        path.lineTo(size.width, foot)
        path.lineTo(0f, foot)
        path.close()
        drawPath(path, ink, alpha = (layer.light * strength).coerceAtMost(1f))
    }
}

/** One layer of a swell: its [height] and [light], of the whole. */
private class SwellLayer(val height: Float, val light: Float)

/** From a swell's top down to the line: over one another they come to [SWELL_PEAK] of light there and, eased, to none at the top. */
private val SwellLayers = List(SWELL_STEPS) { i ->
    fun reached(step: Int): Float = SWELL_PEAK * (step / SWELL_STEPS.toFloat()).pow(SWELL_EASE)
    SwellLayer(height = 1f - i / SWELL_STEPS.toFloat(), light = 1f - (1f - reached(i + 1)) / (1f - reached(i)))
}

private const val SWELL_STEPS = 14
private const val SWELL_PEAK = 0.66f
private const val SWELL_EASE = 1.6f

/** Samples of the voice from the middle of the edge to its side, and how long each stands for: a swell is out of sight in 1.3 s. */
internal const val RIM_SAMPLES = 40
private const val RIM_SAMPLE_MS = 32f
private const val RIM_SMOOTHED = 9
private const val RIM_RISE_MS = 45f
private const val RIM_FALL_MS = 170f
private const val RIM_SPREAD_MS = 240f
private const val RIM_LONGEST_STEP_MS = 64f
private const val RIM_NOTHING = 0.004f

/** The point of light goes from one side to the other and back in this time, and stops short of the sides. */
private const val RIM_POINT_MS = 7_600f
private const val RIM_POINT_REACH = 0.86f

/** What the point leaves behind it, in steps of so long each. */
private const val TRAIL_STEPS = 16
private const val TRAIL_STEP_MS = 42f

/** The size of the point's flare and of the loudest swell, in dp. */
private const val RIM_FLARE = 54f
private const val RIM_SWELL = 30f

/** How far the light of Hermes's voice spreads where nothing moves. */
private const val RIM_STILL_SPREAD = 0.5f
private const val RIM_FADE_MS = 420

/** The small moon beside a [sign]'s words: how much of it is lit, and what in. */
internal fun voiceMark(sign: VoiceSign): Pair<Float, PhaseTone> = when (sign) {
    VoiceSign.Listening -> 0.34f to PhaseTone.Working
    VoiceSign.Hearing -> 0.66f to PhaseTone.Working
    VoiceSign.Connecting -> 0.14f to PhaseTone.Working
    VoiceSign.Working -> 0.5f to PhaseTone.Working
    VoiceSign.Speaking -> 1f to PhaseTone.Lit
    VoiceSign.Ready, VoiceSign.Muted, VoiceSign.Paused, VoiceSign.Off -> 0f to PhaseTone.Quiet
}

/**
 * What the voice is doing, in a word or two beside its small moon: the top of the voice screen, of its folded panel and of a
 * call. [muted] says a shut microphone after words that say something else. [note] is a quiet line under them: the tool at
 * work, or why the microphone is shut. [trouble] turns the moon copper. With no words (a chat that is fading out, or one
 * whose words stand elsewhere on the page) only what is [leading] is left. A caller whose line isn't part of a key merges it
 * for screen readers.
 */
@Composable
internal fun LunaVoiceState(
    sign: VoiceSign,
    words: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    muted: Boolean = false,
    trouble: Boolean = false,
    /** Before the moon: the picture of the bot that speaks. */
    leading: (@Composable () -> Unit)? = null,
) {
    if (words.isBlank()) return Box(modifier) { leading?.invoke() }
    val (lit, tone) = if (trouble) 1f to PhaseTone.NeedsYou else voiceMark(sign)
    val style = Theme[typography][label].copy(fontSize = 15.sp, lineHeight = 20.sp)
    // No live region: the word turns with every breath you take, and the microphone could hear a screen reader say so.
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) Box(Modifier.padding(end = 10.dp)) { leading() }
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PhaseMark(lit, size = VoiceMarkSize, tone = tone)
                Text(words, style = style, color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (muted) Text(stringResource(Res.string.voice_muted), style = style, color = Theme[colors][textTertiary], maxLines = 1)
            }
            if (!note.isNullOrBlank()) {
                Text(
                    note, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = VoiceMarkSize + 10.dp),
                )
            }
        }
    }
}

/**
 * [sign]'s glyph in two tones, [size] across, nothing behind it: lit while the microphone is open ([lit]), quiet otherwise.
 * Silent: it stands beside the words that say the same.
 */
@Composable
internal fun LunaVoiceSignDisc(sign: VoiceSign, modifier: Modifier = Modifier, size: Dp = 28.dp, lit: Boolean = sign.live) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        UnstyledIcon(sign.icon.duotone(), contentDescription = null, tint = Theme[colors][if (lit) accentText else textSecondary], modifier = Modifier.size(size * 0.7f))
    }
}

/**
 * The voice on one line, for a page that has no room for the Moon's edge, in the shape of what goes on ([VoiceMeter]): a line
 * that swells in its middle with your voice or with Hermes's, one with a point of light on it while it works, one that is cut
 * through while you're muted, a dim even one at rest. The caller has already smoothed [level]; [time] runs once round for
 * Hermes's own beat. Silent: the words beside it say the same.
 */
@Composable
internal fun LunaVoiceMeter(meter: VoiceMeter, level: Float, time: Float, modifier: Modifier = Modifier) {
    val open = Theme[colors][accentText]
    val quiet = Theme[colors][textMuted]
    val swell = remember { Path() }
    Canvas(modifier.size(METER_WIDTH, METER_HEIGHT).clearAndSetSemantics {}) {
        val middle = size.height / 2
        val line = 1.5.dp.toPx()
        val ends = line / 2
        fun even(ink: Color, from: Float, to: Float) = drawLine(ink, Offset(from, middle), Offset(to, middle), line, StrokeCap.Round)
        when (meter) {
            VoiceMeter.Wave, VoiceMeter.Voice -> {
                swell.reset()
                for (side in listOf(-1f, 1f)) {
                    for (i in 0..METER_STEPS) {
                        val along = if (side < 0f) i else METER_STEPS - i
                        val high = size.height / 2 * voiceSwell(meter, along * 2f / METER_STEPS - 1f, level, time)
                        val x = size.width * along / METER_STEPS
                        if (side < 0f && i == 0) swell.moveTo(x, middle) else swell.lineTo(x, middle + side * high)
                    }
                }
                swell.close()
                drawPath(swell, open, alpha = 0.42f)
                even(open, ends, size.width - ends)
            }
            VoiceMeter.Dots -> {
                even(quiet, ends, size.width - ends)
                drawCircle(open, radius = 3.dp.toPx(), center = Offset(size.width / 2, middle))
            }
            VoiceMeter.Cut -> {
                val gap = 9.dp.toPx()
                even(quiet, ends, size.width / 2 - gap)
                even(quiet, size.width / 2 + gap, size.width - ends)
            }
            VoiceMeter.Rest -> even(quiet, ends, size.width - ends)
        }
    }
}

/**
 * How far something has come ([part], 0..1), as a thin line that fills with light: a voice on its way to the phone, the room
 * a long message has taken. Silent: the words beside it say how much.
 */
@Composable
internal fun LunaVoiceProgress(part: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(VoiceLine).background(Theme[colors][strokeStrong], CircleShape)) {
        if (part > 0f) Box(Modifier.fillMaxWidth(part.coerceAtMost(1f)).fillMaxHeight().background(Theme[colors][accentText], CircleShape))
    }
}

/**
 * A key on the Moon's ground with its [name] under it: a bare glyph, or, [lit], the one round key with the Moon's light on
 * it. [disc] is the height both kinds are centred in, so a row keeps its names on one line. [toggled] makes it a switch for
 * screen readers (Mute); [description] is what they read.
 */
@Composable
internal fun LunaVoiceKey(
    icon: ImageVector,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lit: Boolean = false,
    disc: Dp = VoiceKeyDisc,
    description: String = name,
    toggled: Boolean? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val under: @Composable (Modifier) -> Unit = { silent ->
        Text(
            name, style = lunaKeyName(), color = Theme[colors][if (toggled == true) text else textSecondary], textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = silent.padding(top = if (disc < VoiceKeyDisc) 4.dp else 8.dp),
        )
    }
    if (lit) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            TalkMoonButton(onClick, description, icon, size = disc)
            // A finger may land on the name as well; a screen reader has it on the disc.
            under(Modifier.clearAndSetSemantics {}.clickable(interaction, indication = null, onClick = onClick))
        }
        return
    }
    val ink = Theme[colors][text]
    Column(
        // All of its place takes the press, not only the glyph.
        modifier
            .fillMaxWidth()
            .handCursor()
            .then(
                if (toggled != null) {
                    Modifier.toggleable(toggled, interaction, indication = null, role = Role.Switch) { onClick() }
                } else {
                    Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
                },
            )
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.heightIn(min = disc), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(minOf(disc, 56.dp)).clip(CircleShape).background(pressFill(interaction)).indication(interaction, rememberHoverIndication(ink, CircleShape)),
                contentAlignment = Alignment.Center,
            ) {
                UnstyledIcon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(if (disc < VoiceKeyDisc) 26.dp else 28.dp))
            }
        }
        under(Modifier.clearAndSetSemantics {})
    }
}

/** The name under a key. It grows with the reader's font up to 1.3 times; past that, neighbours would run into each other. */
@Composable
internal fun lunaKeyName(): TextStyle {
    val density = LocalDensity.current
    val grown = density.fontScale.coerceAtMost(1.3f)
    return with(density) { Theme[typography][label].copy(fontSize = (14f * grown).dp.toSp(), lineHeight = (18f * grown).dp.toSp(), fontWeight = FontWeight.Medium) }
}

/**
 * The room for the words over the Moon's edge. They start at its top while they fit; once they don't, their end stands just
 * over the edge and stays there as more come, and what has gone by is a scroll away, fading where it leaves. Each new
 * [turn] shows the end again.
 */
@Composable
internal fun LunaVoiceWordsRoom(turn: Any?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(turn) { scroll.scrollTo(0) }
    // Reversed, the scroll starts at the end and stays there while words are added.
    Column(modifier.fadeWhereMore(scroll, length = WORDS_FADE, reversed = true).verticalScroll(scroll, reverseScrolling = true), content = content)
}

/**
 * One speaker's words over the Moon's edge, in the book serif. What is being said stands large in full ink, what was said
 * [before] smaller and quiet. With [follow] only the last sentence is being said, and those before it step back the same way.
 * What a barge-in cut off ([unsaid]) trails off after it, struck through. The [who] isn't written, as the line at the top
 * says who speaks; a screen reader has it before the words ([spoken] instead of them, where given), and hears them as they
 * come where they are [live].
 */
@Composable
internal fun LunaVoiceWords(
    who: String,
    words: String,
    /** The width of the column they stand in: a large font gives way before a line holds only a word or two. */
    across: Dp,
    roomy: Boolean,
    modifier: Modifier = Modifier,
    before: Boolean = false,
    follow: Boolean = false,
    unsaid: String = "",
    spoken: String = words,
    live: Boolean = false,
) {
    val quiet = voiceWordsBefore(across, roomy)
    val quietInk = Theme[colors][textTertiary]
    val from = remember(words, follow) { if (follow) sentenceStart(words) else 0 }
    val now = voiceWordsNow(words.length - from, across, roomy)
    val shown = remember(words, from, unsaid, before, quiet, now, quietInk) {
        if (before) AnnotatedString(words) else voicePassage(words, from, unsaid, quiet, now, quietInk)
    }
    Text(
        shown,
        style = if (before) quiet else now,
        color = if (before) quietInk else Theme[colors][text],
        modifier = modifier.fillMaxWidth().semantics {
            contentDescription = "$who. $spoken"
            if (live) liveRegion = LiveRegionMode.Polite
        },
    )
}

/** The type of the words being said, [chars] of them: the full size for a sentence, a step or two down for a long passage. */
@Composable
internal fun voiceWordsNow(chars: Int, across: Dp, roomy: Boolean): TextStyle {
    val size = voiceWordSize(chars, roomy)
    return Theme[typography][display].copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp).atMost(across * 0.105f)
}

/** The type of what was said before. */
@Composable
internal fun voiceWordsBefore(across: Dp, roomy: Boolean): TextStyle {
    val size = if (roomy) 23f else 19f
    return Theme[typography][title].copy(fontSize = size.sp, lineHeight = (size * 1.34f).sp).atMost(across * 0.075f)
}

/**
 * [words] as they stand on the page: up to [from] small and quiet, a little air, the rest large, and [unsaid] trailing off
 * after them. One text, so it reads and is read aloud as one.
 */
private fun voicePassage(words: String, from: Int, unsaid: String, quiet: TextStyle, now: TextStyle, quietInk: Color): AnnotatedString = buildAnnotatedString {
    fun line(height: TextUnit) = ParagraphStyle(lineHeight = height)
    val small = SpanStyle(color = quietInk, fontSize = quiet.fontSize, letterSpacing = quiet.letterSpacing)
    val said = words.substring(0, from).trimEnd()
    if (said.isNotEmpty()) {
        withStyle(line(quiet.lineHeight)) { withStyle(small) { append(said) } }
        // The space between two sentences is a line of its own: the air between the small words and the large.
        if (said.length < from) withStyle(line(now.fontSize * 0.45f)) { withStyle(SpanStyle(fontSize = 1.sp)) { append(' ') } }
    }
    withStyle(line(now.lineHeight)) {
        append(words.substring(from))
        if (unsaid.isNotBlank()) withStyle(small.copy(textDecoration = TextDecoration.LineThrough)) { append(unsaid) }
    }
}

/**
 * Where the sentence being said starts in [words]: after the last mark that ends one before it, 0 while the first still goes
 * on. A full stop counts only after a word of three letters and before something that can start a sentence, so "Dr. Bell" and
 * "z. B." stay whole.
 */
internal fun sentenceStart(words: String): Int {
    val end = words.trimEnd().length
    var i = end - 1
    // The marks that end the last sentence itself.
    while (i >= 0 && (words[i] in SENTENCE_ENDS || words[i] in CLOSING_MARKS)) i--
    while (i > 0) {
        val mark = words[i]
        if (mark in SENTENCE_ENDS || mark == '\n') {
            var next = i + 1
            while (next < end && words[next] in CLOSING_MARKS) next++
            if (mark in WIDE_ENDS || mark == '\n' || words[next].isWhitespace()) {
                while (next < end && words[next].isWhitespace()) next++
                val word = words.substring(0, i).takeLastWhile { it.isLetter() }.length
                if (!words[next].isLowerCase() && (mark != '.' || word >= 3)) return next
            }
        }
        i--
    }
    return 0
}

private const val SENTENCE_ENDS = ".!?…。！？"
private const val WIDE_ENDS = "。！？"
private const val CLOSING_MARKS = "\"'”’»)]」』）"

/**
 * A line the voice screens have to say for themselves (only noise was heard, the call is on standby): [icon] beside
 * [words], and at the end what can be done about it ([trailing]). The icon and the words carry it, its [tint] only helps.
 */
@Composable
internal fun LunaVoiceNotice(
    icon: ImageVector,
    words: String,
    modifier: Modifier = Modifier,
    tint: Color = Theme[colors][textSecondary],
    maxLines: Int = Int.MAX_VALUE,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        UnstyledIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(
            words,
            style = Theme[typography][bodySmall],
            color = Theme[colors][text],
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            // What can be done stands at the end of the line, not after the last word.
            modifier = Modifier.weight(1f, fill = trailing != null),
        )
        trailing?.invoke(this)
    }
}

/** A compact button's height where a thumb has to hit it: 48dp on a phone, its own under a mouse. */
@Composable
internal fun Modifier.lunaThumbHeight(): Modifier = if (LocalDesktopLayout.current) this else heightIn(min = 48.dp)

/** How thick a line is that says how far something has come. */
internal val VoiceLine = 2.5.dp

/** The lit key of a voice screen, and the height its neighbours are centred in. */
internal val VoiceKeyDisc = 72.dp
private val VoiceMarkSize = 14.dp

/** The meter's size where it has the room; a caller's own width or height wins. */
private val METER_WIDTH = 164.dp
private val METER_HEIGHT = 28.dp
private const val METER_STEPS = 48

/** How far in from an edge the words fade that go on past it. */
private val WORDS_FADE = 56.dp
