package dev.hermeskotlin.ui.memorybots

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ContextBreakdown
import dev.hermeskotlin.core.chat.ContextFile
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.journey.JourneyGraph
import dev.hermeskotlin.core.journey.JourneyNode
import dev.hermeskotlin.core.journey.JourneyNodeDetail
import dev.hermeskotlin.core.memorybots.DocKind
import dev.hermeskotlin.core.memorybots.DocRef
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.chat.UsageSheetState
import dev.hermeskotlin.ui.chat.UsageSheetView
import dev.hermeskotlin.ui.journey.JourneyController
import dev.hermeskotlin.ui.journey.JourneySheetView
import dev.hermeskotlin.ui.journey.JourneyState
import io.ktor.client.engine.mock.MockEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MemoryDialog85Test {
    private val doc = DocRef("https://example.test", "work", DocKind.Skill, "notes")

    @Test
    fun compareAndMergeDoesNotWriteUntilTheCombinedDiffIsConfirmed() = runDesktopComposeUiTest(width = 360, height = 640) {
        val writes = mutableListOf<String>()
        val flow = DocSaveFlow({ doc }, null, { "one\ntwo\ntheirs" }) { writes += it; null }
        flow.request("one\ntwo\nthree", "mine\ntwo\nthree")
        setContent {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                HermesTheme(ColorScheme.Light) { DocReviewDialog(flow, "notes") }
            }
        }
        onNodeWithText("Save").performClick()
        onNodeWithText("Merge changes").assertIsDisplayed().performClick()
        waitForIdle()
        assertTrue(writes.isEmpty())
        assertEquals("mine\ntwo\ntheirs", flow.review?.draft)
        onNodeWithText("Save").assertIsDisplayed().performClick()
        waitForIdle()
        assertEquals(listOf("mine\ntwo\ntheirs"), writes)
    }

    @Test
    fun contextFileDetailsAreAvailableOnDemandWithoutCategoryData() = runDesktopComposeUiTest(width = 360, height = 640) {
        val file = ContextFile("notes.md", "/work/notes.md", 0, loaded = false, chars = 23, status = "skipped")
        val state = UsageSheetState(breakdown = ContextBreakdown(emptyList(), 0, 0, true, listOf(file)))
        setContent {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                HermesTheme(ColorScheme.Dark) { UsageSheetView(true, state, null, {}) }
            }
        }
        onNodeWithText(file.path).assertDoesNotExist()
        onNodeWithText(file.label).assertIsDisplayed().performClick()
        onNodeWithText(file.path).assertIsDisplayed()
        onNodeWithText("23 characters", substring = true).assertIsDisplayed()
        onNodeWithText(file.label).performClick()
        onNodeWithText(file.path).assertDoesNotExist()
    }

    @Test
    fun backingOutOfADirtyEntryAllowsKeepingOrExplicitlyDiscardingTheDraft() = runDesktopComposeUiTest(width = 360, height = 720) {
        val node = JourneyNode("notes", "Notes")
        val api = JourneyApi(createHttpClient(MockEngine { error("No network while editing") }))
        val state = JourneyState(graph = JourneyGraph(listOf(node)))
        setContent {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                HermesTheme(ColorScheme.Light) {
                    val scope = androidx.compose.runtime.rememberCoroutineScope()
                    val edits = androidx.compose.runtime.remember { JourneyController(api, scope) }
                    JourneySheetView(true, state, { JourneyNodeDetail(content = "first") }, {}, edits)
                }
            }
        }
        onNodeWithText("Notes").performClick()
        onNodeWithContentDescription("Edit").performClick()
        onNodeWithContentDescription("Text of Notes").performTextReplacement("my unsaved draft")
        onNodeWithContentDescription("Back to the journey").performClick()
        onNodeWithText("Keep editing").assertIsDisplayed().performClick()
        onNodeWithText("my unsaved draft").assertIsDisplayed()
        onNodeWithText("Cancel").performClick()
        onNodeWithText("Discard").performClick()
        onNodeWithContentDescription("Edit").assertIsDisplayed()
    }

    @Test
    fun unreadableDocumentKeepsCancelAvailableInLandscape() = runDesktopComposeUiTest(width = 640, height = 360) {
        var writes = 0
        val flow = DocSaveFlow({ doc }, null, { null }) { writes++; null }
        flow.request("old", "line\n".repeat(50))
        setContent {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                HermesTheme(ColorScheme.Dark) { DocReviewDialog(flow, "notes") }
            }
        }
        onNodeWithText("Save").assertIsDisplayed().performClick()
        onNodeWithText("Nothing was saved", substring = true).assertIsDisplayed()
        onNodeWithText("Cancel").assertIsDisplayed().performClick()
        waitForIdle()
        assertEquals(0, writes)
    }
}
