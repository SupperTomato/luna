package dev.hermeskotlin.ui.magpie

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the kit's charts and marked texts work out before they are drawn. */
class MagpieKitTest {

    @Test
    fun thePeakIsTheLatestOfTheHighest() {
        assertEquals(3, magpiePeak(listOf(1.0, 4.0, 2.0, 4.0, 0.0)))
        assertNull(magpiePeak(listOf(0.0, 0.0)), "a chart of nothing has no peak to name")
        assertNull(magpiePeak(emptyList()))
    }

    @Test
    fun anHoursDotGrowsByItsAreaAndStaysInSight() {
        assertEquals(1f, magpieHourLight(10.0, 10.0))
        assertEquals(0.5f, magpieHourLight(2.5, 10.0))
        assertEquals(0.3f, magpieHourLight(0.1, 10.0), "a quiet hour is still a dot")
    }

    @Test
    fun anHourOfNothingIsNotAnHourStillToCome() {
        assertEquals(0f, magpieHourLight(0.0, 10.0))
        assertNull(magpieHourLight(null, 10.0))
    }

    @Test
    fun onlyWhatWasPutIntoASentenceIsMarked() {
        val said = magpieMarkIn("Ask %1\$s when it comes.", "Mara Lind", Color.White)
        assertEquals("Ask Mara Lind when it comes.", said.joinToString("") { it.words })
        assertEquals(listOf("Mara Lind"), said.filter { it.ink != null }.map { it.words })
    }

    @Test
    fun aSentenceWithoutAGapStandsAsItIs() {
        val said = magpieMarkIn("Nothing was swapped.", "Mara Lind", Color.White)
        assertEquals("Nothing was swapped.", said.single().words)
        assertNull(said.single().ink)
    }
}
