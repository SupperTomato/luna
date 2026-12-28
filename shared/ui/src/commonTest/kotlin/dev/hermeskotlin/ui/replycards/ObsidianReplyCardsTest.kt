package dev.hermeskotlin.ui.replycards

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.replycards.ReplyDataCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How a data card uses the room it has, and what a chart says to someone who can't see it. */
class ObsidianReplyCardsTest {
    @Test
    fun figuresShareARowOnlyWhileEachHasRoom() {
        // The room inside a card on a 360 dp and a 320 dp phone, then the wider one at twice the text size.
        assertEquals(2, statColumns(302.dp, count = 4))
        assertEquals(2, statColumns(262.dp, count = 4))
        assertEquals(1, statColumns(151.dp, count = 4))
        // A wide window stops at three, so the figures stay a few to look at and not a wall of tiles.
        assertEquals(3, statColumns(900.dp, count = 6))
    }

    @Test
    fun aRowNeverHasMoreColumnsThanFigures() {
        assertEquals(1, statColumns(900.dp, count = 1))
        assertEquals(2, statColumns(900.dp, count = 2))
        assertEquals(1, statColumns(0.dp, count = 0))
    }

    @Test
    fun columnsStandSideBySideOnlyWhenAllOfThemFit() {
        assertFalse(fitsSideBySide(302.dp, count = 2, each = 160.dp, gap = 20.dp))
        assertTrue(fitsSideBySide(340.dp, count = 2, each = 160.dp, gap = 20.dp), "Exactly enough room is enough")
        assertTrue(fitsSideBySide(354.dp, count = 2, each = 160.dp, gap = 20.dp))
        assertFalse(fitsSideBySide(354.dp, count = 3, each = 160.dp, gap = 20.dp))
        assertFalse(fitsSideBySide(354.dp, count = 0, each = 160.dp, gap = 20.dp))
    }

    @Test
    fun aChartReadsAsItsPoints() {
        val one = chart(listOf("Mon", "Tue"), listOf(ReplyDataCard.Series("in", listOf(12.0, 18.5))), unit = "km")
        assertEquals("Mon: 12 km; Tue: 18.5 km", chartWords(one))

        val two = chart(
            listOf("Mon", "Tue"),
            listOf(ReplyDataCard.Series("in", listOf(12.0, 18.0)), ReplyDataCard.Series("out", listOf(4.0, null))),
        )
        assertEquals("Mon: in 12, out 4; Tue: in 18", chartWords(two))
    }

    @Test
    fun aLabelWithoutAValueIsLeftOut() {
        val gap = chart(listOf("Mon", "Tue", "Wed"), listOf(ReplyDataCard.Series("", listOf(1.0, null))))
        assertEquals("Mon: 1", chartWords(gap))
    }

    private fun chart(labels: List<String>, series: List<ReplyDataCard.Series>, unit: String = "") =
        ReplyDataCard.Chart(ReplyDataCard.ChartKind.Bar, "Distance", labels, series, unit)
}
