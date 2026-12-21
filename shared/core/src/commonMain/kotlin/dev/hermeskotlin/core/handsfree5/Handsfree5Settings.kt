package dev.hermeskotlin.core.handsfree5

import kotlinx.serialization.Serializable

/**
 * Round 5's hands-free switches (handsfree5), each off until turned on:
 * [stopKey], volume-down pressed twice stops the agent while it controls the phone (StopKey5.kt);
 * [goodbyeEnds], Hermes ends the voice chat itself after the person's goodbye (Hangup5.kt).
 */
@Serializable
data class Handsfree5Settings(
    /**
     * The stop key: while a screen-control session runs, volume-down pressed twice within [StopKey5Presses.WINDOW_MS]
     * trips the emergency stop for phone actions and ends the session. Its accessibility service stays disabled until
     * this is on; Android then asks the person to turn it on in Accessibility.
     */
    val stopKey: Boolean = false,
    /**
     * Hermes may end the voice chat (Hands-free, Push to talk, Talk) once the person is clearly done: each spoken turn
     * tells it to answer a goodbye with a marker, and the chat ends once that goodbye has played. Off until it has run
     * on a phone.
     */
    val goodbyeEnds: Boolean = false,
)
