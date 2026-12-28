package dev.hermeskotlin.ui.replycards

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import dev.hermeskotlin.core.replycards.MermaidDiagram
import dev.hermeskotlin.core.replycards.MermaidLayout
import dev.hermeskotlin.core.replycards.MermaidParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MermaidPictureTest {
    private class Placed(val boxes: Map<String, Rect>, val ways: List<FlowWay>) {
        fun way(from: String, to: String, nth: Int = 0) = ways.filter { it.edge.from == from && it.edge.to == to }[nth]
    }

    /** Boxes of 100 by 40, words of 60 by 18. */
    private fun placed(source: String): Placed {
        val flow = assertIs<MermaidDiagram.Flow>(MermaidParser.parse(source))
        val layout = MermaidLayout.flow(flow, size = { 100f to 40f }, gap = 20f, layerGap = 60f)
        val boxes = layout.boxes.associate { it.node.id to Rect(Offset(it.x, it.y), Size(it.width, it.height)) }
        val words = layout.lines.map { if (it.edge.label.isEmpty()) Size.Zero else Size(60f, 18f) }
        return Placed(boxes, flowWays(boxes, layout.lines, words, air = 16f))
    }

    @Test fun aStepOnRunsFromTheFootToTheHead() {
        val flow = placed("graph TD\nA --> B")
        val way = flow.way("A", "B")
        assertNull(way.rail)
        assertEquals(flow.boxes.getValue("A").bottomCenter, way.start)
        assertEquals(flow.boxes.getValue("B").topCenter, way.end)
    }

    @Test fun aStepPastABoxGoesRoundItOnTheLeft() {
        val flow = placed("graph TD\nA --> B --> C\nA --> C")
        val rail = assertNotNull(flow.way("A", "C").rail)
        assertTrue(rail < flow.boxes.getValue("B").left)
        assertNull(flow.way("A", "B").rail)
        assertNull(flow.way("B", "C").rail)
    }

    @Test fun aWayBackPassesEverythingBetweenOnTheRight() {
        val flow = placed("graph TD\nA --> B --> C\nB --> D\nC --> A")
        val rail = assertNotNull(flow.way("C", "A").rail)
        assertTrue(rail > flow.boxes.values.maxOf { it.right })
    }

    @Test fun aLongerWayBackRunsOutsideAShorterOne() {
        val flow = placed("graph TD\nA --> B --> C --> D\nD -->|again| A\nC -->|retry| B")
        val short = assertNotNull(flow.way("C", "B").rail)
        val long = assertNotNull(flow.way("D", "A").rail)
        // Half of either's words, so what they say stands side by side.
        assertTrue(long - short >= 60f)
    }

    @Test fun whatLinesSayWhereTheyPartStandsSideBySide() {
        val flow = placed("graph TD\nA -->|yes| B\nA -->|no| C")
        val yes = groundOf(flow.way("A", "B").words, Size(60f, 18f))
        val no = groundOf(flow.way("A", "C").words, Size(60f, 18f))
        assertTrue(!yes.overlaps(no))
        assertTrue(flow.boxes.values.none { it.overlaps(yes) || it.overlaps(no) })
    }

    @Test fun aSecondLineBetweenTheSameTwoIsSeen() {
        val flow = placed("graph TD\nA -->|by train| B\nA -->|by bus| B")
        assertNull(flow.way("A", "B").rail)
        assertNotNull(flow.way("A", "B", nth = 1).rail)
    }

    @Test fun aBoxThatLeadsToItselfHasItsLoopBesideIt() {
        val flow = placed("graph TD\nA --> A\nA --> B")
        val box = flow.boxes.getValue("A")
        val loop = flow.way("A", "A")
        assertEquals(box.right + 16f, loop.rail)
        assertTrue(loop.start.y in box.top..box.bottom && loop.end.y in box.top..box.bottom && loop.start.y < loop.end.y)
    }

    @Test fun linesOfASequenceStandAsFarApartAsWhatIsSaidBetweenThem() {
        val heads = listOf(60f, 60f, 60f)
        assertEquals(listOf(0f, 70f, 140f), lifelines(heads, emptyList(), air = 10f))
        assertEquals(listOf(0f, 120f, 190f), lifelines(heads, listOf(MessageSpan(0, 1, 120f)), air = 10f))
        // What a message past somebody lacks is shared by both gaps.
        assertEquals(listOf(0f, 100f, 200f), lifelines(heads, listOf(MessageSpan(0, 2, 200f)), air = 10f))
        assertEquals(listOf(0f), lifelines(listOf(60f), emptyList(), air = 10f))
    }

    @Test fun aDiagramIsSaidLineByLine() {
        val step = "from %1\$s to %2\$s"
        val flow = assertIs<MermaidDiagram.Flow>(MermaidParser.parse("graph LR\nA[Order] -->|paid| B[Ship]\nC[Refund]"))
        assertEquals("from Order to Ship: paid; Refund", flowWords(flow, step))
        val states = assertIs<MermaidDiagram.Flow>(MermaidParser.parse("stateDiagram-v2\n[*] --> Idle\nIdle --> Busy: start"))
        assertEquals("Idle; from Idle to Busy: start", flowWords(states, step))
        val talk = assertIs<MermaidDiagram.Sequence>(MermaidParser.parse("sequenceDiagram\nAnna->>Ben: Hello\nNote over Ben: thinks\nBen-->>Anna: Hi"))
        assertEquals("from Anna to Ben: Hello; thinks; from Ben to Anna: Hi", sequenceWords(talk, step))
    }
}
