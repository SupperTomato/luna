package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.voice.listen4.Listen4Capture
import dev.hermeskotlin.core.voice.listen4.Listen4CaptureProblem
import dev.hermeskotlin.core.voice.listen4.Listen4CaptureState
import dev.hermeskotlin.core.voice.listen4.Listen4PlaybackCapture
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.rememberMicrophonePermission
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/*
 * Settings › Voice › Dictation › Other apps' audio (listen4, phone only, off by default): Android's playback capture,
 * written down on the phone, and the transcript put in a new chat only when asked.
 */

/** The phone's playback capture, when this build has one. */
@Composable
internal fun rememberListen4Capture(): Listen4PlaybackCapture? = remember {
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Listen4PlaybackCapture>() }.getOrNull()
}

/**
 * Other apps' audio, written down on the phone: the switch (off), which only allows it and says so, and while it's on
 * where it stands, Start and Stop, and the transcript with Put in a new chat and Clear.
 */
@Composable
internal fun Listen4PlaybackRows(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    capture: Listen4PlaybackCapture? = rememberListen4Capture(),
    phone: Boolean = !isDesktop,
) {
    if (!phone) return
    val on = settings.listen4.playbackCapture
    DeviceSwitch(
        title = stringResource(Res.string.listen4_playback_title),
        short = stringResource(Res.string.moon_device_playback_short),
        full = listOf(
            Res.string.listen4_playback_detail,
            Res.string.port4_polish5_l4_fact_ask,
            Res.string.port4_polish5_l4_fact_apps,
            Res.string.port4_polish5_l4_fact_local,
            Res.string.port4_polish5_l4_fact_stop,
        ).map { stringResource(it) }.joinToString(" "),
        checked = on,
        onCheckedChange = { value -> listen4Update(onUpdate) { it.copy(playbackCapture = value) } },
        // The one thing people misread: the switch itself records nothing.
        cost = stringResource(Res.string.port4_polish5_l4_switch),
    )
    if (!on) return
    Divider()
    if (capture == null || !capture.supported()) {
        DeviceState(Status.Warning, stringResource(Res.string.listen4_playback_unsupported))
        return
    }
    val now by capture.capture.collectAsState()
    Listen4CaptureRows(now, capture)
}

/** Where a capture stands, in a sentence, what was written down so far, and the keys for what can be done next. */
@Composable
private fun Listen4CaptureRows(now: Listen4Capture, capture: Listen4PlaybackCapture) {
    val microphone = rememberMicrophonePermission()
    var micRefused by remember { mutableStateOf(false) }
    val state = now.state
    val busy = state == Listen4CaptureState.Asking || state is Listen4CaptureState.Capturing || state == Listen4CaptureState.Finishing
    DeviceState(
        when {
            busy -> Status.Working
            state is Listen4CaptureState.Failed -> Status.Warning
            state == Listen4CaptureState.Done && now.transcript.isNotBlank() -> Status.Ok
            else -> Status.Neutral
        },
        listen4StatusText(now),
    )
    if (micRefused) DeviceNeed(stringResource(Res.string.listen4_capture_mic_needed))
    if (now.transcript.isNotBlank()) {
        // A recess: what was heard last is what's worth seeing as it comes, so a long transcript shows its end.
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = LunaRowInset, vertical = 4.dp)
                .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                .background(Theme[colors][well])
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            SelectionContainer {
                Text(listen4Tail(now.transcript), style = Theme[typography][body], color = Theme[colors][text], maxLines = 8, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    DeviceKeys {
        if (busy) {
            Button(stringResource(Res.string.listen4_capture_stop), onClick = capture::stop)
        } else {
            val written = now.transcript.isNotBlank()
            // Starting is the lit key until there's a transcript; then sending it on is.
            if (written) Button(stringResource(Res.string.listen4_capture_to_chat), onClick = { capture.toNewChat() })
            Button(
                stringResource(Res.string.listen4_capture_start),
                onClick = {
                    micRefused = false
                    microphone.withMicrophone(onDenied = { micRefused = true }) { capture.start() }
                },
                variant = if (written) ButtonVariant.Secondary else ButtonVariant.Primary,
            )
            if (written) Button(stringResource(Res.string.listen4_capture_clear), onClick = capture::clear, variant = ButtonVariant.Secondary)
        }
    }
}

@Composable
private fun listen4StatusText(now: Listen4Capture): String = when (val s = now.state) {
    Listen4CaptureState.Idle -> stringResource(Res.string.listen4_capture_idle)
    Listen4CaptureState.Asking -> stringResource(Res.string.listen4_capture_asking)
    is Listen4CaptureState.Capturing ->
        if (s.heardSound) stringResource(Res.string.listen4_capture_listening)
        else stringResource(Res.string.listen4_capture_silent)
    Listen4CaptureState.Finishing -> stringResource(Res.string.listen4_capture_finishing)
    Listen4CaptureState.Done ->
        if (now.transcript.isBlank()) stringResource(Res.string.listen4_capture_nothing)
        else stringResource(Res.string.listen4_capture_done)
    is Listen4CaptureState.Failed -> when (s.problem) {
        Listen4CaptureProblem.Refused -> stringResource(Res.string.listen4_capture_refused)
        Listen4CaptureProblem.NoModel -> stringResource(Res.string.listen4_capture_no_model)
        Listen4CaptureProblem.Capture -> stringResource(Res.string.listen4_capture_failed)
        Listen4CaptureProblem.Transcription -> stringResource(Res.string.listen4_capture_transcribe_failed)
    }
}

/** The last [max] characters of [transcript], from a word's start, with an ellipsis in front when cut. */
internal fun listen4Tail(transcript: String, max: Int = 600): String {
    val trimmed = transcript.trim()
    if (trimmed.length <= max) return trimmed
    val cut = trimmed.substring(trimmed.length - max)
    val start = cut.indexOf(' ').takeIf { it in 0 until 40 }?.plus(1) ?: 0
    return "…" + cut.substring(start)
}
