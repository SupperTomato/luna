package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.projects.FolderListing
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects.ProjectFolder
import dev.hermeskotlin.core.projects.ProjectRecords
import dev.hermeskotlin.core.projects.StoredProject
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ProjectManagement85Test {
    @Test
    fun onlyStoredProjectsCanOpenTheFolderManager() = runComposeUiTest {
        val site = Project("p_site", "Site", null, 0)
        var current by mutableStateOf(site.copy(isAuto = true, path = "/site"))
        val opened = mutableListOf<String>()
        setContent {
            HermesTheme(ColorScheme.Dark) {
                ProjectActionsSheet(
                    current, onDismiss = {}, onRename = {}, onDelete = {}, onSave = {},
                    onManage = { opened += it.id },
                )
            }
        }
        onNodeWithText("Save as project").assertExists()
        onNodeWithText("Manage project").assertDoesNotExist()
        current = site.copy(isNoProject = true)
        onNodeWithText("Manage project").assertDoesNotExist()
        current = site
        onNodeWithText("Manage project").performClick()
        assertEquals(listOf("p_site"), opened)
    }
    private val folderNote = "Each folder keeps its own project brief and pinned items. Changing the primary folder won’t move them."
    private val site = Project("p_site", "Site", "/site", 1)
    private val row = StoredProject(site.id, site.label, listOf(ProjectFolder("/site", isPrimary = true), ProjectFolder("/docs")))
    private val initial = ProjectEditorState(GatewayUrl.parse("https://hermes.fixture.example") to "work", site, ProjectRecords(listOf(row)))

    @Test
    fun folderActionsRequireReviewAndCancelDoesNotWriteAtPhoneWidth() {
        for (scheme in listOf(ColorScheme.Light, ColorScheme.Dark)) runDesktopComposeUiTest(width = 360, height = 640) {
            var state by mutableStateOf(initial)
            val applied = mutableListOf<ProjectEdit>()
            setContent {
                HermesTheme(scheme) {
                    ProjectEditorDialog(
                        state, onAsk = { state = state.copy(pending = it) },
                        onConfirm = { applied += state.pending!!; state = state.copy(pending = null) },
                        onCancel = { state = state.copy(pending = null) }, onClose = {}, onRetry = {},
                        listFolders = { dir, _ -> FolderListing(if (dir == "~/") listOf("notes") else emptyList()) },
                    )
                }
            }
            onNodeWithText("Primary folder").assertIsDisplayed()
            onNodeWithContentDescription("Remove folder: /site").performClick()
            onNodeWithText("/site").assertIsDisplayed()
            onNodeWithText(folderNote).assertIsDisplayed()
            onNodeWithText("Cancel").performClick()
            assertEquals(emptyList(), applied)
            onNodeWithText("Make primary").performClick()
            onNodeWithText("/docs").assertIsDisplayed()
            onNodeWithText(folderNote).assertIsDisplayed()
            onNodeWithText("Apply").performClick()
            onNodeWithContentDescription("Remove folder: /docs").performClick()
            onNodeWithText(folderNote).assertDoesNotExist()
            onNodeWithText("Remove").performClick()
            onNodeWithText("Add folder").performScrollTo().performClick()
            val addButton = hasClickAction() and hasText("Add folder")
            onNode(addButton).assertIsNotEnabled()
            onNodeWithText("Browse folders").performClick()
            onNodeWithText("notes").performClick()
            onNodeWithText("Use this folder").performClick()
            onNodeWithText("Make primary").performClick()
            onNode(addButton).performClick()
            onNodeWithText("~/notes").assertIsDisplayed()
            onNodeWithText(folderNote).assertIsDisplayed()
            assertEquals(2, applied.size)
            onNodeWithText("Add").performClick()
            assertEquals(listOf(
                ProjectEdit(ProjectAction.Primary, site.id, "/docs"),
                ProjectEdit(ProjectAction.Remove, site.id, "/docs"),
                ProjectEdit(ProjectAction.Add, site.id, "~/notes", primary = true),
            ), applied)
        }
    }

    @Test
    fun archiveAndRestoreAreReachableInAShortWindowAndShowOnlyArchivedRows() = runDesktopComposeUiTest(width = 640, height = 300) {
        var state by mutableStateOf(initial)
        val asked = mutableListOf<ProjectEdit>()
        setContent {
            HermesTheme(ColorScheme.Light) {
                ProjectEditorDialog(
                    state, onAsk = { state = state.copy(pending = it) },
                    onConfirm = { asked += state.pending!! }, onCancel = {}, onClose = {}, onRetry = {},
                    listFolders = { _, _ -> error("not browsing") },
                )
            }
        }
        onNodeWithText("Archive project").performScrollTo().performClick()
        onNodeWithText("Archive").assertIsDisplayed().performClick()
        state = initial.copy(target = null, records = ProjectRecords(listOf(row.copy(archived = true), StoredProject("p_other", "Other"))))
        onNodeWithText("Other").assertDoesNotExist()
        onNodeWithText("Restore project").performScrollTo().performClick()
        onNodeWithText("Restore").assertIsDisplayed().performClick()
        assertEquals(listOf(ProjectEdit(ProjectAction.Archive, site.id), ProjectEdit(ProjectAction.Restore, site.id)), asked)
    }
}
