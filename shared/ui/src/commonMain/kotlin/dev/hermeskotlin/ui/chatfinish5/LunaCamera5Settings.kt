package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.runtime.Composable
import dev.hermeskotlin.designsystem.icons.Camera
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.SwitchRow
import org.jetbrains.compose.resources.stringResource

/** Settings › Chats › Composer › Sending: Luna's own camera in place of the phone's camera app (off; phones only). */
@Composable
fun ChatFinish5ComposerRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    Divider()
    SwitchRow(
        title = stringResource(Res.string.cf5_cam_setting),
        detail = stringResource(Res.string.cf5_cam_setting_detail),
        checked = settings.lunaCamera5,
        onCheckedChange = { on -> onUpdate { it.copy(lunaCamera5 = on) } },
        icon = Glyphs.Camera,
    )
}
