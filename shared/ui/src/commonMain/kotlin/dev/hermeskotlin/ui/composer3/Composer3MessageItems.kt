package dev.hermeskotlin.ui.composer3

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.designsystem.accentSoft
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.panelFill
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.CornerLeftUp
import dev.hermeskotlin.designsystem.icons.Forward
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SmilePlus
import dev.hermeskotlin.designsystem.icons.TableOfContents
import dev.hermeskotlin.designsystem.icons.TextQuote
import dev.hermeskotlin.designsystem.icons.Type
import dev.hermeskotlin.designsystem.icons.Undo2
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The composer3 rows of [message]'s menu (its long-press menu on a prompt, its More menu under a reply): Quote a
 * prompt, Forward…, Remind me about this, and Add reaction… on a reply the gateway can react to.
 */
@Composable
internal fun composer3MessageItems(message: ChatMessage): List<RowMenuItem> {
    val chat = LocalComposer3Chat.current ?: return emptyList()
    val body = forwardBody(message)
    if (body.isBlank()) return emptyList()
    val settled = when (message) {
        is ChatMessage.User -> !message.pending && !message.hidden
        is ChatMessage.Assistant -> !message.streaming
        else -> false
    }
    if (!settled) return emptyList()
    val quote = stringResource(Res.string.composer3_quote)
    val forward = stringResource(Res.string.composer3_forward)
    val remind = stringResource(Res.string.composer3_remind)
    val react = stringResource(Res.string.composer3_react_more)
    return listOfNotNull(
        RowMenuItem(quote, Glyphs.TextQuote) { chat.actions.replyTo(message.key, body) }.takeIf { message is ChatMessage.User },
        RowMenuItem(forward, Glyphs.Forward) { chat.forwarding = message }.takeIf { chat.canForward },
        RowMenuItem(remind, Glyphs.AlarmClock) {
            chat.schedule = scheduleDraftFor(body, fromComposer = false, reminder = true)
        }.takeIf { chat.jobs != null },
        RowMenuItem(react, Glyphs.SmilePlus) { chat.reactingTo = message.key }
            .takeIf { message is ChatMessage.Assistant && message.reactionRowId != null && chat.connected },
    )
}

/**
 * A transcript row's composer3 behaviour: lit for a moment after a jump to it (outline, quote), and on a phone a swipe to
 * the right quotes it in the composer, while Settings keeps that on. The quote mark that opens behind the row says so,
 * and lights up where letting go will do it.
 */
@Composable
fun Modifier.composer3Row(message: ChatMessage, canQuote: Boolean): Modifier {
    val chat = LocalComposer3Chat.current ?: return this
    val jumpedTo = chat.highlight == message.key
    val marked by animateFloatAsState(if (jumpedTo) 1f else 0f, if (lunaMotionAllowed()) tween(if (jumpedTo) 250 else 900) else snap())
    val mark = Theme[colors][accentSoft]
    val corner = Theme[radii][radiusMedium]
    val withMark = this.drawBehind {
        if (marked > 0f) {
            val out = 6.dp.toPx()
            drawRoundRect(
                mark.copy(alpha = mark.alpha * marked),
                topLeft = Offset(-out, -out),
                size = Size(size.width + 2 * out, size.height + 2 * out),
                cornerRadius = CornerRadius(corner.toPx()),
            )
        }
    }
    val body = forwardBody(message)
    val quotable = canQuote && body.isNotBlank() && when (message) {
        is ChatMessage.User -> !message.pending && !message.hidden
        is ChatMessage.Assistant -> !message.streaming
        else -> false
    }
    if (isDesktop || !quotable || !LocalAppSettings.current.composer3.swipeToQuote) return withMark
    val quoteLabel = stringResource(Res.string.composer3_quote)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offset = remember(message.key) { Animatable(0f) }
    // How far down the row the finger is, so that the mark opens beside it even where the row is taller than the screen.
    var finger by remember(message.key) { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 64.dp.toPx() }
    val quote by rememberUpdatedState { chat.actions.replyTo(message.key, body) }
    val pulled by remember(offset) { derivedStateOf { offset.value > 0f } }
    val sign = if (pulled) rememberVectorPainter(Glyphs.TextQuote.duotone()) else null
    val waiting = Theme[colors][textMuted]
    val ready = Theme[colors][accentText]
    return withMark
        .drawBehind {
            if (sign == null) return@drawBehind
            val side = 22.dp.toPx()
            val open = offset.value / (threshold * DRAG_SHARE)
            translate(((offset.value - side) / 2).coerceAtLeast(0f), (finger - side / 2).coerceIn(0f, (size.height - side).coerceAtLeast(0f))) {
                with(sign) { draw(Size(side, side), alpha = open.coerceIn(0f, 1f), colorFilter = ColorFilter.tint(if (open >= 1f) ready else waiting)) }
            }
        }
        .semantics { customActions = listOf(CustomAccessibilityAction(quoteLabel) { quote(); true }) }
        .graphicsLayer { translationX = offset.value }
        .pointerInput(message.key, threshold) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var dx = 0f
                // Only a drag to the right is taken; one to the left is left to the chat (its swipe to the next chat).
                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                    if (over > 0f) {
                        change.consume()
                        dx = over
                    }
                } ?: return@awaitEachGesture
                finger = down.position.y
                var passed = false
                horizontalDrag(start.id) { change ->
                    dx = (dx + change.positionChange().x).coerceIn(0f, threshold * 1.4f)
                    change.consume()
                    if (!passed && dx >= threshold) {
                        passed = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    scope.launch { offset.snapTo(dx * DRAG_SHARE) }
                }
                if (dx >= threshold) quote()
                scope.launch { offset.animateTo(0f, tween(180)) }
            }
        }
}

/** How much of the finger's way a swiped row goes with it. */
private const val DRAG_SHARE = 0.6f

/** [composer3Row] on a bare modifier, for a call site that can't import it. */
@Composable
fun composer3RowModifier(message: ChatMessage, canQuote: Boolean): Modifier = Modifier.composer3Row(message, canQuote)

/** The quoted line of a prompt sent with a quote ("> …" first), without the quote's own marks. */
internal fun quotedLine(text: String): String? {
    if (!text.startsWith("> ")) return null
    return text.substringAfter("> ").substringBefore('\n').replace("@\u2060", "@").removeSuffix("…").trim().takeIf { it.length >= 3 }
}

/** The message before [before] that [quote] was taken from, by its words; -1 when none is loaded. */
internal fun quotedIndex(messages: List<ChatMessage>, before: Int, quote: String): Int {
    val wanted = quote.replace(Regex("\\s+"), " ").trim()
    for (i in (before - 1) downTo 0) {
        val m = messages[i]
        val words = when (m) {
            is ChatMessage.User -> if (m.hidden) continue else m.text
            is ChatMessage.Assistant -> m.text
            else -> continue
        }.replace(Regex("\\s+"), " ").trim()
        if (words.startsWith(wanted)) return i
    }
    return -1
}

/**
 * Under a prompt sent with a quote, a quiet line on the prompt's own margin: a tap goes to the message quoted, lit for a
 * moment, with a way back.
 */
@Composable
fun Composer3QuoteJump(message: ChatMessage, messages: List<ChatMessage>, index: Int) {
    val chat = LocalComposer3Chat.current ?: return
    if (message !is ChatMessage.User) return
    val quote = quotedLine(message.text) ?: return
    val target = remember(messages, index, quote) { quotedIndex(messages, index, quote) }
    if (target < 0) return
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier
            // The press shows past the words on every side; the words themselves keep to the margin.
            .offset(x = -KEY_AIR)
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button) { chat.jumpTo(target, messages[target].key) }
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = KEY_AIR),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(Glyphs.CornerLeftUp.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(18.dp))
        Text(stringResource(Res.string.composer3_quote_jump), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
}

private val KEY_AIR = 12.dp

/** Lets the outline and the quotes move the transcript: [list] is its list, [onNavigate] what a reader's jump sets. */
@Composable
fun Composer3ListHook(list: LazyListState, onNavigate: () -> Unit) {
    val chat = LocalComposer3Chat.current ?: return
    val navigate by rememberUpdatedState(onNavigate)
    DisposableEffect(chat, list) {
        chat.list = list
        chat.onNavigate = { navigate() }
        onDispose {
            if (chat.list === list) {
                chat.list = null
                chat.onNavigate = {}
            }
        }
    }
}

/**
 * After a jump, the way back to where the reader was, on a key of its own over the chat; it goes by itself after a while.
 * It stands clear of the arrow to the chat's end, which has the same place and shows after most jumps.
 */
@Composable
fun Composer3ReturnPill(modifier: Modifier = Modifier) {
    val chat = LocalComposer3Chat.current ?: return
    val back = chat.returnTo
    LaunchedEffect(back) {
        if (back == null) return@LaunchedEffect
        delay(12_000)
        chat.forgetReturn()
    }
    val fades = lunaMotionAllowed()
    AnimatedVisibility(
        visible = back != null,
        modifier = modifier,
        enter = if (fades) fadeIn() else EnterTransition.None,
        exit = if (fades) fadeOut() else ExitTransition.None,
    ) {
        val shape = RoundedCornerShape(Theme[radii][radiusMedium])
        val press = remember { MutableInteractionSource() }
        val ink = Theme[colors][textColor]
        Row(
            Modifier
                // Inside what fades, so that the key's shadow does as well.
                .padding(start = PageGutter, end = PageGutter, top = PageGutter, bottom = OVER_THE_ARROW)
                .glass(shape, panelFill(), floating = true)
                .background(pressFill(press))
                .handCursor()
                .clickable(press, rememberHoverIndication(ink, shape), role = Role.Button, onClick = chat::jumpBack)
                .heightIn(min = MinTouchTarget)
                .padding(start = 14.dp, end = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(Glyphs.Undo2.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(20.dp))
            Text(stringResource(Res.string.composer3_jump_back), style = Theme[typography][label], color = ink)
        }
    }
}

/** The arrow to the chat's end and the air over it. */
private val OVER_THE_ARROW = 48.dp

/** The chat menu's composer3 rows: Outline (in a long chat) and Chat display. */
@Composable
fun Composer3ChatMenuActions(dismiss: () -> Unit) {
    val chat = Composer3Active.chat.collectAsState().value ?: return
    if (chat.offersOutline()) {
        SheetAction(stringResource(Res.string.composer3_outline_title), Glyphs.TableOfContents, {
            dismiss()
            chat.outlineOpen = true
        })
    }
    SheetAction(stringResource(Res.string.composer3_display_title), Glyphs.Type, {
        dismiss()
        chat.displayOpen = true
    })
}
