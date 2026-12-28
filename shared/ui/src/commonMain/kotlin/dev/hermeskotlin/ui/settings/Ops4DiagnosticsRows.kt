package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.crash.CrashReports
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.diagnostics.Ops4DiagnosticsBundle
import dev.hermeskotlin.core.diagnostics.Ops4TimingLog
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Flag
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Share2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.ui.LocalAppVersion
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * The About page's Diagnostics. Share diagnostics builds a ZIP on this device and hands it to the system's share sheet
 * (the desktop opens it), only on the tap. The connection timing log is off until it's turned on, and Mark a slow moment
 * puts a line of the user's own in it. Nothing here is sent anywhere by itself.
 */
@Composable
internal fun Ops4DiagnosticsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val timing = remember { koin?.getOrNull<Ops4TimingLog>() }
    val media = rememberMediaActions()
    val deviceLines = rememberOps4DeviceLines()
    val version = LocalAppVersion.current ?: "?"
    val scope = rememberCoroutineScope()
    var building by remember { mutableStateOf(false) }
    var marked by remember { mutableStateOf(false) }
    NavRow(
        title = stringResource(Res.string.ops4_diag_share),
        detail = stringResource(Res.string.moon_device_diag_short),
        icon = Glyphs.Share2,
        onClick = share@{
            if (building) return@share
            building = true
            scope.launch {
                try {
                    val now = Clock.System.now().toEpochMilliseconds()
                    val input = Ops4DiagnosticsBundle.Input(
                        appVersion = version,
                        platform = if (isDesktop) "desktop" else "android",
                        builtAtMillis = now,
                        deviceLines = runCatching { deviceLines() }.getOrDefault(emptyList()),
                        connection = koin?.getOrNull<GatewayConnection>()?.state?.value?.let(Ops4DiagnosticsBundle::connectionWords) ?: "unknown",
                        gatewayCount = runCatching { koin?.getOrNull<GatewayRepository>()?.all()?.gateways?.size }.getOrNull() ?: 0,
                        settings = settings,
                        events = koin?.getOrNull<DiagnosticsLog>()?.exportText("Luna $version") ?: "",
                        timing = timing?.takeIf { it.entries.value.isNotEmpty() }?.exportText(),
                        crash = runCatching { koin?.getOrNull<CrashReports>()?.pending?.value }.getOrNull(),
                    )
                    val bytes = withContext(Dispatchers.Default) { Ops4DiagnosticsBundle.zip(input) }
                    media.share(bytes, Ops4DiagnosticsBundle.fileName(now))
                } finally {
                    building = false
                }
            }
        },
    )
    if (building) DeviceState(Status.Working, stringResource(Res.string.ops4_diag_building))
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ops4_timing),
        short = stringResource(Res.string.moon_device_timing_short),
        full = stringResource(Res.string.ops4_timing_detail),
        checked = settings.ops4Device.timingLog,
        onCheckedChange = { on -> onUpdate { it.copy(ops4Device = it.ops4Device.copy(timingLog = on)) } },
        cost = stringResource(Res.string.moon_device_timing_limit),
    )
    timing ?: return
    val entries by timing.entries.collectAsState()
    if (settings.ops4Device.timingLog) {
        Divider()
        val connected = koin?.getOrNull<GatewayConnection>()?.state?.collectAsState()?.value is ConnectionState.Connected
        ActionRow(stringResource(Res.string.ops4_timing_mark), Glyphs.Flag) {
            timing.markSlowMoment(connected)
            marked = true
        }
        if (marked) DeviceState(Status.Ok, stringResource(Res.string.ops4_timing_marked))
    }
    if (entries.isNotEmpty()) {
        Divider()
        TimingKept(entries.size) {
            timing.clear()
            marked = false
        }
    }
}

/** How long the timing log kept on this device is, and the key that empties it. */
@Composable
private fun TimingKept(lines: Int, onClear: () -> Unit) {
    val name = stringResource(Res.string.ops4_timing_kept)
    val length = pluralStringResource(Res.plurals.ops4_timing_lines, lines, lines)
    val clear = stringResource(Res.string.ops4_timing_clear)
    if (!settingRowShown(name, length, clear)) return
    Beside(
        start = {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                LunaRowTitle(name, Theme[colors][text])
                LunaCaption(length)
            }
        },
        end = { DeviceLineKey(clear, onClear) },
        modifier = Modifier.fillMaxWidth().lunaSettingTarget(name).padding(horizontal = LunaRowInset, vertical = 12.dp),
    )
}

/** This device's system, model and notification state for the bundle, read when it's built; no names or addresses. */
@Composable
internal expect fun rememberOps4DeviceLines(): () -> List<String>
