package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.voice.VoiceActivity
import dev.hermeskotlin.core.voice.VoiceRecorder
import dev.hermeskotlin.core.voice.handsfree.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.icons.Gauge
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.rememberMicrophonePermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Voice Match and the recorder its enrollment uses; null where this build has none. */
private class WakeListening3VoiceMatchObjects(val matcher: VoiceMatcher?, val recorder: VoiceRecorder?)

@Composable
private fun rememberVoiceMatchObjects(): WakeListening3VoiceMatchObjects = remember {
    val koin = runCatching { KoinPlatform.getKoinOrNull() }.getOrNull()
    WakeListening3VoiceMatchObjects(
        matcher = runCatching { koin?.getOrNull<VoiceMatcher>() }.getOrNull(),
        recorder = runCatching { koin?.getOrNull<VoiceRecorder>() }.getOrNull(),
    )
}

/**
 * Voice Match: on or off (off by default), its speaker model, the voice print (taught, or deleted in one tap), where it
 * checks, how strict, and why the last voice was turned away.
 */
@Composable
internal fun WakeListening3VoiceMatchRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, pack: HandsFreeModelPack?) {
    val prefs = settings.wakeListening3
    val objects = rememberVoiceMatchObjects()
    val matcher = objects.matcher
    val title = stringResource(Res.string.wl3_vm_title)
    if (pack == null || matcher == null) {
        DeviceField(title, stringResource(Res.string.wl3_models_not_in_build_vm), stringResource(Res.string.wl3_vm_detail)) {}
        return
    }
    val state by pack.state.collectAsState()
    var askDownload by remember { mutableStateOf(false) }
    DeviceSwitch(
        title = title,
        short = stringResource(Res.string.moon_device_voice_match_short),
        full = stringResource(Res.string.wl3_vm_detail),
        checked = prefs.voiceMatch,
        onCheckedChange = { on ->
            if (on && state != HandsFreePackState.Installed) askDownload = true
            else wakeListening3Update(onUpdate) { it.copy(voiceMatch = on) }
        },
        cost = stringResource(Res.string.moon_device_voice_match_cost),
    )
    WakeListening3DownloadDialog(pack, title.takeIf { askDownload }, onDismiss = { askDownload = false }) {
        pack.download()
        wakeListening3Update(onUpdate) { it.copy(voiceMatch = true) }
        askDownload = false
    }
    if (!prefs.voiceMatch) return
    Divider()
    // Until the model is here nothing else of it works, so it is all there is to see.
    if (state != HandsFreePackState.Installed) {
        SpeakerModelRow(pack, onUpdate)
        return
    }
    VoicePrintRow(matcher, objects.recorder)
    Divider()
    SwitchRow(
        title = stringResource(Res.string.wl3_vm_wake),
        detail = stringResource(Res.string.wl3_vm_wake_detail),
        checked = prefs.voiceMatchWake,
        onCheckedChange = { on -> wakeListening3Update(onUpdate) { it.copy(voiceMatchWake = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.wl3_vm_cutin),
        short = stringResource(Res.string.moon_device_voice_match_cutin_short),
        full = stringResource(Res.string.wl3_vm_cutin_detail),
        checked = prefs.voiceMatchCutIn,
        onCheckedChange = { on -> wakeListening3Update(onUpdate) { it.copy(voiceMatchCutIn = on) } },
    )
    Divider()
    val names = mapOf(
        VOICE_MATCH_THRESHOLDS[0] to stringResource(Res.string.wl3_vm_lenient),
        VOICE_MATCH_THRESHOLDS[1] to stringResource(Res.string.wl3_vm_normal),
        VOICE_MATCH_THRESHOLDS[2] to stringResource(Res.string.wl3_vm_strict),
    )
    DeviceChoice(
        title = stringResource(Res.string.wl3_vm_strictness),
        detail = stringResource(Res.string.wl3_vm_strictness_detail),
        options = VOICE_MATCH_THRESHOLDS,
        picked = VOICE_MATCH_THRESHOLDS.minByOrNull { kotlin.math.abs(it - prefs.voiceMatchThreshold) } ?: VOICE_MATCH_THRESHOLD_DEFAULT,
        name = { names.getValue(it) },
        icon = Glyphs.Gauge,
    ) { value -> wakeListening3Update(onUpdate) { it.copy(voiceMatchThreshold = value) } }
    val last by matcher.lastDecision.collectAsState()
    last?.takeIf { !it.passes }?.let { decision ->
        Divider()
        InfoRow(
            stringResource(Res.string.wl3_vm_last),
            when (decision.verdict) {
                VoiceMatchVerdict.TooShort -> stringResource(Res.string.wl3_vm_last_short)
                else -> stringResource(Res.string.wl3_vm_last_other, decision.score?.let { ((it * 100).toInt() / 100.0).toString() } ?: "–")
            },
        )
    }
    Divider()
    SpeakerModelRow(pack, onUpdate)
}

/** The model that tells voices apart; without it Voice Match goes off. */
@Composable
private fun SpeakerModelRow(pack: HandsFreeModelPack, onUpdate: ((AppSettings) -> AppSettings) -> Unit) = WakeListening3PackRow(
    pack = pack,
    title = stringResource(Res.string.wl3_vm_model),
    about = stringResource(Res.string.moon_device_model_local),
    onDeleted = { wakeListening3Update(onUpdate) { it.copy(voiceMatch = false) } },
    full = stringResource(Res.string.wl3_vm_model_detail, formatBytes(pack.spec.totalBytes)),
)

/** The voice print, with the key that teaches it. One already taught goes again in one tap: it is a small file on this phone and nothing else. */
@Composable
private fun VoicePrintRow(matcher: VoiceMatcher, recorder: VoiceRecorder?) {
    val enrolled by matcher.enrolled.collectAsState()
    var teaching by remember { mutableStateOf(false) }
    WakeTaughtRow(
        name = stringResource(Res.string.wl3_vm_print),
        state = stringResource(if (enrolled) Res.string.wl3_vm_print_set else Res.string.wl3_vm_print_none),
        taught = enrolled,
        waits = !enrolled,
    ) {
        DeviceLineKey(
            stringResource(if (enrolled) Res.string.wl3_vm_teach_again else Res.string.wl3_vm_teach),
            onClick = { teaching = true },
            lead = !enrolled,
            enabled = recorder != null,
        )
        if (enrolled) DeviceLineKey(stringResource(Res.string.wl3_vm_delete), onClick = matcher::delete)
    }
    if (teaching && recorder != null) WakeListening3EnrollSheet(matcher, recorder) { teaching = false }
}

/** Where an enrollment stands. */
private enum class EnrollStep { Ready, Listening, Saving, Done, Failed }

/**
 * Teaching Voice Match the user's voice: [VoiceMatchMath.ENROLL_SAMPLES] sentences read aloud, each recorded here and
 * kept in memory only until the voice print is made from them.
 */
@Composable
private fun WakeListening3EnrollSheet(matcher: VoiceMatcher, recorder: VoiceRecorder, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val microphone = rememberMicrophonePermission()
    val sentences = listOf(
        stringResource(Res.string.wl3_vm_sentence_1),
        stringResource(Res.string.wl3_vm_sentence_2),
        stringResource(Res.string.wl3_vm_sentence_3),
    )
    val heard = remember { mutableStateListOf<FloatArray>() }
    var step by remember { mutableStateOf(EnrollStep.Ready) }
    // The recorder has heard a voice in the sentence being read.
    var speaking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val tooShort = stringResource(Res.string.wl3_vm_too_short)
    val micNeeded = stringResource(Res.string.wl3_vm_mic_needed)
    fun record() {
        problem = null
        speaking = false
        step = EnrollStep.Listening
        scope.launch {
            try {
                val recording = recorder.record(VoiceActivity(silenceMs = 1_200, idleMs = 6_000, maxMs = 12_000), onSpeech = { speaking = true })
                // WAV: the samples after its 44-byte header. Kept in memory only.
                val samples = voiceMatchSamples(recording.bytes.copyOfRange(minOf(44, recording.bytes.size), recording.bytes.size))
                if (voiceMatchSpeechMs(samples) < VoiceMatchMath.ENROLL_MIN_SPEECH_MS) {
                    problem = tooShort
                    step = EnrollStep.Ready
                    return@launch
                }
                heard += samples
                if (heard.size < VoiceMatchMath.ENROLL_SAMPLES) {
                    step = EnrollStep.Ready
                    return@launch
                }
                step = EnrollStep.Saving
                val made = withContext(Dispatchers.Default) { matcher.enroll(heard.toList()) }
                heard.clear()
                step = if (made) EnrollStep.Done else EnrollStep.Failed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = e.message
                step = EnrollStep.Ready
            }
        }
    }
    val index = heard.size.coerceAtMost(sentences.size - 1)
    val over = step == EnrollStep.Done || step == EnrollStep.Failed
    WakeTeachSheet(
        name = stringResource(Res.string.wl3_vm_sheet_title),
        about = stringResource(Res.string.wl3_vm_sheet_detail),
        say = if (over) null else sentences[index],
        phrase = false,
        // The recordings are dropped once the print is made: all of them counted then.
        heard = if (step == EnrollStep.Done) VoiceMatchMath.ENROLL_SAMPLES else heard.size,
        times = VoiceMatchMath.ENROLL_SAMPLES,
        lesson = when {
            step != EnrollStep.Listening -> WakeLesson.Rest
            speaking -> WakeLesson.Hearing
            else -> WakeLesson.Listening
        },
        state = when (step) {
            EnrollStep.Ready -> problem ?: stringResource(Res.string.wl3_vm_say, index + 1, sentences.size)
            EnrollStep.Listening -> stringResource(Res.string.wl3_vm_listening)
            EnrollStep.Saving -> stringResource(Res.string.moon_device_teach_making)
            EnrollStep.Done -> stringResource(Res.string.wl3_vm_done)
            EnrollStep.Failed -> stringResource(Res.string.wl3_vm_failed)
        },
        onDismiss = {
            recorder.finish()
            heard.clear()
            onDismiss()
        },
        failed = step == EnrollStep.Failed,
    ) {
        when (step) {
            EnrollStep.Done -> Button(stringResource(Res.string.app_done), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            EnrollStep.Failed -> Button(stringResource(Res.string.wl3_vm_teach_again), onClick = { step = EnrollStep.Ready }, modifier = Modifier.fillMaxWidth())
            else -> Button(
                stringResource(Res.string.wl3_vm_record),
                onClick = { microphone.withMicrophone(onDenied = { problem = micNeeded }) { record() } },
                modifier = Modifier.fillMaxWidth(),
                loading = step != EnrollStep.Ready,
            )
        }
    }
}
