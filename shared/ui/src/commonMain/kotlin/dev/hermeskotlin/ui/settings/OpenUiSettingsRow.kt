package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Whether OpenUI Lang in a reply is drawn as its card. The row starts with its divider. */
@Composable
internal fun OpenUiSettingsRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    SwitchRow(
        title = stringResource(Res.string.uicards4_openui_title),
        detail = stringResource(Res.string.uicards4_openui_detail),
        checked = settings.uiCards4.openUiCards,
        onCheckedChange = { on -> onUpdate { it.copy(uiCards4 = it.uiCards4.copy(openUiCards = on)) } },
    )
}
