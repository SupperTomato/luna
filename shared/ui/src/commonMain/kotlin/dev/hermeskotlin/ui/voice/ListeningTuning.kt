package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.inverse
import dev.hermeskotlin.designsystem.onInverse
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform
import kotlin.math.sqrt

/** Whether the voice chat's listening sliders apply to [state]: a chained chat that's listening, not a live call. */
internal fun listeningTunable(state: VoiceChatState): Boolean = !state.live && state.phase != VoicePhase.Off && state.phase != VoicePhase.Connecting

/**
 * How the voice chat takes being talked over on this phone, tuned while it runs, for a car or a noisy room: cutting in
 * on or off, and a meter of what the microphone hears with the bar and the noise line on it. Talking has to reach the
 * line to cut in; drag it, tap it, or have it set just over the noise heard lately. Written straight to the settings,
 * which the chat reads frame by frame. Its parts are a sheet's rows and stand in one of its groups.
 */
@Composable
internal fun ListeningTuning(
    state: VoiceChatState,
    modifier: Modifier = Modifier,
    settings: StateFlow<AppSettings?> = remember { appSettingsStore()?.settings ?: MutableStateFlow(AppSettings()) },
    onUpdate: ((AppSettings) -> AppSettings) -> Unit = remember { { change -> appSettingsStore()?.update(change) } },
    meter: StateFlow<ListeningMeter> = ListeningMeters.meter,
    lineFromRoom: () -> Float? = ListeningMeters::lineFromRoom,
) {
    val prefs = settings.collectAsState().value ?: AppSettings()
    val cutIn = prefs.listenCutIn
    val line = prefs.listenNoiseLine
    Column(modifier.fillMaxWidth()) {
        LunaSheetRow(
            stringResource(Res.string.listen_cut_in),
            Modifier
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .toggleable(value = cutIn, role = Role.Switch) { on -> onUpdate { it.copy(listenCutIn = on) } },
            subtitle = stringResource(if (line > 0f) Res.string.listen_cut_in_detail_line else Res.string.listen_cut_in_detail),
            titleMaxLines = 2,
            subtitleMaxLines = 8,
            trailing = { Switch(cutIn) },
        )
        if (!cutIn) return@Column
        Column(Modifier.padding(start = LunaSheetRowEdge, end = LunaSheetRowEdge, top = 10.dp, bottom = 8.dp)) {
            Text(stringResource(Res.string.listen_meter_title), style = lunaRowWords, color = Theme[colors][textColor])
            NoiseMeter(meter, line) { level -> onUpdate { it.copy(listenNoiseLine = level) } }
            Text(stringResource(Res.string.listen_meter_hint), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            val roomHeard = meter.collectAsState().value.roomHeard
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    stringResource(if (roomHeard) Res.string.listen_noise_line_from_room else Res.string.listen_noise_line_waiting),
                    onClick = { lineFromRoom()?.let { level -> onUpdate { it.copy(listenNoiseLine = level) } } },
                    modifier = Modifier.lunaThumbHeight(),
                    variant = ButtonVariant.Secondary,
                    size = ButtonSize.Small,
                    enabled = roomHeard && !state.muted && !state.hearing && state.phase != VoicePhase.Speaking,
                )
                if (line > 0f) {
                    Button(
                        stringResource(Res.string.listen_noise_line_clear),
                        onClick = { onUpdate { it.copy(listenNoiseLine = 0f) } },
                        modifier = Modifier.lunaThumbHeight(),
                        variant = ButtonVariant.Ghost,
                        size = ButtonSize.Small,
                    )
                }
            }
        }
    }
}

/**
 * What the microphone hears, as a thin line that fills as it comes; on it the bar that cutting in has to clear now (a tick),
 * and the noise line, a round handle on a line of its own that a drag or a tap moves. On a square-root scale, as loudness is
 * heard: the room's noise and a voice both have room.
 */
@Composable
private fun NoiseMeter(meter: StateFlow<ListeningMeter>, line: Float, onLine: (Float) -> Unit) {
    val now = meter.collectAsState()
    // A drag moves the line here, and sets it once it ends: not a settings write for every frame of it.
    var dragged by remember { mutableStateOf<Float?>(null) }
    val setLine by rememberUpdatedState(onLine)
    val shown = dragged ?: line
    val track = Theme[colors][strokeStrong]
    val fill = Theme[colors][accentText]
    val tick = Theme[colors][textSecondary]
    val handleInk = Theme[colors][inverse]
    val handleHole = Theme[colors][onInverse]
    val name = stringResource(Res.string.listen_noise_line)
    val none = stringResource(Res.string.listen_noise_line_clear)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(MinTouchTarget)
            .semantics {
                contentDescription = name
                stateDescription = if (shown > 0f) "${(meterPosition(shown) * 100).toInt()}%" else none
                progressBarRangeInfo = ProgressBarRangeInfo(meterPosition(shown), 0f..1f)
                setProgress { to ->
                    setLine(levelAt(to))
                    true
                }
            }
            .pointerInput(Unit) { detectTapGestures { setLine(levelAt(it.x / size.width)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        dragged?.let(setLine)
                        dragged = null
                    },
                    onDragCancel = { dragged = null },
                ) { change, _ -> dragged = levelAt(change.position.x / size.width) }
            },
    ) {
        // Read here, so a new level only draws the meter again.
        val frame = now.value
        val middle = size.height / 2
        fun along(ink: Color, to: Float, thick: Float) {
            val end = (size.width * to - thick / 2).coerceAtLeast(thick / 2)
            drawLine(ink, Offset(thick / 2, middle), Offset(end, middle), thick, StrokeCap.Round)
        }
        fun across(ink: Color, x: Float, reach: Float, thick: Float) =
            drawLine(ink, Offset(x, middle - reach), Offset(x, middle + reach), thick, StrokeCap.Round)
        along(track, 1f, 2.dp.toPx())
        if (frame.level > 0f) along(fill, meterPosition(frame.level), 3.dp.toPx())
        frame.bar?.let { across(tick, size.width * meterPosition(it), 6.dp.toPx(), 1.5.dp.toPx()) }
        if (shown > 0f) {
            // Something to take hold of: it's what a finger moves, and it tells the line from the tick without a colour.
            val round = 9.dp.toPx()
            val edge = minOf(round, size.width / 2)
            val x = (size.width * meterPosition(shown)).coerceIn(edge, size.width - edge)
            across(handleInk, x, middle - 4.dp.toPx(), 1.5.dp.toPx())
            drawCircle(handleInk, radius = round, center = Offset(x, middle))
            drawCircle(handleHole, radius = 3.dp.toPx(), center = Offset(x, middle))
        }
    }
}

/** Where [level] sits along the meter, 0..1: the square root, as loudness is heard. */
internal fun meterPosition(level: Float): Float = sqrt(level.coerceIn(0f, 1f))

/** The level at [position] along the meter, 0..1, so a drag there sets the line to it. */
internal fun levelAt(position: Float): Float = position.coerceIn(0f, 1f).let { it * it }

/** The app's settings, where Koin has them; none in previews and snapshots. */
private fun appSettingsStore(): SettingsStore? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<SettingsStore>() }.getOrNull()
