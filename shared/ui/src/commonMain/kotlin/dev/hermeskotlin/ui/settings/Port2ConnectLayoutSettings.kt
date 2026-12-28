package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.ui.bedside.BedsideMode
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Settings › Voice: what bedside mode (BedsideMode.kt) is, and the key that opens it, over how it behaves. */
@Composable
internal fun BedsideModeRow() {
    val title = stringResource(Res.string.port2_bedside_title)
    val detail = stringResource(Res.string.port2_bedside_detail)
    if (!settingRowShown(title, detail)) return
    Row(
        Modifier.fillMaxWidth().lunaSettingTarget(title).padding(horizontal = LunaRowInset, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LunaRowTitle(title, Theme[colors][text])
            LunaCaption(detail)
        }
        Button(stringResource(Res.string.chat_open), onClick = BedsideMode::show, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
    }
}

/** How bedside mode behaves on this device: whether the screen stays on, and whether it dims at night. */
@Composable
internal fun BedsideSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SwitchRow(
        title = stringResource(Res.string.port2_bedside_screen_on),
        detail = stringResource(Res.string.port2_bedside_screen_on_detail),
        checked = settings.bedsideKeepScreenOn,
        onCheckedChange = { on -> onUpdate { it.copy(bedsideKeepScreenOn = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port2_bedside_dim),
        detail = stringResource(Res.string.port2_bedside_dim_detail),
        checked = settings.bedsideDimAtNight,
        onCheckedChange = { on -> onUpdate { it.copy(bedsideDimAtNight = on) } },
    )
}

/** Settings › Notifications (phone): scheduled-job results from local alarms, without Notifications anywhere. Off by default. */
@Composable
internal fun CronAlarmSettingsRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port2_cron_alarms),
        detail = stringResource(Res.string.port2_cron_alarms_detail),
        checked = settings.cronAlarms,
        onCheckedChange = { on -> onUpdate { it.copy(cronAlarms = on) } },
    )
}
