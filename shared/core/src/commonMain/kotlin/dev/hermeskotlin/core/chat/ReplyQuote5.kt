package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * A quote-reply sent as `reply_to` on `prompt.submit` (Hermes 1.0.8, `agent/reply_quote.py`): the gateway keeps it in the
 * user row's `display_metadata.reply_to`, so every client draws the quote above the prompt after a reload, and frames
 * the excerpt for the model on that turn only. [author] is `user` or `assistant`; [excerpt] at most 2,000 characters;
 * one of [messageId] or [rowId] names the message quoted.
 *
 * [pasted] is what goes in front of the prompt's text instead when the gateway refuses `reply_to` (older Hermes):
 * today's pasted quote, so nothing of the quote is lost. It never goes on the wire.
 *
 * Bounds as in hermes-mobile's ReplyToTarget (https://github.com/Hy4ri/hermes-mobile @b8e618df2, Apache-2.0).
 */
data class ReplyQuote5(
    val author: String,
    val excerpt: String,
    val messageId: String? = null,
    val rowId: Long? = null,
    val pasted: String = "",
) {
    /** A copy inside the gateway's bounds, or null when it would be refused or dropped there. */
    fun normalized(): ReplyQuote5? {
        val who = author.trim().lowercase().takeIf { it in AUTHORS } ?: return null
        val words = excerpt.trim().let { if (it.length > MAX_EXCERPT) cut(it, MAX_EXCERPT) else it }.takeIf { it.isNotEmpty() } ?: return null
        val message = messageId?.trim()?.takeIf { it.isNotEmpty() }?.let { cut(it, MAX_MESSAGE_ID) }
        val row = rowId?.takeIf { it > 0 }
        if (message == null && row == null) return null
        return copy(author = who, excerpt = words, messageId = message, rowId = row)
    }

    /** The `reply_to` object `prompt.submit` takes. */
    fun toJson(): JsonObject = buildJsonObject {
        put("author", author)
        put("excerpt", excerpt)
        messageId?.let { put("message_id", it) }
        rowId?.let { put("row_id", it) }
    }

    companion object {
        const val MAX_EXCERPT = 2_000
        const val MAX_MESSAGE_ID = 256
        private val AUTHORS = setOf("user", "assistant")

        /** [text] cut to [max] characters without leaving half a surrogate pair at the end. */
        private fun cut(text: String, max: Int): String =
            text.take(max).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }.trimEnd()
    }
}

/** The quote stored with a prompt row (`display_metadata.reply_to`); null when there's none or it's malformed. */
internal fun replyQuote5Of(displayMetadata: JsonElement?): ReplyQuote5? = runCatching {
    val raw = displayMetadataObject(displayMetadata)?.get("reply_to") as? JsonObject ?: return@runCatching null
    fun text(key: String) = (raw[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    ReplyQuote5(
        author = text("author") ?: return@runCatching null,
        excerpt = text("excerpt") ?: return@runCatching null,
        messageId = text("message_id"),
        rowId = (raw["row_id"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull,
    ).normalized()
}.getOrNull()

/**
 * A gateway that predates [key] refusing it before any handler ran, so nothing was admitted and the request can go
 * again without it: the tui gateway's contract check answers `4000 invalid params for <method>: <key>: …`, the
 * session authority `4001` with reason `invalid_params` (as Hermes Desktop's `submitWithReplyToFallback` reads them).
 */
internal fun refusedUnknownParam5(e: RpcException, key: String): Boolean =
    (e.code == 4000 && e.message.startsWith("invalid params for ") && e.message.contains(": $key")) ||
        // The authority's refusal may name only the path list in its data; any invalid_params there is taken as this
        // key's, as Desktop does: sent again without it, anything else still wrong is refused again.
        (e.code == 4001 && e.reason == "invalid_params")
