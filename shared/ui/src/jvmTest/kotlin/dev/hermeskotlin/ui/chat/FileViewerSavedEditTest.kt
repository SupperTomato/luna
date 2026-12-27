package dev.hermeskotlin.ui.chat

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import dev.hermeskotlin.core.files.FileSaveOutcome
import dev.hermeskotlin.core.media.FileText
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** A Markdown file edited and saved in the viewer, left through a link in it, then come back to. */
@OptIn(ExperimentalTestApi::class)
class FileViewerSavedEditTest {

    @Test
    fun backFromALinkedFileShowsTheTextAsSaved() = runComposeUiTest {
        // The gateway's disk: a save writes to it, and any later read gets what was written.
        val disk = mutableMapOf(PLAN to plan(OPENED), CHECKLIST to LINKED)
        // Made once, outside the composition: the viewer keeps an editor for as long as its saver stays the same.
        val saver = FileSaver { file, _, draft, _ ->
            disk[file.path] = draft
            FileSaveOutcome.Saved(draft.length.toLong())
        }
        setContent {
            HermesTheme {
                FileViewer(
                    GatewayFile(PLAN),
                    onDismiss = {},
                    load = { file ->
                        val text = disk.getValue(file.path)
                        FileLoad.Ready(FileText(text, text.length.toLong(), truncated = false, binary = false))
                    },
                    download = { error("A text file isn't downloaded to be shown") },
                    // In place rather than in a dialog; the pages and Back are the same.
                    docked = true,
                    saver = saver,
                )
            }
        }
        waitUntil(timeoutMillis = 5_000) { draws(OPENED) }

        onNodeWithContentDescription("Edit").performClick()
        onNode(hasSetTextAction()).performTextReplacement(plan(SAVED))
        onNodeWithText("Save").performClick()
        onNodeWithText("Save plan.md on the gateway?").assertExists()
        // The toolbar's Save is still there beneath the question, whose own comes last.
        onAllNodesWithText("Save").onLast().performClick()
        waitUntil(timeoutMillis = 5_000) { draws(SAVED) }
        assertEquals(plan(SAVED), disk[PLAN], "The save must have reached the gateway")

        // The paragraph is as wide as the page, so its middle is past the link: click on the link's first letters.
        onNodeWithText("Checklist", substring = true).performMouseInput { click(Offset(20f, center.y)) }
        waitUntil(timeoutMillis = 5_000) { draws(LINKED) }

        onNodeWithContentDescription("Back").performClick()
        waitUntil(timeoutMillis = 5_000) { draws(OPENED) || draws(SAVED) }
        assertEquals(
            listOf(SAVED),
            listOf(OPENED, SAVED).filter { draws(it) },
            "Back from the linked file must show plan.md as saved, not as it was first read",
        )
    }

    /** Whether the page draws [text]; the editor's field, which holds the whole source, doesn't count. */
    private fun ComposeUiTest.draws(text: String): Boolean =
        onAllNodes(hasText(text, substring = true) and !hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()

    private fun plan(opening: String) = "$opening\n\n[Checklist](checklist.md)\n"

    private companion object {
        const val PLAN = "/trip/plan.md"
        const val CHECKLIST = "/trip/checklist.md"
        const val OPENED = "Pack one bag."
        const val SAVED = "Pack two bags."
        const val LINKED = "Passport and tickets."
    }
}
