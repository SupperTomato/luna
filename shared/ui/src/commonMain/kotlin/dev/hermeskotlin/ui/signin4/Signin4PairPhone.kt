package dev.hermeskotlin.ui.signin4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.signin4.Signin4PairCredentials
import dev.hermeskotlin.core.signin4.Signin4PairOffer
import dev.hermeskotlin.core.signin4.Signin4PairOutcome
import dev.hermeskotlin.core.signin4.Signin4PairSender
import dev.hermeskotlin.core.signin4.Signin4PairShare
import dev.hermeskotlin.core.signin4.Signin4PairStarted
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.DecisionButtons
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MonitorSmartphone
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.connect.ConnectQrScanners
import dev.hermeskotlin.ui.connect.EntryNews
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.NavRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Where the phone's part of pairing a computer stands. */
internal sealed interface Signin4PhoneStep {
    data object Start : Signin4PhoneStep
    data object Reaching : Signin4PhoneStep
    data class Compare(val code: String, val computer: String?, val share: Signin4PairShare, val sending: Boolean = false) : Signin4PhoneStep
    data class Sent(val share: Signin4PairShare) : Signin4PhoneStep
    data class Failed(val problem: Problem) : Signin4PhoneStep {
        enum class Problem { NotAPairingCode, Unreachable, Refused }
    }
}

/**
 * The phone's side of pairing a computer for [gateway]: scan the computer's code, reach it with a one-time key, show
 * the code both screens must agree on, and only on the user's Send hand over the sealed sign-in.
 */
internal class Signin4PairPhone(
    private val gateway: SavedGateway,
    private val sender: Signin4PairSender,
    private val credentials: Signin4PairCredentials,
    private val scope: CoroutineScope,
) {
    var step by mutableStateOf<Signin4PhoneStep>(Signin4PhoneStep.Start)
        private set
    private var started: Signin4PairStarted? = null
    private var job: Job? = null

    /** What a scan gave: a computer's pairing code, or anything else (said so). */
    fun scanned(text: String?) {
        if (text == null) return
        val offer = Signin4PairOffer.parse(text) ?: run {
            step = Signin4PhoneStep.Failed(Signin4PhoneStep.Failed.Problem.NotAPairingCode)
            return
        }
        step = Signin4PhoneStep.Reaching
        job?.cancel()
        job = scope.launch {
            val hello = sender.hello(offer)
            if (hello == null) {
                step = Signin4PhoneStep.Failed(Signin4PhoneStep.Failed.Problem.Unreachable)
                return@launch
            }
            started = hello
            step = Signin4PhoneStep.Compare(hello.code, offer.name, credentials.share(gateway))
        }
    }

    /** The user saw the same code on both screens: only now does anything of theirs leave the phone. */
    fun send() {
        val current = step as? Signin4PhoneStep.Compare ?: return
        val hello = started ?: return
        step = current.copy(sending = true)
        job = scope.launch {
            step = when (sender.send(hello, credentials.collect(gateway))) {
                Signin4PairOutcome.Sent -> Signin4PhoneStep.Sent(current.share)
                Signin4PairOutcome.Unreachable -> Signin4PhoneStep.Failed(Signin4PhoneStep.Failed.Problem.Unreachable)
                is Signin4PairOutcome.Refused -> Signin4PhoneStep.Failed(Signin4PhoneStep.Failed.Problem.Refused)
            }
        }
    }

    fun restart() {
        job?.cancel()
        started = null
        step = Signin4PhoneStep.Start
    }
}

/** Settings › Account on the phone: Sign in a computer, which opens the pairing (none on the desktop or without Koin). */
@Composable
internal fun Signin4PairComputerRow(gateway: SavedGateway?) {
    if (gateway == null || isDesktop) return
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() } ?: return
    val sender = remember { koin.getOrNull<Signin4PairSender>() } ?: return
    val credentials = remember { koin.getOrNull<Signin4PairCredentials>() } ?: return
    var open by remember { mutableStateOf(false) }
    Divider()
    NavRow(
        title = stringResource(Res.string.port4_signin4_pair_row),
        detail = stringResource(Res.string.port4_signin4_pair_row_detail),
        icon = Glyphs.MonitorSmartphone,
        onClick = { open = true },
    )
    if (!open) return
    val scope = rememberCoroutineScope()
    val pairing = remember(gateway.url) { Signin4PairPhone(gateway, sender, credentials, scope) }
    val scanner = ConnectQrScanners.scanner
    val close = {
        pairing.restart()
        open = false
    }
    Dialog(
        visible = true,
        onDismissRequest = close,
        title = signin4PhoneTitle(pairing.step),
        actions = {
            Signin4PairPhoneActions(
                pairing.step,
                canScan = scanner != null,
                onScan = { scope.launch { pairing.scanned(scanner?.invoke()) } },
                onSend = pairing::send,
                onRestart = pairing::restart,
                onClose = close,
            )
        },
    ) {
        Signin4PairPhoneContent(pairing.step, gateway.label, canScan = scanner != null, Modifier.weight(1f, fill = false))
    }
}

/** What the phone's window is headed: what it's for, and once there's a code, the question to answer about it. */
@Composable
internal fun signin4PhoneTitle(step: Signin4PhoneStep): String = when {
    step !is Signin4PhoneStep.Compare -> stringResource(Res.string.port4_signin4_pair_row)
    step.computer != null -> stringResource(Res.string.port4_signin4_pair_compare_named, step.computer)
    else -> stringResource(Res.string.port4_signin4_pair_compare)
}

/** The phone's pairing window for [step], pure for snapshots. */
@Composable
internal fun Signin4PairPhoneContent(step: Signin4PhoneStep, gatewayLabel: String, canScan: Boolean, modifier: Modifier = Modifier) {
    Signin4Column(modifier) {
        when (step) {
            Signin4PhoneStep.Start -> {
                Signin4Text(stringResource(Res.string.port4_signin4_pair_phone_start, gatewayLabel))
                Signin4Text(stringResource(Res.string.port4_signin4_pair_phone_nothing_yet), quiet = true)
                if (!canScan) EntryNews(stringResource(Res.string.port4_signin4_pair_no_scanner), modifier = Modifier, lit = 0f, tone = PhaseTone.Quiet)
            }
            Signin4PhoneStep.Reaching -> Signin4Waiting(stringResource(Res.string.port4_signin4_pair_reaching))
            is Signin4PhoneStep.Compare -> {
                Signin4Code(step.code)
                // Whether to go on is decided by this sentence, so it's in full ink over what goes over.
                Signin4Text(stringResource(Res.string.port4_polish5_si_phone_guard), strong = true)
                Signin4Text(stringResource(signin4ShareText(step.share)))
            }
            is Signin4PhoneStep.Sent -> EntryNews(
                stringResource(Res.string.port4_signin4_pair_sent),
                stringResource(if (step.share == Signin4PairShare.AddressOnly) Res.string.port4_signin4_pair_sent_address else Res.string.port4_signin4_pair_sent_detail),
                modifier = Modifier,
                live = true,
            )
            is Signin4PhoneStep.Failed -> EntryNews(
                stringResource(
                    when (step.problem) {
                        Signin4PhoneStep.Failed.Problem.NotAPairingCode -> Res.string.port4_signin4_pair_not_code
                        Signin4PhoneStep.Failed.Problem.Unreachable -> Res.string.port4_signin4_pair_unreachable
                        Signin4PhoneStep.Failed.Problem.Refused -> Res.string.port4_signin4_pair_refused
                    },
                ),
                modifier = Modifier,
                tone = PhaseTone.NeedsYou,
                live = true,
            )
        }
    }
}

/** What the phone will hand over, said before Send. */
internal fun signin4ShareText(share: Signin4PairShare) = when (share) {
    Signin4PairShare.SessionToken -> Res.string.port4_signin4_pair_share_token
    Signin4PairShare.Session -> Res.string.port4_signin4_pair_share_session
    Signin4PairShare.AddressOnly -> Res.string.port4_signin4_pair_share_address
}

@Composable
internal fun RowScope.Signin4PairPhoneActions(
    step: Signin4PhoneStep,
    canScan: Boolean,
    onScan: () -> Unit,
    onSend: () -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
) {
    when (step) {
        Signin4PhoneStep.Start -> {
            Button(text = stringResource(Res.string.common_cancel), onClick = onClose, variant = ButtonVariant.Ghost)
            if (canScan) Button(text = stringResource(Res.string.port4_signin4_pair_scan), onClick = onScan)
        }
        Signin4PhoneStep.Reaching -> Button(text = stringResource(Res.string.common_cancel), onClick = onRestart, variant = ButtonVariant.Ghost)
        // Both answers weigh the same, full width at the window's foot where the thumb is: the code decides, not the key.
        is Signin4PhoneStep.Compare -> DecisionButtons(
            safe = stringResource(Res.string.port4_signin4_pair_mismatch),
            onSafe = onClose,
            confirm = stringResource(Res.string.port4_signin4_pair_send),
            onConfirm = onSend,
            modifier = Modifier.weight(1f),
            safeEnabled = !step.sending,
            confirming = step.sending,
        )
        is Signin4PhoneStep.Sent -> Button(text = stringResource(Res.string.port2_common_close), onClick = onClose)
        is Signin4PhoneStep.Failed -> {
            Button(text = stringResource(Res.string.port2_common_close), onClick = onClose, variant = ButtonVariant.Ghost)
            Button(text = stringResource(Res.string.port4_signin4_pair_again), onClick = onRestart)
        }
    }
}

/** What a pairing window holds. It scrolls on a short screen (the cover), so the answers under it always stay in view. */
@Composable
internal fun Signin4Column(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Column(
        modifier.fillMaxWidth().fadeWhereMore(scroll).verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/**
 * The six digits both screens show, as large as a page's one number and in figures of one width. Read left to right
 * whichever way the page goes, so that they stand in the same order on both. A screen reader says them one by one.
 */
@Composable
internal fun Signin4Code(digits: String) {
    Text(
        digits,
        style = Theme[typography][display].copy(
            fontSize = 56.sp,
            lineHeight = 58.sp,
            fontFeatureSettings = "tnum, lnum",
            textDirection = TextDirection.Ltr,
        ),
        color = Theme[colors][textColor],
        modifier = Modifier.semantics { contentDescription = digits.replace(" ", "").toList().joinToString(" ") },
    )
}

/** Something the window waits for: a half moon and one sentence. */
@Composable
internal fun Signin4Waiting(message: String) {
    EntryNews(message, modifier = Modifier, lit = 0.5f, tone = PhaseTone.Working, live = true)
}

/** A sentence of a pairing window, as large as a dialog's own words; [strong] in full ink, [quiet] a step smaller and fainter. */
@Composable
internal fun Signin4Text(message: String, strong: Boolean = false, quiet: Boolean = false) {
    Text(
        message,
        style = Theme[typography][if (quiet || LocalDesktopLayout.current) bodySmall else body],
        color = Theme[colors][if (strong) textColor else if (quiet) textTertiary else textSecondary],
    )
}
