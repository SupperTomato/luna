package dev.hermeskotlin.ui.files

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.PureBlack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The canvas's table editor on the narrowest phone: every tool in view, and cells a thumb can land in. */
@OptIn(ExperimentalTestApi::class)
class ObsidianCanvasTest {
    @Test
    fun everyTableToolIsOnScreenWithoutScrolling() = runDesktopComposeUiTest(width = 320, height = 560) {
        val table = FilesTableState(listOf(listOf("Bed", "Crop"), listOf("North", "Beans")))
        setContent { HermesTheme(PureBlack) { FilesTableEditor(table, Modifier.fillMaxSize()) } }
        for (words in TOOLS) {
            val bounds = onNodeWithContentDescription(words).assertIsDisplayed().assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp, "$words runs off the screen: $bounds")
        }
        // The header isn't one of the table's rows.
        onNodeWithText("1 row").assertIsDisplayed()
        onNodeWithText("2 columns").assertIsDisplayed()
        onNodeWithText("Beans").assertHeightIsAtLeast(44.dp)
    }

    @Test
    fun theToolsStillChangeTheTable() = runDesktopComposeUiTest(width = 360, height = 560) {
        val table = FilesTableState(listOf(listOf("Bed")))
        setContent { HermesTheme(PureBlack) { FilesTableEditor(table, Modifier.fillMaxSize()) } }
        onNodeWithContentDescription("Remove last row").assertIsNotEnabled()
        onNodeWithContentDescription("Remove last column").assertIsNotEnabled()
        onNodeWithContentDescription("Add row").performClick()
        onNodeWithContentDescription("Add column").performClick()
        assertEquals(2, table.rows.size)
        assertEquals(2, table.columns)
        onNodeWithContentDescription("Remove last row").assertIsEnabled().performClick()
        onNodeWithContentDescription("Remove last column").assertIsEnabled().performClick()
        assertEquals(1, table.rows.size)
        assertEquals(1, table.columns)
    }

    private companion object {
        val TOOLS = listOf("Add row", "Add column", "Remove last row", "Remove last column")
    }
}
