package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat › On your watch, round 5: Hold requests through short gaps (B3-1, off until it has run
 * on a watch), sent to the watch with its other talk settings (wearApp WatchTurnHold.kt). Starts with its own divider.
 */
@Composable
internal fun WatchTalk5HoldRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.watchwake5_hold_title),
        short = stringResource(Res.string.moon_device_hold_short),
        full = stringResource(Res.string.watchwake5_hold_detail),
        checked = settings.watchHoldTurns,
        onCheckedChange = { on -> onUpdate { it.copy(watchHoldTurns = on) } },
    )
}
