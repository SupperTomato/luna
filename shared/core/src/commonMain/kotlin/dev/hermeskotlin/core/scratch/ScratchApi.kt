package dev.hermeskotlin.core.scratch

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val MAX_RESPONSE = 104L * 1024
private val REVISION = Regex("[0-9a-f]{64}")

@Serializable
private class Snapshot(val scope: String, val revision: String, val text: String?)

/** Dashboard web_routers/luna_notes.py. No generic file fallback, redirects, or unversioned writes. */
internal class ScratchApi(private val client: HttpClient) {
    suspend fun exchange(chat: ScratchChat, action: String, revision: String?, text: String?): ScratchReply {
        if (revision != null && !REVISION.matches(revision)) return ScratchIssue.Invalid
        if (text != null && (text.isEmpty() || !scratchTextFits(text))) return ScratchIssue.Invalid
        return try {
            client.preparePost(chat.gateway.resolve("api/luna/notes")) {
                timeout { requestTimeoutMillis = 15_000; socketTimeoutMillis = 15_000 }
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("action", action)
                    put("profile", chat.profile)
                    put("session_id", chat.session)
                    put("scope", chat.scope)
                    revision?.let { put("revision", it) }
                    text?.let { put("text", it) }
                })
            }.execute { response ->
                val status = response.status.value
                when (status) {
                    401, 403 -> return@execute ScratchIssue.Access
                    404, 405 -> return@execute ScratchIssue.Unsupported
                    429, in 500..599 -> return@execute ScratchIssue.Offline
                    200, 409 -> Unit
                    else -> return@execute ScratchIssue.Invalid
                }
                if (response.contentType()?.match(ContentType.Application.Json) != true) return@execute ScratchIssue.Invalid
                val bytes = response.bodyAsChannel().readRemaining(MAX_RESPONSE + 1).readByteArray()
                if (bytes.size > MAX_RESPONSE) return@execute ScratchIssue.Invalid
                val copy = try {
                    Json.decodeFromString<Snapshot>(bytes.decodeToString(throwOnInvalidSequence = true))
                } catch (_: IllegalArgumentException) {
                    return@execute ScratchIssue.Invalid
                }
                val conflict = status == 409
                when {
                    copy.scope != chat.scope || !REVISION.matches(copy.revision) -> ScratchIssue.Invalid
                    copy.text != null && (copy.text.isEmpty() || !scratchTextFits(copy.text)) -> ScratchIssue.Invalid
                    conflict && revision == null -> ScratchIssue.Invalid
                    revision != null && (revision == copy.revision || (!conflict && copy.text != text)) -> ScratchIssue.Invalid
                    else -> ScratchCopy(copy.text, copy.revision, conflict)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ScratchIssue.Offline
        }
    }
}
