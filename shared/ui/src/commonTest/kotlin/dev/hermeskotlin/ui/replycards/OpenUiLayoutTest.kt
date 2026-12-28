package dev.hermeskotlin.ui.replycards

import dev.hermeskotlin.core.replycards.ReplyDataCard.Trend
import dev.hermeskotlin.core.uicards4.OpenUiLang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class OpenUiLayoutTest {
    private fun card(source: String) = assertNotNull(OpenUiLang.parse(source))

    @Test fun figuresInARowAreOnePart() {
        val root = card("""root = Stack([Text("Trip"), Stat("Cost", "$120"), Card([Stat("Nights", "2")], "success"), Text("Rail"), Stat("Trains", "3")])""")
        assertEquals(listOf(listOf("Text"), listOf("Stat", "Card"), listOf("Text"), listOf("Stat")), openUiParts(root.children(0)).map { part -> part.map { it.name } })
    }

    @Test fun aGroupOfSeveralThingsIsNotAFigure() {
        val root = card("""root = Stack([Stat("Cost", "$120"), Card([Stat("Nights", "2"), Text("Friday to Sunday")])])""")
        assertEquals(2, openUiParts(root.children(0)).size)
    }

    @Test fun oneFigureLeadsAndOneKeyIsLit() {
        val root = card(
            """root = Stack([Grid([Card([Stat("Cost", "$120")]), Card([Stat("Nights", "2")])]), Button("Cancel the trip", "Cancel", "danger"), Button("Compare routes", "Compare"), Button("Show trains", "Trains")])""",
        )
        val leads = openUiLeads(root)
        assertEquals("Cost", leads.figure?.string(0))
        assertEquals("Compare routes", leads.key?.string(0))
    }

    @Test fun aFormsKeyIsLitBeforeAnyButtons() {
        val root = card("""root = Stack([Button("Compare routes", "Compare"), Form("trip", "Trip details", [Input("place", "Destination")])])""")
        assertSame(root.children(0)[1], openUiLeads(root).key)
        assertNull(openUiLeads(root).figure)
    }

    @Test fun aChangeSaysWhichWayItWent() {
        assertEquals(Trend.Up, changeTrend("+8%"))
        assertEquals(Trend.Up, changeTrend("12"))
        assertEquals(Trend.Down, changeTrend("-3 %"))
        assertEquals(Trend.Down, changeTrend("−1,5"))
        assertEquals(Trend.Flat, changeTrend("0%"))
        assertEquals(Trend.Flat, changeTrend("0,0 %"))
        assertNull(changeTrend("since Friday"))
        assertNull(changeTrend(""))
    }
}
