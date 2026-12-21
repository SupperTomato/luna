package dev.hermeskotlin.ui.rooms

import dev.hermeskotlin.core.rooms.RoomAttachment
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.core.rooms.RoomNote
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomFind5Test {
    private val members = listOf(
        RoomMember(memberId = "m1", profile = "scout", displayName = "Scout"),
        RoomMember(memberId = "m2", profile = "critic", displayName = "Critic"),
    )

    private fun you(seq: Int, words: String) = RoomLine.Message(seq, fromUser = true, speaker = null, text = words, eventId = "e$seq")

    private fun bot(seq: Int, profile: String, words: String) =
        RoomLine.Message(seq, fromUser = false, speaker = profile.replaceFirstChar { it.uppercase() }, text = words, eventId = "e$seq", profile = profile)

    private val lines = listOf(
        you(1, "Where should the orchard go?"),
        bot(2, "scout", "The orchard fits the south field."),
        RoomLine.System(3, RoomNote.Renamed("orchard plans")),
        bot(4, "critic", "South is too wet for an ORCHARD."),
        bot(5, "visitor", "No opinion."),
        RoomLine.Message(6, true, null, "", "e6", attachments = listOf(RoomAttachment("a", "file", "orchard-map.pdf", "application/pdf", 10))),
    )

    @Test
    fun matchesIgnoreCaseAndSkipTheGatewaysOwnLines() {
        assertEquals(listOf(1, 2, 4, 6), roomFindMatches(lines, "  orchard ", null))
        assertEquals(emptyList(), roomFindMatches(lines, "   ", null))
    }

    @Test
    fun aSpeakerChipNarrowsTheMatches() {
        assertEquals(listOf(4), roomFindMatches(lines, "orchard", "bot:critic"))
        assertEquals(listOf(1, 6), roomFindMatches(lines, "orchard", ROOM_FIND_YOU))
    }

    @Test
    fun countsPerSpeaker() {
        assertEquals(mapOf(ROOM_FIND_YOU to 2, "bot:scout" to 1, "bot:critic" to 1), roomFindCounts(lines, "orchard"))
    }

    @Test
    fun theChipsAreYouTheMembersThenOthersWhoSpoke() {
        val speakers = roomFindSpeakers(lines, members)
        assertEquals(listOf(ROOM_FIND_YOU, "bot:scout", "bot:critic", "bot:visitor"), speakers.map { it.key })
        assertNull(speakers.first().label)
        assertEquals("Visitor", speakers.last().label)
    }

    @Test
    fun theMatchShownStaysWhileItMatches() {
        assertEquals(2, roomFindResolve(listOf(1, 2, 4), current = 2, seekOlderThan = null))
        assertEquals(4, roomFindResolve(listOf(1, 4), current = 2, seekOlderThan = null))
        assertNull(roomFindResolve(emptyList(), current = 2, seekOlderThan = null))
    }

    @Test
    fun steppingPastTheOldestGoesToTheNewestOlderOneOnceRead() {
        // Before older lines are read, the one shown stays.
        assertEquals(10, roomFindResolve(listOf(10, 12), current = 10, seekOlderThan = 10))
        // Once read, the newest match before it.
        assertEquals(7, roomFindResolve(listOf(3, 7, 10, 12), current = 10, seekOlderThan = 10))
    }

    @Test
    fun oneCharacterDoesntReadOlderHistory() {
        assertFalse(roomFindLoadsOlder("a"))
        assertTrue(roomFindLoadsOlder("ab"))
    }
}
