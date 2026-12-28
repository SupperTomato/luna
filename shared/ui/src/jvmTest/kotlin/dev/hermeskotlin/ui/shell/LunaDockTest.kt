package dev.hermeskotlin.ui.shell

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** The bar: each place goes where it says, the line over them asks, Talk starts a voice chat, Menu opens the menu. */
@OptIn(ExperimentalTestApi::class)
class LunaDockTest {

    @Test
    fun eachPlaceOnTheDockGoesWhereItSays() = runComposeUiTest {
        val went = mutableListOf<String>()
        setContent {
            HermesTheme(ColorScheme.Dark) {
                LunaHomeDock(
                    place = LunaDockPlace.Chats,
                    inboxUnread = 2,
                    onPlace = { went += it.name },
                    onAsk = { went += "Ask" },
                    onTalk = { went += "Talk" },
                    onMenu = { went += "Menu" },
                )
            }
        }
        onNodeWithContentDescription("Chats").assertIsSelected()
        onNodeWithContentDescription("Inbox, 2 unread").performClick()
        onNodeWithContentDescription("Talk to Hermes").performClick()
        onNodeWithText("Ask or find anything").performClick()
        onNodeWithContentDescription("Today").performClick()
        onNodeWithContentDescription("Bots").performClick()
        onNodeWithContentDescription("Menu").performClick()
        onNodeWithContentDescription("Chats").performClick()
        waitForIdle()
        assertEquals(listOf("Inbox", "Talk", "Ask", "Today", "Bots", "Menu", "Chats"), went)
    }

    @Test
    fun theMenuSheetsTilesOpenTheirPages() = runComposeUiTest {
        val picked = mutableListOf<LunaDestination>()
        var edited = false
        setContent {
            HermesTheme(ColorScheme.Light) {
                LunaMenuContent(
                    lunaMenuShown(null), "Home", connected = true, inboxUnread = 0,
                    onPick = { picked += it }, onAccount = {}, onSearch = {}, onEdit = { edited = true },
                )
            }
        }
        // Tiles say their names; Settings is always last and always there.
        for (name in listOf("Bots & rooms", "Scheduled", "Insights & usage", "Settings")) {
            androidx.compose.ui.test.hasText(name).let { onNode(it).performClick() }
        }
        onNode(androidx.compose.ui.test.hasText("Edit this menu")).performClick()
        waitForIdle()
        assertEquals(
            listOf(LunaDestination.BotsRooms, LunaDestination.Scheduled, LunaDestination.InsightsUsage, LunaDestination.Settings),
            picked,
        )
        assertEquals(true, edited)
    }
}
