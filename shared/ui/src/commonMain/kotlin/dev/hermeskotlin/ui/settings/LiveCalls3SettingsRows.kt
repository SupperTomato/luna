package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.hermeskotlin.core.phone.CallTiming
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.LiveCalls3Settings
import dev.hermeskotlin.core.settings.RunningSend
import dev.hermeskotlin.designsystem.icons.CornerDownRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat, what happens in a live call and what stays of it, after the rows that end it
 * ([LiveCallSettings]): what one adds while Hermes works, what the call screen shows and sounds like, and what goes into
 * the chat and the voice's memory. What only a phone can do is left out on the desktop. Starts with a divider.
 */
@Composable
internal fun LiveCalls3SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val s = settings.liveCalls3
    fun set(change: (LiveCalls3Settings) -> LiveCalls3Settings) = onUpdate { it.copy(liveCalls3 = change(it.liveCalls3)) }

    Divider()
    DevicePart(stringResource(Res.string.moon_device_call_works))
    val steer = stringResource(Res.string.lc3_settings_followups_steer)
    val replace = stringResource(Res.string.lc3_settings_followups_replace)
    DeviceChoice(
        title = stringResource(Res.string.lc3_settings_followups),
        detail = stringResource(Res.string.moon_device_followups_short),
        options = listOf(RunningSend.Steer, RunningSend.StopAndSend),
        picked = if (s.followUps == RunningSend.StopAndSend) RunningSend.StopAndSend else RunningSend.Steer,
        name = { if (it == RunningSend.StopAndSend) replace else steer },
        icon = Glyphs.CornerDownRight,
        full = stringResource(Res.string.lc3_settings_followups_detail),
    ) { value -> set { it.copy(followUps = value) } }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.lc3_settings_tasks),
        short = stringResource(Res.string.moon_device_tasks_short),
        full = stringResource(Res.string.lc3_settings_tasks_detail),
        checked = s.parallelTasks,
        onCheckedChange = { on -> set { it.copy(parallelTasks = on) } },
    )
    if (!isDesktop) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.lc3_settings_gap_music),
            short = stringResource(Res.string.moon_device_gap_music_short),
            full = stringResource(Res.string.lc3_settings_gap_music_detail),
            checked = s.gapMusic,
            onCheckedChange = { on -> set { it.copy(gapMusic = on) } },
        )
    }

    Divider()
    DevicePart(stringResource(Res.string.moon_device_on_call))
    DeviceSwitch(
        title = stringResource(Res.string.lc3_settings_preflight),
        short = stringResource(Res.string.moon_device_preflight_short),
        full = stringResource(Res.string.lc3_settings_preflight_detail),
        checked = s.preflight,
        onCheckedChange = { on -> set { it.copy(preflight = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.lc3_settings_visuals),
        short = stringResource(Res.string.moon_device_visuals_short),
        full = stringResource(Res.string.lc3_settings_visuals_detail),
        checked = s.showVisuals,
        onCheckedChange = { on -> set { it.copy(showVisuals = on) } },
    )
    if (!isDesktop) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.lc3_settings_captions_notification),
            short = stringResource(Res.string.moon_device_captions_short),
            full = stringResource(Res.string.lc3_settings_captions_notification_detail),
            checked = s.captionsInNotification,
            onCheckedChange = { on -> set { it.copy(captionsInNotification = on) } },
        )
    }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.lc3_settings_link_sounds),
        short = stringResource(Res.string.moon_device_link_sounds_short),
        full = stringResource(Res.string.lc3_settings_link_sounds_detail),
        checked = s.linkSounds,
        onCheckedChange = { on -> set { it.copy(linkSounds = on) } },
    )
    if (!isDesktop) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.lc3_settings_phone_calls),
            short = stringResource(Res.string.moon_device_phone_calls_short),
            full = stringResource(Res.string.lc3_settings_phone_calls_detail),
            checked = s.pauseForPhoneCalls,
            onCheckedChange = { on -> set { it.copy(pauseForPhoneCalls = on) } },
        )
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.lc3_settings_proximity),
            short = stringResource(Res.string.moon_device_proximity_short),
            full = stringResource(Res.string.lc3_settings_proximity_detail),
            checked = s.proximity,
            onCheckedChange = { on -> set { it.copy(proximity = on) } },
        )
    }

    Divider()
    DevicePart(stringResource(Res.string.moon_device_call_chat))
    DeviceSwitch(
        title = stringResource(Res.string.live_calls_settings_memory),
        short = stringResource(Res.string.moon_device_memory_short),
        full = stringResource(Res.string.live_calls_settings_memory_detail),
        checked = settings.liveCallMemory,
        onCheckedChange = { on -> onUpdate { it.copy(liveCallMemory = on) } },
        cost = stringResource(Res.string.moon_device_memory_cost),
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.lc3_settings_keep_in_chat),
        short = stringResource(Res.string.moon_device_keep_chat_short),
        full = stringResource(Res.string.lc3_settings_keep_in_chat_detail),
        checked = s.keepInChat,
        onCheckedChange = { on -> set { it.copy(keepInChat = on) } },
        cost = stringResource(Res.string.moon_device_keep_chat_cost),
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.lc3_settings_markers),
        detail = stringResource(Res.string.lc3_settings_markers_detail),
        checked = s.callMarkers,
        onCheckedChange = { on -> set { it.copy(callMarkers = on) } },
    )
    LastAgentCall()
}

/** The last call the agent placed: how long from the answer to its first words (stage names and milliseconds). */
@Composable
private fun LastAgentCall() {
    val lastCall by CallTiming.last.collectAsState()
    val timing = lastCall ?: return
    Divider()
    DeviceField(stringResource(Res.string.live_calls_settings_last_call), timing) {}
}
