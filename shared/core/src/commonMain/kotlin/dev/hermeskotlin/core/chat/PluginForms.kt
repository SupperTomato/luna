package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.JsonRpcClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Bound once to the visible chat's attachment. Never reconnect, resume or borrow another session's route. */
class PluginForms internal constructor(
    private val chat: ChatSession,
    private val client: JsonRpcClient,
    private val session: String,
    private val current: () -> Boolean,
) {
    fun card(card: TranscriptEvent.PluginCard): PluginFormAction? {
        val form = card.form ?: return null
        if (form.owner != card.pluginId || form.id != card.cardId) return null
        return PluginFormAction(form, client, session, chat.profile, tool = null) {
            current() && chat.state.value.messages.any { (it as? ChatMessage.Event)?.event === card }
        }
    }

    fun result(ref: PluginResultRef, snapshot: PluginResult, visible: () -> Boolean): PluginFormAction? {
        val form = snapshot.form ?: return null
        val binding = snapshot.liveForm ?: return null
        if (form.owner != snapshot.owner || form.id != ref.id || form.revision != snapshot.revision ||
            !binding.ownedBy(chat, ref) || !binding.revisionCurrent()
        ) return null
        return PluginFormAction(form, client, session, chat.profile, ref.tool, binding.revisionCurrent) {
            current() && visible() && snapshot.liveForm === binding && binding.ownedBy(chat, ref) &&
                chat.state.value.messages.any { message ->
                    message is ChatMessage.Assistant && message.tools.any {
                        it.pluginResult == ref && it.completed && !it.running && !it.earlier && !it.failed && it.risk == null
                    }
                }
        }
    }
}

enum class PluginFormStatus { Closed, Opening, Editing, Sending, Invalid, Unavailable, Stale, Unconfirmed, Accepted }

/**
 * A tap opens the form with the registered owner before accepting input. A separate tap sends
 * exactly those answers, never a prompt. A lost acknowledgement can be checked, not blindly retried.
 */
class PluginFormAction internal constructor(
    val form: PluginForm,
    private val client: JsonRpcClient,
    private val session: String,
    private val profile: String?,
    private val tool: String?,
    private val revisionCurrent: () -> Boolean = { true },
    private val owns: () -> Boolean,
) {
    private val gate = Mutex()
    private val state = MutableStateFlow(PluginFormStatus.Closed)
    val status = state.asStateFlow()

    suspend fun open() = perform(null)
    suspend fun submit(values: Map<String, JsonPrimitive>) = perform(values.toMap())

    private fun current() = owns() && revisionCurrent()

    private suspend fun perform(values: Map<String, JsonPrimitive>?) {
        if (!gate.tryLock()) return
        try {
            val opening = values == null
            when (state.value) {
                PluginFormStatus.Closed, PluginFormStatus.Unavailable, PluginFormStatus.Unconfirmed -> if (!opening) return
                PluginFormStatus.Editing, PluginFormStatus.Invalid -> if (opening) return
                else -> return
            }
            if (!current()) {
                state.value = PluginFormStatus.Stale
                return
            }
            if (values != null && !form.accepts(values)) {
                state.value = PluginFormStatus.Invalid
                return
            }
            state.value = if (opening) PluginFormStatus.Opening else PluginFormStatus.Sending
            var submitted = false
            val outcome = try {
                // Recheck on submit too: the plugin may have been unloaded or a tool reassigned.
                val owner = client.ownerOf(tool, profile, form.owner, ::current)
                when {
                    !current() -> PluginFormStatus.Stale
                    owner != form.owner -> PluginFormStatus.Unavailable
                    else -> {
                        val kind = if (tool == null) "card" else "result"
                        val params = buildJsonObject {
                            put("session_id", session)
                            profile?.let { put("profile", it) }
                            put("id", form.id)
                            put("revision", form.revision)
                            put("kind", kind)
                            put("op", if (opening) "open" else "submit")
                            values?.let { put("values", JsonObject(it)) }
                        }
                        submitted = !opening
                        // In particular, don't inject a profile from a same-id session opened elsewhere.
                        val reply = client.requestForStoredRow("plugin.$owner.chat_form.v1", params) as? JsonObject
                        receipt(reply, kind, opening)
                    }
                }
            } catch (cancel: CancellationException) {
                state.value = if (submitted) PluginFormStatus.Unconfirmed else PluginFormStatus.Unavailable
                throw cancel
            } catch (_: Exception) {
                if (submitted) PluginFormStatus.Unconfirmed else PluginFormStatus.Unavailable
            }
            // A successful submit can trigger its own revision hint before the receipt arrives.
            // Only a matching acceptance may outlive the revision, never the owning screen or observation.
            val valid = if (outcome == PluginFormStatus.Accepted) owns() else current()
            state.value = if (valid) outcome else PluginFormStatus.Stale
        } finally {
            gate.unlock()
        }
    }

    private fun receipt(reply: JsonObject?, kind: String, opening: Boolean): PluginFormStatus {
        if (reply == null || reply.string("plugin_id") != form.owner || reply.string("session_id") != session ||
            reply.string("kind") != kind || reply.string("id") != form.id || reply.long("revision") != form.revision
        ) return if (opening) PluginFormStatus.Stale else PluginFormStatus.Unconfirmed
        return when (reply.string("status")) {
            "stale" -> PluginFormStatus.Stale
            "ready" -> if (opening && pluginForm(reply["directive"], form.owner, form.id) == form) {
                PluginFormStatus.Editing
            } else PluginFormStatus.Stale
            "accepted" -> if (!opening) PluginFormStatus.Accepted else PluginFormStatus.Stale
            "invalid" -> if (!opening) PluginFormStatus.Invalid else PluginFormStatus.Unavailable
            else -> if (opening) PluginFormStatus.Unavailable else PluginFormStatus.Unconfirmed
        }
    }
}
