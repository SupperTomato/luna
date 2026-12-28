package dev.hermeskotlin.ui.admin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.admin.AdminJson
import dev.hermeskotlin.core.kanban4.Kanban4TaskDetail
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RunTasks85Test {
    @Test
    fun unblockRequiresASeparateConfirmationForTheDisplayedCardAndBoard() = runSkikoComposeUiTest(size = Size(360f, 800f)) {
        val detail = AdminJson.decodeFromString(Kanban4TaskDetail.serializer(), """{"task":{"id":"t_1","status":"blocked"}}""")
        val confirmed = mutableListOf<Kanban4TaskDetail>()
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalDesktopLayout provides false) {
                    AdminScaffold("Report", {}) {
                        KanbanTaskReview(detail, "ops", false) { confirmed += it }
                    }
                }
            }
        }
        onNodeWithText("Unblock task").performClick()
        onNodeWithText("Unblock t_1 on ops", substring = true).assertIsDisplayed()
        onNodeWithText("Cancel").performClick()
        waitForIdle()
        assertEquals(0, confirmed.size)
        onNodeWithText("Unblock task").performClick()
        onAllNodesWithText("Unblock task").onLast().performClick()
        waitForIdle()
        assertEquals(listOf(detail), confirmed)
    }

    @Test
    fun dependencyAndRunReplayShowTheReasonNotTheWholePayload() = runSkikoComposeUiTest(size = Size(360f, 800f)) {
        val detail = AdminJson.decodeFromString(Kanban4TaskDetail.serializer(), """
            {"task":{"id":"t_1","title":"Report","status":"blocked","block_kind":"needs_input","block_recurrences":2,
             "diagnostics":[{"severity":"warning","title":"Repeated blocks","detail":"Check the inputs"}]},
             "links":{"parents":["t_2"],"children":["t_3"]},"link_tasks":[{"id":"t_2","title":"Gather notes","status":"todo"}],
             "runs":[{"id":7,"status":"blocked","profile":"alpha","summary":"First draft saved","error":"Missing input"}],
             "events":[{"id":2,"task_id":"t_1","run_id":7,"kind":"claimed","payload":{"lock":"never display"}},
                       {"id":3,"task_id":"t_1","run_id":7,"kind":"blocked","payload":{"reason":"Need a date"}}]}
        """)
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalDesktopLayout provides false) {
                    AdminScaffold("Report", {}) {
                        Kanban4TaskDetailView(detail.task, detail, 123, false, {}, true, {}, {}, {})
                    }
                }
            }
        }
        onNodeWithText("Check the inputs", substring = true).performScrollTo().assertIsDisplayed()
        onNodeWithText("Gather notes").performScrollTo().assertIsDisplayed()
        onNodeWithText("t_3").performScrollTo().assertIsDisplayed()
        onNodeWithText("Missing input", substring = true).performScrollTo().assertIsDisplayed()
        onNodeWithText("First draft saved", substring = true).assertExists()
        onNodeWithText("Replay run 7").performScrollTo().performClick()
        onNodeWithText("1 / 2").performScrollTo().assertIsDisplayed()
        onNodeWithText("Next").performScrollTo().performClick()
        onNodeWithText("2 / 2").performScrollTo().assertIsDisplayed()
        onAllNodesWithText("Need a date", substring = true)[1].assertExists()
        onNodeWithText("never display", substring = true).assertDoesNotExist()
    }
}
