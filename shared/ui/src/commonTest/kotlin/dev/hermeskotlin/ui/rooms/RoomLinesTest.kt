package dev.hermeskotlin.ui.rooms

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How a room's conversation is set: the air between its lines and the size of the user's words. */
class RoomLinesTest {
    private fun said(by: String?) =
        RoomLine.Message(seq = 0, fromUser = by == null, speaker = by, text = "Fresh paint", eventId = "e", profile = by)

    private val note = RoomLine.System(seq = 0, note = RoomNote.StopRequested)

    @Test
    fun theFirstLineHasNoAirOverIt() {
        assertEquals(0.dp, roomLineAir(null, said(null)))
        assertEquals(0.dp, roomLineAir(null, said("painter")))
        assertEquals(0.dp, roomLineAir(null, note))
    }

    @Test
    fun whatBelongsTogetherStandsCloser() {
        val goingOn = roomLineAir(said("painter"), said("painter"))
        val anotherBot = roomLineAir(said("painter"), said("mason"))
        val answer = roomLineAir(said(null), said("painter"))
        val question = roomLineAir(said("painter"), said(null))
        assertTrue(goingOn < anotherBot, "a bot's next words are nearer than another bot's")
        assertTrue(anotherBot <= answer, "bots that answer one question stand together")
        assertTrue(answer < question, "an answer is nearer to its question than the next question to the answer")
    }

    @Test
    fun aShortQuestionIsSetLargeAndAPastedPageAsText() {
        assertEquals(PromptSize.Prompt, promptSize("x".repeat(90)))
        assertEquals(PromptSize.Heading, promptSize("x".repeat(91)))
        assertEquals(PromptSize.Heading, promptSize("x".repeat(200)))
        assertEquals(PromptSize.Section, promptSize("x".repeat(201)))
        assertEquals(PromptSize.Section, promptSize("x".repeat(420)))
        assertEquals(PromptSize.Body, promptSize("x".repeat(421)))
    }

    @Test
    fun manyShortLinesAreNotAShortQuestion() {
        fun lines(count: Int) = List(count) { "x" }.joinToString("\n")
        assertEquals(PromptSize.Prompt, promptSize(lines(3)))
        assertEquals(PromptSize.Heading, promptSize(lines(4)))
        assertEquals(PromptSize.Section, promptSize(lines(7)))
        assertEquals(PromptSize.Body, promptSize(lines(13)))
        // Empty lines round the words aren't lines of them.
        assertEquals(PromptSize.Prompt, promptSize("\n\n\nx\n\n\n"))
    }

    @Test
    fun aCoverScreenSetsThemAStepSmaller() {
        assertEquals(PromptSize.Heading, promptSize("Which blue for the door?", cover = true))
        assertEquals(PromptSize.Section, promptSize("x".repeat(200), cover = true))
        assertEquals(PromptSize.Body, promptSize("x".repeat(420), cover = true))
        assertEquals(PromptSize.Body, promptSize("x".repeat(421), cover = true))
    }
}
