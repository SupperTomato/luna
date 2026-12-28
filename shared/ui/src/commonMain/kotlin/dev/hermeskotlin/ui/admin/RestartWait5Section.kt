package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.admin.RestartWait5State
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.Zap
import dev.hermeskotlin.ui.resources.*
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
 * Maintenance's restarts, one row each round what else the gateway can be told ([between]): Restart waits for live chats
 * to finish, with the wait under it while it lasts; Restart now, last and in the danger's words, cuts them off. Without
 * the waiter ([waits] false) there is only the one that cuts them off, and it says so.
 */
@Composable
internal fun RestartWait5Rows(
    state: RestartWait5State?,
    gateway: GatewayUrl,
    running: Boolean,
    busy: String?,
    confirm: AdminConfirmState,
    waits: Boolean,
    onRestart: () -> Unit,
    onRestartNow: () -> Unit,
    onCancel: () -> Unit,
    /** The user is about to restart, one way or the other: what comes of it belongs to the first row. */
    onAsk: () -> Unit = {},
    action: FollowedAction? = null,
    notice: AdminNotice? = null,
    between: @Composable () -> Unit = {},
) {
    val restart = stringResource(Res.string.gwadmin_restart)
    val now = stringResource(Res.string.rw5_restart_now)
    val cuts = stringResource(Res.string.moon_admin_task_restart_now)
    val nowAsk = AdminAsk(now, stringResource(Res.string.gwadmin_restart_detail), now, destructive = true, run = onRestartNow)
    val free = !running && busy == null
    if (!waits) {
        AdminTask(
            Glyphs.RotateCcw, restart, cuts,
            onClick = {
                onAsk()
                confirm.ask(nowAsk.copy(title = restart, confirm = restart))
            },
            enabled = free, loading = busy == "restart", action = action, notice = notice,
        )
        between()
        return
    }
    val underWay = state?.underWay == true
    val mine = (state as? RestartWait5State.ForGateway)?.gateway == gateway
    val ask = AdminAsk(restart, stringResource(Res.string.rw5_restart_detail), restart, run = onRestart)
    AdminTask(
        Glyphs.RotateCcw, restart, stringResource(Res.string.moon_admin_task_restart),
        onClick = {
            onAsk()
            confirm.ask(ask)
        },
        enabled = free && !underWay, loading = mine && state is RestartWait5State.Restarting,
        // What became of the last one is no news once the next is on its way.
        action = action.takeUnless { mine && underWay }, notice = notice.takeUnless { mine && underWay },
    )
    RestartWait5Status(state, gateway, onCancel) {
        onAsk()
        confirm.ask(nowAsk)
    }
    between()
    // While this gateway's restart waits, Restart now stands with the wait instead.
    if (!(mine && underWay)) {
        AdminTask(
            Glyphs.Zap, now, cuts,
            onClick = {
                onAsk()
                confirm.ask(nowAsk)
            },
            enabled = free, loading = busy == "restart", danger = true,
        )
    }
}

/** The wait for [gateway]'s restart while it runs, under its row: how many chats are live and how long it goes on, and the two ways to end it. */
@Composable
private fun RestartWait5Status(state: RestartWait5State?, gateway: GatewayUrl, onCancel: () -> Unit, onRestartNow: () -> Unit) {
    val shown = state as? RestartWait5State.ForGateway ?: return
    if (shown.gateway != gateway || !shown.underWay) return
    val words = when (shown) {
        is RestartWait5State.Checking -> stringResource(Res.string.rw5_checking)
        is RestartWait5State.Restarting -> stringResource(Res.string.rw5_restarting)
        is RestartWait5State.Waiting -> {
            // The minutes left tick on between reads that bring the same count.
            var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
            LaunchedEffect(shown.deadlineAt) {
                while (true) {
                    now = Clock.System.now().toEpochMilliseconds()
                    delay(15_000)
                }
            }
            stringResource(Res.string.moon_admin_wait, shown.live, restartWait5MinutesLeft(shown.deadlineAt, now))
        }
        else -> return
    }
    val free = shown !is RestartWait5State.Restarting
    Column(Modifier.padding(start = AdminIconWords - LunaHermesInset, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AdminOutcome(words, running = true, failed = false, modifier = Modifier.padding(horizontal = LunaHermesInset))
        // What waiting means comes before the keys that end it.
        AdminHint(stringResource(Res.string.rw5_waiting_hint))
        LunaHermesActions(Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, top = 4.dp)) {
            Button(stringResource(Res.string.common_cancel), onClick = onCancel, size = ButtonSize.Small, variant = ButtonVariant.Secondary, enabled = free)
            Button(stringResource(Res.string.rw5_restart_now), onClick = onRestartNow, size = ButtonSize.Small, variant = ButtonVariant.Ghost, leadingIcon = Glyphs.Zap, enabled = free)
        }
    }
}

/** A drawing of the wait alone, for the snapshots: [live] chats, [minutesLeft] to go. */
@Composable
internal fun RestartWait5Preview(live: Int, minutesLeft: Int) {
    val gateway = GatewayUrl.parse("https://hermes.fixture.example")
    val now = Clock.System.now().toEpochMilliseconds()
    val state = RestartWait5State.Waiting(gateway, null, live, now, now + minutesLeft * 60_000L - 1)
    RestartWait5Rows(state, gateway, running = false, busy = null, confirm = rememberAdminConfirm(), waits = true, onRestart = {}, onRestartNow = {}, onCancel = {})
}
