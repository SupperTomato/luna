package dev.hermeskotlin.ui.reach

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.GatewayFailure
import dev.hermeskotlin.core.reach.ReachGatewaySettings
import dev.hermeskotlin.core.reach.ReachStore
import dev.hermeskotlin.core.reach.ReachTailscale
import dev.hermeskotlin.core.reach.ReachTailscaleStep
import dev.hermeskotlin.core.reach.ReachWake
import dev.hermeskotlin.core.reach.ReachWakeLog
import dev.hermeskotlin.core.reach.ReachWakeResult
import dev.hermeskotlin.core.reach.reachIsTailnet
import dev.hermeskotlin.core.reach.reachTailscaleStep
import dev.hermeskotlin.core.reach.retryUntilConnected
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskCompact
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.bedside.bedsideTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.transport.Transports4TailnetHint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** What the help card offers for a link that's down, worked out from the failure and what the phone sees. */
enum class ReachHelpKind { AllowLocalNetwork, CertificateChanged, CertificateUntrusted, Tailscale, Wake }

/**
 * Which help applies to [state] for a gateway on the tailnet or not ([tailnet]), that can be woken or not
 * ([canWake]), on a platform that can drive Tailscale or not ([tailscaleAvailable]). The link has to have failed
 * more than once for Tailscale and waking to come up: one miss is often a blip.
 */
fun reachHelpFor(state: ConnectionState, tailnet: Boolean, canWake: Boolean, tailscaleAvailable: Boolean): List<ReachHelpKind> {
    val (failure, attempt) = when (state) {
        is ConnectionState.Reconnecting -> state.failure to state.attempt
        is ConnectionState.Failed -> state.failure to Int.MAX_VALUE
        else -> return emptyList()
    }
    return when (failure) {
        GatewayFailure.LocalNetworkBlocked -> listOf(ReachHelpKind.AllowLocalNetwork)
        GatewayFailure.CertificateChanged -> listOf(ReachHelpKind.CertificateChanged)
        GatewayFailure.Tls(GatewayFailure.Tls.Kind.Untrusted) -> listOf(ReachHelpKind.CertificateUntrusted)
        else -> {
            val down = failure is GatewayFailure.Unreachable && failure.kind != GatewayFailure.Unreachable.Kind.Offline ||
                failure == GatewayFailure.NoResponse
            if (!down || attempt < 2) emptyList()
            else listOfNotNull(
                ReachHelpKind.Tailscale.takeIf { tailnet && tailscaleAvailable },
                ReachHelpKind.Wake.takeIf { canWake },
            )
        }
    }
}

/** The app's objects the help needs, or nulls without Koin (previews, tests). */
internal class ReachDeps(
    val connection: GatewayConnection?,
    val gateways: GatewayRepository?,
    val store: ReachStore?,
    val tailscale: ReachTailscale,
    val wake: ReachWake?,
)

@Composable
internal fun rememberReachDeps(): ReachDeps = remember {
    val koin = runCatching { KoinPlatform.getKoinOrNull() }.getOrNull()
    ReachDeps(
        connection = koin?.getOrNull(),
        gateways = koin?.getOrNull(),
        store = koin?.getOrNull(),
        tailscale = koin?.getOrNull<ReachTailscale>() ?: ReachTailscale.None,
        wake = koin?.getOrNull(),
    )
}

/**
 * Under a failed or failing link (the chat's banner, Settings' gateway card): what this failure needs, in a sentence, and
 * the key that does it; where two things may help, one after the other. The way to look closer ([troubleshoot]) is a word
 * beside the last. Nothing when there's nothing more to do than wait.
 */
@Composable
fun ReachHelpCard(state: ConnectionState, modifier: Modifier = Modifier, troubleshoot: Boolean = true) {
    val deps = rememberReachDeps()
    // Above the ways out below: what a tap set going (retrying until the computer is up) goes on once the failure changes.
    val scope = rememberCoroutineScope()
    val gateways = deps.gateways ?: return
    val list by gateways.list.collectAsState()
    val saved = list.current ?: return
    val all by (deps.store?.all ?: return).collectAsState()
    val reach = all?.get(saved.url) ?: ReachGatewaySettings()
    val tailnet = reachIsTailnet(saved.gatewayUrl) || saved.localGatewayUrl?.let(::reachIsTailnet) == true
    val help = reachHelpFor(state, tailnet, reach.canWake, deps.tailscale.available)
    if (help.isEmpty()) return
    val repair = { ReachPages.show(ReachPage.Repair(saved.url)) }
    Surface(modifier.fillMaxWidth()) {
        AskCompact {
            Column(
                Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = 14.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                help.forEachIndexed { i, kind ->
                    val variant = if (i == 0) ButtonVariant.Primary else ButtonVariant.Secondary
                    val closer: (@Composable () -> Unit)? =
                        if (troubleshoot && i == help.lastIndex) ({ AskWord(stringResource(Res.string.reach_troubleshoot), onClick = repair) }) else null
                    when (kind) {
                        ReachHelpKind.AllowLocalNetwork -> HelpStep(stringResource(Res.string.reach_help_lnp, saved.gatewayUrl.host), closer) {
                            AskKey(
                                stringResource(Res.string.reach_allow_local_network),
                                onClick = { scope.launch { reachAllowAndRetry(saved.gatewayUrl.host) } },
                                variant = variant,
                            )
                        }
                        ReachHelpKind.CertificateChanged -> HelpStep(stringResource(Res.string.reach_help_cert_changed, saved.gatewayUrl.host), closer) {
                            AskKey(stringResource(Res.string.reach_review_certificate), onClick = repair, variant = variant)
                        }
                        ReachHelpKind.CertificateUntrusted -> HelpStep(stringResource(Res.string.reach_help_cert_untrusted, saved.gatewayUrl.host), closer) {
                            AskKey(stringResource(Res.string.reach_review_certificate), onClick = repair, variant = variant)
                        }
                        ReachHelpKind.Tailscale -> ReachTailscaleHelp(deps, scope, variant, closer)
                        ReachHelpKind.Wake -> ReachWakeHelp(deps, saved, reach, scope, variant, closer)
                    }
                }
            }
        }
    }
}

/** One thing that may help: what is wrong ([line]), the [key] that sees to it where the app can, and the other ways ([words]). */
@Composable
private fun HelpStep(line: String, words: (@Composable () -> Unit)?, key: (@Composable () -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(if (key != null) 10.dp else 2.dp)) {
        Text(line, style = Theme[typography][bodySmall], color = Theme[colors][text])
        if (key != null) AskAnswers(words = { words?.invoke() }, key = key) else if (words != null) ReachWords(words)
    }
}

/** Tailscale's steps from what the phone sees: install it, turn it on (one tap), or check the tailnet. */
@Composable
private fun ReachTailscaleHelp(deps: ReachDeps, scope: CoroutineScope, variant: ButtonVariant, closer: (@Composable () -> Unit)?) {
    val tailscale = deps.tailscale
    // Looked at again every few seconds: the user may be switching it on in the other app right now.
    val step by produceState(reachTailscaleStep(tailscale.installed(), tailscale.vpnUp(), false)) {
        while (true) {
            delay(3_000)
            value = reachTailscaleStep(tailscale.installed(), tailscale.vpnUp(), false)
        }
    }
    val open = { tailscale.open(); Unit }
    when (step) {
        ReachTailscaleStep.Install -> HelpStep(stringResource(Res.string.reach_ts_install), closer, key = null)
        ReachTailscaleStep.TurnOn -> HelpStep(
            stringResource(Res.string.reach_ts_turn_on),
            words = {
                AskWord(stringResource(Res.string.reach_ts_open), onClick = open)
                closer?.invoke()
            },
        ) {
            AskKey(
                stringResource(Res.string.reach_ts_connect),
                onClick = { if (tailscale.connect(fromTap = true)) deps.connection?.let { scope.launch { retryUntilConnected(it) } } },
                variant = variant,
            )
        }
        ReachTailscaleStep.SameTailnet, ReachTailscaleStep.Ready -> HelpStep(stringResource(Res.string.reach_ts_same_tailnet), closer) {
            AskKey(stringResource(Res.string.reach_ts_open), onClick = open, variant = variant)
        }
    }
    // Or Luna's own tailnet node, when this build has one and it's off (transport/Transports4Pages.kt).
    Transports4TailnetHint()
}

/** "The computer doesn't answer", with Wake, and when the last wake-up went. */
@Composable
private fun ReachWakeHelp(
    deps: ReachDeps,
    saved: SavedGateway,
    reach: ReachGatewaySettings,
    scope: CoroutineScope,
    variant: ButtonVariant,
    closer: (@Composable () -> Unit)?,
) {
    val log by ReachWakeLog.last.collectAsState()
    HelpStep(log[saved.url]?.let { reachWakeSaid(it) } ?: stringResource(Res.string.reach_wake_line), closer) {
        AskKey(stringResource(Res.string.reach_wake_now), onClick = { scope.launch { reachWakeNow(deps, saved, reach) } }, variant = variant)
    }
}

/** What came of the [last] wake-up. */
@Composable
internal fun reachWakeSaid(last: ReachWakeLog.Entry): String = when (last.result) {
    ReachWakeResult.Sent -> stringResource(Res.string.reach_wake_sent_at, bedsideTime(last.atMillis).clock)
    ReachWakeResult.LocalNetworkBlocked -> stringResource(Res.string.reach_wake_needs_lnp)
    ReachWakeResult.NoMac, ReachWakeResult.Failed -> stringResource(Res.string.reach_wake_failed)
}

/** Wakes [saved]'s PC on the user's tap, asking for the local network first when the packet needs it. */
internal suspend fun reachWakeNow(deps: ReachDeps, saved: SavedGateway, reach: ReachGatewaySettings) {
    val wake = deps.wake ?: return
    if (reach.wakeHelperUrl.isNullOrBlank()) ReachLocalNetworkPrompt.ensure(null)
    val result = wake.wake(reach)
    ReachWakeLog.record(saved.url, result)
    if (result == ReachWakeResult.Sent) deps.connection?.let { retryUntilConnected(it, seconds = 120) }
}
