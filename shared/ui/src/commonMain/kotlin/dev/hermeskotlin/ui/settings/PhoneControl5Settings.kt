package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.phonecontrol4.ShizukuState
import dev.hermeskotlin.core.phonecontrol5.PhoneControl5Device
import dev.hermeskotlin.core.phonecontrol5.PhoneControl5Support
import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** What the separate screen's row shows of the phone: whether its Android runs it, whether one is open, Watch. */
internal data class PhoneControl5PhoneState(
    val support: PhoneControl5Support,
    val open: Boolean = false,
    val watch: () -> Unit = {},
)

/** For previews and tests: the phone's state without the app's Koin. */
internal val LocalPhoneControl5State = staticCompositionLocalOf<PhoneControl5PhoneState?> { null }

/** The phone's side, when the Android app registered it (null on the desktop, in previews and tests). */
private fun phoneControl5Device(): PhoneControl5Device? = runCatching {
    org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<PhoneControl5Device>()
}.getOrNull()

@Composable
private fun phoneControl5State(): PhoneControl5PhoneState? {
    LocalPhoneControl5State.current?.let { return it }
    val device = remember { phoneControl5Device() } ?: return null
    val open by device.screens.open.collectAsState()
    return PhoneControl5PhoneState(device.support(), open != null, device::watch)
}

/**
 * Settings › Phone › Screen control › Through Shizuku › Work on a separate screen (phonecontrol5, experimental, off):
 * drawn under the Shizuku switch only while that switch is on and the build has Shizuku. Where this Android can't run
 * it, the row says why instead of offering a switch that would fail.
 */
@Composable
internal fun PhoneControl5SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, shizuku: ShizukuState?) {
    val own = settings.phoneControl4
    if (!own.shizuku || shizuku == null || shizuku == ShizukuState.NotInBuild) return
    val phone = phoneControl5State() ?: return
    Divider()
    val title = stringResource(Res.string.pc5ui_separate)
    val support = phone.support
    if (support is PhoneControl5Support.No) {
        if (!settingShown(title)) return
        val why = when (support.why) {
            PhoneControl5Support.Why.NoScreenRead -> Res.string.pc5ui_no_read
            PhoneControl5Support.Why.KeyboardOnYourScreen -> Res.string.pc5ui_no_keyboard
            PhoneControl5Support.Why.SharedFocus -> Res.string.pc5ui_no_focus
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][textTertiary])
            DeviceWords(stringResource(why))
        }
        return
    }
    DeviceSwitch(
        title = title,
        short = stringResource(Res.string.moon_device_separate_short),
        full = stringResource(Res.string.pc5ui_separate_detail),
        checked = own.separateScreen,
        onCheckedChange = { on -> onUpdate { it.copy(phoneControl4 = it.phoneControl4.copy(separateScreen = on)) } },
        cost = stringResource(Res.string.pc5ui_experimental),
    )
    if (!own.separateScreen) return
    if (phone.open) {
        DeviceState(Status.Working, stringResource(Res.string.pc5ui_separate_open)) {
            DeviceLineKey(stringResource(Res.string.pc5ui_watch), phone.watch)
        }
    } else {
        DeviceNeed(stringResource(Res.string.pc5ui_separate_plugin))
    }
    DeviceNote(stringResource(Res.string.moon_device_separate_rules))
}
