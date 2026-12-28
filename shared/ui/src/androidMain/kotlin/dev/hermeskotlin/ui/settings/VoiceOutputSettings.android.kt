package dev.hermeskotlin.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.hermeskotlin.core.phone.clockTime
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.deviceSpeechTuning
import dev.hermeskotlin.core.voice.AndroidDeviceSpeechSetup
import dev.hermeskotlin.core.voice.DeviceSpeechEngines
import dev.hermeskotlin.core.voice.DeviceSpeechTuning
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Gauge
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Moon
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.ui.resources.*
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The phone's own voice: its engine (and whether the device's default turns this app away), rate, pitch, a sample. */
@Composable
internal actual fun ColumnScope.VoiceOutputPhoneRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!settings.voiceDeviceSpeech) return
    val context = LocalContext.current
    val setup = remember(context) { AndroidDeviceSpeechSetup(context.applicationContext) }
    val engines by produceState(DeviceSpeechEngines(), setup) {
        value = withContext(Dispatchers.IO) { runCatching { setup.engines() }.getOrDefault(DeviceSpeechEngines()) }
    }
    val names = mapOf("" to stringResource(Res.string.port2_vo_tts_default)) + engines.engines.associate { it.id to it.label }
    Divider()
    DeviceChoice(
        title = stringResource(Res.string.port2_vo_tts_engine),
        detail = stringResource(Res.string.port2_vo_tts_engine_detail),
        options = names.keys.toList(),
        picked = settings.deviceSpeechEngine,
        // Until the phone has named its engines, a picked one has no name to show.
        name = { id -> names[id] ?: if (engines.engines.isEmpty()) "" else id },
        icon = Glyphs.AudioLines,
    ) { id -> onUpdate { it.copy(deviceSpeechEngine = id) } }
    if (engines.withheldDefault.isNotEmpty()) {
        DeviceState(
            Status.Warning,
            if (engines.standIn.isNotEmpty()) stringResource(Res.string.port2_vo_tts_withheld, engines.withheldDefault, engines.standIn)
            else stringResource(Res.string.port2_vo_tts_withheld_other, engines.withheldDefault),
        )
    }
    Divider()
    StepChoice(stringResource(Res.string.port2_vo_tts_rate), settings.deviceSpeechRate) { step -> onUpdate { it.copy(deviceSpeechRate = step) } }
    Divider()
    StepChoice(stringResource(Res.string.port2_vo_tts_pitch), settings.deviceSpeechPitch) { step -> onUpdate { it.copy(deviceSpeechPitch = step) } }
    Divider()
    val sampleText = stringResource(Res.string.port2_vo_tts_sample_text)
    val scope = rememberCoroutineScope()
    var sampling by remember { mutableStateOf<Job?>(null) }
    ActionRow(stringResource(Res.string.port2_vo_tts_sample), Glyphs.Play) {
        sampling?.cancel()
        val tuning: DeviceSpeechTuning = settings.deviceSpeechTuning
        sampling = scope.launch { runCatching { setup.sample(sampleText, tuning) } }
    }
    Divider()
    ActionRow(stringResource(Res.string.port2_vo_tts_install), Glyphs.Download) {
        setup.installVoiceData(settings.deviceSpeechEngine.takeIf { it.isNotBlank() })
    }
}

/** A rate or pitch: one of [DeviceSpeechTuning.STEPS], the nearest one lit. */
@Composable
private fun StepChoice(title: String, value: Float, onPick: (Float) -> Unit) {
    val steps = DeviceSpeechTuning.STEPS
    DeviceChoice(
        title = title,
        detail = null,
        options = steps,
        picked = steps.minByOrNull { abs(it - value) } ?: 1f,
        name = { speechStepLabel(it) },
        icon = Glyphs.Gauge,
        onPick = onPick,
    )
}

@Composable
internal actual fun ColumnScope.VoiceOutputPlatformSettings(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    // Permissions granted in the system's screens show once Settings is back.
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed++ }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port2_vo_bubble),
        short = stringResource(Res.string.moon_device_bubble_short),
        full = stringResource(Res.string.port2_vo_bubble_detail),
        checked = settings.voiceChatBubble,
        onCheckedChange = { on -> onUpdate { it.copy(voiceChatBubble = on) } },
    )
    val overlays = remember(resumed, settings.voiceChatBubble) { Settings.canDrawOverlays(context) }
    if (settings.voiceChatBubble && !overlays) {
        DeviceNeed(
            stringResource(Res.string.moon_device_needs_android),
            stringResource(Res.string.port2_vo_bubble_permission),
            onClick = { open(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) },
        )
    }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port2_vo_notif),
        short = stringResource(Res.string.moon_device_aloud_short),
        full = stringResource(Res.string.port2_vo_notif_detail),
        checked = settings.readNotificationsAloud,
        onCheckedChange = { on -> onUpdate { it.copy(readNotificationsAloud = on) } },
    )
    if (settings.readNotificationsAloud) NoticeRows(context, settings, onUpdate, resumed)
}

/** Notifications read aloud: the access it needs, the apps, when, and what is kept private (NoticePrivacyRows.android.kt). */
@Composable
private fun ColumnScope.NoticeRows(context: Context, settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, resumed: Int) {
    val access = remember(resumed) { context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context) }
    if (!access) {
        DeviceNeed(
            stringResource(Res.string.moon_device_needs_android),
            stringResource(Res.string.port2_vo_notif_access),
            onClick = { open(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
        )
    }
    Divider()
    DeviceApps(
        title = stringResource(Res.string.port2_vo_notif_apps),
        none = stringResource(Res.string.moon_device_aloud_apps_none),
        picked = settings.readNotificationsApps,
        load = { withContext(Dispatchers.IO) { launcherApps(context) } },
        onPick = { id, on ->
            onUpdate { s -> s.copy(readNotificationsApps = if (on) (s.readNotificationsApps + id).distinct() else s.readNotificationsApps - id) }
        },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port2_vo_notif_screen_off),
        detail = null,
        checked = settings.readNotificationsScreenOff,
        onCheckedChange = { on -> onUpdate { it.copy(readNotificationsScreenOff = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port2_vo_notif_headphones),
        detail = null,
        checked = settings.readNotificationsHeadphones,
        onCheckedChange = { on -> onUpdate { it.copy(readNotificationsHeadphones = on) } },
    )
    Divider()
    val off = stringResource(Res.string.port2_vo_notif_quiet_off)
    val now = settings.readNotificationsQuietStart to settings.readNotificationsQuietEnd
    // Two equal times are no quiet hours, whichever they are.
    val picked = if (now.first == now.second) NOTICE_QUIET_HOURS.first() else now
    val hours = (NOTICE_QUIET_HOURS + picked).distinct()
    val labels = hours.associateWith { (from, until) ->
        if (from == until) off else stringResource(Res.string.moon_device_from_to, clockTime(from), clockTime(until))
    }
    DeviceChoice(
        title = stringResource(Res.string.port2_vo_notif_quiet),
        detail = stringResource(Res.string.port2_vo_notif_quiet_detail),
        options = hours,
        picked = picked,
        name = { labels.getValue(it) },
        icon = Glyphs.Moon,
    ) { (from, until) -> onUpdate { it.copy(readNotificationsQuietStart = from, readNotificationsQuietEnd = until) } }
    NoticePrivacyRows(settings, onUpdate)
}

/** The apps a person can open, by package and name, sorted by name; this app left out. */
private fun launcherApps(context: Context): List<Pair<String, String>> = runCatching {
    val packages = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    packages.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
        .map { it.activityInfo.packageName to it.loadLabel(packages).toString() }
        .filter { (id, _) -> id != context.packageName }
        .distinctBy { it.first }
        .sortedBy { it.second.lowercase() }
}.getOrDefault(emptyList())

private fun open(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
