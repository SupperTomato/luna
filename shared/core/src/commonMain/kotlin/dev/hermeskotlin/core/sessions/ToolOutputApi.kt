package dev.hermeskotlin.core.sessions

import dev.hermeskotlin.core.chat.FullToolOutput
import dev.hermeskotlin.core.chat.SavedToolOutput
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.ToolDetails
import dev.hermeskotlin.core.chat.TranscriptSource
import dev.hermeskotlin.core.chat.resultName
import dev.hermeskotlin.core.chat.resultRowId
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.HermesJson
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class StoredResult(
    @SerialName("session_id") val sessionId: String,
    val profile: String,
    val message: SessionMessage,
)

/** `get_session_message` in hermes_cli/web_routers/sessions.py: a single display row, including lineage. */
internal class ToolOutputApi(private val client: HttpClient) {
    suspend fun read(
        gateway: GatewayUrl, profile: String?, source: TranscriptSource, tool: ToolActivity, saved: SavedToolOutput,
    ): FullToolOutput {
        val row = saved.row
        if (profile != null && source.profile != null && profile != source.profile) return FullToolOutput.Unavailable
        // Whole results from older gateways and structured cards are clipped only by Luna. No second read.
        if (!saved.needsGateway) return display(row)
        val id = row.resultRowId ?: return FullToolOutput.Unavailable
        val session = source.storedId
        val owner = source.profile ?: profile
        if (session.isBlank() || session == "." || session == ".." ||
            owner.isNullOrBlank() || row.toolCallId != tool.id
        ) return FullToolOutput.Unavailable
        if ((row.contentBytes ?: 0) > MAX_RESPONSE_BYTES || (row.contentChars ?: 0) > MAX_RESPONSE_BYTES) {
            return FullToolOutput.TooLarge
        }
        return try {
            client.prepareGet(gateway.resolve("api/sessions/${session.encodeURLPathPart()}/messages/$id")) {
                profile?.let { parameter("profile", it) }
            }.execute { response ->
                when (response.status.value) {
                    404, 405, 410, 501 -> return@execute FullToolOutput.Unavailable
                    413 -> return@execute FullToolOutput.TooLarge
                    200 -> Unit
                    else -> return@execute FullToolOutput.Failed
                }
                if (response.contentType()?.match(ContentType.Application.Json) != true) return@execute FullToolOutput.Unavailable
                if (response.headers["Content-Range"] != null) return@execute FullToolOutput.Failed
                if ((response.contentLength() ?: 0) > MAX_RESPONSE_BYTES) return@execute FullToolOutput.TooLarge
                val body = response.bodyAsChannel().readBuffer(MAX_RESPONSE_BYTES + 1).readByteArray()
                if (body.size > MAX_RESPONSE_BYTES) return@execute FullToolOutput.TooLarge
                val result = HermesJson.decodeFromString<StoredResult>(body.decodeToString(throwOnInvalidSequence = true))
                val full = result.message
                // The envelope names the logical chat; the physical row may belong to a compression ancestor.
                if (result.sessionId != saved.transcript || result.profile != owner || full.role != "tool" || full.isHidden ||
                    full.resultRowId != id || full.toolCallId != tool.id || full.contentTruncated == true ||
                    (row.resultName != null && full.resultName != row.resultName) ||
                    (row.resultName == null && full.resultName != null && full.resultName != tool.name) ||
                    (row.sessionId != null && full.sessionId != row.sessionId) ||
                    (row.sessionId == null && full.sessionId != null && full.sessionId != saved.transcript) ||
                    (row.messageUid != null && full.messageUid != row.messageUid)
                ) return@execute FullToolOutput.Unavailable
                display(full)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            FullToolOutput.Failed
        }
    }

    private fun display(row: SessionMessage): FullToolOutput {
        val text = ToolDetails.formattedOutput(row.content)?.full ?: return FullToolOutput.Failed
        if (text.length > MAX_DISPLAY_CHARS) return FullToolOutput.TooLarge
        return FullToolOutput.Ready(text, ToolDetails.failed(row.content))
    }

    private companion object {
        // The single-row REST read has no paging or server cap. Reject rather than label another clip as full.
        const val MAX_RESPONSE_BYTES = 2L * 1024 * 1024
        const val MAX_DISPLAY_CHARS = 512_000
    }
}
