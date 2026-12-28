package dev.hermeskotlin.ui.rooms

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Users
import com.composeunstyled.Text
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.MenuAction
import kotlin.test.Test
import kotlin.test.assertEquals

/** Making a room and its menu, on a phone. */
@OptIn(ExperimentalTestApi::class)
class ObsidianRoomsTest {
    private val bots = (1..12).map { Bot("bot$it", displayName = "Helper $it", description = "Looks after part $it") }

    @Composable
    private fun Phone(scheme: ColorScheme, content: @Composable () -> Unit) {
        HermesTheme(scheme) { CompositionLocalProvider(LocalDesktopLayout provides false) { content() } }
    }

    @Test
    fun aRoomIsMadeInAShortWindowWithTheCountAndCreateAlwaysInView() = runDesktopComposeUiTest(width = 360, height = 360) {
        var made: Pair<String, List<Bot>>? = null
        setContent {
            Phone(ColorScheme.Dark) {
                CreateRoomDialog(visible = true, bots = bots, busy = null, onDismiss = {}, onCreate = { name, members -> made = name to members })
            }
        }
        onNodeWithText("0 picked").assertIsDisplayed()
        onNodeWithText("Create").assertIsDisplayed().assertIsNotEnabled()
        onNode(hasSetTextAction()).performTextInput("Release room")
        listOf("Helper 1", "Helper 12").forEach { onNodeWithText(it).performScrollTo().performClick() }
        onNodeWithText("2 picked").assertIsDisplayed()
        onNodeWithText("Create").assertIsDisplayed().performClick()
        runOnIdle { assertEquals("Release room" to listOf(bots.first(), bots.last()), made) }
    }

    @Test
    fun aPickSaysWhatTheBotIsForAndTellsTwoOfOneNameApart() = runDesktopComposeUiTest(width = 320, height = 640) {
        val same = listOf(Bot("writer", displayName = "Writer", description = "Drafts"), Bot("writer-2", displayName = "Writer"), bots.first())
        setContent {
            Phone(ColorScheme.Light) { CreateRoomDialog(visible = true, bots = same, busy = null, onDismiss = {}, onCreate = { _, _ -> }) }
        }
        listOf("@writer \u00B7 Drafts", "@writer-2", "Looks after part 1").forEach { onNodeWithText(it).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun deletingARoomIsTheLastThingInItsMenu() = runDesktopComposeUiTest(width = 360, height = 640) {
        val picked = mutableListOf<String>()
        setContent {
            Phone(ColorScheme.Dark) {
                DropdownMenu(
                    expanded = true,
                    onExpandedChange = {},
                    items = {
                        RoomMenuActions(onRename = { picked += "rename" }, onDelete = { picked += "delete" }) {
                            MenuAction("Members", Glyphs.Users) { picked += "members" }
                        }
                    },
                ) { Text("Release room") }
            }
        }
        val tops = listOf("Rename", "Members", "Delete room").map { onNodeWithText(it).assertIsDisplayed().getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        onNodeWithText("Delete room").performClick()
        runOnIdle { assertEquals(listOf("delete"), picked) }
    }
}
