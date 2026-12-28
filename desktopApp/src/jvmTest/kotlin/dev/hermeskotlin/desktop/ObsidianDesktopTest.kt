package dev.hermeskotlin.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.util.Locale
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeFalse

/**
 * Luna's own desktop windows: the buttons in a window's corner, the quick entry and About. Nothing of them is cut off or
 * covered, whatever the screen, the language's direction or the text size.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianDesktopTest {
    private val schemes = listOf(MoonlightNight, MoonlightDawn)

    /** [content] as a desktop window has it, one pixel to the dp. */
    @Composable
    private fun Desktop(scheme: ColorScheme = MoonlightNight, fontScale: Float = 1f, content: @Composable () -> Unit) {
        hermesTheme(AccentPalette.Moonlight)(scheme) {
            CompositionLocalProvider(
                LocalDesktopLayout provides true,
                LocalLunaMotion provides false,
                LocalDensity provides Density(1f, fontScale),
                content = content,
            )
        }
    }

    private fun english(test: () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            test()
        } finally {
            Locale.setDefault(previous)
        }
    }

    /** That the words are drawn whole: as wide as their own line needs, on one line. */
    private fun SemanticsNodeInteraction.assertOnOneLine(words: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.first()
        assertEquals(1, layout.lineCount, "\"$words\" wraps")
        val line = layout.getLineRight(0) - layout.getLineLeft(0)
        assertTrue(!layout.isLineEllipsized(0) && line <= layout.size.width + 1f, "\"$words\" is cut off: $line in ${layout.size.width}")
    }

    @Test
    fun theQuickEntryOpensInTheMiddleOfItsScreen() {
        assertEquals(QuickEntryPlace(580.dp, 375.dp, QUICK_ENTRY_WIDTH, QUICK_MATCHES), quickEntryPlace(Rectangle(0, 0, 1920, 1000)))
        // A second screen at the left of the first, a little lower.
        assertEquals(QuickEntryPlace((-1020).dp, 415.dp, QUICK_ENTRY_WIDTH, QUICK_MATCHES), quickEntryPlace(Rectangle(-1280, 40, 1280, 1000)))
    }

    @Test
    fun theQuickEntryNarrowsToASmallScreen() {
        assertEquals(QuickEntryPlace(16.dp, 300.dp, 448.dp, QUICK_MATCHES), quickEntryPlace(Rectangle(0, 0, 480, 800)))
        // As wide as it gets with a margin at both sides, to the dp.
        assertEquals(QUICK_ENTRY_WIDTH, quickEntryPlace(Rectangle(0, 0, 792, 800)).width)
        assertEquals(759.dp, quickEntryPlace(Rectangle(0, 0, 791, 800)).width)
    }

    @Test
    fun aLowScreenGetsAsManyChatsUnderTheLineAsItHasTheRoomFor() {
        for (height in 240..1200 step 20) {
            val place = quickEntryPlace(Rectangle(0, 0, 1280, height))
            val foot = place.y + QUICK_ENTRY_MIN_HEIGHT + 44.dp * place.rows
            assertTrue(foot <= height.dp, "${place.rows} chats end at $foot on a screen $height high")
        }
        assertEquals(2, quickEntryPlace(Rectangle(0, 0, 1024, 400)).rows)
    }

    @Test
    fun theQuickEntryKeepsEverythingInViewOnASmallScreen() = english {
        for (fontScale in listOf(1f, 1.3f)) runDesktopComposeUiTest(width = 360, height = 480) {
            setContent {
                Desktop(fontScale = fontScale) {
                    QuickEntryContent(TextFieldState("Plan a quiet Sunday"), QuickTarget.NewChat, onTargetChange = {}, onSend = { _, _ -> })
                }
            }
            waitForIdle()
            val field = onNodeWithContentDescription("Ask Hermes").getUnclippedBoundsInRoot()
            val send = onNodeWithContentDescription("Send").getUnclippedBoundsInRoot()
            assertTrue(field.right - field.left >= 180.dp && field.right <= send.left && send.right <= 344.dp, "@ ${fontScale}x: $field beside $send")
            for (words in listOf("New chat", "This chat", "Enter", "to send", "Tab", "to switch", "Esc", "to close")) {
                val node = onNodeWithText(words)
                val bounds = node.getUnclippedBoundsInRoot()
                assertTrue(bounds.left >= 16.dp && bounds.right <= 344.dp, "@ ${fontScale}x: \"$words\" at $bounds")
                node.assertOnOneLine(words)
            }
        }
    }

    @Test
    fun whatIsBehindTheQuickEntryDoesNotShowThrough() = english {
        for (scheme in schemes) {
            val seen = listOf(Color.Black, Color.White).map { behind ->
                var panel = Color.Unspecified
                runDesktopComposeUiTest(width = 660, height = QUICK_ENTRY_MIN_HEIGHT.value.toInt()) {
                    setContent {
                        Desktop(scheme) {
                            Box(Modifier.fillMaxSize().background(behind).testTag("window")) {
                                QuickEntryContent(TextFieldState(), QuickTarget.NewChat, onTargetChange = {}, onSend = { _, _ -> })
                            }
                        }
                    }
                    waitForIdle()
                    val pixels = onNodeWithTag("window").captureToImage().toPixelMap()
                    // The window is no bigger than the panel, so a shadow round it would end at the window's corners.
                    assertEquals(behind, pixels[0, 0], "$scheme: something is drawn outside the panel's corner")
                    panel = pixels[330, 6]
                }
                panel
            }
            assertEquals(seen[0], seen[1], "$scheme: the desktop shows through")
        }
    }

    @Test
    fun theWindowsButtonsStandAtTheRightInEitherDirection() = english {
        for (direction in LayoutDirection.entries) runDesktopComposeUiTest(width = 500, height = 60) {
            setContent {
                Desktop {
                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        WindowButtons(filled = false, onMinimize = {}, onFill = {}, onClose = {})
                    }
                }
            }
            waitForIdle()
            val across = listOf("Minimize", "Maximize", "Close the window").map { onNodeWithContentDescription(it).getUnclippedBoundsInRoot() }
            assertEquals(492.dp, across.last().right, "$direction: Close isn't in the corner")
            assertTrue(across[0].right <= across[1].left && across[1].right <= across[2].left, "$direction: $across")
        }
    }

    @Test
    fun aWindowsButtonsDoWhatTheySay() = english {
        val done = mutableListOf<String>()
        var filled by mutableStateOf(false)
        runDesktopComposeUiTest(width = 500, height = 60) {
            setContent {
                Desktop {
                    WindowButtons(filled, onMinimize = { done += "put away" }, onFill = { done += "fill"; filled = !filled }, onClose = { done += "close" })
                }
            }
            onNodeWithContentDescription("Minimize").performClick()
            onNodeWithContentDescription("Maximize").performClick()
            waitForIdle()
            // Filling the screen, the same button takes it back.
            onNodeWithContentDescription("Restore").performClick()
            onNodeWithContentDescription("Close the window").performClick()
            waitForIdle()
            assertEquals(listOf("put away", "fill", "fill", "close"), done)
        }
    }

    @Test
    fun aWindowOfOneSizeHasOnlyClose() = english {
        runDesktopComposeUiTest(width = 500, height = 60) {
            setContent { Desktop { WindowButtons(filled = false, onMinimize = null, onFill = null, onClose = {}) } }
            waitForIdle()
            onAllNodesWithContentDescription("Minimize").assertCountEquals(0)
            onAllNodesWithContentDescription("Maximize").assertCountEquals(0)
            onNodeWithContentDescription("Close the window").assertIsDisplayed()
        }
    }

    @Test
    fun aWindowBehindAnotherHasQuieterButtons() {
        fun brightest(focused: Boolean): Float {
            var found = 0f
            runDesktopComposeUiTest(width = 300, height = 60) {
                setContent {
                    Desktop {
                        val window = LocalWindowInfo.current
                        val info = remember(window) {
                            object : WindowInfo by window {
                                override val isWindowFocused get() = focused
                            }
                        }
                        CompositionLocalProvider(LocalWindowInfo provides info) {
                            Box(Modifier.fillMaxSize().background(Color.Black).testTag("window")) {
                                WindowButtons(filled = false, onMinimize = {}, onFill = {}, onClose = {})
                            }
                        }
                    }
                }
                waitForIdle()
                val pixels = onNodeWithTag("window").captureToImage().toPixelMap()
                for (x in 0 until pixels.width) for (y in 0 until pixels.height) found = maxOf(found, pixels[x, y].luminance())
            }
            return found
        }
        val behind = brightest(focused = false)
        assertTrue(behind > 0f, "No buttons were drawn")
        assertTrue(behind < brightest(focused = true), "The buttons don't tell the window in use from one behind it")
    }

    @Test
    fun aboutKeepsCloseInReachAtALargeTextSize() = english {
        // About's size less the system's title bar, and what a window manager may make of it.
        for ((width, height) in listOf(640 to 370, 380 to 390)) {
            var closed = 0
            runDesktopComposeUiTest(width = width, height = height) {
                setContent { Desktop(MoonlightDawn, fontScale = 2f) { LunaAboutContent("1.4.0", onClose = { closed++ }) } }
                waitForIdle()
                val close = onNodeWithText("Close").getUnclippedBoundsInRoot()
                assertTrue(close.bottom - close.top >= 36.dp && close.bottom <= height.dp && close.right <= width.dp, "Close is cut off at ${width}x$height: $close")
                // What doesn't fit scrolls above it, so none of it is lost.
                onNodeWithText("Talk to Hermes", substring = true).performScrollTo().assertIsDisplayed()
                onNodeWithText("Free and open source", substring = true).performScrollTo().assertIsDisplayed()
                onNodeWithText("Close").performClick()
                waitForIdle()
                assertEquals(1, closed)
            }
        }
    }

    @Test
    fun aWindowKeepsTheThemesGroundAsItChanges() {
        assumeFalse("Needs a display", GraphicsEnvironment.isHeadless())
        var frame: JFrame? = null
        SwingUtilities.invokeAndWait { frame = JFrame() }
        val window = frame!!
        try {
            var ground by mutableStateOf(Color.Black)
            runDesktopComposeUiTest(width = 100, height = 100) {
                setContent { KeepWindowGround(window, ground) }
                runOnIdle { assertEquals(0xFF000000.toInt(), window.contentPane.background.rgb) }
                runOnIdle { ground = Color(0xFFF7F2EA) }
                runOnIdle { assertEquals(0xFFF7F2EA.toInt(), window.contentPane.background.rgb) }
            }
        } finally {
            SwingUtilities.invokeAndWait { window.dispose() }
        }
    }
}
