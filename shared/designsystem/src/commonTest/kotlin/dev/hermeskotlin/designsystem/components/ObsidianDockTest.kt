package dev.hermeskotlin.designsystem.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The names under the dock's icons: one size for all, smaller where a long one asks for it, none rather than one cut. */
class ObsidianDockTest {

    @Test
    fun namesThatFitKeepTheSizeTheyAskFor() {
        assertEquals(1f, dockTitleScale(widths = listOf(30f, 60f, 22f), rooms = listOf(60f, 60f, 56f), least = 0.8f))
    }

    @Test
    fun theTightestNameSetsOneSizeForAll() {
        // The second runs over its room by more than the third does.
        val scale = assertNotNull(dockTitleScale(widths = listOf(30f, 66f, 57f), rooms = listOf(60f, 60f, 56f), least = 0.8f))
        assertEquals(60f / 66f, scale, 0.0001f)
    }

    @Test
    fun aNameThatWouldBeTooSmallToReadLeavesTheIconsAlone() {
        assertNotNull(dockTitleScale(widths = listOf(100f), rooms = listOf(80f), least = 0.8f))
        assertNull(dockTitleScale(widths = listOf(100f, 20f), rooms = listOf(79f, 79f), least = 0.8f))
    }

    @Test
    fun aDockWithNoRoomAtAllShowsNoNames() {
        assertNull(dockTitleScale(widths = listOf(30f), rooms = listOf(-4f), least = 0.8f))
    }
}
