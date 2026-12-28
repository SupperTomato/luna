package dev.hermeskotlin.ui.reach

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.ProbeResult
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.reach.ReachCertificateInfo
import dev.hermeskotlin.core.reach.ReachCertificates
import dev.hermeskotlin.core.reach.reachIsTailnet
import dev.hermeskotlin.core.reach.reachRoundTripLabel
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.icons.Activity
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.Settings2
import dev.hermeskotlin.designsystem.icons.Stethoscope
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.NavRow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Settings: the Connection section (the gateway's options, troubleshooting, the phone's setup, what works), each a page of its own. */
@Composable
fun ReachSettingsSection(gateway: SavedGateway?) {
    LunaGroup(stringResource(Res.string.reach_section), flat = true) {
        if (gateway != null) {
            NavRow(
                title = stringResource(Res.string.reach_options_title),
                detail = stringResource(Res.string.reach_options_row_detail),
                icon = Glyphs.Settings2,
                onClick = { ReachPages.show(ReachPage.Options(gateway.url)) },
            )
            NavRow(
                title = stringResource(Res.string.reach_repair_title),
                detail = stringResource(Res.string.reach_repair_row_detail),
                icon = Glyphs.Stethoscope,
                onClick = { ReachPages.show(ReachPage.Repair(gateway.url)) },
            )
        }
        NavRow(
            title = stringResource(Res.string.reach_doctor_title),
            detail = stringResource(Res.string.reach_doctor_row_detail),
            icon = Glyphs.ListChecks,
            onClick = { ReachPages.show(ReachPage.Doctor) },
        )
        if (gateway != null) {
            NavRow(
                title = stringResource(Res.string.reach_caps_title),
                detail = stringResource(Res.string.reach_caps_row_detail),
                icon = Glyphs.Activity,
                onClick = { ReachPages.show(ReachPage.Capabilities) },
            )
        }
    }
}

/** The connection indicator's words while connected: the route (home network, Tailscale) and the round trip. */
@Composable
fun reachConnectedLabel(state: ConnectionState.Connected): String {
    val millis by remember(state.client) { state.client.roundTrip.millis }.collectAsState()
    val base = stringResource(Res.string.app_connected)
    val route = when {
        state.reachedAt != state.gateway -> stringResource(Res.string.reach_route_home)
        reachIsTailnet(state.reachedAt) -> stringResource(Res.string.reach_route_tailscale)
        else -> null
    }
    return listOfNotNull(base, route, millis?.let(::reachRoundTripLabel)).joinToString(", ")
}

/** The chat's help under the reconnect banner (and for a link down for good, where no banner shows). */
@Composable
fun ReachChatHelp() {
    val connection = rememberReachDeps().connection ?: return
    val state by connection.state.collectAsState()
    ReachHelpCard(state, Modifier.padding(horizontal = PageCardSide, vertical = 4.dp))
}

/**
 * Under the connect screen's result: what fixes it from here. Android 17 holding the local network back gets the
 * permission's ask; a certificate the phone doesn't trust gets the certificate to look at and trust, and (Android)
 * the user's own CAs. The screen has a lit key of its own, so none of these is.
 */
@Composable
fun ReachProbeHelp(result: ProbeResult?, onRetest: () -> Unit) {
    val scope = rememberCoroutineScope()
    when (result) {
        is ProbeResult.LocalNetworkBlocked -> AskKey(
            stringResource(Res.string.reach_allow_local_network),
            onClick = { scope.launch { if (ReachLocalNetworkPrompt.ensure(result.url.host)) onRetest() } },
            variant = ButtonVariant.Secondary,
        )
        is ProbeResult.Untrusted -> UntrustedHelp(result.url, onRetest)
        else -> Unit
    }
}

@Composable
private fun UntrustedHelp(url: GatewayUrl, onRetest: () -> Unit) {
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val certificates = remember(koin) { koin?.getOrNull<ReachCertificates>() } ?: return
    val store = rememberReachDeps().store
    val scope = rememberCoroutineScope()
    var info by remember(url) { mutableStateOf<ReachCertificateInfo?>(null) }
    var previous by remember(url) { mutableStateOf<String?>(null) }
    var looked by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        info = certificates.look(url)
        previous = certificates.pinned(url.value, url)
        looked = true
    }
    ReachCertificatePane(
        looked = looked,
        info = info,
        previous = previous,
        onTrust = {
            scope.launch {
                info?.let { certificates.trust(url.value, url, it) }
                onRetest()
            }
        },
        lit = false,
        words = if (!isDesktop && store != null) ({
            AskWord(
                stringResource(Res.string.reach_cert_user_cas),
                onClick = {
                    scope.launch {
                        store.update(url.value) { it.copy(trustUserCas = true) }
                        onRetest()
                    }
                },
            )
        }) else null,
    )
}
