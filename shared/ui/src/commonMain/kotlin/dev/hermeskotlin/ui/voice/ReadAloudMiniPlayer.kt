package dev.hermeskotlin.ui.voice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.RotateCw
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.shell.roomyWindow
import org.jetbrains.compose.resources.stringResource

/** The speeds the player's speed button goes through. */
internal val READ_ALOUD_SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/** The speed after [speed] on the button: the next one up, back to the slowest after the fastest. */
internal fun nextReadAloudSpeed(speed: Float): Float {
    val at = READ_ALOUD_SPEEDS.indexOfFirst { kotlin.math.abs(it - speed) < 0.01f }
    return READ_ALOUD_SPEEDS[if (at < 0) READ_ALOUD_SPEEDS.indexOf(1f) + 1 else (at + 1) % READ_ALOUD_SPEEDS.size]
}

/** "1.25×". */
internal fun readAloudSpeedLabel(speed: Float): String {
    val hundredths = kotlin.math.round(speed * 100).toInt()
    val whole = hundredths / 100
    val rest = hundredths % 100
    return when {
        rest == 0 -> "$whole×"
        rest % 10 == 0 -> "$whole.${rest / 10}×"
        else -> "$whole.${rest.toString().padStart(2, '0')}×"
    }
}

/** "1:05". */
internal fun readAloudTime(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0) / 1000)
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

/**
 * Read aloud's player above the composer while a reply is read. Folded it is one line: pause or go on, the words being read,
 * the time that is left and Stop, over a thin line that fills. A tap on the words opens it (Settings › Voice › Follow along
 * starts it open): the words before and after them, the line to move along, 5 seconds back and forward and the reading
 * speed. It slides in when a reading starts and out when it ends. Where the platform's player can't seek or change speed
 * ([ReadAloudProgress.canSeek], [ReadAloudProgress.canSpeed]), the back and forward keys move a line at a time and the speed
 * key is left out.
 */
@Composable
internal fun ReadAloudMiniPlayer(
    progress: ReadAloudProgress,
    paused: Boolean,
    followAlong: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onSkip: (Long) -> Unit,
    onLines: (Int) -> Unit,
    onSeek: (Float) -> Unit,
    onSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = progress.key != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        var open by remember { mutableStateOf(followAlong) }
        Column(
            Modifier
                .padding(horizontal = PageCardSide, vertical = 4.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                // The sheet's near-solid glass: the chat runs on behind it, and its words are read here.
                .glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surfaceElevated])
                .padding(top = 4.dp),
        ) {
            // The air round the glyphs brings them onto the margin of the words and the line under them.
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    if (paused) Glyphs.Play else Glyphs.Pause,
                    contentDescription = stringResource(if (paused) Res.string.vo3_player_resume else Res.string.vo3_player_pause),
                    onClick = if (paused) onResume else onPause,
                    tint = Theme[colors][accentText],
                )
                ReadingLine(progress, open, onToggle = { open = !open }, Modifier.weight(1f))
                IconButton(Glyphs.X, contentDescription = stringResource(Res.string.vo3_player_stop), onClick = onStop)
            }
            AnimatedVisibility(visible = !open) {
                PlayerDirection { LunaVoiceProgress(progress.fraction, Modifier.padding(start = PlayerInset, end = PlayerInset, top = 2.dp, bottom = 12.dp)) }
            }
            AnimatedVisibility(visible = open) {
                ReadingPage(progress, onSkip, onLines, onSeek, onSpeed)
            }
        }
    }
}

/** A player runs from left to right in every language: its line, and the keys that go back and forward on it. */
@Composable
private fun PlayerDirection(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

/**
 * The player's one line: the words being read and the time that is left, or, [open] with the words standing under it, which
 * line of how many they are. A tap opens the player and folds it away again.
 */
@Composable
private fun ReadingLine(progress: ReadAloudProgress, open: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    Row(
        modifier
            .heightIn(min = MinTouchTarget)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(onClickLabel = stringResource(if (open) Res.string.chat_collapse else Res.string.chat_expand), role = Role.Button, onClick = onToggle)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (open) stringResource(Res.string.vo3_player_line, progress.line + 1, progress.lines.size.coerceAtLeast(1)) else progress.lines.getOrNull(progress.line).orEmpty(),
            style = if (open) Theme[typography][bodySmall] else readingAround(),
            color = Theme[colors][if (open) textSecondary else text],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!open && progress.durationMs > 0) {
            Text(readAloudTime(progress.durationMs - progress.positionMs), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1)
        }
    }
}

/** The serif at its smallest: the words around those being read, and those on the folded player's one line. */
@Composable
private fun readingAround() = Theme[typography][section].copy(fontSize = 17.sp, lineHeight = 23.sp)

/** The opened player: the words being read among those before and after them, as on a page, and the line to move along with its keys. */
@Composable
private fun ReadingPage(progress: ReadAloudProgress, onSkip: (Long) -> Unit, onLines: (Int) -> Unit, onSeek: (Float) -> Unit, onSpeed: (Float) -> Unit) {
    // In a low window the words being read have the room to themselves.
    val roomy = roomyWindow()
    // Where a finger holds the line: the time under it goes along, and the reading moves once it lets go.
    var dragged by remember { mutableStateOf<Float?>(null) }
    Column(Modifier.padding(start = PlayerInset, end = PlayerInset, top = 2.dp, bottom = 4.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (roomy) WordsAround(progress.lines.getOrNull(progress.line - 1))
            progress.lines.getOrNull(progress.line)?.let {
                Text(it, style = Theme[typography][section], color = Theme[colors][text], maxLines = if (roomy) 5 else 2, overflow = TextOverflow.Ellipsis)
            }
            if (roomy) WordsAround(progress.lines.getOrNull(progress.line + 1))
        }
        PlayerDirection {
            Column {
                SeekLine(progress, dragged, onDrag = { dragged = it }, onSeek)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    PlayerTime(dragged?.let { (it * progress.durationMs).toLong() } ?: progress.positionMs)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            Glyphs.RotateCcw,
                            contentDescription = stringResource(Res.string.vo3_player_back),
                            onClick = { if (progress.canSeek) onSkip(-SKIP_MS) else onLines(-1) },
                        )
                        if (progress.canSpeed) SpeedKey(progress.speed) { onSpeed(nextReadAloudSpeed(progress.speed)) }
                        IconButton(
                            Glyphs.RotateCw,
                            contentDescription = stringResource(Res.string.vo3_player_forward),
                            onClick = { if (progress.canSeek) onSkip(SKIP_MS) else onLines(1) },
                        )
                    }
                    PlayerTime(progress.durationMs)
                }
            }
        }
    }
}

/** A line of the reply that isn't being read: quiet, and none where there is none. */
@Composable
private fun WordsAround(words: String?) {
    if (words != null) Text(words, style = readingAround(), color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** A time under an end of the seek line, which says both to a screen reader. */
@Composable
private fun PlayerTime(ms: Long) {
    Text(readAloudTime(ms), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
}

@Composable
private fun SpeedKey(speed: Float, onClick: () -> Unit) {
    val label = readAloudSpeedLabel(speed)
    Button(
        label,
        onClick = onClick,
        // As wide for "1×" as for "1.25×", so the keys beside it stand still.
        modifier = Modifier.widthIn(min = 80.dp).lunaThumbHeight(),
        variant = ButtonVariant.Ghost,
        size = ButtonSize.Small,
        accessibleLabel = stringResource(Res.string.vo3_player_speed, label),
    )
}

/** How far through the reply, on a thin line: tapped or [dragged] to move, and a slider to a screen reader. */
@Composable
private fun SeekLine(progress: ReadAloudProgress, dragged: Float?, onDrag: (Float?) -> Unit, onSeek: (Float) -> Unit) {
    val drag by rememberUpdatedState(onDrag)
    val seek by rememberUpdatedState(onSeek)
    val part = dragged ?: progress.fraction
    val track = Theme[colors][strokeStrong]
    val fill = Theme[colors][accentText]
    val described = stringResource(Res.string.vo3_player_seek)
    Canvas(
        Modifier
            .fillMaxWidth()
            // A thumb finds a thin line by the room around it.
            .height(MinTouchTarget)
            .semantics {
                contentDescription = described
                stateDescription = "${readAloudTime(progress.positionMs)} / ${readAloudTime(progress.durationMs)}"
                progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f)
                setProgress { target ->
                    seek(target.coerceIn(0f, 1f))
                    true
                }
            }
            .pointerInput(Unit) { detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                var at = 0f
                fun to(x: Float) {
                    at = (x / size.width).coerceIn(0f, 1f)
                    drag(at)
                }
                detectHorizontalDragGestures(
                    onDragStart = { to(it.x) },
                    onDragEnd = {
                        seek(at)
                        drag(null)
                    },
                    onDragCancel = { drag(null) },
                    onHorizontalDrag = { change, _ -> to(change.position.x) },
                )
            },
    ) {
        val middle = size.height / 2
        val thick = VoiceLine.toPx()
        val handle = 6.dp.toPx()
        // The handle never leaves the line.
        val x = (size.width * part).coerceIn(handle, (size.width - handle).coerceAtLeast(handle))
        drawLine(track, Offset(thick / 2, middle), Offset(size.width - thick / 2, middle), thick, StrokeCap.Round)
        drawLine(fill, Offset(thick / 2, middle), Offset(x, middle), thick, StrokeCap.Round)
        drawCircle(fill, radius = handle, center = Offset(x, middle))
    }
}

/** From the pane's side to its words, which then stand on the page's margin. */
private val PlayerInset = PageGutter - PageCardSide

private const val SKIP_MS = 5_000L
