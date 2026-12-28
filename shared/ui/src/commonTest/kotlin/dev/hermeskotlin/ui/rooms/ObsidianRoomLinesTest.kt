package dev.hermeskotlin.ui.rooms

import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomNote
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which lines of a room's transcript sit together, under one face and name. */
class ObsidianRoomLinesTest {

    private fun said(by: String?, name: String? = by) =
        RoomLine.Message(seq = 0, fromUser = by == null, speaker = name, text = "Fresh paint", eventId = "e", profile = by)

    private val note = RoomLine.System(seq = 0, note = RoomNote.StopRequested)

    @Test
    fun aSpeakersNextWordsFollowTheirLast() {
        assertTrue(roomLineFollows(said("painter"), said("painter")))
        assertTrue(roomLineFollows(said(null), said(null)))
    }

    @Test
    fun anotherSpeakerStartsAfresh() {
        assertFalse(roomLineFollows(said("painter"), said("mason")))
        assertFalse(roomLineFollows(said("painter"), said(null)))
        assertFalse(roomLineFollows(said(null), said("painter")))
        // The same bot under another name says so.
        assertFalse(roomLineFollows(said("painter"), said("painter", name = "Decorator")))
    }

    @Test
    fun theFirstLineAndTheGatewaysOwnFollowNothing() {
        assertFalse(roomLineFollows(null, said("painter")))
        assertFalse(roomLineFollows(note, said("painter")))
        assertFalse(roomLineFollows(said("painter"), note))
        assertFalse(roomLineFollows(note, note))
    }
}
