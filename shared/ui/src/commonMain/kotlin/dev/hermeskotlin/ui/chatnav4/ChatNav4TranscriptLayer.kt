package dev.hermeskotlin.ui.chatnav4

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.ui.chats3.chats3PinnedHeight

/**
 * The recents switcher's two-finger gestures on the transcript, while Settings › Chats › Getting around has them on;
 * nothing otherwise. Watches without taking: a pinch or swipe is acted on only once it is made out, and never when a
 * view under the fingers (a wide table, a code block, a card's pinch) used the movement itself.
 */
object ChatNav4Gestures {
    @Composable
    fun Modifier.recents(): Modifier {
        val host = LocalChatNav4Host.current ?: return this
        if (!host.settings.recentsGestures) return this
        val current by rememberUpdatedState(host)
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        return pointerInput(rtl) {
            val tracker = TwoFingerTracker(swipePx = SWIPE_DISTANCE.toPx())
            awaitEachGesture {
                var othersConsumed = false
                while (true) {
                    // After the views under the fingers have had the event: a sideways movement one of them took (a wide
                    // table, a code block, a card's pinch) rules the touch out. The list's own up-and-down scroll doesn't.
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    if (event.changes.any { it.isConsumed && sidewaysMove(it.position - it.previousPosition) }) othersConsumed = true
                    val down = event.changes.filter { it.pressed }.associate { it.id.value to it.position }
                    when (val made = tracker.update(down, othersConsumed, rtl)) {
                        is TwoFingerGesture.Swipe -> {
                            val host = current
                            chatNav4Neighbour(host.recents(), host.openId, made.forward)?.let(host.open)
                        }
                        TwoFingerGesture.Pinch -> current.recentsShown = true
                        null -> Unit
                    }
                    if (down.isEmpty()) break
                }
            }
        }
    }
}

/**
 * chatnav4's parts drawn over a chat's transcript, from ChatScreen's list: the sticky prompt and the timeline rail
 * when turned on, and the recent chats when opened. [top] and [bottom] are how far the bar and the
 * composer float over the transcript; [wideRail] says the wide screens' prompt rail is drawn already, and [onJump]
 * stops the list following its end before one of these moves it.
 */
@Composable
fun ChatNav4TranscriptLayer(
    messages: List<ChatMessage>,
    listState: LazyListState,
    top: Dp,
    bottom: Dp,
    wideRail: Boolean = false,
    onJump: () -> Unit = {},
) {
    val host = LocalChatNav4Host.current ?: return
    // Under the line of pinned messages come a side chat's way back, or a chat's side chats, and then the prompt.
    val first = top + chats3PinnedHeight()
    val strip = SideChatStrip(host, first)
    if (host.settings.stickyPrompt) StickyPrompt(messages, listState, if (strip) first + 40.dp else first, onJump)
    if (host.settings.timelineRail && !wideRail) TimelineRail(messages, listState, top, bottom, onJump)
    ChatEmojiAsker(host, messages)
    ChatNav4RecentsLayer(host, top, bottom)
}

/**
 * The ground for a line that stands over the transcript's top: opaque, so the chat isn't read through it, and fading out
 * just under it, so a line of the chat going there dissolves instead of being cut, as it does under the bar.
 */
@Composable
internal fun Modifier.overTranscript(): Modifier {
    val ground = Theme[colors][groundColor]
    return drawBehind {
        drawRect(ground)
        val fade = FADE_BELOW.toPx()
        drawRect(
            Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), startY = size.height, endY = size.height + fade),
            topLeft = Offset(0f, size.height),
            size = Size(size.width, fade),
        )
    }
}

/** How far below a line over the transcript the chat is still fading in. */
private val FADE_BELOW = 14.dp

/** How far both fingers go sideways before a swipe moves to another chat. */
private val SWIPE_DISTANCE = 72.dp

/** A movement more across than up or down. */
internal fun sidewaysMove(delta: Offset): Boolean = kotlin.math.abs(delta.x) > kotlin.math.abs(delta.y)
