package dev.hermeskotlin.ui.bedside

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How bedside mode sets its clock and its Moon in a window, and which part of the time is large. */
class BedsideFaceTest {

    @Test
    fun theMoonHangsBesideTheClockOnlyWhereThePhoneLiesOnItsSide() {
        for ((width, height) in listOf(360 to 720, 412 to 860, 320 to 520, 340 to 350)) assertFalse(bedsideFace(width.dp, height.dp).beside, "$width by $height")
        for ((width, height) in listOf(740 to 340, 860 to 400, 1200 to 700)) {
            val face = bedsideFace(width.dp, height.dp)
            assertTrue(face.beside, "$width by $height")
            assertTrue(face.moon <= height.dp && face.moon <= width.dp / 3, "the Moon takes ${face.moon} of $width by $height")
        }
    }

    @Test
    fun theClockGrowsWithTheWindowAndNeverGetsSmall() {
        val upright = listOf(350, 520, 720, 900).map { bedsideFace(360.dp, it.dp).clock }
        assertEquals(upright.sorted(), upright)
        assertTrue(bedsideFace(320.dp, 180.dp).clock >= 56.dp)
        // On its side the clock has the height to itself.
        assertTrue(bedsideFace(740.dp, 340.dp).clock > bedsideFace(340.dp, 340.dp).clock)
    }

    @Test
    fun onlyAShortWindowIsCompact() {
        assertEquals(listOf(true, true, false, false), listOf(340, 479, 480, 720).map { bedsideFace(360.dp, it.dp).compact })
    }

    /** "PM" reads beside the figures without taking their room, wherever a language puts it. */
    @Test
    fun whatStandsRoundTheFiguresIsSmall() {
        fun small(clock: String) = clockWords(clock).let { words ->
            assertEquals(clock, words.text)
            words.spanStyles.onEach { assertEquals(0.3.em, it.item.fontSize) }.map { words.text.substring(it.start, it.end) }
        }
        assertEquals(emptyList(), small("21:41"))
        assertEquals(listOf(" PM"), small("9:41 PM"))
        assertEquals(listOf("下午"), small("下午9:41"))
        assertEquals(emptyList(), small("noon"))
    }
}
