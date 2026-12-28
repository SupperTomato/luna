package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ReplyQuote5
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.CornerUpLeft
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.composer3.LocalComposer3Chat
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Above a prompt sent with a structured quote (`display_metadata.reply_to`, ReplyQuote5): who was quoted and the start
 * of what they said. A tap goes to the quoted message when it's loaded, marked for a moment, with a way back (as the
 * pasted quote's jump does).
 */
@Composable
internal fun ReplyQuote5Header(message: ChatMessage, messages: List<ChatMessage>, index: Int) {
    val quote = (message as? ChatMessage.User)?.replyQuote ?: return
    val chat = LocalComposer3Chat.current
    val target = remember(messages, index, quote) { replyQuote5Index(messages, index, quote) }
    val who = stringResource(if (quote.author == "assistant") Res.string.chat5_quote_hermes else Res.string.chat5_quote_you)
    val jump = if (chat == null || target < 0) Modifier else Modifier.handCursor().clickable(
        interactionSource = null,
        indication = rememberHoverIndication(Theme[colors][textColor]),
        onClickLabel = stringResource(Res.string.chat5_quote_jump),
        onClick = { chat.jumpTo(target, messages[target].key) },
    )
    ReplyQuote5HeaderView(who, quote.excerpt, jump.semantics { contentDescription = "$who: ${quote.excerpt.take(200)}" })
}

/**
 * The header itself, from plain values (snapshots draw it alone): who was quoted, and under that the start of what they
 * said, both quieter than the prompt they stand over. Nothing is drawn round them. [modifier] makes them the way back to
 * what they quote.
 */
@Composable
internal fun ReplyQuote5HeaderView(who: String, excerpt: String, modifier: Modifier = Modifier) {
    val air = PageGutter - PageCardSide
    Column(
        Modifier
            .padding(bottom = 6.dp)
            // The pointer's light reaches past the words on both sides, as it does round a prompt.
            .reach(air, air)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .then(modifier)
            // The whole quote is the way back to what it quotes: a thumb's height.
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = air, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            UnstyledIcon(Glyphs.CornerUpLeft, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(14.dp))
            Text(who, style = Theme[typography][label], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            excerpt.replace(Regex("""\s+"""), " ").trim(),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Where the message [quote] names is among the [messages] before [before]: by its stored row, else by its words; -1
 * when it isn't loaded.
 */
internal fun replyQuote5Index(messages: List<ChatMessage>, before: Int, quote: ReplyQuote5): Int {
    val upTo = before.coerceAtMost(messages.size)
    quote.rowId?.let { row ->
        for (i in upTo - 1 downTo 0) {
            val m = messages[i]
            val rows = when (m) {
                is ChatMessage.User -> listOfNotNull(m.rowId, m.reactionRowId)
                is ChatMessage.Assistant -> listOfNotNull(m.reactionRowId)
                else -> emptyList()
            }
            if (row in rows) return i
        }
    }
    val wanted = quote.excerpt.replace(Regex("""\s+"""), " ").trim().take(200)
    if (wanted.length < 3) return -1
    for (i in upTo - 1 downTo 0) {
        val m = messages[i]
        val words = when (m) {
            is ChatMessage.User -> if (m.hidden || quote.author != "user") continue else m.text
            is ChatMessage.Assistant -> if (quote.author != "assistant") continue else m.text
            else -> continue
        }.replace(Regex("""\s+"""), " ").trim()
        if (words.startsWith(wanted)) return i
    }
    return -1
}
