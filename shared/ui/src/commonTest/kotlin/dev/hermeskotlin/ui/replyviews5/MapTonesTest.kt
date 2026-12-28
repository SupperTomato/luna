package dev.hermeskotlin.ui.replyviews5

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How the tiles of a places card's map are toned to the page they stand on. */
class MapTonesTest {
    /** One pixel of a tile after toning, each channel from 0 to 255. */
    private fun toned(night: Boolean, red: Int, green: Int, blue: Int): List<Int> {
        val m = mapTones(night).values
        return (0..2).map { row ->
            (m[row * 5] * red + m[row * 5 + 1] * green + m[row * 5 + 2] * blue + m[row * 5 + 4]).roundToInt().coerceIn(0, 255)
        }
    }

    @Test
    fun byDayPaperStaysPaperAndInkStaysInk() {
        assertEquals(listOf(255, 255, 255), toned(false, 255, 255, 255))
        assertEquals(listOf(0, 0, 0), toned(false, 0, 0, 0))
    }

    @Test
    fun atNightThePaperIsDarkAndTheNamesAreLight() {
        assertEquals(listOf(14, 14, 14), toned(true, 255, 255, 255))
        assertEquals(listOf(235, 235, 235), toned(true, 0, 0, 0))
    }

    @Test
    fun waterKeepsATraceOfItsColour() {
        for (night in listOf(true, false)) {
            val (red, _, blue) = toned(night, 170, 211, 223)
            assertTrue(blue > red, "blue $blue, red $red at night: $night")
        }
    }
}
