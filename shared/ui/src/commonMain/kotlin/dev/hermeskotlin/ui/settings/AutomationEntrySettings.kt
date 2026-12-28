package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Phone rows for the ways in for automations (phone only), each off until turned on, since each lets
 * something outside Luna start it: the headset's voice-command button, "Ask Hermes" in the text-selection menu, the
 * ask bar other apps may open, and Tasker's action, which sends without the user seeing it.
 */
@Composable
internal fun AutomationEntrySettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port2_automation_headset),
        short = stringResource(Res.string.moon_device_headset_button_short),
        full = stringResource(Res.string.port2_automation_headset_detail),
        checked = settings.automationHeadsetButton,
        onCheckedChange = { on -> onUpdate { it.copy(automationHeadsetButton = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port2_automation_selection),
        short = stringResource(Res.string.moon_device_selection_short),
        full = stringResource(Res.string.port2_automation_selection_detail),
        checked = settings.automationSelectionMenu,
        onCheckedChange = { on -> onUpdate { it.copy(automationSelectionMenu = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port2_automation_ask_bar),
        short = stringResource(Res.string.moon_device_ask_bar_short),
        full = stringResource(Res.string.port2_automation_ask_bar_detail),
        checked = settings.automationAskBar,
        onCheckedChange = { on -> onUpdate { it.copy(automationAskBar = on) } },
        cost = stringResource(Res.string.moon_device_ask_bar_limit),
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port2_automation_tasker),
        short = stringResource(Res.string.moon_device_tasker_action_short),
        full = stringResource(Res.string.port2_automation_tasker_detail),
        checked = settings.automationTasker,
        onCheckedChange = { on -> onUpdate { it.copy(automationTasker = on) } },
        cost = stringResource(Res.string.moon_device_tasker_action_cost),
    )
}
