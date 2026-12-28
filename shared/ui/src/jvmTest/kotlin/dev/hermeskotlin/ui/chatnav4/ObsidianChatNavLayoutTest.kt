package dev.hermeskotlin.ui.chatnav4

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.settings.ChatNav4SmartFolder
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.applyAppLanguage
import dev.hermeskotlin.ui.sessions.RowStatus
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The recents cards, the side-chat strip and a smart folder's heading on a 320dp phone: every kind under its heading,
 * targets a thumb can hit, and counts that are never cut. All invented.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianChatNavLayoutTest {

    private val beforeLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() {
        applyAppLanguage(null)
        Locale.setDefault(beforeLocale)
    }

    private val now = System.currentTimeMillis() / 1000.0
    private val chats = listOf(
        SessionSummary("a", title = "Deploy the blog", preview = "Allow running the migration?", lastActive = now - 300),
        SessionSummary("b", title = "Nightly backups", preview = "Checking the second pool", lastActive = now - 60),
        SessionSummary("d", title = "Grocery list", preview = "Added oat milk", lastActive = now - 7200),
    )
    private val statuses = mapOf("a" to RowStatus(waiting = Waiting.Approval), "b" to RowStatus(running = true))

    @Composable
    private fun Themed(fontScale: Float = 1f, content: @Composable () -> Unit) {
        ProvideAppLanguage("en") {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                    Box(Modifier.fillMaxSize()) { content() }
                }
            }
        }
    }

    @Test
    fun theRecentsReadTopToBottomUnderTheirHeadings() = runSkikoComposeUiTest(size = Size(320f, 780f), density = Density(1f)) {
        var opened: String? = null
        var closed = 0
        setContent {
            Themed {
                RecentsCards(
                    chatNav4Recents(chats, statuses, openId = "d"), openId = "d", top = 0.dp, bottom = 0.dp,
                    onOpen = { opened = it.id }, onRefresh = {}, onClose = { closed++ },
                )
            }
        }
        val down = listOf("Recent chats", "Needs you", "Deploy the blog", "Running", "Nightly backups", "Recent", "Grocery list")
            .map { onNodeWithText(it).getBoundsInRoot().top.value }
        assertEquals(down.sorted(), down)
        // The kind is the heading's to show, and still each chat's to say, through its moon.
        onNode(hasText("Deploy the blog") and hasText("Allow running the migration?") and hasContentDescription("Needs you")).assertIsDisplayed()
        onNode(hasText("Grocery list") and hasText("Open now, Added oat milk")).assertIsDisplayed()

        onNodeWithText("Nightly backups").performClick()
        runOnIdle {
            assertEquals("b", opened)
            assertEquals(0, closed)
        }
        onRoot().performTouchInput { click(Offset(160f, 760f)) }
        runOnIdle { assertEquals(1, closed, "A tap under the last card closes them") }
    }

    @Test
    fun theSideChatStripFillsTheBandTheTranscriptLeavesIt() = runSkikoComposeUiTest(size = Size(320f, 200f), density = Density(1f)) {
        var back = 0
        setContent { Themed { SideChatChipRow("Trip to Kyoto", emptyList(), top = 0.dp, onBack = { back++ }, onOpen = {}) } }
        val chip = onNodeWithText("Back to Trip to Kyoto")
        val bounds = chip.getBoundsInRoot()
        // ChatNav4TranscriptLayer starts the sticky prompt 40dp down: no less to tap, and nothing under the prompt.
        assertEquals(0f, bounds.top.value, 0.5f)
        assertEquals(40f, bounds.bottom.value, 0.5f)
        chip.performTouchInput { click(Offset(width / 2f, 2f)) }
        runOnIdle { assertEquals(1, back) }
    }

    @Test
    fun aLongFolderNameLeavesTheCountsWhole() = runSkikoComposeUiTest(size = Size(320f, 200f), density = Density(1f)) {
        val name = "Weekly infrastructure standups and their reports"
        var folded = 0
        setContent {
            Themed(fontScale = 1.5f) {
                SmartFolderHeader(SmartFolderGroup(ChatNav4SmartFolder(name, "Standup"), chats, unread = 2, waiting = 1), open = true) { folded++ }
            }
        }
        val heading = onNodeWithText(name, useUnmergedTree = true).getBoundsInRoot()
        val waiting = onNodeWithText("1 needs you", useUnmergedTree = true).getBoundsInRoot()
        val unread = onNodeWithText("2 unread", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(waiting.top >= heading.bottom - 1.dp, "The counts share the long name's line: $heading, $waiting")
        assertTrue(waiting.right <= unread.left && unread.right <= 320.dp, "$waiting, $unread")
        onNodeWithText(name).performClick()
        runOnIdle { assertEquals(1, folded) }
    }
}
