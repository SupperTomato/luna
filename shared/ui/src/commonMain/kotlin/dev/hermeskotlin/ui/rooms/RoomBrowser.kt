package dev.hermeskotlin.ui.rooms

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.rooms.HostedRooms
import dev.hermeskotlin.core.rooms.Room
import dev.hermeskotlin.core.rooms.RoomRoute
import dev.hermeskotlin.core.rooms.RoomsApi
import dev.hermeskotlin.ui.inbox.Words
import dev.hermeskotlin.ui.inbox.words
import dev.hermeskotlin.ui.inbox.wordsThen
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class RoomBrowserState(
    val result: HostedRooms? = null,
    val loading: Boolean = false,
    val error: Words? = null,
)

/** A snapshot on this socket, requested only by Browse or Refresh. Never feeds the sidebar poll or notifications. */
internal class RoomBrowser(
    private val scope: CoroutineScope,
    private val api: RoomsApi,
    private val connection: GatewayConnection,
) {
    private val shown = MutableStateFlow<RoomBrowserState?>(null)
    val state = shown.asStateFlow()
    private var source: RoomRoute? = null
    private var socket: ConnectionState.Connected? = null
    private var read: Job? = null

    init {
        scope.launch {
            connection.state.collect { if (socket != null && it !== socket) disconnected() }
        }
    }

    fun bind(url: GatewayUrl, profile: String?) {
        val next = RoomRoute(url, profile)
        if (source != next) {
            dismiss()
            source = next
        }
    }

    fun dismiss() {
        read?.cancel()
        socket = null
        shown.value = null
    }

    private fun disconnected() {
        dismiss()
        shown.value = RoomBrowserState(error = words(Res.string.rooms85_disconnected))
    }

    fun show() {
        val route = source ?: return
        if (shown.value?.loading == true) return
        val current = connection.state.value as? ConnectionState.Connected
        if (current == null || current.gateway != route.gateway) return disconnected()
        val previous = shown.value?.result.takeIf { current === socket }
        socket = current
        shown.value = RoomBrowserState(previous, loading = true)
        read = scope.launch {
            if (connection.state.value !== current) return@launch disconnected()
            val next = try {
                RoomBrowserState(api.forRoute(route).listAll(route.profile))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RoomBrowserState(error = wordsThen(Res.string.rooms85_failed, e.message))
            }
            if (source != route || socket !== current) return@launch
            if (connection.state.value !== current) disconnected() else shown.value = next
        }
    }

    /** A stale tap after refresh, dismissal or a switch must not open the row on another connection. */
    fun select(room: Room, onOpen: (Room) -> Unit) {
        val list = shown.value ?: return
        if (list.loading || list.result?.rooms?.any { it === room } != true) return
        if (socket !== connection.state.value || room.route?.gateway != source?.gateway) return disconnected()
        dismiss()
        onOpen(room)
    }
}
