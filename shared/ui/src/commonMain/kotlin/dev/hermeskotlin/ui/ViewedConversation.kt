package dev.hermeskotlin.ui

import androidx.compose.runtime.staticCompositionLocalOf

/** A loaded conversation actually exposed by the UI. Not a claim that every message was read. */
sealed interface ViewedConversation {
    val gateway: String
    data class Chat(override val gateway: String, val profile: String?, val sessionId: String) : ViewedConversation
    data class Room(override val gateway: String, val roomId: String) : ViewedConversation
}

/** Android retires just this conversation's reply notices. Other platforms need no observer. */
val LocalConversationViewed = staticCompositionLocalOf<((ViewedConversation) -> Unit)?> { null }
