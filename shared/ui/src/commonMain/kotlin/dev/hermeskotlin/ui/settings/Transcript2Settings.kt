package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** What stands round a chat: the shield in its top bar, and the ticks beside it for one's own prompts. Each row starts with its divider. */
@Composable
internal fun Transcript2SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port2_settings_approval_mode_button),
        detail = stringResource(Res.string.port2_settings_approval_mode_button_detail),
        checked = settings.approvalModeButton,
        onCheckedChange = { on -> onUpdate { it.copy(approvalModeButton = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port2_settings_prompt_rail),
        detail = stringResource(Res.string.port2_settings_prompt_rail_detail),
        checked = settings.promptNavigatorRail,
        onCheckedChange = { on -> onUpdate { it.copy(promptNavigatorRail = on) } },
    )
}
