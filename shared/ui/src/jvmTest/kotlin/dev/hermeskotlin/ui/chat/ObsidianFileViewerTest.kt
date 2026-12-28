package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.media.FileText
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.PureBlack
import kotlin.test.Test
import kotlin.test.assertTrue

/** The file viewer on a narrow phone: which file it is, what can be done with it, and a table's columns. */
@OptIn(ExperimentalTestApi::class)
class ObsidianFileViewerTest {
    @Test
    fun aLongNameGetsTheRoomBetweenBackAndTheActions() = runDesktopComposeUiTest(width = 320, height = 640) {
        val name = "itinerary-for-the-long-weekend.kt"
        setContent { HermesTheme(PureBlack) { Page(GatewayFile("/trip/$name"), "val city = \"Oslo\"") } }
        val title = onNodeWithText(name).assertWidthIsAtLeast(150.dp).getUnclippedBoundsInRoot()
        val back = onNodeWithContentDescription("Close").assertWidthIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        assertTrue(back.right <= title.left, "Back $back overlaps the name $title")
        // Save and the hand-over to another app, each named for the file.
        val actions = onAllNodes(hasContentDescription(name, substring = true))
        repeat(2) {
            val action = actions[it].assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
            assertTrue(title.right <= action.left && action.right <= 320.dp, "The action $action must fit after the name $title")
        }
    }

    @Test
    fun theHeaderStillSaysWhatKindOfFileItIs() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { HermesTheme(PureBlack) { Page(GatewayFile("/trip/App.kt"), "val city = \"Oslo\"") } }
        onNodeWithText("Code, 17 B", substring = true).assertIsDisplayed()
        onNodeWithText("/trip", substring = true).assertIsDisplayed()
    }

    @Test
    fun codeSpellsOutItsWrapChoice() = runDesktopComposeUiTest(width = 320, height = 640) {
        setContent { HermesTheme(PureBlack) { Page(GatewayFile("/trip/App.kt"), "val city = \"Oslo\"") } }
        onNodeWithText("Wrap lines").assertIsNotSelected().performClick()
        onNodeWithText("Wrap lines").assertIsSelected()
    }

    @Test
    fun aTablesColumnNamesStayWhileItsRowsScroll() = runDesktopComposeUiTest(width = 360, height = 640) {
        val rows = (1..120).joinToString("\n") { "Stop $it,$it km" }
        setContent { HermesTheme(PureBlack) { Page(GatewayFile("/trip/route.csv"), "Station,Distance\n$rows") } }
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Stop 118"))
        onNodeWithText("Stop 118").assertIsDisplayed()
        onNodeWithText("Station").assertIsDisplayed()
        onNodeWithText("Distance").assertIsDisplayed()
    }

    @Test
    fun whatToDoInsteadIsReachableInAShortWindowWithLargeText() = runDesktopComposeUiTest(width = 360, height = 300) {
        setContent {
            HermesTheme(PureBlack) {
                CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 1.6f)) {
                    FileViewerPage(
                        GatewayFile("/trip/photos.zip"),
                        onDismiss = {},
                        load = { error("An archive has no preview to load") },
                        download = { FileDownload.Failed("Not here") },
                    )
                }
            }
        }
        onNodeWithText("No preview for ZIP files").assertExists()
        onNodeWithText("Save").performScrollTo().assertIsDisplayed()
    }

    @Composable
    private fun Page(file: GatewayFile, text: String) = FileViewerPage(
        file,
        onDismiss = {},
        load = { error("The text is given") },
        download = { FileDownload.Failed("Not here") },
        preset = FileLoad.Ready(FileText(text, text.length.toLong(), truncated = false, binary = false)),
    )
}
