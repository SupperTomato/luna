package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption as lunaCaption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.hasVoice
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.MemoWords
import dev.hermeskotlin.ui.voice.StagedVoiceMemo
import dev.hermeskotlin.ui.voice.VoiceMemoEnd
import dev.hermeskotlin.ui.voice.VoiceMemoNotice
import dev.hermeskotlin.ui.voice.VoiceMemoState
import dev.hermeskotlin.ui.voice.VoiceMemos
import dev.hermeskotlin.ui.voice.rememberMicrophonePermission
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * Over the writing line, in the composer's own pane: the voice memo being recorded, what went wrong with the last one, and
 * the memos waiting in the tray to play back before Send (VoiceMemoTray).
 */
@Composable
internal fun Dictation3MemoPanel(actions: ChatActions) {
    val d3 = actions.dictation3 ?: return
    val memos = d3.memos ?: return
    val tray = d3.memoTray ?: return
    val state by memos.state.collectAsState()
    val staged by tray.staged.collectAsState()
    // Out of sight the microphone can't go on: a memo recording is kept in the tray, never sent.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { memos.finish(VoiceMemoEnd.Attach) }
    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(2_500)
            memos.dismissNotice()
        }
    }
    if (!state.recording && state.notice == null && staged.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        if (state.recording) {
            VoiceMemoRecordingBar(
                state,
                onCancel = memos::cancel,
                onStop = { memos.finish(VoiceMemoEnd.Attach) },
                onSend = { memos.finish(VoiceMemoEnd.Send) },
                sends = LocalAppSettings.current.dictation3.memoSendOnRelease,
            )
        }
        state.notice?.let { notice ->
            ComposerLine(
                stringResource(
                    when (notice) {
                        VoiceMemoNotice.TooShort -> Res.string.dict3_memo_too_short
                        VoiceMemoNotice.Busy -> Res.string.dict3_memo_busy
                        VoiceMemoNotice.Failed -> Res.string.dict3_memo_failed
                    },
                ),
                lit = 0f,
            )
        }
        for (memo in staged) {
            StagedMemoRow(
                memo,
                onPlay = { tray.play(memo.id) },
                onRetry = { tray.transcribe(memo.id) },
                onRemove = { actions.removeAttachment(memo.id) },
            )
        }
    }
}

/**
 * The memo being recorded: how long it is by now beside the line of what the microphone hears, and under them what letting
 * go does ([sends] it, or attaches it). Locked, it has its own Cancel, Done (into the tray) and Send there.
 */
@Composable
internal fun VoiceMemoRecordingBar(
    state: VoiceMemoState,
    onCancel: () -> Unit,
    onStop: () -> Unit,
    onSend: () -> Unit,
    nowMs: (() -> Long)? = null,
    sends: Boolean = false,
) {
    var now by remember { mutableLongStateOf(nowMs?.invoke() ?: Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(state.startedAt, nowMs) {
        while (true) {
            now = nowMs?.invoke() ?: Clock.System.now().toEpochMilliseconds()
            delay(250)
        }
    }
    val discardLabel = stringResource(Res.string.dict3_memo_discard)
    val stopLabel = stringResource(Res.string.dict3_memo_stop)
    val sendLabel = stringResource(Res.string.dict3_memo_send)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = ComposerEdge),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                dictation3Clock((now - state.startedAt).coerceAtLeast(0)),
                style = Theme[typography][headingStyle].copy(fontFeatureSettings = "tnum"),
                color = Theme[colors][textColor],
                singleLine = true,
            )
            HeardLine(state.levels, Modifier.weight(1f).height(32.dp))
        }
        if (state.locked) {
            // Their words have as much air at the sides as the composer's edge.
            Row(Modifier.fillMaxWidth()) {
                WordKey(stringResource(Res.string.common_cancel), onCancel, Modifier.semantics { contentDescription = discardLabel }, tint = Theme[colors][textSecondary])
                Spacer(Modifier.weight(1f))
                WordKey(stringResource(Res.string.app_done), onStop, Modifier.semantics { contentDescription = stopLabel })
                WordKey(stringResource(Res.string.chat_send), onSend, Modifier.semantics { contentDescription = sendLabel }, tint = Theme[colors][accentText])
            }
        } else {
            Box(Modifier.heightIn(min = MinTouchTarget).padding(horizontal = ComposerEdge), contentAlignment = Alignment.CenterStart) {
                Text(
                    stringResource(if (sends) Res.string.moon_composer_memo_let_go_send else Res.string.moon_composer_memo_let_go),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                )
            }
        }
    }
}

/** The last [levels] heard, the newest at the end, as one line of light that rises with the voice and fades as it gets older. */
@Composable
private fun HeardLine(levels: List<Float>, modifier: Modifier = Modifier) {
    val light = Theme[colors][accentText]
    val line = remember { Path() }
    Canvas(modifier) {
        val points = VoiceMemos.WAVE_POINTS
        val width = 1.5.dp.toPx()
        val rtl = layoutDirection == LayoutDirection.Rtl
        line.rewind()
        line.ridge(points, size.width, foot = size.height - width, rise = size.height - width * 2, rtl = rtl) { i ->
            heardLight(levels.getOrNull(levels.size - points + i) ?: 0f)
        }
        val age = listOf(light.fade(0.3f), light)
        drawPath(line, Brush.horizontalGradient(if (rtl) age.reversed() else age), style = Stroke(width, join = StrokeJoin.Round))
    }
}

/** A memo in the tray, one line of a ledger: how long it plays, how its words are coming on, play it back, take it out. */
@Composable
internal fun StagedMemoRow(memo: StagedVoiceMemo, onPlay: () -> Unit, onRetry: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = ComposerEdge), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                dictation3Clock(memo.millis),
                style = Theme[typography][lunaCaption],
                color = Theme[colors][textTertiary],
                singleLine = true,
                modifier = Modifier.width(ledgerTimeWidth(compact = true)).alignByBaseline(),
            )
            Column(Modifier.weight(1f).alignByBaseline()) {
                Text(stringResource(Res.string.moon_composer_memo), style = Theme[typography][eyebrow], color = Theme[colors][textColor])
                val words = when (memo.words) {
                    MemoWords.None -> null
                    MemoWords.Writing -> stringResource(Res.string.dict3_memo_words_writing)
                    MemoWords.Written -> stringResource(Res.string.dict3_memo_words_written)
                    MemoWords.Failed -> stringResource(Res.string.dict3_memo_words_failed)
                }
                if (words != null) Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                if (memo.words == MemoWords.Failed) WordKey(stringResource(Res.string.dict3_pill_retry), onRetry, Modifier.offset(x = -BareKeyAir))
            }
        }
        IconButton(
            if (memo.playing) Glyphs.Square else Glyphs.Play,
            stringResource(if (memo.playing) Res.string.dict3_memo_stop_playing else Res.string.dict3_memo_play),
            onPlay,
            tint = Theme[colors][if (memo.playing) accentText else textSecondary],
            iconSize = 18.dp,
        )
        IconButton(Glyphs.X, stringResource(Res.string.dict3_memo_remove), onRemove, tint = Theme[colors][textTertiary], iconSize = 18.dp)
    }
}

/** m:ss for [millis]. */
internal fun dictation3Clock(millis: Long): String {
    val seconds = millis / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

/**
 * The composer's Send, which a held touch turns into a voice memo (Settings › Voice › Hold Send for a voice memo): a
 * tap still sends, as [content] does. Held, the memo records until the finger lifts (into the tray, or sent with
 * Settings' Send voice memos when you let go), slides back to the ✕ to throw it away, or slides up to lock it
 * hands-free. A touch the system takes away keeps the memo in the tray, never sends it.
 */
@Composable
internal fun Dictation3SendButton(actions: ChatActions, connected: Boolean, content: @Composable () -> Unit) {
    val d3 = actions.dictation3
    val memos = d3?.memos
    val app = LocalAppSettings.current
    val prefs = app.dictation3
    if (memos == null || !hasVoice || !app.dictation || !prefs.holdSendMemo || !connected) return content()
    val microphone = rememberMicrophonePermission()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slide = remember(rtl, density) {
        Dictation3Slide(with(density) { DICT3_CANCEL_DISTANCE.toPx() }, with(density) { DICT3_LOCK_DISTANCE.toPx() }, rtl)
    }
    var holding by remember { mutableStateOf(false) }
    var cancelProgress by remember { mutableStateOf(0f) }
    var lockProgress by remember { mutableStateOf(0f) }
    val sendOnRelease by rememberUpdatedState(prefs.memoSendOnRelease)
    Box(
        Modifier.pointerInput(memos) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                // A tap is the button's own: only a touch held still past the hold time becomes a memo.
                val ended = withTimeoutOrNull(MicGesture.HOLD_MS) {
                    var done = false
                    while (!done) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        done = change == null || !change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                    }
                    true
                }
                if (ended != null) return@awaitEachGesture
                var started = false
                microphone.withMicrophone(onDenied = {}) { started = memos.start() }
                if (!started) return@awaitEachGesture
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                slide.reset()
                holding = true
                var lifted = false
                var at = down.position
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        // One that comes consumed already was taken away by the system; the finger didn't let go.
                        val taken = change.isConsumed
                        // From here the touch is the memo's: the button under it never sees a click.
                        change.consume()
                        at = change.position
                        if (!change.pressed) {
                            lifted = !taken
                            break
                        }
                        val moved = change.position - down.position
                        when (slide.move(moved.x, moved.y)) {
                            Dictation3Slide.Outcome.Cancel -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                memos.cancel()
                            }
                            Dictation3Slide.Outcome.Lock -> {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                memos.lock()
                            }
                            Dictation3Slide.Outcome.None -> Unit
                        }
                        cancelProgress = slide.cancelProgress
                        lockProgress = slide.lockProgress
                    }
                } finally {
                    holding = false
                    cancelProgress = 0f
                    lockProgress = 0f
                }
                val dropTarget = dictation3DropTarget(size.width.toFloat(), density.density, rtl)
                when {
                    slide.outcome != Dictation3Slide.Outcome.None -> Unit
                    // Let go on the ✕ (within a finger's slop): thrown away.
                    lifted && dictation3DroppedOn(at, dropTarget, DICT3_DROP_SLOP_PX) -> memos.cancel()
                    lifted -> memos.finish(if (sendOnRelease) VoiceMemoEnd.Send else VoiceMemoEnd.Attach)
                    else -> memos.finish(VoiceMemoEnd.Attach)
                }
            }
        },
    ) {
        content()
        if (holding) Dictation3SlideHints(MinTouchTarget, cancelProgress, lockProgress)
    }
}
