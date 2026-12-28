package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The list of every Magpie tab: any of them in one tap, each saying what it holds. */
@OptIn(ExperimentalTestApi::class)
class ObsidianInsightsViewsTest {
    private var state by mutableStateOf(MagpieUiState())
    private var retried = 0

    @Test
    fun theListOpensItsLastTab() = withPage(360.dp) {
        onNodeWithText("Every model Magpie offers").performScrollTo().performClick()
        waitForIdle()
        assertEquals(MagpieTab.Catalogue, state.tab)
        // The list is gone; the tab's name and what it holds head its own page.
        onNodeWithText("Catalogue").assertIsDisplayed()
        onNodeWithText("Overview").assertDoesNotExist()
    }

    @Test
    fun everyTabFitsANarrowPhone() = withPage(320.dp) {
        val phone = onNodeWithTag("phone").getUnclippedBoundsInRoot()
        for (hint in listOf("Requests in flight now, queues and loops", "Which models answered, how fast and at what price", "What Magpie masked before anything left your machines")) {
            val row = onNodeWithText(hint).performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(row.left >= phone.left && row.right <= phone.right, "“$hint” ($row) should be inside the phone ($phone)")
        }
    }

    @Test
    fun numbersThatCouldNotBeReadAgainStayWithAWayToRetry() = withPage(
        360.dp,
        startsOpen = true,
        content = {
            MagpieLoaded(MagpieLoad(value = "42 requests", error = "The gateway didn't answer.", retry = { retried++ })) { MagpieEmpty(it) }
        },
    ) {
        onNodeWithText("42 requests").assertIsDisplayed()
        onNodeWithText("The gateway didn't answer.").assertIsDisplayed()
        onNodeWithText("Try again").performClick()
        runOnIdle { assertEquals(1, retried) }
    }

    private fun withPage(width: Dp, startsOpen: Boolean = false, content: @Composable (MagpieTab) -> Unit = {}, test: ComposeUiTest.() -> Unit) {
        runComposeUiTest {
            setContent {
                HermesTheme(ColorScheme.Dark) {
                    Box(Modifier.size(width, 640.dp).testTag("phone")) {
                        MagpieView(
                            state = state,
                            onBack = {},
                            onSelect = { state = state.copy(tab = it) },
                            onRefresh = {},
                            startsOpen = startsOpen,
                            now = { MagpieNow("Nothing under way") },
                            content = content,
                        )
                    }
                }
            }
            test()
        }
    }
}
