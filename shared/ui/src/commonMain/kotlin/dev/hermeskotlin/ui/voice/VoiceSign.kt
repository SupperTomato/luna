package dev.hermeskotlin.ui.voice

import androidx.compose.ui.graphics.vector.ImageVector
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.CircleCheck
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.MicOff
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.PhoneCall
import dev.hermeskotlin.designsystem.icons.PhoneOff
import dev.hermeskotlin.designsystem.icons.Volume2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/*
 * What a voice chat, a call or Live notes is doing, as a sign: a glyph beside its words and a shape on the level meter.
 * Listening, working, speaking and muted read apart by those alone, so a still picture (reduced motion, battery saver) or
 * a grey one (E Ink, colour blindness) says the same. Light means one thing on these screens: the microphone is open.
 */

/** The shapes the level meter's line takes (LunaVoiceMeter), each one told from the others without colour or motion. */
internal enum class VoiceMeter {
    /** It swells in its middle as loud as you speak: the microphone, open. */
    Wave,

    /** It swells on a beat of its own: Hermes's voice. */
    Voice,

    /** A point of light on it: something is being worked on. */
    Dots,

    /** It is cut through: the microphone is muted. */
    Cut,

    /** Dim and even: nothing is heard and nothing is said. */
    Rest,
}

/** One moment of a voice: its [icon] and its [meter]'s shape. [voiceSign] finds a chat's. */
internal enum class VoiceSign(val icon: ImageVector, val meter: VoiceMeter) {
    /** Not on, or over. */
    Off(Glyphs.PhoneOff, VoiceMeter.Rest),
    Connecting(Glyphs.PhoneCall, VoiceMeter.Dots),

    /** The microphone is open and waits for you to speak. */
    Listening(Glyphs.Mic, VoiceMeter.Wave),

    /** It has picked up what you're saying. */
    Hearing(Glyphs.AudioLines, VoiceMeter.Wave),

    /** Push to talk or Talk, between presses: the microphone is shut until the next one. */
    Ready(Glyphs.CircleCheck, VoiceMeter.Rest),

    /** Your words are being written down, or Hermes is on them. */
    Working(Glyphs.Hourglass, VoiceMeter.Dots),
    Speaking(Glyphs.Volume2, VoiceMeter.Voice),
    Muted(Glyphs.MicOff, VoiceMeter.Cut),

    /** A phone call has the audio: nothing is heard or said until it ends. */
    Paused(Glyphs.Pause, VoiceMeter.Rest),
    ;

    /** The microphone is open to you now. */
    val live: Boolean get() = this == Listening || this == Hearing
}

/**
 * The sign for [state]. Mute is the microphone's alone, so it's the sign only while the chat would listen: Hermes working
 * or speaking keeps its own, and [mutedAside] says the microphone is shut beside it.
 */
internal fun voiceSign(state: VoiceChatState): VoiceSign = when {
    state.phase == VoicePhase.Off -> VoiceSign.Off
    state.calls3.otherCall -> VoiceSign.Paused
    state.phase == VoicePhase.Connecting -> VoiceSign.Connecting
    state.phase == VoicePhase.Transcribing || state.phase == VoicePhase.Thinking -> VoiceSign.Working
    state.phase == VoicePhase.Speaking -> VoiceSign.Speaking
    state.muted -> VoiceSign.Muted
    state.waitingToTalk -> VoiceSign.Ready
    state.hearing -> VoiceSign.Hearing
    else -> VoiceSign.Listening
}

/** Muted while the headline says what Hermes is doing instead, so Muted has to be said beside it. */
internal val VoiceChatState.mutedAside: Boolean
    get() = muted && voiceSign(this).let { it == VoiceSign.Working || it == VoiceSign.Speaking }

/**
 * How far the meter's line swells [x] along it (-1 at its start, 1 at its end), as a share of the most it can. A
 * [VoiceMeter.Wave] rises with the microphone's [level] from a low swell of its own, so an open microphone never lies flat,
 * however quiet the room; a [VoiceMeter.Voice] breathes on its own beat of [time] (0..1, once round). The other shapes
 * stay a line.
 */
internal fun voiceSwell(meter: VoiceMeter, x: Float, level: Float, time: Float): Float {
    val lens = (1f - x * x).coerceAtLeast(0f)
    return lens * lens * when (meter) {
        VoiceMeter.Wave -> 0.16f + 0.84f * level.coerceIn(0f, 1f)
        VoiceMeter.Voice -> 0.3f + 0.5f * (sin((time + abs(x) / 2) * 2f * PI.toFloat()) + 1f) / 2f
        VoiceMeter.Dots, VoiceMeter.Cut, VoiceMeter.Rest -> 0f
    }
}
