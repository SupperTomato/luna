package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Smartphone
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Settings › Connected devices: the watches Luna talks to, and how. Saved as it changes. [onOpenPhoneTools] opens the page that says whether they ring. */
@Composable
fun ConnectedDevicesScreen(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onOpenPhoneTools: () -> Unit, onBack: () -> Unit) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    ConnectedDevicesView(settings, onUpdate, onBack, onOpenPhoneTools)
}

/** The page itself, stateless, so previews can draw it. */
@Composable
internal fun ConnectedDevicesView(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
    onOpenPhoneTools: () -> Unit = {},
) {
    ScreenScaffold(stringResource(Res.string.settings_connected_devices), onBack = onBack) {
        LunaStack {
            // A watch keeps its settings to itself: all there is to say here is where they are, and what this phone decides for it.
            LunaGroup(stringResource(Res.string.connected_devices_section_wear), flat = true) {
                LunaPageNote(stringResource(Res.string.moon_settings_watch_own), Modifier.padding(top = 4.dp, bottom = 6.dp))
                LunaLinkRow(
                    stringResource(Res.string.settings_phone_tools),
                    stringResource(if (settings.watchRings) Res.string.moon_settings_watch_rings else Res.string.moon_settings_watch_quiet),
                    Glyphs.Smartphone,
                    onClick = onOpenPhoneTools,
                )
            }
            // What else Luna hears and sees through: the Bluetooth voice pendant, and the camera.
            Wear3PendantSection(settings, onUpdate)
            Wear3VisionSection(settings, onUpdate)
        }
    }
}

/** Which line the Settings row shows. Kept apart from the words so a test can check the choice without Compose. */
internal enum class ConnectedDevicesLine { Watch, WatchAndPendant }

/** The Wear OS watch, and the voice pendant while it's on. */
internal fun connectedDevicesLine(settings: AppSettings): ConnectedDevicesLine =
    if (settings.wear3Device.pendant) ConnectedDevicesLine.WatchAndPendant else ConnectedDevicesLine.Watch

/** The Settings row's line. */
@Composable
internal fun connectedDevicesSummary(settings: AppSettings): String = stringResource(
    when (connectedDevicesLine(settings)) {
        ConnectedDevicesLine.Watch -> Res.string.settings_connected_devices_watch
        ConnectedDevicesLine.WatchAndPendant -> Res.string.settings_connected_devices_watch_pendant
    },
)
