package dev.hermeskotlin.ui.chat

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.PureBlack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The way to a folder under its page's title: words to go back by, with the folder shown at their end. */
@OptIn(ExperimentalTestApi::class)
class FolderPathTest {
    @Test
    fun everyFolderOnTheWayLeadsBackAndTheOneShownDoesNot() = runDesktopComposeUiTest(width = 360, height = 200) {
        val gone = mutableListOf<String>()
        setContent { HermesTheme(PureBlack) { FolderPath("~/notes/trips", root = null, onGo = { gone += it }) } }
        onNodeWithText("notes").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        onNodeWithText("Home").performClick()
        assertEquals(listOf("~/notes", "~/"), gone)
        onNodeWithText("trips").assertIsDisplayed().assertHasNoClickAction()
    }

    @Test
    fun aWayLongerThanThePageKeepsItsEndInView() = runDesktopComposeUiTest(width = 320, height = 200) {
        setContent { HermesTheme(PureBlack) { FolderPath("/srv/the-garden-and-all-that-is-in-it/photos-of-every-bed/spring", root = null, onGo = {}) } }
        val here = onNodeWithText("spring").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(here.right <= 320.dp, "The folder shown must end on screen: $here")
        onNodeWithText("srv").assertIsNotDisplayed()
    }
}
