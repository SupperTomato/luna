package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.core.rpc.JsonRpcClient
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.rpc.RpcTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.takeWhile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64

data class PluginResultRef(val tool: String, val id: String)

data class PluginResult(
    val owner: String,
    val revision: Long,
    val text: String,
    val media: List<ReplyMedia>,
    val final: Boolean,
    val form: PluginForm? = null,
) {
    // Only an observed snapshot, not a parsed value or a copy, can authorize opening its form.
    @kotlin.concurrent.Volatile internal var liveForm: LiveForm? = null

    internal class LiveForm(
        val ownedBy: (ChatSession, PluginResultRef) -> Boolean,
        val revisionCurrent: () -> Boolean,
    )
}

internal val handle = Regex("[A-Za-z0-9_-]{1,64}")
internal val pluginName = Regex("[a-z0-9_-]{1,64}")
private val filename = Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,119}")

internal fun pluginResultId(result: JsonElement?): String? {
    val obj = when (result) {
        is JsonObject -> result
        is JsonPrimitive -> {
            val text = result.content
            if (text.length > 8192 || ("luna_result_v1" !in text && "kyllene_result_v1" !in text)) return null
            runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject
        }
        else -> null
    }
    if (obj == null || ("luna_result_v1" in obj && "kyllene_result_v1" in obj)) return null
    val key = if ("luna_result_v1" in obj) "luna_result_v1" else "kyllene_result_v1"
    return obj.string(key)?.takeIf(handle::matches)
}

// Only inline bytes. A file name is a display/save name, never a path to fetch or a widget.
internal fun JsonObject.snapshot(owner: String, id: String): PluginResult? {
    if (string("id") != id || ("plugin_id" in this && string("plugin_id") != owner)) return null
    val revision = long("revision")?.takeIf { it > 0 } ?: return null
    val text = string("text").orEmpty().take(8192)
    var remaining = 4 * 1024 * 1024
    val media = (get("files") as? JsonArray).orEmpty().take(16).mapNotNull { element ->
        val file = element as? JsonObject ?: return@mapNotNull null
        val name = file.string("name")?.takeIf(filename::matches) ?: return@mapNotNull null
        val data = file.string("base64")?.takeIf { it.length in 1..remaining } ?: return@mapNotNull null
        if (runCatching { Base64.decode(data) }.isFailure) return@mapNotNull null
        remaining -= data.length
        val image = GatewayFileKind.of(name) == GatewayFileKind.Image
        // The native list keys by source. Retain distinct save names even when the bytes match.
        ReplyMedia("data:application/octet-stream;name=$name;base64,$data", name, image)
    }.distinctBy { it.source }
    val final = this["final"] == JsonPrimitive(true)
    if (!final && text.isBlank() && media.isEmpty()) return null
    val form = if (text.isBlank()) null else pluginForm(get("directive"), owner, id)?.takeIf { it.revision == revision }
    return PluginResult(owner, revision, text, media, final, form)
}

internal suspend fun JsonRpcClient.ownerOf(
    tool: String?, profile: String?, advertised: String? = null, current: () -> Boolean,
): String? {
    val info = request("runtime.describe") as? JsonObject
    val capabilities = info?.get("capabilities") as? JsonArray ?: return null
    if (JsonPrimitive("plugin-rpc-v1") !in capabilities || !current()) return null
    // plugins.list gives counts. plugins.manage list gives exact, unambiguous registered tool names.
    val inventory = request("plugins.manage", buildJsonObject {
        put("action", "list")
        profile?.let { put("profile", it) }
    }) as? JsonObject
    val plugins = inventory?.get("plugins") as? JsonArray ?: return null
    val row = plugins.filterIsInstance<JsonObject>().singleOrNull {
        if (tool == null) it.string("key") == advertised
        else it.string("status") == "enabled" && JsonPrimitive(tool) in (it["tools"] as? JsonArray).orEmpty()
    } ?: return null
    if (row.string("status") != "enabled") return null
    return row.string("name")?.takeIf { it == row.string("key") && pluginName.matches(it) && (advertised == null || it == advertised) }
}

internal fun ChatSession.resultTarget(chat: ChatState, link: ConnectionState): Pair<JsonRpcClient, String>? {
    val client = (link as? ConnectionState.Connected)?.takeIf { it.gateway == gateway }?.client ?: return null
    if (!client.sessionAuthority || !isAttachedTo(client)) return null
    val attached = chat.attachment as? Attachment.Attached ?: return null
    val stored = chat.storedSessionId ?: return null
    val session = attached.runtimeSessionId
    if (session.isBlank() || (session != stored && attached.resumedFrom != stored)) return null
    return client to session
}

internal fun ChatSession.followPluginResult(
    tool: ToolActivity,
    connection: StateFlow<ConnectionState>,
    parsing: CoroutineDispatcher,
): Flow<PluginResult> = channelFlow {
    val ref = tool.pluginResult ?: return@channelFlow
    val (name, id) = ref
    if (!tool.completed || tool.failed || tool.earlier || tool.risk != null) return@channelFlow
    // A new attachment gets a new screen observer, never the previous client's retained result.
    val target = resultTarget(state.value, connection.value) ?: return@channelFlow
    val (client, session) = target
    val attachment = state.value.attachment
    fun current() = state.value.attachment === attachment && resultTarget(state.value, connection.value) == target
    combine(state, connection, ::resultTarget).distinctUntilChanged().collectLatest { active ->
        if (active != target || !current()) return@collectLatest
        var latest: PluginResult? = null
        try {
            val owner = client.ownerOf(name, profile, current = ::current) ?: return@collectLatest
            if (!current()) return@collectLatest
            val method = "plugin.$owner.chat_result.v1"
            val params = buildJsonObject {
                put("session_id", session)
                put("id", id)
                profile?.let { put("profile", it) }
            }
            // Subscribe before the first read. Events are hints only, including when replayed.
            // A newer hint retires the old controls even before the next read, or if that read fails.
            val newestHint = MutableStateFlow(0L)
            channelFlow<Long> {
                // Conflation keeps the last hint. Never let a replay replace a newer pending revision.
                client.events.onSubscription { send(Long.MAX_VALUE) }.collect { event ->
                    if (event.sessionId != session || event.type != method) return@collect
                    val body = event.payload as? JsonObject
                    if (body.string("id") != id) return@collect
                    val revision = body.long("revision") ?: return@collect
                    if (revision > newestHint.value) {
                        newestHint.value = revision
                        send(revision)
                    }
                }
            }.conflate().takeWhile { hint ->
                if (!current()) return@takeWhile false
                // A final form never reads again, but a newer hint can still retire its controls.
                val previous = latest
                if (previous?.final == true) return@takeWhile hint <= previous.revision
                if (hint > (previous?.revision ?: 0)) {
                    // One failed read must not silence later updates. Only a new hint initiates another read.
                    val result = try {
                        val reply = client.requestForStoredRow(method, params) as? JsonObject
                        if (reply != null && "session_id" in reply && reply.string("session_id") != session) null
                        else withContext(parsing) { reply?.snapshot(owner, id) }
                    } catch (_: RpcException) {
                        null
                    } catch (_: RpcTimeoutException) {
                        null
                    }
                    if (result != null && result.revision > (latest?.revision ?: 0) && current()) {
                        latest?.liveForm = null
                        if (result.form != null) result.liveForm = PluginResult.LiveForm(
                            ownedBy = { chat, requested -> chat === this@followPluginResult && requested == ref && current() },
                            revisionCurrent = { newestHint.value <= result.revision },
                        )
                        latest = result
                        send(result)
                    }
                    if (latest?.final != true) delay(250)
                }
                latest?.let { !it.final || it.form != null } ?: true
            }.collect {}
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Keep the ordinary tool output and any last good snapshot. Reattach reads afresh.
        } finally {
            latest?.liveForm = null
        }
    }
}
