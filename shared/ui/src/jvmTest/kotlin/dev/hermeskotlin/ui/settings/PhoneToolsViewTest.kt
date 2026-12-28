package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.PhoneToolsStatus
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.phone_need_calendar
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.StringResource

/** The list of what Hermes can use on this phone: what it may do with each in words, and the way to a tool's own page. */
@OptIn(ExperimentalTestApi::class)
class PhoneToolsViewTest {
    private val someOn = AppSettings(
        phoneTools = true,
        phoneToolsOn = listOf(PhoneTool.Calendar, PhoneTool.Battery, PhoneTool.Compose, PhoneTool.Open).map { it.id },
        phoneToolsAsk = mapOf(PhoneTool.Open.id to false),
    )

    @Test fun everyToolStandsOnTheListOnce() {
        val listed = ToolShelf.entries.flatMap { it.tools }
        assertEquals(listed.size, listed.toSet().size)
        // It rings, so it stands with the calls.
        assertEquals(PhoneTool.entries.toSet() - PhoneTool.CallMe, listed.toSet())
    }

    @Test fun thePageAndItsRowsSayWhatHermesMayDo() = runDesktopComposeUiTest(width = 360, height = 800) {
        setContent { page(someOn) }
        onNodeWithText("Hermes may use 4 things on this phone. It asks you first for 2 of them.").assertIsDisplayed()
        row(PhoneTool.Calendar, "Asks first").assertExists()
        row(PhoneTool.Compose, "Asks every time").assertExists()
        row(PhoneTool.Battery, "Allowed").assertExists()
        row(PhoneTool.Open, "Allowed").assertExists()
        row(PhoneTool.Location, "Off").assertExists()
    }

    /** How many tools are on says nothing while none of them can be reached. */
    @Test fun theGatewaysSideIsSaidInsteadWhileItIsAway() = runDesktopComposeUiTest(width = 360, height = 800) {
        setContent { page(someOn, state = PhoneToolsStatus.State.Offline) }
        onNodeWithText("Waiting to connect to the gateway.").assertIsDisplayed()
        onNodeWithText("Hermes may use", substring = true).assertDoesNotExist()
    }

    @Test fun pickingAskFirstOnlyTurnsTheToolOn() = runDesktopComposeUiTest(width = 360, height = 800) {
        val turned = mutableListOf<Pair<PhoneTool, Boolean>>()
        val approvals = mutableListOf<Pair<PhoneTool, Boolean>>()
        setContent { page(AppSettings(phoneTools = true), onTool = { tool, on -> turned += tool to on }, onPermission = { tool, on -> approvals += tool to on }) }
        onNodeWithText("Calendar").performScrollTo().performClick()
        onNodeWithText("Ask first").performScrollTo().performClick()
        assertEquals(listOf(PhoneTool.Calendar to true), turned)
        assertEquals(emptyList(), approvals)
    }

    @Test fun whatAndroidStillNeedsIsSaidOnceTheToolIsOn() = runDesktopComposeUiTest(width = 360, height = 800) {
        var settings by mutableStateOf(AppSettings(phoneTools = true))
        val asked = mutableListOf<PhoneTool>()
        setContent {
            page(settings, missing = { tool -> Res.string.phone_need_calendar.takeIf { tool == PhoneTool.Calendar } }, onAllow = { asked += it })
        }
        val need = "Allow Luna to use your calendar."
        row(PhoneTool.Calendar, "Off").assertExists()
        onNodeWithText(need).assertDoesNotExist()

        runOnIdle { settings = settings.copy(phoneToolsOn = listOf(PhoneTool.Calendar.id)) }
        row(PhoneTool.Calendar, need).performScrollTo().performClick()
        onNodeWithText(need).performScrollTo().assertIsDisplayed()
        onNodeWithText("Allow on this phone").performScrollTo().performClick()
        assertEquals(listOf(PhoneTool.Calendar), asked)
    }

    /** The search names a row that only the tool's own page has: that page opens, once, and Back leads to the list. */
    @Test fun aRowTheSearchFoundOpensItsToolsPage() = runDesktopComposeUiTest(width = 360, height = 800) {
        setContent { page(AppSettings(phoneTools = true), target = LunaSettingsTarget("Require approval to change calendar events", 1)) }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Ask first").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Require approval to change calendar events").assertExists()
        onNodeWithText("Off").assertIsSelected()

        onNodeWithContentDescription("Back").performClick()
        row(PhoneTool.Calendar, "Off").assertExists()
        mainClock.advanceTimeBy(2_000)
        onNodeWithText("Ask first").assertDoesNotExist()
    }

    @Test fun quietHoursAreALineOneCanRead() = runDesktopComposeUiTest(width = 360, height = 800) {
        val settings = AppSettings(phoneTools = true, phoneRings = true, quietHours = true, quietFrom = 22 * 60, quietUntil = 7 * 60)
        setContent { page(settings) }
        onNode(hasText("Quiet hours") and hasText("From 22:00 to 07:00")).performScrollTo().assertIsOn()
    }

    /** [tool]'s row on the list, which says [state] under its name. */
    private fun ComposeUiTest.row(tool: PhoneTool, state: String) = onNode(hasText(tool.title) and hasText(state))

    @Composable
    private fun page(
        settings: AppSettings,
        state: PhoneToolsStatus.State = PhoneToolsStatus.State.On,
        target: LunaSettingsTarget? = null,
        missing: (PhoneTool) -> StringResource? = { null },
        onAllow: (PhoneTool) -> Unit = {},
        onTool: (PhoneTool, Boolean) -> Unit = { _, _ -> },
        onPermission: (PhoneTool, Boolean) -> Unit = { _, _ -> },
    ) {
        HermesTheme(ColorScheme.Dark) {
            CompositionLocalProvider(LocalDesktopLayout provides false, LocalLunaSettingsTarget provides target) {
                PhoneToolsView(
                    settings = settings, status = PhoneToolsStatus(state), recent = emptyList(),
                    onBack = {}, onAll = {}, onTool = onTool, onSetUp = {}, onPermission = onPermission,
                    missing = missing, onAllow = onAllow,
                )
            }
        }
    }
}
