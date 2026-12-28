package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.FullToolOutput
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.historyToMessages
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.sessions.SessionMessage
import dev.hermeskotlin.designsystem.HermesTheme
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FullToolOutputUi85Test {
    private fun savedTool(rowId: String = "12") = (historyToMessages(
        HermesJson.decodeFromString<List<SessionMessage>>("""[
            {"id":11,"role":"assistant","tool_calls":[{"id":"t","function":{"name":"terminal"}}]},
            {"id":$rowId,"role":"tool","tool_call_id":"t","content":"saved preview","content_truncated":true}
        ]"""), "chat",
    ).single() as ChatMessage.Assistant).tools.single()

    @Test
    fun aPreviewWithoutARowAddressStaysReadableButCannotFetch() = runSkikoComposeUiTest(size = Size(360f, 640f)) {
        val tool = savedTool("null")
        setContent { HermesTheme(ColorScheme.Light) { ToolDetailsContent(tool, "row-11") } }
        onNodeWithText("saved preview").assertIsDisplayed()
        onNodeWithText("Full output is unavailable for this result.").assertIsDisplayed()
        onNodeWithText("View full output").assertDoesNotExist()
    }

    @Test
    fun onlyTheExplicitActionFetchesAndFailureKeepsThePreviewUntilRetry() {
        for (theme in listOf(ColorScheme.Light, ColorScheme.Dark)) {
            runSkikoComposeUiTest(size = Size(360f, 720f)) {
                val tool = savedTool()
                val reads = mutableListOf<ToolActivity>()
                val release = CompletableDeferred<Unit>()
                val reader = ToolOutputReader {
                    reads += it
                    if (reads.size == 1) {
                        release.await()
                        FullToolOutput.Failed
                    } else FullToolOutput.Ready("first line\n\u001b[32mfull middle\u001b[0m\nfinal line", false)
                }
                setContent {
                    HermesTheme(theme) {
                        CompositionLocalProvider(LocalToolOutputReader provides reader) {
                            ToolDetailsViewer(listOf(tool), "row-11", "t", docked = true) {}
                        }
                    }
                }
                onNodeWithText("saved preview").assertIsDisplayed()
                onNodeWithText("View full output").assertIsDisplayed()
                assertTrue(reads.isEmpty())
                onNodeWithText("View full output").performClick()
                onNodeWithText("Loading full output…").assertIsNotEnabled()
                release.complete(Unit)
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Try again").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Couldn’t load the full output.").assertIsDisplayed()
                onNodeWithText("saved preview").assertIsDisplayed()
                assertEquals(listOf(tool), reads.toList())
                onNodeWithText("Try again").performClick()
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("full middle").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("final line").assertIsDisplayed()
                onNodeWithText("saved preview").assertDoesNotExist()
                onNodeWithContentDescription("Copy full output").assertExists()
                onNodeWithText("Show preview").performClick()
                onNodeWithText("saved preview").assertIsDisplayed()
                onNodeWithText("View full output").performClick()
                onNodeWithText("full middle").assertIsDisplayed()
                assertEquals(2, reads.size)
            }
        }
    }

    @Test
    fun losingTheReaderDiscardsLateResultsEvenForIdenticalRowAndCallIds() = runSkikoComposeUiTest(size = Size(360f, 640f)) {
        val tool = savedTool()
        val pending = CompletableDeferred<FullToolOutput>()
        val reader = mutableStateOf(ToolOutputReader { pending.await() })
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalToolOutputReader provides reader.value) { ToolDetailsContent(tool, "row-11") }
            }
        }
        onNodeWithText("View full output").performClick()
        onNodeWithText("Loading full output…").assertExists()
        runOnIdle { reader.value = ToolOutputReader { FullToolOutput.Unavailable } }
        onNodeWithText("View full output").assertExists()
        pending.complete(FullToolOutput.Ready("another session", false))
        onNodeWithText("another session").assertDoesNotExist()
        onNodeWithText("View full output").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Full output is unavailable for this result.").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("saved preview").assertIsDisplayed()
        onNodeWithText("View full output").assertDoesNotExist()
        onNodeWithText("Try again").assertDoesNotExist()
    }

    @Test
    fun liveAndShortResultsHaveNoActionAndOversizeDoesNotOfferARetryLoop() = runSkikoComposeUiTest(size = Size(360f, 720f)) {
        val saved = savedTool()
        val tool = mutableStateOf(ToolActivity("t", "terminal", output = "live tail"))
        var reads = 0
        val reader = ToolOutputReader { reads++; FullToolOutput.TooLarge }
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalToolOutputReader provides reader) { ToolDetailsContent(tool.value, "row-11") }
            }
        }
        onNodeWithText("View full output").assertDoesNotExist()
        runOnIdle { tool.value = saved.copy(savedOutput = null) }
        onNodeWithText("View full output").assertDoesNotExist()
        runOnIdle { tool.value = saved }
        onNodeWithText("View full output").performClick()
        onNodeWithText("This output is too large to open here.").assertIsDisplayed()
        onNodeWithText("saved preview").assertIsDisplayed()
        onNodeWithText("Try again").assertDoesNotExist()
        onNodeWithText("View full output").assertDoesNotExist()
        assertEquals(1, reads)
    }

    @Test
    fun largeMultilineOutputIsPagedAndCopyDescribesTheCurrentPage() = runSkikoComposeUiTest(size = Size(360f, 720f)) {
        val tool = savedTool()
        var reads = 0
        val reader = ToolOutputReader {
            reads++
            FullToolOutput.Ready("start of log\n" + "a line\n".repeat(14_284) + "end of log", false)
        }
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalToolOutputReader provides reader) { ToolDetailsContent(tool, "row-11") }
            }
        }
        onNodeWithText("View full output").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Page 1 of 2").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("start of log").assertIsDisplayed()
        onNodeWithContentDescription("Copy page").assertExists()
        onNodeWithContentDescription("Previous page").assertIsNotEnabled()
        onNodeWithContentDescription("Next page").performClick()
        onNodeWithText("Page 2 of 2").assertIsDisplayed()
        onNodeWithText("end of log").assertIsDisplayed()
        onNodeWithContentDescription("Next page").assertIsNotEnabled()
        assertEquals(1, reads)
    }

    @Test
    fun allTextRemainsReachableWithoutOversizeClipboardWrites() {
        val content = "a".repeat(99_999) + "🚀\r\n" + "b".repeat(99_996) + "\r\nlast"
        val pages = toolOutputPages(content)
        assertEquals(content, pages.joinToString(""))
        assertTrue(pages.size > 1 && pages.all { it.length <= 100_000 && it == it.encodeToByteArray().decodeToString() })
        assertTrue(pages.none { it.endsWith('\r') })
    }
}
