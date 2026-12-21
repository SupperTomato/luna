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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.TriangleAlert
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.handsfree5.StopKey5Status
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Phone › Screen control › Stop key (B4-1, handsfree5/StopKey5Service.kt on Android): volume-down pressed
 * twice stops the agent while it controls the phone. Off until turned on; Android then asks the person to turn its
 * accessibility service on, which the button opens. [openAccessibility] null (previews, desktop) draws no setup rows.
 */
@Composable
internal fun StopKey5Group(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    openAccessibility: (() -> Unit)?,
) {
    val on = settings.handsfree5.stopKey
    val running by StopKey5Status.running.collectAsState()
    PolishGroup(stringResource(Res.string.hf5_stop_section)) {
        StopKey5Switch(
            title = stringResource(Res.string.hf5_stop_title),
            detail = stringResource(Res.string.hf5_stop_detail),
            checked = on,
            onCheckedChange = { value -> onUpdate { it.copy(handsfree5 = it.handsfree5.copy(stopKey = value)) } },
        )
        if (on && openAccessibility != null) {
            if (running) {
                StopKey5Line(stringResource(Res.string.hf5_stop_ready), ready = true)
            } else {
                StopKey5Line(stringResource(Res.string.hf5_stop_off), ready = false)
                Box(Modifier.fillMaxWidth().padding(start = PolishEdge, end = PolishEdge, bottom = 14.dp)) {
                    Button(
                        stringResource(Res.string.hf5_stop_open),
                        onClick = openAccessibility,
                        variant = ButtonVariant.Outline,
                        size = ButtonSize.Medium,
                        leadingIcon = Lucide.SlidersHorizontal,
                    )
                }
            }
        }
        // E Ink paging gives way to the stop key during a session (StopKey5Android.kt): said where both are on.
        if (on && settings.eInk4.enabled && settings.eInk4.volumePaging) {
            Box(Modifier.fillMaxWidth().padding(start = PolishEdge, end = PolishEdge, bottom = 12.dp)) {
                PolishLine(Lucide.BookOpen, stringResource(Res.string.hf5_stop_eink), Theme[colors][textSecondary])
            }
        }
    }
}

/** A switch with its title and what it does; the whole row toggles it, and settings search finds it. */
@Composable
private fun StopKey5Switch(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    if (!settingRowShown(title, detail)) return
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
            Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        Switch(checked)
    }
}

/** The service's state: a tick in the success colour, or what's missing beside a warning sign. */
@Composable
private fun StopKey5Line(said: String, ready: Boolean) {
    Box(Modifier.fillMaxWidth().padding(start = PolishEdge, end = PolishEdge, bottom = 12.dp)) {
        if (ready) PolishLine(Lucide.CircleCheck, said, Theme[colors][success])
        else PolishLine(Lucide.TriangleAlert, said, Theme[colors][warning])
    }
}
