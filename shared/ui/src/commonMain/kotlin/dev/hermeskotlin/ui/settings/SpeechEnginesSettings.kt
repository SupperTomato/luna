package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SpeechInputSource
import dev.hermeskotlin.core.settings.SpeechOutputSource
import dev.hermeskotlin.core.settings.WYOMING_STT_PORT
import dev.hermeskotlin.core.settings.WYOMING_TTS_PORT
import dev.hermeskotlin.core.voice.AudioApi
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.core.voice.VoiceRecorder
import dev.hermeskotlin.core.voice.engines.OnDeviceSpeech
import dev.hermeskotlin.core.voice.engines.OnDeviceSpeechUnsupported
import dev.hermeskotlin.core.voice.engines.SpeechEngines
import dev.hermeskotlin.core.voice.engines.SpeechModelCatalogue
import dev.hermeskotlin.core.voice.engines.SpeechModelSpec
import dev.hermeskotlin.core.voice.engines.SpeechModelState
import dev.hermeskotlin.core.voice.engines.SpeechRecognizerServices
import dev.hermeskotlin.core.voice.engines.WyomingAddress
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The app objects the speech engine rows work with; any may be missing (no Koin in a screenshot test, the desktop). */
private class SpeechEngineObjects(
    val engines: SpeechEngines?,
    val recognizers: SpeechRecognizerServices?,
    val audio: AudioApi?,
    val recorder: VoiceRecorder?,
    val player: SpeechPlayer?,
)

@Composable
private fun rememberSpeechEngineObjects(): SpeechEngineObjects = remember {
    val koin = runCatching { KoinPlatform.getKoinOrNull() }.getOrNull()
    fun <T> safe(get: () -> T?): T? = runCatching(get).getOrNull()
    SpeechEngineObjects(
        engines = safe { koin?.getOrNull<SpeechEngines>() },
        recognizers = safe { koin?.getOrNull<SpeechRecognizerServices>() },
        audio = safe { koin?.getOrNull<AudioApi>() },
        recorder = safe { koin?.getOrNull<VoiceRecorder>() },
        player = safe { koin?.getOrNull<SpeechPlayer>() },
    )
}

/**
 * Settings › Voice: which engines write recordings down and voice replies (the gateway's, self-hosted Wyoming servers, a
 * model on the phone), each with where it runs and what it costs, then a test of both ways, and last which of the
 * phone's own recognizers dictation uses.
 */
@Composable
internal fun SpeechEnginesSettings(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, gatewayUrl: String, profile: String? = null) {
    val objects = rememberSpeechEngineObjects()
    val gateway = remember(gatewayUrl) { GatewayUrl.parseOrNull(gatewayUrl) }
    val onDevice = objects.engines?.onDeviceSpeech()?.takeIf { !isDesktop }

    SpeechInputRows(settings, onUpdate, gateway, onDevice)
    Divider()
    SpeechOutputRows(settings, onUpdate, gateway)
    val audio = objects.audio
    if (audio != null && gateway != null) {
        val scope = rememberCoroutineScope()
        val tester = remember(audio) { SpeechEngineTester(audio, objects.recorder, objects.player, objects.engines, scope) }
        DisposableEffect(tester) { onDispose { tester.stop() } }
        Divider()
        SpeechTestRows(tester, gateway, profile)
    }
    val recognizers = objects.recognizers
    if (recognizers != null && !isDesktop) {
        Divider()
        SpeechRecognizerRows(settings, onUpdate, recognizers)
    }
}

@Composable
private fun SpeechInputRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, gateway: GatewayUrl?, onDevice: OnDeviceSpeech?) {
    val sources = SpeechInputSource.entries.filter { it != SpeechInputSource.OnDevice || onDevice != null }
    val names = sources.associateWith {
        stringResource(
            when (it) {
                SpeechInputSource.Hermes -> Res.string.speng_source_hermes
                SpeechInputSource.Wyoming -> Res.string.kokoro4_label_wyoming
                SpeechInputSource.OnDevice -> Res.string.speng_source_device
            },
        )
    }
    val about = sources.associateWith {
        stringResource(
            when (it) {
                SpeechInputSource.Hermes -> Res.string.moon_device_engine_hermes
                SpeechInputSource.Wyoming -> Res.string.moon_device_engine_whisper
                SpeechInputSource.OnDevice -> Res.string.moon_device_engine_phone
            },
        )
    }
    val more = sources.associateWith {
        stringResource(
            when (it) {
                SpeechInputSource.Hermes -> Res.string.speng_input_hermes_detail
                SpeechInputSource.Wyoming -> Res.string.speng_input_wyoming_detail
                SpeechInputSource.OnDevice -> Res.string.speng_input_device_detail
            },
        )
    }
    val source = settings.speechInputSource.takeIf { it in sources } ?: SpeechInputSource.Hermes
    DevicePicks(
        title = stringResource(Res.string.speng_input_title),
        options = sources,
        picked = source,
        name = { names.getValue(it) },
        about = { about.getValue(it) },
        more = { more.getValue(it) },
    ) { picked -> onUpdate { it.copy(speechInputSource = picked) } }
    when (source) {
        SpeechInputSource.Wyoming -> {
            Divider()
            SpeechTextField(
                title = stringResource(Res.string.speng_stt_address),
                detail = stringResource(Res.string.speng_address_detail, defaultAddress(gateway, WYOMING_STT_PORT)),
                saved = settings.wyomingSttAddress,
                placeholder = defaultAddress(gateway, WYOMING_STT_PORT),
            ) { typed -> onUpdate { it.copy(wyomingSttAddress = typed.trim()) } }
        }
        SpeechInputSource.OnDevice -> if (onDevice != null) {
            Divider()
            SpeechModelRows(settings, onUpdate, onDevice)
        }
        SpeechInputSource.Hermes -> Unit
    }
}

@Composable
private fun SpeechOutputRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, gateway: GatewayUrl?) {
    // This phone (Kokoro) only where Kokoro can be had; a list with a line for each (Kokoro4VoiceSettings.kt).
    val outputs = SpeechOutputSource.entries.filter { it != SpeechOutputSource.OnPhone || engines4PhoneVoiceOffered() }
    val picked = settings.speechOutputSource.takeIf { it in outputs } ?: SpeechOutputSource.Hermes
    Kokoro4VoiceChoice(
        stringResource(Res.string.speng_output_title),
        detail = when (picked) {
            SpeechOutputSource.Hermes -> stringResource(Res.string.speng_output_hermes_detail)
            SpeechOutputSource.Wyoming -> stringResource(Res.string.speng_output_wyoming_detail)
            SpeechOutputSource.SpeechServer -> stringResource(Res.string.port4_voice4_output_server_detail)
            // The line under it says the rest.
            SpeechOutputSource.OnPhone -> null
        },
        caption = stringResource(Res.string.kokoro4_choice_caption),
        options = kokoro4VoiceOptions(outputs),
        selected = picked,
        onSelect = { choice -> onUpdate { it.copy(speechOutputSource = choice) } },
        // Where Kokoro stands, right under This phone.
        under = { if (it == SpeechOutputSource.OnPhone) Engines4PhoneVoiceRow() },
    )
    if (settings.speechOutputSource == SpeechOutputSource.Wyoming) {
        Divider()
        SpeechTextField(
            title = stringResource(Res.string.speng_tts_address),
            detail = stringResource(Res.string.speng_address_detail, defaultAddress(gateway, WYOMING_TTS_PORT)),
            saved = settings.wyomingTtsAddress,
            placeholder = defaultAddress(gateway, WYOMING_TTS_PORT),
        ) { typed -> onUpdate { it.copy(wyomingTtsAddress = typed.trim()) } }
        Divider()
        SpeechTextField(
            title = stringResource(Res.string.speng_tts_voice),
            detail = stringResource(Res.string.speng_tts_voice_detail),
            saved = settings.wyomingTtsVoice,
            placeholder = "en_US-lessac-medium",
        ) { typed -> onUpdate { it.copy(wyomingTtsVoice = typed.trim()) } }
    }
    // An OpenAI-compatible speech server (voice4): its address, key, model and voice (Voice4SettingsRows.kt).
    if (settings.speechOutputSource == SpeechOutputSource.SpeechServer) SpeechServerRows(settings, onUpdate)
}

private fun defaultAddress(gateway: GatewayUrl?, port: Int): String =
    WyomingAddress.resolve("", gateway, port)?.toString() ?: "host:$port"

/** A text setting saved as typed, once typing rests. */
@OptIn(FlowPreview::class)
@Composable
private fun SpeechTextField(title: String, detail: String, saved: String, placeholder: String, onSave: (String) -> Unit) {
    val state = rememberTextFieldState(saved)
    val current by rememberUpdatedState(saved)
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.distinctUntilChanged().debounce(SPEECH_SETTLE_MS).collect { typed ->
            if (typed.trim() != current) save(typed)
        }
    }
    DeviceField(title, detail) {
        TextField(state, Modifier.fillMaxWidth(), placeholder = placeholder)
    }
}

/** The models this phone can write recordings down with: those here to pick from, the others to download. */
@Composable
private fun SpeechModelRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onDevice: OnDeviceSpeech) {
    val states by onDevice.states.collectAsState()
    val scope = rememberCoroutineScope()
    val unsupported = remember(onDevice) { onDevice.unsupported() }
    DevicePart(stringResource(Res.string.speng_models_title), stringResource(Res.string.speng_models_detail))
    if (unsupported != null) {
        DeviceState(
            Status.Warning,
            stringResource(
                when (unsupported) {
                    OnDeviceSpeechUnsupported.NotArm64 -> Res.string.speng_model_unsupported_arm
                    OnDeviceSpeechUnsupported.EngineMissing -> Res.string.speng_model_unsupported_engine
                },
            ),
        )
        return
    }
    var asked by remember { mutableStateOf<SpeechModelSpec?>(null) }
    var deleting by remember { mutableStateOf<SpeechModelSpec?>(null) }
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).selectableGroup()) {
        for (model in onDevice.models) {
            SpeechModelRow(
                model = model,
                state = states[model.id] ?: SpeechModelState.NotInstalled,
                inUse = settings.onDeviceSpeechModel == model.id,
                onUse = { onUpdate { it.copy(onDeviceSpeechModel = model.id) } },
                onDownload = { asked = model },
                onStop = { onDevice.cancel(model.id) },
                onDelete = { deleting = model },
            )
        }
    }
    val toDownload = asked
    Dialog(
        visible = toDownload != null,
        onDismissRequest = { asked = null },
        title = stringResource(Res.string.speng_download_title, toDownload?.label.orEmpty()),
        message = toDownload?.let { model ->
            stringResource(Res.string.speng_download_message, formatBytes(model.totalBytes), formatBytes(onDevice.freeBytes())) +
                if (onDevice.metered()) " " + stringResource(Res.string.speng_download_metered) else ""
        },
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { asked = null }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.speng_model_download), onClick = {
                toDownload?.let { model ->
                    onDevice.download(model.id)
                    onUpdate { it.copy(onDeviceSpeechModel = model.id) }
                }
                asked = null
            })
        },
    )
    val toDelete = deleting
    Dialog(
        visible = toDelete != null,
        onDismissRequest = { deleting = null },
        title = stringResource(Res.string.speng_delete_title, toDelete?.label.orEmpty()),
        message = toDelete?.let { stringResource(Res.string.speng_delete_message, formatBytes(it.totalBytes)) },
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { deleting = null }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.speng_model_delete), variant = ButtonVariant.Danger, onClick = {
                toDelete?.let { model -> scope.launch { onDevice.delete(model.id) } }
                deleting = null
            })
        },
    )
}

/** One model: while it's here, something to pick, with Delete in its menu; until then its download ([DevicePack]). */
@Composable
private fun SpeechModelRow(
    model: SpeechModelSpec,
    state: SpeechModelState,
    inUse: Boolean,
    onUse: () -> Unit,
    onDownload: () -> Unit,
    onStop: () -> Unit,
    onDelete: () -> Unit,
) {
    val about = stringResource(if (model == SpeechModelCatalogue.parakeet) Res.string.moon_device_model_parakeet else Res.string.moon_device_model_whisper)
    val pack = when (state) {
        SpeechModelState.Installed -> {
            val here = about + " " + stringResource(Res.string.moon_device_pack_here, formatBytes(model.totalBytes))
            if (!settingShown(model.label, here)) return
            val delete = stringResource(Res.string.speng_model_delete)
            DevicePick(model.label, here, picked = inUse, onPick = onUse, beside = {
                DeviceMore(model.label) { close ->
                    MenuAction(delete, Glyphs.Trash2, destructive = true, onClick = {
                        close()
                        onDelete()
                    })
                }
            })
            return
        }
        SpeechModelState.NotInstalled -> DevicePackState.Missing
        is SpeechModelState.Downloading -> DevicePackState.Coming(state.received, state.total)
        is SpeechModelState.Failed -> DevicePackState.Stopped(stringResource(kokoro4FailureText(state.problem)))
    }
    DevicePack(model.label, about, model.totalBytes, pack, onDownload, onStop, onDelete)
}

private const val SPEECH_SETTLE_MS = 500L
