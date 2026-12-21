package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.FlaskConical
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.TriangleAlert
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
    val support = phone.support
    if (support is PhoneControl5Support.No) {
        val why = stringResource(Res.string.pc5ui_separate)
        if (!settingShown(why)) return
        Column(Modifier.fillMaxWidth().padding(horizontal = PolishEdge, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(why, style = Theme[typography][body], color = Theme[colors][text])
            Text(stringResource(Res.string.pc5ui_separate_detail), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            // Why it isn't offered here, as what's missing: a sign beside it, in the warning colour.
            Box(Modifier.padding(top = 2.dp)) {
                PolishLine(
                    Lucide.TriangleAlert,
                    stringResource(
                        when (support.why) {
                            PhoneControl5Support.Why.NoScreenRead -> Res.string.pc5ui_no_read
                            PhoneControl5Support.Why.KeyboardOnYourScreen -> Res.string.pc5ui_no_keyboard
                            PhoneControl5Support.Why.SharedFocus -> Res.string.pc5ui_no_focus
                        },
                    ),
                    Theme[colors][warning],
                )
            }
        }
        return
    }
    Pc5Switch(
        title = stringResource(Res.string.pc5ui_separate),
        detail = stringResource(Res.string.pc5ui_separate_detail),
        tag = stringResource(Res.string.pc5ui_experimental),
        checked = own.separateScreen,
        onCheckedChange = { on -> onUpdate { it.copy(phoneControl4 = it.phoneControl4.copy(separateScreen = on)) } },
    )
    if (!own.separateScreen) return
    Column(
        Modifier.fillMaxWidth().padding(start = PolishEdge, end = PolishEdge, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (phone.open) {
            PolishLine(Lucide.CircleCheck, stringResource(Res.string.pc5ui_separate_open), Theme[colors][success])
            Box(Modifier.padding(bottom = 4.dp)) {
                Button(stringResource(Res.string.pc5ui_watch), onClick = phone.watch, variant = ButtonVariant.Outline, size = ButtonSize.Medium, leadingIcon = Lucide.MonitorSmartphone)
            }
        }
        PolishLine(Lucide.ShieldCheck, stringResource(Res.string.pc5ui_separate_rules), Theme[colors][textSecondary])
        if (!phone.open) PolishLine(Lucide.Info, stringResource(Res.string.pc5ui_separate_plugin), Theme[colors][textSecondary])
    }
}

/** The switch, with its Experimental tag under the title; the whole row toggles it. */
@Composable
private fun Pc5Switch(title: String, detail: String, tag: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    // Tells settings search its words, as the shared SwitchRow does, and hides when a search leaves it out.
    if (!settingRowShown(title, detail, tag)) return
    Row(
        Modifier
            .fillMaxWidth()
            .handCursor()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = PolishEdge, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = Theme[typography][body], color = Theme[colors][text])
            // Under the title, where the page's other switches carry their marks.
            Tag(tag, icon = Lucide.FlaskConical)
            Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        Switch(checked)
    }
}
