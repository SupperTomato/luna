package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import dev.hermeskotlin.core.entry3.Entry3AgentSettings
import dev.hermeskotlin.core.entry3.Entry3TriggerPrompts
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.clockTime
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.EntryAutomation3CarAction
import dev.hermeskotlin.core.settings.EntryAutomation3Settings
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.icons.Car
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Timer
import dev.hermeskotlin.designsystem.icons.Zap
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.entry3.Entry3Device
import dev.hermeskotlin.ui.entry3.Entry3Phone
import dev.hermeskotlin.ui.entry3.rememberEntry3Phone
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlin.math.abs
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource

/** Whether Settings › Phone › Triggers and shortcuts is open; the settings page draws it over itself. */
internal object EntryAutomation3Nav {
    var open by mutableStateOf(false)
}

/** The row in Settings › Phone that opens [EntryAutomation3SettingsView]. Phone only. */
@Composable
internal fun EntryAutomation3SettingsEntry(settings: AppSettings) {
    if (isDesktop) return
    val own = settings.entryAutomation3
    val on = listOf(own.chargingTrigger, own.carTrigger, own.meetingTrigger, own.taskerEvents, own.agentSettings, own.floatingChat, own.chatShortcuts).count { it }
    Divider()
    NavRow(
        title = stringResource(Res.string.ea3_title),
        detail = if (on == 0) stringResource(Res.string.moon_device_triggers_entry) else stringResource(Res.string.ea3_entry_detail_on, on),
        icon = Glyphs.Zap,
        onClick = { EntryAutomation3Nav.open = true },
    )
}

/** The page, over the settings page while [EntryAutomation3Nav.open]. */
@Composable
internal fun EntryAutomation3SettingsOverlay(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!EntryAutomation3Nav.open || isDesktop) return
    PlatformBackHandler(enabled = true) { EntryAutomation3Nav.open = false }
    EntryAutomation3SettingsView(settings, onUpdate, phone = rememberEntry3Phone(), onBack = { EntryAutomation3Nav.open = false })
}

private fun (((AppSettings) -> AppSettings) -> Unit).ea3(change: (EntryAutomation3Settings) -> EntryAutomation3Settings) =
    this { it.copy(entryAutomation3 = change(it.entryAutomation3)) }

/**
 * Settings › Phone › Triggers and shortcuts: what sets Luna off by itself comes first, since only that can spend a turn
 * unasked, then the ways in (the share sheet, the launcher, widgets, the assistant), a chat over other apps, Tasker and
 * the settings Hermes may change. Stateless but for its dialogs, so previews can draw it ([phone] null says nothing of
 * permissions).
 */
@Composable
internal fun EntryAutomation3SettingsView(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    phone: Entry3Phone?,
    onBack: () -> Unit,
) {
    val own = settings.entryAutomation3
    val running = listOfNotNull(
        if (own.chargingTrigger) stringResource(Res.string.ea3_charging) else null,
        if (own.carTrigger) stringResource(Res.string.ea3_car) else null,
        if (own.meetingTrigger) stringResource(Res.string.ea3_meeting) else null,
    )
    DevicePage(
        title = stringResource(Res.string.ea3_title),
        onBack = onBack,
        state = if (running.isEmpty()) {
            stringResource(Res.string.moon_device_triggers_none)
        } else {
            stringResource(Res.string.moon_device_powers_on, running.joinToString(", "))
        },
    ) {
        LunaGroup(stringResource(Res.string.ea3_section_triggers)) { Triggers(own, onUpdate, phone) }
        LunaGroup(stringResource(Res.string.moon_device_ways_share)) { Sharing(own, onUpdate) }
        LunaGroup(stringResource(Res.string.moon_device_widgets)) { Widgets(own, onUpdate) }
        LunaGroup(stringResource(Res.string.ea3_section_assistant)) { AssistantRows(own, onUpdate, phone) }
        LunaGroup(stringResource(Res.string.ea3_section_over_apps)) { OverApps(own, onUpdate, phone) }
        LunaGroup(stringResource(Res.string.moon_device_tasker)) { TaskerRows(own, onUpdate) }
        LunaGroup(stringResource(Res.string.ea3_section_agent)) { AgentRows(settings, onUpdate) }
    }
}

/** The three triggers, each with what it still needs and does under it, then what holds for every one of them. */
@Composable
private fun Triggers(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, phone: Entry3Phone?) {
    DeviceNote(stringResource(Res.string.moon_device_triggers_short), stringResource(Res.string.ea3_triggers_note))
    ChargingTrigger(own, onUpdate)
    Divider()
    CarTrigger(own, onUpdate, phone)
    Divider()
    MeetingTrigger(own, onUpdate, phone)
    Divider()
    MinutesChoice(
        title = stringResource(Res.string.ea3_cooldown),
        detail = stringResource(Res.string.ea3_cooldown_detail),
        options = COOLDOWNS,
        minutes = own.triggerCooldownMinutes,
    ) { m -> onUpdate.ea3 { it.copy(triggerCooldownMinutes = m) } }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ea3_read_aloud),
        short = stringResource(Res.string.moon_device_triggers_aloud_short),
        full = stringResource(Res.string.ea3_read_aloud_detail),
        checked = own.triggerReadAloud,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(triggerReadAloud = on) } },
    )
}

/** The phone put on its charger at night. Its line says the hours once it's on; hours that end where they start are the whole day. */
@Composable
private fun ChargingTrigger(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    var picking by remember { mutableStateOf<Boolean?>(null) }
    QuietTimeDialog(start = picking, from = own.chargingFrom, until = own.chargingUntil, onDismiss = { picking = null }) { start, minute ->
        onUpdate.ea3 { if (start) it.copy(chargingFrom = minute) else it.copy(chargingUntil = minute) }
        picking = null
    }
    DeviceSwitch(
        title = stringResource(Res.string.ea3_charging),
        short = when {
            !own.chargingTrigger -> stringResource(Res.string.moon_device_charging_short)
            own.chargingFrom == own.chargingUntil -> stringResource(Res.string.moon_device_charging_always)
            else -> stringResource(Res.string.moon_device_charging_window, clockTime(own.chargingFrom), clockTime(own.chargingUntil))
        },
        full = stringResource(Res.string.ea3_charging_detail),
        checked = own.chargingTrigger,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(chargingTrigger = on) } },
    )
    if (!own.chargingTrigger) return
    Divider()
    TimeRow(stringResource(Res.string.ea3_charging_from), own.chargingFrom) { picking = true }
    Divider()
    TimeRow(stringResource(Res.string.ea3_charging_until), own.chargingUntil) { picking = false }
    Divider()
    PromptField(own.chargingPrompt, Entry3TriggerPrompts.CHARGING) { p -> onUpdate.ea3 { it.copy(chargingPrompt = p) } }
}

/** The car's audio connecting: a voice chat or a prompt, and which devices are the car. */
@Composable
private fun CarTrigger(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, phone: Entry3Phone?) {
    DeviceSwitch(
        title = stringResource(Res.string.ea3_car),
        short = stringResource(Res.string.moon_device_car_short),
        full = stringResource(Res.string.ea3_car_detail),
        checked = own.carTrigger,
        onCheckedChange = { on ->
            onUpdate.ea3 { it.copy(carTrigger = on) }
            // Nearby devices is asked for only when the trigger is turned on.
            if (on && phone != null && !phone.bluetoothAllowed) phone.askBluetooth()
        },
    )
    if (!own.carTrigger) return
    if (phone != null && !phone.bluetoothAllowed) {
        DeviceNeed(stringResource(Res.string.moon_device_needs_android), stringResource(Res.string.ea3_car_allow), phone::askBluetooth)
    }
    Divider()
    val actions = EntryAutomation3CarAction.entries.associateWith {
        stringResource(if (it == EntryAutomation3CarAction.VoiceChat) Res.string.ea3_car_voice else Res.string.ea3_car_prompt_action)
    }
    DeviceChoice(
        title = stringResource(Res.string.ea3_car_action),
        detail = null,
        options = EntryAutomation3CarAction.entries,
        picked = own.carAction,
        name = { actions.getValue(it) },
        icon = Glyphs.Car,
        onPick = { a -> onUpdate.ea3 { it.copy(carAction = a) } },
    )
    if (own.carAction == EntryAutomation3CarAction.VoiceChat) {
        if (phone?.overlayAllowed == true) {
            DeviceNote(stringResource(Res.string.ea3_car_voice_direct))
        } else {
            DeviceNote(stringResource(Res.string.moon_device_car_tap), stringResource(Res.string.ea3_car_voice_tap))
        }
        Divider()
        SwitchRow(
            title = stringResource(Res.string.ea3_car_end),
            detail = stringResource(Res.string.ea3_car_end_detail),
            checked = own.carEndOnDisconnect,
            onCheckedChange = { on -> onUpdate.ea3 { it.copy(carEndOnDisconnect = on) } },
        )
    } else {
        Divider()
        PromptField(own.carPrompt, Entry3TriggerPrompts.CAR) { p -> onUpdate.ea3 { it.copy(carPrompt = p) } }
    }
    Divider()
    CarDevices(own, onUpdate, phone)
}

/**
 * Which Bluetooth devices count as the car. One picked earlier that is no longer paired stays in the list, since it still
 * keeps every other device from counting.
 */
@Composable
private fun CarDevices(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, phone: Entry3Phone?) {
    val title = stringResource(Res.string.moon_device_car_devices)
    val any = stringResource(Res.string.moon_device_car_any)
    val kit = stringResource(Res.string.ea3_car_kit)
    val paired = remember(phone) { phone?.pairedDevices().orEmpty() }
    val devices = remember(paired, own.carDevices, own.carDeviceNames) {
        // The names are kept beside the addresses, one each unless two devices share a name.
        val names = if (own.carDeviceNames.size == own.carDevices.size) own.carDevices.zip(own.carDeviceNames).toMap() else emptyMap()
        val gone = own.carDevices.filter { address -> paired.none { it.address.equals(address, ignoreCase = true) } }
        paired + gone.map { Entry3Device(it, names[it] ?: it, car = false) }
    }
    if (devices.isEmpty()) {
        DeviceField(title, any) {}
        return
    }
    DeviceMany(
        title = title,
        none = any,
        options = devices.map { DeviceOption(it.address, it.name, if (it.car) kit else null) },
        picked = devices.map { it.address }.filter { address -> own.carDevices.any { it.equals(address, ignoreCase = true) } },
        onPick = { address, on ->
            val name = devices.first { it.address == address }.name
            onUpdate.ea3 {
                if (on) {
                    it.copy(carDevices = (it.carDevices + address).distinct(), carDeviceNames = (it.carDeviceNames + name).distinct())
                } else {
                    it.copy(carDevices = it.carDevices.filterNot { a -> a.equals(address, ignoreCase = true) }, carDeviceNames = it.carDeviceNames - name)
                }
            }
        },
        note = stringResource(Res.string.moon_device_car_note),
    )
}

/** An event in the phone's calendar coming to its end. */
@Composable
private fun MeetingTrigger(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, phone: Entry3Phone?) {
    DeviceSwitch(
        title = stringResource(Res.string.ea3_meeting),
        short = stringResource(Res.string.moon_device_meeting_short),
        full = stringResource(Res.string.ea3_meeting_detail),
        checked = own.meetingTrigger,
        onCheckedChange = { on ->
            onUpdate.ea3 { it.copy(meetingTrigger = on) }
            if (on && phone != null && !phone.calendarAllowed) phone.askCalendar()
        },
    )
    if (!own.meetingTrigger) return
    if (phone != null && !phone.calendarAllowed) {
        DeviceNeed(stringResource(Res.string.moon_device_needs_android), stringResource(Res.string.ea3_meeting_allow), phone::askCalendar)
    }
    Divider()
    PromptField(own.meetingPrompt, Entry3TriggerPrompts.MEETING) { p -> onUpdate.ea3 { it.copy(meetingPrompt = p) } }
}

/** What Android offers of Luna outside it: in the share sheet and on a long press of its icon. */
@Composable
private fun Sharing(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    DeviceSwitch(
        title = stringResource(Res.string.ea3_share_actions),
        short = stringResource(Res.string.moon_device_share_short),
        full = stringResource(Res.string.ea3_share_actions_detail),
        checked = own.shareQuickActions,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(shareQuickActions = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ea3_capture_shortcuts),
        short = stringResource(Res.string.moon_device_capture_short),
        full = stringResource(Res.string.ea3_capture_shortcuts_detail),
        checked = own.captureShortcuts,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(captureShortcuts = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ea3_chat_shortcuts),
        short = stringResource(Res.string.moon_device_chats_short),
        full = stringResource(Res.string.ea3_chat_shortcuts_detail),
        checked = own.chatShortcuts,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(chatShortcuts = on) } },
        cost = stringResource(Res.string.moon_device_chats_cost),
    )
}

@Composable
private fun Widgets(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    DeviceSwitch(
        title = stringResource(Res.string.ea3_widget_camera),
        short = stringResource(Res.string.moon_device_widget_camera_short),
        full = stringResource(Res.string.ea3_widget_camera_detail),
        checked = own.widgetCameraPhotos,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(widgetCameraPhotos = on) } },
    )
    Divider()
    MinutesChoice(
        title = stringResource(Res.string.ea3_bot_widget),
        detail = stringResource(Res.string.moon_device_widget_bots_short),
        full = stringResource(Res.string.ea3_bot_widget_detail),
        options = WIDGET_MINUTES,
        minutes = own.botWidgetMinutes,
    ) { m -> onUpdate.ea3 { it.copy(botWidgetMinutes = m) } }
}

/** Luna as the phone's assistant: how it opens, and what it may read of the screen. */
@Composable
private fun AssistantRows(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, phone: Entry3Phone?) {
    DeviceSwitch(
        title = stringResource(Res.string.ea3_gestures),
        short = stringResource(Res.string.moon_device_side_key_short),
        full = stringResource(Res.string.ea3_gestures_detail),
        checked = own.assistantGestures,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(assistantGestures = on) } },
    )
    if (own.assistantGestures) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.ea3_side_key_screen),
            short = stringResource(Res.string.moon_device_side_screen_short),
            full = stringResource(Res.string.ea3_side_key_screen_detail),
            checked = own.sideKeyScreen,
            onCheckedChange = { on -> onUpdate.ea3 { it.copy(sideKeyScreen = on) } },
        )
    }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ea3_panel_chips),
        short = stringResource(Res.string.moon_device_panel_short),
        full = stringResource(Res.string.ea3_panel_chips_detail),
        checked = own.panelChips,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(panelChips = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ea3_screen_privacy),
        short = stringResource(Res.string.moon_device_screen_privacy_short),
        full = stringResource(Res.string.ea3_screen_privacy_detail),
        checked = own.screenPrivacy,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(screenPrivacy = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ea3_reader),
        short = stringResource(Res.string.moon_device_reader_short),
        full = stringResource(Res.string.ea3_reader_detail),
        checked = own.screenReadFallback,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(screenReadFallback = on) } },
    )
    if (own.screenReadFallback && phone != null && !phone.readerOn) {
        DeviceNeed(stringResource(Res.string.moon_device_reader_off), stringResource(Res.string.hf5_stop_open), phone::openAccessibilitySettings)
    }
}

/** A chat that stays in view while another app is open. */
@Composable
private fun OverApps(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, phone: Entry3Phone?) {
    DeviceSwitch(
        title = stringResource(Res.string.ea3_pip),
        short = stringResource(Res.string.moon_device_pip_short),
        full = stringResource(Res.string.ea3_pip_detail),
        checked = own.pipChat,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(pipChat = on, pipOnLeave = on && it.pipOnLeave) } },
    )
    if (own.pipChat) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.ea3_pip_leave),
            short = stringResource(Res.string.moon_device_pip_leave_short),
            full = stringResource(Res.string.ea3_pip_leave_detail),
            checked = own.pipOnLeave,
            onCheckedChange = { on -> onUpdate.ea3 { it.copy(pipOnLeave = on) } },
        )
    }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ea3_floating),
        short = stringResource(Res.string.moon_device_floating_short),
        full = stringResource(Res.string.ea3_floating_detail),
        checked = own.floatingChat,
        onCheckedChange = { on ->
            onUpdate.ea3 { it.copy(floatingChat = on) }
            // Asked for only when it's turned on.
            if (on && phone != null && !phone.overlayAllowed) phone.openOverlaySettings()
        },
        cost = stringResource(Res.string.moon_device_floating_limit),
    )
    if (own.floatingChat && phone != null && !phone.overlayAllowed) {
        DeviceNeed(stringResource(Res.string.moon_device_needs_android), stringResource(Res.string.ea3_overlay_allow), phone::openOverlaySettings)
    }
}

@Composable
private fun TaskerRows(own: EntryAutomation3Settings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    DeviceSwitch(
        title = stringResource(Res.string.ea3_tasker_events),
        short = stringResource(Res.string.moon_device_tasker_short),
        full = stringResource(Res.string.ea3_tasker_events_detail),
        checked = own.taskerEvents,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(taskerEvents = on, taskerEventText = on && it.taskerEventText) } },
    )
    if (!own.taskerEvents) return
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ea3_tasker_text),
        short = stringResource(Res.string.moon_device_tasker_text_short),
        full = stringResource(Res.string.ea3_tasker_text_detail),
        checked = own.taskerEventText,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(taskerEventText = on) } },
    )
}

/** The settings Hermes may ask to change: none until one is picked from the list, and nothing without its phone tool. */
@Composable
private fun AgentRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val own = settings.entryAutomation3
    DeviceSwitch(
        title = stringResource(Res.string.ea3_agent_settings),
        short = stringResource(Res.string.moon_device_agent_short),
        full = stringResource(Res.string.ea3_agent_settings_detail),
        checked = own.agentSettings,
        onCheckedChange = { on -> onUpdate.ea3 { it.copy(agentSettings = on) } },
        cost = stringResource(Res.string.moon_device_agent_limit),
    )
    if (!own.agentSettings) return
    if (!settings.phoneTools || toolLeave(PhoneTool.LunaSettings, settings) == ToolLeave.Off) {
        DeviceNeed(stringResource(Res.string.moon_device_agent_tool_off, stringResource(PhoneTool.LunaSettings.titleRes)))
    }
    Divider()
    DeviceMany(
        title = stringResource(Res.string.moon_device_agent_pick),
        none = stringResource(Res.string.moon_device_agent_none),
        options = AGENT_OPTIONS,
        picked = own.agentSettingsKeys,
        onPick = { key, on ->
            onUpdate.ea3 { it.copy(agentSettingsKeys = if (on) (it.agentSettingsKeys + key).distinct() else it.agentSettingsKeys - key) }
        },
        note = stringResource(Res.string.moon_device_agent_note),
    )
}

/** A choice of so many minutes. A stored value that isn't one of [options] shows as the nearest. */
@Composable
private fun MinutesChoice(title: String, detail: String, options: List<Int>, minutes: Int, full: String? = null, onPick: (Int) -> Unit) {
    val names = options.associateWith { stringResource(Res.string.lc3_settings_minutes, it) }
    DeviceChoice(
        title = title,
        detail = detail,
        options = options,
        picked = options.minBy { abs(it - minutes) },
        name = { names.getValue(it) },
        icon = Glyphs.Timer,
        full = full,
        onPick = onPick,
    )
}

/** A trigger's prompt, saved a moment after typing stops; blank sends the [usual] one, which the field shows. */
@OptIn(FlowPreview::class)
@Composable
private fun PromptField(value: String, usual: String, onSave: (String) -> Unit) {
    val state = rememberTextFieldState(value)
    val saved by rememberUpdatedState(value)
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.distinctUntilChanged().debounce(PROMPT_SETTLE_MS).collect { typed ->
            if (typed != saved) save(typed)
        }
    }
    DeviceField(stringResource(Res.string.ea3_prompt), stringResource(Res.string.ea3_prompt_detail)) {
        TextField(state, Modifier.fillMaxWidth(), placeholder = usual, singleLine = false, maxLines = 6)
    }
}

/** Everything Hermes can ever ask to change, in the order Settings has it, each with the page it is on. */
private val AGENT_OPTIONS = Entry3AgentSettings.ALL.map { DeviceOption(it.key, it.title, it.section) }
private val COOLDOWNS = listOf(15, 30, 60, 120)
private val WIDGET_MINUTES = listOf(30, 60, 120)
private const val PROMPT_SETTLE_MS = 400L
