package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat, Talk on the phone (round 4): the earphones' button starting Talk out of view, and Talk
 * reading only its own reply. Both off until turned on; phone only. They end the part on Talk and the earphones that
 * [VoiceAudioSettings] begins.
 */
@Composable
internal fun ColumnScope.TalkPhoneSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!isDesktop) TalkPhoneSettingsRowsBody(settings, onUpdate)
}

/** The rows themselves, wherever they're drawn (a snapshot on the desktop's test JVM too). */
@Composable
internal fun ColumnScope.TalkPhoneSettingsRowsBody(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port4_talk4_headset_out_of_view),
        short = stringResource(Res.string.moon_device_talk_out_short),
        full = stringResource(Res.string.port4_talk4_headset_out_of_view_detail),
        checked = settings.talkHeadsetOutOfView,
        onCheckedChange = { on -> onUpdate { it.copy(talkHeadsetOutOfView = on) } },
        cost = stringResource(Res.string.moon_device_talk_out_cost),
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port4_talk4_own_reply),
        short = stringResource(Res.string.moon_device_own_reply_short),
        full = stringResource(Res.string.port4_talk4_own_reply_detail),
        checked = settings.talkOwnReplyOnly,
        onCheckedChange = { on -> onUpdate { it.copy(talkOwnReplyOnly = on) } },
    )
}
