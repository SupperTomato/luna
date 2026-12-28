package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phonecontrol4.ControlSession
import dev.hermeskotlin.core.phonecontrol4.PhoneControl4Device
import dev.hermeskotlin.core.phonecontrol4.PhoneControl4Settings
import dev.hermeskotlin.core.phonecontrol4.ShizukuState
import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.CircleStop
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MousePointerClick
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Whether Settings › Phone › Screen control is open; the settings page draws it over itself. */
internal object PhoneControl4Nav {
    var open by mutableStateOf(false)
}

private fun (((AppSettings) -> AppSettings) -> Unit).pc4(change: (PhoneControl4Settings) -> PhoneControl4Settings) =
    this { it.copy(phoneControl4 = change(it.phoneControl4)) }

/** The phone's side of screen control, when the app registered it (null on the desktop, in previews and tests). */
private fun phoneControl4Device(): PhoneControl4Device? = runCatching {
    org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<PhoneControl4Device>()
}.getOrNull()

/** The row in Settings › Phone that opens [PhoneControl4SettingsView]. Phone only. */
@Composable
internal fun PhoneControl4SettingsEntry(settings: AppSettings) {
    if (isDesktop) return
    Divider()
    NavRow(
        title = stringResource(Res.string.pc4ui_title),
        detail = phoneControl4Line(settings.phoneControl4),
        icon = Glyphs.MousePointerClick,
        onClick = { PhoneControl4Nav.open = true },
    )
}

/** Whether a way to the screen is on, and which. */
@Composable
private fun phoneControl4Line(own: PhoneControl4Settings): String {
    val way = when {
        !own.anyWay -> return stringResource(Res.string.pc4ui_entry_off)
        own.accessibility && own.shizuku -> Res.string.pc4ui_way_both
        own.shizuku -> Res.string.pc4ui_way_shizuku
        else -> Res.string.pc4ui_way_service
    }
    return stringResource(Res.string.pc4ui_entry_on, stringResource(way))
}

/** The page, over the settings page while [PhoneControl4Nav.open]. */
@Composable
internal fun PhoneControl4SettingsOverlay(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!PhoneControl4Nav.open || isDesktop) return
    PlatformBackHandler(enabled = true) { PhoneControl4Nav.open = false }
    val device = remember { phoneControl4Device() }
    // Android's settings and Shizuku change behind the page's back: looked at again every second while it's open.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            tick++
        }
    }
    val session by (device?.sessions?.active ?: remember { kotlinx.coroutines.flow.MutableStateFlow<ControlSession?>(null) }).collectAsState()
    PhoneControl4SettingsView(
        settings, onUpdate,
        phone = device?.let { remember(tick) { PhoneControl4PhoneState.of(it) } },
        session = session,
        now = remember(tick) { kotlin.time.Clock.System.now().toEpochMilliseconds() },
        onBack = { PhoneControl4Nav.open = false },
    )
}

/** What the page shows of the phone at one moment, and what its buttons do. */
internal data class PhoneControl4PhoneState(
    val serviceOn: Boolean,
    val shizuku: ShizukuState,
    val openAccessibility: () -> Unit = {},
    val requestShizuku: () -> Unit = {},
    val openShizuku: () -> Unit = {},
    val stop: () -> Unit = {},
    val apps: suspend () -> List<Pair<String, String>> = { emptyList() },
) {
    companion object {
        fun of(device: PhoneControl4Device) = PhoneControl4PhoneState(
            serviceOn = device.serviceOn(),
            shizuku = device.shizukuState(),
            openAccessibility = device::openAccessibilitySettings,
            requestShizuku = device::requestShizuku,
            openShizuku = device::openShizuku,
            stop = device::stop,
            apps = device::apps,
        )
    }
}

/**
 * Settings › Phone › Screen control: whether and how Hermes may use the phone's screen. Which way a session would take
 * right now is the first thing said, or the session itself with its Stop; then what screen control does and how to stop
 * it, the ways to the screen, and what keeps a session within bounds. Everything is off until turned on. Stateless, so
 * previews can draw it ([phone] null draws no phone rows).
 */
@Composable
internal fun PhoneControl4SettingsView(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    phone: PhoneControl4PhoneState?,
    session: ControlSession?,
    now: Long,
    onBack: () -> Unit,
) {
    val own = settings.phoneControl4
    val toolOn = PhoneTool.Control.id in settings.phoneToolsOn
    val serviceReady = own.accessibility && phone?.serviceOn == true
    val shizukuReady = own.shizuku && phone?.shizuku == ShizukuState.Ready
    DevicePage(
        stringResource(Res.string.pc4ui_title),
        onBack,
        // The service goes first, else Shizuku. While a session runs, the pane under the title says so instead.
        state = when {
            session != null -> null
            !own.anyWay || phone == null -> phoneControl4Line(own)
            serviceReady -> stringResource(Res.string.p6_pc4_now_service)
            shizukuReady -> stringResource(Res.string.p6_pc4_now_shizuku)
            else -> stringResource(Res.string.p6_pc4_now_none)
        },
    ) {
        if (session != null) LunaGroup(null) { SessionRow(session, now, onStop = { phone?.stop?.invoke() }) }

        DeviceTwoSides(stringResource(Res.string.moon_device_control_does), stringResource(Res.string.moon_device_control_stops))

        if (!toolOn && own.anyWay) LunaGroup(null) { DeviceNeed(stringResource(Res.string.pc4ui_tool_off)) }

        LunaGroup(stringResource(Res.string.pc4ui_section_ways)) {
            val service = stringResource(Res.string.pc4ui_service_detail)
            DeviceSwitch(
                title = stringResource(Res.string.pc4ui_service),
                short = if (serviceReady) stringResource(Res.string.pc4ui_service_ready) else service,
                full = service.takeIf { serviceReady },
                checked = own.accessibility,
                onCheckedChange = { on -> onUpdate.pc4 { it.copy(accessibility = on) } },
            )
            if (own.accessibility && phone != null && !phone.serviceOn) {
                DeviceNeed(stringResource(Res.string.pc4ui_service_off), stringResource(Res.string.pc4ui_service_open), phone.openAccessibility)
            }
            Divider()
            if (phone?.shizuku == ShizukuState.NotInBuild) {
                DeviceNote(stringResource(Res.string.pc4ui_shizuku_none))
            } else {
                val shizuku = stringResource(Res.string.pc4ui_shizuku_detail)
                DeviceSwitch(
                    title = stringResource(Res.string.pc4ui_shizuku),
                    short = if (shizukuReady) stringResource(Res.string.pc4ui_shizuku_ready) else shizuku,
                    full = shizuku + " " + stringResource(Res.string.pc4ui_shizuku_note),
                    checked = own.shizuku,
                    onCheckedChange = { on ->
                        onUpdate.pc4 { it.copy(shizuku = on) }
                        // Shizuku's own prompt, only now that the user chose it.
                        if (on && phone?.shizuku == ShizukuState.NeedsPermission) phone.requestShizuku()
                    },
                    // How far its rights reach always shows; what Luna asks of them is behind More.
                    cost = stringResource(Res.string.moon_device_shizuku_rights),
                )
                if (own.shizuku && phone != null) ShizukuNeed(phone)
                PhoneControl5SettingsRows(settings, onUpdate, phone?.shizuku)
            }
        }

        LunaGroup(stringResource(Res.string.pc4ui_section_session)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (rule in SESSION_RULES) Text(stringResource(rule), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
            Divider()
            val labels = PhoneControl4Settings.SESSION_CHOICES.associateWith { stringResource(Res.string.pc4ui_minutes_value, it) }
            DeviceField(stringResource(Res.string.pc4ui_minutes), stringResource(Res.string.pc4ui_minutes_detail)) {
                SegmentedControl(
                    options = PhoneControl4Settings.SESSION_CHOICES,
                    selected = own.minutes,
                    onSelect = { m -> onUpdate.pc4 { it.copy(sessionMinutes = m) } },
                    optionLabel = { labels.getValue(it) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Divider()
            DeviceSwitch(
                title = stringResource(Res.string.pc4ui_screenshots),
                short = stringResource(Res.string.pc4ui_screenshots_detail),
                full = null,
                checked = own.screenshots,
                onCheckedChange = { on -> onUpdate.pc4 { it.copy(screenshots = on) } },
            )
        }

        LunaGroup(stringResource(Res.string.pc4ui_section_apps)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(stringResource(Res.string.p6_pc4_kept_title), style = lunaRowWords, color = Theme[colors][text])
                Text(stringResource(Res.string.moon_device_control_kept), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
            Divider()
            DeviceApps(
                title = stringResource(Res.string.pc4ui_apps_pick),
                none = stringResource(Res.string.p6_pc4_apps_none),
                picked = own.blockedApps,
                load = phone?.apps,
                onPick = { app, on -> onUpdate.pc4 { it.copy(blockedApps = if (on) (it.blockedApps + app).distinct() else it.blockedApps - app) } },
            )
        }

        // Volume down twice stops a session (handsfree5, StopKey5Settings.kt).
        StopKey5Group(settings, onUpdate, phone?.openAccessibility)

        DeviceIntro(stringResource(Res.string.pc4ui_footer))
    }
}

/** The session that runs now: how long it still has and how much it did, with the page's one lit key to end it. */
@Composable
private fun SessionRow(session: ControlSession, now: Long, onStop: () -> Unit) {
    val minutes = (((session.endsAt - now).coerceAtLeast(0) + 59_999) / 60_000).toInt()
    Beside(
        start = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(Res.string.pc4ui_running), style = Theme[typography][section], color = Theme[colors][text])
                Text(stringResource(Res.string.moon_device_control_running, minutes, session.steps), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
        },
        end = { Button(stringResource(Res.string.pc4ui_stop), onClick = onStop, modifier = Modifier.padding(top = 12.dp), leadingIcon = Glyphs.CircleStop) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 14.dp),
        onBaseline = false,
    )
}

/** What Shizuku still needs before a session can go through it, with the key that does it. */
@Composable
private fun ShizukuNeed(phone: PhoneControl4PhoneState) {
    when (phone.shizuku) {
        ShizukuState.NotInstalled ->
            DeviceNeed(stringResource(Res.string.pc4ui_shizuku_missing), stringResource(Res.string.pc4ui_shizuku_get), phone.openShizuku)
        ShizukuState.NotRunning ->
            DeviceNeed(stringResource(Res.string.pc4ui_shizuku_stopped), stringResource(Res.string.pc4ui_shizuku_open), phone.openShizuku)
        ShizukuState.TooOld -> DeviceNeed(stringResource(Res.string.pc4ui_shizuku_old))
        ShizukuState.NeedsPermission ->
            DeviceNeed(stringResource(Res.string.pc4ui_shizuku_ask), stringResource(Res.string.pc4ui_shizuku_allow), phone.requestShizuku)
        ShizukuState.Ready, ShizukuState.NotInBuild -> Unit
    }
}

/** What holds in every session, whatever is chosen under it. */
private val SESSION_RULES = listOf(Res.string.p6_pc4_rule_ask, Res.string.p6_pc4_rule_again, Res.string.p6_pc4_rule_lock)

// ---- The tool on the Phone tools page (PhoneTools3Settings.kt calls these with one line each) ----

internal fun phoneControl4TitleRes(tool: PhoneTool): StringResource? = if (tool == PhoneTool.Control) Res.string.pc4ui_tool_title else null

internal fun phoneControl4DetailRes(tool: PhoneTool): StringResource? = if (tool == PhoneTool.Control) Res.string.pc4ui_tool_detail else null

internal fun phoneControl4Icon(tool: PhoneTool): ImageVector? = if (tool == PhoneTool.Control) Glyphs.MousePointerClick else null

/** On the tool's own page, once it's on: the way to the page where its reach is chosen. */
@Composable
internal fun PhoneControl4ToolRows(tool: PhoneTool) {
    if (tool != PhoneTool.Control) return
    Divider()
    ActionRow(stringResource(Res.string.pc4ui_tool_choose), Glyphs.SlidersHorizontal) { PhoneControl4Nav.open = true }
}

/** What the tool still needs before the agent can use it, for the Phone tools page; null when a way is ready. */
internal fun phoneControl4Missing(tool: PhoneTool): StringResource? {
    if (tool != PhoneTool.Control) return null
    val device = phoneControl4Device() ?: return null
    val own = runCatching { org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<SettingsStore>()?.settings?.value?.phoneControl4 }.getOrNull()
        ?: PhoneControl4Settings()
    val ready = (own.accessibility && device.serviceOn()) || (own.shizuku && device.shizukuState() == ShizukuState.Ready)
    return if (ready) null else Res.string.pc4ui_need_way
}
