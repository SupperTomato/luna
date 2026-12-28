package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.PhoneToolsStatus
import dev.hermeskotlin.core.phonetools4.THEFT_TOOLS
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import kotlin.test.Test
import kotlin.test.assertEquals

/** What Hermes may do with a tool is picked on the tool's own page: nothing, only what the user says yes to, or all of it. */
@OptIn(ExperimentalTestApi::class)
class PhoneToolPermissionTest {
    private val approvalTitles = mapOf(
        PhoneTool.Sound to "Require approval to change sound controls",
        PhoneTool.Alarms to "Require approval to set alarms and timers",
        PhoneTool.Open to "Require approval to open links, maps and apps",
        PhoneTool.Clipboard to "Require approval to copy text",
        PhoneTool.Geofences to "Require approval to change watched places",
        PhoneTool.Calendar to "Require approval to change calendar events",
        PhoneTool.Music to "Require approval to play music",
        PhoneTool.Camera to "Require approval to use the camera",
        PhoneTool.Record to "Require approval to record audio",
    )

    @Test fun permissionsAreSeparateFromToolEnablement() = runDesktopComposeUiTest(width = 360, height = 800) {
        setContent { page(AppSettings(phoneTools = true)) }
        approvalTitles.forEach { (tool, title) ->
            open(tool)
            onNodeWithText("Off").performScrollTo().assertIsSelected()
            onNodeWithText(title).performScrollTo().assertIsNotSelected()
            onNodeWithText("Allowed").performScrollTo().assertIsNotSelected()
            back()
        }
    }

    @Test fun onlyExistingWriteToolsHaveExactlyOneCompanion() = runDesktopComposeUiTest(width = 360, height = 800) {
        setContent { page(AppSettings(phoneTools = true, phoneToolsOn = PhoneTool.entries.map { it.id })) }
        onAllNodes(hasText("Require approval", substring = true)).assertCountEquals(0)
        approvalTitles.forEach { (tool, title) ->
            open(tool)
            onAllNodes(hasText("Require approval", substring = true)).assertCountEquals(1)
            onNodeWithText(title).performScrollTo().assertIsEnabled().assertIsSelected()
            back()
        }
    }

    /** Only a tool whose approval is the user's to turn off can be left to run without asking once it changes something. */
    @Test fun aToolIsNeverOfferedMoreThanItMayHave() {
        val asksUnlessTold = approvalTitles.keys +
            listOf(PhoneTool.Photos, PhoneTool.CallLog, PhoneTool.Messages, PhoneTool.Notifications, PhoneTool.Watch)
        val asksAlways = THEFT_TOOLS + listOf(
            PhoneTool.Control, PhoneTool.Compose, PhoneTool.Intent, PhoneTool.OtpReveal, PhoneTool.ScreenRecord, PhoneTool.LunaSettings, PhoneTool.Health,
        )
        for (tool in PhoneTool.entries) {
            val expected = when (tool) {
                in asksUnlessTold -> listOf(ToolLeave.Off, ToolLeave.Asks, ToolLeave.Allowed)
                in asksAlways -> listOf(ToolLeave.Off, ToolLeave.Asks)
                else -> listOf(ToolLeave.Off, ToolLeave.Allowed)
            }
            assertEquals(expected, toolLeaves(tool), tool.id)
        }
    }

    @Test fun turningAToolOffRetainsItsPermissionPreference() = runDesktopComposeUiTest(width = 360, height = 640) {
        var settings by mutableStateOf(AppSettings(phoneTools = true, phoneToolsOn = listOf(PhoneTool.Alarms.id)))
        var changes = 0
        setContent {
            page(settings, onTool = { tool, on ->
                settings = settings.copy(phoneToolsOn = if (on) settings.phoneToolsOn + tool.id else settings.phoneToolsOn - tool.id)
            }, onPermission = { tool, on ->
                changes++
                settings = settings.copy(phoneToolsAsk = settings.phoneToolsAsk + (tool.id to on))
            })
        }
        val question = "Turn off approval for Alarms and timers?"
        open(PhoneTool.Alarms)
        onNodeWithText("Ask first").performScrollTo().assertIsSelected()
        onNodeWithText("Allowed").performScrollTo().performClick()
        answer(question, "Turn off")
        onNodeWithText("Allowed").performScrollTo().assertIsSelected()

        onNodeWithText("Off").performScrollTo().performClick()
        onNodeWithText("Off").assertIsSelected()
        assertEquals(emptyList(), settings.phoneToolsOn)
        assertEquals(false, settings.phoneToolsAsk[PhoneTool.Alarms.id])

        // On again as it was left: the approval was turned off already, so nothing is asked and nothing changes.
        onNodeWithText("Allowed").performScrollTo().performClick()
        onAllNodesWithText(question).assertCountEquals(0)
        onNodeWithText("Allowed").assertIsSelected()
        assertEquals(listOf(PhoneTool.Alarms.id), settings.phoneToolsOn)
        assertEquals(1, changes)
    }

    @Test fun turningApprovalOffAsksFirstAndTurningItOnDoesNot() = runDesktopComposeUiTest(width = 360, height = 640) {
        var settings by mutableStateOf(AppSettings(phoneTools = true, phoneToolsOn = listOf(PhoneTool.Calendar.id)))
        val changes = mutableListOf<Pair<PhoneTool, Boolean>>()
        setContent {
            page(settings, onPermission = { tool, on ->
                changes += tool to on
                settings = settings.copy(phoneToolsAsk = settings.phoneToolsAsk + (tool.id to on))
            })
        }
        val title = "Turn off approval for Calendar?"
        open(PhoneTool.Calendar)

        // Cancel keeps approval on and changes nothing.
        onNodeWithText("Allowed").performScrollTo().performClick()
        onNodeWithText(title).assertIsDisplayed()
        // Calendar writes need no app in front: the user is told they happen even while Luna is closed.
        onNodeWithText("even while Luna is closed", substring = true).assertIsDisplayed()
        answer(title, "Cancel")
        assertEquals(emptyList(), changes)
        onNodeWithText("Ask first").performScrollTo().assertIsSelected()

        // Turn off is the only way it goes off.
        onNodeWithText("Allowed").performScrollTo().performClick()
        answer(title, "Turn off")
        assertEquals(listOf(PhoneTool.Calendar to false), changes)
        onNodeWithText("Allowed").performScrollTo().assertIsSelected()

        // Back on at once, with no question.
        onNodeWithText("Ask first").performScrollTo().performClick()
        assertEquals(listOf(PhoneTool.Calendar to false, PhoneTool.Calendar to true), changes)
        onAllNodesWithText(title).assertCountEquals(0)
        onNodeWithText("Ask first").assertIsSelected()
    }

    @Test fun permissionsCanBeConfiguredInLightThemeAt360dp() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { page(AppSettings(phoneTools = true, phoneToolsOn = listOf(PhoneTool.Open.id)), scheme = ColorScheme.Light) }
        open(PhoneTool.Open)
        onNodeWithText("Require approval to open links, maps and apps").performScrollTo().assertIsDisplayed().assertIsSelected()
        onNodeWithText("Require approval to call me").assertDoesNotExist()
    }

    @Test fun masterOffDoesNotOfferAnyToolOrPermissionSwitch() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { page(AppSettings(phoneToolsOn = PhoneTool.entries.map { it.id })) }
        for (tool in approvalTitles.keys) onNodeWithText(tool.title).assertDoesNotExist()
        onAllNodes(hasText("Require approval", substring = true)).assertCountEquals(0)
    }

    @Test fun storedReadApprovalOverridesDoNotAddCompanionControls() = runDesktopComposeUiTest(width = 360, height = 640) {
        val stored = AppSettings(
            phoneTools = true,
            phoneToolsOn = PhoneTool.entries.map { it.id },
            phoneToolsAsk = PhoneTool.entries.associate { it.id to true },
        )
        setContent { page(stored) }
        for (tool in listOf(PhoneTool.Battery, PhoneTool.Location, PhoneTool.Contacts)) {
            open(tool)
            onNodeWithText("Allowed").performScrollTo().assertIsSelected()
            onNodeWithText("Ask first").assertDoesNotExist()
            onAllNodes(hasText("Require approval", substring = true)).assertCountEquals(0)
            back()
        }
        onNodeWithText("Require approval to call me").assertDoesNotExist()
    }

    /** Opens [tool]'s page from the list. */
    private fun ComposeUiTest.open(tool: PhoneTool) {
        onNodeWithText(tool.title).performScrollTo().performClick()
    }

    private fun ComposeUiTest.back() {
        onNodeWithContentDescription("Back").performClick()
    }

    /** Taps [key] in the dialog that asks [question], and waits for it to go: until then it takes every tap. */
    private fun ComposeUiTest.answer(question: String, key: String) {
        onNodeWithText(key).performClick()
        waitUntil { onAllNodesWithText(question).fetchSemanticsNodes().isEmpty() }
    }

    @androidx.compose.runtime.Composable
    private fun page(
        settings: AppSettings,
        scheme: ColorScheme = ColorScheme.Dark,
        onTool: (PhoneTool, Boolean) -> Unit = { _, _ -> },
        onPermission: (PhoneTool, Boolean) -> Unit = { _, _ -> },
    ) {
        HermesTheme(scheme) {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                PhoneToolsView(
                    settings = settings, status = PhoneToolsStatus(PhoneToolsStatus.State.On), recent = emptyList(),
                    onBack = {}, onAll = {}, onTool = onTool, onSetUp = {}, onPermission = onPermission,
                )
            }
        }
    }
}
