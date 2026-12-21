package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import com.composables.icons.lucide.Brain
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Route
import com.composables.icons.lucide.Route
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Chats & models › Replies, round 5 (chat5): the automatic reasoning effort per turn and the provider that
 * served each reply (through Magpie's request log). Both off until turned on; each row starts with its divider.
 */
@Composable
internal fun Chat5SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    SwitchRow(
        title = stringResource(Res.string.chat5_settings_auto_effort),
        detail = stringResource(Res.string.chat5_settings_auto_effort_detail),
        checked = settings.chat5.autoEffort,
        onCheckedChange = { on -> onUpdate { it.copy(chat5 = it.chat5.copy(autoEffort = on)) } },
        icon = Lucide.Brain,
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.chat5_settings_served_by),
        detail = stringResource(Res.string.chat5_settings_served_by_detail),
        checked = settings.chat5.magpieServedBy,
        onCheckedChange = { on -> onUpdate { it.copy(chat5 = it.chat5.copy(magpieServedBy = on)) } },
        icon = Lucide.Route,
    )
}
