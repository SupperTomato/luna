package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.X
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.CodeSkew5
import dev.hermeskotlin.core.admin.GatewayRestartWait5
import dev.hermeskotlin.core.admin.RestartWait5State
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Said in place of an error when the gateway still runs Hermes's code from before an update ([CodeSkew5]): what it
 * means, a check again every 20 seconds while it shows ([onRecheck]), Check now, and Restart when chats finish (the
 * restart that waits, RestartWait5.kt) for the connected gateway. One line where a picker shows its load error.
 */
@Composable
internal fun CodeSkew5Notice(onRecheck: () -> Unit, modifier: Modifier = Modifier) {
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val wait = remember(koin) { runCatching { koin?.getOrNull<GatewayRestartWait5>() }.getOrNull() }
    val connection = remember(koin) { runCatching { koin?.getOrNull<GatewayConnection>() }.getOrNull() }
    val gateway = (connection?.state?.collectAsState()?.value as? ConnectionState.Connected)?.gateway
    val waitState = wait?.state?.collectAsState()?.value
    CodeSkew5View(
        waitState = waitState,
        gateway = gateway,
        canRestart = wait != null && gateway != null,
        onRecheck = onRecheck,
        onRestart = { gateway?.let { wait?.restartWhenIdle(it, null) } },
        onCancel = { gateway?.let { wait?.cancel(it) } },
        modifier = modifier,
    )
}

/** The notice drawn from plain data (also for the snapshots). */
@Composable
internal fun CodeSkew5View(
    waitState: RestartWait5State?,
    gateway: GatewayUrl?,
    canRestart: Boolean,
    onRecheck: () -> Unit,
    onRestart: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    recheckMs: Long = CodeSkew5.RECHECK_MS,
) {
    val recheck by rememberUpdatedState(onRecheck)
    // Asks again while it shows; leaving it (a model list arrived, the sheet closed) stops the checks.
    LaunchedEffect(recheckMs) {
        while (true) {
            delay(recheckMs)
            recheck()
        }
    }
    val confirm = rememberAdminConfirm()
    val mine = (waitState as? RestartWait5State.ForGateway)?.takeIf { it.gateway == gateway }
    Column(
        modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TintedIcon(Lucide.RotateCcw, Theme[colors][warning], size = TintedIconSize.Medium)
        Text(stringResource(Res.string.cs5_title), style = Theme[typography][label], color = Theme[colors][text], textAlign = TextAlign.Center)
        Text(stringResource(Res.string.cs5_body), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], textAlign = TextAlign.Center)
        val status = when (mine) {
            is RestartWait5State.Checking -> stringResource(Res.string.rw5_checking)
            is RestartWait5State.Waiting -> stringResource(Res.string.cs5_waiting, mine.live)
            is RestartWait5State.Restarting, is RestartWait5State.Started -> stringResource(Res.string.cs5_restarting)
            is RestartWait5State.GaveUp -> stringResource(Res.string.rw5_gave_up, mine.live)
            is RestartWait5State.Failed -> stringResource(Res.string.rw5_failed, mine.message)
            else -> null
        }
        status?.let { Text(it, style = Theme[typography][body], color = Theme[colors][warning], textAlign = TextAlign.Center) }
        val underWay = mine?.underWay == true
        LunaHermesActions(alignment = Alignment.CenterHorizontally) {
            if (canRestart && underWay && mine !is RestartWait5State.Restarting) {
                Button(stringResource(Res.string.common_cancel), onClick = onCancel, size = ButtonSize.Small, variant = ButtonVariant.Ghost, leadingIcon = Lucide.X)
            } else if (canRestart && mine !is RestartWait5State.Started && mine !is RestartWait5State.Restarting) {
                val restart = stringResource(Res.string.cs5_restart)
                val ask = AdminAsk(restart, stringResource(Res.string.rw5_restart_detail), restart, run = onRestart)
                Button(restart, onClick = { confirm.ask(ask) }, size = ButtonSize.Small, leadingIcon = Lucide.RotateCcw)
            }
            Button(stringResource(Res.string.cs5_check_now), onClick = onRecheck, size = ButtonSize.Small, variant = ButtonVariant.Secondary, leadingIcon = Lucide.RefreshCw)
        }
    }
    AdminConfirmDialog(confirm)
}
