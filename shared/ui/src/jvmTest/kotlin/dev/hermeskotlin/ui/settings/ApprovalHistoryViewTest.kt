package dev.hermeskotlin.ui.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ApprovalDecision
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** The approval history: what was decided at a glance, why and where once a row is opened, and what can be done with all of it. */
@OptIn(ExperimentalTestApi::class)
class ApprovalHistoryViewTest {

    private val answered = listOf(
        ApprovalDecision(
            at = 1_750_000_060_000,
            command = "systemctl restart backup.timer",
            description = "Restarts a service",
            toolName = "terminal",
            choice = "once",
            chatTitle = "Backups",
            gateway = "gateway.example",
        ),
        ApprovalDecision(at = 1_750_000_000_000, command = "rm -rf build", description = "Deletes files", choice = "deny"),
    )

    @Test
    fun oneAnswerAtATimeOpensWithWhyAndWhereItWasAsked() = runComposeUiTest {
        show()
        onNodeWithText("Restarts a service.").assertDoesNotExist()
        onNodeWithText("Allowed once").assert(hasStateDescription("Collapsed")).performClick().assert(hasStateDescription("Expanded"))
        onNodeWithText("Restarts a service.").assertExists()
        onNodeWithText("Backups, terminal, gateway.example").assertExists()

        onNodeWithText("Denied").performClick()
        onNodeWithText("Deletes files.").assertExists()
        onNodeWithText("Restarts a service.").assertDoesNotExist()
    }

    @Test
    fun itCanBeExportedAndCleared() = runComposeUiTest {
        val asked = mutableListOf<String>()
        show(onExport = { asked += "export" }, onClear = { asked += "clear" })
        onNodeWithContentDescription("Export").performClick()
        onNodeWithText("Clear the list").performClick()
        assertEquals(listOf("export", "clear"), asked)
    }

    @Test
    fun anEmptyHistoryOffersNeither() = runComposeUiTest {
        show(entries = emptyList())
        onNodeWithText("No approvals answered on this device yet.").assertExists()
        onNodeWithContentDescription("Export").assertDoesNotExist()
        onNodeWithText("Clear the list").assertDoesNotExist()
    }

    private fun ComposeUiTest.show(entries: List<ApprovalDecision> = answered, onExport: () -> Unit = {}, onClear: () -> Unit = {}) {
        setContent {
            HermesTheme(ColorScheme.Light) { ApprovalHistoryView(entries, onBack = {}, onExport = onExport, onClear = onClear) }
        }
    }
}
