package dev.hermeskotlin.ui.settings

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.ui.shell.LunaDestination
import dev.hermeskotlin.ui.shell.LunaMenuGroup
import dev.hermeskotlin.ui.shell.lunaMenuOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a settings page sets side by side, and where a place of the menu goes that is carried past another. */
class SettingsLayoutTest {
    @Test
    fun theRootsPanesStandAbreastWhileTheLongestNameFitsInOne() {
        // A phone 360 dp wide leaves them 336 between the page's sides, and so 139 for the words in each of two.
        assertTrue(rootPanesAbreast(room = 336.dp, name = 139.dp))
        assertFalse(rootPanesAbreast(room = 336.dp, name = 140.dp))
        // On the narrowest phone the same name needs the row to itself.
        assertFalse(rootPanesAbreast(room = 296.dp, name = 139.dp))
    }

    @Test
    fun theIconsStandByThreesOrAllSixAbreast() {
        assertEquals(3, stampsAcross(312.dp, fontScale = 1f))
        // Room for five would leave the sixth of a group alone in its row.
        assertEquals(3, stampsAcross(500.dp, fontScale = 1f))
        assertEquals(6, stampsAcross(592.dp, fontScale = 1f))
    }

    @Test
    fun largeNamesGetMoreRoomAndSmallOnesNoLess() {
        assertEquals(2, stampsAcross(312.dp, fontScale = 1.3f))
        assertEquals(2, stampsAcross(150.dp, fontScale = 2f))
        assertEquals(3, stampsAcross(530.dp, fontScale = 0.85f))
    }

    @Test
    fun aPlaceGoesPastItsNeighbourAndWhatIsHiddenBetweenThem() {
        val order = lunaMenuOrder(emptyList())
        // A desktop that gets no notifications doesn't show the Inbox, which keeps its place in the order.
        val shown = order.filter { it.group == LunaMenuGroup.Main } - LunaDestination.Inbox

        val up = menuPlaceMoved(order, shown, LunaDestination.Scheduled, up = true)
        assertEquals(
            listOf(LunaDestination.Today, LunaDestination.Chats, LunaDestination.Scheduled, LunaDestination.BotsRooms, LunaDestination.Inbox),
            up.take(5),
        )
        val down = menuPlaceMoved(order, shown, LunaDestination.BotsRooms, up = false)
        assertEquals(
            listOf(LunaDestination.Today, LunaDestination.Chats, LunaDestination.Inbox, LunaDestination.Scheduled, LunaDestination.BotsRooms),
            down.take(5),
        )
        // The other groups stay as they were.
        assertEquals(order.drop(5), up.drop(5))
        assertEquals(order.drop(5), down.drop(5))
    }

    @Test
    fun aPlaceAtTheEndOfItsGroupHasNowhereToGo() {
        val order = lunaMenuOrder(emptyList())
        val shown = order.filter { it.group == LunaMenuGroup.Main }
        assertEquals(order, menuPlaceMoved(order, shown, LunaDestination.Today, up = true))
        assertEquals(order, menuPlaceMoved(order, shown, LunaDestination.Scheduled, up = false))
        // Nor has one that isn't on the page.
        assertEquals(order, menuPlaceMoved(order, shown - LunaDestination.Inbox, LunaDestination.Inbox, up = true))
    }
}
