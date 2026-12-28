package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat › Hermes can end the voice chat (B3-2, ui/voice/Hangup5Voice.kt): off until it has run
 * on a phone. Says what it does, and on a line of its own which voice chats it covers and what it needs of the gateway.
 */
@Composable
internal fun Hangup5SettingsRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.hf5_goodbye_title),
        short = stringResource(Res.string.moon_device_goodbye_short),
        full = stringResource(Res.string.hf5_goodbye_detail),
        checked = settings.handsfree5.goodbyeEnds,
        onCheckedChange = { on -> onUpdate { it.copy(handsfree5 = it.handsfree5.copy(goodbyeEnds = on)) } },
        cost = stringResource(Res.string.moon_device_goodbye_limit),
    )
}
