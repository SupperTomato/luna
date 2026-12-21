package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.composables.icons.lucide.CornerUpLeft
import com.composables.icons.lucide.Lucide
import com.composeunstyled.UnstyledIcon
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ReplyQuote5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.composer3.LocalComposer3Chat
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
    val jump = stringResource(Res.string.chat5_quote_jump)
    val goes = chat != null && target >= 0
    ReplyQuote5HeaderView(
        who,
        quote.excerpt,
        Modifier.semantics {
            contentDescription = "$who: ${quote.excerpt.take(200)}"
            if (goes) onClick(jump) { chat?.jumpTo(target, messages[target].key); true }
        }.then(if (goes) Modifier.clickable { chat?.jumpTo(target, messages[target].key) } else Modifier),
    )
}

/** The header itself, from plain values (snapshots draw it alone). */
@Composable
internal fun ReplyQuote5HeaderView(who: String, excerpt: String, modifier: Modifier = Modifier) {
    // Rounded above, nearly square below: it sits on the prompt's bubble, as a reply's quote does.
    val round = Theme[radii][radiusMedium]
    val shape = RoundedCornerShape(topStart = round, topEnd = round, bottomStart = 4.dp, bottomEnd = 4.dp)
    Box(Modifier.fillMaxWidth().padding(bottom = 2.dp), contentAlignment = Alignment.CenterEnd) {
        Row(
            Modifier
                .widthIn(max = 260.dp)
                .heightIn(min = 40.dp)
                .height(IntrinsicSize.Min)
                .clip(shape)
                .background(Theme[colors][surface2], shape)
                .then(modifier)
                .padding(end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp).width(3.dp).fillMaxHeight().clip(RoundedCornerShape(percent = 50)).background(Theme[colors][accent]))
            Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    UnstyledIcon(Lucide.CornerUpLeft, contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(12.dp))
                    Text(who, style = Theme[typography][caption], color = Theme[colors][accentText], maxLines = 1)
                }
                Text(
                    excerpt.replace(Regex("""\s+"""), " ").trim(),
                    style = Theme[typography][caption],
                    color = Theme[colors][textSecondary],
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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
