package dev.hermeskotlin.ui.bots

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.strokeStrong
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// The bots as a small solar system: Hermes' Moon in the middle, the others' worlds on one thin ellipse round it.

/** A bot with a place in the system, by its [key], and how [near] it stands: 1 for one at work, 0 for one long idle. */
internal data class Orbiter(val key: String, val near: Float)

/**
 * Whether the bots are drawn as a system: with one to seven [others] round Hermes, on a page [width] wide, at a text
 * size its names have room for. Not where the page has to be [plain] (a cover screen, high contrast, E Ink). The list
 * says it all anywhere else.
 */
internal fun botsAsSystem(others: Int, width: Dp, fontScale: Float, plain: Boolean): Boolean =
    !plain && others in 1..Seats.size && width >= NARROWEST && fontScale <= LARGEST_TEXT

/**
 * How near a bot stands for what it does: right in front while it is [busy] (at work, or held up on the user), then a
 * step further off the longer it has been idle. [idleSeconds] is null for one that never did anything.
 */
internal fun botNearness(busy: Boolean, idleSeconds: Double?): Float = when {
    busy -> 1f
    idleSeconds == null -> 0f
    idleSeconds < 3_600 -> 0.7f
    idleSeconds < 86_400 -> 0.45f
    idleSeconds < 604_800 -> 0.2f
    else -> 0f
}

/**
 * Where [others] worlds stand on the ellipse, in degrees clockwise from its right end (90 is the front), the front
 * places first. Not evenly: each keeps clear of the Moon, of its name and of its neighbours' names.
 */
internal fun systemSeats(others: Int): List<Float> = Seats.getOrNull(others - 1).orEmpty()

/** Each of [orbiters]' place by its key: the nearest get the front ones, and as near ones theirs in the order they come. */
internal fun seatedOrbiters(orbiters: List<Orbiter>): Map<String, Float> =
    orbiters.sortedByDescending { it.near }.zip(systemSeats(orbiters.size)) { one, seat -> one.key to seat }.toMap()

/** The way round from [from] to [to], in degrees, whichever way is the shorter. */
internal fun turnBetween(from: Float, to: Float): Float = ((to - from) % 360f + 540f) % 360f - 180f

/**
 * The measures of a system on a page [width] wide with [others] worlds in it. Its ellipse leans a little, as an orbit
 * does on a chart of the sky. A narrow phone has smaller worlds on a rounder one; past a phone's width it stops growing.
 */
@Immutable
internal data class SystemPlan(val width: Dp, val others: Int) {
    private val fit = (width / 412.dp).coerceIn(0.84f, 1.15f)

    /** The ellipse's half axes. */
    private val across: Dp = minOf(width / 2 - 54.dp, 172.dp)
    private val down: Dp = if (others <= 4) 94.dp else 112.dp

    /** How far the ellipse reaches above and below the Moon's middle. */
    val tall: Dp = sqrt((across.value * LeanSin).let { it * it } + (down.value * LeanCos).let { it * it }).dp

    val moon: Dp = 92.dp * fit

    /** The room a world has for its name across, so that it stays clear of its neighbours'. */
    val cell: Dp = minOf(100.dp, across * 0.85f)

    /** A world's size for how [near] it stands. */
    fun world(near: Float): Dp = (44.dp + 18.dp * near.coerceIn(0f, 1f)) * fit

    /** Where the ellipse passes at [turn], from the Moon's middle. */
    fun place(turn: Float): DpOffset {
        val angle = turn * PI / 180
        val x = across * cos(angle).toFloat()
        val y = down * sin(angle).toFloat()
        return DpOffset(x * LeanCos - y * LeanSin, x * LeanSin + y * LeanCos)
    }
}

/**
 * The bots as a small solar system on a page [width] wide: [moon] in the middle and a [world] for each of [orbiters] on
 * one thin ellipse round it, nearer and larger the more it does. Both are handed the size of what they draw and put
 * [SYSTEM_AIR] over it and its name under it, centred. As the page opens, the worlds come round the last of their way;
 * one that starts or stops working moves to its new place along the ellipse. Where nothing may move they stand there at
 * once. The ellipse is one line, drawn again only while they move: brightest in front, dimmer where it passes behind the
 * Moon, and gone by the time it reaches a name.
 */
@Composable
internal fun BotSystem(
    orbiters: List<Orbiter>,
    width: Dp,
    modifier: Modifier = Modifier,
    moon: @Composable (size: Dp) -> Unit,
    world: @Composable (key: String, size: Dp) -> Unit,
) {
    val plan = remember(width, orbiters.size) { SystemPlan(width, orbiters.size) }
    val seats = remember(orbiters) { seatedOrbiters(orbiters) }
    val motion = lunaMotionAllowed()
    // Once a visit: scrolled away and back, the worlds are where they were.
    var arrived by rememberSaveable { mutableStateOf(false) }
    val arrival = remember { Animatable(if (arrived || !motion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (arrival.value < 1f) arrival.animateTo(1f, tween(ARRIVE_MS, easing = LinearOutSlowInEasing))
        arrived = true
    }
    val turns = orbiters.map { one -> key(one.key) { rememberTurn(seats[one.key] ?: 0f, motion) } }
    var line by remember { mutableStateOf<SystemLine?>(null) }
    val ink = Theme[colors][strokeStrong]
    Layout(
        content = {
            orbiters.forEach { one -> key(one.key) { Box { world(one.key, plan.world(one.near)) } } }
            Box { moon(plan.moon) }
        },
        modifier = modifier.fillMaxWidth().drawBehind {
            val (middle, names) = line ?: return@drawBehind
            val path = Path()
            val fade = LINE_FADE.toPx()
            // The light on the line by the way one looks at it from the middle, which is how a sweep of colour goes round.
            val light = ArrayList<Pair<Float, Color>>(ELLIPSE_STEPS + 2)
            for (step in 0 until ELLIPSE_STEPS) {
                val spot = plan.place(step * 360f / ELLIPSE_STEPS)
                val at = Offset(middle.x + spot.x.toPx(), middle.y + spot.y.toPx())
                if (step == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
                val clear = (names.minOfOrNull { it.distanceTo(at) } ?: fade) / fade
                val front = (spot.y / plan.tall + 1f) / 2f
                val way = (atan2(spot.y.value, spot.x.value) / (2 * PI).toFloat() + 1f) % 1f
                light += way to ink.copy(alpha = ink.alpha * clear.coerceIn(0f, 1f) * (LINE_BEHIND + (1f - LINE_BEHIND) * front))
            }
            path.close()
            light.sortBy { it.first }
            // Round once: it ends in the light it began with.
            val start = light.first().second
            light.add(0, 0f to start)
            light += 1f to start
            drawPath(path, Brush.sweepGradient(*light.toTypedArray(), center = middle), style = Stroke(LINE_WIDTH.toPx()))
        },
    ) { measurables, constraints ->
        val cell = Constraints(maxWidth = plan.cell.roundToPx())
        val center = Constraints(maxWidth = maxOf(plan.cell, plan.moon).roundToPx())
        val placeables = measurables.mapIndexed { i, child -> child.measure(if (i < orbiters.size) cell else center) }
        val faces = orbiters.map { plan.world(it.near) } + plan.moon
        val ends = orbiters.map { plan.place(seats[it.key] ?: 0f) } + DpOffset.Zero

        // From the Moon's middle to the top of what stands at [spot].
        fun top(i: Int, spot: DpOffset): Float = (spot.y - faces[i] / 2 - SYSTEM_AIR).toPx()

        // As tall as the places they end in ask for, so what is under the system stands still while they move.
        val above = minOf(-plan.tall.toPx(), placeables.indices.minOf { top(it, ends[it]) })
        val below = maxOf(plan.tall.toPx(), placeables.indices.maxOf { top(it, ends[it]) + placeables[it].height })
        layout(constraints.maxWidth, (below - above).roundToInt()) {
            val middle = Offset(constraints.maxWidth / 2f, -above)
            val back = (1f - arrival.value) * ARRIVE_TURN
            val names = placeables.mapIndexed { i, child ->
                val spot = if (i < turns.size) plan.place(turns[i].value - back) else DpOffset.Zero
                val x = middle.x + spot.x.toPx() - child.width / 2f
                val y = middle.y + top(i, spot)
                // Those in front of the Moon over it, those behind it under it.
                child.place(x.roundToInt(), y.roundToInt(), zIndex = spot.y.value)
                Rect(x - NAME_AIR.toPx(), y + (SYSTEM_AIR + faces[i]).toPx(), x + child.width + NAME_AIR.toPx(), y + child.height)
            }
            line = SystemLine(middle, names)
        }
    }
}

/** What the ellipse is drawn by: where the Moon's [middle] is, and the [names] it keeps clear of. */
private data class SystemLine(val middle: Offset, val names: List<Rect>)

/** How far [at] is from this rectangle: nothing within it. */
private fun Rect.distanceTo(at: Offset): Float =
    Offset(maxOf(left - at.x, 0f, at.x - right), maxOf(top - at.y, 0f, at.y - bottom)).getDistance()

/** Where a world is on the ellipse. Given another [seat] it goes there the shorter way round, or at once without [motion]. */
@Composable
private fun rememberTurn(seat: Float, motion: Boolean): Animatable<Float, AnimationVector1D> {
    val turn = remember { Animatable(seat) }
    LaunchedEffect(seat, motion) {
        val end = turn.value + turnBetween(turn.value, seat)
        if (motion) turn.animateTo(end, tween(MOVE_MS, easing = FastOutSlowInEasing)) else turn.snapTo(end)
    }
    return turn
}

/** The places of one to seven worlds, each list's front ones first. */
private val Seats = listOf(
    listOf(38f),
    listOf(38f, 208f),
    listOf(42f, 168f, 300f),
    listOf(132f, 38f, 205f, 318f),
    listOf(107f, 35f, 179f, 323f, 251f),
    listOf(95f, 155f, 35f, 215f, 335f, 275f),
    listOf(86f, 138f, 35f, 189f, 344f, 241f, 292f),
)

/** The narrowest page the names have room on, and the largest text they fit at. */
private val NARROWEST = 300.dp
private const val LARGEST_TEXT = 1.2f

/** How far the ellipse leans, to the right as it rises. */
private const val LEAN = -9.0
private val LeanCos = cos(LEAN * PI / 180).toFloat()
private val LeanSin = sin(LEAN * PI / 180).toFloat()

/** Over a face in what [BotSystem] is given, for the light of the one that is pressed or open. */
internal val SYSTEM_AIR = 6.dp

/** Between a name and where the ellipse ends for it, and over how long a way it goes out before that. */
private val NAME_AIR = 5.dp
private val LINE_FADE = 30.dp

/** How thick the ellipse is, and how much of its light it keeps at its farthest, behind the Moon. */
private val LINE_WIDTH = 1.25.dp
private const val LINE_BEHIND = 0.45f

/** The ellipse's straight pieces, too short to be seen as such. */
private const val ELLIPSE_STEPS = 180

/** How far round the worlds come as the page opens, and how long that and a move to another place take. */
private const val ARRIVE_TURN = 16f
private const val ARRIVE_MS = 1100
private const val MOVE_MS = 700
