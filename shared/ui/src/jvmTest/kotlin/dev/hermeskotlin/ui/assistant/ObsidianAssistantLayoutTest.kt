package dev.hermeskotlin.ui.assistant

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.components.LocalGlow
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.applyAppLanguage
import dev.hermeskotlin.ui.voice.DictationState
import kotlinx.serialization.json.JsonObject
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The assistant's panel where there's little room for it: over a keyboard, on the cover screen and at 320dp, the field
 * and its key are whole and nothing is a button without a name. All invented.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianAssistantLayoutTest {

    private val beforeLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() {
        applyAppLanguage(null)
        Locale.setDefault(beforeLocale)
    }

    private class Actions(words: String = "") : AssistantActions {
        override val composer = TextFieldState(words)
        var included: Boolean? = null

        override fun send() = Unit
        override fun stop() = Unit
        override fun answer(request: InputRequest, result: JsonObject) = Unit
        override fun toggleDictation() = Unit
        override fun setIncludeScreen(include: Boolean) {
            included = include
        }
        override fun startCircling() = Unit
        override fun dropCircled() = Unit
    }

    private val calendar = ScreenCapture(app = "Calendar", items = listOf("Thursday", "Dentist 09:30").map { ScreenItem(it) })
    private val ready = AssistantCardState(AssistantPhase.Ready, connected = true)
    private val listening = ready.copy(dictation = DictationState(recording = true, level = 0.3f))

    /** A phone; what a keyboard leaves of one; the cover screen; and what a keyboard leaves of that. */
    private val windows = listOf(360 to 880, 360 to 360, 340 to 350, 320 to 280, 340 to 150)

    @Composable
    private fun Panel(state: AssistantCardState, actions: AssistantActions = Actions(), onClose: () -> Unit = {}) {
        ProvideAppLanguage("en") {
            HermesTheme(ColorScheme.Dark) {
                // The moon held still, so there's nothing to wait for.
                CompositionLocalProvider(LocalLunaMotion provides false) {
                    AssistantBackdrop(onClose = onClose) {
                        AssistantCard(
                            state = state,
                            actions = actions,
                            microphoneAllowed = true,
                            onOpenLuna = {},
                            onSignIn = {},
                            onAllowMicrophone = {},
                            onOpenScreenSettings = {},
                            onClose = onClose,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun beforeTheFirstQuestionTheFieldAndItsKeyAreWholeInEveryWindow() {
        for ((width, height) in windows) {
            runSkikoComposeUiTest(size = Size(width.toFloat(), height.toFloat()), density = Density(1f)) {
                setContent { Panel(ready) }
                val field = onNode(hasSetTextAction()).getBoundsInRoot()
                val key = onNodeWithContentDescription("Dictate").getBoundsInRoot()
                assertEquals(56f, (key.bottom - key.top).value, 0.5f, "The key is cut in ${width}x$height")
                assertTrue((field.bottom - field.top).value >= 48f, "The field is no whole target in ${width}x$height: $field")
                assertTrue(field.right <= key.left + 1.dp && key.right <= width.dp && key.bottom <= height.dp, "$field beside $key in ${width}x$height")
            }
        }
    }

    @Test
    fun withWordsTheLitKeySendsAndTheMicrophoneStandsBesideItInEveryWindow() {
        for ((width, height) in windows) {
            runSkikoComposeUiTest(size = Size(width.toFloat(), height.toFloat()), density = Density(1f)) {
                setContent { Panel(ready, Actions("Is the dentist far from here?")) }
                val field = onNode(hasSetTextAction()).getBoundsInRoot()
                val dictate = onNodeWithContentDescription("Dictate").getBoundsInRoot()
                val send = onNodeWithContentDescription("Send").getBoundsInRoot()
                assertEquals(56f, (send.bottom - send.top).value, 0.5f, "Send is cut in ${width}x$height")
                assertEquals(48f, (dictate.right - dictate.left).value, 0.5f)
                assertTrue(field.right <= dictate.left + 1.dp && dictate.right <= send.left + 1.dp, "$field, $dictate, $send in ${width}x$height")
                assertTrue(send.right <= width.dp && send.bottom <= height.dp, "$send runs out of ${width}x$height")
            }
        }
    }

    @Test
    fun theFieldKeepsItsKeyAsWordsComeAndGo() = runSkikoComposeUiTest(size = Size(360f, 880f), density = Density(1f)) {
        val actions = Actions()
        setContent { Panel(ready, actions) }
        onNodeWithContentDescription("Send").assertDoesNotExist()
        runOnIdle { actions.composer.setTextAndPlaceCursorAtEnd("What's next?") }
        onNodeWithContentDescription("Send").assertExists()
        runOnIdle { actions.composer.setTextAndPlaceCursorAtEnd("") }
        onNodeWithContentDescription("Send").assertDoesNotExist()
        onNodeWithContentDescription("Dictate").assertExists()
    }

    @Test
    fun theHeaderKeepsItsQuestionAndWholeButtonsAt320dp() = runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
        setContent { Panel(ready) }
        val question = onNodeWithText("What do you need?").getBoundsInRoot()
        val open = onNodeWithContentDescription("Open in Luna").getBoundsInRoot()
        val close = onNodeWithContentDescription("Close").getBoundsInRoot()
        for (button in listOf(open, close)) assertEquals(48f, (button.right - button.left).value, 0.5f)
        assertTrue(question.right <= open.left && open.right <= close.left + 1.dp, "$question, $open, $close")
        assertEquals(24f, question.left.value, 0.5f, "The question stands on the margin")
        assertTrue(close.right <= 320.dp, "Close runs out of the panel: $close")
    }

    @Test
    fun whileItListensTheKeyStandsUnderTheWordsWhereThereIsRoomForTheRim() {
        for ((width, height) in windows) {
            runSkikoComposeUiTest(size = Size(width.toFloat(), height.toFloat()), density = Density(1f)) {
                setContent { Panel(listening, Actions("Do I have time for a run before the dentist?")) }
                val field = onNode(hasSetTextAction()).getBoundsInRoot()
                val key = onNodeWithContentDescription("Finish dictating").getBoundsInRoot()
                assertTrue(key.top >= 0.dp && key.bottom <= height.dp, "$key is cut in ${width}x$height")
                if (assistantShowsRim(assistantCardFit(height.dp).maxHeight)) {
                    assertEquals(60f, (key.bottom - key.top).value, 0.5f, "The key under the rim is cut in ${width}x$height")
                    assertEquals(width / 2f, (key.left.value + key.right.value) / 2, 1f, "The key stands in the middle in ${width}x$height")
                    assertTrue(field.bottom < key.top, "$field over $key in ${width}x$height")
                } else {
                    assertTrue(field.right <= key.left + 1.dp, "$field beside $key in ${width}x$height")
                }
            }
        }
    }

    @Test
    fun anAnswerHasItsKeysUnderItAndOnlyOneWayIntoLuna() = runSkikoComposeUiTest(size = Size(360f, 880f), density = Density(1f)) {
        val chat = ChatState(
            messages = listOf(
                ChatMessage.User("u1", "When is the dentist?"),
                ChatMessage.Assistant("a1", text = "At 09:30, on Thursday."),
            ),
        )
        setContent { Panel(ready.copy(chat = chat)) }
        val question = onNodeWithText("When is the dentist?").getBoundsInRoot()
        val copy = onNodeWithText("Copy").getBoundsInRoot()
        assertTrue(question.bottom < copy.top, "$copy under $question")
        onNodeWithText("Open in Luna").assertExists()
        onNodeWithContentDescription("Open in Luna").assertDoesNotExist()
        onNodeWithContentDescription("Close").assertExists()
    }

    @Test
    fun aTapAboveTheCardClosesItAndOneOnTheCardDoesNot() = runSkikoComposeUiTest(size = Size(360f, 880f), density = Density(1f)) {
        var closed = 0
        setContent { Panel(ready, onClose = { closed++ }) }
        onNodeWithText("What do you need?").performTouchInput { click() }
        runOnIdle { assertEquals(0, closed) }
        onRoot().performTouchInput { click(Offset(180f, 40f)) }
        runOnIdle { assertEquals(1, closed) }
    }

    @Test
    fun nothingIsAButtonWithoutAName() = runSkikoComposeUiTest(size = Size(360f, 880f), density = Density(1f)) {
        setContent { Panel(ready.copy(screen = calendar)) }
        val buttons = onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { SemanticsActions.SetText !in it.config }
        assertTrue(buttons.isNotEmpty())
        for (button in buttons) {
            assertTrue(
                SemanticsProperties.ContentDescription in button.config || SemanticsProperties.Text in button.config,
                "A nameless button at ${button.boundsInRoot}",
            )
        }
    }

    @Test
    fun theOfferedScreenIsOneCheckbox() = runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
        val actions = Actions()
        setContent { Panel(ready.copy(screen = calendar), actions) }
        // The whole line is the one choice: the moon at its end only shows it.
        val line = onNode(isToggleable())
        val bounds = line.getBoundsInRoot()
        assertTrue(bounds.right - bounds.left >= 280.dp && bounds.bottom - bounds.top >= 48.dp, "The line takes the tap: $bounds")
        line.assertIsOff().performClick()
        runOnIdle { assertEquals(true, actions.included) }
    }

    @Test
    fun theThreePromptsStandOverTheScreenTheyAskAbout() = runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
        val actions = Actions()
        setContent { Panel(ready.copy(screen = calendar), actions) }
        val screen = onNode(isToggleable()).getBoundsInRoot()
        for (prompt in listOf("Summarize", "Explain this", "Help me reply")) {
            assertTrue(onNodeWithText(prompt).getBoundsInRoot().bottom <= screen.top + 1.dp, "$prompt stands over the screen")
        }
        onNodeWithText("Explain this").performClick()
        runOnIdle {
            assertEquals(true, actions.included, "The screen goes with the prompt")
            assertTrue("in plain words" in actions.composer.text)
        }
    }

    @Test
    fun theLightRoundTheScreenHoldsStillWhereMotionIsOff() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalGlow provides true, LocalLunaMotion provides false, LocalDensity provides Density(1f)) {
                    Box(Modifier.size(200.dp).testTag("edge")) {
                        Canvas(Modifier.matchParentSize()) { drawRect(Color.Black) }
                        AssistantEdge(EdgeMood.Working, level = 0f, modifier = Modifier.matchParentSize())
                    }
                }
            }
        }
        // Past the entrance, which is over in 460ms.
        mainClock.advanceTimeBy(600, ignoreFrameDuration = true)
        val before = onNodeWithTag("edge").captureToImage().toPixelMap()
        mainClock.advanceTimeBy(500, ignoreFrameDuration = true)
        val after = onNodeWithTag("edge").captureToImage().toPixelMap()
        val rows = 0 until before.height
        assertTrue(rows.any { before[1, it].red + before[1, it].green + before[1, it].blue > 0.1f }, "The light still shows")
        assertEquals(rows.map { before[1, it] }, rows.map { after[1, it] }, "The light moved with motion off")
    }
}
