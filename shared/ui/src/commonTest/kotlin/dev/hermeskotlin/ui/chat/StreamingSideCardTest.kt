package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.chat.ChatMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class StreamingSideCardTest {
    @Test
    fun updatesThatCannotBeDismissalsDoNotReadHistory() {
        var reads = 0
        fun rows(count: Int, reply: String) = object : AbstractList<ChatMessage>() {
            override val size = count
            override fun get(index: Int): ChatMessage {
                reads++
                return if (index == lastIndex) ChatMessage.Assistant("answer", text = reply, streaming = true)
                else ChatMessage.User("u$index", "question")
            }
        }
        val previous = rows(1_000, "a")
        assertFalse(rows(1_000, "ab").onlyDismissedSideCardsFrom(previous))
        assertFalse(rows(1_001, "abc").onlyDismissedSideCardsFrom(previous))
        assertEquals(0, reads)
    }
}
