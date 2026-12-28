package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat, how it listens: live words and the pause that follows them, the phone's own recognizer,
 * cutting in on this phone, and typing ending the voice chat. Then what goes with dictated messages: replies read aloud
 * and voice commands. Starts with a divider, after the rows above it.
 */
@Composable
internal fun VoiceListeningSettings(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.listen_live_words),
        short = stringResource(Res.string.moon_device_live_words_short),
        full = stringResource(Res.string.listen_live_words_detail),
        checked = settings.listenLiveWords,
        onCheckedChange = { on -> onUpdate { it.copy(listenLiveWords = on) } },
    )
    if (settings.listenLiveWords) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.listen_smart_pause),
            short = stringResource(Res.string.moon_device_smart_pause_short),
            full = stringResource(Res.string.listen_smart_pause_detail),
            checked = settings.listenSmartPause,
            onCheckedChange = { on -> onUpdate { it.copy(listenSmartPause = on) } },
        )
    }
    // Only a phone has a recognizer of its own, and only a phone listens over a reply for someone cutting in.
    if (!isDesktop) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.listen_on_device),
            short = stringResource(Res.string.moon_device_on_device_short),
            full = stringResource(Res.string.listen_on_device_detail),
            checked = settings.listenVoiceChatOnDevice,
            onCheckedChange = { on -> onUpdate { it.copy(listenVoiceChatOnDevice = on) } },
            cost = stringResource(Res.string.moon_device_on_device_limit),
        )
        Divider()
        val line = settings.listenNoiseLine > 0f
        DeviceSwitch(
            title = stringResource(Res.string.listen_cut_in),
            short = stringResource(if (line) Res.string.moon_device_cut_in_line_short else Res.string.moon_device_cut_in_short),
            full = stringResource(if (line) Res.string.listen_cut_in_detail_line else Res.string.listen_cut_in_detail),
            checked = settings.listenCutIn,
            onCheckedChange = { on -> onUpdate { it.copy(listenCutIn = on) } },
        )
    }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.listen_typing_ends),
        short = stringResource(Res.string.moon_device_typing_ends_short),
        full = stringResource(Res.string.listen_typing_ends_detail),
        checked = settings.listenTypingEndsCall,
        onCheckedChange = { on -> onUpdate { it.copy(listenTypingEndsCall = on) } },
    )
    Divider()
    DevicePart(stringResource(Res.string.moon_device_listen_dictated))
    DeviceSwitch(
        title = stringResource(Res.string.listen_read_spoken),
        short = stringResource(Res.string.moon_device_read_spoken_short),
        full = stringResource(Res.string.listen_read_spoken_detail),
        checked = settings.listenReadSpokenReplies,
        onCheckedChange = { on -> onUpdate { it.copy(listenReadSpokenReplies = on) } },
    )
    if (settings.dictation) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.listen_commands),
            short = stringResource(Res.string.moon_device_dictation_commands_short),
            full = stringResource(Res.string.listen_commands_detail),
            checked = settings.listenDictationCommands,
            onCheckedChange = { on -> onUpdate { it.copy(listenDictationCommands = on) } },
        )
    }
}
