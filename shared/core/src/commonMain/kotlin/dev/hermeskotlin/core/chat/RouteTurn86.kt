package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.rpc.JsonRpcClient
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.serialization.json.JsonObject

/** A single, verified composer decision. No prompt, file contents or credentials are retained. */
class RouteTurn86(
    private val chat: ChatSession,
    private val client: JsonRpcClient,
    private val epoch: Long,
    val pick: ModelOption,
    private val failed: String,
    private val confirm: String,
    private val stillCurrent: () -> Boolean,
    private val ask: (ModelOption, String) -> Unit,
) {
    internal suspend fun checkCurrent(session: ChatSession, socket: JsonRpcClient, switched: Boolean = false) {
        if (session !== chat || socket !== client || !SignInGate.holding { it == epoch } ||
            chat.connectedClient() !== client || !stillCurrent() || chat.state.value.running ||
            chat.state.value.activeModelFallback != null || chat.hasProjectModel86 || (switched && (!matches() || !chat.isAttachedTo(client)))
        ) throw RpcException(0, failed)
    }

    private fun matches() = chat.state.value.let { it.model == pick.id && it.provider == pick.provider }

    /** Called under the session's send lock, after attach (even a first send must pass the price guard), before files. */
    internal suspend fun apply(session: ChatSession, socket: JsonRpcClient) {
        checkCurrent(session, socket)
        if (matches()) return
        val result = chat.switchModel86(pick.id, pick.provider, confirm = false, automatic = this)
        checkCurrent(session, socket)
        when (result) {
            is ModelSwitch.NeedsConfirmation -> {
                ask(pick, result.message)
                throw RpcException(0, confirm)
            }
            ModelSwitch.Failed -> throw RpcException(0, failed)
            ModelSwitch.Done -> if (!matches()) throw RpcException(0, failed)
        }
    }

    /** Unlike a manual change, a deferred or ambiguous switch is not authority to submit a prompt. */
    internal fun accepted(reply: JsonObject?): Boolean {
        if (reply == null || reply.boolean("deferred") == true || reply.string("status") !in setOf(null, "ok", "applied")) return false
        return if (client.sessionAuthority) {
            reply.string("model") == pick.id && reply.string("provider") == pick.provider
        } else {
            reply.string("key") == "model" && reply.string("value") == pick.id && reply.string("scope") == "session"
        }
    }
}
