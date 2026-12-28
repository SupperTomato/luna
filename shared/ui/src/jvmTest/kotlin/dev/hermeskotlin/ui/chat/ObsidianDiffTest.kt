package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.PureBlack
import kotlin.test.Test
import kotlin.test.assertTrue

/** The diff on a narrow phone: which file, how much, and whether that is all of it. */
@OptIn(ExperimentalTestApi::class)
class ObsidianDiffTest {
    @Test
    fun severalFilesSayWhatTheyComeToTogether() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { HermesTheme(PureBlack) { DiffView(TWO_FILES, title = "Changes") } }
        onNodeWithText("Changes").assertIsDisplayed()
        // Two lines in one file and one in the other; only one of them loses a line.
        onNodeWithText("2 files changed, 3 added, 1 removed").assertIsDisplayed()
        onNodeWithText("2 added, 1 removed").assertIsDisplayed()
        onNodeWithText("1 added").assertIsDisplayed()
    }

    @Test
    fun aLongPathIsReadWholeAndLeavesRoomForItsCounts() = runDesktopComposeUiTest(width = 320, height = 640) {
        setContent { HermesTheme(PureBlack) { DiffView(TWO_FILES) } }
        val path = onNodeWithText("shared/some/very/deep/folder/of/sources/Itinerary.kt").assertIsDisplayed().getUnclippedBoundsInRoot()
        val count = onNodeWithText("2 added, 1 removed").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(path.right <= 320.dp && path.bottom <= count.top, "The path $path must fit over its count $count")
    }

    @Test
    fun codeKeepsItsNumbersOnTheLeftInARightToLeftLayout() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent {
            HermesTheme(PureBlack) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { DiffView(TWO_FILES) }
            }
        }
        val number = onNodeWithText("43").getUnclippedBoundsInRoot()
        val line = onNodeWithText("val budget = 480", substring = true).getUnclippedBoundsInRoot()
        assertTrue(number.right <= line.left, "The number $number belongs left of its line $line")
    }

    @Test
    fun aFileCutShortSaysSo() = runDesktopComposeUiTest(width = 360, height = 640) {
        val long = "--- a/log.txt\n+++ b/log.txt\n@@ -0,0 +1,450 @@\n" + (1..450).joinToString("\n") { "+line $it" }
        setContent { HermesTheme(PureBlack) { DiffView(long) } }
        val cut = hasText("Showing the first 400 of 451 lines", substring = true)
        onNode(hasScrollToNodeAction()).performScrollToNode(cut)
        onNode(cut).assertIsDisplayed()
    }

    @Test
    fun aWholeFileSaysNothingAboutBeingCut() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { HermesTheme(PureBlack) { DiffView(TWO_FILES) } }
        onNodeWithText("Showing the first", substring = true).assertDoesNotExist()
    }

    private companion object {
        val TWO_FILES = """
            --- a/shared/some/very/deep/folder/of/sources/Itinerary.kt
            +++ b/shared/some/very/deep/folder/of/sources/Itinerary.kt
            @@ -40,3 +40,4 @@ class Itinerary
             val city = "Oslo"
            -val nights = 2
            +val nights = 3
            +val seat = "window"
             val budget = 480
            --- a/notes.md
            +++ b/notes.md
            @@ -1,1 +1,2 @@
             Trip
            +Pack a coat
        """.trimIndent()
    }
}
