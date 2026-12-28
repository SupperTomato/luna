package dev.hermeskotlin.ui.journey

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.journey.JourneyGraph
import dev.hermeskotlin.core.journey.JourneyNode
import dev.hermeskotlin.core.journey.JourneyNodeDetail
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.components.LocalLunaSky
import dev.hermeskotlin.designsystem.components.LunaSky
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock

/** The journey on a phone: a ledger with the Moon of the night one reads, an entry and the way back from it, and a list that couldn't be read. */
@OptIn(ExperimentalTestApi::class)
class JourneySheetTest {
    private val now = Clock.System.now().epochSeconds

    /** Forty skills, one for each of the last forty days. */
    private val nodes = List(40) { JourneyNode("skill-$it", "Skill $it", timestamp = now - it * 86_400L) }

    @Test
    fun theWayBackFromAnEntryLeadsToWhereTheLedgerWas() = runDesktopComposeUiTest(width = 360, height = 740) {
        show(JourneyState(JourneyGraph(nodes)))
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Skill 39"))
        onNodeWithText("Skill 39").performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("All of skill-39").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Back to the journey").performClick()
        onNodeWithText("Skill 39").assertIsDisplayed()
    }

    @Test
    fun theMoonIsTheOneOfTheNightBeingRead() = runDesktopComposeUiTest(width = 360, height = 740) {
        show(JourneyState(JourneyGraph(nodes)))
        onNodeWithText(moonLine(nodes.first()), substring = true).assertIsDisplayed()
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Skill 39"))
        onNodeWithText(moonLine(nodes.last()), substring = true).assertIsDisplayed()
    }

    @Test
    fun aMoonThatKeepsStillClaimsNoNight() = runDesktopComposeUiTest(width = 360, height = 740) {
        show(JourneyState(JourneyGraph(nodes)), sky = LunaSky(realMoon = false))
        onNodeWithText("Skill 0").assertIsDisplayed()
        onNodeWithText("The Moon on", substring = true).assertDoesNotExist()
    }

    @Test
    fun aJourneyThatCouldNotBeReadCanBeAskedForAgain() = runDesktopComposeUiTest(width = 360, height = 740) {
        var asked = 0
        show(JourneyState(error = "The gateway gave no answer.")) { asked++ }
        onNodeWithText("Couldn’t load the journey.").assertIsDisplayed()
        onNodeWithText("The gateway gave no answer.").assertIsDisplayed()
        onNodeWithText("Try again").performClick()
        assertEquals(1, asked)
    }

    private fun ComposeUiTest.show(state: JourneyState, sky: LunaSky = LunaSky(), onRetry: () -> Unit = {}) = setContent {
        CompositionLocalProvider(LocalDesktopLayout provides false, LocalLunaSky provides sky) {
            HermesTheme(ColorScheme.Dark) {
                JourneySheetView(
                    visible = true,
                    state = state,
                    detail = { JourneyNodeDetail(ok = true, kind = "skill", label = it.label, content = "All of ${it.id}") },
                    onDismiss = {},
                    onRetry = onRetry,
                )
            }
        }
    }

    /** The line that says which night's Moon it is, as far as the day: a year follows only where it isn't this one. */
    private fun moonLine(node: JourneyNode): String {
        val at = localMoment(requireNotNull(node.timestamp) * 1000)
        val words = TimeWords.current
        return "The Moon on " + fill(words.monthDay, words.monthsShort[at.month - 1], at.day)
    }
}
