package dev.hermeskotlin.core.voice

import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.auth.secureRandomBytes
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.GatewayFailure
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.network.apiCall
import dev.hermeskotlin.core.network.map
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64

private val TOKEN = Regex("[A-Za-z0-9_-]{43}")
private val CODE = Regex("[0-9]{6}")

/** Ephemeral per peer, never an account credential or a persistent device identifier. */
class HandoffKey private constructor(internal val value: String) {
    companion object {
        internal fun parse(raw: String?) = raw?.takeIf(TOKEN::matches)?.let(::HandoffKey)
        fun fresh() = HandoffKey(Base64.UrlSafe.encode(secureRandomBytes(32)).trimEnd('='))
    }
}

data class HandoffRoute(val gateway: GatewayUrl, val profile: String?, val sessionId: String, val epoch: Long)

enum class HandoffAction { Offer, Claim, Status, Reserve, Release, Accept, Reclaim, Dial, Connected, Failed, Cancel }
enum class HandoffPhase { Offered, Claimed, Reserved, Ready, Accepted, Dialing, Connecting, Connected, Cancelled }

class HandoffReply(
    val phase: HandoffPhase,
    val offer: String,
    val ttl: Int,
    val code: String?,
    val attempt: String?,
    val answer: LiveAnswer?,
    val history: List<LiveHistoryMessage>,
)

@Serializable
private class WireReply(
    val state: String,
    val offer: String,
    val ttl: Int,
    val code: String? = null,
    val attempt: String? = null,
    val answer: LiveSessionResponse? = null,
    val history: List<LiveHistoryMessage>? = null,
) {
    fun checked(action: HandoffAction, expected: String?): HandoffReply {
        require(TOKEN.matches(offer) && (expected == null || offer == expected) && ttl in 1..120)
        val phase = HandoffPhase.entries.first { it.name.lowercase() == state }
        if (phase in listOf(HandoffPhase.Claimed, HandoffPhase.Reserved, HandoffPhase.Ready)) require(code != null && CODE.matches(code))
        if (action == HandoffAction.Accept || action == HandoffAction.Reclaim) require(phase == HandoffPhase.Accepted && attempt != null && TOKEN.matches(attempt))
        val live = if (action == HandoffAction.Dial) {
            require(phase == HandoffPhase.Connecting && answer?.engine == "gpt-live" && history != null)
            require(history.size <= 24 && history.all { row ->
                val part = row.content.singleOrNull()
                row.type == "message" && row.role in listOf("user", "assistant") && part != null &&
                    part.type == (if (row.role == "user") "input_text" else "output_text") && part.text.length in 1..1200
            } && history.sumOf { it.content.single().text.length } <= 6000)
            requireNotNull(answer).answer().also {
                require(it.sdp.isNotBlank() && !it.releaseId.isNullOrBlank() && it.callKey != null)
            }
        } else null
        return HandoffReply(phase, offer, ttl, code?.takeIf(CODE::matches), attempt, live, history.orEmpty())
    }
}

/** Only the existing authenticated dashboard origin. No landing URL, token in a URL, or redirects. */
class CallHandoffApi internal constructor(private val client: HttpClient) {
    suspend fun exchange(
        route: HandoffRoute,
        action: HandoffAction,
        key: HandoffKey,
        offer: String? = null,
        code: String? = null,
        attempt: String? = null,
        sdp: String? = null,
        history: List<LiveHistoryMessage>? = null,
    ): ApiResult<HandoffReply> = SignInGate.holding { epoch ->
        if (epoch != route.epoch) return@holding ApiResult.SessionExpired
        if (route.sessionId.isBlank() || route.gateway.isExposed || route.gateway.withoutUserInfo() != route.gateway) {
            return@holding ApiResult.Failed(400, "")
        }
        val body = buildJsonObject {
            put("action", action.name.lowercase())
            put("session_id", route.sessionId)
            put("key", key.value)
            offer?.let { put("offer", it) }
            code?.let { put("code", it) }
            attempt?.let { put("attempt", it) }
            sdp?.let { put("sdp", it) }
            history?.let { put("history", HermesJson.encodeToJsonElement(it)) }
        }
        val result = apiCall {
            client.post(route.gateway.resolve("api/audio/voice-live/handoff")) {
                route.profile?.let { parameter("profile", it) }
                contentType(ContentType.Application.Json)
                setBody(body)
                timeout {
                    requestTimeoutMillis = if (action == HandoffAction.Dial) 45_000L else 10_000L
                    socketTimeoutMillis = requestTimeoutMillis
                }
            }
        }.map { it.body<WireReply>().checked(action, offer) }
        // No raw server diagnostics, response excerpts or transfer material in errors.
        when (result) {
            is ApiResult.Failed -> ApiResult.Failed(result.status, "")
            // Keep an explicit HTTP refusal distinct from a lost answer, without the diagnostics.
            is ApiResult.Unavailable -> (result.failure as? GatewayFailure.ServerError)?.let { ApiResult.Failed(it.status, "") }
                ?: ApiResult.Unavailable("")
            else -> result
        }
    }

    /** Unlike a regular hang-up, don't publish the recap on an unconfirmed managed-session close. */
    suspend fun settle(route: HandoffRoute, answer: LiveAnswer): Boolean {
        if (route.gateway.isExposed || route.gateway.withoutUserInfo() != route.gateway) return false
        if (answer.engine != "gpt-live") return false
        val id = answer.releaseId?.takeIf { it.isNotBlank() } ?: return false
        return SignInGate.holding { epoch ->
            epoch == route.epoch && apiCall {
                client.post(route.gateway.resolve("api/audio/voice-live/release")) {
                    route.profile?.let { parameter("profile", it) }
                    contentType(ContentType.Application.Json)
                    setBody(LiveReleaseRequest(answer.engine, id))
                    timeout { requestTimeoutMillis = 25_000L; socketTimeoutMillis = 25_000L }
                }
            }.map { (it.body<JsonObject>()["outcome"] as? JsonPrimitive)?.content } == ApiResult.Success("confirmed")
        }
    }
}
