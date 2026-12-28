package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.magpie.OverviewAccount
import dev.hermeskotlin.core.magpie.OverviewMagpie
import dev.hermeskotlin.core.magpie.OverviewReply
import dev.hermeskotlin.core.magpie.OverviewTraffic
import dev.hermeskotlin.core.magpie.OverviewUsage
import dev.hermeskotlin.core.magpie.OverviewWindow
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What one can do on the Overview: follow a trouble, put it away, and choose what the large figure counts. All invented. */
@OptIn(ExperimentalTestApi::class)
class MagpieOverviewTest {
    private var reply by mutableStateOf(reading(used = 97.0))
    private val opened = mutableListOf<MagpieTab>()

    @Test
    fun aTroubleOpensTheTabThatShowsIt() = withOverview {
        onNodeWithText("Acme: “Weekly” is at 97%").performClick()
        runOnIdle { assertEquals(listOf(MagpieTab.Quotas), opened) }
    }

    @Test
    fun aTroublePutAwayComesBackOnceItChanges() = withOverview {
        onNodeWithContentDescription("Dismiss until it changes").performClick()
        onNodeWithText("Acme: “Weekly” is at 97%").assertDoesNotExist()

        // The same reading again says nothing it hadn't said.
        runOnIdle { reply = reading(used = 97.0, fetchedAt = "2026-12-16T12:01:00Z") }
        onNodeWithText("Acme: “Weekly” is at 97%").assertDoesNotExist()

        runOnIdle { reply = reading(used = 99.0) }
        onNodeWithText("Acme: “Weekly” is at 99%").assertIsDisplayed()
        runOnIdle { assertTrue(opened.isEmpty(), "putting a trouble away shouldn't open anything: $opened") }
    }

    @Test
    fun theLargeFigureCountsWhatOneChooses() = withOverview {
        onNode(hasText("Requests today") and hasText("113")).performScrollTo().assertIsDisplayed()
        // The month's rows name the cost too: the choice is the one that can be selected.
        onNode(hasText("Cost") and isSelectable()).performScrollTo().performClick()
        onNode(hasText("Cost today") and hasText("$2.00")).performScrollTo().assertIsDisplayed()
        onNodeWithText("Requests today").assertDoesNotExist()
    }

    private fun reading(used: Double, fetchedAt: String = "2026-12-16T12:00:00Z") = OverviewReply(
        fetchedAt = fetchedAt,
        magpie = OverviewMagpie(online = true),
        accounts = listOf(OverviewAccount(id = "a", name = "Acme", hermes = true, windows = listOf(OverviewWindow(name = "Weekly", used = used)))),
        hermes = OverviewTraffic(series = List(14) { OverviewUsage(label = "Dec ${it + 3}", calls = 100L + it, tokens = 950L, cost = 2.0) }),
    )

    private fun withOverview(test: ComposeUiTest.() -> Unit) {
        runComposeUiTest {
            setContent {
                HermesTheme(ColorScheme.Dark) {
                    Box(Modifier.size(360.dp, 700.dp)) { MagpieOverviewView(reply, nowMs = NOW, onTab = { opened += it }) }
                }
            }
            test()
        }
    }

    private companion object {
        /** Noon on the last of the days, in UTC. */
        const val NOW = 1_797_422_400_000L
    }
}
