package dev.hermeskotlin.ui.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the conversation works out from numbers alone: how large a prompt is set, what the lit key does, where a new chat's Moon comes up. */
class LunaChatPartsTest {

    @Test
    fun aPromptIsSetSmallerTheLongerItIs() {
        assertEquals(27 to 33, promptSize("Is the spare key still under the mat?"))
        assertEquals(27 to 33, promptSize("a".repeat(120)))
        assertEquals(22 to 28, promptSize("a".repeat(121)))
        assertEquals(22 to 28, promptSize("a".repeat(260)))
        assertEquals(18 to 26, promptSize("a".repeat(261)))
    }

    @Test
    fun aListIsAsLongAsTheLinesItTakes() {
        // Few letters, but eight lines of a headline would fill the page.
        assertEquals(22 to 28, promptSize((1..8).joinToString("\n") { "item $it" }))
    }

    @Test
    fun onlyAHeadlineIsLargerOnADesktop() {
        assertEquals(29 to 36, promptSize("Is the spare key still under the mat?", desktop = true))
        assertEquals(22 to 28, promptSize("a".repeat(200), desktop = true))
        assertEquals(18 to 26, promptSize("a".repeat(400), desktop = true))
    }

    @Test
    fun theLitKeyTalksSendsOrStops() {
        fun act(running: Boolean = false, words: Boolean = false, held: Boolean = false, canTalk: Boolean = true) = litKeyAct(running, words, held, canTalk)
        assertEquals(LitKeyAct.Talk, act())
        assertEquals(LitKeyAct.Send, act(words = true))
        assertEquals(LitKeyAct.Stop, act(running = true))
        // Written while Hermes works, it joins the task. An edit can only go once the reply ends, which leaves the key on Stop.
        assertEquals(LitKeyAct.Send, act(running = true, words = true))
        assertEquals(LitKeyAct.Stop, act(running = true, words = true, held = true))
        // Where no voice chat can start it rests as Send.
        assertEquals(LitKeyAct.Send, act(canTalk = false))
    }

    @Test
    fun theMoonComesUpUnderTheWordsOfANewChatWhereThereIsRoomForIt() {
        assertEquals(515, newChatMoonTop(height = 1000, words = 400, least = 260))
        assertEquals(600, newChatMoonTop(height = 1000, words = 600, least = 260))
        assertNull(newChatMoonTop(height = 1000, words = 800, least = 260))
        assertNull(newChatMoonTop(height = 500, words = 100, least = 260))
    }
}
