package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.GatewayEvent
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The gateway's proposal, not an allowlist built from the command, description or top-level pattern_keys. */
data class ApprovalRuleProposal(
    val sessionId: String,
    val requestId: String,
    val patternKeys: List<String>,
    val profile: String? = null,
) {
    companion object {
        internal fun parse(params: JsonObject): ApprovalRuleProposal? {
            val rule = params["rule_proposal"] as? JsonObject ?: return null
            if (rule.size != 3 || rule.string("kind") != "command_patterns" || rule.string("scope") != "profile") return null
            val keys = rule.patternKeys() ?: return null
            val runtime = params.string("session_id")?.takeIf { it.isNotBlank() } ?: return null
            val request = params.string("request_id")?.takeIf { it.isNotBlank() } ?: return null
            val profile = params.string("profile")
            if (params.present("profile") && profile.isNullOrBlank()) return null
            if (params.present("kind") && params.string("kind") != "command") return null
            // The classic gateway always sends its choices. Never infer permission from the live UI's defaults.
            val choices = params["choices"] as? JsonArray ?: return null
            if (JsonPrimitive(ApprovalChoice.Always.wire) !in choices ||
                choices.any { it !is JsonPrimitive || !it.isString || ApprovalChoice.fromWire(it.content) == null }
            ) return null
            // expired_rules.record_expired only retains permanent authority for the literal boolean true.
            if (params["allow_permanent"] != JsonPrimitive(true) ||
                params.present("allow_session") && params["allow_session"] != JsonPrimitive(true) ||
                params.present("smart_denied") && params["smart_denied"] != JsonPrimitive(false)
            ) return null
            return ApprovalRuleProposal(runtime, request, keys, profile)
        }
    }
}

private fun JsonObject.present(key: String) = containsKey(key) && get(key) != JsonNull

private fun JsonObject.patternKeys(): List<String>? {
    val keys = this["pattern_keys"] as? JsonArray ?: return null
    return keys.map { key ->
        if (key !is JsonPrimitive || !key.isString || key.content.isBlank() || key.content.any { it.isISOControl() }) return null
        key.content
    }.takeIf { it.isNotEmpty() && it.distinct().size == it.size }
}

enum class ApprovalRuleStatus {
    NoRule, Offered, Saving, Saved, AlreadyCovered, AlreadySaved, Pending, Unknown, NotAllowed, ProfileGone, NotSaved,
    Unsupported, Rejected, Unconfirmed,
}

/** Not an InputRequest: no answer, keyboard shortcut, notification or voice action can run it. */
class ExpiredApproval(
    val gatewayHost: String,
    val profile: String?,
    val command: String,
    val rule: ApprovalRuleProposal?,
    val status: ApprovalRuleStatus,
) {
    val patternKeys: List<String> get() = rule?.patternKeys.orEmpty()
    val canSave: Boolean get() = rule != null && (status == ApprovalRuleStatus.Offered || status == ApprovalRuleStatus.NotSaved)

    internal fun withStatus(next: ApprovalRuleStatus) = ExpiredApproval(gatewayHost, profile, command, rule, next)
}

/** Requests and cancellations arrive on separate flows. Remember a timeout that won that race, and
 * keep the ids after dismissal so a duplicate frame cannot revive either a prompt or a spent rule. */
class ApprovalWithdrawal internal constructor(
    internal val frameId: String,
    internal val awaitingFrame: Boolean,
    internal val requestId: String? = null,
    internal val card: ExpiredApproval? = null,
)

/** Detaching invalidates every offer, including a retry. An outstanding write may already have
 * succeeded. Replace the sending instance so a late receipt cannot turn it back into a retry. */
internal fun ChatState.detachedApprovals(): List<ApprovalWithdrawal> = approvalWithdrawals.mapNotNull { item ->
    val card = item.card ?: return@mapNotNull null
    when (card.status) {
        ApprovalRuleStatus.Saving -> ApprovalWithdrawal(item.frameId, false, item.requestId, card.withStatus(ApprovalRuleStatus.Unconfirmed))
        ApprovalRuleStatus.Unconfirmed -> item
        else -> null
    }
}

// A request.cancel names the JSON-RPC frame, never the rule's request_id.
private val InputRequest.Approval.ruleKey get() = requestId?.let { "rule:$it" }
private val InputRequest.Approval.ids get() = listOfNotNull("frame:$id", ruleKey)

internal fun ChatState.retireApproval(request: InputRequest.Approval): ChatState = copy(
    inputRequests = inputRequests.filterNot { it === request },
    retiredApprovalIds = retiredApprovalIds + request.ids,
)

internal fun ChatState.finishInputs(): ChatState = copy(
    inputRequests = emptyList(),
    retiredApprovalIds = retiredApprovalIds + inputRequests.filterIsInstance<InputRequest.Approval>().flatMap { it.ids },
)

/** Keep the original object (and thus its notification/confirmation) only for uninterrupted
 * membership in the gateway's open set. A live frame buffered during attach isn't that proof. */
internal fun ChatState.resumeInputs(
    open: List<InputRequest>, heard: List<InputRequest>, sameTurn: Boolean, runtime: String, profile: String?,
    withdrawn: Set<String>,
): ChatState {
    val previous = inputRequests.filterIsInstance<InputRequest.Approval>()
    val approvals = open.filterIsInstance<InputRequest.Approval>()
    val continuing = previous.filter { old ->
        sameTurn && old.id !in withdrawn && approvals.any { old.sameApproval(it) } &&
            heard.none { it.id == old.id && (it !is InputRequest.Approval || !old.sameApproval(it)) }
    }
    val retired = retiredApprovalIds + withdrawn.map { "frame:$it" } + previous.filterNot { it in continuing }.flatMap { it.ids }
    val requests = (open + heard).distinctBy { it.id }.mapNotNull { request ->
        if (request !is InputRequest.Approval) return@mapNotNull request
        if (request.ids.any { it in retired } || !request.belongsTo(runtime, profile) ||
            request.requestId != null && approvals.any { it.id != request.id && it.requestId == request.requestId }
        ) return@mapNotNull null
        continuing.firstOrNull { it.id == request.id } ?: request
    }
    return copy(inputRequests = requests, retiredApprovalIds = retired, approvalWithdrawals = detachedApprovals())
}

internal fun ChatState.withdrawInput(chat: ChatSession, event: GatewayEvent, id: String): ChatState {
    val request = inputRequests.firstOrNull { it.id == id }
    val cleared = copy(
        inputRequests = inputRequests.filterNot { it.id == id },
        retiredApprovalIds = if (request is InputRequest.Approval || event.type.startsWith("approval.")) retiredApprovalIds + "frame:$id" else retiredApprovalIds,
    )
    val payload = event.payload as? JsonObject
    if (event.type != "request.cancel" || payload.string("method") != "approval" || payload.string("id") != id ||
        id.isBlank() || runtimeSessionId == null || event.sessionId != runtimeSessionId ||
        "frame:$id" in retiredApprovalIds || request != null && request !is InputRequest.Approval
    ) return cleared
    val timeout = payload.string("reason") == "timeout"
    val retired = ApprovalWithdrawal(id, awaitingFrame = timeout && request == null)
    val cards = approvalWithdrawals + retired
    val next = cleared.copy(
        approvalWithdrawals = cards.filterIndexed { index, item ->
            index >= cards.size - 8 || item.card?.status == ApprovalRuleStatus.Saving || item.card?.status == ApprovalRuleStatus.Unconfirmed
        },
        retiredApprovalIds = cleared.retiredApprovalIds + "frame:$id",
    )
    return if (timeout && request is InputRequest.Approval) next.expireApproval(chat, request) else next
}

internal fun ChatState.receiveInput(chat: ChatSession, request: InputRequest): ChatState {
    val existing = inputRequests.firstOrNull { it.id == request.id }
    if (existing is InputRequest.Approval && (request !is InputRequest.Approval || !existing.sameApproval(request))) {
        return retireApproval(existing)
    }
    if (existing != null) return this
    if (request is InputRequest.Approval) {
        if (!request.belongsTo(runtimeSessionId ?: return this, chat.profile)) return this
        val retired = approvalWithdrawals.find { it.frameId == request.id }
        if (retired?.awaitingFrame == true && request.ruleKey?.let { it in retiredApprovalIds } != true) return expireApproval(chat, request)
        if (request.ids.any { it in retiredApprovalIds }) return this
        if (request.requestId != null) {
            val reused = inputRequests.filterIsInstance<InputRequest.Approval>().firstOrNull { it.requestId == request.requestId }
            if (reused != null) return retireApproval(reused)
        }
    }
    return copy(inputRequests = inputRequests + request)
}

private fun ChatState.expireApproval(chat: ChatSession, request: InputRequest.Approval): ChatState {
    if (request.delivery != InputRequestDelivery.ServerRequest) return this
    val rule = request.ruleProposal?.takeIf {
        it.sessionId == runtimeSessionId && (it.profile == null || it.profile == chat.profile) && chat.profile?.isBlank() != true
    }
    val status = when {
        // The session authority has no save handler. Its legacy fallback cannot resolve an authority runtime.
        chat.connectedClient()?.sessionAuthority != false -> ApprovalRuleStatus.Unsupported
        rule == null -> ApprovalRuleStatus.NoRule
        else -> ApprovalRuleStatus.Offered
    }
    val command = if (status == ApprovalRuleStatus.Offered) request.command else ""
    val expired = ExpiredApproval(chat.gateway.host, chat.profile, command, rule, status)
    return copy(retiredApprovalIds = retiredApprovalIds + request.ids, approvalWithdrawals = approvalWithdrawals.map {
        if (it.frameId != request.id) it else ApprovalWithdrawal(it.frameId, false, rule?.requestId, expired)
    })
}

internal fun ChatState.replaceExpired(card: ExpiredApproval, replacement: ExpiredApproval?): ChatState =
    copy(approvalWithdrawals = approvalWithdrawals.map {
        if (it.card !== card) it else ApprovalWithdrawal(it.frameId, false, it.requestId, replacement)
    })

/** A fresh, confirmed card on this attachment only. No resume, fallback write or automatic retry:
 * the gateway can save even a previously spent request again if someone has since removed the rule. */
internal suspend fun MutableStateFlow<ChatState>.saveApprovalRule(chat: ChatSession, card: ExpiredApproval, confirmed: Boolean) {
    if (!confirmed || !card.canSave || card.profile != chat.profile) return
    val rule = card.rule ?: return
    val client = chat.connectedClient() ?: return
    if (client.sessionAuthority || !chat.isAttachedTo(client)) return
    val sending = card.withStatus(ApprovalRuleStatus.Saving)
    val before = getAndUpdate { state ->
        if (state.runtimeSessionId != rule.sessionId) state else state.replaceExpired(card, sending)
    }
    if (before.runtimeSessionId != rule.sessionId || before.approvalWithdrawals.none { it.card === card }) return
    var outcome = ApprovalRuleStatus.Unconfirmed
    try {
        if (chat.connectedClient() !== client || !chat.isAttachedTo(client) || value.approvalWithdrawals.none { it.card === sending }) return
        val reply = client.request("approval.save_rule", buildJsonObject {
            put("session_id", rule.sessionId)
            put("request_id", rule.requestId)
            chat.profile?.let { put("profile", it) }
        })
        outcome = rule.result(reply)
    } catch (e: CancellationException) {
        throw e
    } catch (e: RpcException) {
        outcome = if (e.code == -32601) ApprovalRuleStatus.Unsupported else ApprovalRuleStatus.Rejected
    } catch (_: Exception) {
        // A timeout or lost link is not evidence that the write failed.
    } finally {
        update { it.replaceExpired(sending, sending.withStatus(outcome)) }
    }
}

private fun ApprovalRuleProposal.result(reply: JsonElement): ApprovalRuleStatus {
    if (reply !is JsonObject || reply.present("pattern_keys") && reply.patternKeys() != patternKeys) return ApprovalRuleStatus.Unconfirmed
    return when (reply.string("status")) {
        "saved" -> ApprovalRuleStatus.Saved
        "already_covered" -> ApprovalRuleStatus.AlreadyCovered
        "already_saved" -> ApprovalRuleStatus.AlreadySaved
        "pending" -> ApprovalRuleStatus.Pending
        "unknown" -> ApprovalRuleStatus.Unknown
        "not_allowed" -> ApprovalRuleStatus.NotAllowed
        "profile_gone" -> ApprovalRuleStatus.ProfileGone
        "not_saved" -> ApprovalRuleStatus.NotSaved
        else -> ApprovalRuleStatus.Unconfirmed
    }
}
