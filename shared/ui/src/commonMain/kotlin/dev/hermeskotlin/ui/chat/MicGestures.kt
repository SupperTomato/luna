package dev.hermeskotlin.ui.chat

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.DictationState
import org.jetbrains.compose.resources.stringResource
import kotlin.math.sqrt

/**
 * The composer mic's touches with Settings › Voice › Mic gestures on: the recording starts as the finger lands. Held and
 * let go, it finishes (push to talk); a quick tap leaves it running, and the next tap finishes it; a second tap
 * straight after the first opens a hands-free voice chat instead. Time is the caller's, in milliseconds.
 */
internal class MicGesture(private val holdMs: Long = HOLD_MS, private val doubleTapMs: Long = DOUBLE_TAP_MS) {
    enum class Action { None, Start, Finish, VoiceChat }

    private var pressedAt = -1L
    private var startedByPress = false
    private var finishOnRelease = false
    /** When the tap that left the dictation running was let go; -1 when none is. */
    private var tappedAt = -1L

    /** A finger landed at [now]; [recording] is whether a dictation is running, [voiceChat] whether one can open. */
    fun down(now: Long, recording: Boolean, voiceChat: Boolean): Action {
        pressedAt = now
        startedByPress = false
        finishOnRelease = false
        val tapped = tappedAt
        tappedAt = -1
        if (tapped >= 0 && now - tapped <= doubleTapMs && voiceChat) return Action.VoiceChat
        if (recording) {
            finishOnRelease = true
            return Action.None
        }
        startedByPress = true
        return Action.Start
    }

    /** The finger let go at [now] (or slid off, or the touch was taken away). */
    fun up(now: Long): Action {
        if (pressedAt < 0) return Action.None
        val held = now - pressedAt
        pressedAt = -1
        if (finishOnRelease) {
            finishOnRelease = false
            return Action.Finish
        }
        if (!startedByPress) return Action.None
        startedByPress = false
        if (held >= holdMs) return Action.Finish
        tappedAt = now
        return Action.None
    }

    /** The dictation ended some other way (its pause, an error): a tap now starts a new one. */
    fun reset() {
        tappedAt = -1
    }

    /**
     * The held press slid up to lock (Dictation3Slide) or back to throw the recording away: letting go does nothing
     * more. Locked, it goes on as a tapped one does, and the next tap finishes it.
     */
    fun slid() {
        startedByPress = false
        finishOnRelease = false
        tappedAt = -1
    }

    companion object {
        const val HOLD_MS = 350L
        const val DOUBLE_TAP_MS = 350L
    }
}

/**
 * The composer's mic with gestures ([MicGesture]): [onToggle] starts a dictation, [onFinish] ends the one running,
 * [onVoiceChat] (null where none can open now) opens a voice chat, which lets the dictation just started go.
 */
@Composable
internal fun MicGestureButton(
    state: DictationState,
    enabled: Boolean,
    onToggle: () -> Unit,
    onFinish: () -> Unit,
    onVoiceChat: (() -> Unit)?,
    /** Throws the dictation away: a hold slid back past the line, or let go on the ✕ (Dictation3Slide); null: no slides. */
    onCancel: (() -> Unit)? = null,
) {
    if (state.transcribing) {
        Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
        return
    }
    val gesture = remember { MicGesture() }
    val recording = state.recording
    val haptics = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val recordingNow by rememberUpdatedState(recording)
    val toggle by rememberUpdatedState(onToggle)
    val finish by rememberUpdatedState(onFinish)
    val voiceChat by rememberUpdatedState(onVoiceChat)
    val cancel by rememberUpdatedState(onCancel)
    // A hold slid back cancels, slid up locks (Dictation3Slide); what the hints show meanwhile.
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slide = remember(density, rtl) {
        Dictation3Slide(with(density) { DICT3_CANCEL_DISTANCE.toPx() }, with(density) { DICT3_LOCK_DISTANCE.toPx() }, rtl)
    }
    var holding by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var cancelProgress by remember { mutableStateOf(0f) }
    var lockProgress by remember { mutableStateOf(0f) }
    LaunchedEffect(state.active) {
        if (!state.active && !pressed) gesture.reset()
        if (!state.active) locked = false
    }
    val tint = Theme[colors][if (recording) text else if (enabled) textSecondary else textMuted]
    val hover = remember { MutableInteractionSource() }
    val label = stringResource(if (recording) Res.string.chat_finish_dictating else Res.string.chat_dictate)
    val hint = stringResource(Res.string.listen2_gestures_hint)
    val voiceChatLabel = stringResource(Res.string.listen2_gestures_voice_chat)
    fun act(action: MicGesture.Action) {
        when (action) {
            MicGesture.Action.None -> Unit
            MicGesture.Action.Start -> {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                toggle()
            }
            MicGesture.Action.Finish -> {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                finish()
            }
            MicGesture.Action.VoiceChat -> voiceChat?.invoke()
        }
    }
    Tooltip(hint) {
        Box(
            Modifier
                .size(MinTouchTarget)
                .handCursor(enabled)
                .hoverable(hover, enabled)
                .indication(hover, rememberHoverIndication(Theme[colors][text], CircleShape))
                .semantics {
                    role = Role.Button
                    contentDescription = label
                    if (!enabled) disabled()
                    // Talkback and keys: a plain toggle, and the voice chat as an action of its own.
                    onClick(label) {
                        if (recordingNow) finish() else toggle()
                        true
                    }
                    if (voiceChat != null) customActions = listOf(CustomAccessibilityAction(voiceChatLabel) { voiceChat?.invoke(); true })
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        pressed = true
                        val first = gesture.down(down.uptimeMillis, recordingNow, voiceChat != null)
                        act(first)
                        // A recording this press started can slide: back to throw it away, up to lock it (Dictation3Slide).
                        val sliding = first == MicGesture.Action.Start && cancel != null
                        if (!sliding) {
                            val up = waitForUpOrCancellation()
                            up?.consume()
                            pressed = false
                            act(gesture.up(up?.uptimeMillis ?: currentEvent.changes.firstOrNull()?.uptimeMillis ?: down.uptimeMillis))
                            return@awaitEachGesture
                        }
                        slide.reset()
                        holding = true
                        var lifted: PointerInputChange? = null
                        var at = down.position
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                // Something else took the touch (a scroll): as a finger slid off, before.
                                if (change.isConsumed) break
                                change.consume()
                                at = change.position
                                if (!change.pressed) {
                                    lifted = change
                                    break
                                }
                                val moved = change.position - down.position
                                when (slide.move(moved.x, moved.y)) {
                                    Dictation3Slide.Outcome.Cancel -> {
                                        gesture.slid()
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        cancel?.invoke()
                                    }
                                    Dictation3Slide.Outcome.Lock -> {
                                        gesture.slid()
                                        locked = true
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                            pressed = false
                        }
                        val dropTarget = dictation3DropTarget(size.width.toFloat(), density.density, rtl)
                        if (slide.outcome == Dictation3Slide.Outcome.None && lifted != null && dictation3DroppedOn(at, dropTarget, DICT3_DROP_SLOP_PX)) {
                            // Let go on the ✕ (or within a finger's slop of it): thrown away, as a messenger's voice note.
                            gesture.slid()
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            cancel?.invoke()
                        }
                        act(gesture.up(lifted?.uptimeMillis ?: currentEvent.changes.firstOrNull()?.uptimeMillis ?: down.uptimeMillis))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (holding) Dictation3SlideHints(MinTouchTarget, cancelProgress, lockProgress)
            if (recording) {
                HeardLimb(state.level, held = pressed && !locked, open = locked, modifier = Modifier.matchParentSize())
                // On the limb, where it is left open.
                val aside = MinTouchTarget / 2 * LIMB_REACH * DIAGONAL
                if (locked) Dictation3LockedBadge(Modifier.offset(x = aside, y = -aside))
            }
            UnstyledIcon(
                if (recording) Glyphs.Square else Glyphs.Mic,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(if (recording) 14.dp else 22.dp),
            )
        }
    }
}

/**
 * Round the stop key while the microphone is open: the thin lit limb of a dark moon, brighter and with more light about it
 * the louder it hears you. [held] under a finger it goes wider, to show past it; [open] it leaves its upper end out, for
 * the lock that stands there.
 */
@Composable
private fun HeardLimb(level: Float, held: Boolean, open: Boolean, modifier: Modifier = Modifier) {
    val heard by animateFloatAsState(heardLight(level), if (lunaMotionAllowed()) spring(stiffness = Spring.StiffnessMediumLow) else snap(), label = "heard")
    val light = Theme[colors][accentText]
    Canvas(modifier) {
        val radius = size.minDimension / 2 * if (held) LIMB_HELD else LIMB_REACH
        val from = if (!open) 0f else if (layoutDirection == LayoutDirection.Ltr) LOCK_AT + LOCK_ROOM / 2 else 180f - LOCK_AT + LOCK_ROOM / 2
        val round = if (open) 360f - LOCK_ROOM else 360f
        fun limb(color: Color, width: Float) =
            drawArc(color, from, round, useCenter = false, topLeft = center - Offset(radius, radius), size = Size(radius * 2, radius * 2), style = Stroke(width))
        limb(light.fade(0.16f * heard), 1.5.dp.toPx() + 7.dp.toPx() * heard)
        limb(light.fade(0.45f + 0.55f * heard), 1.5.dp.toPx())
    }
}

/**
 * How loud an open microphone hears you, as one thin line of light along the foot of its space: level in a silence, and
 * rising in the middle as you speak, like the edge of a moon. With motion reduced it only brightens.
 */
@Composable
internal fun VoiceHorizon(level: Float, modifier: Modifier = Modifier) {
    val moves = lunaMotionAllowed()
    val heard by animateFloatAsState(heardLight(level), if (moves) spring(stiffness = Spring.StiffnessMediumLow) else snap(), label = "heard")
    val light = Theme[colors][accentText]
    val line = remember { Path() }
    Canvas(modifier) {
        val width = 1.5.dp.toPx()
        val foot = size.height - width / 2
        val top = foot - if (moves) HORIZON_MOST.toPx() * heard else 0f
        line.rewind()
        line.moveTo(0f, foot)
        line.cubicTo(size.width * 0.3f, foot, size.width * 0.34f, top, size.width / 2, top)
        line.cubicTo(size.width * 0.66f, top, size.width * 0.7f, foot, size.width, foot)
        val lit = light.fade(0.4f + 0.6f * heard)
        drawPath(line, Brush.horizontalGradient(listOf(lit.fade(0f), lit, lit.fade(0f))), style = Stroke(width))
    }
}

/** How bright a [level] the microphone reports is drawn: a phone's is quiet, and speech should show as light. */
internal fun heardLight(level: Float): Float = sqrt((level * 4f).coerceIn(0f, 1f))

/** How far [VoiceHorizon] rises for the loudest voice. */
private val HORIZON_MOST = 8.dp

/** The limb's radius as a share of the key's own, at rest and under a finger. */
private const val LIMB_REACH = 0.72f
private const val LIMB_HELD = 0.88f

/** Where on the limb the lock stands, in degrees from its end, and how much of the limb gives way to it. */
private const val LOCK_AT = -45f
private const val LOCK_ROOM = 56f

/** The part of the limb's radius a point at [LOCK_AT] lies aside and above. */
private const val DIAGONAL = 0.707f
