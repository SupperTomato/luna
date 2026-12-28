package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.push5.Push5Gateway
import dev.hermeskotlin.core.push5.Push5GatewayGap
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.stringResource

/**
 * push5 ([178]): Settings › Notifications › Push and approvals › Out of reach: Reply on a bot's notification while the
 * gateway can't be reached, sealed through herald-push's reply topic. Off until turned on; under it, what the gateway
 * still lacks ([Push5GatewayGap]). Drawn by [Push4SettingsView] under the approvals' switch.
 */
@Composable
internal fun Push5OfflineRepliesRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, gap: Push5GatewayGap) {
    val on = settings.push4.offlineReplies
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port5_push5_switch),
        short = stringResource(Res.string.moon_device_push_reply_short),
        full = stringResource(Res.string.port5_push5_switch_detail),
        checked = on,
        onCheckedChange = { checked -> onUpdate { it.copy(push4 = it.push4.copy(offlineReplies = checked)) } },
        cost = stringResource(Res.string.moon_device_push_sealed),
    )
    if (!on) return
    // The push channel back is the one Notifications anywhere registers: without it there's no reply topic. The
    // approvals' switch over this one says so already while it is on.
    if (!settings.pushAnywhere) {
        if (!settings.push4.offlineAnswers) DeviceNeed(stringResource(Res.string.port4_push4_offline_needs_push))
        return
    }
    when (gap) {
        Push5GatewayGap.Unknown -> DeviceState(Status.Neutral, stringResource(Res.string.port5_push5_gap_unknown))
        Push5GatewayGap.Plugin -> DeviceState(Status.Warning, stringResource(Res.string.port5_push5_gap_plugin))
        Push5GatewayGap.Reader -> DeviceState(Status.Warning, stringResource(Res.string.port5_push5_gap_reader))
        Push5GatewayGap.Injection -> DeviceState(Status.Warning, stringResource(Res.string.port5_push5_gap_injection))
        Push5GatewayGap.None -> DeviceState(Status.Ok, stringResource(Res.string.port5_push5_gap_none))
    }
}

/**
 * Signs this phone up on the gateway for replies off its reply topic while the switch is on (and off when it is
 * turned off), once per change while the page is open and connected, and says what the gateway still lacks.
 * Nothing is asked of the gateway while the switch stays off.
 */
@Composable
internal fun rememberPush5Gap(settings: AppSettings, gateway: GatewayUrl?): Push5GatewayGap {
    val on = settings.push4.offlineReplies
    var gap by remember(gateway) { mutableStateOf(Push5GatewayGap.Unknown) }
    val opened = remember(gateway) { on }
    LaunchedEffect(on, gateway, settings.pushAnywhere) {
        gap = Push5GatewayGap.Unknown
        if (gateway == null || !settings.pushAnywhere) return@LaunchedEffect
        // Off and never on while the page was open: nothing to tell the gateway.
        if (!on && !opened) return@LaunchedEffect
        val koin = org.koin.mp.KoinPlatform.getKoinOrNull() ?: return@LaunchedEffect
        val keys = koin.getOrNull<dev.hermeskotlin.core.push.PushKeys>() ?: return@LaunchedEffect
        val api = koin.getOrNull<dev.hermeskotlin.core.push.PushApi>() ?: return@LaunchedEffect
        val output = try {
            api.push5Replies(keys.deviceId, on)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Not connected, or the gateway refused the call: unknown, not missing.
            return@LaunchedEffect
        }
        if (on) gap = Push5Gateway.gap(asked = true, output = output)
    }
    return gap
}
