package dev.hermeskotlin.core.sync86

import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.sync86.TransferFailure86.Reason
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.withTimeout
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable

@Serializable
class TransferItem86 internal constructor(
    val id: String, val revision: String, val state: String, val kind: String, val createdAt: Long,
    val files: Int, val bytes: Int, val expires: Long,
) {
    internal fun checked(): TransferItem86 {
        verify(ID.matches(id) && DIGEST.matches(revision) && kind in listOf("draft", "pending"))
        verify(createdAt > 0 && files in 0..10 && bytes in 0..MAX_BYTES && expires > 0)
        return this
    }

    internal fun same(other: TransferItem86): Boolean = id == other.id && revision == other.revision &&
        createdAt == other.createdAt && files == other.files && bytes == other.bytes && kind == other.kind && expires == other.expires
}

@Serializable
private class TransferRequest(
    val op: String, val gateway: String, val session: String?, val scope: String?, val id: String?,
    val revision: String?, val payload: String?, val nonce: String?, val expected: String?,
)

@Serializable
internal class TransferResponse(
    val scope: String, val gateway: String, val profile: String?, val session: String?,
    val item: TransferItem86? = null, val items: List<TransferItem86>? = null,
    val payload: String? = null, val nonce: String? = null,
) {
    fun itemAt(state: String): TransferItem86 {
        val result = item ?: throw TransferFailure86(Reason.Invalid)
        verify(result.state == state, Reason.Changed)
        return result.checked()
    }
}

/** Authenticated dashboard client only. No links, credential parameters, path references or redirect fallback. */
internal class TransferApi86(
    private val client: HttpClient,
    private val chat: ChatSession,
    private val session: String?,
    private val current: () -> Boolean,
) {
    private val gateway = digest(chat.gateway.value)

    suspend fun request(
        op: String, scope: String? = null, ref: TransferItem86? = null,
        id: String? = ref?.id, revision: String? = ref?.revision, payload: String? = null,
    ): TransferResponse = withTimeout(25_000) {
        verify(current(), Reason.Changed)
        val nonce = if (op == "claim") transferId() else null
        val request = TransferRequest(op, gateway, session, scope, id, revision, payload, nonce, ref?.state?.takeIf { op == "discard" })
        val packed = HermesJson.encodeToString(request).encodeToByteArray()
        verify(packed.size <= 6_000_000)
        val limit = if (op == "restore") 6_000_000L else 32_768L
        verify(current(), Reason.Changed)
        val body = client.preparePost(chat.gateway.resolve("api/luna/transfers")) {
            chat.profile?.let { parameter("profile", it) }
            contentType(ContentType.Application.Json)
            setBody(packed)
        }.execute { response ->
            when (response.status.value) {
                200 -> Unit
                404, 405, 501 -> throw TransferFailure86(Reason.Unsupported)
                400, 413, 422 -> throw TransferFailure86(Reason.Invalid)
                409, 410, 412 -> throw TransferFailure86(Reason.Changed)
                else -> throw TransferFailure86(Reason.Unavailable)
            }
            verify(response.contentType()?.match(ContentType.Application.Json) == true, Reason.Unsupported)
            val length = response.contentLength()
            verify((length ?: 0L) in 0L..limit && response.headers["Content-Range"] == null)
            response.bodyAsChannel().readBuffer(limit + 1).readByteArray().also {
                verify(it.size <= limit && (length == null || length == it.size.toLong()))
            }
        }
        verify(current(), Reason.Changed)
        val result = HermesJson.decodeFromString<TransferResponse>(body.decodeToString(throwOnInvalidSequence = true))
        verify(result.gateway == gateway && result.profile == chat.profile && result.session == session, Reason.Changed)
        verify(DIGEST.matches(result.scope) && (scope == null || scope == result.scope) && nonce == result.nonce, Reason.Changed)
        if (id != null) {
            val item = result.item ?: throw TransferFailure86(Reason.Invalid)
            verify(item.id == id && item.revision == revision && (ref == null || item.same(ref)), Reason.Changed)
        }
        result
    }
}
