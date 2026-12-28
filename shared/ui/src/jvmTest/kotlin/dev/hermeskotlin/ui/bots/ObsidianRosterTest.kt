package dev.hermeskotlin.ui.bots

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotMeta
import dev.hermeskotlin.core.bots.BotSession
import dev.hermeskotlin.core.rooms.Room
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.ui.LocalWindowFit
import dev.hermeskotlin.ui.WindowFit
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.sessions.PreviewBotActions
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The roster on a phone: making, finding and telling apart bots and rooms. */
@OptIn(ExperimentalTestApi::class)
class ObsidianRosterTest {
    private val writer = Bot("writer", displayName = "Writer", description = "Drafts and edits")

    /** A phone; with [WindowFit.Cover] the page lists every bot instead of standing them round the Moon. */
    @Composable
    private fun Phone(scheme: ColorScheme = ColorScheme.Dark, fit: WindowFit = WindowFit.Phone, content: @Composable () -> Unit) {
        HermesTheme(scheme) {
            CompositionLocalProvider(LocalDesktopLayout provides false, LocalWindowFit provides fit, LocalLunaMotion provides false) { content() }
        }
    }

    @Test
    fun aBotAndARoomAreMadeFromThePagesOneKey() = runDesktopComposeUiTest(width = 320, height = 900) {
        val asked = mutableListOf<String>()
        setContent {
            Phone {
                BotsRoster(
                    state = BotsUiState(bots = listOf(writer), loading = false),
                    avatars = emptyMap(),
                    selectedId = null,
                    selectedRunning = false,
                    nowSeconds = 0.0,
                    actions = object : BotActions by PreviewBotActions {
                        override fun create() { asked += "bot" }
                    },
                    onRetry = {},
                    onDismissNotice = {},
                    rooms = listOf(Room("r", "Release room")),
                    roomsAvailable = true,
                    onNewRoom = { asked += "room" },
                )
            }
        }
        listOf("New bot", "New room").forEach { what ->
            onNodeWithContentDescription("New bot or room").assertIsDisplayed().performClick()
            onNodeWithText(what).assertIsDisplayed().performClick()
            waitForIdle()
        }
        runOnIdle { assertEquals(listOf("bot", "room"), asked) }
    }

    @Test
    fun withoutHostedRoomsTheKeyMakesABotAtOnce() = runDesktopComposeUiTest(width = 320, height = 900) {
        var asked = 0
        setContent {
            Phone {
                BotsRoster(
                    state = BotsUiState(bots = listOf(writer), loading = false),
                    avatars = emptyMap(),
                    selectedId = null,
                    selectedRunning = false,
                    nowSeconds = 0.0,
                    actions = object : BotActions by PreviewBotActions {
                        override fun create() { asked++ }
                    },
                    onRetry = {},
                    onDismissNotice = {},
                )
            }
        }
        onNodeWithContentDescription("New bot").assertIsDisplayed().performClick()
        runOnIdle { assertEquals(1, asked) }
    }

    @Test
    fun aFewBotsStandRoundTheMoonAndThoseAtRestAreListedToo() = runDesktopComposeUiTest(width = 360, height = 900) {
        val opened = mutableListOf<String>()
        setContent {
            Phone {
                BotsRoster(
                    state = BotsUiState(bots = listOf(Bot(Bot.DEFAULT, isDefault = true), writer), loading = false),
                    avatars = emptyMap(),
                    selectedId = null,
                    selectedRunning = false,
                    runningBots = setOf(Bot.DEFAULT),
                    nowSeconds = 0.0,
                    actions = object : BotActions by PreviewBotActions {
                        override fun open(bot: Bot) { opened += bot.name }
                    },
                    onRetry = {},
                    onDismissNotice = {},
                )
            }
        }
        onNodeWithText("One working, one resting").assertIsDisplayed()
        // At work, so only in the middle; the other as a world and, resting, as a row.
        onNodeWithText("Hermes").assertIsDisplayed().performClick()
        val writers = onAllNodesWithText("Writer").assertCountEquals(2)
        writers[0].assertIsDisplayed().performClick()
        writers[1].assertIsDisplayed().performClick()
        runOnIdle { assertEquals(listOf(Bot.DEFAULT, "writer", "writer"), opened) }
    }

    @Test
    fun hiddenBotsAreOneTapFromTheNoticeThatAllOfThemAre() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent {
            Phone(ColorScheme.Light) {
                BotsRoster(
                    state = BotsUiState(hidden = listOf(writer), loading = false),
                    avatars = emptyMap(),
                    selectedId = null,
                    selectedRunning = false,
                    nowSeconds = 0.0,
                    actions = PreviewBotActions,
                    onRetry = {},
                    onDismissNotice = {},
                )
            }
        }
        onNodeWithText("Writer").assertDoesNotExist()
        onNodeWithText("Show hidden bots").assertIsDisplayed().performClick()
        onNodeWithText("Writer").assertIsDisplayed()
        // Said and done: it doesn't stay as a button that does nothing.
        onNodeWithText("Show hidden bots").assertDoesNotExist()
    }

    @Test
    fun aLongNameLeavesThePinTheTimeAndTheUnreadDotInViewOnANarrowPhone() = runDesktopComposeUiTest(width = 320, height = 640) {
        val name = "Keeper of every old note, receipt and half-finished list"
        val lastActive = 1_000.0
        val now = lastActive + 3 * 60
        val keeper = Bot(
            "keeper",
            displayName = name,
            canonicalSession = BotSession(id = "s", preview = "A long last line that has to give way as well, not run past the edge", lastActive = lastActive),
            uiMeta = JsonObject(mapOf(BotMeta.KEY to JsonObject(mapOf("pinned" to JsonPrimitive(true))))),
        )
        // The clock this machine reads it by.
        var time = ""
        setContent {
            Phone(fit = WindowFit.Cover) {
                time = ledgerTime(lastActive, (now * 1000).toLong())
                BotsRoster(
                    state = BotsUiState(bots = listOf(keeper), unread = setOf("keeper"), loading = false),
                    avatars = emptyMap(),
                    selectedId = null,
                    selectedRunning = false,
                    nowSeconds = now,
                    actions = PreviewBotActions,
                    onRetry = {},
                    onDismissNotice = {},
                )
            }
        }
        val pin = onNodeWithContentDescription("Pinned", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        val age = onNodeWithText(time, useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        val unread = onNodeWithContentDescription("Unread", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(pin.right <= age.left, "The pin (${pin.right}) runs into the time (${age.left})")
        // The time and the dot share the row's end, inside the page's gutter.
        assertTrue(age.right <= 304.dp && unread.right <= 304.dp, "time ${age.right}, dot ${unread.right}")
    }

    @Test
    fun roomsAndBotsNamesStartOnOneLine() = runDesktopComposeUiTest(width = 360, height = 900) {
        val members = (1..6).map { RoomMember(memberId = "m$it", profile = "bot$it", handle = "bot$it", displayName = "Bot $it") }
        setContent {
            Phone(fit = WindowFit.Cover) {
                BotsRoster(
                    state = BotsUiState(bots = listOf(writer), loading = false),
                    avatars = emptyMap(),
                    selectedId = null,
                    selectedRunning = false,
                    nowSeconds = 0.0,
                    actions = PreviewBotActions,
                    onRetry = {},
                    onDismissNotice = {},
                    rooms = listOf(Room("r", "Release room", members = members)),
                    roomsAvailable = true,
                )
            }
        }
        val bot = onNodeWithText("Writer", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        val room = onNodeWithText("Release room", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(bot.left, room.left)
        // Its worlds are silent and show three of them: who's in it, all six, is told by the second line.
        onNodeWithText(members.joinToString(", ") { it.label }, useUnmergedTree = true).assertIsDisplayed()
    }
}
