package dev.hermeskotlin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Inbox
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What every page shares: one gutter for its arrow, its content and what stands in while it loads; a title that is never
 * cut off; and an empty page whose action is in view on the shortest screen.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianScaffoldTest {

    /** [content] in Luna's theme, one pixel to the dp. */
    @Composable
    private fun Luna(
        desktop: Boolean = false,
        direction: LayoutDirection = LayoutDirection.Ltr,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        hermesTheme(AccentPalette.Moonlight)(MoonlightNight) {
            CompositionLocalProvider(
                LocalLunaMotion provides false,
                LocalDesktopLayout provides desktop,
                LocalLayoutDirection provides direction,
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

    @Test
    fun theArrowStandsOnTheMarginOfTheWordsAndPanesReachPastIt() = english {
        for (desktop in listOf(false, true)) for (direction in LayoutDirection.entries) runDesktopComposeUiTest(width = 360, height = 640) {
            setContent {
                Luna(desktop, direction) {
                    ScreenScaffold(title = "Downloads", onBack = {}, modifier = Modifier.testTag("page")) { Box(Modifier.fillMaxWidth().height(40.dp).testTag("pane")) }
                }
            }
            waitForIdle()
            val pane = onNodeWithTag("pane").getUnclippedBoundsInRoot()
            assertEquals(PageCardSide to 360.dp - PageCardSide, pane.left to pane.right)
            // The arrow as drawn: the first ink from the side the page reads from, on the page's black.
            val page = onNodeWithTag("page").captureToImage().toPixelMap()
            val rows = 0 until pane.top.value.toInt()
            val ink = (0 until 180).first { x -> rows.any { y -> page[if (direction == LayoutDirection.Ltr) x else 359 - x, y].red > 0.2f } }
            assertTrue(ink.dp in PageGutter - 2.dp..PageGutter + 2.dp, "desktop=$desktop $direction: the arrow begins at $ink")
        }
    }

    @Test
    fun aTitleWithoutBackStartsAtTheGutter() = english {
        runDesktopComposeUiTest(width = 360, height = 640) {
            setContent { Luna { ScreenScaffold(title = "Downloads") {} } }
            waitForIdle()
            assertEquals(PageGutter, onNodeWithText("Downloads").getUnclippedBoundsInRoot().left)
        }
    }

    @Test
    fun aPageStillLoadingStandsWhereItWillBe() = english {
        for (skeleton in listOf<@Composable () -> Unit>({ ListSkeleton() }, { ReportSkeleton() })) runDesktopComposeUiTest(width = 360, height = 760) {
            setContent { Luna { Box(Modifier.background(Color.Black).testTag("page")) { skeleton() } } }
            waitForIdle()
            onNodeWithContentDescription("Loading").assertIsDisplayed()
            // Its first line, where the page's first words will be.
            val page = onNodeWithTag("page").captureToImage().toPixelMap()
            val ink = (0 until 180).first { x -> (0 until 60).any { y -> page[x, y].red > 0.03f } }
            assertTrue(ink.dp in PageGutter - 1.dp..PageGutter + 1.dp, "It begins at $ink")
        }
    }

    @Test
    fun aLongTitleWrapsRatherThanBeingCutOff() = english {
        val title = "Saved files and downloads"
        runDesktopComposeUiTest(width = 320, height = 640) {
            setContent { Luna(fontScale = 1.3f) { ScreenScaffold(title = title, onBack = {}) {} } }
            waitForIdle()
            val layouts = mutableListOf<TextLayoutResult>()
            onNodeWithText(title).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.first()
            assertTrue((0 until layout.lineCount).none(layout::isLineEllipsized), "The title is cut off after ${layout.lineCount} lines")
        }
    }

    @Test
    fun whatScrollsUnderTheBarFadesOutThere() = english {
        runDesktopComposeUiTest(width = 360, height = 640) {
            setContent {
                Luna {
                    ScreenScaffold(title = "Settings", onBack = {}, modifier = Modifier.testTag("page")) {
                        Box(Modifier.fillMaxWidth().height(2000.dp).background(Color.Red))
                        Box(Modifier.size(8.dp).testTag("end"))
                    }
                }
            }
            waitForIdle()
            // How much of the red there is down the middle, on the page's black.
            fun red() = onNodeWithTag("page").captureToImage().toPixelMap().let { page -> List(page.height) { page[180, it].red - page[180, it].green } }
            val start = red().indexOfFirst { it > 0.9f }
            assertTrue(start in 1..200, "At rest the page begins at once, and whole: $start")
            onNodeWithTag("end").performScrollTo()
            waitForIdle()
            val scrolled = red()
            assertTrue(scrolled[start] < 0.05f, "Nothing is left of it at the bar: ${scrolled[start]}")
            val whole = scrolled.indexOfFirst { it > 0.95f }
            assertTrue(whole - start in 16..40, "It is all there ${whole - start} below the bar")
            assertEquals(scrolled.subList(start, whole).sorted(), scrolled.subList(start, whole))
        }
    }

    @Test
    fun anEmptyPageWithNothingToAddLeavesNoGapUnderItsTitle() = english {
        runDesktopComposeUiTest(width = 360, height = 640) {
            setContent { Luna { EmptyState(Glyphs.Inbox, "Nothing here yet", "") } }
            waitForIdle()
            onNodeWithText("Nothing here yet").assertIsDisplayed()
            onAllNodes(hasText("")).assertCountEquals(0)
        }
    }

    @Test
    fun anEmptyPagesActionShowsOnAShortScreen() = english {
        // What the cover screen leaves under a page's bar.
        for (moon in listOf(false, true)) runDesktopComposeUiTest(width = 340, height = 260) {
            setContent {
                Luna {
                    EmptyState(Glyphs.CloudOff, "Couldn’t load this", "Check the connection, then try again.", moon = moon) { Button("Try again", onClick = {}) }
                }
            }
            waitForIdle()
            val action = onNodeWithText("Try again").getUnclippedBoundsInRoot()
            assertTrue(action.top >= 0.dp && action.bottom <= 260.dp, "moon=$moon: $action")
        }
    }

    @Test
    fun whyAConnectionFailedLinesUpWithItsState() = english {
        runDesktopComposeUiTest(width = 360, height = 200) {
            setContent { Luna { ConnectionLine(ConnectionState.Failed("The gateway closed the connection."), detailed = true) } }
            waitForIdle()
            val state = onNodeWithText("Connection refused").getUnclippedBoundsInRoot()
            val reason = onNodeWithText("The gateway closed the connection.").getUnclippedBoundsInRoot()
            assertEquals(state.left, reason.left)
        }
    }
}
