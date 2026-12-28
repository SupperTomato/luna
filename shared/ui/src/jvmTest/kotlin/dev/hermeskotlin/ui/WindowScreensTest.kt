package dev.hermeskotlin.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

/** A chat's own window: its page runs up to the top edge, and nothing of it lies under the window's buttons. */
@OptIn(ExperimentalTestApi::class)
class WindowScreensTest {
    /** Three buttons at the right, as Luna draws them on Linux, and a Mac's at the left. */
    private val atTheRight = TitleBar(0.dp, 116.dp, 45.dp, Modifier)
    private val atTheLeft = TitleBar(76.dp, 0.dp, 40.dp, Modifier)

    @Test
    fun aWideWindowSharesItsTopRowAndANarrowOneGivesItToTheButtons() {
        for ((width, shared) in listOf(900 to true, 640 to true, 639 to false, 380 to false)) runDesktopComposeUiTest(width = width, height = 300) {
            setContent {
                WindowScreens(atTheRight, zoom = 1f) { Box(Modifier.fillMaxWidth().clearOfWindowControls().height(40.dp).testTag("head")) }
            }
            waitForIdle()
            val head = onNodeWithTag("head").getUnclippedBoundsInRoot()
            assertEquals(if (shared) 0.dp else 45.dp, head.top, "@ $width")
            // Beside the buttons with a little air between, or the whole line under them.
            assertEquals(if (shared) (width - 124).dp else width.dp, head.right, "@ $width")
        }
    }

    @Test
    fun theRoomForTheButtonsIsOnTheirSideInEitherDirection() {
        for (direction in LayoutDirection.entries) for (bar in listOf(atTheLeft, atTheRight)) runDesktopComposeUiTest(width = 900, height = 300) {
            setContent {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    WindowScreens(bar, zoom = 1f) { Box(Modifier.fillMaxWidth().clearOfWindowControls().height(40.dp).testTag("head")) }
                }
            }
            waitForIdle()
            val head = onNodeWithTag("head").getUnclippedBoundsInRoot()
            assertEquals(if (bar === atTheLeft) 84.dp else 0.dp, head.left, "$direction")
            assertEquals(if (bar === atTheLeft) 900.dp else 776.dp, head.right, "$direction")
        }
    }

    @Test
    fun resizingAWindowLosesNothingInIt() = runDesktopComposeUiTest(width = 900, height = 600) {
        var size by mutableStateOf(IntSize(900, 600))
        var made = 0
        setContent {
            val window = LocalWindowInfo.current
            val info = remember(window) {
                object : WindowInfo by window {
                    override val containerSize get() = size
                }
            }
            CompositionLocalProvider(LocalWindowInfo provides info) {
                WindowScreens(atTheRight, zoom = 1f) {
                    remember { made++ }
                    Box(Modifier.fillMaxSize().testTag("page"))
                }
            }
        }
        for ((width, top) in listOf(900 to 0.dp, 500 to 45.dp, 900 to 0.dp)) {
            runOnIdle { size = IntSize(width, 600) }
            waitForIdle()
            assertEquals(top, onNodeWithTag("page").getUnclippedBoundsInRoot().top, "@ $width")
            runOnIdle { assertEquals(1, made, "The page was made anew @ $width") }
        }
    }

    @Test
    fun theZoomIsThePagesAloneAndTheTextKeepsItsScale() = runDesktopComposeUiTest(width = 900, height = 600) {
        var fontScale = 0f
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 1.3f)) {
                WindowScreens(atTheRight, zoom = 1.5f) {
                    fontScale = LocalDensity.current.fontScale
                    Box(Modifier.fillMaxWidth().clearOfWindowControls()) { Box(Modifier.size(100.dp).testTag("thing")) }
                }
            }
        }
        waitForIdle()
        assertEquals(150f, onNodeWithTag("thing").fetchSemanticsNode().boundsInRoot.width)
        runOnIdle { assertEquals(1.3f, fontScale) }
    }

    @Test
    fun underTheSystemsOwnBarThePageHasTheWholeWindow() = runDesktopComposeUiTest(width = 900, height = 600) {
        setContent {
            WindowScreens(titleBar = null, zoom = 1f) { Box(Modifier.fillMaxSize().clearOfWindowControls().testTag("page")) }
        }
        waitForIdle()
        val page = onNodeWithTag("page").getUnclippedBoundsInRoot()
        assertEquals(0.dp, page.top)
        assertEquals(900.dp, page.right)
    }
}
