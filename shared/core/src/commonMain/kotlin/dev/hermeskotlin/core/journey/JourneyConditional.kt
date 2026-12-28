package dev.hermeskotlin.core.journey

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.apiCall
import dev.hermeskotlin.core.network.map
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add

private val digest = Regex("[0-9a-f]{64}")
private val memoryId = Regex("memory:(memory|profile):(0|[1-9][0-9]{0,8}):[0-9a-f]{12}")
internal fun String.isMemoryId() = memoryId.matches(this)
internal fun String?.isJourneyDigest() = this != null && digest.matches(this)

/** A changed fingerprint may only be proposed for review within the same source, position and anchor. */
fun JourneyNodeDetail.guardedFor(node: JourneyNode, profile: String?, previous: JourneyNodeDetail? = null): Boolean {
    if (!ok || kind != node.kind || content.isNullOrBlank() || id == null || !revision.isJourneyDigest() || !anchor.isJourneyDigest()) return false
    if (writeProfile != null && (writeProfile.isBlank() || profile != null && writeProfile != profile)) return false
    if (historyScope != null && !historyScope.isJourneyDigest()) return false
    if (previous != null && (anchor != previous.anchor || writeProfile != previous.writeProfile || historyScope != previous.historyScope)) return false
    if (node.isMemory) {
        if (!node.id.isMemoryId() || !id.isMemoryId() || node.id.substringBeforeLast(':') != id.substringBeforeLast(':')) return false
        if ((node.memoryFile == "USER.md") != id.startsWith("memory:profile:")) return false
        return previous != null || id == node.id
    }
    return kind == "skill" && id == node.id && !id.startsWith("memory:")
}

sealed interface JourneyCommit {
    data class Done(val message: String?, val alreadyCurrent: Boolean = false) : JourneyCommit
    data class Conflict(val current: JourneyNodeDetail?) : JourneyCommit
    data object Unsupported : JourneyCommit
    data object Unchecked : JourneyCommit
    data object Unconfirmed : JourneyCommit
    data object Refused : JourneyCommit
}

@Serializable
private data class ChangedEntry(val current: JourneyNodeDetail? = null)

/** Never put an optional validator on the legacy path: old servers silently ignore extra fields. */
suspend fun JourneyApi.commit(
    gateway: GatewayUrl,
    profile: String?,
    node: JourneyNode,
    expected: JourneyNodeDetail,
    draft: String?,
): JourneyCommit {
    if (!expected.guardedFor(node, profile) || (draft != null && (draft.length > 100_000 || draft.isBlank()))) return JourneyCommit.Refused
    var current: JourneyNodeDetail? = null
    val result = apiCall {
        val response = client.request(gateway.resolve("api/learning/node/conditional")) {
            method = if (draft == null) HttpMethod.Delete else HttpMethod.Put
            (profile ?: expected.writeProfile)?.let { parameter("profile", it) }
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject {
                put("id", expected.id)
                put("revision", expected.revision)
                put("anchor", expected.anchor)
                if (draft != null) put("content", draft)
            })
        }
        if (response.status == HttpStatusCode.Conflict) {
            current = try {
                response.body<ChangedEntry>().current?.takeIf { it.guardedFor(node, profile, expected) && it.revision != expected.revision }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        response
    }.map { it.body<JourneyChange>() }
    return when (result) {
        is ApiResult.Success -> if (result.value.ok) JourneyCommit.Done(result.value.message) else JourneyCommit.Unconfirmed
        is ApiResult.Failed -> when (result.status) {
            409, 412 -> JourneyCommit.Conflict(current)
            404, 405, 428 -> JourneyCommit.Unsupported
            400, 413, 422 -> JourneyCommit.Refused
            else -> JourneyCommit.Unconfirmed
        }
        else -> JourneyCommit.Unconfirmed
    }
}

/** One atomic removal per profile/file. Only the checked identifiers leave the device. */
internal suspend fun JourneyApi.forget(gateway: GatewayUrl, profile: String?, ids: List<String>, revision: String?): ApiResult<JourneyChange> =
    apiCall {
        client.delete(gateway.resolve("api/learning/memories/conditional")) {
            profile?.let { parameter("profile", it) }
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject {
                putJsonArray("ids") { ids.forEach { add(it) } }
                put("revision", revision)
            })
        }
    }.map { it.body<JourneyChange>() }
