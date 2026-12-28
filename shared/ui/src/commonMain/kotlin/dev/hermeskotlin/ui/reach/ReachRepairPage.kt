package dev.hermeskotlin.ui.reach

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.ConnectionCheck
import dev.hermeskotlin.core.gateway.ConnectionReport
import dev.hermeskotlin.core.gateway.GatewayProbe
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.reach.ReachCertificateInfo
import dev.hermeskotlin.core.reach.ReachCertificates
import dev.hermeskotlin.core.reach.ReachGatewaySettings
import dev.hermeskotlin.core.reach.ReachHomeAddressRepair
import dev.hermeskotlin.core.reach.ReachRepairOutcome
import dev.hermeskotlin.core.reach.ReachRepairStep
import dev.hermeskotlin.core.reach.reachOriginKey
import dev.hermeskotlin.core.reach.reachRepairStep
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskVerdict
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.connect.ConnectionChecklist
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Troubleshoot connection: the connection check for the gateway. Where it fails (the route there, its certificate, a
 * proxy in front of it, the sign-in, the address) is the first thing the page says, with what fixes it right there, and
 * the check's own steps follow. A new home-network address is tested first, saved only if it answers, and put back if the
 * live connection still fails. The gateway's own address, which its chats belong to, isn't edited here.
 */
@Composable
internal fun ReachRepairPage(gatewayAddress: String) {
    val deps = rememberReachDeps()
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val check = remember(koin) { koin?.getOrNull<ConnectionCheck>() }
    val probe = remember(koin) { koin?.getOrNull<GatewayProbe>() }
    val certificates = remember(koin) { koin?.getOrNull<ReachCertificates>() }
    val saved = deps.gateways?.list?.collectAsState()?.value?.find(gatewayAddress)
    val state by (deps.connection?.state ?: remember { MutableStateFlow<ConnectionState>(ConnectionState.Idle) }).collectAsState()
    var round by remember { mutableStateOf(0) }
    var report by remember { mutableStateOf<ConnectionReport?>(null) }
    var running by remember { mutableStateOf(false) }
    val url = remember(gatewayAddress) { GatewayUrl.parseOrNull(gatewayAddress) }
    LaunchedEffect(round, url) {
        if (url == null || check == null) return@LaunchedEffect
        running = true
        report = ConnectionReport(emptyMap())
        report = check.run(url) { report = it }
        running = false
    }
    val step = report?.takeIf { !running }?.let(::reachRepairStep)
    val scope = rememberCoroutineScope()
    val options = { ReachPages.show(ReachPage.Options(gatewayAddress)) }

    ReachPageScaffold(stringResource(Res.string.reach_repair_title), saved?.label ?: gatewayAddress.substringAfter("://")) {
        if (url != null && check != null) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AskVerdict(
                    stringResource(
                        when (step) {
                            null -> Res.string.reach_checking
                            ReachRepairStep.Network -> Res.string.reach_repair_network
                            ReachRepairStep.Certificate -> Res.string.reach_repair_certificate
                            ReachRepairStep.Access -> Res.string.reach_repair_access
                            ReachRepairStep.SignIn -> Res.string.reach_repair_sign_in
                            ReachRepairStep.Address -> Res.string.reach_repair_address
                            ReachRepairStep.Done -> Res.string.reach_repair_done
                        },
                    ),
                    lit = when (step) {
                        null -> 0.5f
                        ReachRepairStep.Done -> 1f
                        else -> null
                    },
                    modifier = Modifier.padding(horizontal = LunaRowInset),
                )
                when (step) {
                    null, ReachRepairStep.Done -> Unit
                    ReachRepairStep.Network -> {
                        StepFix(stringResource(Res.string.reach_repair_network_detail)) {
                            ReachKey(
                                stringResource(Res.string.reach_allow_local_network),
                                onClick = {
                                    scope.launch {
                                        reachAllowAndRetry(url.host)
                                        round++
                                    }
                                },
                            )
                        }
                        // The help card's Tailscale and wake steps, as the live connection sees the outage.
                        ReachHelpCard(state, troubleshoot = false)
                    }
                    ReachRepairStep.Certificate -> {
                        StepFix(stringResource(Res.string.reach_repair_certificate_detail))
                        if (saved != null) RepairCertificate(saved.url, url, deps, certificates, options) { round++ }
                    }
                    ReachRepairStep.Access -> StepFix(stringResource(Res.string.reach_repair_access_detail)) {
                        ReachKey(stringResource(Res.string.reach_options_title), onClick = options)
                        ReachProxySignInButton(gatewayAddress) { round++ }
                    }
                    ReachRepairStep.SignIn -> StepFix(stringResource(Res.string.reach_repair_sign_in_detail))
                    ReachRepairStep.Address -> StepFix(stringResource(Res.string.reach_repair_address_detail))
                }
            }
        }
        ConnectionChecklist(results = report?.results.orEmpty(), running = running, modifier = Modifier.padding(horizontal = LunaRowInset))
        if (saved != null && probe != null) HomeAddressEditor(saved.url, saved.localUrl, deps, probe) { round++ }
        AskAnswers(
            Modifier.padding(horizontal = LunaRowInset),
            words = {
                AskWord(stringResource(Res.string.reach_reconnect_now), onClick = { deps.connection?.retry() })
                AskWord(stringResource(Res.string.reach_options_title), onClick = options)
            },
        ) {
            AskKey(stringResource(Res.string.reach_check_again), onClick = { round++ }, variant = ButtonVariant.Secondary)
        }
    }
}

/** What a failed step means ([detail]) and the [keys] that may put it right. */
@Composable
private fun StepFix(detail: String, keys: (@Composable () -> Unit)? = null) {
    Column(Modifier.padding(horizontal = LunaRowInset), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        if (keys != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) { keys() }
        }
    }
}

@Composable
private fun RepairCertificate(gateway: String, url: GatewayUrl, deps: ReachDeps, certificates: ReachCertificates?, onOptions: () -> Unit, onTrusted: () -> Unit) {
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<ReachCertificateInfo?>(null) }
    var looked by remember { mutableStateOf(false) }
    val all by (deps.store?.all ?: remember { MutableStateFlow(emptyMap<String, ReachGatewaySettings>()) }).collectAsState()
    val origin = remember(url) { reachOriginKey(url.host, url.port) }
    LaunchedEffect(url) {
        info = certificates?.look(url)
        looked = true
    }
    ReachCertificatePane(
        looked = looked,
        info = info,
        previous = all?.get(gateway)?.pins?.get(origin),
        onTrust = {
            scope.launch {
                info?.let { certificates?.trust(gateway, url, it) }
                deps.connection?.retry()
                onTrusted()
            }
        },
        words = { AskWord(stringResource(Res.string.reach_cert_more), onClick = onOptions) },
    )
}

/** The gateway's home-network address, edited, tested, saved only if it works, and put back if the link still fails. */
@Composable
private fun HomeAddressEditor(gateway: String, current: String?, deps: ReachDeps, probe: GatewayProbe, onDone: () -> Unit) {
    val field = rememberTextFieldState(current.orEmpty())
    var busy by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<ReachRepairOutcome?>(null) }
    val scope = rememberCoroutineScope()
    val gateways = deps.gateways ?: return
    val connection = deps.connection ?: return
    ReachSection(stringResource(Res.string.reach_repair_home), stringResource(Res.string.reach_repair_home_detail), flat = true) {
        ReachRow {
            TextField(
                state = field,
                label = stringResource(Res.string.reach_repair_home_field),
                placeholder = "http://192.168.1.10:9119",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            ReachKey(
                stringResource(Res.string.reach_repair_home_try),
                onClick = {
                    busy = true
                    outcome = null
                    scope.launch {
                        val repair = ReachHomeAddressRepair(
                            probe = { url ->
                                ReachLocalNetworkPrompt.ensure(url.host)
                                probe.probe(url)
                            },
                            setLocalUrl = { gateways.setLocalUrl(gateway, it) },
                            reconnect = { gateways.all().find(gateway)?.let { connection.start(it) } },
                            state = connection.state,
                        )
                        outcome = repair.apply(current, field.text.toString())
                        busy = false
                        onDone()
                    }
                },
                loading = busy,
            )
            outcome?.let {
                Text(
                    stringResource(
                        when (it) {
                            ReachRepairOutcome.Saved -> Res.string.reach_repair_home_saved
                            ReachRepairOutcome.RolledBack -> Res.string.reach_repair_home_rolled_back
                            ReachRepairOutcome.NotAnswering -> Res.string.reach_repair_home_not_answering
                        },
                    ),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][if (it == ReachRepairOutcome.Saved) textSecondary else danger],
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}
