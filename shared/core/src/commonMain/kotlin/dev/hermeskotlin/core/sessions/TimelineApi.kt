package dev.hermeskotlin.core.sessions

import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.TimelineEntry
import dev.hermeskotlin.core.chat.TimelineWindow
import dev.hermeskotlin.core.chat.TranscriptEvent
import dev.hermeskotlin.core.chat.groupSystemMessages
import dev.hermeskotlin.core.chat.ungroupedHistoryMessages
import dev.hermeskotlin.core.chat.visiblePromptSnippet
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.apiCall
import dev.hermeskotlin.core.network.map
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The route always names the open chat. The response may name its continuation, as confirmed by /messages. */
internal data class TimelineTarget(
    val gateway: GatewayUrl,
    val storedId: String,
    val profile: String?,
    val resolvedId: String,
    val resolvedProfile: String?,
) {
    fun path(route: String) = gateway.resolve("api/sessions/${storedId.encodeURLPathPart()}/$route")

    fun checkOwner(id: String, owner: String) {
        require(id == resolvedId && owner.isNotBlank() && (profile == null || profile == owner) &&
            (resolvedProfile == null || resolvedProfile == owner))
    }
}

@Serializable
internal data class PromptIndex(
    @SerialName("session_id") val sessionId: String,
    val profile: String,
    val entries: List<TimelineEntry>,
    val pagination: Pagination,
) {
    @Serializable
    data class Pagination(
        @SerialName("after_row_id") val afterRowId: Long,
        @SerialName("has_more") val hasMore: Boolean,
        @SerialName("next_cursor") val nextCursor: Long? = null,
        val total: Int,
    )
}

@Serializable
private data class PromptPage(
    @SerialName("session_id") val sessionId: String,
    val profile: String,
    val messages: List<SessionMessage>,
    val pagination: Pagination,
) {
    @Serializable
    data class Pagination(
        @SerialName("row_id") val rowId: Long,
        @SerialName("has_older") val hasOlder: Boolean,
        @SerialName("has_newer") val hasNewer: Boolean,
        val order: String,
    )
}

/** The dashboard's display history, including compacted prompts. Neither route needs a live session. */
internal class TimelineApi(private val client: HttpClient) {
    suspend fun index(target: TimelineTarget, after: Long?): ApiResult<PromptIndex> = apiCall {
        client.get(target.path("timeline")) {
            target.profile?.let { parameter("profile", it) }
            parameter("limit", INDEX_LIMIT)
            after?.let { parameter("after_row_id", it) }
        }
    }.map { response ->
        val page = response.body<PromptIndex>()
        target.checkOwner(page.sessionId, page.profile)
        val paging = page.pagination
        require(page.entries.size <= INDEX_LIMIT && page.entries.all { it.rowId > 0 })
        require(paging.afterRowId == (after ?: 0L) && paging.total >= page.entries.size)
        if (paging.hasMore) require(page.entries.isNotEmpty() && (paging.nextCursor ?: 0) > paging.afterRowId)
        page.copy(entries = page.entries.map { it.copy(preview = it.preview.visiblePromptSnippet().orEmpty()) })
    }

    suspend fun around(target: TimelineTarget, rowId: Long): ApiResult<TimelineWindow> = apiCall {
        client.get(target.path("messages/around")) {
            target.profile?.let { parameter("profile", it) }
            parameter("row_id", rowId)
            parameter("limit", WINDOW_LIMIT)
        }
    }.map { response ->
        val page = response.body<PromptPage>()
        target.checkOwner(page.sessionId, page.profile)
        val paging = page.pagination
        require(paging.rowId == rowId && paging.order == "oldest")
        require(page.messages.size in 1..WINDOW_LIMIT && page.messages.first().id == rowId)
        val ids = mutableSetOf<Long>()
        require(page.messages.all { it.id != null && it.id > 0 && ids.add(it.id) })
        // The index addresses a user-role row, not a bubble type. The transcript can render
        // even a typed “Message from Anna: …” as a sender note, or a cron delivery as a routine.
        val first = page.messages.first()
        require(first.role == "user" && !first.isHidden)
        val messages = ungroupedHistoryMessages(page.messages, page.sessionId)
        val anchor = requireNotNull(messages.firstOrNull())
        require(anchor.key == "row-$rowId" && when (anchor) {
            is ChatMessage.User -> !anchor.hidden
            is ChatMessage.Event -> anchor.event is TranscriptEvent.FromBot || anchor.event is TranscriptEvent.Routine
            else -> false
        })
        TimelineWindow(anchor.key, listOf(anchor) + groupSystemMessages(messages.drop(1)), paging.hasOlder, paging.hasNewer)
    }

    private companion object {
        const val INDEX_LIMIT = 500
        const val WINDOW_LIMIT = 120
    }
}
