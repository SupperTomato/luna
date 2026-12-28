package dev.hermeskotlin.core.models

import dev.hermeskotlin.core.chat.string
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.rpc.GatewayEvent
import dev.hermeskotlin.core.rpc.JsonRpcClient
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.settings.ModelCheckResult
import dev.hermeskotlin.core.settings.ModelCheckStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** What a hidden turn came to: its text, how it ended, why it failed, the model that answered, and how long it took. */
data class HiddenTurnResult(
    val text: String = "",
    /** `message.complete`'s `status` (`complete`, `error`, `interrupted`); null when none came. */
    val status: String? = null,
    val error: String? = null,
    /** `error_surface.code` (auth, billing, model_not_found, rate_limit, timeout…), when the gateway classified it. */
    val errorCode: String? = null,
    /** `usage.model`: the model that wrote it. */
    val model: String? = null,
    val latencyMs: Long = 0,
    /** The link to the gateway went before the turn ended, so nothing can be said about the model. */
    val dropped: Boolean = false,
    /** No end came within the time allowed. */
    val timedOut: Boolean = false,
    val comparisonIssue: ComparisonIssue? = null,
    val provider: String? = null,
)

/** The two things a hidden turn needs of the socket, apart from it so tests can fake them. */
interface HiddenTurnWire {
    val events: Flow<GatewayEvent>
    suspend fun request(method: String, params: JsonObject): JsonElement?
    val sessionAuthority: Boolean get() = false
}

internal class ClientWire(private val client: JsonRpcClient) : HiddenTurnWire {
    override val events: Flow<GatewayEvent> get() = client.events
    override suspend fun request(method: String, params: JsonObject): JsonElement? = client.request(method, params, timeoutMs = 30_000)
    override val sessionAuthority: Boolean get() = client.sessionAuthority
}

/**
 * Runs one prompt in a hidden throwaway session ([HIDDEN_TURN_SOURCE], `hidden: true`, closed when the socket goes)
 * on [model] and [provider] (null: the profile's own), seeded with [seed] (role to text) as its history, and reads
 * its answer; then closes and deletes the session. Approvals and questions it raises are declined. It runs a real
 * turn, so it costs what one turn costs: call it only from an explicit tap.
 */
class HiddenTurnRunner(private val connection: GatewayConnection) {

    fun connectionFor(gateway: GatewayUrl): ConnectionState.Connected? =
        (connection.state.value as? ConnectionState.Connected)?.takeIf { it.gateway == gateway }

    suspend fun run(
        profile: String?,
        model: String?,
        provider: String?,
        prompt: String,
        seed: List<Pair<String, String>> = emptyList(),
        timeoutMs: Long = HIDDEN_TURN_TIMEOUT_MS,
        expectedConnection: ConnectionState.Connected? = null,
        onText: (String) -> Unit = {},
    ): HiddenTurnResult {
        val client = (connection.state.value as? ConnectionState.Connected)
            ?.takeIf { expectedConnection == null || it === expectedConnection }?.client
            ?: return HiddenTurnResult(dropped = true)
        return runHiddenTurn(ClientWire(client), profile, model, provider, prompt, seed, timeoutMs, onText)
    }
}

@OptIn(ExperimentalUuidApi::class)
internal suspend fun runHiddenTurn(
    wire: HiddenTurnWire,
    profile: String?,
    model: String?,
    provider: String?,
    prompt: String,
    seed: List<Pair<String, String>>,
    timeoutMs: Long,
    onText: (String) -> Unit = {},
    comparison: ComparisonTurns? = null,
    now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
): HiddenTurnResult = coroutineScope {
    val inbox = Channel<GatewayEvent>(if (comparison == null) Channel.UNLIMITED else 256)
    val started = now()
    var runtime: String? = null
    var stored: String? = null
    var subscription: String? = null
    val submission = Uuid.random().toString()
    var admission: String? = null
    var submitted = false
    var completed = false
    // Comparisons only consume events for their verified session from submit onwards, including pre-ack deltas.
    val listener = launch(start = CoroutineStart.UNDISPATCHED) {
        wire.events.collect {
            if (comparison == null || (submitted && it.sessionId == runtime)) {
                if (inbox.trySend(it).isFailure) inbox.close()
            }
        }
    }
    try {
        val created = try {
            wire.request(
                "session.create",
                buildJsonObject {
                    profile?.let { put("profile", it) }
                    put("source", HIDDEN_TURN_SOURCE)
                    put("hidden", true)
                    put("close_on_disconnect", true)
                    if (comparison != null && wire.sessionAuthority) {
                        putJsonArray("toolsets") {}
                        put("max_turns", 1)
                    }
                    if (model != null && provider != null) {
                        put("model", model)
                        put("provider", provider)
                    }
                    if (seed.isNotEmpty()) putJsonArray("messages") {
                        seed.forEach { (role, text) ->
                            addJsonObject {
                                put("role", role)
                                put("content", text)
                            }
                        }
                    }
                },
            ) as? JsonObject
        } catch (e: CancellationException) {
            throw e
        } catch (e: RpcException) {
            return@coroutineScope HiddenTurnResult(error = e.message, errorCode = e.reason, latencyMs = now() - started)
        } catch (e: Exception) {
            return@coroutineScope HiddenTurnResult(dropped = true, latencyMs = now() - started)
        }
        if (comparison != null && (created == null || !comparison.claim(created, model, provider))) {
            return@coroutineScope HiddenTurnResult(comparisonIssue = ComparisonIssue.Unverified)
        }
        val sessionId = created.string("session_id") ?: return@coroutineScope HiddenTurnResult(error = "session.create returned no session")
        runtime = sessionId
        stored = created.string("stored_session_id")
        subscription = created.string("subscription_id")
        try {
            if (comparison != null && !comparison.active()) return@coroutineScope HiddenTurnResult(dropped = true)
            submitted = true
            val receipt = wire.request(
                "prompt.submit",
                buildJsonObject {
                    put("session_id", sessionId)
                    if (comparison != null && profile != null) put("profile", profile)
                    // Legacy comparison requests use only the fields in PromptSubmitParams.
                    if (comparison == null || wire.sessionAuthority) put("submission_id", submission)
                    put("text", prompt)
                },
            ) as? JsonObject
            if (comparison != null) {
                admission = receipt.string("admission_id")?.takeIf { it.isNotBlank() }
                val accepted = if (wire.sessionAuthority) {
                    admission != null && receipt.string("status") in setOf("started", "queued", "terminal")
                } else receipt.string("status") == "streaming"
                if (!accepted) return@coroutineScope HiddenTurnResult(status = "error")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RpcException) {
            return@coroutineScope HiddenTurnResult(error = e.message, errorCode = e.reason, latencyMs = now() - started)
        } catch (e: Exception) {
            return@coroutineScope HiddenTurnResult(dropped = true, latencyMs = now() - started)
        }
        val text = StringBuilder()
        var issue: ComparisonIssue? = null
        val end = withTimeoutOrNull(timeoutMs) {
            for (event in inbox) {
                if (event.sessionId != sessionId) continue
                val payload = event.payload as? JsonObject
                if (comparison != null) {
                    // Same rule as a talk receipt: both stamps, when present, must name this exact turn.
                    if (event.admissionId != null && event.admissionId != admission) continue
                    if (wire.sessionAuthority && (event.type == "message.complete" || event.type == "message.delta")) {
                        val named = payload.string("admission_id")
                        if ((event.admissionId ?: named) != admission || (named != null && named != admission)) continue
                    }
                    if (event.type in COMPARISON_STOPS) {
                        issue = ComparisonIssue.Blocked
                        break
                    }
                }
                when (event.type) {
                    "message.delta" -> payload.string("text")?.let {
                        if (comparison != null && it.length > ComparisonTurns.MAX_ANSWER - text.length) {
                            text.append(it.take(ComparisonTurns.MAX_ANSWER - text.length))
                            issue = ComparisonIssue.TooLarge
                            return@withTimeoutOrNull null
                        }
                        text.append(it)
                        onText(text.toString())
                    }
                    "approval.request" -> decline(wire, sessionId, "approval.respond", payload) { put("choice", "deny") }
                    "clarify.request" -> decline(wire, sessionId, "clarify.respond", payload) { put("answer", "") }
                    "message.complete" -> return@withTimeoutOrNull payload ?: JsonObject(emptyMap())
                }
            }
            null
        }
        val latency = now() - started
        if (end == null) return@coroutineScope HiddenTurnResult(text = text.toString(), timedOut = issue == null,
            latencyMs = latency, comparisonIssue = issue)
        completed = true
        val surface = end["error_surface"] as? JsonObject
        val finalText = end.string("text")?.takeIf { it.isNotBlank() } ?: text.toString()
        if (comparison != null && finalText.length > ComparisonTurns.MAX_ANSWER) {
            return@coroutineScope HiddenTurnResult(text = finalText.take(ComparisonTurns.MAX_ANSWER), comparisonIssue = ComparisonIssue.TooLarge)
        }
        if (finalText != text.toString()) onText(finalText)
        HiddenTurnResult(
            text = finalText,
            status = end.string("status") ?: "complete",
            error = end.string("error") ?: end.string("failure_reason"),
            errorCode = surface.string("code"),
            model = (end["usage"] as? JsonObject).string("model")?.takeIf { it.isNotBlank() },
            provider = (end["usage"] as? JsonObject).string("provider")?.takeIf { it.isNotBlank() },
            latencyMs = latency,
        )
    } finally {
        listener.cancel()
        val id = runtime
        if (id != null) withContext(NonCancellable) {
            if (comparison != null) {
                comparison.finish(wire, id, checkNotNull(stored), subscription, submitted && !completed, submission, admission)
                return@withContext
            }
            runCatching { wire.request("session.interrupt", buildJsonObject { put("session_id", id) }) }
            runCatching { wire.request("session.close", buildJsonObject { put("session_id", id) }) }
            runCatching {
                wire.request(
                    "session.delete",
                    buildJsonObject {
                        put("session_id", stored ?: id)
                        profile?.let { put("profile", it) }
                    },
                )
            }
        }
    }
}

private suspend fun decline(wire: HiddenTurnWire, runtime: String, method: String, payload: JsonObject?, answer: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
    runCatching {
        wire.request(
            method,
            buildJsonObject {
                put("session_id", runtime)
                (payload.string("prompt_id") ?: payload.string("id"))?.let { put("prompt_id", it) }
                payload?.get("execution_generation")?.let { put("execution_generation", it) }
                answer()
            },
        )
    }
}

/** Where the hidden turns' sessions say they come from. */
internal const val HIDDEN_TURN_SOURCE = "desktop"

/** A model check's budget, as long as a slow provider takes to answer once. */
const val HIDDEN_TURN_TIMEOUT_MS = 75_000L

/** The model check's prompt: one word back, so it costs next to nothing. */
const val MODEL_CHECK_PROMPT = "Reply with exactly: OK"

/**
 * A model check's verdict from its hidden turn: Untested when the link went (that says nothing about the model),
 * Working when an answer came, Failed otherwise, with the gateway's `error_surface.code` (or a timeout) as its reason.
 */
fun classifyModelCheck(result: HiddenTurnResult, at: Long): ModelCheckResult = when {
    result.dropped -> ModelCheckResult(ModelCheckStatus.Untested, at = at)
    result.timedOut -> ModelCheckResult(ModelCheckStatus.Failed, result.latencyMs, "timeout", at)
    result.status == "complete" && result.text.isNotBlank() && result.error == null ->
        ModelCheckResult(ModelCheckStatus.Working, result.latencyMs, null, at)
    else -> ModelCheckResult(
        ModelCheckStatus.Failed,
        result.latencyMs,
        result.errorCode ?: result.error?.take(200) ?: result.status ?: "no answer",
        at,
    )
}

/** Where a model check is kept: per gateway, provider and model. */
fun modelCheckKey(gateway: String, provider: String?, model: String): String = "$gateway|${provider.orEmpty()}|$model"
