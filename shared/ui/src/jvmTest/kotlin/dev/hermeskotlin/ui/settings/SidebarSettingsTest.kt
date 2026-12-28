package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.bots.SidebarMode
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.preview.LunaPreview
import dev.hermeskotlin.ui.preview.PreviewScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SidebarSettingsTest {
    @Test
    fun keepRunningRequiresASystemTray() = runComposeUiTest {
        var available by mutableStateOf(true)
        setContent {
            HermesTheme(ColorScheme.Light) {
                SettingsView(AppSettings(closeToTray = true), GatewayInfo(), "https://fixture.example", {}, {}, {}, {}, trayAvailable = available, startPage = LunaSettingsPage.Desktop)
            }
        }
        val row = onNodeWithText("Keep running in the tray")
        row.performScrollTo().assertIsOn()
        runOnIdle { available = false }
        onNodeWithText("Zoom").performScrollTo().assertExists()
        row.assertDoesNotExist()
    }


    @Test
    fun theSectionGoesWithOneSwitchAndEachPageWithItsOwn() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        setContent {
            HermesTheme(ColorScheme.Dark) {
                SidebarPagesView(settings, onUpdate = { settings = it(settings) }, onBack = {}, desktop = false)
            }
        }
        onNodeWithText("Inbox").performScrollTo().assertIsOn()
        onNodeWithText("Insights").performScrollTo().assertIsOn().performClick()
        assertEquals(listOf("Insights"), settings.sidebarNavHidden)
        onNodeWithText("Insights").assertIsOff()

        // The whole section off: the pages go from the page too, and what was hidden is kept.
        onNodeWithText("Show page buttons").performClick()
        assertFalse(settings.sidebarNav)
        onNodeWithText("Archived").assertDoesNotExist()
        onNodeWithText("Show page buttons").performClick()
        assertTrue(settings.sidebarNav)
        onNodeWithText("Insights").performScrollTo().assertIsOff()
        onNodeWithText("Archived").performScrollTo().assertIsOn()
    }

    @Test
    fun aDesktopHasNoInboxToHide() = runComposeUiTest {
        setContent {
            HermesTheme(ColorScheme.Light) {
                SidebarPagesView(AppSettings(), onUpdate = {}, onBack = {}, desktop = true)
            }
        }
        onNodeWithText("Scheduled").performScrollTo().assertIsOn()
        onNodeWithText("Inbox").assertDoesNotExist()
    }

    @Test
    fun aPlaceIsCarriedPastItsNeighbourByItsHandle() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        setContent {
            HermesTheme(ColorScheme.Dark) {
                SidebarPagesView(settings, onUpdate = { settings = it(settings) }, onBack = {}, desktop = false)
            }
        }
        val today = onNodeWithContentDescription("Drag Today to reorder").performScrollTo()
        val chats = onNodeWithContentDescription("Drag Chats to reorder")
        val row = chats.fetchSemanticsNode().positionInRoot.y - today.fetchSemanticsNode().positionInRoot.y
        today.performTouchInput {
            down(center)
            // Far enough to be a drag, then a row's height in two moves.
            moveBy(Offset(0f, viewConfiguration.touchSlop + 1f))
            moveBy(Offset(0f, row / 2))
            moveBy(Offset(0f, row / 2))
            up()
        }
        runOnIdle { assertEquals(listOf("Chats", "Today", "BotsRooms"), settings.lunaMenuOrder.take(3)) }
    }

    @Test
    fun aScreenReaderMovesAPlaceWithoutDragging() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        setContent {
            HermesTheme(ColorScheme.Light) {
                SidebarPagesView(settings, onUpdate = { settings = it(settings) }, onBack = {}, desktop = false)
            }
        }
        fun moves() = onNodeWithContentDescription("Drag Today to reorder").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        // The first of its group can only go down.
        val down = moves().single()
        assertEquals("Move down", down.label)
        runOnIdle { assertTrue(down.action()) }
        runOnIdle { assertEquals(listOf("Chats", "Today", "BotsRooms"), settings.lunaMenuOrder.take(3)) }
        assertEquals(listOf("Move up", "Move down"), moves().map { it.label })
    }

    @Test
    fun desktopPreviewShowsTheInboxSwitch() = runComposeUiTest {
        setContent { LunaPreview(PreviewScene.SidebarPages) }
        onNodeWithText("Inbox").performScrollTo().assertIsOn()
    }

    @Test
    fun withoutTheSwitchSettingsPickTheView() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        setContent {
            HermesTheme(ColorScheme.Light) {
                SettingsView(settings, GatewayInfo(), "https://fixture.example", { change -> settings = change(settings) }, {}, {}, {}, startPage = LunaSettingsPage.LookLayout)
            }
        }
        // With the switch, there's no view to pick here.
        onNodeWithText("Sidebar shows").assertDoesNotExist()
        onNodeWithText("Chats and Bots switch").performScrollTo().assertIsOn().performClick()
        assertFalse(settings.sidebarModeSwitch)
        onNodeWithText("Sidebar shows").performScrollTo().assertExists()
        onNodeWithText("Bots").performScrollTo().performClick()
        assertEquals(SidebarMode.Bots, settings.sidebarView)
        // The pages row says how many show.
        onNodeWithText("Sidebar pages").performScrollTo().assertExists()
        onNodeWithText("All shown.").performScrollTo().assertExists()
    }
}
