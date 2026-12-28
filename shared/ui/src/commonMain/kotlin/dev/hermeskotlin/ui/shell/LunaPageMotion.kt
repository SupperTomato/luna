package dev.hermeskotlin.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed

/** True around pages that open over another one: each then comes forward as it opens ([opensOver]). */
internal val LocalOpensOver = compositionLocalOf { false }

/** A page over another ([LocalOpensOver]) comes forward on its own ground, which goes before this and is there at once. */
@Composable
internal fun Modifier.opensOver(): Modifier = if (LocalOpensOver.current) comesForward(Unit, opened = true) else this

/**
 * What was under a page ([covered]) and is seen again: it settles back into its place from a hair nearer, the way Home
 * does when a chat is left. The page itself is gone at once, so their words never cross.
 */
@Composable
internal fun Modifier.comesBack(covered: Boolean): Modifier {
    val moves = lunaMotionAllowed()
    val under = remember { UnderPage() }
    val along = remember(covered) { Animatable(if (moves && under.was && !covered) 0f else 1f).also { under.was = covered } }
    LaunchedEffect(along) { along.animateTo(1f, tween(PAGE_MILLIS, easing = FORWARD)) }
    return graphicsLayer {
        alpha = shownFrom(along.value)
        val near = 1f + PAGE_PASSING * (1f - along.value)
        scaleX = near
        scaleY = near
    }
}

/**
 * The pages of one place, [depth] of them on top of each other: a page further in arrives from the side reading runs to,
 * and the one Back returns to from the other. The first is simply there.
 */
@Composable
internal fun Modifier.turnsPage(page: Any?, depth: Int): Modifier {
    val moves = lunaMotionAllowed()
    val turned = remember { TurnedPage() }
    val along = remember(page) { Animatable(if (moves && turned.depth > 0) 0f else 1f).also { turned.to(depth) } }
    LaunchedEffect(along) { along.animateTo(1f, tween(TURN_MILLIS, easing = TURNING)) }
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -turned.way else turned.way
    return graphicsLayer {
        alpha = shownFrom((along.value * 2f).coerceAtMost(1f))
        translationX = side * TURN.toPx() * (1f - along.value)
    }
}

/** The Moon comes up into its place, once each time Luna starts and when Home is in sight. Give it to the Moon alone: its light isn't cut off. */
@Composable
internal fun Modifier.moonrise(): Modifier {
    val moves = lunaMotionAllowed()
    val along = remember { Animatable(if (moves && !Moonrise.seen) 0f else 1f) }
    LaunchedEffect(Unit) {
        Moonrise.seen = true
        along.animateTo(1f, tween(RISE_MILLIS, delayMillis = RISE_WAITS_MILLIS, easing = RISING))
    }
    return graphicsLayer {
        alpha = (along.value * 3f).coerceAtMost(1f)
        translationY = RISE.toPx() * (1f - along.value)
        rotationZ = RISE_ROLL * (1f - along.value)
        // Each stroke by itself: a layer of its own would cut the moon's light off square.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/** Whether the Moon has come up since Luna started. */
internal object Moonrise {
    var seen = false
}

private class UnderPage {
    var was = false
}

private class TurnedPage {
    var depth = 0
        private set
    var way = 1f
        private set

    fun to(depth: Int) {
        way = if (depth >= this.depth) 1f else -1f
        this.depth = depth
    }
}

/**
 * How much of a page shows when it is [along] its way, 0 to 1. The page before it goes at once, so the next one is in
 * sight from its first frame: begun at nothing, it left the empty ground between the two for a moment.
 */
internal fun shownFrom(along: Float): Float = FIRST_SHOWN + (1f - FIRST_SHOWN) * along

private const val FIRST_SHOWN = 0.4f

/** How far to the side a turned page starts, and how long it takes to arrive: evenly enough for the eye to follow. */
private val TURN = 56.dp
private const val TURN_MILLIS = 320
private val TURNING = CubicBezierEasing(0.25f, 0.5f, 0.4f, 1f)

/** How far below its place the Moon starts, how long it takes to come up, and how far it rolls on the way, in degrees. */
private val RISE = 132.dp
private const val RISE_MILLIS = 1400
private const val RISE_ROLL = -20f

/** Until Home is in sight: Android leaves its own opening picture over a page's first moments. */
private const val RISE_WAITS_MILLIS = 420
private val RISING = CubicBezierEasing(0.25f, 0.6f, 0.3f, 1f)
