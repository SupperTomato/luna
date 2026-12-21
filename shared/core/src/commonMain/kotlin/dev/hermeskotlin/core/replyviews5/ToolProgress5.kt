package dev.hermeskotlin.core.replyviews5

import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * How far a running tool call is, from the gateway's latest `tool.progress` frame for it (tui_gateway/contracts/
 * events.py ToolProgressPayload, built by tools/context.py `tool_progress_payload` from an MCP server's
 * `notifications/progress`, at most two a second per call): [percent] 0-100 when the server sent a total, and the
 * server's own status line.
 */
data class ToolProgress5(val percent: Int?, val message: String?) {
    companion object {
        private const val MAX_MESSAGE = 200

        /** A frame's payload as progress, or null when it names no call or says nothing. */
        fun from(payload: JsonObject?): Pair<String, ToolProgress5>? {
            val id = payload.str("tool_id")?.takeIf { it.isNotBlank() } ?: return null
            val percent = payload.num("percent")
                ?: payload.num("total")?.takeIf { it > 0 }?.let { total -> payload.num("progress")?.let { it / total * 100 } }
            val message = payload.str("message")?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }?.take(MAX_MESSAGE)
            if (percent == null && message == null) return null
            return id to ToolProgress5(percent?.takeIf { it.isFinite() }?.toInt()?.coerceIn(0, 100), message)
        }

        private fun JsonObject?.str(key: String): String? =
            (this?.get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.contentOrNull

        private fun JsonObject?.num(key: String): Double? = (this?.get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull
    }
}

/**
 * The latest progress per running call, kept beside the messages ([ChatState.toolProgress5]) so a frame changes one
 * small map and never the reply it belongs to. A call's entry goes when it completes; all go when the turn ends. A
 * frame for a call this chat doesn't show running is dropped.
 */
fun ChatState.withToolProgress5(type: String, payload: JsonObject?): ChatState = when (type) {
    "tool.progress" -> {
        val (id, progress) = ToolProgress5.from(payload) ?: return this
        if (!showsRunning(id) || toolProgress5[id] == progress) this else copy(toolProgress5 = toolProgress5 + (id to progress))
    }
    "tool.complete" -> {
        val id = (payload?.get("tool_id") as? JsonPrimitive)?.contentOrNull
        if (id == null || id !in toolProgress5) this else copy(toolProgress5 = toolProgress5 - id)
    }
    "message.complete", "error" -> if (toolProgress5.isEmpty()) this else copy(toolProgress5 = emptyMap())
    else -> this
}

/** Whether one of the last few replies holds [id] as a call still running. */
private fun ChatState.showsRunning(id: String): Boolean =
    messages.asReversed().asSequence().take(6).any { m -> m is ChatMessage.Assistant && m.tools.any { it.id == id && it.running } }
