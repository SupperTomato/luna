package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice chat › Hermes can end the voice chat (B3-2, ui/voice/Hangup5Voice.kt): off until it has run on a
 * phone. Says what it does, which voice chats it covers, and what it needs of the gateway.
 */
@Composable
internal fun Hangup5SettingsRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val title = stringResource(Res.string.hf5_goodbye_title)
    val detail = stringResource(Res.string.hf5_goodbye_detail)
    if (!settingRowShown(title, detail)) return
    Divider()
    SwitchRow(
        title = title,
        detail = detail,
        checked = settings.handsfree5.goodbyeEnds,
        onCheckedChange = { on -> onUpdate { it.copy(handsfree5 = it.handsfree5.copy(goodbyeEnds = on)) } },
    )
}
