package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.rooms.HostedRooms
import dev.hermeskotlin.core.rooms.Room
import dev.hermeskotlin.core.rooms.RoomListFallback
import dev.hermeskotlin.core.rooms.RoomRoute
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RoomBrowserUi85Test {
    private val gateway = GatewayUrl.parse("https://rooms.example")

    @Test
    fun matchingNamesShowTheirOwnersAndSelectTheRightRoomAtPhoneWidth() = runComposeUiTest {
        val rooms = listOf("writer", "review").map { Room("same", "Team", route = RoomRoute(gateway, it)) }
        var picked: Room? = null
        setContent {
            HermesTheme(ColorScheme.Light) {
                Box(Modifier.size(360.dp, 360.dp)) {
                    HostedRoomRows(RoomBrowserState(result = HostedRooms(rooms, listOf("offline")))) { picked = it }
                }
            }
        }
        onNodeWithText("offline", substring = true).assertIsDisplayed()
        onNodeWithText("writer", substring = true).assertIsDisplayed()
        onNodeWithText("review", substring = true).assertIsDisplayed().performClick()
        runOnIdle { assertEquals(rooms.last(), picked) }
    }

    @Test
    fun aRestrictedListIsNotLabelledAsAllProfilesInDarkMode() = runComposeUiTest {
        val room = Room("r", "Team", route = RoomRoute(gateway, "writer"))
        val result = HostedRooms(listOf(room), fallback = RoomListFallback.Restricted)
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Box(Modifier.size(360.dp, 240.dp)) {
                    HostedRoomRows(RoomBrowserState(result = result)) {}
                }
            }
        }
        onNodeWithText("permission", substring = true).assertIsDisplayed()
        onNodeWithText("writer", substring = true).assertIsDisplayed()
    }
}
