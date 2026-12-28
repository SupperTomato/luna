package dev.hermeskotlin.ui.chat

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The sums behind the media viewer's position, the players' seek bar and the video window's buttons. */
class ObsidianMediaTest {
    @Test
    fun seekingFollowsTheThumbRatherThanTheBarsOuterEdge() {
        assertEquals(0f, seekFraction(x = 6f, width = 212f, inset = 6f, rtl = false))
        assertEquals(0.5f, seekFraction(x = 106f, width = 212f, inset = 6f, rtl = false))
        assertEquals(1f, seekFraction(x = 206f, width = 212f, inset = 6f, rtl = false))
    }

    @Test
    fun seekingRunsFromTheRightInARightToLeftLayout() {
        assertEquals(1f, seekFraction(x = 6f, width = 212f, inset = 6f, rtl = true))
        assertEquals(0.75f, seekFraction(x = 56f, width = 212f, inset = 6f, rtl = true))
        assertEquals(0f, seekFraction(x = 206f, width = 212f, inset = 6f, rtl = true))
    }

    @Test
    fun aDragPastEitherEndStaysInsideTheClip() {
        assertEquals(0f, seekFraction(x = -40f, width = 212f, inset = 6f, rtl = false))
        assertEquals(1f, seekFraction(x = 900f, width = 212f, inset = 6f, rtl = false))
        assertEquals(1f, seekFraction(x = -40f, width = 212f, inset = 6f, rtl = true))
        assertEquals(0f, seekFraction(x = 900f, width = 212f, inset = 6f, rtl = true))
    }

    @Test
    fun aBarWithNoRoomForItsThumbSeeksToTheStartInsteadOfDividingByZero() {
        for (rtl in listOf(false, true)) {
            assertEquals(0f, seekFraction(x = 4f, width = 0f, inset = 6f, rtl = rtl))
            assertEquals(0f, seekFraction(x = 4f, width = 12f, inset = 6f, rtl = rtl))
        }
    }

    @Test
    fun aClipIsNowhereThroughUntilItSaysHowLongItIs() {
        assertEquals(0f, PlaybackState("song", positionMs = 30_000).played)
        assertEquals(0f, PlaybackState("song", positionMs = 30_000, durationMs = 0).played)
        assertEquals(0.25f, PlaybackState("song", positionMs = 30_000, durationMs = 120_000).played)
        // A player can report a moment past the end.
        assertEquals(1f, PlaybackState("song", positionMs = 120_400, durationMs = 120_000).played)
    }

    @Test
    fun theViewerCountsPicturesFromOne() {
        assertEquals("1 / 2", galleryPosition(index = 0, count = 2))
        assertEquals("5 / 5", galleryPosition(index = 4, count = 5))
    }

    @Test
    fun aPictureOnItsOwnOrGoneFromTheGalleryHasNoPosition() {
        assertNull(galleryPosition(index = 0, count = 1))
        assertNull(galleryPosition(index = 0, count = 0))
        assertNull(galleryPosition(index = -1, count = 3))
        assertNull(galleryPosition(index = 3, count = 3))
    }

    @Test
    fun aNarrowVideoWindowMovesFullScreenBelowClose() {
        assertTrue(expandBelow(width = 84.dp, target = 48.dp))
        assertFalse(expandBelow(width = 96.dp, target = 48.dp))
        assertFalse(expandBelow(width = 160.dp, target = 48.dp))
    }
}
