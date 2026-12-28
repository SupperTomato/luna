package dev.hermeskotlin.ui.browser4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.SwitchRow
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Chats › A bot's browser or screen: Hermes's browser beside the chat. One switch, whether it opens by
 * itself while Hermes browses (on), and under it how the browser works in full.
 */
@Composable
internal fun Browser4SettingsSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LunaGroup(stringResource(Res.string.browser4_settings_group)) {
            SwitchRow(
                title = stringResource(Res.string.browser4_settings_auto),
                detail = stringResource(Res.string.browser4_settings_auto_detail),
                checked = settings.browserDock.autoOpen,
                onCheckedChange = { on -> onUpdate { it.copy(browserDock = it.browserDock.copy(autoOpen = on)) } },
                icon = Glyphs.Globe,
            )
        }
        Text(
            stringResource(Res.string.browser4_settings_how),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textTertiary],
            modifier = Modifier.padding(horizontal = LunaRowInset),
        )
    }
}
