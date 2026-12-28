package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.VoiceInputMode
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat, its first rows: how a voice chat listens, what the voice key opens, and on a phone the
 * screen, then Talk and the earphones, which [TalkPhoneSettingsRows] carries on. What one hears of a voice chat is in
 * [Voice4ChatRows].
 */
@Composable
internal fun ColumnScope.VoiceAudioSettings(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    // The list takes its words as plain lambdas, so they are resolved first.
    val names = mapOf(
        VoiceInputMode.Automatic to stringResource(Res.string.port_voice_input_automatic),
        VoiceInputMode.PushToTalk to stringResource(Res.string.port_voice_input_push_to_talk),
        VoiceInputMode.Talk to stringResource(Res.string.port_voice_input_talk),
    )
    val short = mapOf(
        VoiceInputMode.Automatic to stringResource(Res.string.port_voice_input_automatic_detail),
        VoiceInputMode.PushToTalk to stringResource(Res.string.moon_device_input_push_short),
        VoiceInputMode.Talk to stringResource(Res.string.moon_device_input_talk_short),
    )
    val whole = mapOf(
        VoiceInputMode.PushToTalk to stringResource(Res.string.port_voice_input_push_to_talk_detail),
        VoiceInputMode.Talk to stringResource(Res.string.port_voice_input_talk_detail),
    )
    DevicePicks(
        title = stringResource(Res.string.port_voice_input),
        options = VoiceInputMode.entries,
        picked = settings.voiceInputMode,
        name = { names.getValue(it) },
        about = { short.getValue(it) },
        more = { whole[it] },
        onPick = { mode -> onUpdate { it.copy(voiceInputMode = mode) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port_voice_live_calls),
        short = stringResource(Res.string.moon_device_live_short),
        full = stringResource(Res.string.port_voice_live_calls_detail),
        checked = settings.voiceLiveCalls,
        onCheckedChange = { on -> onUpdate { it.copy(voiceLiveCalls = on) } },
    )
    if (isDesktop) return
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port_voice_keep_screen_on),
        short = stringResource(Res.string.moon_device_screen_short),
        full = stringResource(Res.string.port_voice_keep_screen_on_detail),
        checked = settings.voiceKeepScreenOn,
        onCheckedChange = { on -> onUpdate { it.copy(voiceKeepScreenOn = on) } },
    )
    Divider()
    DevicePart(stringResource(Res.string.moon_device_chat_earphones))
    DeviceSwitch(
        title = stringResource(Res.string.port_voice_headset_call_audio),
        short = stringResource(Res.string.moon_device_headset_short),
        full = stringResource(Res.string.port_voice_headset_call_audio_detail),
        checked = settings.voiceHeadsetCallAudio,
        onCheckedChange = { on -> onUpdate { it.copy(voiceHeadsetCallAudio = on) } },
    )
    Divider()
    Voice4SilentMicRow(settings, onUpdate)
    // Hands-free has no button to wait for.
    if (settings.voiceInputMode != VoiceInputMode.Automatic) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.port_voice_background_button),
            short = stringResource(Res.string.moon_device_button_short),
            full = stringResource(Res.string.port_voice_background_button_detail),
            checked = settings.voiceBackgroundButton,
            onCheckedChange = { on -> onUpdate { it.copy(voiceBackgroundButton = on) } },
        )
    }
}
