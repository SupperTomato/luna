package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.sessions.SessionMessage
import dev.hermeskotlin.core.sessions.SessionMessagesPage
import dev.hermeskotlin.core.sessions.StoredToolCall

/** Use the same route for a second read and check the same resolved transcript and serving profile. */
internal data class TranscriptSource(val storedId: String, val transcript: String?, val profile: String?)

internal fun SessionMessagesPage.sourceFor(storedId: String) = TranscriptSource(storedId, sessionId, profile)

/** A reference to a row already held by the chat. Only that chat can expand it. */
class SavedToolOutput internal constructor(internal val transcript: String, internal val row: SessionMessage) {
    val needsGateway get() = row.contentTruncated == true
    val available get() = !needsGateway || (row.resultRowId != null && transcript.isNotBlank())
}

internal val SessionMessage.resultName: String? get() = toolName ?: projectedName

internal val SessionMessage.resultRowId: Long?
    get() = (rowId ?: id)?.takeIf { it > 0 && (id == null || it == id) }

sealed interface FullToolOutput {
    data class Ready(val text: String, val failed: Boolean) : FullToolOutput
    data object TooLarge : FullToolOutput
    data object Unavailable : FullToolOutput
    data object Failed : FullToolOutput
}

internal data class StoredToolStep(val call: StoredToolCall, val result: SessionMessage?)

/**
 * A call id is only meaningful in its assistant step. Match the following group of results, in any
 * order, but never cross a turn, reuse a preceding result, or guess between duplicate ids.
 */
internal fun List<SessionMessage>.storedToolSteps(): Map<Int, List<StoredToolStep>> = buildMap {
    val rows = this@storedToolSteps
    rows.forEachIndexed { index, assistant ->
        if (assistant.role != "assistant") return@forEachIndexed
        val calls = assistant.storedToolCalls
        if (calls.isEmpty()) return@forEachIndexed
        val candidates = mutableMapOf<String, SessionMessage?>()
        for (next in index + 1 until rows.size) {
            val row = rows[next]
            if (row.role != "tool") break
            val id = row.toolCallId ?: continue
            candidates[id] = if (id in candidates || row.isHidden) null else row
        }
        val counts = calls.groupingBy { it.id }.eachCount()
        put(index, calls.map { call ->
            val id = call.id?.takeIf { it.isNotBlank() && counts[it] == 1 }
            val result = id?.let(candidates::get)?.takeIf { row ->
                (assistant.sessionId == null || row.sessionId == null || row.sessionId == assistant.sessionId) &&
                    (row.resultName == null || row.resultName == call.name || row.resultName == storedToolName(call.name, call.arguments))
            }
            StoredToolStep(call, result)
        })
    }
}
