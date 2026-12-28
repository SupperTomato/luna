package dev.hermeskotlin.ui.chat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section as sectionStyle
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * A thin rail beside a long chat's transcript with one tick per prompt the user sent, those on screen longer and lit.
 * Under a pointer or a finger the ticks near it grow, and the prompts they stand for are named beside them; letting go
 * jumps to the one pointed at. The ticks are drawn in one pass however many prompts there are, so a chat of thousands
 * stays light. Covers the pages loaded so far; the arrow at its top loads the page before. The idea is hermes-flux's
 * PromptNavigatorRail (hermes-flux @f67b5e7, MIT), written afresh here.
 */

/** A prompt the rail marks: [index] is its place in the transcript's list. */
internal data class PromptMark(val index: Int, val text: String)

/** The user's prompts in [messages], in order. */
internal fun promptMarks(messages: List<ChatMessage>): List<PromptMark> =
    messages.mapIndexedNotNull { index, message ->
        (message as? ChatMessage.User)?.let { PromptMark(index, it.text.replace(Regex("""\s+"""), " ").trim()) }
    }

/** Where the [ordinal]th of [count] prompts' tick sits, as a fraction of the rail's height: spread evenly. */
internal fun promptRailFraction(ordinal: Int, count: Int): Float = if (count <= 0) 0f else (ordinal + 0.5f) / count

/** The prompt a press at [fraction] of the rail's height falls on, of [count]. */
internal fun promptRailOrdinalAt(fraction: Float, count: Int): Int =
    if (count <= 0) -1 else floor(fraction.coerceIn(0f, 0.9999f) * count).toInt().coerceIn(0, count - 1)

/** The prompts named while the one at [ordinal] of [count] is pointed at: that one, and up to [LENS] on either side. */
internal fun promptRailLens(ordinal: Int, count: Int): IntRange = max(0, ordinal - LENS)..min(count - 1, ordinal + LENS)

@Composable
internal fun PromptNavigatorRail(
    messages: List<ChatMessage>,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    /** The reader moved the list: it stops following the end. */
    onJump: () -> Unit,
    /** Loads the page before the oldest loaded; null when there is none. */
    onLoadOlder: (() -> Unit)?,
) {
    val prompts = remember(messages) { promptMarks(messages) }
    if (prompts.size < MIN_PROMPTS) return
    val scope = rememberCoroutineScope()
    var height by remember { mutableIntStateOf(0) }
    // Where the pointer or the finger is, and still where it was once it leaves: what it opened closes in its place.
    var at by remember { mutableFloatStateOf(0f) }
    var over by remember { mutableStateOf(false) }
    val open = animateFloatAsState(if (over) 1f else 0f, if (lunaMotionAllowed()) tween(if (over) 120 else 220) else snap(), label = "prompt rail")
    val opened by remember { derivedStateOf { open.value > 0f } }
    val pointed by remember(prompts) { derivedStateOf { promptRailOrdinalAt(if (height == 0) 0f else at / height, prompts.size) } }
    val visible by remember(prompts) {
        derivedStateOf {
            val shown = listState.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.index }
            prompts.indices.filterTo(HashSet()) { prompts[it].index in shown }
        }
    }
    val dim = Theme[colors][textMuted]
    val lit = Theme[colors][accentText]
    val label = stringResource(Res.string.port2_prompt_rail)
    Column(modifier.width(RAIL_WIDTH)) {
        if (onLoadOlder != null) OlderKey(onLoadOlder)
        Box(
            Modifier.weight(1f).fillMaxWidth().semantics { contentDescription = label }
                .onSizeChanged { height = it.height }
                .handCursor()
                .pointerInput(prompts) {
                    awaitPointerEventScope {
                        var pressed = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: continue
                            when (event.type) {
                                PointerEventType.Enter, PointerEventType.Move -> {
                                    at = change.position.y
                                    over = true
                                }
                                PointerEventType.Press -> {
                                    pressed = true
                                    at = change.position.y
                                    over = true
                                    change.consume()
                                }
                                PointerEventType.Release -> {
                                    val target = prompts.getOrNull(pointed)
                                    // One that comes consumed already is no letting go: the system took the touch, for its back swipe.
                                    if (pressed && !change.isConsumed && target != null) {
                                        onJump()
                                        scope.launch { listState.scrollToItem(target.index) }
                                    }
                                    pressed = false
                                    // A finger lifts away, and a mouse may let go off the rail: nothing stays shown for either.
                                    if (change.type != PointerType.Mouse || change.isOutOfBounds(size, extendedTouchPadding)) over = false
                                }
                                PointerEventType.Exit -> if (!pressed) over = false
                            }
                        }
                    }
                },
        ) {
            // Before the ticks, which stay clear of the words' ground.
            if (opened && height > 0) RailWords(prompts, pointed, height, Modifier.graphicsLayer { alpha = open.value })
            Canvas(Modifier.fillMaxSize()) {
                val count = prompts.size
                // Ticks thin out as they crowd, never under a pixel.
                val thickness = max(1f, min(2.dp.toPx(), size.height / count - 1f))
                val reach = TICK_REACH.toPx()
                val ltr = layoutDirection == LayoutDirection.Ltr
                for (ordinal in 0 until count) {
                    val y = promptRailFraction(ordinal, count) * size.height
                    val on = ordinal in visible
                    val rest = (if (on) TICK_ON else TICK_OFF).toPx()
                    val near = (1f - abs(y - at) / reach).coerceAtLeast(0f) * open.value
                    val width = rest + (size.width - rest) * near * near
                    drawRect(
                        if (on || (ordinal == pointed && open.value > 0f)) lit else dim,
                        Offset(if (ltr) size.width - width else 0f, y - thickness / 2),
                        Size(width, thickness),
                    )
                }
            }
        }
    }
}

/** Over the ticks while the chat has a page before the oldest one loaded. */
@Composable
private fun OlderKey(onLoadOlder: () -> Unit) {
    val label = stringResource(Res.string.port2_prompt_rail_older)
    val press = remember { MutableInteractionSource() }
    Tooltip(label) {
        Box(
            Modifier
                .size(RAIL_WIDTH, MinTouchTarget)
                .handCursor()
                .clickable(press, rememberHoverIndication(Theme[colors][textColor], CircleShape), role = Role.Button, onClick = onLoadOlder),
            contentAlignment = Alignment.CenterEnd,
        ) {
            UnstyledIcon(Glyphs.ChevronUp, contentDescription = label, tint = Theme[colors][textTertiary], modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * The prompts round the one pointed at, each on a line of its own that ends beside the rail: the [pointed] one in full ink,
 * level with its tick, the others fainter the farther they are from it. They reach over the conversation, so each has the
 * page's ground under it ([softGround]).
 */
@Composable
private fun RailWords(prompts: List<PromptMark>, pointed: Int, railHeight: Int, modifier: Modifier = Modifier) {
    val style = Theme[typography][sectionStyle]
    val inks = listOf(Theme[colors][textColor], Theme[colors][textSecondary], Theme[colors][textTertiary], Theme[colors][textMuted])
    val lens = promptRailLens(pointed, prompts.size)
    val grounds = @Composable { lens.forEach { _ -> Box(Modifier.softGround()) } }
    val words = @Composable {
        lens.forEach { ordinal ->
            Text(prompts[ordinal].text.ifEmpty { "…" }, style = style, color = inks[abs(ordinal - pointed)], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Layout(
        contents = listOf(grounds, words),
        // Before the rail, whatever the rail's own width.
        modifier = Modifier
            .layout { measurable, _ ->
                val beside = measurable.measure(Constraints(maxWidth = (WORDS_MOST + WORDS_RIM * 2).roundToPx()))
                layout(0, 0) { beside.placeRelative(-beside.width + (WORDS_RIM - WORDS_GAP).roundToPx(), 0) }
            }
            .then(modifier),
    ) { (strips, lines), constraints ->
        val rim = WORDS_RIM.roundToPx()
        val said = lines.map { it.measure(Constraints(maxWidth = (constraints.maxWidth - rim * 2).coerceAtLeast(0))) }
        val behind = strips.mapIndexed { n, strip -> strip.measure(Constraints.fixed(said[n].width, said[n].height)) }
        val width = said.maxOf { it.width } + rim * 2
        val line = said.maxOf { it.height }
        // With room for every line they stand level with their ticks; where the ticks crowd, line under line.
        val step = max(railHeight / prompts.size.toFloat(), line.toFloat())
        val middle = (promptRailFraction(pointed, prompts.size) * railHeight).coerceAtMost(railHeight - line / 2f).coerceAtLeast(line / 2f)
        layout(width, railHeight) {
            fun stand(parts: List<Placeable>) = parts.forEachIndexed { n, part ->
                val y = middle + (lens.first + n - pointed) * step
                // One that would stand past the rail's end is left out.
                if (y >= line / 2f && y <= railHeight - line / 2f || lens.first + n == pointed) {
                    part.placeRelative(width - rim - part.width, (y - part.height / 2f).roundToInt())
                }
            }
            // All the ground first, so that none of it covers the line before.
            stand(behind)
            stand(said)
        }
    }
}

/** A chat needs this many prompts before a rail helps. */
private const val MIN_PROMPTS = 4

/** How many prompts are named before and after the one pointed at. */
private const val LENS = 3

/** The strip that takes the pointer. The ticks stand at its end, and fill it where the pointer is. */
private val RAIL_WIDTH = 28.dp

/** A tick at rest, and one whose prompt is on screen. */
private val TICK_OFF = 9.dp
private val TICK_ON = 16.dp

/** How far from the pointer a tick still grows. */
private val TICK_REACH = 56.dp

/** The most of a line the words take, the air between them and the rail, and how far their ground goes on around them. */
private val WORDS_MOST = 340.dp
private val WORDS_GAP = 8.dp
private val WORDS_RIM = 24.dp
