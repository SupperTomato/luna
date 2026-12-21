package dev.hermeskotlin.core.handsfree5

import kotlinx.serialization.Serializable

/**
 * Round 5's hands-free switches (handsfree5), each off until turned on:
 * [stopKey], volume-down pressed twice stops the agent while it controls the phone (StopKey5.kt);
 */
@Serializable
data class Handsfree5Settings(
    /**
     * The stop key: while a screen-control session runs, volume-down pressed twice within [StopKey5Presses.WINDOW_MS]
     * trips the emergency stop for phone actions and ends the session. Its accessibility service stays disabled until
     * this is on; Android then asks the person to turn it on in Accessibility.
     */
    val stopKey: Boolean = false,
)
