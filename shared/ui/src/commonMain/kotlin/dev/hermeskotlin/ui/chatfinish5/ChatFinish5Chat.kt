package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.runtime.Composable
import dev.hermeskotlin.ui.chatextras4.ChatExtras4Chat

/** What round 5's chat finishes draw over the open chat (from ChatExtras4Sheets): a task card's board, and the For me list a notification asked for. */
@Composable
fun ChatFinish5ChatHost(chat: ChatExtras4Chat) {
    ChatFinish5KanbanHost(chat)
    ChatFinish5ForMeOpenHost(chat)
}
