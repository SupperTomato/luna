package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Wear3DeviceSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** A pendant found while looking for one: its Bluetooth [address] and the [name] it gives, if any. */
data class Wear3PendantFound(val address: String, val name: String?)

/** Who wrote down the last thing said into the pendant. */
enum class Wear3TranscribedBy { Phone, Gateway }

/** How the pendant stands, for Settings and its notification. */
data class Wear3PendantView(
    val connected: Boolean = false,
    val battery: Int? = null,
    val recording: Boolean = false,
    val scanning: Boolean = false,
    val found: List<Wear3PendantFound> = emptyList(),
    /** What the last thing said was heard as. */
    val heard: String? = null,
    /** Its engine: the gateway's means the recording went to the gateway to be written down. */
    val transcribedBy: Wear3TranscribedBy? = null,
    val reply: String? = null,
    val error: String? = null,
) {
    companion object {
        /** No Opus decoder on this phone. */
        const val ERROR_NO_OPUS = "no_opus"
        /** No Bluetooth on this phone, or it's off. */
        const val ERROR_NO_BLUETOOTH = "no_bluetooth"
    }
}

/** The phone's pendant (androidApp), for Settings: absent on the desktop and in tests without the app's graph. */
interface Wear3PendantControl {
    val state: StateFlow<Wear3PendantView>

    /** Looks for pendants nearby, for a short while. */
    fun scan()

    fun stopScan()

    /** [found] is the pendant to use. */
    fun pick(found: Wear3PendantFound)

    /** Starts a recording from the phone, or sends the one going. */
    fun talk()
}

/**
 * Settings › Connected devices › Voice pendant: off until it's turned on, which asks for Bluetooth then. While it's on
 * the phone keeps a Bluetooth link to the pendant picked; it looks for one only when asked here.
 */
@Composable
internal fun Wear3PendantSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val control = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Wear3PendantControl>() }.getOrNull() }
    // Only the phone has one; elsewhere the section isn't shown.
    if (control == null) return
    val permissions = rememberWear3Permissions()
    val device = settings.wear3Device
    fun set(change: (Wear3DeviceSettings) -> Wear3DeviceSettings) = onUpdate { it.copy(wear3Device = change(it.wear3Device)) }
    var refused by remember { mutableStateOf(false) }
    fun turnOn() = permissions.ask(Wear3Permission.Bluetooth) { granted ->
        refused = !granted
        if (granted) set { it.copy(pendant = true) }
    }
    fun turnOff() {
        control.stopScan()
        set { it.copy(pendant = false) }
    }
    val view by control.state.collectAsState()

    LunaGroup(stringResource(Res.string.wear3_pendant_section)) {
        DeviceSwitch(
            title = stringResource(Res.string.wear3_pendant),
            short = stringResource(Res.string.moon_device_pendant_short),
            full = stringResource(Res.string.wear3_pendant_detail),
            checked = device.pendant,
            onCheckedChange = { on -> if (on) turnOn() else turnOff() },
            cost = stringResource(Res.string.moon_device_pendant_cost),
        )
        if (refused) DeviceNeed(stringResource(Res.string.wear3_pendant_refused), stringResource(Res.string.phone_allow), onClick = { turnOn() })
        if (device.pendant) {
            val address = device.pendantAddress
            Divider()
            if (address == null) PendantSearch(view, null, control) else PendantLine(device.pendantName ?: address, view, onTalk = control::talk)
            Divider()
            SwitchRow(
                title = stringResource(Res.string.wear3_pendant_replies),
                detail = stringResource(Res.string.wear3_pendant_replies_detail),
                checked = device.pendantReplies,
                onCheckedChange = { on -> set { it.copy(pendantReplies = on) } },
            )
            // Once there is one, looking for another is the rarest thing here.
            if (address != null) {
                Divider()
                PendantSearch(view, address, control)
            }
        }
    }
}

/** The pendant picked: how it stands, the key to talk through it while it's in range, and what it heard last. */
@Composable
private fun PendantLine(name: String, view: Wear3PendantView, onTalk: () -> Unit) {
    val battery = view.battery
    val (moon, words) = when {
        view.recording -> Status.Working to stringResource(Res.string.moon_device_pendant_listening)
        !view.connected -> Status.Working to stringResource(Res.string.moon_device_pendant_searching)
        battery != null -> Status.Ok to stringResource(Res.string.moon_device_pendant_battery, battery)
        else -> Status.Ok to stringResource(Res.string.moon_device_pendant_connected)
    }
    val talk = if (view.connected) stringResource(if (view.recording) Res.string.wear3_pendant_send else Res.string.wear3_pendant_talk) else null
    if (!settingRowShown(name, stringResource(Res.string.wear3_pendant_picked), words, talk)) return
    Column(
        Modifier.fillMaxWidth().lunaSettingTarget(name).padding(horizontal = LunaRowInset, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        LunaRowTitle(name, Theme[colors][text])
        Beside(
            start = { StatusDot(moon, words) },
            end = { if (talk != null) DeviceLineKey(talk, onTalk, lead = view.recording) },
            modifier = Modifier.fillMaxWidth(),
        )
        when (view.error) {
            // Said where one looks for a pendant, as nothing here can go on without it.
            null, Wear3PendantView.ERROR_NO_BLUETOOTH -> Unit
            Wear3PendantView.ERROR_NO_OPUS -> StatusDot(Status.Warning, stringResource(Res.string.wear3_pendant_no_opus), Modifier.padding(top = 8.dp))
            else -> StatusDot(Status.Error, view.error.orEmpty(), Modifier.padding(top = 8.dp))
        }
        view.heard?.let { heard ->
            LunaCaption(stringResource(Res.string.wear3_pendant_heard, heard), Theme[colors][textSecondary], Modifier.padding(top = 8.dp))
            val by = when (view.transcribedBy) {
                Wear3TranscribedBy.Gateway -> stringResource(Res.string.wear3_pendant_heard_gateway)
                Wear3TranscribedBy.Phone -> stringResource(Res.string.wear3_pendant_heard_phone)
                null -> null
            }
            if (by != null) Text(by, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
    }
}

/** Looking for a pendant: the key that starts it, why it found none, and those it found, the one [picked] lit. */
@Composable
private fun PendantSearch(view: Wear3PendantView, picked: String?, control: Wear3PendantControl) {
    // Whether one looked since the page was opened: only then is an empty list an answer.
    var looked by remember { mutableStateOf(false) }
    LaunchedEffect(view.scanning) { if (view.scanning) looked = true }
    val find = stringResource(Res.string.wear3_pendant_find)
    val why = when {
        view.error == Wear3PendantView.ERROR_NO_BLUETOOTH -> stringResource(Res.string.wear3_pendant_no_bluetooth)
        looked && view.found.isEmpty() -> stringResource(Res.string.moon_device_pendant_missed)
        else -> null
    }
    when {
        view.scanning -> DeviceState(Status.Working, stringResource(Res.string.wear3_pendant_scanning))
        picked == null -> DeviceNeed(why ?: stringResource(Res.string.wear3_pendant_none), find, onClick = control::scan)
        else -> {
            ActionRow(find, Glyphs.Search, onClick = control::scan)
            if (why != null) DeviceNeed(why)
        }
    }
    if (view.found.isEmpty()) return
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        for (found in view.found) {
            // Two of a kind give the same name: the address tells them apart.
            DevicePick(found.name ?: found.address, found.address.takeIf { found.name != null }, picked = found.address == picked, onPick = { control.pick(found) })
        }
    }
}
