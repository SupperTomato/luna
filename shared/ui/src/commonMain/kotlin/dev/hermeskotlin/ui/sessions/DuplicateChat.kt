package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.StoredBranchAttempt
import dev.hermeskotlin.core.sessions.canBranchStored
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.home.worldSeed
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal data class DuplicateChatState(val child: SessionSummary? = null, val failure: Said? = null) {
    val busy get() = child == null && failure == null
}

/** One explicit copy at a time, kept across rotation but never carried into another list. Only Open navigates. */
internal class DuplicateChatController(
    private val scope: CoroutineScope,
    private val binding: StateFlow<ListBinding?>,
    private val connection: StateFlow<ConnectionState>,
    private val branch: suspend (ConnectionState.Connected, String?, SessionSummary, StoredBranchAttempt) -> SessionSummary?,
    private val refresh: () -> Unit,
) {
    private val _state = MutableStateFlow<DuplicateChatState?>(null)
    val state = _state.asStateFlow()
    private var job: Job? = null
    // Dismissing an unconfirmed result stops the wait, not the operation. Only another tap can replay it.
    private val attempts = mutableMapOf<String, StoredBranchAttempt>()

    fun duplicate(list: ListBinding, parent: SessionSummary) {
        if (_state.value != null || binding.value != list || !parent.canBranchStored) return
        // Compare the signed-in gateway, not its alternate LAN address. Never wait for some later socket to send.
        val socket = connection.value as? ConnectionState.Connected
        if (socket == null || socket.gateway != list.gateway.gatewayUrl) {
            _state.value = DuplicateChatState(failure = said(Res.string.sessions_not_connected))
            return
        }
        val attempt = attempts[parent.id]?.takeIf { it.matches(socket, list.profile, parent) }
            ?: StoredBranchAttempt(socket, list.profile, parent).also { attempts[parent.id] = it }
        val pending = DuplicateChatState()
        _state.value = pending
        job = scope.launch {
            if (binding.value != list) return@launch
            var refused = false
            val result = try {
                val child = if (connection.value === socket) branch(socket, list.profile, parent, attempt) else null
                if (child == null || connection.value !== socket) uncertain() else DuplicateChatState(child = child)
            } catch (e: RpcException) {
                refused = true
                DuplicateChatState(failure = when {
                    e.code == -32601 -> said(Res.string.branch85_unsupported)
                    e.reason == "session_busy" -> said(Res.string.branch85_busy)
                    e.reason == "revision_conflict" || e.reason == "stale_generation" -> said(Res.string.branch85_changed)
                    else -> said(Res.string.branch85_failed, detail = e.message)
                })
            } catch (_: Exception) {
                ensureActive()
                uncertain()
            }
            if (_state.value !== pending || binding.value != list) return@launch
            if (result.child != null || refused) attempts.remove(parent.id)
            _state.value = result
            if (result.child != null) refresh()
        }
    }

    fun open(list: ListBinding): SessionSummary? {
        if (binding.value != list) return null
        val child = _state.value?.child ?: return null
        if ((connection.value as? ConnectionState.Connected)?.gateway != list.gateway.gatewayUrl) {
            _state.value = DuplicateChatState(failure = said(Res.string.sessions_not_connected))
            return null
        }
        closeDialog()
        return child
    }

    private fun uncertain() = DuplicateChatState(failure = said(Res.string.branch85_uncertain))

    fun dismiss() {
        // Cancelling the wait cannot undo a copy already sent to the gateway.
        if (_state.value?.busy == true) {
            job?.cancel()
            _state.value = uncertain()
        } else closeDialog()
    }

    fun reset() {
        closeDialog()
        attempts.clear()
    }

    private fun closeDialog() {
        job?.cancel()
        job = null
        _state.value = null
    }
}

@Composable
internal fun DuplicateChatResult(controller: DuplicateChatController, list: ListBinding, onOpen: (SessionSummary) -> Unit) {
    val state = controller.state.collectAsStateWithLifecycle().value ?: return
    DuplicateChatDialog(state, controller::dismiss) { controller.open(list)?.let(onOpen) }
}

/**
 * A copy on its way, made, or refused. The copy stands there by its world and its name, whose room is kept while it is being
 * made; what was copied and what wasn't is said under it.
 */
@Composable
internal fun DuplicateChatDialog(state: DuplicateChatState, onDismiss: () -> Unit, onOpen: () -> Unit) {
    val child = state.child
    val title = when {
        state.busy -> Res.string.branch85_copying
        child != null -> Res.string.branch85_copied
        else -> Res.string.branch85_duplicate
    }
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(title),
        actions = {
            val close = if (state.busy) Res.string.common_cancel else Res.string.sessions_done
            Button(stringResource(close), onClick = onDismiss, variant = ButtonVariant.Ghost)
            if (child != null) Button(stringResource(Res.string.sessions_open), onClick = onOpen)
        },
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (state.failure == null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (child != null) {
                        World(child.worldSeed, size = COPY_WORLD)
                        Text(child.displayTitle, style = Theme[typography][section], color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
                    } else {
                        Skeleton(Modifier.size(COPY_WORLD), CircleShape)
                        Skeleton(Modifier.fillMaxWidth(0.6f).height(16.dp), CircleShape)
                    }
                }
            }
            if (!state.busy) {
                Text(
                    state.failure?.text() ?: stringResource(Res.string.branch85_detail),
                    style = Theme[typography][bodySmall], color = Theme[colors][textSecondary],
                )
            }
        }
    }
}

private val COPY_WORLD = 44.dp
