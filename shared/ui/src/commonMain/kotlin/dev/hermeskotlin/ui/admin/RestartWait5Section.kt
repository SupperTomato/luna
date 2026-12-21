package dev.hermeskotlin.ui.admin

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.X
import com.composables.icons.lucide.Zap
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.RestartWait5State
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** Whether [state] is a wait or a restart still under way (for any gateway). */
internal val RestartWait5State.underWay: Boolean
    get() = this is RestartWait5State.Checking || this is RestartWait5State.Waiting || this is RestartWait5State.Restarting

/** Minutes left before a wait gives up, rounded up; 0 once it is due. */
internal fun restartWait5MinutesLeft(deadlineAt: Long, now: Long): Int =
    ((deadlineAt - now).coerceAtLeast(0) + 59_999).div(60_000).toInt()

/**
 * Maintenance's restart buttons: Restart waits for live chats to finish (the default), Restart now cuts them off
 * after today's warning. Without the waiter, the one Restart button as before.
 */
@Composable
internal fun RestartWait5Buttons(
    state: RestartWait5State?,
    gateway: GatewayUrl,
    running: Boolean,
    busy: String?,
    confirm: AdminConfirmState,
    waits: Boolean,
    onRestart: () -> Unit,
    onRestartNow: () -> Unit,
) {
    val restart = stringResource(Res.string.gwadmin_restart)
    val now = stringResource(Res.string.rw5_restart_now)
    val nowAsk = AdminAsk(now, stringResource(Res.string.gwadmin_restart_detail), now, destructive = true, run = onRestartNow)
    if (!waits) {
        val ask = AdminAsk(restart, stringResource(Res.string.gwadmin_restart_detail), restart, destructive = true, run = onRestartNow)
        Button(restart, onClick = { confirm.ask(ask) }, size = ButtonSize.Small, variant = ButtonVariant.Secondary, leadingIcon = Lucide.RotateCcw, enabled = !running && busy == null, loading = busy == "restart")
        return
    }
    val underWay = state?.underWay == true
    val mine = (state as? RestartWait5State.ForGateway)?.gateway == gateway
    val ask = AdminAsk(restart, stringResource(Res.string.rw5_restart_detail), restart, run = onRestart)
    Button(
        restart,
        onClick = { confirm.ask(ask) },
        size = ButtonSize.Small,
        variant = ButtonVariant.Secondary,
        leadingIcon = Lucide.RotateCcw,
        enabled = !running && busy == null && !underWay,
        loading = mine && state is RestartWait5State.Restarting,
    )
    // While this gateway's restart waits, Restart now sits with the wait's own row instead.
    if (!(mine && underWay)) {
        Button(now, onClick = { confirm.ask(nowAsk) }, size = ButtonSize.Small, variant = ButtonVariant.Ghost, leadingIcon = Lucide.Zap, enabled = !running && busy == null, loading = busy == "restart")
    }
}

/** The wait for [gateway]'s restart while it runs: how many chats are live and how long it goes on, Cancel and Restart now. */
@Composable
internal fun RestartWait5Status(
    state: RestartWait5State?,
    gateway: GatewayUrl,
    confirm: AdminConfirmState,
    onCancel: () -> Unit,
    onRestartNow: () -> Unit,
) {
    val shown = state as? RestartWait5State.ForGateway ?: return
    if (shown.gateway != gateway || !shown.underWay) return
    val title = stringResource(Res.string.rw5_waiting_title)
    when (shown) {
        is RestartWait5State.Checking -> AdminValueRow(title, stringResource(Res.string.rw5_checking))
        is RestartWait5State.Restarting -> AdminValueRow(title, stringResource(Res.string.rw5_restarting))
        is RestartWait5State.Waiting -> {
            // The minutes left tick on between reads that bring the same count.
            var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
            LaunchedEffect(shown.deadlineAt) {
                while (true) {
                    now = Clock.System.now().toEpochMilliseconds()
                    delay(15_000)
                }
            }
            AdminValueRow(
                title,
                stringResource(Res.string.rw5_waiting_value, shown.live, restartWait5MinutesLeft(shown.deadlineAt, now)),
                valueColor = Theme[colors][warning],
            )
        }
        else -> return
    }
    AdminButtons {
        Button(stringResource(Res.string.common_cancel), onClick = onCancel, size = ButtonSize.Small, variant = ButtonVariant.Ghost, leadingIcon = Lucide.X, enabled = shown !is RestartWait5State.Restarting)
        val now = stringResource(Res.string.rw5_restart_now)
        val ask = AdminAsk(now, stringResource(Res.string.gwadmin_restart_detail), now, destructive = true, run = onRestartNow)
        Button(now, onClick = { confirm.ask(ask) }, size = ButtonSize.Small, variant = ButtonVariant.Danger, leadingIcon = Lucide.Zap, enabled = shown !is RestartWait5State.Restarting)
    }
    AdminHint(stringResource(Res.string.rw5_waiting_hint))
    androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(8.dp))
    Divider()
}

/** A drawing of the wait's row alone, for the snapshots: [live] chats, [minutesLeft] to go. */
@Composable
internal fun RestartWait5Preview(live: Int, minutesLeft: Int) {
    val gateway = GatewayUrl.parse("https://hermes.fixture.example")
    val now = Clock.System.now().toEpochMilliseconds()
    val state = RestartWait5State.Waiting(gateway, null, live, now, now + minutesLeft * 60_000L - 1)
    val confirm = rememberAdminConfirm()
    RestartWait5Status(state, gateway, confirm, onCancel = {}, onRestartNow = {})
    AdminButtons {
        RestartWait5Buttons(state, gateway, running = false, busy = null, confirm = confirm, waits = true, onRestart = {}, onRestartNow = {})
    }
}
