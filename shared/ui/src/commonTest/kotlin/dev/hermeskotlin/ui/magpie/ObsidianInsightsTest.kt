package dev.hermeskotlin.ui.magpie

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How the Magpie page's grids share out their width, from a 320 dp phone to a desktop window. */
class ObsidianInsightsTest {

    @Test
    fun aPhoneShowsTwoTilesToARow() {
        // 320, 360 and 412 dp phones, less the 24 dp margins.
        listOf(272.dp, 312.dp, 364.dp).forEach { width ->
            assertEquals(2, magpieStatColumns(count = 4, available = width, minTile = 150.dp), "at $width")
        }
    }

    @Test
    fun largeTextGetsTheWholeRowOnAPhone() {
        assertEquals(1, magpieStatColumns(count = 4, available = 328.dp, minTile = 150.dp, fontScale = 1.5f))
        assertEquals(2, magpieStatColumns(count = 4, available = 328.dp, minTile = 150.dp, fontScale = 1.15f))
        // A wide window still has room for several.
        assertEquals(4, magpieStatColumns(count = 4, available = 1068.dp, minTile = 150.dp, fontScale = 1.5f))
    }

    @Test
    fun aWideWindowShowsFourAndNeverLeavesOneTileAlone() {
        assertEquals(4, magpieStatColumns(count = 8, available = 1068.dp, minTile = 150.dp))
        // Five as three and two, not four and one.
        assertEquals(3, magpieStatColumns(count = 5, available = 1068.dp, minTile = 150.dp))
        // Four as two and two when only three fit.
        assertEquals(2, magpieStatColumns(count = 4, available = 480.dp, minTile = 150.dp))
        // Nothing evens seven out at three to a row, so the row stays full.
        assertEquals(3, magpieStatColumns(count = 7, available = 480.dp, minTile = 150.dp))
    }

    @Test
    fun fewTilesFillTheirRow() {
        assertEquals(1, magpieStatColumns(count = 1, available = 1068.dp, minTile = 150.dp))
        assertEquals(2, magpieStatColumns(count = 2, available = 1068.dp, minTile = 150.dp))
        assertEquals(3, magpieStatColumns(count = 3, available = 1068.dp, minTile = 150.dp))
    }

    @Test
    fun aLastRowOfOneIsEvenedOutWhenItCanBe() {
        assertEquals(3, magpieEvenRows(count = 5, fits = 4))
        assertEquals(2, magpieEvenRows(count = 4, fits = 3))
        // Full rows, and a last row of several, stay as wide as they fit.
        assertEquals(3, magpieEvenRows(count = 6, fits = 3))
        assertEquals(6, magpieEvenRows(count = 8, fits = 6))
        // Three at two to a row can't be evened out, and one to a row is one to a row.
        assertEquals(2, magpieEvenRows(count = 3, fits = 2))
        assertEquals(1, magpieEvenRows(count = 3, fits = 1))
        assertEquals(1, magpieEvenRows(count = 1, fits = 1))
    }

    @Test
    fun anAxisCentresItsLabelsAndKeepsTheEndsInside() {
        assertEquals(listOf<Int?>(0, 230, 480, 730, 960), magpieAxisStarts(List(5) { 40 }, available = 1000, gap = 8))
        // One label alone, and one wider than the line, still start inside it.
        assertEquals(listOf<Int?>(0), magpieAxisStarts(listOf(40), available = 1000, gap = 8))
        assertEquals(listOf<Int?>(0), magpieAxisStarts(listOf(400), available = 300, gap = 8))
    }

    @Test
    fun anAxisLeavesOutEveryOtherLabelRatherThanOverlap() {
        // A 320 dp phone: the second label would run into the first.
        assertEquals(listOf(0, null, 106, null, 211), magpieAxisStarts(List(5) { 45 }, available = 256, gap = 4))
    }

    @Test
    fun theHourGridFitsItsWidth() {
        // Between the margins of 320, 360 and 412 dp phones, then a desktop page.
        listOf(272.dp, 312.dp, 364.dp, 1036.dp).forEach { width ->
            val cell = magpieHourCell(width, names = 36.dp)
            assertTrue(cell >= 9.dp, "a cell of $cell at $width")
            assertTrue(36.dp + cell * 24 <= width + 0.5.dp, "24 cells of $cell at $width")
        }
        // No room at all still draws something rather than failing on a negative width.
        assertEquals(1.dp, magpieHourCell(30.dp, names = 36.dp))
    }
}
