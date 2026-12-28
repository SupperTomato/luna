package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Wear3Settings
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.Wear3FrameSource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Settings › Connected devices › Camera in voice mode: a photo goes with what's said when the words ask for one, and with
 * New scenes, whenever the view has changed. Off; asks for the camera when turned on. Shown only where there's a camera
 * to take frames from (the phone).
 */
@Composable
internal fun Wear3VisionSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val source = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Wear3FrameSource>() }.getOrNull() }
    if (source == null) return
    val permissions = rememberWear3Permissions()
    val vision = settings.wear3
    fun set(change: (Wear3Settings) -> Wear3Settings) = onUpdate { it.copy(wear3 = change(it.wear3)) }
    var refused by remember { mutableStateOf(false) }
    fun turnOn() = permissions.ask(Wear3Permission.Camera) { granted ->
        refused = !granted
        if (granted) set { it.copy(visionWhenAsked = true) }
    }
    LunaGroup(stringResource(Res.string.wear3_vision_section)) {
        DeviceSwitch(
            title = stringResource(Res.string.wear3_vision_asked),
            short = stringResource(Res.string.moon_device_vision_short),
            full = stringResource(Res.string.wear3_vision_asked_detail),
            checked = vision.visionWhenAsked,
            onCheckedChange = { on -> if (on) turnOn() else set { it.copy(visionWhenAsked = false) } },
        )
        if (refused) DeviceNeed(stringResource(Res.string.wear3_vision_refused), stringResource(Res.string.phone_allow), onClick = { turnOn() })
        if (vision.visionWhenAsked) {
            Divider()
            DeviceSwitch(
                title = stringResource(Res.string.wear3_vision_scenes),
                short = stringResource(Res.string.moon_device_scenes_short),
                full = null,
                checked = vision.visionNewScenes,
                onCheckedChange = { on -> set { it.copy(visionNewScenes = on) } },
                cost = stringResource(Res.string.moon_device_scenes_cost),
            )
            Divider()
        }
        DeviceNote(stringResource(Res.string.wear3_vision_glasses))
    }
}
