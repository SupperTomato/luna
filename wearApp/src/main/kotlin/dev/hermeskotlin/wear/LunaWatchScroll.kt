package dev.hermeskotlin.wear

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.material3.ScreenScaffold

/** What the clock takes of the top arc, on the smallest dial. */
internal val WatchClockInset = 28.dp

/** The room between the clock and the foot of the page: words that stand in the middle of a page are given all of it. */
internal val LocalPageRoom = compositionLocalOf { 0.dp }

/** Where a page's words start, under the clock and clear of anything the system draws there. */
@Composable
internal fun pageTop(): Dp {
    val safe = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }
    return maxOf(WatchClockInset.onDial, safe)
}

/** The extra travel that brings the last line of a page without a foot above a flat chin or the keyboard. */
@Composable
private fun pageEnd(): Dp = 36.dp.onDial + with(LocalDensity.current) { WindowInsets.safeDrawing.getBottom(this).toDp() }

/**
 * One page of the watch that scrolls, with one contract for rotary input, the clock, the edge indicator and insets. With a
 * [foot] the Moon's edge and the page's key stand over its end, and the last line comes to rest above them. [behind] is
 * drawn under the words and stays where it is.
 *
 * Item 0 is the page's top and the one after its last is its end, so what [content] adds counts from 1. The list brings
 * the middle of an item to the middle of the screen: without the two, a page that begins or ends with something taller
 * than the screen could only be opened somewhere inside of it.
 */
@Composable
internal fun LunaWatchList(
    state: TransformingLazyColumnState,
    foot: WatchFoot? = null,
    spacing: Dp = 4.dp,
    behind: (@Composable BoxScope.() -> Unit)? = null,
    content: TransformingLazyColumnScope.() -> Unit,
) {
    WatchPage {
        val top = pageTop()
        val bottom = if (foot == null) pageEnd() else footRoom(maxHeight, foot.near)
        val room = (maxHeight - top - bottom).coerceAtLeast(0.dp)
        ScreenScaffold(scrollState = state, contentPadding = PaddingValues(top = top, bottom = bottom)) { padding ->
            Box(Modifier.fillMaxSize()) {
                behind?.invoke(this)
                CompositionLocalProvider(LocalPageRoom provides room) {
                    TransformingLazyColumn(
                        state = state,
                        contentPadding = padding,
                        modifier = Modifier.fillMaxSize().watchScrollEdges(state, foot = foot != null),
                        verticalArrangement = Arrangement.spacedBy(spacing, Alignment.Top),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        item(key = "page top") { Spacer(Modifier) }
                        content()
                        item(key = "page end") { Spacer(Modifier) }
                    }
                }
                // What stands behind the words is seen down to the edge until something scrolls over it.
                if (foot != null) MoonFoot(foot, state, veil = behind == null || state.canScrollBackward)
            }
        }
    }
}

/**
 * The night the words go under at a page's ends. Over the clock it is whole, so that a line never runs through the time,
 * and from there it lets go on the curve the phone's edges have. Each end's comes on as the page leaves that end. On true
 * black narrow veils suffice: no full-screen layer on every scroll frame. A [foot] has its own.
 */
@Composable
private fun Modifier.watchScrollEdges(state: TransformingLazyColumnState, foot: Boolean): Modifier {
    val left by remember(state) { derivedStateOf { state.canScrollBackward } }
    val more by remember(state) { derivedStateOf { state.canScrollForward } }
    val over = animateFloatAsState(if (left) 1f else 0f, tween(VEIL_MILLIS), label = "over")
    val under = animateFloatAsState(if (more && !foot) 1f else 0f, tween(VEIL_MILLIS), label = "under")
    val clock = CLOCK_VEIL.onDial
    return drawWithCache {
        val topHeight = clock.toPx()
        val endHeight = END_VEIL.toPx()
        val top = Brush.verticalGradient(*nightVeil(CLOCK_SHARE), endY = topHeight)
        val end = Brush.verticalGradient(*nightVeil(0f), startY = size.height, endY = size.height - endHeight)
        onDrawWithContent {
            drawContent()
            if (over.value > 0f) drawRect(top, size = Size(size.width, topHeight), alpha = over.value)
            if (under.value > 0f) drawRect(end, topLeft = Offset(0f, size.height - endHeight), size = Size(size.width, endHeight), alpha = under.value)
        }
    }
}

/** Night, whole for the first [held] of its way and then clearing on a curve that has no edge at either end. */
private fun nightVeil(held: Float): Array<Pair<Float, Color>> = Array(VEIL_STEPS + 1) { step ->
    val along = step / VEIL_STEPS.toFloat()
    (held + (1f - held) * along) to WatchNight.copy(alpha = 1f - along * along * (3f - 2f * along))
}

/** How far down the veil under the clock reaches on the smallest dial, and how much of that is the clock's own. */
private val CLOCK_VEIL = 46.dp
private const val CLOCK_SHARE = 0.44f

/** The same at a page's end, where there is only the edge of the dial. */
private val END_VEIL = 30.dp

private const val VEIL_STEPS = 8
private const val VEIL_MILLIS = 180
