package dev.hermeskotlin.ui.reach

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.core.push.PushStatus
import dev.hermeskotlin.core.reach.LocalNetworkAccess
import dev.hermeskotlin.core.reach.ReachDoctorCheck
import dev.hermeskotlin.core.reach.ReachDoctorInputs
import dev.hermeskotlin.core.reach.ReachDoctorMark
import dev.hermeskotlin.core.reach.reachDoctor
import dev.hermeskotlin.core.reach.reachDoctorReport
import dev.hermeskotlin.core.reach.reachIsTailnet
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.LocalAppVersion
import dev.hermeskotlin.ui.approvals3.AskAnswers
import dev.hermeskotlin.ui.approvals3.AskKey
import dev.hermeskotlin.ui.approvals3.AskVerdict
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.voice.rememberMicrophonePermission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Settings › Check this phone's setup: everything the phone needs for Hermes, checked at once. How it stands comes first
 * and in words, then what needs the user, each with the one way to put it right, then what is fine as a quiet list, and a
 * report to copy that names no address.
 */
@Composable
internal fun ReachDoctorPage() {
    val deps = rememberReachDeps()
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val access = remember(koin) { koin?.getOrNull<LocalNetworkAccess>() }
    val push = remember(koin) { koin?.getOrNull<PushSetup>() }
    val settings = LocalAppSettings.current
    val version = LocalAppVersion.current
    var round by remember { mutableStateOf(0) }
    val state by (deps.connection?.state ?: remember { MutableStateFlow<ConnectionState>(ConnectionState.Idle) }).collectAsState()
    val roundTrip by remember(state) {
        (state as? ConnectionState.Connected)?.client?.roundTrip?.millis ?: flowOf(null)
    }.collectAsState(null)
    val pushStatus by (push?.status ?: remember { MutableStateFlow(PushStatus()) }).collectAsState()
    val device = rememberReachDeviceState()
    val gateway = deps.gateways?.list?.collectAsState()?.value?.current
    val tailnet = gateway != null && (reachIsTailnet(gateway.gatewayUrl) || gateway.localGatewayUrl?.let(::reachIsTailnet) == true)
    val tailscale = deps.tailscale
    val rows = remember(state, roundTrip, device, pushStatus, round, gateway) {
        reachDoctor(
            ReachDoctorInputs(
                connection = state,
                roundTripMillis = roundTrip,
                localNetworkAllowed = access?.takeIf { it.enforced }?.granted(),
                tailnet = tailnet,
                tailscaleInstalled = if (tailscale.available) tailscale.installed() else null,
                vpnUp = if (tailscale.available) tailscale.vpnUp() else null,
                notificationsAllowed = device.notificationsAllowed,
                batteryUnrestricted = device.batteryUnrestricted,
                microphoneAllowed = device.microphoneAllowed,
                pushWanted = !isDesktop && settings.pushAnywhere,
                pushPluginReady = when (pushStatus.state) {
                    PushStatus.State.On -> true
                    PushStatus.State.NotInstalled, PushStatus.State.Outdated, PushStatus.State.Failed -> false
                    else -> null
                },
            ),
        )
    }
    val scope = rememberCoroutineScope()
    val mic = rememberMicrophonePermission()
    val openBattery = rememberReachBatterySettings()
    val openNotifications = rememberReachNotificationSettings()
    val openApp = rememberReachAppSettings()
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    // The one way to put a check right, where this device has one.
    fun fixFor(check: ReachDoctorCheck): DoctorFix? = when (check) {
        ReachDoctorCheck.Gateway, ReachDoctorCheck.SignIn ->
            if (gateway != null) DoctorFix(Res.string.reach_troubleshoot) { ReachPages.show(ReachPage.Repair(gateway.url)) } else null
        ReachDoctorCheck.LocalNetwork -> DoctorFix(Res.string.reach_allow_local_network) {
            scope.launch {
                reachAllowAndRetry(gateway?.gatewayUrl?.host)
                round++
            }
        }
        ReachDoctorCheck.Tailscale -> if (tailscale.installed()) {
            DoctorFix(Res.string.reach_ts_connect) {
                tailscale.connect(fromTap = true)
                round++
            }
        } else {
            null
        }
        ReachDoctorCheck.Notifications -> openNotifications?.let { DoctorFix(Res.string.reach_open_settings, it) }
        ReachDoctorCheck.Battery -> openBattery?.let { DoctorFix(Res.string.reach_open_settings, it) }
        ReachDoctorCheck.Microphone -> DoctorFix(Res.string.reach_allow) {
            mic.withMicrophone(onDenied = { openApp?.invoke() }, onGranted = { round++ })
        }
        ReachDoctorCheck.PushAnywhere -> null
    }

    val problems = rows.filter { it.mark == ReachDoctorMark.Problem }
    val fine = rows.filter { it.mark == ReachDoctorMark.Ok }
    val open = rows.filter { it.mark == ReachDoctorMark.Unknown || it.mark == ReachDoctorMark.NotNeeded }
    // One lit key on the page: the first thing that can be put right.
    val first = problems.firstOrNull { fixFor(it.check) != null }?.check

    ReachPageScaffold(stringResource(Res.string.reach_doctor_title), stringResource(Res.string.reach_doctor_detail)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AskVerdict(
                when {
                    problems.isNotEmpty() -> pluralStringResource(Res.plurals.moon_asks_setup_todo, problems.size, problems.size)
                    open.isNotEmpty() -> stringResource(Res.string.moon_home_quiet)
                    else -> stringResource(Res.string.reach_repair_done)
                },
                lit = if (problems.isNotEmpty()) null else fine.size / rows.size.toFloat(),
                modifier = Modifier.padding(horizontal = LunaRowInset),
            )
            if (problems.isNotEmpty()) LunaGroup(null) {
                for (row in problems) {
                    Divider()
                    val fix = fixFor(row.check)
                    ReachFinding(
                        doctorTitle(row.check),
                        lit = 1f,
                        tone = PhaseTone.NeedsYou,
                        found = doctorProblem(row.check),
                        fix = if (fix == null) null else ({
                            if (row.check == ReachDoctorCheck.Battery) {
                                Text(reachBatteryAdviceText(device.batteryAdvice), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                            }
                            ReachKey(stringResource(fix.words), onClick = fix.act, lit = row.check == first)
                        }),
                    )
                }
            }
        }
        if (open.isNotEmpty()) {
            val said = stringResource(Res.string.reach_doc_unknown)
            LunaGroup(said, flat = true) {
                for (row in open) ReachFinding(doctorTitle(row.check), lit = 0f, said = said)
            }
        }
        if (fine.isNotEmpty()) {
            val said = stringResource(Res.string.reach_doc_ok)
            LunaGroup(said, flat = true) {
                for (row in fine) ReachFinding(doctorTitle(row.check), lit = 1f, said = said, value = row.detail)
            }
        }
        AskAnswers(
            Modifier.padding(horizontal = LunaRowInset),
            words = {
                AskWord(
                    stringResource(if (copied) Res.string.reach_copied else Res.string.reach_copy_report),
                    onClick = {
                        clipboard.setText(AnnotatedString(reachDoctorReport(rows, version, if (isDesktop) "desktop" else "android")))
                        copied = true
                    },
                )
            },
        ) {
            AskKey(
                stringResource(Res.string.reach_check_again),
                onClick = {
                    round++
                    copied = false
                },
                variant = ButtonVariant.Secondary,
            )
        }
    }
}

/** A way to put a check right: what its key says and does. */
private class DoctorFix(val words: StringResource, val act: () -> Unit)

@Composable
private fun doctorTitle(check: ReachDoctorCheck): String = stringResource(
    when (check) {
        ReachDoctorCheck.Gateway -> Res.string.reach_doc_gateway
        ReachDoctorCheck.SignIn -> Res.string.reach_doc_sign_in
        ReachDoctorCheck.LocalNetwork -> Res.string.reach_doc_local_network
        ReachDoctorCheck.Tailscale -> Res.string.reach_doc_tailscale
        ReachDoctorCheck.Notifications -> Res.string.reach_doc_notifications
        ReachDoctorCheck.Battery -> Res.string.reach_doc_battery
        ReachDoctorCheck.Microphone -> Res.string.reach_doc_microphone
        ReachDoctorCheck.PushAnywhere -> Res.string.reach_doc_push
    },
)

/** What is wrong where [check] found a problem. */
@Composable
private fun doctorProblem(check: ReachDoctorCheck): String = stringResource(
    when (check) {
        ReachDoctorCheck.Gateway -> Res.string.reach_doc_gateway_bad
        ReachDoctorCheck.SignIn -> Res.string.reach_doc_sign_in_bad
        ReachDoctorCheck.LocalNetwork -> Res.string.reach_doc_local_network_bad
        ReachDoctorCheck.Tailscale -> Res.string.reach_doc_tailscale_bad
        ReachDoctorCheck.Notifications -> Res.string.reach_doc_notifications_bad
        ReachDoctorCheck.Battery -> Res.string.reach_doc_battery_bad
        ReachDoctorCheck.Microphone -> Res.string.reach_doc_microphone_bad
        ReachDoctorCheck.PushAnywhere -> Res.string.reach_doc_push_bad
    },
)
