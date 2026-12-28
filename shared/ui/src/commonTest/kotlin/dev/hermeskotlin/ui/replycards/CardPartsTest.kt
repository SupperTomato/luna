package dev.hermeskotlin.ui.replycards

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How a card sets a figure, the columns of a table, the scale, names and labels of a chart, and what stands under a reply. */
class CardPartsTest {
    @Test
    fun centsAndUnitsStandApartFromTheFigure() {
        val values = mapOf(
            "$4.20" to ("$4" to ".20"),
            "4,20 €" to ("4" to ",20 €"),
            "€1.299,00" to ("€1.299" to ",00"),
            "USD 12.50" to ("USD 12" to ".50"),
            "$9.99/mo" to ("$9" to ".99/mo"),
            "120 g" to ("120" to " g"),
            "+12%" to ("+12" to "%"),
            "12.5 km" to ("12.5" to " km"),
            "1,204 steps" to ("1,204" to " steps"),
            "18 °C" to ("18" to " °C"),
            "18°C" to ("18°" to "C"),
        )
        values.forEach { (value, parts) -> assertEquals(parts, figureParts(value).run { figure to rest }, value) }
    }

    @Test
    fun whatIsNotOneNumberStaysWhole() {
        for (value in listOf("18°", "12:45", "4h 35m", "3 of 5", "2 : 1", "72/100", "2026-03-14", "$1,204", "12.50", "v2", "Partly cloudy", "")) {
            assertEquals(FigureParts(value, ""), figureParts(value), value)
        }
    }

    @Test
    fun aTemperatureIsReadHoweverItIsWritten() {
        assertEquals(6f, degrees("6°"))
        assertEquals(-3f, degrees("−3 °C"))
        assertEquals(18.5f, degrees("18,5°"))
        assertNull(degrees("mild"))
    }

    // ── Tables ───────────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun spareRoomGoesToTheColumnsOfWords() {
        val natural = listOf(90, 40, 50)
        assertEquals(listOf(210, 40, 50), cardColumnWidths(natural, natural, listOf(true, false, false), room = 300, comfortable = 560, widest = 220))
        // On a wide pane the table stops growing, so a name and its figure stay close.
        assertEquals(400, cardColumnWidths(natural, natural, listOf(true, false, false), room = 900, comfortable = 400, widest = 220).sum())
    }

    @Test
    fun aPhraseWrapsBeforeTheTableScrolls() {
        assertEquals(listOf(80, 220), cardColumnWidths(listOf(80, 400), listOf(80, 96), listOf(true, true), room = 300, comfortable = 560, widest = 220))
    }

    @Test
    fun aTableThatCannotFitKeepsEveryColumnReadable() {
        val widths = cardColumnWidths(listOf(200, 300, 300), listOf(100, 220, 220), listOf(true, true, true), room = 300, comfortable = 560, widest = 220)
        assertEquals(listOf(120, 220, 220), widths)
    }

    @Test
    fun aColumnIsSetToTheEndOnlyWhenAllOfItIsFigures() {
        val rows = listOf(listOf("Ferry", "12 ms", "3"), listOf("Bus", "—", "soon"), listOf("Tram", "9 ms", "1"))
        assertEquals(listOf(false, true, false), List(3) { isFigureColumn(rows, it) })
        assertFalse(isFigureColumn(listOf(listOf("", "—")), 1))
    }

    @Test
    fun aCopyForASpreadsheetKeepsItsColumns() {
        assertEquals("Stop\tTime\nHarbour quay\t\nOld town\t9:40", tabbedTable(listOf("Stop", "Time"), listOf(listOf("Harbour\tquay"), listOf("Old town", "9:40")), columns = 2))
    }

    @Test
    fun onlyACellThatIsAnAddressIsALink() {
        assertTrue(isWebAddress("https://example.org/ferries"))
        assertFalse(isWebAddress("see https://example.org"))
        assertFalse(isWebAddress("example.org"))
        assertFalse(isWebAddress("https://"))
    }

    // ── Charts ───────────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun barsStandOnZeroUnderARoundFigure() {
        assertEquals(ChartScale(0.0, 20.0, listOf(0.0, 10.0, 20.0)), chartScale(listOf(12.0, 18.5), fromZero = true))
        // Whole values get whole lines.
        assertEquals(listOf(0.0, 3.0, 6.0), chartScale(listOf(3.0, 5.0), fromZero = true).lines)
        assertEquals(listOf(-3.0, 0.0, 12.0), chartScale(listOf(-3.0, 12.0), fromZero = true).lines)
    }

    @Test
    fun aLineFarFromZeroShowsItsUpsAndDowns() {
        val scale = chartScale(listOf(98.0, 101.0, 104.0), fromZero = false)
        assertEquals(listOf(96.0, 100.0, 104.0), scale.lines)
        assertEquals(0.0, chartScale(listOf(2.0, 101.0), fromZero = false).bottom)
        assertEquals(0.0, chartScale(listOf(70.0, 70.0), fromZero = false).bottom)
    }

    @Test
    fun nothingToDrawStillHasAScale() {
        assertTrue(chartScale(emptyList(), fromZero = true).run { top > bottom })
        assertTrue(chartScale(listOf(0.0, 0.0), fromZero = false).run { top > bottom })
    }

    @Test
    fun namesAtTheEndOfTheirLinesNeverCoverEachOther() {
        assertEquals(listOf(45f, 55f, 15f), spreadApart(listOf(50f, 52f, 20f), listOf(10f, 10f, 10f), from = 0f, to = 100f))
        assertEquals(listOf(80f, 90f), spreadApart(listOf(95f, 97f), listOf(10f, 10f), from = 0f, to = 100f))
    }

    @Test
    fun labelsAreLeftOutEvenlyAndTheLastOneStays() {
        val centres = List(6) { 20f + 40f * it }
        assertEquals((0..5).toList(), axisLabels(centres, List(6) { 30f }, air = 4f, to = 240f).map { it.first })
        assertEquals(listOf(0, 2, 5), axisLabels(centres, List(6) { 50f }, air = 4f, to = 240f).map { it.first })
        // Two that can't both be shown: the first.
        assertEquals(listOf(0), axisLabels(listOf(20f, 60f), listOf(70f, 70f), air = 4f, to = 80f).map { it.first })
    }

    // ── Under a reply ────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun keysShareALineOnlyWhereAllOfThemFit() {
        assertEquals(3, keyColumns(listOf(90, 110, 80), room = 312, gap = 8))
        assertEquals(1, keyColumns(listOf(130, 110, 180), room = 312, gap = 8))
        assertEquals(1, keyColumns(listOf(300), room = 312, gap = 8))
    }

    @Test
    fun keysThatWrapStandInEqualColumns() {
        assertEquals(3, keyColumns(List(6) { 90 }, room = 312, gap = 8))
        assertEquals(2, keyColumns(List(6) { 120 }, room = 312, gap = 8))
        // Never three and a lone fourth.
        assertEquals(2, keyColumns(List(4) { 90 }, room = 312, gap = 8))
    }

    @Test
    fun aFileSaysOnlyTheLinesThatCameOrWent() {
        assertEquals("+40 −12", changedLines(40, 12))
        assertEquals("+40", changedLines(40, 0))
        assertEquals("−3", changedLines(0, 3))
        assertEquals("", changedLines(0, 0))
    }

    @Test
    fun whatARunCostIsSaidToTheCent() {
        assertEquals("$0.50", dollars(0.5))
        assertEquals("$12.05", dollars(12.049))
        assertEquals("<$0.01", dollars(0.0004))
        assertEquals("$0.00", dollars(0.0))
    }

    @Test
    fun aToolIsNamedInWords() {
        assertEquals("Web search", toolWords("web_search"))
        assertEquals("Create issue", toolWords("mcp__tracker__create_issue"))
        assertEquals("Terminal", toolWords("terminal"))
        assertEquals("__", toolWords("__"))
    }
}
