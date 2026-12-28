package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.voice.LiveAudioOutput
import dev.hermeskotlin.core.voice.LiveAudioRoute
import dev.hermeskotlin.core.voice.LiveAudioRouteKind
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Bluetooth
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Headphones
import dev.hermeskotlin.designsystem.icons.Phone
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.Volume2
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.ui.chat.LunaSheetGroup
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Where a call's voice comes out, as a screen switches it: one switch at a time, and whether the platform turned the last
 * one down. It lives with the screen and not with the menu or the sheet that asks, so closing those stops nothing.
 */
@Stable
internal class RouteSwitch(val output: LiveAudioOutput, private val scope: CoroutineScope) {
    private var asking = false

    /** How often in a row a switch was turned down, so that each refusal can be said anew; 0 once one went through. */
    var refused by mutableIntStateOf(0)
        private set

    fun pick(id: Int) {
        if (asking || id == output.state.value.selectedId) return
        asking = true
        scope.launch {
            try {
                val accepted = try {
                    output.select(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                refused = if (accepted) 0 else refused + 1
            } finally {
                asking = false
            }
        }
    }

    /** The refusal has been said. */
    fun forget() {
        refused = 0
    }
}

/** The [RouteSwitch] of [output] for as long as the caller is on screen; null without one. */
@Composable
internal fun rememberRouteSwitch(output: LiveAudioOutput?): RouteSwitch? {
    val scope = rememberCoroutineScope()
    return remember(output, scope) { output?.let { RouteSwitch(it, scope) } }
}

/**
 * The key on a call's ground that opens the outputs over it. [anchor] draws it from its name, the glyph of the output in use
 * and what a press does. It isn't there without two to pick from.
 */
@Composable
internal fun CallAudioOutputButton(switch: RouteSwitch?, anchor: @Composable (String, ImageVector, () -> Unit) -> Unit) {
    if (switch != null) key(switch) { CallAudioOutputMenu(switch, anchor) }
}

@Composable
private fun CallAudioOutputMenu(switch: RouteSwitch, anchor: @Composable (String, ImageVector, () -> Unit) -> Unit) {
    val state by switch.output.state.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(state.routes.size) {
        if (state.routes.size < 2) expanded = false
    }
    if (state.routes.size < 2) return
    DropdownMenu(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        above = true,
        items = {
            for (route in state.routes) {
                key(route.id) {
                    MenuChoice(route.label(), route.kind.icon(), route.id == state.selectedId, onClick = {
                        expanded = false
                        switch.pick(route.id)
                    })
                }
            }
        },
        anchor = {
            val icon = state.routes.firstOrNull { it.id == state.selectedId }?.kind?.icon() ?: Glyphs.Volume2
            anchor(stringResource(Res.string.call_audio_output), icon) { expanded = true }
        },
    )
}

/** The same outputs as rows of the voice screen's More, with a refused switch said under them. */
@Composable
internal fun CallAudioRoutes(switch: RouteSwitch?) {
    if (switch == null) return
    val state by switch.output.state.collectAsState()
    DisposableEffect(switch) { onDispose { switch.forget() } }
    if (state.routes.size < 2) return
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    LunaSheetGroup(stringResource(Res.string.call_audio_output), Modifier.selectableGroup()) {
        for (route in state.routes) {
            key(route.id) {
                val selected = route.id == state.selectedId
                LunaSheetRow(
                    route.label(),
                    Modifier.clip(shape).selectable(selected = selected, role = Role.RadioButton, onClick = { switch.pick(route.id) }),
                    icon = route.kind.icon(),
                    selected = selected,
                    titleMaxLines = 2,
                )
            }
        }
        if (switch.refused > 0) {
            LunaVoiceNotice(
                Glyphs.TriangleAlert,
                stringResource(Res.string.call_audio_output_error),
                Modifier.padding(horizontal = LunaSheetRowEdge, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                tint = Theme[colors][eclipse],
            )
        }
    }
}

private fun LiveAudioRouteKind.icon() = when (this) {
    LiveAudioRouteKind.Earpiece -> Glyphs.Phone
    LiveAudioRouteKind.Bluetooth -> Glyphs.Bluetooth
    LiveAudioRouteKind.Headset -> Glyphs.Headphones
    LiveAudioRouteKind.Speaker, LiveAudioRouteKind.Other -> Glyphs.Volume2
}

@Composable
private fun LiveAudioRoute.label() = when (kind) {
    LiveAudioRouteKind.Earpiece -> stringResource(Res.string.call_audio_earpiece)
    LiveAudioRouteKind.Speaker -> stringResource(Res.string.call_audio_speaker)
    LiveAudioRouteKind.Bluetooth -> name ?: stringResource(Res.string.call_audio_bluetooth)
    LiveAudioRouteKind.Headset -> name ?: stringResource(Res.string.call_audio_headset)
    LiveAudioRouteKind.Other -> name ?: stringResource(Res.string.call_audio_output)
}
