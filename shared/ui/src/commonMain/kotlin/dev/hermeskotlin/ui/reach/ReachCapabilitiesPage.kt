package dev.hermeskotlin.ui.reach

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.GatewayProbe
import dev.hermeskotlin.core.gateway.GatewayStatus
import dev.hermeskotlin.core.gateway.HermesVersion
import dev.hermeskotlin.core.gateway.ProbeResult
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.plugins.PluginsApi
import dev.hermeskotlin.core.push.PushApi
import dev.hermeskotlin.core.push.PushPluginReply
import dev.hermeskotlin.core.reach.ReachCapability
import dev.hermeskotlin.core.reach.ReachCapabilityState
import dev.hermeskotlin.core.reach.ReachFeature
import dev.hermeskotlin.core.reach.ReachReason
import dev.hermeskotlin.core.reach.reachCapabilities
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.ui.admin.LunaHermesSkeletonRows
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskVerdict
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaRowInset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Settings › What works on this gateway: every feature that depends on the gateway, with whether it works on this
 * connection and why not, from `/api/status`, the `gateway.ready` handshake, the dashboard's plugins and the
 * herald-push plugin's `info`. What doesn't work comes first, as that is what one comes to read. Read-only: nothing on
 * the gateway changes.
 */
@Composable
internal fun ReachCapabilitiesPage() {
    val deps = rememberReachDeps()
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val probe = remember(koin) { koin?.getOrNull<GatewayProbe>() }
    val plugins = remember(koin) { koin?.getOrNull<PluginsApi>() }
    val push = remember(koin) { koin?.getOrNull<PushApi>() }
    val state by (deps.connection?.state ?: remember { MutableStateFlow<ConnectionState>(ConnectionState.Idle) }).collectAsState()
    val gateway = deps.gateways?.list?.collectAsState()?.value?.current
    var round by remember { mutableStateOf(0) }
    var list by remember { mutableStateOf<List<ReachCapability>?>(null) }
    LaunchedEffect(gateway?.url, round, state is ConnectionState.Connected) {
        list = null
        val url = gateway?.gatewayUrl
        val status: GatewayStatus? = url?.let { (probe?.probe(it) as? ProbeResult.Reachable)?.status }
        val names: List<String>? = url?.let { u ->
            (withTimeoutOrNull(10_000) { plugins?.list(u, null) } as? ApiResult.Success)?.value?.map { it.name }
        }
        val connected = state as? ConnectionState.Connected
        var pushChecked = false
        val info: PushPluginReply? = if (connected != null && push != null) {
            try {
                withTimeoutOrNull(10_000) { push.info().also { pushChecked = true } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        } else null
        list = reachCapabilities(status, connected?.ready, names, info, pushChecked)
    }

    ReachPageScaffold(stringResource(Res.string.reach_caps_title), stringResource(Res.string.reach_caps_detail, HermesVersion.OLDEST_SUPPORTED.let { "${it.major}.${it.minor}.${it.patch}" })) {
        val shown = list
        if (shown == null) {
            AskVerdict(stringResource(Res.string.reach_checking), lit = 0.5f, modifier = Modifier.padding(horizontal = LunaRowInset))
            val loading = stringResource(Res.string.app_loading)
            LunaGroup(null, Modifier.clearAndSetSemantics { contentDescription = loading }, flat = true) { LunaHermesSkeletonRows(6) }
        } else {
            val works = shown.filter { it.state == ReachCapabilityState.Available }
            AskVerdict(
                if (works.size == shown.size) stringResource(Res.string.reach_repair_done)
                else pluralStringResource(Res.plurals.moon_asks_works_here, works.size, works.size, shown.size),
                lit = works.size / shown.size.toFloat(),
                modifier = Modifier.padding(horizontal = LunaRowInset),
            )
            Capabilities(stringResource(Res.string.moon_asks_not_here), shown.filter { it.state == ReachCapabilityState.Unavailable }, lit = 0f)
            Capabilities(stringResource(Res.string.moon_asks_in_part), shown.filter { it.state == ReachCapabilityState.Limited }, lit = 0.5f)
            Capabilities(stringResource(Res.string.reach_doc_unknown), shown.filter { it.state == ReachCapabilityState.Unknown }, lit = 0f)
            Capabilities(stringResource(Res.string.reach_why_works), works, lit = 1f)
        }
        AskAnswers(Modifier.padding(horizontal = LunaRowInset)) {
            AskKey(stringResource(Res.string.reach_check_again), onClick = { round++ }, variant = ButtonVariant.Secondary)
        }
    }
}

/** The features that stand the same, under the words for how they do ([title]), each with the reason where those don't say it all. */
@Composable
private fun Capabilities(title: String, list: List<ReachCapability>, lit: Float) {
    if (list.isEmpty()) return
    LunaGroup(title, flat = true) {
        for (capability in list) {
            ReachFinding(
                featureName(capability.feature),
                lit = lit,
                said = title,
                value = capability.detail?.takeIf { it.isNotBlank() },
                found = if (capability.reason == ReachReason.Works) null else reasonText(capability.reason),
            )
        }
    }
}

@Composable
private fun featureName(feature: ReachFeature): String = stringResource(
    when (feature) {
        ReachFeature.LiveChat -> Res.string.reach_cap_live_chat
        ReachFeature.HermesVersion -> Res.string.reach_cap_version
        ReachFeature.AgentRunning -> Res.string.reach_cap_agent
        ReachFeature.Keepalive -> Res.string.reach_cap_keepalive
        ReachFeature.LiveLists -> Res.string.reach_cap_live_lists
        ReachFeature.SharedStop -> Res.string.reach_cap_shared_stop
        ReachFeature.PasswordSignIn -> Res.string.reach_cap_password
        ReachFeature.BrowserSignIn -> Res.string.reach_cap_browser
        ReachFeature.SessionTokenSignIn -> Res.string.reach_cap_session_token
        ReachFeature.PushPlugin -> Res.string.reach_cap_push
        ReachFeature.PhoneTools -> Res.string.reach_cap_phone_tools
        ReachFeature.Inbox -> Res.string.reach_cap_inbox
        ReachFeature.Magpie -> Res.string.reach_cap_magpie
        ReachFeature.Suggestions -> Res.string.reach_cap_suggestions
        ReachFeature.ReplyTimings -> Res.string.reach_cap_reply_timings
    },
)

@Composable
private fun reasonText(reason: ReachReason): String = stringResource(
    when (reason) {
        ReachReason.Works -> Res.string.reach_why_works
        ReachReason.NotConnected -> Res.string.reach_why_not_connected
        ReachReason.OlderThanTested -> Res.string.reach_why_old
        ReachReason.NewerOrTested -> Res.string.reach_why_tested
        ReachReason.VersionUnknown -> Res.string.reach_why_version_unknown
        ReachReason.AgentStopped -> Res.string.reach_why_agent_stopped
        ReachReason.NotOffered -> Res.string.reach_why_not_offered
        ReachReason.NotSignInMethod -> Res.string.reach_why_not_sign_in
        ReachReason.PluginMissing -> Res.string.reach_why_plugin_missing
        ReachReason.PluginTooOld -> Res.string.reach_why_plugin_old
        ReachReason.CouldNotCheck -> Res.string.reach_why_could_not_check
    },
)
