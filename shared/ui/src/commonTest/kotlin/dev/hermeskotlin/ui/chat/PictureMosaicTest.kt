package dev.hermeskotlin.ui.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How pictures share a row: the small ones under a reply's picture, and a chat's own on its Files page. */
class PictureMosaicTest {
    private fun widths(vararg shapes: Float, room: Int?) =
        mosaicWidths(shapes.toList(), height = 58, room = room, gap = 4, least = 48)

    @Test
    fun aFewPicturesAreDrawnOutToTheWidthOfTheOneAboveThem() {
        assertEquals(listOf(117, 117, 117), widths(PHOTO, PHOTO, PHOTO, room = 360))
        // All by the same part, so a wide one stays as much wider than its neighbour as it was.
        assertEquals(listOf(116, 232), widths(1f, 2f, room = 352))
        assertEquals(emptyList(), widths(room = 360))
    }

    @Test
    fun manyPicturesAreDrawnInOnlyWhileAFingerFindsEachOfThem() {
        assertEquals(List(5) { 62 }, widths(*FloatArray(5) { PHOTO }, room = 328))
        // Eight of them would be too narrow: they keep their own widths, and the row scrolls.
        assertEquals(List(8) { 77 }, widths(*FloatArray(8) { PHOTO }, room = 328))
    }

    @Test
    fun aTallPictureKeepsAFingersRoomAndAStripIsCutShort() {
        assertEquals(listOf(48, 77, 77), widths(0.5f, PHOTO, PHOTO, room = 200))
        assertEquals(listOf(48), widths(0.25f, room = null))
        assertEquals(listOf(127), widths(10f, room = null))
    }

    @Test
    fun aRowEndsLevelWithItsRoomOrRunsOnPastIt() {
        for (count in 1..9) {
            val shapes = FloatArray(count) { 0.6f + it * 0.3f }
            for (room in 240..560 step 8) {
                val drawn = widths(*shapes, room = room)
                val taken = drawn.sum() + 4 * (count - 1)
                val scrolls = taken > room && drawn == widths(*shapes, room = null)
                assertTrue(scrolls || taken in room - count..room, "$count pictures in $room: $drawn")
                assertTrue(drawn.all { it >= 48 }, "$count pictures in $room: $drawn")
            }
        }
    }

    @Test
    fun theRowsOfAPageTakeTurnsSoThatTheyNeverLineUpAsATable() {
        assertEquals(listOf(2, 3, 2), mosaicRows(7, across = 2))
        assertEquals(listOf(3, 4, 3, 2), mosaicRows(12, across = 3))
    }

    @Test
    fun noPictureIsLeftByItselfInTheLastRow() {
        assertEquals(listOf(3), mosaicRows(3, across = 2))
        assertEquals(listOf(2, 2, 2), mosaicRows(6, across = 2))
        assertEquals(listOf(2, 3, 3), mosaicRows(8, across = 2))
        for (across in 2..6) for (count in 2..60) {
            val rows = mosaicRows(count, across)
            assertEquals(count, rows.sum())
            assertTrue(rows.all { it in 2..across + 1 }, "$count pictures, $across across: $rows")
        }
    }

    @Test
    fun aChatsOnlyPictureHasARowToItself() {
        assertEquals(listOf(1), mosaicRows(1, across = 2))
        assertEquals(emptyList(), mosaicRows(0, across = 2))
    }

    private companion object {
        const val PHOTO = 4f / 3f
    }
}
