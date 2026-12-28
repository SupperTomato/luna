package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.hermeskotlin.core.handsfree5.StopKey5Status
import dev.hermeskotlin.core.settings.AppSettings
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
    val waits = on && openAccessibility != null && !running
    // E Ink paging gives way to the stop key during a session (StopKey5Android.kt): said where both are on.
    val paging = on && settings.eInk4.enabled && settings.eInk4.volumePaging
    LunaGroup(stringResource(Res.string.hf5_stop_section)) {
        DeviceSwitch(
            title = stringResource(Res.string.hf5_stop_title),
            short = stringResource(if (on && openAccessibility != null && running) Res.string.hf5_stop_ready else Res.string.moon_device_stopkey_short),
            full = stringResource(Res.string.hf5_stop_detail),
            checked = on,
            onCheckedChange = { value -> onUpdate { it.copy(handsfree5 = it.handsfree5.copy(stopKey = value)) } },
        )
        if (waits) DeviceNeed(stringResource(Res.string.hf5_stop_off), stringResource(Res.string.hf5_stop_open), openAccessibility ?: {})
        if (paging) DeviceNote(stringResource(Res.string.hf5_stop_eink))
    }
}
