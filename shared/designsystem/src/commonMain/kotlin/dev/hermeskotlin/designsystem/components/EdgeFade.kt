package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import kotlin.math.abs

/**
 * Lets what [scroll] moves fade out at an edge with more past it, so that what the edge cuts reads as more to come. It masks
 * the pixels themselves and lays no colour over them, so it holds over any ground. The fade comes up with how much more
 * there is, over its own [length]. Goes just before the scroll itself; [sideways] for a row, [reversed] for one that starts
 * at its end. What stands in a [ScrollbarBox] or scrolls with a [scrollbar] has it already.
 */
fun Modifier.fadeWhereMore(scroll: ScrollState, sideways: Boolean = false, length: Dp = EDGE_FADE, reversed: Boolean = false): Modifier = fadeEdges(
    sideways, length,
    scrolls = { scroll.maxValue in 1 until Int.MAX_VALUE },
    before = { (if (reversed) scroll.maxValue - scroll.value else scroll.value).toFloat() },
    after = { (if (reversed) scroll.value else scroll.maxValue - scroll.value).toFloat() },
)

/** The same for a lazy [list], or a lazy row that goes [sideways]. */
fun Modifier.fadeWhereMore(list: LazyListState, sideways: Boolean = false, length: Dp = EDGE_FADE): Modifier = fadeEdges(
    sideways, length,
    scrolls = { list.canScrollBackward || list.canScrollForward },
    before = { if (list.firstVisibleItemIndex > 0) Float.MAX_VALUE else list.firstVisibleItemScrollOffset.toFloat() },
    after = {
        val view = list.layoutInfo
        val last = view.visibleItemsInfo.lastOrNull()
        when {
            last == null -> 0f
            last.index < view.totalItemsCount - 1 -> Float.MAX_VALUE
            else -> (last.offset + last.size + view.afterContentPadding - view.viewportEndOffset).toFloat()
        }
    },
)

/**
 * For a [list] that runs on up behind a phone's status bar, [bar] high: what stands there thins out toward the edge of the
 * screen, so that the clock and the signs beside it can be read over it, and what is scrolled up there goes dark altogether
 * instead of running through them.
 */
fun Modifier.fadeUnderBar(list: LazyListState, bar: Dp): Modifier = if (bar <= 0.dp) this else this
    .graphicsLayer { compositingStrategy = if (size.maxDimension <= LAYER_MOST) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (size.maxDimension > LAYER_MOST) return@drawWithContent
        val scrolled = if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / EDGE_FADE.toPx()).coerceIn(0f, 1f)
        val foot = (bar + BAR_FADE_BELOW).toPx()
        val least = Color.Black.copy(alpha = BAR_LEAST * (1f - scrolled))
        // Once it moves, it is gone before it reaches the clock.
        drawRect(
            Brush.verticalGradient(0f to least, bar.toPx() * scrolled / foot to least, 1f to Color.Black, startY = 0f, endY = foot),
            size = Size(size.width, foot),
            blendMode = BlendMode.DstIn,
        )
    }

/** Fades the two ends by how many pixels lie [before] and [after] what is in view. */
private fun Modifier.fadeEdges(sideways: Boolean, length: Dp, scrolls: () -> Boolean, before: () -> Float, after: () -> Float): Modifier {
    val plain = Paint()
    return drawWithContent { fadesEdges(plain, sideways, length, scrolls, before, after) }
}

private fun ContentDrawScope.fadesEdges(plain: Paint, sideways: Boolean, length: Dp, scrolls: () -> Boolean, before: () -> Float, after: () -> Float) {
    val whole = if (sideways) size.width else size.height
    val reach = length.toPx().coerceAtMost(whole / 3)
    val fades = reach > 0f && scrolls()
    // A row starts at the right where one reads from there.
    val turned = sideways && layoutDirection == LayoutDirection.Rtl
    val first = if (fades) ((if (turned) after() else before()) / reach).coerceIn(0f, 1f) else 0f
    val last = if (fades) ((if (turned) before() else after()) / reach).coerceIn(0f, 1f) else 0f
    if (first <= 0f && last <= 0f) return drawContent()
    // Drawn by itself first, so that the mask takes nothing from what is behind it, and with room at the other two sides:
    // a row lit up over the margin, or a card's shadow, isn't cut there while the rest scrolls.
    val aside = PAST_THE_SIDES.toPx()
    val room = if (sideways) Rect(0f, -aside, size.width, size.height + aside) else Rect(-aside, 0f, size.width + aside, size.height)
    drawContext.canvas.saveLayer(room, plain)
    drawContent()
    fadeEdge(sideways, room, from = reach, to = 0f, gone = first)
    fadeEdge(sideways, room, from = whole - reach, to = whole, gone = last)
    drawContext.canvas.restore()
}

/** Takes away what is drawn between [from], where all of it stays, and [to], where as much as [gone] of it goes. */
private fun DrawScope.fadeEdge(sideways: Boolean, room: Rect, from: Float, to: Float, gone: Float) {
    if (gone <= 0f) return
    // Slow at both ends: a straight run to nothing would look cut where it gets there.
    val mask = Array(FADE_STEPS + 1) { step ->
        val along = step / FADE_STEPS.toFloat()
        along to Color.Black.copy(alpha = 1f - gone * along * along * (3f - 2f * along))
    }
    val at = minOf(from, to)
    val length = abs(to - from)
    drawRect(
        if (sideways) Brush.horizontalGradient(*mask, startX = from, endX = to) else Brush.verticalGradient(*mask, startY = from, endY = to),
        topLeft = if (sideways) Offset(at, room.top) else Offset(room.left, at),
        size = if (sideways) Size(length, room.height) else Size(room.width, length),
        blendMode = BlendMode.DstIn,
    )
}

/** `horizontalScroll(rememberScrollState())` for a row, a table or a line of code that fades at an end with more past it. */
@Composable
fun Modifier.sidewaysScroll(): Modifier {
    val scroll = rememberScrollState()
    return fadeWhereMore(scroll, sideways = true).horizontalScroll(scroll)
}

/** A [LazyColumn] that fades at an edge with more past it, for a list with no [ScrollbarBox] round it. */
@Composable
fun FadingColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: LazyListScope.() -> Unit,
) {
    TellsTheHead(state)
    LazyColumn(modifier.fadeWhereMore(state, length = edgeFade()), state, contentPadding, verticalArrangement = verticalArrangement, horizontalAlignment = horizontalAlignment, content = content)
}

/** How far in from an edge the fade begins: less on a desktop, whose rows are lower and are stepped through with the keys. */
@Composable
fun edgeFade(): Dp = if (LocalDesktopLayout.current) 20.dp else EDGE_FADE

private val EDGE_FADE = 36.dp

/** In how many steps the mask follows its curve. */
private const val FADE_STEPS = 6

/** How far past its sides what scrolls is still drawn: as far as the scroll itself lets it be. */
private val PAST_THE_SIDES = 30.dp

/** How far below the status bar what runs up behind it is all there, and how much of it is left at the screen's edge at rest. */
private val BAR_FADE_BELOW = 22.dp
private const val BAR_LEAST = 0.3f

/** What is larger than a layer may be on every device is simply cut. */
private const val LAYER_MOST = 4096f
