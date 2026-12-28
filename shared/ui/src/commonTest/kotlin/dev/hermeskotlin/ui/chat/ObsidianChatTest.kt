package dev.hermeskotlin.ui.chat

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.TranscriptEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How the conversation is spaced: a prompt that opens an exchange stands clear of the reply above it. */
class ObsidianChatTest {

    private fun prompt(key: String, hidden: Boolean = false) = ChatMessage.User(key, "Prompt $key", hidden = hidden)
    private val reply = ChatMessage.Assistant("a1", text = "Under the mat.")

    @Test
    fun aPromptAfterAReplyOpensAnExchange() {
        val chat = listOf(prompt("u1"), reply, prompt("u2"))
        assertTrue(opensExchange(chat, 2))
        // The reply itself belongs to the prompt above it.
        assertFalse(opensExchange(chat, 1))
    }

    @Test
    fun aPromptAfterANoteOrACardOpensOneToo() {
        val note = ChatMessage.Event("e1", TranscriptEvent.Label("Model changed"))
        val card = ChatMessage.Command("c1", "/example", "output")
        assertTrue(opensExchange(listOf(reply, note, prompt("u1")), 2))
        assertTrue(opensExchange(listOf(reply, card, prompt("u1")), 2))
        assertFalse(opensExchange(listOf(reply, note, prompt("u1")), 1))
    }

    @Test
    fun promptsSentOneAfterAnotherStayTogether() {
        val chat = listOf(reply, prompt("u1"), prompt("u2"))
        assertTrue(opensExchange(chat, 1))
        assertFalse(opensExchange(chat, 2))
    }

    @Test
    fun theFirstPromptKeepsItsPlaceWhenAnOlderPageLoadsAboveIt() {
        val page = listOf(prompt("u2"), reply)
        val withOlder = listOf(prompt("u1"), reply.copy(key = "a0")) + page
        assertTrue(opensExchange(page, 0))
        assertEquals(opensExchange(page, 0), opensExchange(withOlder, 2))
    }

    @Test
    fun aHiddenPromptAndARowThatIsGoneOpenNothing() {
        assertFalse(opensExchange(listOf(reply, prompt("u1", hidden = true)), 1))
        assertFalse(opensExchange(listOf(reply), 4))
        assertFalse(opensExchange(emptyList(), 0))
    }

    @Test
    fun theMoonLeavesTheBarToTheTitleOnANarrowPhone() {
        assertFalse(barShowsMoon(320.dp))
        assertFalse(barShowsMoon(344.dp))
        assertTrue(barShowsMoon(360.dp))
        assertTrue(barShowsMoon(411.dp))
    }
}
