package dev.hermeskotlin.desktop

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.push.PushApi
import dev.hermeskotlin.core.push.PushMessage
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.sync5.Sync5ClearRules
import dev.hermeskotlin.core.sync5.Sync5ClearSignal
import dev.hermeskotlin.core.sync5.Sync5Notice
import dev.hermeskotlin.core.sync5.Sync5ReadReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * sync5 (B2-1) on the desktop: its notices for a chat read, or an approval answered, on another device go too, while
 * Settings › Notifications › "Clear notifications read on another device" is on (off by default). A herald-push clear
 * (ids only) takes them down at once; a pass on reconnect and after each push asks the gateway's shared read watermark.
 * The chats read here are told to herald-push for the other devices ([Sync5ReadReporter]).
 */
internal class Sync5Desktop(
    private val notices: () -> LinuxNotifications?,
    private val settings: SettingsStore,
    private val connection: GatewayConnection,
    private val sessions: SessionsApi,
    push: PushApi,
    private val scope: CoroutineScope,
) {
    private val reporter = Sync5ReadReporter(settings, push, connection)
    private var pending: Job? = null

    private val on: Boolean get() = settings.settings.value?.sync5?.clearReadElsewhere == true

    fun start() {
        reporter.start(scope)
        scope.launch {
            var wasConnected = false
            connection.state.collect { state ->
                val now = state is ConnectionState.Connected
                if (now && !wasConnected) schedule()
                wasConnected = now
            }
        }
    }

    /** The desktop push's hook: true when [message] was a clear, handled here. */
    fun onPush(message: PushMessage, gatewayUrl: String): Boolean {
        if (message.type != PushMessage.CLEAR) {
            if (on) schedule()
            return false
        }
        if (!on) return true
        val signal = Sync5ClearSignal.parse(message) ?: return true
        val shown = notices()?.sync5Shown() ?: return true
        notices()?.sync5Withdraw(shown.filterValues { (gateway, notice) -> gateway == gatewayUrl && Sync5ClearRules.matches(signal, notice) }.keys)
        return true
    }

    private fun schedule() {
        pending?.cancel()
        pending = scope.launch {
            delay(DELAY_MS)
            try {
                reconcile()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Next push or reconnect tries again.
            }
        }
    }

    private suspend fun reconcile() {
        if (!on) return
        val connected = connection.state.value as? ConnectionState.Connected ?: return
        val gateway = connected.gateway.value
        val shown = notices()?.sync5Shown()?.filterValues { it.first == gateway }.orEmpty()
        val replies = shown.values.mapNotNull { it.second as? Sync5Notice.Reply }
        if (replies.isEmpty()) return
        val lists = HashMap<String?, List<SessionSummary>>()
        for (profile in replies.map { it.profile }.distinct().take(MAX_PROFILES)) {
            val page = withContext(Dispatchers.IO) { sessions.list(connected.gateway, limit = LIST_LIMIT, profile = profile) }
            if (page is ApiResult.Success) lists[profile] = page.value.sessions
        }
        if ((connection.state.value as? ConnectionState.Connected)?.gateway != connected.gateway) return
        val read = Sync5ClearRules.repliesRead(replies, lists).toSet()
        notices()?.sync5Withdraw(shown.filterValues { it.second in read }.keys)
    }

    private companion object {
        const val DELAY_MS = 2_000L
        const val LIST_LIMIT = 60
        const val MAX_PROFILES = 4
    }
}
