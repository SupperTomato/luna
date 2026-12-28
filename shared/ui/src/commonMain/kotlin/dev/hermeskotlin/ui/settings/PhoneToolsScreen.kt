package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.DropdownMenuPanelScope
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.phone.MINUTES_A_DAY
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.PhoneToolUse
import dev.hermeskotlin.core.phone.PhoneToolsStatus
import dev.hermeskotlin.core.phone.PhoneToolsStatus.State
import dev.hermeskotlin.core.phone.WatchedPlace
import dev.hermeskotlin.core.phone.clockTime
import dev.hermeskotlin.core.phone.enabledPhoneTools
import dev.hermeskotlin.core.phone.hasWriteConfirmation
import dev.hermeskotlin.core.phone.requiresPhoneToolPermission
import dev.hermeskotlin.core.phone.tools3.PhoneTools3
import dev.hermeskotlin.core.push.KnownPhone
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.BatteryMedium
import dev.hermeskotlin.designsystem.icons.BellDot
import dev.hermeskotlin.designsystem.icons.BellRing
import dev.hermeskotlin.designsystem.icons.CalendarDays
import dev.hermeskotlin.designsystem.icons.Camera
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.ClipboardCopy
import dev.hermeskotlin.designsystem.icons.Contact
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Flashlight
import dev.hermeskotlin.designsystem.icons.Gauge
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.HeartPulse
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.designsystem.icons.LayoutPanelTop
import dev.hermeskotlin.designsystem.icons.MapPin
import dev.hermeskotlin.designsystem.icons.MapPinned
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.Music
import dev.hermeskotlin.designsystem.icons.PhoneCall
import dev.hermeskotlin.designsystem.icons.ShieldCheck
import dev.hermeskotlin.designsystem.icons.Smartphone
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.Volume2
import dev.hermeskotlin.designsystem.icons.Wifi
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.PageRowHeight
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.components.LocalBarPlace
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.relativeTime
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.shell.opensOver
import dev.hermeskotlin.ui.windowControlsHeight
import kotlin.time.Clock
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Settings → Phone tools, over the settings page. */
@Composable
fun PhoneToolsScreen(
    onBack: () -> Unit,
    viewModel: PhoneToolsViewModel = koinViewModel(),
    accessViewModel: PhoneAccessViewModel = koinViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val phones by viewModel.phones.collectAsStateWithLifecycle()
    val places by viewModel.places.collectAsStateWithLifecycle()
    val access = rememberPhoneToolAccess()
    PlatformBackHandler(enabled = true, onBack = onBack)
    // Other phones change the list (a new one reports, one is used): fresh each time the page opens.
    LaunchedEffect(Unit) { viewModel.refreshPhones() }
    // A new access is made each time the user comes back (maybe from granting location): arm the places again.
    LaunchedEffect(access) { viewModel.refreshPlaces() }
    // Phone access (PhoneAccessSettings.kt): its pages open over this one.
    var accessPage by remember { mutableStateOf<PhoneAccessPage?>(null) }
    val kept = rememberSaveableStateHolder()
    // Settings draws the page some tools have there under this one: opened from here, this page steps aside until it
    // closes, and is found again as it was left.
    if (!isDesktop && (Messages4Nav.open || PhoneControl4Nav.open || (AntiTheftNav.open && AntiTheftNav.fromPhoneTools))) return
    accessPage?.let { page ->
        PhoneAccessPages(page, accessViewModel, access, onOpen = { accessPage = it }) {
            accessPage = if (page is PhoneAccessPage.Agent) PhoneAccessPage.Agents else null
        }
        return
    }
    kept.SaveableStateProvider("tools") {
        PhoneToolsView(
            accessSections = { PhoneAccessSectionsFor(accessViewModel) { accessPage = it } },
            settings = settings,
            status = status,
            recent = recent,
            onBack = onBack,
            onAll = viewModel::setAll,
            onTool = { tool, on ->
                viewModel.setTool(tool, on)
                // Turning on a tool that can't work yet asks for what it needs straight away.
                if (on && access.missing(tool) != null) access.request(tool)
            },
            onSetUp = viewModel::setUp,
            onPermission = viewModel::setPermission,
            phones = phones,
            onMovePhone = viewModel::movePhone,
            onRemovePhone = viewModel::removePhone,
            onUpdatePlugin = viewModel::updatePlugin,
            missing = access::missing,
            onAllow = access::request,
            optional = access::optional,
            onAllowOptional = access::requestOptional,
            places = places,
            onRemovePlace = viewModel::removePlace,
            onRings = { on ->
                viewModel.setRings(on)
                if (on && access.ringsMissing() != null) access.requestRings()
            },
            ringsMissing = access::ringsMissing,
            onAllowRings = access::requestRings,
            onRingsTalk = viewModel::setRingsTalk,
            onWatchRings = viewModel::setWatchRings,
            onQuietHours = viewModel::setQuietHours,
            onQuietFrom = viewModel::setQuietFrom,
            onQuietUntil = viewModel::setQuietUntil,
            onSettings = viewModel::update,
        )
    }
}

/** What Hermes may do with a tool: nothing, only what the user says yes to, or all of it without asking. */
internal enum class ToolLeave { Off, Asks, Allowed }

/** Where [tool] stands now. */
internal fun toolLeave(tool: PhoneTool, settings: AppSettings): ToolLeave = when {
    tool.id !in settings.phoneToolsOn -> ToolLeave.Off
    settings.requiresPhoneToolPermission(tool) -> ToolLeave.Asks
    else -> ToolLeave.Allowed
}

/**
 * What the user can choose for [tool]. One that only reads never asks. One that changes something or shows what is
 * private asks first, and goes without asking only where its approval is the user's to turn off.
 */
internal fun toolLeaves(tool: PhoneTool): List<ToolLeave> = when {
    !tool.hasWriteConfirmation -> listOf(ToolLeave.Off, ToolLeave.Allowed)
    tool.asksTitle != null -> ToolLeave.entries
    else -> listOf(ToolLeave.Off, ToolLeave.Asks)
}

/** What [tool] asks about first, where that is the user's to turn off; null for one that never asks, or can't stop asking. */
private val PhoneTool.asksTitle: StringResource?
    get() = when (this) {
        PhoneTool.Sound -> Res.string.phone_approval_sound
        PhoneTool.Alarms -> Res.string.phone_approval_alarms
        PhoneTool.Open -> Res.string.phone_approval_open
        PhoneTool.Clipboard -> Res.string.phone_approval_clipboard
        PhoneTool.Geofences -> Res.string.phone_approval_geofences
        PhoneTool.Calendar -> Res.string.phone_approval_calendar
        PhoneTool.Music -> Res.string.pt2_approval_music
        PhoneTool.Camera -> Res.string.pt2_approval_camera
        PhoneTool.Record -> Res.string.pt2_approval_record
        else -> tools3ApprovalTitle(this)
    }

/**
 * The parts of the page's list, the most used first. Every tool stands in exactly one, but [PhoneTool.CallMe]: it rings,
 * so it is with the calls.
 */
internal enum class ToolShelf(val nameRes: StringResource, val tools: List<PhoneTool>) {
    Everyday(
        Res.string.obsidian_nav_group_everyday,
        listOf(
            PhoneTool.Calendar, PhoneTool.Alarms, PhoneTool.Notify, PhoneTool.Board, PhoneTool.Open, PhoneTool.Clipboard, PhoneTool.Find,
            PhoneTool.Torch,
        ),
    ),
    You(
        Res.string.moon_device_shelf_you,
        listOf(
            PhoneTool.Location, PhoneTool.Geofences, PhoneTool.Contacts, PhoneTool.Health, PhoneTool.Photos, PhoneTool.CallLog, PhoneTool.ScreenTime,
        ),
    ),
    Messages(
        Res.string.moon_device_shelf_messages,
        listOf(PhoneTool.Messages, PhoneTool.Notifications, PhoneTool.Compose, PhoneTool.Watch, PhoneTool.OtpReveal),
    ),
    Sound(
        Res.string.moon_device_shelf_sound,
        listOf(
            PhoneTool.Sound, PhoneTool.Music, PhoneTool.Media, PhoneTool.Speak, PhoneTool.Camera, PhoneTool.Record, PhoneTool.ScreenRecord,
        ),
    ),
    Phone(
        Res.string.luna_settings_group_phone,
        listOf(PhoneTool.Battery, PhoneTool.Network, PhoneTool.Wifi, PhoneTool.Sensors, PhoneTool.Vehicle),
    ),
    Deep(
        Res.string.moon_device_shelf_deep,
        listOf(
            PhoneTool.Control, PhoneTool.ShowUi, PhoneTool.Intent, PhoneTool.LunaSettings, PhoneTool.TheftPhotos, PhoneTool.TheftLocation,
            PhoneTool.TheftAudio, PhoneTool.TheftLock, PhoneTool.TheftResponse,
        ),
    ),
}

/** Which window the quiet hours line names: none picked yet, an empty one (it starts where it ends), or a real one. */
internal enum class QuietWindow { Off, Empty, Window }

internal fun quietWindow(settings: AppSettings): QuietWindow = when {
    !settings.quietHours -> QuietWindow.Off
    settings.quietFrom == settings.quietUntil -> QuietWindow.Empty
    else -> QuietWindow.Window
}

/**
 * Behind the switch's More: what quiet hours stop, and what Do Not Disturb does to the calls without them. The calls ring
 * with no contact behind them: Android holds them back unless Luna's calls may interrupt or anyone may call, but
 * lets one through as a repeat caller (the same chat's name again within 15 minutes).
 */
@Composable
internal fun quietHoursDetail(settings: AppSettings): String {
    val window = when (quietWindow(settings)) {
        QuietWindow.Empty -> stringResource(Res.string.phone_quiet_empty, clockTime(settings.quietFrom))
        QuietWindow.Window -> stringResource(Res.string.phone_quiet_window, clockTime(settings.quietFrom), clockTime(settings.quietUntil))
        QuietWindow.Off -> stringResource(Res.string.phone_quiet_off)
    }
    return stringResource(Res.string.phone_quiet_detail, window)
}

/** Under the switch, short enough to read in passing: the hours themselves once there are any. */
@Composable
private fun quietHoursLine(settings: AppSettings): String = when (quietWindow(settings)) {
    QuietWindow.Empty -> stringResource(Res.string.phone_quiet_empty, clockTime(settings.quietFrom))
    QuietWindow.Window -> stringResource(Res.string.moon_device_from_to, clockTime(settings.quietFrom), clockTime(settings.quietUntil))
    QuietWindow.Off -> stringResource(Res.string.phone_quiet_off)
}

/**
 * The page itself, stateless so previews can draw it: a list of what Hermes can use here, each with what it may do in
 * words. A tap opens the tool's own page ([ToolPage]) over the list.
 */
@Composable
internal fun PhoneToolsView(
    settings: AppSettings,
    status: PhoneToolsStatus,
    recent: List<PhoneToolUse>,
    onBack: () -> Unit,
    onAll: (Boolean) -> Unit,
    onTool: (PhoneTool, Boolean) -> Unit,
    onSetUp: () -> Unit,
    phones: List<KnownPhone> = emptyList(),
    onMovePhone: (String, Int) -> Unit = { _, _ -> },
    onRemovePhone: (String) -> Unit = {},
    onUpdatePlugin: () -> Unit = {},
    missing: (PhoneTool) -> StringResource? = { null },
    onAllow: (PhoneTool) -> Unit = {},
    optional: (PhoneTool) -> StringResource? = { null },
    onAllowOptional: (PhoneTool) -> Unit = {},
    places: List<WatchedPlace> = emptyList(),
    onRemovePlace: (String) -> Unit = {},
    onRings: (Boolean) -> Unit = {},
    ringsMissing: () -> StringResource? = { null },
    onAllowRings: () -> Unit = {},
    onRingsTalk: (Boolean) -> Unit = {},
    onWatchRings: (Boolean) -> Unit = {},
    onQuietHours: (Boolean) -> Unit = {},
    onQuietFrom: (Int) -> Unit = {},
    onQuietUntil: (Int) -> Unit = {},
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    onPermission: (PhoneTool, Boolean) -> Unit = { _, _ -> },
    onSettings: ((AppSettings) -> AppSettings) -> Unit = {},
    accessSections: @Composable () -> Unit = {},
) {
    var removing by remember { mutableStateOf<KnownPhone?>(null) }
    // Which end of quiet hours is being picked: true for the start.
    var picking by remember { mutableStateOf<Boolean?>(null) }
    QuietTimeDialog(
        start = picking,
        from = settings.quietFrom,
        until = settings.quietUntil,
        onDismiss = { picking = null },
    ) { start, minute ->
        if (start) onQuietFrom(minute) else onQuietUntil(minute)
        picking = null
    }
    var installAsked by remember { mutableStateOf(false) }
    PluginInstallDialog(
        visible = installAsked,
        feature = stringResource(Res.string.settings_phone_tools),
        what = stringResource(Res.string.phone_install_what),
        onDismiss = { installAsked = false },
    ) {
        installAsked = false
        onAll(true)
    }
    RemovePhoneDialog(removing, onDismiss = { removing = null }) {
        onRemovePhone(it.id)
        removing = null
    }
    // Approval going off is asked first; going back on isn't.
    var unapproving by remember { mutableStateOf<PhoneTool?>(null) }
    ApprovalOffDialog(unapproving, onDismiss = { unapproving = null }) {
        // Only a tool that's on has an approval to turn off.
        if (it.id !in settings.phoneToolsOn) onTool(it, true)
        onPermission(it, false)
        unapproving = null
    }

    // The tool whose own page is open; the list keeps its place under it.
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    if (settings.phoneTools) OpenFoundTool(settings, onSettings) { opened = it.id }
    val shown = opened?.let(PhoneTool::byId)
    if (shown != null && settings.phoneTools) {
        PlatformBackHandler(enabled = true) { opened = null }
        ToolPage(
            tool = shown,
            settings = settings,
            uses = recent.filter { it.tool == shown },
            nowMillis = nowMillis,
            missing = missing,
            onAllow = { onAllow(shown) },
            optional = optional,
            onAllowOptional = { onAllowOptional(shown) },
            onPick = { leave ->
                val on = shown.id in settings.phoneToolsOn
                val asks = settings.requiresPhoneToolPermission(shown)
                when (leave) {
                    ToolLeave.Off -> if (on) onTool(shown, false)
                    ToolLeave.Asks -> {
                        if (!on) onTool(shown, true)
                        if (!asks) onPermission(shown, true)
                    }
                    ToolLeave.Allowed -> if (asks) unapproving = shown else if (!on) onTool(shown, true)
                }
            },
            onSettings = onSettings,
            onBack = { opened = null },
        )
        return
    }

    // Drawn for the search, each tool's own rows come right after it: the search knows them by this page.
    val recording = LocalLunaSettingsRecorder.current != null
    DevicePage(stringResource(Res.string.settings_phone_tools), onBack, state = phoneToolsSentence(settings, status), scroll = scroll) {
        val setUp = settings.phoneTools && status.state in setOf(State.NotInstalled, State.Failed)
        val update = status.update?.takeIf { settings.phoneTools }
        LunaGroup(null) {
            DeviceSwitch(
                title = stringResource(Res.string.phone_let_agent),
                short = stringResource(Res.string.moon_device_tools_short),
                full = stringResource(Res.string.phone_intro),
                checked = settings.phoneTools,
                // On installs code on the gateway: said first, done only once the user agrees.
                onCheckedChange = { on -> if (on) installAsked = true else onAll(false) },
            )
            if (setUp) DeviceKeys { Button(stringResource(Res.string.phone_set_up), onClick = onSetUp, size = ButtonSize.Small) }
            if (update != null) {
                Divider()
                PluginUpdateRow(update, onUpdatePlugin)
            }
        }
        if (settings.phoneTools) {
            for (shelf in ToolShelf.entries) {
                LunaGroup(stringResource(shelf.nameRes), flat = true) {
                    for (tool in shelf.tools) {
                        val leave = toolLeave(tool, settings)
                        // Only once it's on: a tool that's off needs nothing, and asking early would nag.
                        ToolRow(tool, leave, needs = if (leave == ToolLeave.Off) null else missing(tool)) { opened = tool.id }
                        if (recording) ToolOwnRows(tool, settings, onSettings)
                    }
                }
            }
            LunaGroup(stringResource(Res.string.phone_section_calls)) {
                CallRows(
                    settings = settings,
                    ringsMissing = ringsMissing,
                    onCallMe = { onTool(PhoneTool.CallMe, it) },
                    onRings = onRings,
                    onAllowRings = onAllowRings,
                    onRingsTalk = onRingsTalk,
                    onWatchRings = onWatchRings,
                    onQuietHours = onQuietHours,
                    onPickTime = { picking = it },
                )
            }
            LunaGroup(stringResource(Res.string.moon_device_in_chats)) {
                PhoneTools3ChatRow(settings, onSettings)
                PhoneContextRows(settings, onSettings)
            }
        }
        accessSections()
        // Only once the gateway knows this phone: the list is the gateway's.
        if (settings.phoneTools && status.state == State.On && phones.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LunaGroup(stringResource(Res.string.phone_section_phones), flat = true) {
                    phones.forEachIndexed { i, phone ->
                        PhoneRow(
                            phone = phone,
                            canUp = i > 0,
                            canDown = i < phones.lastIndex,
                            nowMillis = nowMillis,
                            onMove = { by -> onMovePhone(phone.id, by) },
                            onRemove = { removing = phone },
                        )
                    }
                }
                LunaCaption(stringResource(Res.string.phone_phones_note), modifier = Modifier.padding(horizontal = LunaRowInset))
            }
        }
        // Listed even with the tool off, so the user sees what would fire if it went back on.
        if (places.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LunaGroup(stringResource(PhoneTool.Geofences.titleRes), flat = true) {
                    for (place in places) PlaceRow(place, onRemove = { onRemovePlace(place.id) })
                }
                val on = PhoneTool.Geofences in settings.enabledPhoneTools()
                LunaCaption(
                    stringResource(if (on) Res.string.phone_places_note_on else Res.string.phone_places_note_off),
                    modifier = Modifier.padding(horizontal = LunaRowInset),
                )
            }
        }
        UsesGroup(recent, nowMillis)
    }
}

/**
 * The page's state in a sentence or two: how much Hermes may use here and how much of it asks, or where the gateway's
 * side stands when that is what matters.
 */
@Composable
private fun phoneToolsSentence(settings: AppSettings, status: PhoneToolsStatus): String {
    val on = settings.enabledPhoneTools()
    val steady = status.detail == null && status.state in setOf(State.Off, State.On)
    if (on.isEmpty() || !steady) return statusLine(settings, status)
    val asking = on.count { settings.requiresPhoneToolPermission(it) }
    return pluralStringResource(Res.plurals.moon_device_tools_on, on.size, on.size) + " " + when (asking) {
        0 -> stringResource(Res.string.moon_device_tools_ask_none)
        on.size -> stringResource(Res.string.moon_device_tools_ask_all)
        else -> pluralStringResource(Res.plurals.moon_device_tools_ask, asking, asking)
    }
}

/**
 * What the switch for all of them does now, or where the gateway's side stands. [PhoneToolsStatus.detail] is the
 * gateway's or the plugin setup's own message, shown as it is.
 */
@Composable
internal fun statusLine(settings: AppSettings, status: PhoneToolsStatus): String {
    if (!settings.phoneTools) return stringResource(Res.string.phone_status_off)
    val count = settings.enabledPhoneTools().size
    return when (status.state) {
        State.Off, State.On -> status.detail ?: if (count == 0) {
            stringResource(Res.string.phone_status_none)
        } else {
            pluralStringResource(Res.plurals.phone_status_count, count, count)
        }
        State.Offline -> stringResource(Res.string.phone_status_offline)
        State.Working -> status.detail ?: stringResource(Res.string.phone_status_working)
        State.NotInstalled -> stringResource(Res.string.phone_status_not_installed)
        State.Outdated -> status.update?.let {
            stringResource(Res.string.phone_status_outdated, it.installed, it.available)
        } ?: stringResource(Res.string.phone_status_too_old)
        State.Failed -> status.detail ?: stringResource(Res.string.phone_status_refused)
    }
}

/**
 * A tool on the list: its mark, its name and what Hermes may do with it, or what Android still keeps from it. The moon at
 * the end repeats it: dark when off, half when it asks, full when it runs, copper when it waits for the user.
 */
@Composable
private fun ToolRow(tool: PhoneTool, leave: ToolLeave, needs: StringResource?, onOpen: () -> Unit) {
    val title = stringResource(tool.titleRes)
    val said = stringResource(
        needs ?: when (leave) {
            ToolLeave.Off -> Res.string.moon_device_leave_off
            ToolLeave.Asks -> if (PhoneTools3.alwaysAsks(tool)) Res.string.moon_device_state_always else Res.string.moon_device_state_asks
            ToolLeave.Allowed -> Res.string.moon_device_leave_allowed
        },
    )
    if (!settingRowShown(title, said, stringResource(tool.detailRes))) return
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .lunaSettingTarget(title)
            .handCursor()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LunaIconTile(tool.icon, lead = leave != ToolLeave.Off)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            LunaRowTitle(title, Theme[colors][text])
            Text(said, style = Theme[typography][bodySmall], color = if (needs != null) PhaseTone.NeedsYou.color() else Theme[colors][textTertiary])
        }
        PhaseMark(
            lit = when {
                needs != null || leave == ToolLeave.Allowed -> 1f
                leave == ToolLeave.Asks -> 0.5f
                else -> 0f
            },
            tone = if (needs != null) PhaseTone.NeedsYou else PhaseTone.Lit,
        )
    }
}

/**
 * One tool by itself: what it does, what Android still keeps from it, what Hermes may do with it as a list to pick from,
 * the tool's own options, and when it was used.
 */
@Composable
private fun ToolPage(
    tool: PhoneTool,
    settings: AppSettings,
    uses: List<PhoneToolUse>,
    nowMillis: Long,
    missing: (PhoneTool) -> StringResource?,
    onAllow: () -> Unit,
    optional: (PhoneTool) -> StringResource?,
    onAllowOptional: () -> Unit,
    onPick: (ToolLeave) -> Unit,
    onSettings: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val now = toolLeave(tool, settings)
    val on = now != ToolLeave.Off
    val needs = if (on) missing(tool) else null
    // Offered, never asked: only a tap on its key asks Android for it.
    val more = if (on && needs == null) optional(tool) else null
    DevicePage(stringResource(tool.titleRes), onBack) {
        LunaCaption(stringResource(tool.detailRes), modifier = Modifier.padding(horizontal = LunaRowInset))
        if (needs != null) LunaGroup(null) { DeviceNeed(stringResource(needs), stringResource(Res.string.phone_allow), onAllow, lead = true) }
        LunaGroup(null, Modifier.selectableGroup()) {
            // What is stored always shows, also where it could no longer be picked.
            val leaves = toolLeaves(tool).let { if (now in it) it else it + now }
            leaves.forEachIndexed { i, leave ->
                if (i > 0) Divider()
                val asks = tool.asksTitle
                DevicePick(
                    title = stringResource(
                        when (leave) {
                            ToolLeave.Off -> Res.string.moon_device_leave_off
                            ToolLeave.Asks -> if (PhoneTools3.alwaysAsks(tool)) Res.string.moon_device_leave_always else Res.string.moon_device_leave_ask
                            ToolLeave.Allowed -> Res.string.moon_device_leave_allowed
                        },
                    ),
                    detail = stringResource(
                        when (leave) {
                            ToolLeave.Off -> Res.string.moon_device_leave_off_detail
                            ToolLeave.Asks -> asks ?: Res.string.moon_device_leave_ask_detail
                            ToolLeave.Allowed -> when {
                                !tool.hasWriteConfirmation -> Res.string.moon_device_leave_allowed_detail
                                tool in OPENS_APPS -> Res.string.moon_device_leave_open_detail
                                else -> Res.string.moon_device_leave_unlocked_detail
                            }
                        },
                    ),
                    picked = leave == now,
                    onPick = { onPick(leave) },
                    modifier = Modifier.lunaSettingTarget(asks?.takeIf { leave == ToolLeave.Asks }?.let { stringResource(it) }),
                )
            }
        }
        if (on) {
            val leads = toolHasOwnPage(tool)
            LunaGroup(if (leads) null else stringResource(Res.string.port4_chatnav4_filter_options), flat = leads) {
                PhoneTools3ToolRows(tool, settings, onSettings)
                if (more != null) ActionRow(stringResource(more), Glyphs.ShieldCheck, onAllowOptional)
            }
        }
        UsesGroup(uses, nowMillis)
    }
}

/** Android starts another app only while Luna is in front: without asking, these run only then. */
private val OPENS_APPS = setOf(PhoneTool.Open, PhoneTool.Alarms, PhoneTool.Music, PhoneTool.Camera, PhoneTool.Record)

/** The rows only [tool]'s own page has, for the search to learn. */
@Composable
private fun ToolOwnRows(tool: PhoneTool, settings: AppSettings, onSettings: ((AppSettings) -> AppSettings) -> Unit) {
    if (tool.hasWriteConfirmation) PhoneToolPermissionRow(tool, settings) { _, _ -> }
    if (tool.id in settings.phoneToolsOn) PhoneTools3ToolRows(tool, settings, onSettings)
}

/**
 * Opens the tool whose own page has the row a search result asked for: each tool's rows are drawn once, unseen, to say
 * their titles. Nothing when the row stands on the list itself.
 */
@Composable
private fun OpenFoundTool(settings: AppSettings, onSettings: ((AppSettings) -> AppSettings) -> Unit, onOpen: (PhoneTool) -> Unit) {
    val target = LocalLunaSettingsTarget.current ?: return
    // The search's own drawing of the page has nowhere to go.
    if (LocalLunaSettingsRecorder.current != null) return
    var looking by rememberSaveable(target.id) { mutableStateOf(true) }
    if (!looking) return
    val said = remember(target.id) { PhoneTool.entries.associateWith { LunaSettingsRecorder() } }
    for ((tool, recorder) in said) {
        LunaSettingsIndex(recorder, listOf(LunaSettingsPage.PhoneTools)) { ToolOwnRows(tool, settings, onSettings) }
    }
    LaunchedEffect(target.id) {
        val tool = withTimeoutOrNull(FIND_TOOL_MS) {
            snapshotFlow { said.entries.firstOrNull { (_, recorder) -> recorder.rows().any { it.second == target.title } }?.key }.filterNotNull().first()
        }
        looking = false
        if (tool != null) onOpen(tool)
    }
}

/** How long a tool's rows get to say their titles: they do within a frame or two. */
private const val FIND_TOOL_MS = 1_000L

/** What rings this phone: Hermes calling, an approval or a question, and the hours in which nothing does. */
@Composable
private fun CallRows(
    settings: AppSettings,
    ringsMissing: () -> StringResource?,
    onCallMe: (Boolean) -> Unit,
    onRings: (Boolean) -> Unit,
    onAllowRings: () -> Unit,
    onRingsTalk: (Boolean) -> Unit,
    onWatchRings: (Boolean) -> Unit,
    onQuietHours: (Boolean) -> Unit,
    onPickTime: (Boolean) -> Unit,
) {
    val callsMe = PhoneTool.CallMe.id in settings.phoneToolsOn
    DeviceSwitch(
        title = stringResource(PhoneTool.CallMe.titleRes),
        short = stringResource(Res.string.moon_device_call_me_short),
        full = stringResource(PhoneTool.CallMe.detailRes),
        checked = callsMe,
        onCheckedChange = onCallMe,
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.phone_rings_title),
        short = stringResource(Res.string.moon_device_rings_short),
        full = stringResource(Res.string.phone_rings_detail),
        checked = settings.phoneRings,
        onCheckedChange = onRings,
    )
    if (!settings.phoneRings && !callsMe) return
    // One line for both: they ring the same way.
    ringsMissing()?.let { needs ->
        Divider()
        DeviceNeed(stringResource(needs), stringResource(Res.string.phone_allow), onAllowRings)
    }
    if (settings.phoneRings) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.phone_rings_talk_title),
            short = stringResource(Res.string.moon_device_rings_talk_short),
            full = stringResource(Res.string.phone_rings_talk_detail),
            checked = settings.phoneRingsTalk,
            onCheckedChange = onRingsTalk,
        )
    }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.phone_watch_rings_title),
        short = stringResource(Res.string.moon_device_watch_rings_short),
        full = stringResource(Res.string.phone_watch_rings_detail),
        checked = settings.watchRings,
        onCheckedChange = onWatchRings,
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.phone_quiet_title),
        short = quietHoursLine(settings),
        full = quietHoursDetail(settings),
        checked = settings.quietHours,
        onCheckedChange = onQuietHours,
    )
    if (settings.quietHours) {
        Divider()
        TimeRow(stringResource(Res.string.phone_quiet_starts), settings.quietFrom) { onPickTime(true) }
        Divider()
        TimeRow(stringResource(Res.string.phone_quiet_ends), settings.quietUntil) { onPickTime(false) }
    }
}

/** One phone the gateway knows: what it has on and when it was used. Its menu moves it in the order, or forgets it. */
@Composable
private fun PhoneRow(
    phone: KnownPhone,
    canUp: Boolean,
    canDown: Boolean,
    nowMillis: Long,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    DeviceThing(Glyphs.Smartphone, phone.name, phoneDetail(phone, nowMillis), lead = phone.me) {
        // This phone goes away by turning phone tools off; removing it here would only last until its next report.
        if (canUp || canDown || !phone.me) {
            DeviceMore(phone.name) { close ->
                if (canUp) MenuAction(stringResource(Res.string.phone_move_up, phone.name), Glyphs.ChevronUp, onClick = { close(); onMove(-1) })
                if (canDown) MenuAction(stringResource(Res.string.phone_move_down, phone.name), Glyphs.ChevronDown, onClick = { close(); onMove(1) })
                if (!phone.me) {
                    MenuAction(stringResource(Res.string.phone_remove, phone.name), Glyphs.Trash2, destructive = true, onClick = { close(); onRemove() })
                }
            }
        }
    }
}

/** A place the phone watches: what fires it, the message it sends, and a remove button. Removing needs no question. */
@Composable
private fun PlaceRow(place: WatchedPlace, onRemove: () -> Unit) {
    val event = if (place.arriving) Res.string.moon_device_place_arriving else Res.string.moon_device_place_leaving
    val chat = place.chatTitle?.takeIf { it.isNotBlank() }
    DeviceThing(
        Glyphs.MapPinned,
        stringResource(event, place.name, place.radiusMeters),
        if (chat != null) stringResource(Res.string.phone_place_sends_to, chat, place.message) else stringResource(Res.string.phone_place_sends, place.message),
        detailLines = 3,
    ) {
        IconButton(Glyphs.Trash2, stringResource(Res.string.phone_place_stop, place.name), onClick = onRemove)
    }
}

/** "This phone, 3 tools on, used 2h ago". */
@Composable
private fun phoneDetail(phone: KnownPhone, nowMillis: Long): String {
    val count = phone.tools.size
    val tools = if (count == 0) {
        stringResource(Res.string.phone_no_tools)
    } else {
        pluralStringResource(Res.plurals.phone_tools_on, count, count)
    }
    val used = phone.used > 0
    val at = if (used) phone.used else phone.seen
    // The compact age ("2h") stays as it is in every language; "now" is its word for under a minute.
    val age = if (at > 0) relativeTime(at.toDouble(), nowMillis) else null
    val last = when {
        age == null -> null
        age == "now" -> stringResource(if (used) Res.string.moon_device_used_now else Res.string.moon_device_seen_now)
        else -> stringResource(if (used) Res.string.moon_device_used_ago else Res.string.moon_device_seen_ago, age)
    }
    val me = if (phone.me) stringResource(Res.string.luna_settings_group_phone) else null
    return listOfNotNull(me, tools, last).joinToString(", ")
}

/** Asks before forgetting [phone] on the gateway. */
@Composable
private fun RemovePhoneDialog(phone: KnownPhone?, onDismiss: () -> Unit, onRemove: (KnownPhone) -> Unit) {
    // Kept while the dialog fades out, so its text doesn't go blank first.
    var shown by remember { mutableStateOf(phone) }
    if (phone != null) shown = phone
    val p = shown ?: return
    Dialog(
        visible = phone != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.phone_remove_title, p.name),
        message = stringResource(Res.string.phone_remove_message),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.common_remove), onClick = { onRemove(p) }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
}

/** One end of a span of hours: tapping it opens [QuietTimeDialog]. */
@Composable
internal fun TimeRow(title: String, minuteOfDay: Int, onClick: () -> Unit) = LunaValueRow(title, null, clockTime(minuteOfDay), onClick)

/**
 * Picks the [start] (true) or end of quiet hours, now [from] and [until]: hours by one, minutes by five, both
 * wrapping.
 */
@Composable
internal fun QuietTimeDialog(start: Boolean?, from: Int, until: Int, onDismiss: () -> Unit, onSet: (Boolean, Int) -> Unit) {
    // Kept while the dialog fades out, so its title and time don't change first.
    var shown by remember { mutableStateOf(start) }
    if (start != null) shown = start
    val s = shown ?: return
    // Fresh each time it opens, and left as it was while it closes.
    var minute by remember { mutableStateOf(if (s) from else until) }
    var open by remember { mutableStateOf(false) }
    if (start != null && !open) minute = if (start) from else until
    open = start != null
    Dialog(
        visible = start != null,
        onDismissRequest = onDismiss,
        title = stringResource(if (s) Res.string.phone_quiet_start_title else Res.string.phone_quiet_end_title),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            // A second tap while it fades out sets nothing.
            Button(stringResource(Res.string.phone_quiet_set), onClick = { if (start != null) onSet(s, minute) }, size = ButtonSize.Small)
        },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            TimeStepper(minute / 60, Res.string.phone_later_hour, Res.string.phone_earlier_hour) { by ->
                minute = (minute + by * 60).mod(MINUTES_A_DAY)
            }
            Text(":", style = Theme[typography][display], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = 8.dp))
            TimeStepper(minute % 60, Res.string.phone_later_minutes, Res.string.phone_earlier_minutes) { by ->
                minute = minute / 60 * 60 + (minute % 60 + by * 5).mod(60)
            }
        }
    }
}

@Composable
private fun TimeStepper(value: Int, later: StringResource, earlier: StringResource, onStep: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(Glyphs.ChevronUp, stringResource(later), onClick = { onStep(1) })
        Text(value.toString().padStart(2, '0'), style = Theme[typography][display], color = Theme[colors][text])
        IconButton(Glyphs.ChevronDown, stringResource(earlier), onClick = { onStep(-1) })
    }
}

/** What Hermes used here lately, when on the left; a call that failed says why, in the tool's own words to the agent. */
@Composable
private fun UsesGroup(uses: List<PhoneToolUse>, nowMillis: Long) {
    LunaGroup(stringResource(Res.string.phone_section_used), flat = true) {
        for (use in uses) {
            LedgerRow(
                time = ledgerTime(use.atMillis / 1000.0, nowMillis),
                title = stringResource(use.tool.titleRes),
                detail = use.error,
                detailColor = Theme[colors][danger],
                detailLines = 3,
                gutter = LunaRowInset,
            )
        }
    }
}

/** A row that opens a page: its mark, a title and [detail] under it. */
@Composable
internal fun NavRow(title: String, detail: String, icon: ImageVector, onClick: () -> Unit, detailLines: Int = Int.MAX_VALUE) {
    if (!settingRowShown(title, detail)) return
    val luna = LocalLunaSettingsLook.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).lunaSettingTarget(title).handCursor().clickable(role = Role.Button, onClick = onClick).padding(horizontal = LunaRowInset, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            LunaRowTitle(title, Theme[colors][text])
            // In Settings a link's line is at most two lines, the rest behind More.
            if (luna) LunaCaption(detail, modifier = Modifier) else Text(
                detail,
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                maxLines = detailLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The tool's name by its switch, in the app's language. [PhoneTool.title] is the English one the agent is told. */
internal val PhoneTool.titleRes: StringResource
    get() = when (this) {
        PhoneTool.Battery -> Res.string.phone_tool_battery
        PhoneTool.Network -> Res.string.phone_tool_network
        PhoneTool.Sound -> Res.string.phone_tool_sound
        PhoneTool.Alarms -> Res.string.phone_tool_alarms
        PhoneTool.Torch -> Res.string.gwadmin_phone_tool_torch
        PhoneTool.Find -> Res.string.gwadmin_phone_tool_find
        PhoneTool.ScreenTime -> Res.string.phone_tool_screen_time
        PhoneTool.Open -> Res.string.phone_tool_open
        PhoneTool.Clipboard -> Res.string.phone_tool_clipboard
        PhoneTool.Location -> Res.string.phone_tool_location
        PhoneTool.Geofences -> Res.string.phone_tool_geofences
        PhoneTool.Calendar -> Res.string.phone_tool_calendar
        PhoneTool.Contacts -> Res.string.phone_tool_contacts
        PhoneTool.Health -> Res.string.phone_tool_health
        PhoneTool.Notify -> Res.string.pt2_tool_notify
        PhoneTool.Music -> Res.string.pt2_tool_music
        PhoneTool.Camera -> Res.string.pt2_tool_camera
        PhoneTool.Record -> Res.string.pt2_tool_record
        PhoneTool.Sensors -> Res.string.pt2_tool_sensors
        PhoneTool.ShowUi -> Res.string.phone_tool_show_ui
        PhoneTool.CallMe -> Res.string.phone_tool_call_me
        else -> tools3TitleRes
    }

/** What the tool does, at the head of its page. */
internal val PhoneTool.detailRes: StringResource
    get() = when (this) {
        PhoneTool.Battery -> Res.string.phone_tool_battery_detail
        PhoneTool.Network -> Res.string.phone_tool_network_detail
        PhoneTool.Sound -> Res.string.phone_tool_sound_detail
        PhoneTool.Alarms -> Res.string.phone_tool_alarms_detail
        PhoneTool.Torch -> Res.string.gwadmin_phone_tool_torch_detail
        PhoneTool.Find -> Res.string.gwadmin_phone_tool_find_detail
        PhoneTool.ScreenTime -> Res.string.phone_tool_screen_time_detail
        PhoneTool.Open -> Res.string.phone_tool_open_detail
        PhoneTool.Clipboard -> Res.string.phone_tool_clipboard_detail
        PhoneTool.Location -> Res.string.phone_tool_location_detail
        PhoneTool.Geofences -> Res.string.phone_tool_geofences_detail
        PhoneTool.Calendar -> Res.string.phone_tool_calendar_detail
        PhoneTool.Contacts -> Res.string.phone_tool_contacts_detail
        PhoneTool.Health -> Res.string.phone_tool_health_detail
        PhoneTool.Notify -> Res.string.pt2_tool_notify_detail
        PhoneTool.Music -> Res.string.pt2_tool_music_detail
        PhoneTool.Camera -> Res.string.pt2_tool_camera_detail
        PhoneTool.Record -> Res.string.pt2_tool_record_detail
        PhoneTool.Sensors -> Res.string.pt2_tool_sensors_detail
        PhoneTool.ShowUi -> Res.string.phone_tool_show_ui_detail
        PhoneTool.CallMe -> Res.string.phone_tool_call_me_detail
        else -> tools3DetailRes
    }

internal val PhoneTool.icon: ImageVector
    get() = when (this) {
        PhoneTool.Battery -> Glyphs.BatteryMedium
        PhoneTool.Network -> Glyphs.Wifi
        PhoneTool.Sound -> Glyphs.Volume2
        PhoneTool.Alarms -> Glyphs.AlarmClock
        PhoneTool.Torch -> Glyphs.Flashlight
        PhoneTool.Find -> Glyphs.BellRing
        PhoneTool.ScreenTime -> Glyphs.Hourglass
        PhoneTool.Open -> Glyphs.ExternalLink
        PhoneTool.Clipboard -> Glyphs.ClipboardCopy
        PhoneTool.Location -> Glyphs.MapPin
        PhoneTool.Geofences -> Glyphs.MapPinned
        PhoneTool.Calendar -> Glyphs.CalendarDays
        PhoneTool.Contacts -> Glyphs.Contact
        PhoneTool.Health -> Glyphs.HeartPulse
        PhoneTool.Notify -> Glyphs.BellDot
        PhoneTool.Music -> Glyphs.Music
        PhoneTool.Camera -> Glyphs.Camera
        PhoneTool.Record -> Glyphs.Mic
        PhoneTool.Sensors -> Glyphs.Gauge
        PhoneTool.ShowUi -> Glyphs.LayoutPanelTop
        PhoneTool.CallMe -> Glyphs.PhoneCall
        else -> tools3Icon
    }

/*
 * The rows the pages about this phone, voice and notifications share, where the settings kit (LunaSettingsLook.kt) has
 * none: a page that says its state in a sentence, a switch and a choice that say one thing and keep the rest behind More,
 * and a line for what still waits for the user.
 */

/**
 * A page of its own over Settings: its name, the [state] it is in said in a sentence, then its groups one under another.
 * Its rows look as they do in Settings wherever the page is opened from. With [scroll] null the content has the rest of
 * the height to itself, for an empty page's words.
 */
@Composable
internal fun DevicePage(
    title: String,
    onBack: () -> Unit,
    state: String? = null,
    scroll: ScrollState? = rememberScrollState(),
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) = LunaSettingsLook(LocalLunaSettingsTarget.current) {
    Box(
        Modifier.fillMaxSize().background(Theme[colors][background]).halo().opensOver().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            LunaPageHead(title, onBack.takeUnless { LocalBarPlace.current }, subtitle = state, large = false, actions = actions)
            if (scroll == null) {
                Box(Modifier.fillMaxWidth().weight(1f)) { content() }
            } else {
                Column(Modifier.fillMaxWidth().weight(1f).fadeWhereMore(scroll).verticalScroll(scroll).padding(start = PageCardSide, end = PageCardSide, top = 6.dp, bottom = 32.dp)) {
                    LunaStack(content = content)
                }
            }
        }
        if (scroll != null) {
            VerticalScrollbar(scroll, Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = windowControlsHeight() + 4.dp, bottom = 4.dp, end = 2.dp))
        }
    }
}

/**
 * What a row says under its title: one [short] sentence, what it costs on a line of its own, and More for the [full]
 * text, which then stands in the sentence's place.
 */
@Composable
internal fun DeviceWords(short: String, full: String? = null, cost: String? = null) {
    var open by remember(full) { mutableStateOf(false) }
    Text(if (open && full != null) full else short, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    if (cost != null) Text(cost, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    if (full == null) return
    Text(
        stringResource(if (open) Res.string.luna_settings_less else Res.string.luna_settings_more),
        style = Theme[typography][label],
        color = Theme[colors][textSecondary],
        // The press shows a little past the word on every side, the word itself level with the sentence.
        modifier = Modifier
            .offset(x = (-8).dp)
            .clip(RoundedCornerShape(Theme[radii][radiusXSmall]))
            .handCursor()
            .clickable(role = Role.Button) { open = !open }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

/** What a page is about, over its groups: one sentence on the page's margin, the rest behind More. */
@Composable
internal fun DeviceIntro(short: String, full: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset)) { DeviceWords(short, full) }
}

/**
 * What something [does] and what [stops] it, for what acts on the phone or listens to it: one under the other, and beside
 * each other only where both columns still hold a sentence without breaking it up.
 */
@Composable
internal fun DeviceTwoSides(does: String, stops: String) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset)) {
        val doing = stringResource(Res.string.moon_device_does)
        val stopping = stringResource(Res.string.moon_device_stops)
        if (maxWidth >= TWO_SIDES_FROM * LocalDensity.current.fontScale) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                DeviceSide(doing, does, Modifier.weight(1f))
                DeviceSide(stopping, stops, Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DeviceSide(doing, does)
                DeviceSide(stopping, stops)
            }
        }
    }
}

/** The narrowest width, at the normal text size, in which two columns of sentences still read well: some 40 letters each. */
private val TWO_SIDES_FROM = 560.dp

@Composable
private fun DeviceSide(name: String, words: String, modifier: Modifier = Modifier) {
    // Named quietly: the serif is for the parts of the page under it.
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, style = Theme[typography][bodySmall], color = Theme[colors][text], modifier = Modifier.semantics { heading() })
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
}

/** Something on a list that has a key or a menu of its own at the [end]: its mark, its name and a quiet line. */
@Composable
internal fun DeviceThing(
    icon: ImageVector,
    title: String,
    detail: String?,
    lead: Boolean = false,
    detailLines: Int = Int.MAX_VALUE,
    end: @Composable () -> Unit = {},
) {
    // No room after the end: a key brings its own, so its glyph stands on the margin.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(start = LunaRowInset, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LunaIconTile(icon, lead)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][text])
            if (detail != null) {
                Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = detailLines, overflow = TextOverflow.Ellipsis)
            }
        }
        end()
    }
}

/** A line of a ledger that is more than a title: when, in the column a [LedgerRow] has for it, and [content] beside it. */
@Composable
internal fun DeviceEntry(time: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 11.dp)) {
        Text(
            time,
            style = Theme[typography][caption].copy(lineHeight = 22.sp),
            color = Theme[colors][textMuted],
            singleLine = true,
            overflow = TextOverflow.Clip,
            modifier = Modifier.width(ledgerTimeWidth()),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp), content = content)
    }
}

/**
 * The quiet line that ends a [DeviceEntry], with the [keys] for it. A key brings its own room, so the last one reaches into
 * the pane's inset and its glyph stands on the margin.
 */
@Composable
internal fun DeviceEntryFoot(words: String, alert: Boolean = false, keys: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][if (alert) danger else textTertiary], modifier = Modifier.weight(1f))
        Row(Modifier.offset(x = LunaRowInset), verticalAlignment = Alignment.CenterVertically, content = keys)
    }
}

/** A switch that says in one [short] sentence what it does ([DeviceWords]). The whole row toggles; the search knows the [full] text too. */
@Composable
internal fun DeviceSwitch(
    title: String,
    short: String,
    full: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    cost: String? = null,
    enabled: Boolean = true,
) {
    if (!settingRowShown(title, short, full, cost)) return
    Row(
        Modifier
            .fillMaxWidth()
            .lunaSettingTarget(title)
            .heightIn(min = PageRowHeight)
            .handCursor(enabled)
            .alpha(if (enabled) 1f else 0.45f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = LunaRowInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            LunaRowTitle(title, Theme[colors][text])
            DeviceWords(short, full, cost)
        }
        Switch(checked)
    }
}

/** A switch for one of several with a [World] of its own, a bot or a gateway: its world, its name and a quiet line. */
@Composable
internal fun DeviceWorldSwitch(name: String, detail: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit, seed: String = name) {
    if (!settingRowShown(name, detail)) return
    Row(
        Modifier
            .fillMaxWidth()
            .lunaSettingTarget(name)
            .heightIn(min = PageRowHeight)
            .handCursor()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = LunaRowInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(seed, size = LunaMarkColumn)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            LunaRowTitle(name, Theme[colors][text])
            if (detail != null) LunaCaption(detail)
        }
        Switch(checked)
    }
}

/** A setting whose control is too wide for the end of its row: its name, one [short] sentence ([DeviceWords]), the [control] under them. */
@Composable
internal fun DeviceField(title: String, short: String?, full: String? = null, control: @Composable () -> Unit) {
    if (!settingRowShown(title, short, full)) return
    Column(Modifier.fillMaxWidth().lunaSettingTarget(title).padding(horizontal = LunaRowInset, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            LunaRowTitle(title, Theme[colors][text])
            if (short != null) DeviceWords(short, full)
        }
        control()
    }
}

/** The name of the rows under it, where a pane holds more than one kind, with a sentence on them ([DeviceWords]). */
@Composable
internal fun DevicePart(title: String, short: String? = null, full: String? = null) {
    if (settingRowShown(title, short, full)) DevicePartName(title, short, full, Modifier.lunaSettingTarget(title).padding(top = 14.dp))
}

@Composable
private fun DevicePartName(title: String, short: String?, full: String?, modifier: Modifier) {
    val tags = LocalLunaSettingsTags.current[title].orEmpty()
    Column(modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(title, style = Theme[typography][eyebrow], color = Theme[colors][textSecondary], modifier = Modifier.semantics { heading() })
            for (tag in LunaSettingsTag.entries.filter { it in tags }) LunaTagChip(tag)
        }
        if (short != null) DeviceWords(short, full)
    }
}

/**
 * One of a list to pick a single thing from: its name, a quiet line, and the moon at its end, full for the one picked.
 * With a [full] text the [detail] is one short sentence and the rest is behind More. [beside] stands before the moon: the
 * key that plays a voice. The group round them says it is one choice (`selectableGroup`).
 */
@Composable
internal fun DevicePick(
    title: String,
    detail: String?,
    picked: Boolean,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    full: String? = null,
    beside: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = PageRowHeight)
            .handCursor(enabled)
            .alpha(if (enabled) 1f else 0.45f)
            .selectable(selected = picked, enabled = enabled, role = Role.RadioButton, onClick = onPick)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(if (beside == null) LunaMarkGap else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][text])
            if (detail != null) {
                if (full == null) LunaCaption(detail) else DeviceWords(detail, full)
            }
        }
        beside?.invoke()
        PhaseMark(if (picked) 1f else 0f, size = 18.dp)
    }
}

/**
 * A choice whose options say more than their names: each on a line of its own with what it is [about], the picked one
 * lit. The [title] stands over them unless the group's own name says it ([named]). [beside] stands before an option's
 * moon: the key that plays it. The picked one alone has [more] to say behind More, and [under] it what it still needs.
 */
@Composable
internal fun <T> DevicePicks(
    title: String,
    options: List<T>,
    picked: T,
    name: (T) -> String,
    about: (T) -> String?,
    named: Boolean = true,
    short: String? = null,
    full: String? = null,
    more: (T) -> String? = { null },
    beside: (@Composable (T) -> Unit)? = null,
    under: @Composable (T) -> Unit = {},
    onPick: (T) -> Unit,
) {
    if (!settingRowShown(title, short, full, *options.flatMap { listOf(name(it), about(it), more(it)) }.toTypedArray())) return
    Column(Modifier.fillMaxWidth().lunaSettingTarget(title).padding(vertical = 6.dp).selectableGroup()) {
        if (named) DevicePartName(title, short, full, Modifier.padding(top = 8.dp))
        for (option in options) {
            val now = option == picked
            DevicePick(
                name(option),
                about(option),
                now,
                onPick = { onPick(option) },
                full = if (now) more(option) else null,
                beside = beside?.let { key -> { key(option) } },
            )
            if (now) under(option)
        }
    }
}

/**
 * A row that shows its choice at the end and offers the others in a menu. [name] says each in the app's language, resolved
 * beforehand. With a [full] text the [detail] is one short sentence and the rest is behind More.
 */
@Composable
internal fun <T> DeviceChoice(
    title: String,
    detail: String?,
    options: List<T>,
    picked: T,
    name: (T) -> String,
    icon: ImageVector,
    full: String? = null,
    onPick: (T) -> Unit,
) {
    val now = name(picked)
    // The search finds the row by each of its options, not only by the one picked.
    if (!settingRowShown(title, detail, now, full, *options.map(name).toTypedArray())) return
    var open by remember { mutableStateOf(false) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        maxHeight = 420.dp,
        items = {
            for (option in options) {
                MenuChoice(name(option), icon, selected = option == picked, onClick = {
                    open = false
                    onPick(option)
                })
            }
        },
    ) {
        if (full == null || detail == null) {
            LunaValueRow(title, detail, now, onClick = { open = true }, modifier = Modifier.lunaSettingTarget(title))
        } else {
            DeviceValueRow(title, detail, full, now, onClick = { open = true })
        }
    }
}

/** A [LunaValueRow] whose quiet line keeps a longer text behind More. */
@Composable
private fun DeviceValueRow(title: String, short: String, full: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .lunaSettingTarget(title)
            .heightIn(min = 56.dp)
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaRowInset, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            LunaRowTitle(title, Theme[colors][text])
            DeviceWords(short, full)
        }
        Text(value, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 140.dp))
        UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
    }
}

/**
 * What still waits for the user, in one line with one [key]: a permission of Android's, something the gateway lacks. The
 * search knows it by its key, which says what to do; without a key the words say where that is done.
 */
@Composable
internal fun DeviceNeed(words: String, key: String? = null, onClick: () -> Unit = {}, lead: Boolean = false) {
    if (key == null) {
        if (LocalLunaSettingsRecorder.current == null) DeviceNeedWords(words, Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 12.dp))
        return
    }
    if (!settingRowShown(key, words)) return
    Beside(
        start = { DeviceNeedWords(words) },
        end = { DeviceLineKey(key, onClick, lead) },
        modifier = Modifier.fillMaxWidth().lunaSettingTarget(key).padding(horizontal = LunaRowInset, vertical = 12.dp),
    )
}

/** The small key at the end of a line of words, or a little under them where the two don't fit side by side ([Beside]). */
@Composable
internal fun DeviceLineKey(words: String, onClick: () -> Unit, lead: Boolean = false, enabled: Boolean = true, loading: Boolean = false) = Button(
    words,
    onClick,
    Modifier.padding(top = 10.dp),
    variant = if (lead) ButtonVariant.Primary else ButtonVariant.Secondary,
    size = ButtonSize.Small,
    enabled = enabled,
    loading = loading,
)

/** What waits for the user, with the copper moon before it: the words of a [DeviceNeed]. */
@Composable
internal fun DeviceNeedWords(words: String, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PhaseMark(1f, Modifier.padding(top = 4.dp), tone = PhaseTone.NeedsYou)
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][text])
    }
}

/** Where the thing in the rows over it stands, in a line of a pane: the words with their moon, and what one can do about it at the [end]. */
@Composable
internal fun DeviceState(status: Status, words: String, end: (@Composable () -> Unit)? = null) {
    if (LocalLunaSettingsRecorder.current != null) return
    val place = Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 12.dp)
    if (end == null) StatusDot(status, words, place) else Beside(start = { StatusDot(status, words) }, end = end, modifier = place)
}

/**
 * A line on a pane that belongs to the rows by it and is no setting itself, so the search leaves it out: two lines of it
 * at most, or one [short] sentence, with the [full] text behind More. A step one has to follow stands [whole] at any length.
 */
@Composable
internal fun DeviceNote(short: String, full: String? = null, whole: Boolean = false) {
    if (LocalLunaSettingsRecorder.current != null) return
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 12.dp)) {
        if (full == null && !whole) LunaCaption(short) else DeviceWords(short, full)
    }
}

/** A command, or a piece of a config file, to be taken elsewhere: whole, on the recess code has. */
@Composable
internal fun DeviceCode(words: String) {
    Text(
        words,
        style = Theme[typography][code],
        color = Theme[colors][text],
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Theme[radii][radiusSmall])).background(Theme[colors][well]).padding(12.dp),
    )
}

/** Where something this phone downloads to run by itself stands, for a [DevicePack]. */
internal sealed interface DevicePackState {
    data object Missing : DevicePackState

    data class Coming(val done: Long, val total: Long) : DevicePackState

    data object Here : DevicePackState

    /** The download broke off: [why], in a sentence. Another one carries on from there, and Delete drops the part that came. */
    data class Stopped(val why: String) : DevicePackState

    /** This phone can't run it: [why], in a sentence. */
    data class Never(val why: String) : DevicePackState
}

/**
 * A model or a voice this phone downloads and runs by itself: its name, a sentence on what it is, and on the line under
 * them where it stands, with the key for what can be done about it. Every state has the same lines, so nothing jumps as a
 * download starts and ends. [size] is in bytes.
 */
@Composable
internal fun DevicePack(
    title: String,
    about: String,
    size: Long,
    state: DevicePackState,
    onDownload: () -> Unit,
    onStop: () -> Unit,
    onDelete: () -> Unit,
    full: String? = null,
) {
    if (!settingRowShown(title, about, full)) return
    val (status, words) = when (state) {
        DevicePackState.Missing -> Status.Neutral to stringResource(Res.string.moon_device_pack_missing, formatBytes(size))
        is DevicePackState.Coming -> Status.Working to stringResource(Res.string.speng_model_downloading, formatBytes(state.done), formatBytes(state.total))
        DevicePackState.Here -> Status.Ok to stringResource(Res.string.moon_device_pack_here, formatBytes(size))
        is DevicePackState.Stopped -> Status.Warning to state.why
        is DevicePackState.Never -> Status.Warning to state.why
    }
    Column(Modifier.fillMaxWidth().lunaSettingTarget(title).padding(horizontal = LunaRowInset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        LunaRowTitle(title, Theme[colors][text])
        if (full == null) LunaCaption(about) else DeviceWords(about, full)
        Beside(
            start = { StatusDot(status, words) },
            end = {
                when (state) {
                    DevicePackState.Missing -> DeviceLineKey(stringResource(Res.string.speng_model_download), onDownload)
                    is DevicePackState.Coming -> DeviceLineKey(stringResource(Res.string.speng_model_stop), onStop)
                    DevicePackState.Here -> DeviceLineKey(stringResource(Res.string.speng_model_delete), onDelete)
                    is DevicePackState.Stopped -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeviceLineKey(stringResource(Res.string.speng_model_download), onDownload)
                        DeviceLineKey(stringResource(Res.string.speng_model_delete), onDelete)
                    }
                    is DevicePackState.Never -> Unit
                }
            },
            // A key beside the words stands a little over and under their line.
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        )
        if (state is DevicePackState.Coming) Kokoro4Progress(state.done, state.total, Modifier.padding(top = 8.dp, bottom = 2.dp))
    }
}

/** The menu at the end of [name]'s row, for what one seldom does to it. Its [actions] close it before they act. */
@Composable
internal fun DeviceMore(name: String, actions: @Composable DropdownMenuPanelScope.(close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    DropdownMenu(expanded = open, onExpandedChange = { open = it }, items = { actions { open = false } }) {
        IconButton(Glyphs.Ellipsis, stringResource(Res.string.gateways_more_for, name), onClick = { open = !open })
    }
}

/** The keys that belong to the rows over them, side by side while they fit. */
@Composable
internal fun DeviceKeys(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, top = 8.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/** What can't be taken back, as words at the end of its list; only the question it opens has a key in the danger colour. */
@Composable
internal fun DeviceDanger(title: String, onClick: () -> Unit) {
    if (!settingRowShown(title)) return
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .lunaSettingTarget(title)
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaRowInset, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(title, style = lunaRowWords, color = Theme[colors][danger])
    }
}

/** One of several things to pick for a [DeviceMany]: what it is stored as, and its name. */
internal class DeviceOption(val id: String, val name: String, val detail: String? = null)

/**
 * A choice of several from a list too long to stand on the page: the names picked in the row's quiet line ([none] when
 * there are none), and the whole list in a sheet, where each goes on or off at once. While [loading] the list is still
 * being asked for; [onOpen] says it is wanted. With [most] of them in, the others wait until one is taken out.
 */
@Composable
internal fun DeviceMany(
    title: String,
    none: String,
    options: List<DeviceOption>,
    picked: Collection<String>,
    onPick: (String, Boolean) -> Unit,
    note: String? = null,
    loading: Boolean = false,
    most: Int = Int.MAX_VALUE,
    onOpen: () -> Unit = {},
) {
    val names = options.filter { it.id in picked }.joinToString(", ") { it.name }
    if (!settingRowShown(title, names, note, *options.map { it.name }.toTypedArray())) return
    var open by remember { mutableStateOf(false) }
    LunaValueRow(
        title,
        if (loading) null else names.ifEmpty { none },
        // How many, once there are any: with none the quiet line says so.
        (if (loading) picked.size else options.count { it.id in picked }).takeIf { it > 0 }?.toString().orEmpty(),
        onClick = {
            onOpen()
            open = true
        },
        modifier = Modifier.lunaSettingTarget(title),
    )
    BottomSheet(visible = open, onDismiss = { open = false }) {
        SheetHeader(title, note)
        if (loading) {
            LunaSheetSkeleton(rows = 5, modifier = Modifier.padding(bottom = 20.dp))
        } else {
            FadingColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(options, key = { it.id }) { option ->
                    val on = option.id in picked
                    DeviceCheck(option.name, option.detail, on, enabled = on || picked.size < most) { onPick(option.id, it) }
                }
            }
        }
    }
}

/**
 * [DeviceMany] over the phone's apps, those already picked first. [load] asks the phone for them (id and name) once the
 * list is opened, or there are picked ones to name. An app the phone no longer knows stays in the list by its id, so it
 * can be taken out.
 */
@Composable
internal fun DeviceApps(
    title: String,
    none: String,
    picked: Collection<String>,
    load: (suspend () -> List<Pair<String, String>>)?,
    onPick: (String, Boolean) -> Unit,
    note: String? = null,
) {
    // Which stand first is settled as the list opens: it keeps still while one picks.
    var first by remember { mutableStateOf<Set<String>?>(null) }
    val ask by rememberUpdatedState(load)
    val wanted = load != null && (first != null || picked.isNotEmpty())
    val apps by produceState<List<Pair<String, String>>?>(null, wanted) {
        if (wanted && value == null) value = runCatching { ask?.invoke() }.getOrNull().orEmpty()
    }
    val known = apps.orEmpty()
    val gone = picked.filter { id -> known.none { it.first == id } }.map { it to it }
    val lead = first ?: picked.toSet()
    DeviceMany(
        title = title,
        none = none,
        options = (known + gone).sortedBy { it.first !in lead }.map { (id, name) -> DeviceOption(id, name) },
        picked = picked,
        onPick = onPick,
        note = note,
        loading = wanted && apps == null,
        onOpen = { first = picked.toSet() },
    )
}

/** One of a sheet's things to pick several of: its name, up to two quiet lines, and the moon at its end, full while it is in. */
@Composable
internal fun DeviceCheck(name: String, detail: String?, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .handCursor(enabled)
            .alpha(if (enabled) 1f else 0.45f)
            .toggleable(value = on, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = SheetGutter, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(name, style = lunaRowWords, color = Theme[colors][text])
            if (detail != null) {
                Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        PhaseMark(if (on) 1f else 0f, size = 18.dp)
    }
}
