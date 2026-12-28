package dev.hermeskotlin.core.models

import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.boolean
import dev.hermeskotlin.core.chat.long
import dev.hermeskotlin.core.chat.string
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.rpc.effectiveSpendProfile
import dev.hermeskotlin.core.rpc.spendLaunchProfile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class ComparisonIssue { Unverified, Blocked, TooLarge }

internal val COMPARISON_STOPS = setOf("tool.start", "approval.request", "clarify.request", "connection.request")

/** One approved pair and its explicit retries. Never attach to, modify, or submit into the source chat. */
class ComparisonTurns(
    private val chat: ChatSession,
    private val link: ConnectionState.Connected,
    private val host: ChatHost?,
    private val current: () -> Boolean,
) {
    private val stored = chat.state.value.storedSessionId
    private val claimed = mutableSetOf<String>()
    private val lock = Mutex()

    internal fun active() = current() && chat.connectedClient() === link.client && chat.state.value.storedSessionId == stored

    /** The gateway must confirm a fresh, empty session, the requested profile and the exact route before any text. */
    internal suspend fun claim(created: JsonObject, model: String?, provider: String?): Boolean {
        val runtime = created.string("session_id")?.takeIf { it.isNotBlank() } ?: return false
        val id = created.string("stored_session_id")?.takeIf { it.isNotBlank() } ?: return false
        val info = created["info"] as? JsonObject ?: return false
        val profile = effectiveSpendProfile(chat.profile, link.ready.spendLaunchProfile()) ?: return false
        if (info.string("model") != model || info.string("provider") != provider ||
            info.string("profile_name") != profile ||
            created.long("message_count") != 0L || (created["messages"] as? JsonArray)?.isEmpty() != true ||
            created.boolean("messages_omitted") == true || created.boolean("running") == true || info.boolean("running") == true
        ) return false
        if (link.client.sessionAuthority && (runtime != id || created.string("subscription_id").isNullOrBlank() ||
                created.boolean("running") != false || (created["pending"] as? JsonArray)?.isEmpty() != true ||
                (created["prompts"] as? JsonArray)?.isEmpty() != true)) return false
        return lock.withLock {
            val reserved = listOfNotNull(stored, chat.state.value.runtimeSessionId) + host?.sideChats?.value.orEmpty()
            if (!active() || runtime in reserved || id in reserved || runtime in claimed || id in claimed) return@withLock false
            claimed += runtime
            claimed += id
            host?.holdSideChat(id)
            true
        }
    }

    suspend fun ask(option: ModelOption, text: String, onText: (String) -> Unit): HiddenTurnResult {
        if (!active() || option.provider.isBlank() || option.id.isBlank() || text.isBlank() || text.length > MAX_QUESTION) {
            return HiddenTurnResult(dropped = true)
        }
        return runHiddenTurn(ClientWire(link.client), chat.profile, option.id, option.provider, text,
            emptyList(), HIDDEN_TURN_TIMEOUT_MS, onText, comparison = this)
    }

    /** Only the original socket, never a reconnect. No delete: retain gateway usage and never erase a stored row. */
    internal suspend fun finish(wire: HiddenTurnWire, runtime: String, storedId: String, subscription: String?,
                                stop: Boolean, submission: String, admission: String?) {
        suspend fun bestEffort(method: String, key: String? = null, value: String? = null) {
            withTimeoutOrNull(3_000) {
                runCatching {
                    wire.request(method, buildJsonObject {
                        put("session_id", runtime)
                        if (key != null && value != null) put(key, value)
                    })
                }
            }
        }
        try {
            if (wire.sessionAuthority) {
                if (stop) {
                    // An in-flight submit may not have returned its admission yet. Cancel that exact input.
                    if (admission == null) bestEffort("prompt.cancel", "input_id", submission)
                    else bestEffort("prompt.cancel", "admission_id", admission)
                }
                bestEffort("session.detach", "subscription_id", subscription)
            } else {
                if (stop) bestEffort("session.interrupt")
                bestEffort("session.close")
            }
        } finally {
            host?.releaseSideChat(storedId)
        }
    }

    companion object {
        const val MAX_QUESTION = 16_000
        internal const val MAX_ANSWER = 64_000
    }
}
