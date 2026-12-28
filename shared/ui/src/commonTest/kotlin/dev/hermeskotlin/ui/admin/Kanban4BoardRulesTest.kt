package dev.hermeskotlin.ui.admin

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.kanban4.Kanban4Comment
import dev.hermeskotlin.core.kanban4.Kanban4Event
import dev.hermeskotlin.core.kanban4.Kanban4Progress
import dev.hermeskotlin.core.kanban4.Kanban4Run
import dev.hermeskotlin.core.kanban4.Kanban4Task
import dev.hermeskotlin.core.kanban4.Kanban4TaskDetail
import dev.hermeskotlin.core.kanban4.Kanban4Workflow
import dev.hermeskotlin.designsystem.components.PhaseTone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** How the board and a task's page read what the gateway sends: moons, moves, how wide a lane is, and a task's story. */
class Kanban4BoardRulesTest {

    @Test
    fun aTasksMoonFillsAsItGetsOn() {
        val lit = listOf("todo", "scheduled", "ready", "running", "review", "done").map { kanban4Moon(it).lit }
        assertEquals(lit.sorted(), lit)
        assertEquals(0f, lit.first())
        assertEquals(1f, lit.last())
        // It waits for the user, however far it had come.
        assertEquals(PhaseTone.NeedsYou, kanban4Moon("blocked").tone)
        // A lane only the gateway knows claims nothing.
        assertEquals(0f, kanban4Moon("somewhere").lit)
    }

    @Test
    fun aRunningTaskIsNeitherDarkNorFull() {
        assertEquals(0.5f, kanban4Moon("running").lit)
        assertEquals(0.5f, kanban4Moon("running", Kanban4Progress(0, 0)).lit)
        assertEquals(0.75f, kanban4Moon("running", Kanban4Progress(3, 4)).lit)
        assertEquals(0.2f, kanban4Moon("running", Kanban4Progress(0, 4)).lit)
        assertEquals(0.9f, kanban4Moon("running", Kanban4Progress(4, 4)).lit)
        // Only what runs is measured by its subtasks.
        assertEquals(1f, kanban4Moon("done", Kanban4Progress(1, 4)).lit)
    }

    @Test
    fun aBlockedTaskIsNotMovedToReadyByHand() {
        assertFalse("ready" in kanban4Moves("blocked"))
        assertTrue("todo" in kanban4Moves("blocked"))
        assertEquals(Kanban4Workflow.movesFrom("todo"), kanban4Moves("todo"))
        assertEquals(emptyList(), kanban4Moves("somewhere"))
    }

    @Test
    fun lanesWithTasksShareWhatTheEmptyOnesLeave() {
        val widths = kanban4LaneWidths(900.dp, listOf(true, false, false))
        assertEquals(widths[1], widths[2])
        assertTrue(widths[0] < widths[1])
        assertTrue(widths.reduce { a, b -> a + b } < 900.dp, "no air is left between $widths")
    }

    @Test
    fun aLaneIsNeitherTooNarrowToReadNorTooWide() {
        assertTrue(kanban4LaneWidths(720.dp, List(8) { false }).all { it >= 260.dp })
        assertTrue(kanban4LaneWidths(1480.dp, listOf(false)).single() <= 400.dp)
        // With nothing on the board every lane is only its name.
        assertEquals(1, kanban4LaneWidths(720.dp, List(8) { true }).distinct().size)
    }

    private val detail = Kanban4TaskDetail(
        task = Kanban4Task("t_1", "Report"),
        comments = listOf(Kanban4Comment(1, "ops", "Looks fine.", 60)),
        runs = listOf(Kanban4Run(7, "writer", "done", startedAt = 40)),
        events = listOf(
            Kanban4Event(1, "t_1", kind = "created", createdAt = 10),
            Kanban4Event(2, "t_1", runId = 7, kind = "claimed", createdAt = 40),
            Kanban4Event(3, "t_1", runId = 7, kind = "completed", createdAt = 50),
            Kanban4Event(4, "t_1", kind = "commented", createdAt = 60),
        ),
    )

    @Test
    fun aTasksStoryIsToldNewestFirstAndOnce() {
        val story = kanbanHistory(detail)
        assertEquals(3, story.size)
        assertEquals("Looks fine.", assertIs<KanbanEntry.Said>(story[0]).comment.body)
        // What the gateway puts down to a run is told with it, in the order it came.
        assertEquals(listOf("claimed", "completed"), assertIs<KanbanEntry.Ran>(story[1]).steps.map { it.kind })
        assertEquals("created", assertIs<KanbanEntry.Noted>(story[2]).event.kind)
    }

    @Test
    fun eventsWithoutTheirRunOrCommentStandByThemselves() {
        val story = kanbanHistory(detail.copy(comments = emptyList(), runs = emptyList()))
        assertEquals(listOf("commented", "completed", "claimed", "created"), story.map { assertIs<KanbanEntry.Noted>(it).event.kind })
    }

    @Test
    fun aLongStoryKeepsItsLatestEvents() {
        val events = List(50) { Kanban4Event(it.toLong(), "t_1", kind = "status", createdAt = it.toLong()) }
        val story = kanbanHistory(Kanban4TaskDetail(task = Kanban4Task("t_1"), events = events))
        assertEquals(KANBAN_EVENTS_SHOWN, story.size)
        assertEquals(49L, story.first().at)
    }

    @Test
    fun theRecoveryKeyNeedsABlockedTaskItsBoardAndSomewhereToSendIt() {
        val blocked = Kanban4TaskDetail(task = Kanban4Task("t_1", status = "blocked"))
        assertTrue(kanbanCanRecover(blocked, "ops") {})
        assertFalse(kanbanCanRecover(blocked, null) {})
        assertFalse(kanbanCanRecover(blocked, "ops", null))
        assertFalse(kanbanCanRecover(null, "ops") {})
        assertFalse(kanbanCanRecover(Kanban4TaskDetail(task = Kanban4Task("t_1", status = "todo")), "ops") {})
    }

    @Test
    fun aFleetsCountsKeepTheBoardsOrder() {
        val counts = mapOf("done" to 5, "somewhere" to 1, "todo" to 2, "blocked" to 0, "running" to 3)
        assertEquals(listOf("todo" to 2, "running" to 3, "done" to 5, "somewhere" to 1), kanbanLaneOrder(counts))
    }
}
