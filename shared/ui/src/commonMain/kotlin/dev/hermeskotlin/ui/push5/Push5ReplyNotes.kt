package dev.hermeskotlin.ui.push5

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageSquareReply
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.push5.Push5PendingReply
import dev.hermeskotlin.core.push5.Push5ReplyBook
import dev.hermeskotlin.core.push5.Push5ReplyFailure
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * push5 ([178]): above a chat's composer, the replies sent to it from a notification while the gateway was out of
 * reach: "sent from a notification" while the gateway hasn't taken it, and why when it failed. A delivered one leaves
 * the list: the chat itself shows it as the user's message. Draws nothing without the book (desktop, host tests).
 */
@Composable
fun Push5ReplyNotes(storedSessionId: String?) {
    if (storedSessionId == null) return
    val book = remember { runCatching { org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<Push5ReplyBook>() }.getOrNull() } ?: return
    val all by book.replies.collectAsState()
    if (all.none { it.session == storedSessionId }) return
    // A reply the gateway never answered fails after its window, while the chat is open too.
    LaunchedEffect(book) {
        while (true) {
            book.expire()
            delay(EXPIRE_EVERY_MS)
        }
    }
    val shown = remember(all, storedSessionId) { book.forSession(storedSessionId) }
    Push5ReplyNotesView(shown, onDismiss = book::dismiss)
}

/** The notes for [replies]: pure, so it can be drawn on its own. */
@Composable
internal fun Push5ReplyNotesView(replies: List<Push5PendingReply>, onDismiss: (String) -> Unit) {
    replies.forEach { reply -> Push5ReplyNote(reply, onDismiss) }
}

@Composable
private fun Push5ReplyNote(reply: Push5PendingReply, onDismiss: (String) -> Unit) {
    val failed = reply.state == Push5PendingReply.State.Failed
    Surface(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.Top) {
            // The icon, the title's line and the close button's glyph share one centre line.
            Box(Modifier.padding(top = 16.dp)) {
                UnstyledIcon(
                    if (failed) Glyphs.CircleAlert else Glyphs.MessageSquareReply,
                    contentDescription = null,
                    tint = if (failed) Theme[colors][danger] else Theme[colors][accentText],
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(Modifier.weight(1f).padding(start = 10.dp, end = 2.dp, top = 14.dp, bottom = 12.dp)) {
                Text(
                    stringResource(if (failed) Res.string.port5_push5_failed_title else Res.string.port5_push5_sent_title),
                    style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.SemiBold),
                    color = Theme[colors][dev.hermeskotlin.designsystem.text],
                )
                val words = reply.text
                Text(
                    if (words != null) "“$words”" else stringResource(Res.string.port5_push5_no_words),
                    // The user's own words, set apart from what Luna says about them.
                    style = Theme[typography][bodySmall].copy(fontStyle = if (words != null) FontStyle.Italic else FontStyle.Normal),
                    color = Theme[colors][textSecondary],
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    stringResource(if (failed) push5Reason(reply.failure) else Res.string.port5_push5_waiting),
                    style = Theme[typography][bodySmall],
                    // The icon says it failed; the reason reads in the calm text colour.
                    color = Theme[colors][textSecondary],
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_dismiss), onClick = { onDismiss(reply.id) })
        }
    }
}

/** What a failed reply's note says of why. */
internal fun push5Reason(failure: Push5ReplyFailure?): StringResource = when (failure) {
    Push5ReplyFailure.Post -> Res.string.port5_push5_reason_post
    Push5ReplyFailure.NoAnswer -> Res.string.port5_push5_reason_no_answer
    Push5ReplyFailure.NotOpen -> Res.string.port5_push5_reason_not_open
    Push5ReplyFailure.NotAllowed -> Res.string.port5_push5_reason_not_allowed
    Push5ReplyFailure.Stale -> Res.string.port5_push5_reason_stale
    Push5ReplyFailure.Rate -> Res.string.port5_push5_reason_rate
    Push5ReplyFailure.Session -> Res.string.port5_push5_reason_session
    Push5ReplyFailure.TooLong -> Res.string.port5_push5_reason_too_long
    Push5ReplyFailure.Profile -> Res.string.port5_push5_reason_profile
    Push5ReplyFailure.NotEnabled -> Res.string.port5_push5_reason_not_enabled
    Push5ReplyFailure.Other, null -> Res.string.port5_push5_reason_other
}

private const val EXPIRE_EVERY_MS = 30_000L
