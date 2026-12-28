package dev.hermeskotlin.ui.livenotes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import dev.hermeskotlin.core.livenotes.LiveNotesCard
import dev.hermeskotlin.core.livenotes.LiveNotesCardType
import dev.hermeskotlin.core.livenotes.LiveNotesDoc
import dev.hermeskotlin.core.livenotes.LiveNotesState
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.HermesLook
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.ProvideAppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Live notes on a phone, on its side and on a cover screen: one lit key at the foot to start with, the set-up folded to a
 * line once it listens, and room for the notes themselves. All invented.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianLiveNotesScreenTest {

    @Test
    fun aNewSessionHasItsOneActionUnderTheOpenSetUp() = runSkikoComposeUiTest(size = Size(360f, 740f), density = Density(1f)) {
        setContent { Page(LiveNotesState()) }
        val start = control("Start listening")
        val about = words("About this session")
        val every = words("New cards every")
        assertTrue(about.bottom <= every.top && every.bottom <= start.top, "$about, $every, then $start")
        assertTrue(start.height >= 48f && start.bottom <= 740f, "Start is cut: $start")
        assertEquals(24f, about.left, 0.5f, "The form stands on the page's margin")
        // Nothing is folded yet, so there is no heading over the fields either.
        onAllNodesWithText("Session setup", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun whileItListensTheSetUpIsOneLineThatATapOpens() = runSkikoComposeUiTest(size = Size(360f, 740f), density = Density(1f)) {
        var stopped = 0
        setContent { Page(LISTENING, onStop = { stopped++ }) }
        assertTrue(words("Biology 101").height > 0f, "The page is named after the session")
        val stop = control("Stop")
        val card = words(NEWEST)
        assertTrue(stop.height >= 44f && stop.bottom <= 740f, "Stop is cut: $stop")
        assertTrue(card.height >= 14f && card.top >= words("Insights").bottom && card.bottom <= stop.top, "the newest insight at $card can't be read")

        scrollTo("Session setup")
        assertTrue(words(FOLDED).height > 0f)
        onAllNodesWithText("About this session", useUnmergedTree = true).assertCountEquals(0)

        onNodeWithText("Session setup").performClick()
        waitForIdle()
        scrollTo("About this session")
        onAllNodesWithText(FOLDED, useUnmergedTree = true).assertCountEquals(0)

        scrollTo("Session setup")
        onNodeWithText("Session setup").performClick()
        waitForIdle()
        onAllNodesWithText("About this session", useUnmergedTree = true).assertCountEquals(0)
        onNode(hasText("Stop") and hasClickAction()).performClick()
        runOnIdle { assertEquals(1, stopped) }
    }

    @Test
    fun atRestTheSummaryIsReadFirstAndTheTranscriptUnfoldsUnderTheNotes() = runSkikoComposeUiTest(size = Size(360f, 740f), density = Density(1f)) {
        var cleared = 0
        setContent { Page(STOPPED, onClear = { cleared++ }) }
        val summary = words("Summary")
        val points = words("Key points")
        assertTrue(summary.bottom <= points.top, "$summary, then $points")
        val resume = onNodeWithContentDescription("Resume listening").fetchSemanticsNode().boundsInRoot
        assertTrue(resume.right <= control("Copy notes").left, "Resume at $resume stands before what the notes are for")

        scrollTo("Transcript")
        onAllNodesWithText(SAID, useUnmergedTree = true).assertCountEquals(0)
        onNodeWithText("Transcript").performClick()
        waitForIdle()
        scrollTo(SAID)
        assertTrue(words(SAID).height > 0f)

        scrollTo("Clear notes")
        onNodeWithText("Clear notes").performClick()
        runOnIdle { assertEquals(1, cleared) }
    }

    @Test
    fun onACoverScreenTheNotesScrollBetweenTheTitleAndStop() = runSkikoComposeUiTest(size = Size(340f, 350f), density = Density(1f)) {
        setContent { Page(LISTENING) }
        val title = words("Biology 101")
        val stop = control("Stop")
        assertTrue(stop.height >= 44f && stop.bottom <= 350f, "Stop is cut: $stop")
        scrollTo(NEWEST)
        val card = words(NEWEST)
        assertTrue(card.height >= 14f && card.top >= title.bottom && card.bottom <= stop.top, "the newest insight at $card can't be read between $title and $stop")
    }

    @Test
    fun onAPhoneOnItsSideTheRecorderStandsBesideTheNotes() = runSkikoComposeUiTest(size = Size(760f, 340f), density = Density(1f)) {
        setContent { Page(LISTENING) }
        val stop = control("Stop")
        val outline = words("Outline")
        assertTrue(stop.height >= 44f && stop.bottom <= 340f && outline.right < stop.left, "$stop isn't beside $outline")
        scrollTo(NEWEST)
        val card = words(NEWEST)
        assertTrue(card.height >= 14f && card.right <= stop.left && card.bottom <= 340f, "the newest insight at $card can't be read")
    }

    private fun SkikoComposeUiTest.words(text: String): Rect = onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun SkikoComposeUiTest.control(name: String): Rect = onNode(hasText(name) and hasClickAction()).fetchSemanticsNode().boundsInRoot

    private fun SkikoComposeUiTest.scrollTo(text: String) {
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        waitForIdle()
    }

    @Composable
    private fun Page(state: LiveNotesState, onStop: () -> Unit = {}, onClear: () -> Unit = {}) {
        ProvideAppLanguage("en") {
            hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) {
                CompositionLocalProvider(LocalLunaMotion provides false, LocalAccentPalette provides AccentPalette.Moonlight) {
                    var tab by remember { mutableStateOf(LiveNotesTab.Insights) }
                    Column(Modifier.fillMaxSize()) {
                        LiveNotesView(
                            state = state, now = 125_000, context = rememberTextFieldState("Biology 101"), cardSeconds = 15, problem = null,
                            tab = tab, onTab = { tab = it }, onBack = {}, onStart = {}, onStop = onStop, onCardSeconds = {},
                            onExport = {}, onCopy = {}, onNewChat = null, onClear = onClear,
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val FOLDED = "Biology 101, 15 s"
        const val NEWEST = "Why do leaves look green?"
        const val SAID = "Plants take their light from the red and the blue."
        val DOC = LiveNotesDoc(
            sentences = listOf(SAID),
            cards = listOf(
                LiveNotesCard(LiveNotesCardType.Definition, "Photosynthesis turns light into chemical energy.", 1),
                LiveNotesCard(LiveNotesCardType.ExamPoint, "Where photosynthesis happens: the chloroplast.", 2),
                LiveNotesCard(LiveNotesCardType.Concept, "Water and carbon dioxide go in; sugar and oxygen come out.", 3),
                LiveNotesCard(LiveNotesCardType.Question, NEWEST, 4),
            ),
            context = "Biology 101",
        )
        val LISTENING = LiveNotesState(listening = true, since = 0, begunAt = 0, level = 0.3f, doc = DOC)
        val STOPPED = LiveNotesState(listenedMs = 125_000, begunAt = 0, doc = DOC.copy(outline = "- Photosynthesis\n  - in the chloroplast"))
    }
}
