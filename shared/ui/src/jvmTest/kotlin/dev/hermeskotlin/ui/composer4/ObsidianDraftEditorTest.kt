package dev.hermeskotlin.ui.composer4

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.chat.READING_WIDTH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The full-screen draft editor's page: one edge for everything on it, and both its keys whole at any size. */
@OptIn(ExperimentalTestApi::class)
class ObsidianDraftEditorTest {

    private fun ComposeUiTest.page(width: Dp, height: Dp, fontScale: Float = 1f) = setContent {
        CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
            hermesTheme(AccentPalette.Moonlight)(ColorScheme.Dark) {
                Box(Modifier.size(width, height)) {
                    Composer4DraftEditorPage(TextFieldState("A draft to read through"), canSend = true, onDone = {}, onSend = {}, autoFocus = false)
                }
            }
        }
    }

    @Test
    fun aShortPageGivesTheTitlesRoomToTheDraft() = runComposeUiTest {
        // A phone with its keyboard up, about the height of one on its side.
        page(412.dp, 430.dp)
        onNodeWithText("Draft").assertDoesNotExist()
        val count = onNodeWithText("5 words").assertIsDisplayed().getUnclippedBoundsInRoot()
        val draft = onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        assertTrue(count.bottom <= draft.top, "the count $count runs into the draft $draft")
        assertTrue(draft.bottom - draft.top >= 300.dp, "$draft leaves the draft too little")
    }

    @Test
    fun theTitleTheDraftItsCountAndBacksWordsShareOneEdge() = runComposeUiTest {
        page(412.dp, 760.dp)
        val edge = onNodeWithText("Draft").assertIsDisplayed().getUnclippedBoundsInRoot().left
        assertEquals(edge, onNode(hasSetTextAction()).getUnclippedBoundsInRoot().left)
        assertEquals(edge, onNodeWithText("5 words").getUnclippedBoundsInRoot().left)
        // Back is words alone, so they are what stands on the margin, not the key round them.
        assertEquals(edge, onNodeWithText("Back to chat", useUnmergedTree = true).getUnclippedBoundsInRoot().left)
        val send = onNodeWithText("Send").getUnclippedBoundsInRoot()
        assertEquals(edge, 412.dp - send.right, "Send ends as far in as everything starts")
    }

    @Test
    fun aNarrowWindowAtALargeFontKeepsBothButtonsWhole() = runComposeUiTest {
        page(320.dp, 480.dp, fontScale = 1.5f)
        onNodeWithText("Draft").assertDoesNotExist()
        val back = onNodeWithText("Back to chat").getUnclippedBoundsInRoot()
        val send = onNodeWithText("Send").getUnclippedBoundsInRoot()
        assertTrue(back.right <= send.left, "Back $back runs into Send $send")
        assertTrue(send.right <= 320.dp, "Send $send runs off the window")
        // Send is measured first, so its one word is never what gives way.
        assertTrue(send.right - send.left >= 90.dp, "Send $send is squeezed")
        onNodeWithText("Your draft stays in the composer.").assertIsDisplayed()
    }

    @Test
    fun aWideWindowKeepsTheDraftToAReadingWidth() = runComposeUiTest {
        page(1000.dp, 700.dp)
        val draft = onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        assertTrue(draft.right - draft.left <= READING_WIDTH, "$draft is wider than $READING_WIDTH")
        assertEquals(draft.left, 1000.dp - draft.right, "in the middle of the window")
    }
}
