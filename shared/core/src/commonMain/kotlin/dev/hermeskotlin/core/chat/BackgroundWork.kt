package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.rpc.GatewayEvent
import dev.hermeskotlin.core.rpc.JsonRpcClient
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.sessions.ActiveSessions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * What a chat has going on beside its turn: background processes the agent started and subagents still at work.
 * Kept apart from [ChatState.running], which says only that a reply is being written: a dev server can outlive any
 * number of turns without the agent being busy.
 */
data class BackgroundWork(val processes: Int = 0, val subagents: Int = 0) {
    val any: Boolean get() = processes > 0 || subagents > 0
    val total: Int get() = processes.plusCount(subagents)
}

/**
 * The background work of a chat, from its latest `process.list` ([processes], null when not known yet) and the
 * [subagents] it has seen. Only subagents queued or running count: one sent off unwatched has no known end here,
 * and counting it would leave a badge on forever.
 */
fun backgroundWorkOf(processes: List<BackgroundProcess>?, subagents: List<Subagent>): BackgroundWork =
    BackgroundWork(
        processes = processes.orEmpty().count { it.running },
        subagents = subagents.count { it.status.live },
    )

/** One subscription for the list and options dot on the same gateway/profile. Last observer out drops the data. */
@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundWorkTracker internal constructor(
    private val connection: GatewayConnection,
    private val host: ChatHost,
    private val active: ActiveSessions,
    private val enabled: Flow<Boolean>,
    private val scope: CoroutineScope,
) {
    private data class Route(val gateway: GatewayUrl, val profile: String?)
    private class Watch {
        val state = MutableStateFlow(BackgroundRoster())
        var readers = 0
        lateinit var job: Job
    }

    private val mutex = Mutex()
    private val watches = mutableMapOf<Route, Watch>()
    private val refreshes = MutableSharedFlow<Route>(extraBufferCapacity = 16)

    fun observe(gateway: GatewayUrl, profile: String?): Flow<BackgroundRoster> = flow {
        val route = Route(gateway, profile)
        val watch = mutex.withLock {
            watches.getOrPut(route) {
                Watch().also { it.job = scope.launch { track(route, it.state) } }
            }.also { it.readers++ }
        }
        try {
            emitAll(watch.state)
        } finally {
            withContext(NonCancellable) {
                mutex.withLock {
                    if (--watch.readers == 0) {
                        watches.remove(route)
                        watch.job.cancel()
                    }
                }
            }
        }
    }

    fun refresh(gateway: GatewayUrl, profile: String?) {
        refreshes.tryEmit(Route(gateway, profile))
    }

    private suspend fun track(route: Route, shown: MutableStateFlow<BackgroundRoster>) {
        combine(connection.state, connection.idle, enabled.distinctUntilChanged(), host.ownerVersion) { state, idle, on, owner ->
            val client = (state as? ConnectionState.Connected)?.takeIf { it.gateway == route.gateway && !idle }?.client
            Triple(client, on, owner)
        }.distinctUntilChanged().collectLatest { (client, on, owner) ->
            shown.value = BackgroundRoster(when {
                !on -> BackgroundPhase.Disabled
                client == null -> BackgroundPhase.Offline
                else -> BackgroundPhase.Loading
            })
            if (client != null && on) subscribe(route, client, owner, shown)
        }
    }

    private enum class Wake { Open, Refresh, Changed, Attached }

    private suspend fun subscribe(route: Route, client: JsonRpcClient, owner: Long, shown: MutableStateFlow<BackgroundRoster>) = coroutineScope {
        var expiry: Job? = null
        val legacy = MutableStateFlow(false)
        fun attached() = host.session.value?.takeIf {
            it.gateway == route.gateway && it.profile == route.profile && it.ownerVersion == owner && it.isAttachedTo(client)
        }
        // Current gateways need no token-by-token ChatState subscription. Only an old gateway's
        // fallback has to be invalidated when the open chat or its attachment changes.
        val attachment = legacy.filter { it }.flatMapLatest { host.session }.flatMapLatest { chat ->
            if (chat == null || chat.gateway != route.gateway || chat.profile != route.profile) flowOf(null)
            else chat.state.map { state ->
                if (chat.isAttachedTo(client)) Triple(chat, state.runtimeSessionId, state.storedSessionId) else null
            }
        }.distinctUntilChanged().drop(1)
        val wakes = merge(
            refreshes.filter { it == route && shown.value.phase != BackgroundPhase.Loading }.map { Wake.Refresh },
            client.events.filter { it.affectsRoster(route.profile) }.map { Wake.Changed },
            attachment.map { Wake.Attached },
        )
        // A change cancels the older read *before* settling the burst. No timer ever sends a request.
        wakes.onStart { emit(Wake.Open) }.collectLatest { wake ->
            if (wake == Wake.Changed) delay(750)
            if (active.inBackground || connection.idle.value) {
                shown.value = BackgroundRoster(BackgroundPhase.Stale)
                return@collectLatest
            }
            if (wake == Wake.Attached) shown.value = BackgroundRoster()
            if (wake == Wake.Refresh) shown.value = shown.value.copy(phase = BackgroundPhase.Loading)
            val next = withTimeoutOrNull(10_000) {
                if (!legacy.value) {
                    val snapshot = read(client, route.profile)
                    if (snapshot.phase != BackgroundPhase.Unsupported) {
                        return@withTimeoutOrNull snapshot.withHierarchy(attached())
                    }
                    legacy.value = true
                }
                localWork(attached())
            } ?: BackgroundRoster(BackgroundPhase.Failed)
            if ((connection.state.value as? ConnectionState.Connected)?.client !== client || host.ownerVersion.value != owner) return@collectLatest
            // Expiry belongs to the confirmed answer, not the next request. An event burst or a
            // stalled refresh must not keep an old badge alive by cancelling its deadline.
            expiry?.cancelAndJoin()
            shown.value = next
            if (next.phase == BackgroundPhase.Ready || next.sessions.isNotEmpty()) {
                expiry = this@coroutineScope.launch {
                    delay(BACKGROUND_MAX_AGE_MS)
                    shown.value = BackgroundRoster(BackgroundPhase.Stale)
                }
            }
        }
    }

    private suspend fun read(client: JsonRpcClient, profile: String?): BackgroundRoster = try {
        val params = buildJsonObject { profile?.let { put("profile", it) } }
        parseBackgroundRoster(client.request("subagent.roster", params, timeoutMs = 8_000))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Never retry a refused named profile without the profile. Only a missing method enables the fallback.
        BackgroundRoster(if (e is RpcException && e.code == -32601) BackgroundPhase.Unsupported else BackgroundPhase.Failed)
    }
}

/** Only the attached chat can ask for a tree. Do not join against `delegation.status`: it is gateway-wide. */
private suspend fun BackgroundRoster.withHierarchy(chat: ChatSession?): BackgroundRoster {
    val id = chat?.state?.value?.storedSessionId ?: return this
    val entry = sessions[id]?.takeIf { it.work.subagents > 0 } ?: return this
    val roots = withTimeoutOrNull(1_500) { chat.activeSubagents() } ?: return this
    if (chat.state.value.storedSessionId != id) return this
    val byId = roots.associateBy { it.key }
    val rows = if (entry.tasks.isEmpty() && roots.size == entry.work.subagents) roots else entry.tasks.map { task ->
        byId[task.key]?.copy(status = task.status) ?: task
    }
    return copy(sessions = sessions + (id to entry.copy(tasks = rows)))
}

/** Old gateways only know the open chat's runtime. Never attach other conversations to discover their work. */
private suspend fun localWork(chat: ChatSession?): BackgroundRoster = coroutineScope {
    val unavailable = BackgroundRoster(BackgroundPhase.Unsupported)
    val id = chat?.state?.value?.storedSessionId ?: return@coroutineScope unavailable
    val processes = async { chat.processes() }
    // Cached ChatState can still contain running children from a previous socket.
    val roots = chat.activeSubagents().orEmpty()
    val work = BackgroundWork(processes.await().orEmpty().count { it.running }, roots.sumOf { it.treeSize() })
    if (!work.any || chat.state.value.storedSessionId != id) unavailable
    else unavailable.copy(sessions = mapOf(id to BackgroundEntry(work, roots)))
}

private fun SubagentRow.treeSize(): Int = 1 + children.sumOf { it.treeSize() }

private fun GatewayEvent.affectsRoster(profile: String?): Boolean = when (type) {
    "subagent.spawn_requested", "subagent.start", "subagent.complete", "terminal.close", "message.complete" -> true
    // A background terminal can start long before this turn ends. Its output chunks never trigger reads.
    "tool.complete" -> {
        val tool = payload as? JsonObject
        tool.string("name") == "terminal" && !(tool?.get("result") as? JsonObject).string("session_id").isNullOrBlank()
    }
    "sessions.changed" -> {
        val profiles = (payload as? JsonObject)?.get("profiles") as? JsonArray
        profile == null || profiles.isNullOrEmpty() || JsonPrimitive(profile) in profiles
    }
    else -> false
}

/** Silent work may have ended elsewhere. Expire once, without refreshing in a loop. */
const val BACKGROUND_MAX_AGE_MS = 10 * 60_000L
