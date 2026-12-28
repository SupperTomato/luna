package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.replyThreadCount
import dev.hermeskotlin.core.chat.replyThreadRoot
import dev.hermeskotlin.core.chat.replyThreadRowId
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.DialogStatusBarAppearance
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.home.LunaUnreadDot
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Where a thread's pages stand: on a desktop in the pane beside the chat, on a phone over the whole screen, on the same
 * ground as every other page. There they keep clear of the screen's edges and of the keyboard. A page with something of its
 * own at the screen's foot ([ownFoot]), a composer's horizon or a list that scrolls on under the system's bar, looks after
 * that edge itself.
 */
@Composable
internal fun ThreadSurface(docked: Boolean, onDismiss: () -> Unit, ownFoot: Boolean = false, content: @Composable () -> Unit) {
    if (docked) return content()
    val color = Theme[colors][background]
    Dialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        DialogStatusBarAppearance(lightBackground = color.luminance() > 0.5f)
        val edges = WindowInsets.safeDrawing
        val clear = if (ownFoot) Modifier.windowInsetsPadding(edges.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding() else Modifier.windowInsetsPadding(edges)
        Box(Modifier.fillMaxSize().background(color).halo().then(clear)) { content() }
    }
}

/** A reply thread has something not yet read: the small lit moon of what is new. */
@Composable
internal fun ThreadDot(modifier: Modifier = Modifier) =
    PhaseMark(1f, modifier, size = 9.dp, contentDescription = stringResource(Res.string.bots_unread))

private fun ChatMessage?.preview() = when (this) {
    is ChatMessage.User -> if (hidden) "" else text
    is ChatMessage.Assistant -> text
    else -> ""
}.take(180).replace('\n', ' ').trim()

private fun ChatMessage.writtenAt(): Double? = when (this) {
    is ChatMessage.User -> timestamp
    is ChatMessage.Assistant -> timestamp
    else -> null
}

/**
 * The reply threads of a chat, the one with the newest message first, as lines of the ledger the chats themselves are listed
 * in: when it was last written in, what it is about, the last thing said, and how many replies it has. A lit moon marks one
 * with an answer not yet read.
 */
@Composable
internal fun BotThreadList(state: ChatState, onOpen: (Long) -> Unit, onClose: () -> Unit, onOlder: () -> Unit) {
    val links = state.replyThreads
    // Scope profile links to this conversation. A retired Bot Chat can share the same profile.
    val latest = remember(state.messages, links) {
        state.messages.asReversed().mapNotNull { message ->
            message.replyThreadRoot(links)?.let { it to message }
        }.distinctBy { it.first }
    }
    val originals = remember(state.messages, links) { state.messages.associateBy { it.replyThreadRowId(links) } }
    ThreadSurface(isDesktop, onClose, ownFoot = true) {
        Column(Modifier.fillMaxSize().wrapContentWidth().widthIn(max = READING_WIDTH)) {
            ThreadHeader(stringResource(Res.string.chat_reply_threads), isDesktop, onClose, large = true, modifier = Modifier)
            if (latest.isEmpty() && !state.loadingOlder) {
                Box(Modifier.weight(1f).navigationBarsPadding()) { NoThreads(state.olderMessages, onOlder) }
            } else {
                val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                FadingColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp + foot)) {
                    items(latest, key = { it.first }) { (root, last) ->
                        ThreadRow(
                            about = originals[root].preview(),
                            last = last,
                            replies = state.replyThreadCount(root),
                            unread = links?.unreadAnswer(root) != null,
                            onOpen = { onOpen(root) },
                        )
                    }
                    if (state.loadingOlder) item {
                        UnderWayLine(stringResource(Res.string.chat_loading_older))
                    } else if (state.olderMessages) item {
                        WordKey(stringResource(Res.string.chat_threads_older), onOlder, Modifier.padding(start = PageGutter - WordKeyAir, top = 4.dp))
                    }
                }
            }
        }
    }
}

/** One thread: [about] is the message it hangs from, blank when that isn't loaded or has no words. */
@Composable
private fun ThreadRow(about: String, last: ChatMessage, replies: Int, unread: Boolean, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    LedgerRow(
        time = ledgerTime(last.writtenAt()),
        title = about.ifEmpty { stringResource(Res.string.chat_reply_thread) },
        modifier = Modifier
            .padding(horizontal = PageCardSide)
            .clip(shape)
            .handCursor()
            .clickable(
                interactionSource = null,
                indication = rememberHoverIndication(Theme[colors][textColor], shape),
                onClickLabel = stringResource(Res.string.chat_view_reply_thread, replies),
                role = Role.Button,
                onClick = onOpen,
            ),
        detail = last.preview(),
        fresh = unread,
        gutter = PageGutter - PageCardSide,
        after = {
            Text(
                pluralStringResource(Res.plurals.models_usage_replies, replies, replies),
                style = Theme[typography][caption],
                color = Theme[colors][textTertiary],
                maxLines = 1,
            )
        },
        mark = if (unread) ({ LunaUnreadDot() }) else null,
    )
}

/** No threads: how to start one, or, while only the chat's end is loaded, a look further back for them. */
@Composable
private fun NoThreads(more: Boolean, onOlder: () -> Unit) {
    if (more) {
        EmptyState(Glyphs.MessagesSquare, stringResource(Res.string.moon_chat_threads_none_loaded), "") {
            Button(stringResource(Res.string.chat_threads_older), onClick = onOlder, variant = ButtonVariant.Secondary)
        }
    } else {
        EmptyState(Glyphs.MessagesSquare, stringResource(Res.string.moon_chat_threads_none), stringResource(Res.string.moon_chat_threads_how))
    }
}
