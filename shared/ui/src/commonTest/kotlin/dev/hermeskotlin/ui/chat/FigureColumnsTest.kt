package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.media.DelimitedTable
import dev.hermeskotlin.core.media.parseDelimited
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which columns of a table are set level at the right: those of figures, and no others. */
class FigureColumnsTest {
    private fun figures(text: String) = figureColumns(parseDelimited(text, ','))

    @Test
    fun aColumnOfFiguresIsToldFromOneOfWords() {
        assertEquals(setOf(1), figures("City,Nights\nLisbon,3\nPorto,12"))
    }

    @Test
    fun signsCurrenciesUnitsAndGroupsAreFigures() {
        assertEquals(setOf(0), figures("Amount\n-12.50\n+2\n€ 1200\n\"1,200.00\"\n40%\n3 kg"))
    }

    @Test
    fun anEmptyCellSaysNothingAboutItsColumn() {
        assertEquals(setOf(1), figures("Day,Cost,Note\nMonday,,\nTuesday,14,"))
    }

    @Test
    fun datesAndWordsThatStartWithAFigureStayWords() {
        assertEquals(emptySet(), figures("When,Where\n2026-01-02,3rd floor\n2026-01-03,2nd floor"))
    }

    @Test
    fun aTablesNamesAreNeverItsFigures() {
        assertEquals(emptySet(), figures("2024,2025"))
        assertEquals(setOf(0, 1), figures("2024,2025\n7,9"))
        assertEquals(emptySet(), figureColumns(DelimitedTable(emptyList(), more = false)))
    }
}
