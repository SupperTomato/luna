package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.core.voice.engines.KokoroPack
import dev.hermeskotlin.core.voice.engines.KokoroSpeaker
import dev.hermeskotlin.core.voice.engines.KokoroState
import dev.hermeskotlin.core.voice.engines.KokoroVoice
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.voiceOutput3SampleText
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The Kokoro offline voice pack (R3-12-12): what it is and where it stands, a download asked for first (with the room it
 * takes and a word when the network is metered), then on/off, and an English and a Mandarin voice to hear and pick. Only
 * where the app has one (the `full` flavour).
 */
@Composable
internal fun ColumnScope.KokoroRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, kokoro: KokoroVoice, player: SpeechPlayer?) {
    val title = stringResource(Res.string.vo3_kokoro_title)
    val size = formatBytes(KokoroPack.totalBytes)
    val state by kokoro.state.collectAsState()
    val unsupported = remember(kokoro) { kokoro.unsupported() != null }
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val phone = settings.voiceOutput3Phone
    Divider()
    DevicePack(
        title = title,
        about = stringResource(Res.string.moon_device_kokoro_short),
        size = KokoroPack.totalBytes,
        state = when (val at = kokoro4Pack(state, unsupported)) {
            Kokoro4Pack.Missing -> DevicePackState.Missing
            Kokoro4Pack.Ready -> DevicePackState.Here
            is Kokoro4Pack.Downloading -> DevicePackState.Coming(at.done, at.total)
            is Kokoro4Pack.Failed -> DevicePackState.Stopped(stringResource(kokoro4FailureText(at.problem)))
            Kokoro4Pack.Unsupported -> DevicePackState.Never(stringResource(Res.string.vo3_kokoro_unsupported))
        },
        onDownload = { asking = true },
        onStop = kokoro::cancel,
        onDelete = { deleting = true },
        full = stringResource(Res.string.vo3_kokoro_detail, size),
    )
    if (state == KokoroState.Installed && !unsupported) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.vo3_kokoro_use),
            short = stringResource(Res.string.moon_device_kokoro_use_short),
            full = stringResource(Res.string.vo3_kokoro_use_detail),
            checked = phone.kokoro,
            onCheckedChange = { on -> onUpdate { s -> s.withVoiceOutput3Phone { it.copy(kokoro = on) } } },
        )
        if (phone.kokoro) {
            var hearing by remember { mutableStateOf<Job?>(null) }
            // One sample at a time, through the player the replies use.
            fun hear(speaker: KokoroSpeaker, through: SpeechPlayer) {
                hearing?.cancel()
                hearing = scope.launch {
                    runCatching { kokoro.speak(listOf(voiceOutput3SampleText(speaker.language) to speaker.language), through, 1f) { speaker.id } }
                }
            }
            Divider()
            KokoroSpeakerPicks(stringResource(Res.string.moon_device_kokoro_english), "en", phone.kokoroEnglishVoice, player, { speaker, through -> hear(speaker, through) }) { id ->
                onUpdate { s -> s.withVoiceOutput3Phone { it.copy(kokoroEnglishVoice = id) } }
            }
            Divider()
            KokoroSpeakerPicks(stringResource(Res.string.moon_device_kokoro_mandarin), "zh", phone.kokoroChineseVoice, player, { speaker, through -> hear(speaker, through) }) { id ->
                onUpdate { s -> s.withVoiceOutput3Phone { it.copy(kokoroChineseVoice = id) } }
            }
        }
    }
    Dialog(
        visible = asking,
        onDismissRequest = { asking = false },
        title = stringResource(Res.string.speng_download_title, title),
        message = stringResource(Res.string.speng_download_message, size, formatBytes(kokoro.freeBytes())) +
            if (kokoro.metered()) " " + stringResource(Res.string.speng_download_metered) else "",
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { asking = false }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.speng_model_download), onClick = {
                kokoro.download()
                onUpdate { s -> s.withVoiceOutput3Phone { it.copy(kokoro = true) } }
                asking = false
            })
        },
    )
    Dialog(
        visible = deleting,
        onDismissRequest = { deleting = false },
        title = stringResource(Res.string.speng_delete_title, title),
        message = stringResource(Res.string.speng_delete_message, size),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { deleting = false }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.speng_model_delete), variant = ButtonVariant.Danger, onClick = {
                scope.launch { kokoro.delete() }
                onUpdate { s -> s.withVoiceOutput3Phone { it.copy(kokoro = false) } }
                deleting = false
            })
        },
    )
}

/** Kokoro's voices for one language, each with a key that plays it; without a [player] there is none to hear. */
@Composable
private fun KokoroSpeakerPicks(
    title: String,
    language: String,
    picked: Int,
    player: SpeechPlayer?,
    onHear: (KokoroSpeaker, SpeechPlayer) -> Unit,
    onPick: (Int) -> Unit,
) {
    val hear: @Composable (KokoroSpeaker) -> Unit = { speaker ->
        if (player != null) IconButton(Glyphs.Play, contentDescription = stringResource(Res.string.vo3_voice_preview, speaker.name), onClick = { onHear(speaker, player) })
    }
    DevicePicks(
        title = title,
        options = KokoroPack.speakers.filter { it.language == language },
        picked = KokoroPack.speaker(picked, language),
        name = { it.name },
        about = { null },
        beside = hear,
        onPick = { onPick(it.id) },
    )
}
