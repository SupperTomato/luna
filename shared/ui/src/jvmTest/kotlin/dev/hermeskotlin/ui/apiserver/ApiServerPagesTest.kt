package dev.hermeskotlin.ui.apiserver

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import dev.hermeskotlin.core.apiserver.ApiServerApproval
import dev.hermeskotlin.core.apiserver.ApiServerChatState
import dev.hermeskotlin.core.apiserver.ApiServerJob
import dev.hermeskotlin.core.apiserver.ApiServerJobAction
import dev.hermeskotlin.core.apiserver.ApiServerLine
import dev.hermeskotlin.core.apiserver.ApiServerProbe
import dev.hermeskotlin.core.apiserver.ApiServerSession
import dev.hermeskotlin.core.apiserver.ApiServerTransport
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.ProvideAppLanguage
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The API server's pages on a phone: the chat first and the rest behind it, and a question that can be answered on any screen. */
@OptIn(ExperimentalTestApi::class)
class ApiServerPagesTest {
    private val locale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() { Locale.setDefault(locale) }

    private val job = ApiServerJob("j1", "Sample backup check", "every 6h", enabled = true, state = "scheduled", nextRunAt = null, lastRunAt = null, lastStatus = null)
    private val actions = Recorded()

    @Test
    fun whatElseTheServerHasIsBehindHistoryAndBackGoesUpOnePageAtATime() = phone {
        var tab by mutableStateOf(ApiServerTab.Chat)
        setPage { ApiServerPageView(ui(), actions, tab, onTab = { tab = it }) }
        onNodeWithContentDescription("History").performClick()
        onNodeWithText("Scheduled jobs").performClick()
        runOnIdle { assertEquals(ApiServerTab.Jobs, tab) }
        onNodeWithContentDescription("Back").performClick()
        runOnIdle { assertEquals(ApiServerTab.Chats, tab) }
        onNodeWithText("About").performClick()
        onNodeWithText("Remove this server").performScrollTo().performClick()
        runOnIdle { assertEquals(listOf("remove"), actions.done) }
        onNodeWithContentDescription("Back").performClick()
        onNodeWithContentDescription("Back").performClick()
        runOnIdle { assertEquals(ApiServerTab.Chat, tab) }
        onNodeWithContentDescription("Back").performClick()
        runOnIdle { assertEquals(listOf("remove", "back"), actions.done) }
    }

    @Test
    fun aJobIsRunFromItsSheet() = phone {
        setPage { ApiServerPageView(ui(), actions, ApiServerTab.Jobs, onTab = {}) }
        onNodeWithText("Active, every 6h").assertIsDisplayed()
        onNodeWithText("Sample backup check").performClick()
        waitUntil { onAllNodesWithText("Run now").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Run now").performClick()
        runOnIdle { assertEquals(listOf("j1 Run"), actions.done) }
    }

    @Test
    fun aQuestionOnACoverScreenHasItsYesAndItsNoInView() = phone(height = 350f) {
        setPage { ApiServerPageView(ui(asking), actions, ApiServerTab.Chat, onTab = {}) }
        onNodeWithText("rm -rf build/").assertIsDisplayed()
        onNodeWithText("Allow once").assertIsDisplayed()
        onNodeWithText("Deny").assertIsDisplayed().performClick()
        onNodeWithText("Always allow this command").performScrollTo().performClick()
        // What it says about the command is still there, after the answers.
        onNodeWithText("Delete the build folder").performScrollTo().assertIsDisplayed()
        runOnIdle { assertEquals(listOf("deny", "always"), actions.done) }
    }

    @Test
    fun aQuestionStandsUnderTheChatAndANewChatWaitsForIt() = phone {
        setPage { ApiServerPageView(ui(asking), actions, ApiServerTab.Chat, onTab = {}) }
        onNodeWithText("Clear the build folder.").assertIsDisplayed()
        onNodeWithText("terminal is waiting for your OK").assertIsDisplayed()
        onNodeWithText("Delete the build folder").assertIsDisplayed()
        onNodeWithContentDescription("Start a new chat").assertIsNotEnabled()
        onNodeWithText("Allow once").performClick()
        onNodeWithContentDescription("Stop").performClick()
        runOnIdle { assertEquals(listOf("once", "stop"), actions.done) }
    }

    private val asking = ApiServerChatState(
        lines = listOf(
            ApiServerLine(1, ApiServerLine.Role.User, "Clear the build folder."),
            ApiServerLine(2, ApiServerLine.Role.Assistant, "", streaming = true, tools = listOf("terminal")),
        ),
        busy = true,
        approval = ApiServerApproval("run_1", "req_1", "rm -rf build/", "Delete the build folder", listOf("once", "session", "always", "deny")),
    )

    private fun ui(chat: ApiServerChatState = ApiServerChatState()) = ApiServerPageUi(
        title = "Lab server",
        address = "api.fixture.example:8642",
        probe = ApiServerLoad.Ready(ApiServerProbe.Ok("0.50.0", "hermes-agent", setOf("run_submission"), audio = false)),
        transport = ApiServerTransport.Runs,
        chat = chat,
        composer = TextFieldState(),
        sessions = ApiServerLoad.Ready(emptyList()),
        jobs = ApiServerLoad.Ready(listOf(job)),
    )

    /** Keeps what was asked of the page, in order. */
    private class Recorded : ApiServerPageActions {
        val done = mutableListOf<String>()
        override fun back() { done += "back" }
        override fun retry() { done += "retry" }
        override fun remove() { done += "remove" }
        override fun send() { done += "send" }
        override fun stop() { done += "stop" }
        override fun answer(choice: String) { done += choice }
        override fun newChat() { done += "new" }
        override fun dismissError() { done += "dismiss" }
        override fun loadSessions() { done += "sessions" }
        override fun openSession(session: ApiServerSession) { done += session.id }
        override fun loadJobs() { done += "jobs" }
        override fun jobAction(job: ApiServerJob, action: ApiServerJobAction) { done += "${job.id} $action" }
    }

    private fun phone(height: Float = 800f, block: ComposeUiTest.() -> Unit) {
        runSkikoComposeUiTest(size = Size(340f, height), density = Density(1f)) { block() }
    }

    private fun ComposeUiTest.setPage(content: @Composable () -> Unit) {
        setContent {
            ProvideAppLanguage("en") {
                CompositionLocalProvider(LocalDesktopLayout provides false) {
                    hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) { content() }
                }
            }
        }
    }
}
