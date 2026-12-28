package dev.hermeskotlin.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.components.rememberSidebarState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A phone's two screens, Home and the chat, as [LunaShellLayout] shows them: one at a time, one in reach. */
@OptIn(ExperimentalTestApi::class)
class LunaPhoneFrameTest {
    private var rows = 0
    private var chats = 0

    private fun ComposeUiTest.frame(): LunaShellState {
        var made: LunaShellState? = null
        setContent {
            HermesTheme(ColorScheme.Dark) {
                val state = rememberLunaShellState(rememberSidebarState(), desktop = false)
                made = state
                LunaShellLayout(
                    state, dockedBreakpoint = 10_000.dp, dockedWidth = 304.dp, onDockedWidthChange = null,
                    list = {
                        Box(Modifier.fillMaxSize().padding(top = 300.dp)) {
                            Box(Modifier.size(200.dp, 60.dp).testTag(ROW).background(Color.Red).clickable { rows++ }) { Text("Home") }
                        }
                    },
                ) {
                    Box(Modifier.fillMaxSize().testTag(CHAT).background(Color.Blue).clickable { chats++ }) { Text("Chat") }
                }
            }
        }
        waitForIdle()
        return made!!
    }

    @Test
    fun aFingerThatSlipsAHairStillOpensWhatItIsOn() = runDesktopComposeUiTest(width = 360, height = 640) {
        val shell = frame()
        onNodeWithTag(ROW).performTouchInput { down(center); moveBy(Offset(1f, 1f)); up() }
        runOnIdle { assertEquals(1, rows) }
        runOnIdle { shell.showContent() }
        waitForIdle()
        onNodeWithTag(CHAT).performTouchInput { down(center); moveBy(Offset(1f, 1f)); up() }
        runOnIdle { assertEquals(1, chats) }
    }

    @Test
    fun onlyTheScreenInFrontIsInReach() = runDesktopComposeUiTest(width = 360, height = 640) {
        val shell = frame()
        onNodeWithText("Home").assertExists()
        onNodeWithText("Chat").assertDoesNotExist()
        // On nothing of Home's: the chat behind it hears none of it.
        onRoot().performTouchInput { click(Offset(20f, 600f)) }
        runOnIdle { assertEquals(0 to 0, rows to chats) }

        runOnIdle { shell.showContent() }
        waitForIdle()
        onNodeWithText("Home").assertDoesNotExist()
        onNodeWithText("Chat").assertExists()
        // Where Home's row stands.
        onRoot().performTouchInput { click(Offset(60f, 330f)) }
        runOnIdle { assertEquals(0 to 1, rows to chats) }

        runOnIdle { shell.showHome() }
        waitForIdle()
        onRoot().performTouchInput { click(Offset(60f, 330f)) }
        runOnIdle { assertEquals(1 to 1, rows to chats) }
    }

    @Test
    fun goingInAndOutTheTwoAreNeverSeenThroughEachOther() = runDesktopComposeUiTest(width = 360, height = 640) {
        val shell = frame()
        mainClock.autoAdvance = false
        for (into in listOf(true, false)) {
            runOnIdle { if (into) shell.showContent() else shell.showHome() }
            var home = 0
            var chat = 0
            repeat(40) {
                mainClock.advanceTimeBy(16)
                val pixel = onRoot().captureToImage().toPixelMap()[60, 350]
                val homeSeen = pixel.red > 0.08f
                val chatSeen = pixel.blue > 0.08f
                assertTrue(!(homeSeen && chatSeen), "both are seen at once: $pixel")
                if (homeSeen) home++
                if (chatSeen) chat++
            }
            assertTrue(if (into) chat > home else home > chat, "going ${if (into) "in" else "out"}: Home in $home frames, the chat in $chat")
        }
    }

    private companion object {
        const val ROW = "row"
        const val CHAT = "chat"
    }
}
