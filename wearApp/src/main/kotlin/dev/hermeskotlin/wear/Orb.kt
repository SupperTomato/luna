package dev.hermeskotlin.wear

import androidx.compose.ui.graphics.Color

/** What goes on, as the light on the Moon's edge shows it ([rimLight]). The words over it always say the same. */
enum class WatchMood {
    /** Waiting to be asked: a fine lit edge. */
    Idle,

    /** Hearing you: the edge burns, and its light reaches out with your voice. */
    Listening,

    /** Hermes works: half the edge is lit, in the cool light the Earth throws on the Moon. */
    Working,

    /** The reply is read aloud, or the voice of a call talks: the light at its widest, swelling calmly. */
    Speaking,

    /** Hermes waits on an answer given on the phone: the copper of an eclipse. */
    Waiting,

    /** On a call with the microphone off: the light is out. */
    Muted,

    /** Something went wrong: a fine red edge, still. */
    Failed,
}

/** The colour of the quiet line that says what goes on in [mood]: the state's own where it has one. */
internal fun moodInk(mood: WatchMood): Color = when (mood) {
    WatchMood.Working -> Earthshine
    WatchMood.Waiting -> Eclipse
    WatchMood.Failed -> Danger
    WatchMood.Idle, WatchMood.Listening, WatchMood.Speaking, WatchMood.Muted -> InkQuiet
}

/** The colour that says how full a chat's context is, a share of 1: quiet, a warning from three quarters, danger from nine tenths. */
internal fun contextInk(fill: Float): Color = when {
    fill >= 0.9f -> Danger
    fill >= 0.75f -> Warning
    else -> InkQuiet
}
