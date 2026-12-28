package dev.hermeskotlin.ui.files

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.files.FolderEntry
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.PureBlack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The file manager on a narrow phone: what's a folder, what's a file, and what can be done with each. */
@OptIn(ExperimentalTestApi::class)
class ObsidianFilesTest {
    @Test
    fun foldersAndFilesAreHeadedAndCountedApart() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { HermesTheme(PureBlack) { Entries(FOLDERS + FILES) } }
        onNode(isHeading() and hasContentDescription("Folders, 2")).assertIsDisplayed()
        onNode(isHeading() and hasContentDescription("Files, 3")).assertIsDisplayed()
        val folder = onNodeWithText("recipes").getUnclippedBoundsInRoot()
        val heading = onNodeWithContentDescription("Files, 3").getUnclippedBoundsInRoot()
        val file = onNodeWithText("invoice.pdf").getUnclippedBoundsInRoot()
        assertTrue(folder.bottom <= heading.top && heading.bottom <= file.top, "Folders come first, then the files under their heading")
    }

    @Test
    fun aFolderOfFoldersHasNoEmptyFilesHeading() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { HermesTheme(PureBlack) { Entries(FOLDERS) } }
        onNode(isHeading() and hasContentDescription("Folders, 2")).assertIsDisplayed()
        onNodeWithContentDescription("Files", substring = true).assertDoesNotExist()
    }

    @Test
    fun aLongNameLeavesItsOptionsOnScreenAndApartFromOpening() = runDesktopComposeUiTest(width = 320, height = 640) {
        val name = "a-very-long-export-of-the-whole-garden-inventory-2026.csv"
        val opened = mutableListOf<String>()
        setContent { HermesTheme(PureBlack) { Entries(listOf(FolderEntry(name, "~/$name", dir = false)), onOpen = { opened += it.name }) } }
        // The words alone: the row they're in is one node from edge to edge.
        val words = onNodeWithText(name, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(words.left >= 0.dp && words.right <= 320.dp, "The name $words must end on screen")
        val row = onNodeWithText(name).assertHeightIsAtLeast(48.dp)
        row.performClick()
        assertEquals(listOf(name), opened)
        row.performTouchInput { longClick() }
        assertOptionsAreShownFor(name)
        assertEquals(listOf(name), opened, "Asking for its options must not open the file")
    }

    @Test
    fun aRightClickBringsUpTheSameOptionsAndTheListSaysSo() = runDesktopComposeUiTest(width = 360, height = 640) {
        val opened = mutableListOf<String>()
        setContent { HermesTheme(PureBlack) { Entries(FOLDERS + FILES, onOpen = { opened += it.name }) } }
        onNodeWithText("Right-click a name", substring = true).assertIsDisplayed()
        onNodeWithText("garden.md").performMouseInput { rightClick() }
        assertOptionsAreShownFor("garden.md")
        assertEquals(emptyList(), opened)
    }

    /** The sheet names the entry it is about, over everything that can be done with it. */
    private fun ComposeUiTest.assertOptionsAreShownFor(name: String) {
        onNode(isHeading() and hasText(name)).assertIsDisplayed()
        for (option in listOf("Rename", "Move to folder", "Delete")) onNodeWithText(option).assertIsDisplayed()
    }

    @Test
    fun aListingTheGatewayCutShortSaysSo() = runDesktopComposeUiTest(width = 360, height = 480) {
        val many = (1..40).map { FolderEntry("note-$it.md", "~/note-$it.md", dir = false) }
        setContent { HermesTheme(PureBlack) { Entries(many, more = true) } }
        val note = hasText("Some entries aren’t listed", substring = true)
        onNode(hasScrollToNodeAction()).performScrollToNode(note)
        onNode(note).assertIsDisplayed()
    }

    @Test
    fun uploadAndNewFolderShareOneRowOnTheNarrowestPhone() = runDesktopComposeUiTest(width = 320, height = 640) {
        setContent { HermesTheme(PureBlack) { FilesToolbar(idle = false, onUpload = {}, onNewFolder = {}) } }
        val upload = onNodeWithText("Upload").assertIsNotEnabled().assertHeightIsAtLeast(44.dp).getUnclippedBoundsInRoot()
        val folder = onNodeWithText("New folder").assertIsNotEnabled().assertHeightIsAtLeast(44.dp).getUnclippedBoundsInRoot()
        assertEquals(upload.top, folder.top)
        assertTrue(folder.right <= 320.dp - 16.dp, "New folder $folder must stay clear of the edge")
    }

    @Composable
    private fun Entries(entries: List<FolderEntry>, more: Boolean = false, onOpen: (FolderEntry) -> Unit = {}) = FilesEntryCard(
        entries, enabled = true, canMove = true, onOpen = onOpen, onRename = {}, onMove = {}, onDelete = {}, more = more,
    )

    private companion object {
        val FOLDERS = listOf("notes", "recipes").map { FolderEntry(it, "~/$it", dir = true) }
        val FILES = listOf("garden.md", "invoice.pdf", "photos.zip").map { FolderEntry(it, "~/$it", dir = false) }
    }
}
