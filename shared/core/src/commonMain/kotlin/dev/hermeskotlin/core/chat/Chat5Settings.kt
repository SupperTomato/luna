package dev.hermeskotlin.core.chat

import kotlinx.serialization.Serializable

/** Round-5 chat settings (chat5): each off until the user turns it on. */
@Serializable
data class Chat5Settings(
    /** Pick light, normal or deep reasoning per turn from the words of the prompt (AutoEffort5). */
    val autoEffort: Boolean = false,
)
