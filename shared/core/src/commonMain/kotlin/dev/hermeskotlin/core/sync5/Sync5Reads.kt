package dev.hermeskotlin.core.sync5

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.push.PushApi
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A chat this device just marked read on the gateway (`last_read_at`). */
data class Sync5Read(val gateway: GatewayUrl, val sessionId: String, val profile: String?)

/** Every read this device writes to the gateway's shared watermark ([dev.hermeskotlin.core.sessions.SessionsApi.setUnread]). */
object Sync5Reads {
    private val _reads = MutableSharedFlow<Sync5Read>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val reads: SharedFlow<Sync5Read> = _reads.asSharedFlow()

    fun read(gateway: GatewayUrl, sessionId: String, profile: String?) {
        _reads.tryEmit(Sync5Read(gateway, sessionId, profile))
    }
}

/**
 * Tells herald-push of the chats read here, so it pushes a clear (ids only) to the other devices and their reply
 * notifications go at once, even while those sleep. Only while [Sync5Settings.clearReadElsewhere] is on here, and only
 * to a plugin that says it does it (`notification_clear` in `/herald-push info`): an older one is never asked.
 * Reads close together are sent as one clear of up to [Sync5ClearSignal.MAX_SESSIONS] chats per profile.
 */
class Sync5ReadReporter(
    private val settings: SettingsStore,
    private val push: PushApi,
    private val connection: GatewayConnection,
    private val batchMillis: Long = 1_500,
) {
    private val lock = Mutex()
    private val pending = LinkedHashMap<Pair<GatewayUrl, String?>, LinkedHashSet<String>>()
    private var supported: Pair<GatewayUrl, Boolean>? = null
    private var started = false

    fun start(scope: CoroutineScope) {
        if (started) return
        started = true
        scope.launch {
            Sync5Reads.reads.collect { read ->
                if (settings.settings.value?.sync5?.clearReadElsewhere != true) return@collect
                if (!Sync5ClearSignal.validId(read.sessionId)) return@collect
                val first = lock.withLock {
                    val wasEmpty = pending.isEmpty()
                    pending.getOrPut(read.gateway to read.profile) { LinkedHashSet() }.add(read.sessionId)
                    wasEmpty
                }
                if (first) launch {
                    delay(batchMillis)
                    flush()
                }
            }
        }
    }

    /** Sends what waits; what can't go now (no plugin, another gateway, offline) is dropped: reconcile covers it. */
    suspend fun flush() {
        val batches = lock.withLock { pending.toMap().also { pending.clear() } }
        val connected = connection.state.value as? ConnectionState.Connected ?: return
        for ((key, ids) in batches) {
            val (gateway, profile) = key
            if (gateway != connected.gateway) continue
            if (!supports(gateway)) return
            ids.toList().chunked(Sync5ClearSignal.MAX_SESSIONS).forEach { chunk ->
                try {
                    push.sync5Clear(body(Sync5ClearKind.Completion, chunk, profile))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The other devices' reconcile still takes their notifications down later.
                }
            }
        }
    }

    private suspend fun supports(gateway: GatewayUrl): Boolean {
        supported?.takeIf { it.first == gateway }?.let { return it.second }
        val yes = try {
            push.info()?.features?.contains(FEATURE) == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        }
        supported = gateway to yes
        return yes
    }

    companion object {
        /** What a herald-push that sends clears says in `info`'s features. */
        const val FEATURE = "notification_clear"

        /** The `/herald-push clear` argument: ids only. */
        fun body(kind: Sync5ClearKind, sessionIds: List<String>, profile: String?, requestId: String? = null): String = buildJsonObject {
            put("kind", kind.wire)
            put("session_ids", JsonArray(sessionIds.take(Sync5ClearSignal.MAX_SESSIONS).map { JsonPrimitive(it) }))
            profile?.let { put("profile", it) }
            requestId?.let { put("request_id", it) }
        }.toString()
    }
}
