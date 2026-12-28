package dev.hermeskotlin.ui.voice

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * How the voice screens share a window out: the sky with the words above, the Moon's ground with the keys below. The keys
 * are measured first, so Mute and End are never pushed off a short screen, and the words have all that's left. Pure, so
 * it's tested without drawing anything.
 */

/** The voice screen's measures in one window; [voiceLayout] works them out. */
@Immutable
internal data class VoiceLayout(
    /** Tall enough for a phone's full-size words and keys: not a cover screen, nor a phone on its side. */
    val roomy: Boolean,
    /** The air between the state's line and the first words. */
    val air: Dp,
    /** The least the Moon's ground takes of the height. It is as tall as its keys where that is more. */
    val ground: Dp,
    /** How much lower the Moon's edge stands at the sides than in the middle. */
    val drop: Dp,
    /** The one lit key, and the height the plain ones are centred in. */
    val disc: Dp,
)

/**
 * The measures for a window of [width] by [height], its system bars taken off, at [fontScale]. A tall phone gives the Moon
 * two fifths of its height, a small one less, and larger text takes some of it back for the words. A window too short for
 * that keeps only the ground its keys stand on.
 */
internal fun voiceLayout(width: Dp, height: Dp, fontScale: Float): VoiceLayout {
    val roomy = height >= ROOMY_HEIGHT
    val share = 0.3f + 0.1f * ((height - ROOMY_HEIGHT) / 240.dp).coerceIn(0f, 1f)
    return VoiceLayout(
        roomy = roomy,
        air = if (roomy) (height * 0.05f).coerceAtMost(44.dp) else 4.dp,
        ground = if (roomy) height * (share / fontScale.coerceIn(1f, 1.6f)) else 0.dp,
        // A wide window shows more of the Moon, never so much that its edge falls off the keys at the sides.
        drop = minOf(width * 0.175f, height * 0.12f),
        disc = if (roomy) VoiceKeyDisc else 56.dp,
    )
}

/**
 * The size in sp of the words being said, [chars] of them: the book's largest for a sentence or two, a step down for a
 * few more, two for a long passage.
 */
internal fun voiceWordSize(chars: Int, roomy: Boolean): Float {
    val largest = if (roomy) 36f else 27f
    val step = when {
        chars <= 90 -> 1f
        chars <= 220 -> 0.8f
        else -> 0.66f
    }
    return (largest * step).coerceAtLeast(18f)
}

/** From this height on a window has the room of a phone held upright. */
private val ROOMY_HEIGHT = 560.dp
