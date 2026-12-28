package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.HandsFreeEndOfSpeech
import dev.hermeskotlin.core.settings.WakeListening3Settings
import dev.hermeskotlin.core.voice.handsfree.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.rememberWakeListening3CameraPermission
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The hands-free model packs, when this build has them; null in a screenshot test, on the desktop, or in `foss`. */
@Composable
internal fun rememberWakeListening3Models(): HandsFreeModels? = remember {
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<HandsFreeModels>() }.getOrNull()
}

/** Changes the hands-free listening part of the settings. */
internal fun wakeListening3Update(
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    change: (WakeListening3Settings) -> WakeListening3Settings,
) = onUpdate { it.copy(wakeListening3 = change(it.wakeListening3)) }

/**
 * Settings › Voice rows for hands-free listening (phone only): whose voice counts, the two ways to press Talk without a
 * hand, and last how it hears where one's words begin and end, with the models that takes.
 */
@Composable
internal fun WakeListening3SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    val models = rememberWakeListening3Models()
    // Only your voice wakes it or cuts in (WakeListening3VoiceMatch.kt).
    WakeListening3VoiceMatchRows(settings, onUpdate, models?.speaker)
    Divider()
    WakeListening3LookRow(settings, onUpdate)
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.wl3_shake_title),
        short = stringResource(Res.string.moon_device_shake_short),
        full = stringResource(Res.string.wl3_shake_detail),
        checked = settings.wakeListening3.shakeToTalk,
        onCheckedChange = { on -> wakeListening3Update(onUpdate) { it.copy(shakeToTalk = on) } },
    )
    Divider()
    // Android 13+: the microphone opens before the phone's recognizer is ready (PreBufferedMic).
    DeviceSwitch(
        title = stringResource(Res.string.wl3_prebuffer),
        short = stringResource(Res.string.moon_device_prebuffer_short),
        full = stringResource(Res.string.wl3_prebuffer_detail),
        checked = settings.wakeListening3.preBufferMic,
        onCheckedChange = { on -> wakeListening3Update(onUpdate) { it.copy(preBufferMic = on) } },
    )
    Divider()
    WakeListening3EndOfSpeechRows(settings, onUpdate, models?.endOfSpeech)
}

/** Look to talk: on or off (off by default); turning it on asks for the camera. */
@Composable
private fun WakeListening3LookRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val camera = rememberWakeListening3CameraPermission()
    var refused by remember { mutableStateOf(false) }
    val turn: (Boolean) -> Unit = { on ->
        if (!on) {
            wakeListening3Update(onUpdate) { it.copy(lookToTalk = false) }
        } else {
            camera.withMicrophone(onDenied = { refused = true }) {
                refused = false
                wakeListening3Update(onUpdate) { it.copy(lookToTalk = true) }
            }
        }
    }
    DeviceSwitch(
        title = stringResource(Res.string.wl3_look_title),
        short = stringResource(Res.string.moon_device_look_short),
        full = stringResource(Res.string.wl3_look_detail),
        checked = settings.wakeListening3.lookToTalk,
        onCheckedChange = turn,
        cost = stringResource(Res.string.moon_device_look_cost),
    )
    if (refused) DeviceNeed(stringResource(Res.string.wl3_look_camera_needed), stringResource(Res.string.common_allow), onClick = { turn(true) })
}

/** What ends a hands-free turn: loudness, or one of two models, which come down only once that is agreed to. */
@Composable
private fun WakeListening3EndOfSpeechRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, pack: HandsFreeModelPack?) {
    val title = stringResource(Res.string.wl3_end_title)
    if (pack == null) {
        // The `foss` build: no native runtime, so no models; it listens by loudness as always.
        DeviceField(title, stringResource(Res.string.wl3_models_not_in_build), stringResource(Res.string.wl3_end_loudness_detail)) {}
        return
    }
    val prefs = settings.wakeListening3
    val state by pack.state.collectAsState()
    var asked by remember { mutableStateOf<HandsFreeEndOfSpeech?>(null) }
    val names = HandsFreeEndOfSpeech.entries.associateWith { stringResource(it.nameRes) }
    val about = HandsFreeEndOfSpeech.entries.associateWith { stringResource(it.aboutRes) }
    val more = HandsFreeEndOfSpeech.entries.associateWith { stringResource(it.moreRes) }
    DevicePicks(
        title = title,
        options = HandsFreeEndOfSpeech.entries,
        picked = prefs.endOfSpeech,
        name = { names.getValue(it) },
        about = { about.getValue(it) },
        short = stringResource(Res.string.moon_device_end_short),
        more = { more.getValue(it) },
    ) { picked ->
        // The models come down only once the download is agreed to, with its size shown.
        if (picked != HandsFreeEndOfSpeech.Loudness && state != HandsFreePackState.Installed) asked = picked
        else wakeListening3Update(onUpdate) { it.copy(endOfSpeech = picked) }
    }
    if (prefs.endOfSpeech != HandsFreeEndOfSpeech.Loudness || state != HandsFreePackState.NotInstalled) {
        Divider()
        WakeListening3PackRow(
            pack = pack,
            title = stringResource(Res.string.wl3_end_models),
            about = stringResource(Res.string.moon_device_model_local),
            onDeleted = { wakeListening3Update(onUpdate) { it.copy(endOfSpeech = HandsFreeEndOfSpeech.Loudness) } },
            full = stringResource(Res.string.wl3_end_models_detail, formatBytes(pack.spec.totalBytes)),
        )
    }
    WakeListening3DownloadDialog(pack, asked?.let { names.getValue(it) }, onDismiss = { asked = null }) {
        val picked = asked ?: return@WakeListening3DownloadDialog
        pack.download()
        wakeListening3Update(onUpdate) { it.copy(endOfSpeech = picked) }
        asked = null
    }
}

private val HandsFreeEndOfSpeech.nameRes: StringResource
    get() = when (this) {
        HandsFreeEndOfSpeech.Loudness -> Res.string.wl3_end_loudness
        HandsFreeEndOfSpeech.Silero -> Res.string.wl3_end_silero
        HandsFreeEndOfSpeech.SmartTurn -> Res.string.wl3_end_smart
    }

private val HandsFreeEndOfSpeech.aboutRes: StringResource
    get() = when (this) {
        HandsFreeEndOfSpeech.Loudness -> Res.string.moon_device_end_loudness
        HandsFreeEndOfSpeech.Silero -> Res.string.moon_device_end_detector
        HandsFreeEndOfSpeech.SmartTurn -> Res.string.moon_device_end_smart
    }

private val HandsFreeEndOfSpeech.moreRes: StringResource
    get() = when (this) {
        HandsFreeEndOfSpeech.Loudness -> Res.string.wl3_end_loudness_detail
        HandsFreeEndOfSpeech.Silero -> Res.string.wl3_end_silero_detail
        HandsFreeEndOfSpeech.SmartTurn -> Res.string.wl3_end_smart_detail
    }

/** Asks before [pack] downloads, with its size, the free space, and whether the network is metered. */
@Composable
internal fun WakeListening3DownloadDialog(pack: HandsFreeModelPack, what: String?, onDismiss: () -> Unit, onDownload: () -> Unit) {
    Dialog(
        visible = what != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.speng_download_title, what.orEmpty()),
        message = what?.let {
            stringResource(Res.string.speng_download_message, formatBytes(pack.spec.totalBytes), formatBytes(pack.freeBytes())) +
                if (pack.metered()) " " + stringResource(Res.string.speng_download_metered) else ""
        },
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.speng_model_download), onClick = onDownload)
        },
    )
}

/**
 * A model pack: what it is, where its download stands, and Download, Stop or Delete ([DevicePack]). With [deleteTitle]
 * and [deleteMessage] (what stops using the pack), Delete asks first (watchwake5). [full] stands behind More.
 */
@Composable
internal fun WakeListening3PackRow(
    pack: HandsFreeModelPack,
    title: String,
    about: String,
    onDeleted: () -> Unit = {},
    deleteTitle: String? = null,
    deleteMessage: String? = null,
    full: String? = null,
) {
    val state by pack.state.collectAsState()
    val scope = rememberCoroutineScope()
    var askingDelete by remember { mutableStateOf(false) }
    val delete: () -> Unit = {
        scope.launch { pack.delete() }
        onDeleted()
    }
    DevicePack(
        title = title,
        about = about,
        size = pack.spec.totalBytes,
        state = when (val now = state) {
            HandsFreePackState.NotInstalled -> DevicePackState.Missing
            is HandsFreePackState.Downloading -> DevicePackState.Coming(now.done, now.total)
            HandsFreePackState.Installed -> DevicePackState.Here
            is HandsFreePackState.Failed -> DevicePackState.Stopped(stringResource(kokoro4FailureText(now.problem)))
        },
        onDownload = pack::download,
        onStop = pack::cancel,
        onDelete = { if (deleteTitle != null) askingDelete = true else delete() },
        full = full,
    )
    // Composed only once asked: every pack row on a page would otherwise hold an idle dialog.
    if (askingDelete && deleteTitle != null) {
        Dialog(
            visible = true,
            onDismissRequest = { askingDelete = false },
            title = deleteTitle,
            message = deleteMessage,
            actions = {
                Button(stringResource(Res.string.common_cancel), onClick = { askingDelete = false }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.speng_model_delete), onClick = {
                    askingDelete = false
                    delete()
                }, variant = ButtonVariant.Danger)
            },
        )
    }
}
