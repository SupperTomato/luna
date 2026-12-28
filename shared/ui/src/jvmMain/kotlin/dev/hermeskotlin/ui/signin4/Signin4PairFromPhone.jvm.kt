package dev.hermeskotlin.ui.signin4

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.signin4.Signin4PairCredentials
import dev.hermeskotlin.core.signin4.Signin4PairReceiver
import dev.hermeskotlin.core.signin4.Signin4PairState
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.DecisionButtons
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MonitorSmartphone
import dev.hermeskotlin.ui.connect.ConnectQrCode
import dev.hermeskotlin.ui.connect.EntryNews
import dev.hermeskotlin.ui.connect.LunaOnbTint
import dev.hermeskotlin.ui.connect.LunaOnboardingRow
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Desktop: "Sign in from your phone", the last row of the other ways to connect, and the pairing dialog it opens. */
@Composable
internal actual fun Signin4PairFromPhone(onPaired: (SavedGateway) -> Unit) {
    val credentials = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Signin4PairCredentials>() }.getOrNull() } ?: return
    var open by remember { mutableStateOf(false) }
    LunaOnboardingRow(
        Glyphs.MonitorSmartphone,
        LunaOnbTint.connect,
        stringResource(Res.string.port4_signin4_from_phone),
        stringResource(Res.string.moon_entry_from_phone_detail),
        onClick = { open = true },
    )
    if (!open) return
    val scope = rememberCoroutineScope()
    // A fresh key, session and listener each time it opens; closed with the dialog.
    var attempt by remember { mutableStateOf(0) }
    val receiver = remember(attempt) { runCatching { Signin4PairReceiver(scope, name = signin4ComputerName()) }.getOrNull() }
    DisposableEffect(receiver) { onDispose { receiver?.close() } }
    val state by (receiver?.state ?: remember { MutableStateFlow<Signin4PairState>(Signin4PairState.Failed) }).collectAsState()
    var applying by remember(attempt) { mutableStateOf(false) }
    LaunchedEffect(state) {
        val done = state as? Signin4PairState.Done ?: return@LaunchedEffect
        if (applying) return@LaunchedEffect
        applying = true
        val gateway = runCatching { credentials.apply(done.signIn) }.getOrNull()
        open = false
        if (gateway != null) onPaired(gateway)
    }
    val close = { open = false }
    Dialog(
        visible = true,
        onDismissRequest = close,
        title = signin4DesktopTitle(state),
        actions = {
            Signin4PairDesktopActions(
                state,
                onMatch = { receiver?.confirm(true) },
                onMismatch = { receiver?.confirm(false) },
                onAgain = { attempt++ },
                onClose = close,
            )
        },
    ) {
        Signin4PairDesktopContent(state, receiver?.offer?.toUri(), Modifier.weight(1f, fill = false))
    }
}

/** The computer's name for the phone to show: the host name, when there is one. */
private fun signin4ComputerName(): String? = (
    System.getenv("HOSTNAME")?.takeIf { it.isNotBlank() }
        ?: runCatching { java.io.File("/etc/hostname").readText() }.getOrNull()
        ?: System.getenv("COMPUTERNAME")
    )?.trim()?.substringBefore('.')?.take(40)?.takeIf { it.isNotBlank() && it != "localhost" }

/** What the desktop's window is headed: what it's for, and once there's a code, the question to answer about it. */
@Composable
internal fun signin4DesktopTitle(state: Signin4PairState): String =
    stringResource(if (state is Signin4PairState.Compare) Res.string.port4_signin4_desk_compare else Res.string.port4_signin4_from_phone)

/** The desktop's pairing window for [state], pure for snapshots: the QR code to scan, then the code to compare. */
@Composable
internal fun Signin4PairDesktopContent(state: Signin4PairState, offerUri: String?, modifier: Modifier = Modifier) {
    Signin4Column(modifier) {
        when (state) {
            Signin4PairState.Waiting -> {
                Signin4Text(stringResource(Res.string.port4_signin4_desk_scan))
                if (offerUri != null) {
                    ConnectQrCode(
                        offerUri,
                        stringResource(Res.string.port4_signin4_desk_qr),
                        Modifier.align(Alignment.CenterHorizontally).widthIn(max = 240.dp).fillMaxWidth(),
                    )
                }
                Signin4Text(stringResource(Res.string.port4_signin4_desk_network), quiet = true)
            }
            is Signin4PairState.Compare -> {
                Signin4Code(state.code)
                if (state.confirmed) {
                    Signin4Waiting(stringResource(Res.string.port4_signin4_desk_waiting_phone))
                } else {
                    Signin4Text(stringResource(Res.string.port4_signin4_desk_compare_detail))
                }
            }
            is Signin4PairState.Done -> Signin4Waiting(stringResource(Res.string.port4_signin4_desk_signing_in))
            Signin4PairState.Cancelled -> EntryNews(stringResource(Res.string.port4_signin4_desk_cancelled), modifier = Modifier, lit = 0f, tone = PhaseTone.Quiet, live = true)
            Signin4PairState.Failed -> EntryNews(stringResource(Res.string.port4_signin4_desk_failed), modifier = Modifier, tone = PhaseTone.NeedsYou, live = true)
        }
    }
}

@Composable
internal fun RowScope.Signin4PairDesktopActions(
    state: Signin4PairState,
    onMatch: () -> Unit,
    onMismatch: () -> Unit,
    onAgain: () -> Unit,
    onClose: () -> Unit,
) {
    when (state) {
        // The phone's two answers, the same way round and the same weight.
        is Signin4PairState.Compare -> DecisionButtons(
            safe = stringResource(Res.string.port4_signin4_pair_mismatch),
            onSafe = onMismatch,
            confirm = stringResource(Res.string.port4_signin4_desk_match),
            onConfirm = onMatch,
            modifier = Modifier.weight(1f),
            confirmEnabled = !state.confirmed,
        )
        Signin4PairState.Cancelled, Signin4PairState.Failed -> {
            Button(text = stringResource(Res.string.port2_common_close), onClick = onClose, variant = ButtonVariant.Ghost)
            Button(text = stringResource(Res.string.port4_signin4_pair_again), onClick = onAgain)
        }
        else -> Button(text = stringResource(Res.string.common_cancel), onClick = onClose, variant = ButtonVariant.Ghost)
    }
}
