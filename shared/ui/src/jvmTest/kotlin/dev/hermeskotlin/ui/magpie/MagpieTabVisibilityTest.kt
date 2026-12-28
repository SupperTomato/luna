package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.magpie.MagpieApi
import dev.hermeskotlin.core.plugins.PluginsApi
import dev.hermeskotlin.designsystem.HermesTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How one gets from the list of tabs to a tab and back, on a phone and in a wide window, without a word to the gateway. */
@OptIn(ExperimentalTestApi::class)
class MagpieTabVisibilityTest {
    private var left = 0

    @Test
    fun aTabOpensFromTheListAndBackReturnsToIt() = withPage { model ->
        onNodeWithText("Privacy").performScrollTo().performClick()
        onNodeWithText("Tab Privacy").assertIsDisplayed()
        assertEquals(MagpieTab.Privacy, model.state.value.tab)

        onNodeWithContentDescription("Back").performClick()
        // The list is where it was left: the row one came from is still in sight, low on the page as it stands.
        onNodeWithText("Tab Privacy").assertDoesNotExist()
        assertInSight("Privacy")
        assertEquals(0, left)

        onNodeWithContentDescription("Back").performClick()
        runOnIdle { assertEquals(1, left) }
    }

    @Test
    fun theTabThatIsAlreadyTheOpenOneOpensToo() = withPage { model ->
        assertEquals(MagpieTab.Overview, model.state.value.tab)
        onNodeWithText("Tab Overview").assertDoesNotExist()
        onNodeWithText("Overview").performClick()
        onNodeWithText("Tab Overview").assertIsDisplayed()
    }

    @Test
    fun aLinkInATabOpensAnotherAndBackGoesTheWayOneCame() = withPage { model ->
        onNodeWithText("Overview").performClick()
        runOnIdle { model.select(MagpieTab.Quotas) }
        onNodeWithText("Tab Quotas").assertIsDisplayed()

        onNodeWithContentDescription("Back").performClick()
        onNodeWithText("Tab Overview").assertIsDisplayed()
        runOnIdle { assertEquals(MagpieTab.Overview, model.state.value.tab) }

        onNodeWithContentDescription("Back").performClick()
        onNodeWithText("Tab Overview").assertDoesNotExist()
        assertEquals(0, left)
    }

    @Test
    fun aWideWindowHasTheListBesideTheOpenTab() = withPage(width = 1000.dp) { model ->
        onNodeWithText("Tab Overview").assertIsDisplayed()
        // Open, a tab's name also stands over it: the one in the list is the one that can be selected.
        onNode(hasText("Requests") and isSelectable()).performScrollTo().performClick().assertIsSelected()
        onNodeWithText("Tab Requests").assertIsDisplayed()

        runOnIdle { model.select(MagpieTab.Live) }
        onNodeWithText("Tab Live").assertIsDisplayed()
        // The list is never left, so Back leaves the page.
        onNodeWithContentDescription("Back").performClick()
        runOnIdle { assertEquals(1, left) }
    }

    private fun ComposeUiTest.assertInSight(label: String) {
        val row = onNodeWithText(label).assertIsDisplayed().getUnclippedBoundsInRoot()
        val page = onNodeWithTag("page").getUnclippedBoundsInRoot()
        assertTrue(row.top >= page.top && row.bottom <= page.bottom, "$label ($row) should be wholly inside the page ($page)")
    }

    private fun withPage(width: Dp = 360.dp, test: ComposeUiTest.(MagpieViewModel) -> Unit) {
        val client = HttpClient(MockEngine { error("Navigation must not make a gateway request") })
        try {
            val model = MagpieViewModel(MagpieApi(client, PluginsApi(client)))
            runComposeUiTest {
                setContent {
                    HermesTheme(ColorScheme.Dark) {
                        Box(Modifier.size(width, 800.dp).testTag("page")) {
                            MagpieView(
                                state = model.state.collectAsState().value,
                                onBack = { left++ },
                                onSelect = model::select,
                                onRefresh = {},
                                now = { MagpieNow("Nothing under way") },
                                content = { Text("Tab ${it.name}") },
                            )
                        }
                    }
                }
                test(model)
            }
        } finally {
            client.close()
        }
    }
}
