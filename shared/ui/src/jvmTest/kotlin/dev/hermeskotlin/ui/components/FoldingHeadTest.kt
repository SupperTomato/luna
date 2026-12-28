package dev.hermeskotlin.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.FoldsItsHead
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.components.rememberHeadFold
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.hermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A page's large title goes into its bar as the page scrolls, and is back once the page is at its top. */
@OptIn(ExperimentalTestApi::class)
class FoldingHeadTest {

    /** A page of [rows], each 60 dp high, in a phone's window; its title [inside] what scrolls, or over it. */
    @Composable
    private fun Page(rows: Int, back: Boolean = true, subtitle: String? = null, inside: Boolean = false) {
        hermesTheme(AccentPalette.Moonlight)(MoonlightNight) {
            CompositionLocalProvider(LocalLunaMotion provides false, LocalDesktopLayout provides false, LocalDensity provides Density(1f)) {
                val fold = rememberHeadFold(Unit, moves = false)
                Box(Modifier.fillMaxSize().nestedScroll(fold)) {
                    FoldsItsHead(fold) {
                        val head = @Composable { LunaPageHead("Settings", onBack = if (back) ({}) else null, modifier = Modifier.testTag("head"), subtitle = subtitle) }
                        Column(Modifier.fillMaxSize()) {
                            if (!inside) head()
                            Column(Modifier.weight(1f).fillMaxWidth().testTag("list").verticalScrollWithBar()) {
                                if (inside) head()
                                repeat(rows) { Box(Modifier.fillMaxWidth().height(60.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun ComposeUiTest.head(): Dp = onNodeWithTag("head").getUnclippedBoundsInRoot().let { it.bottom - it.top }

    /** A finger goes [by] pixels, down the page when it is less than nothing, slowly enough not to fling it. */
    private fun ComposeUiTest.drag(by: Float) {
        onNodeWithTag("list").performTouchInput { swipe(Offset(centerX, centerY), Offset(centerX, centerY + by), durationMillis = 1500) }
        waitForIdle()
    }

    @Test
    fun theTitleFoldsIntoTheBarAndIsBackAtTheTop() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { Page(rows = 40, subtitle = "What it is about") }
        waitForIdle()
        val open = head()
        assertTrue(open > 110.dp, "open: $open")
        drag(-200f)
        assertEquals(60.dp, head())
        // Still down the page: it stays folded as the page comes back a little.
        drag(40f)
        assertEquals(60.dp, head())
        drag(230f)
        assertEquals(open, head())
        // Whichever is shown, a screen reader has the title once.
        onNodeWithText("Settings").assertExists()
    }

    @Test
    fun letGoHalfwayItGoesOnToTheNearerEnd() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { Page(rows = 40, subtitle = "What it is about") }
        waitForIdle()
        val open = head()
        // The finger's first pixels only tell a drag from a tap.
        drag(-(18f + 12f))
        assertEquals(open, head())
        drag(-(18f + (open - 60.dp).value * 0.8f))
        assertEquals(60.dp, head())
    }

    @Test
    fun aPlaceOnTheBarFoldsWithoutBack() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { Page(rows = 40, back = false) }
        waitForIdle()
        val open = head()
        drag(-200f)
        assertTrue(head() < open, "$open, then ${head()}")
        drag(400f)
        assertEquals(open, head())
    }

    @Test
    fun aPageThatFitsKeepsItsHead() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { Page(rows = 3) }
        waitForIdle()
        val open = head()
        drag(-200f)
        assertEquals(open, head())
    }

    @Test
    fun aHeadThatScrollsWithThePageStaysWhole() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { Page(rows = 40, inside = true) }
        waitForIdle()
        val open = head()
        drag(-60f)
        assertEquals(open, head())
    }
}
