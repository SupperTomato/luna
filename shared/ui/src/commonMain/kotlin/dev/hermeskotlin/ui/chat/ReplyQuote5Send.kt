package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ReplyQuote5

/**
 * The structured quote (`reply_to`) for the composer's staged quote of message [key], whose pasted form is [prefix];
 * null when it should go pasted as before: the message is gone, has no stored row to name, or the text left after the
 * quote would read as a command.
 */
internal fun replyQuote5For(key: String, prefix: String, text: String, messages: List<ChatMessage>): ReplyQuote5? {
    if (!text.startsWith(prefix)) return null
    val rest = text.removePrefix(prefix)
    // Typed after the quote, a `/word` stays text the way it went before: behind the pasted quote.
    if (rest.isBlank() || rest.trimStart().startsWith("/")) return null
    val quoted = messages.firstOrNull { it.key == key } ?: return null
    return when (quoted) {
        is ChatMessage.User -> ReplyQuote5("user", quoted.text, rowId = quoted.rowId ?: quoted.reactionRowId, pasted = prefix)
        is ChatMessage.Assistant -> ReplyQuote5("assistant", quoted.text, rowId = quoted.reactionRowId, pasted = prefix)
        else -> null
    }?.normalized()
}

/** [text] with the quote pasted back in front, for a send that can't carry `reply_to` (a steer, the outbox). */
internal fun ReplyQuote5?.pastedBefore(text: String): String = if (this == null) text else pasted + text
