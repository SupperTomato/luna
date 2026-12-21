package dev.hermeskotlin.ui.rooms

import dev.hermeskotlin.core.rooms.RoomLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RoomFind5MarksTest {
    private val you = RoomLine.Message(1, fromUser = true, speaker = null, text = "the orchard", eventId = "e1")
    private val scout = RoomLine.Message(2, fromUser = false, speaker = "Scout", text = "the orchard", eventId = "e2", profile = "scout")

    @Test
    fun everyLineIsMarkedWithoutASpeakerChip() {
        val words = RoomFind5Words("orchard", speaker = null)
        assertEquals("orchard", words.on(you))
        assertEquals("orchard", words.on(scout))
    }

    @Test
    fun aSpeakerChipMarksOnlyThatSpeakersLines() {
        val words = RoomFind5Words("orchard", speaker = "bot:scout")
        assertNull(words.on(you))
        assertEquals("orchard", words.on(scout))
        assertEquals("orchard", RoomFind5Words("orchard", ROOM_FIND_YOU).on(you))
    }

    @Test
    fun nothingIsMarkedWhileFindIsClosedOrEmpty() {
        val find = RoomFind5State()
        assertNull(find.marks())
        find.open = true
        assertNull(find.marks())
    }
}
