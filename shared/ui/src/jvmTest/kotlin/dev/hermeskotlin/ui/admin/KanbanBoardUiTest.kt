package dev.hermeskotlin.ui.admin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import dev.hermeskotlin.core.admin.KanbanBoard
import dev.hermeskotlin.core.admin.KanbanBoards
import dev.hermeskotlin.core.kanban4.Kanban4BoardView
import dev.hermeskotlin.core.kanban4.Kanban4Column
import dev.hermeskotlin.core.kanban4.Kanban4Task
import dev.hermeskotlin.core.kanban4.Kanban4TaskDetail
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.HermesLook
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.chat.LocalLunaSheetInline
import kotlin.test.Test
import kotlin.test.assertEquals

/** The board in the height a page gives it: one lane at a time on a phone, all of them in a wide window. All invented. */
@OptIn(ExperimentalTestApi::class)
class KanbanBoardUiTest {

    private val view = Kanban4BoardView(
        columns = listOf(
            Kanban4Column("todo", List(12) { Kanban4Task("t_$it", "Plan part $it", status = "todo") }),
            Kanban4Column("scheduled", listOf(Kanban4Task("t_s", "Water the plants", status = "scheduled"))),
            Kanban4Column("running", listOf(Kanban4Task("t_w", "Summarise the week", status = "running", assignee = "writer"))),
        ),
        now = 10,
    )
    private val boards = KanbanBoards(
        listOf(KanbanBoard("default", "Default", current = true, total = 14), KanbanBoard("q1", "Q1 launch", total = 4)),
        current = "default",
    )

    @Test
    fun aLanesNameShowsItsTasksAndNewTaskKeepsToTheFoot() = page {
        showBoard()
        // Twelve tasks run on past the page; the key under them doesn't go with them.
        onNodeWithText("Plan part 0").assertIsDisplayed()
        onNodeWithText("New task").assertIsDisplayed()
        onNodeWithText("Running").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Summarise the week").assertIsDisplayed()
    }

    @Test
    fun theLanesAreSwipedThrough() = page {
        showBoard()
        onNodeWithText("Plan part 0").performTouchInput { swipeLeft() }
        waitForIdle()
        // Scheduled comes after To do.
        onNodeWithText("Water the plants").assertIsDisplayed()
    }

    @Test
    fun aWideWindowShowsEveryLaneAtOnce() = page(width = 1280f, height = 720f) {
        showBoard()
        onNodeWithText("Plan part 0").assertIsDisplayed()
        onNodeWithText("Summarise the week").assertIsDisplayed()
        onNodeWithText("New task").assertIsDisplayed()
    }

    @Test
    fun aTappedTaskOpensAndAHeldOneMoves() = page {
        val opened = mutableListOf<String>()
        val moved = mutableListOf<String>()
        showBoard(opened = opened, moved = moved)
        onNodeWithText("Plan part 0").performClick()
        onNodeWithText("Plan part 1").performTouchInput { longClick() }
        waitForIdle()
        assertEquals(listOf("t_0"), opened)
        assertEquals(listOf("t_1"), moved)
    }

    @Test
    fun theBoardsNameOpensTheOthersAndTheDefaultOneIsNotArchived() = page {
        val picked = mutableListOf<String>()
        showBoard(picked = picked)
        onNodeWithText("Default, live").performClick()
        onNodeWithText("Rename").assertIsDisplayed()
        onNodeWithText("Archive").assertDoesNotExist()
        onNodeWithText("Q1 launch").performClick()
        waitForIdle()
        assertEquals(listOf("q1"), picked)
        // Picking one closes the sheet.
        onNodeWithText("Rename").assertDoesNotExist()
    }

    @Test
    fun aLongLetterKeepsItsKeyAtTheFoot() = page {
        val task = Kanban4Task("t_1", "Report", body = List(60) { "Step $it." }.joinToString("\n"), status = "todo")
        show { Kanban4TaskDetailView(task, Kanban4TaskDetail(task = task), 10, false, {}, true, {}, {}, {}) }
        onNodeWithText("Nobody has it yet").assertIsDisplayed()
        onNodeWithText("Move").assertIsDisplayed()
        onNodeWithText("Nothing yet").performScrollTo().assertIsDisplayed()
        onNodeWithText("Move").assertIsDisplayed()
    }

    private fun page(width: Float = 360f, height: Float = 640f, block: ComposeUiTest.() -> Unit) {
        runSkikoComposeUiTest(size = Size(width, height), density = Density(1f)) { block() }
    }

    private fun ComposeUiTest.showBoard(
        opened: MutableList<String> = mutableListOf(), moved: MutableList<String> = mutableListOf(), picked: MutableList<String> = mutableListOf(),
    ) {
        var lane by mutableStateOf("todo")
        show {
            Kanban4BoardView(
                Kanban4UiState(boards = boards, view = view, lane = lane, live = true),
                busy = false, onPickBoard = { picked += it }, onPickLane = { lane = it }, onOpen = { opened += it }, onNewTask = {}, onNewBoard = {},
                onRename = { _, _ -> }, onArchive = { _, _ -> }, onMove = { moved += it.id },
            )
        }
    }

    /** On a phone's look, with sheets drawn in place and nothing still on its way when a test looks. */
    private fun ComposeUiTest.show(content: @Composable () -> Unit) {
        setContent {
            ProvideAppLanguage("en") {
                CompositionLocalProvider(LocalDesktopLayout provides false, LocalLunaMotion provides false, LocalLunaSheetInline provides true) {
                    hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) { content() }
                }
            }
        }
    }
}
