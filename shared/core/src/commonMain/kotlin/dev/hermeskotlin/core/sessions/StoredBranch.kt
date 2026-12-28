package dev.hermeskotlin.core.sessions

import dev.hermeskotlin.core.chat.long
import dev.hermeskotlin.core.chat.string
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.JsonRpcClient
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * One explicit duplicate, including any manual retries. Keep only the wire request and child identity, not
 * the socket or transcript. The dashboard indexes by key alone; never lend it to another row or route.
 */
class StoredBranchAttempt(socket: ConnectionState.Connected, private val profile: String?, parent: SessionSummary) {
    private val gateway = socket.gateway
    private val authority = socket.client.sessionAuthority
    private val storedId = parent.id
    internal var params: JsonObject? = null
    internal var receipt: StoredCopy? = null

    fun matches(socket: ConnectionState.Connected, profile: String?, parent: SessionSummary): Boolean =
        gateway == socket.gateway && authority == socket.client.sessionAuthority && this.profile == profile && storedId == parent.id
}

/**
 * Duplicate the saved chat selected in history, without opening it or sending a prompt. The gateway copies the
 * transcript itself. Legacy seeding is best effort, so check the child row before offering to open it. Null means
 * the copy couldn't be verified, not that it is safe to create another one.
 */
suspend fun SessionsApi.branchStored(
    socket: ConnectionState.Connected,
    profile: String?,
    parent: SessionSummary,
    attempt: StoredBranchAttempt = StoredBranchAttempt(socket, profile, parent),
): SessionSummary? {
    if (!parent.canBranchStored || !attempt.matches(socket, profile, parent)) return null
    val rpc = socket.client
    val copy = attempt.receipt ?: if (rpc.sessionAuthority) {
        rpc.branchOnAuthority(profile, parent.id, attempt)
    } else {
        rpc.branchOnDashboard(profile, parent, attempt)
    }
    if (copy == null || !copy.id.validId() || copy.id == copy.owner || parent.isChat(copy.id) ||
        copy.id == parent.lineageRootId || copy.id == parent.parentSessionId) return null
    // Once we know the child, retry only the lookup, even if the gateway has since forgotten the key.
    attempt.receipt = copy
    currentCoroutineContext().ensureActive()
    // The detail route can resolve a prefix; require the exact child. Older gateways can omit the ownership stamps.
    val row = (storedRow(socket.gateway, copy.id, profile) as? ApiResult.Success)?.value ?: return null
    if (row.string("id") != copy.id) return null
    if (copy.profile != null && "profile" in row && row.string("profile") != copy.profile) return null
    val child = HermesJson.decodeFromJsonElement<SessionSummary>(row)
    val source = child.parentSessionId
    if (source != null && source != copy.owner && !parent.isChat(source)) return null
    return child.takeUnless { it.messageCount == 0 }
}

internal data class StoredCopy(val id: String, val owner: String, val profile: String?)

/** Only a stored identity can be copied, never a synthetic key for a row from a different gateway. */
val SessionSummary.canBranchStored: Boolean get() = id.validId()

private fun String.validId() = isNotBlank() && trim() == this && this != "." && this != ".." && none { it.isISOControl() }

@OptIn(ExperimentalUuidApi::class)
private suspend fun JsonRpcClient.branchOnDashboard(
    profile: String?, parent: SessionSummary, attempt: StoredBranchAttempt,
): StoredCopy? {
    val previous = attempt.params
    // An old gateway accepted only a keyless write. A lost reply to it cannot be safely replayed.
    if (previous != null && "idempotency_key" !in previous) return null
    val params = previous ?: buildJsonObject {
        put("parent_session_id", parent.id)
        profile?.let { put("profile", it) }
        parent.cwd?.takeIf(String::isNotBlank)?.let { put("cwd", it) }
        put("source", "desktop")
        put("idempotency_key", Uuid.random().toString())
    }
    attempt.params = params
    val result = try {
        request("session.branch_stored", params)
    } catch (e: RpcException) {
        // Older closed contracts reject this optional key before the handler runs. No retry on an uncertain write,
        // and no empty session.create or client-side transcript replay when the method itself is missing.
        if (previous != null || e.code != 4000 ||
            !e.message.startsWith("invalid params for session.branch_stored: idempotency_key:")) throw e
        currentCoroutineContext().ensureActive()
        val legacy = JsonObject(params - "idempotency_key")
        attempt.params = legacy
        request("session.branch_stored", legacy)
    } as? JsonObject ?: return null
    val named = (result["info"] as? JsonObject).string("profile_name")?.takeIf(String::isNotBlank)
    if (profile != null && named != null && profile != named) return null
    return StoredCopy(result.string("stored_session_id") ?: return null, parent.id, profile ?: named)
}

/** A segment can belong to a different logical owner. Resolve it without history, as Desktop does. */
private suspend fun JsonRpcClient.branchOnAuthority(
    profile: String?, stored: String, attempt: StoredBranchAttempt,
): StoredCopy? {
    val resume = buildJsonObject {
        put("session_id", stored)
        profile?.let { put("profile", it) }
        put("defer_history", true)
        put("omit_messages", true)
    }
    val snapshot = try {
        requestForStoredRow("session.resume", resume) as? JsonObject ?: return null
    } catch (e: RpcException) {
        // Refusing a new attachment says nothing about the previous write.
        if (attempt.params != null) return null
        throw e
    }
    val owner = snapshot.string("session_id")?.takeIf { it.validId() } ?: return null
    val subscription = snapshot.string("subscription_id")?.takeIf(String::isNotBlank) ?: return null
    val named = (snapshot["info"] as? JsonObject).string("profile_name")?.takeIf(String::isNotBlank)
    val route = profile ?: named
    try {
        if (named != null && named != route) return null
        val previous = attempt.params
        val result = if (previous != null) {
            // Resume checks the target, not the preconditions: the receipt needs the exact original CAS tuple.
            if (previous.string("session_id") != owner || previous.string("profile") != route) return null
            currentCoroutineContext().ensureActive()
            requestForStoredRow("session.mutate", previous) as? JsonObject
        } else try {
            branchMutation(route, owner, snapshot, attempt)
        } catch (e: RpcException) {
            if (e.reason != "revision_conflict" && e.reason != "stale_generation") throw e
            // Only an explicit refusal with refreshed fences is safe to repeat, once.
            val fresh = e.data ?: throw e
            if (fresh.long("revision") == null || fresh.long("execution_generation") == null) throw e
            branchMutation(route, owner, fresh, attempt)
        }
        if (result.string("session_id") != owner || result.string("operation") != "branch") return null
        return StoredCopy(result.string("branched_session_id") ?: return null, owner, route)
    } finally {
        // A viewer that already held this subscription (or took it up in the meantime) still needs it.
        withContext(NonCancellable) {
            if (subscriptionOf(owner) != subscription) {
                runCatching {
                    requestForStoredRow("session.detach", buildJsonObject {
                        put("session_id", owner)
                        route?.let { put("profile", it) }
                        put("subscription_id", subscription)
                    }, timeoutMs = 3_000)
                }
            }
        }
    }
}

@OptIn(ExperimentalUuidApi::class)
private suspend fun JsonRpcClient.branchMutation(
    profile: String?, owner: String, fences: JsonObject, attempt: StoredBranchAttempt,
): JsonObject? {
    val revision = fences.long("revision") ?: return null
    val generation = fences.long("execution_generation") ?: return null
    currentCoroutineContext().ensureActive()
    val params = buildJsonObject {
        profile?.let { put("profile", it) }
        put("session_id", owner)
        put("request_id", Uuid.random().toString())
        put("expected_revision", revision)
        put("expected_generation", generation)
        put("operation", "branch")
        putJsonObject("payload") {}
    }
    attempt.params = params
    return requestForStoredRow("session.mutate", params) as? JsonObject
}
