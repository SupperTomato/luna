package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.PureBlack
import dev.hermeskotlin.designsystem.hermesTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The shared controls in use, on true black: what a press shows, how big their targets are, and what they tell a screen reader. */
@OptIn(ExperimentalTestApi::class)
class ObsidianControlStatesTest {

    private fun ComposeUiTest.show(desktop: Boolean = false, rtl: Boolean = false, fontScale: Float = 1f, content: @Composable () -> Unit) {
        setContent {
            CompositionLocalProvider(
                LocalDesktopLayout provides desktop,
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(1f, fontScale),
            ) {
                hermesTheme(AccentPalette.Moonlight)(PureBlack) { content() }
            }
        }
        waitForIdle()
    }

    /** The colour of the button in [PAGE], 8dp in from its start and well clear of its words. */
    private fun ComposeUiTest.face(): Color = onNodeWithTag(PAGE).captureToImage().toPixelMap()[PAGE_EDGE + 8, PAGE_EDGE + 22]

    @Composable
    private fun PageWithAButton() {
        Box(Modifier.testTag(PAGE).background(Color.Black).padding(PAGE_EDGE.dp)) {
            Button("Save", onClick = {}, variant = ButtonVariant.Secondary)
        }
    }

    @Test
    fun aPressShowsOnAPhonesKeyAndGoesOnceItIsLetGo() = runComposeUiTest {
        show { PageWithAButton() }
        val atRest = face()
        onNodeWithText("Save").performTouchInput { down(center) }
        mainClock.advanceTimeBy(400)
        val pressed = face()
        assertTrue(pressed.red > atRest.red + 0.05f, "pressed is $pressed, at rest $atRest")
        onNodeWithText("Save").performTouchInput { up() }
        mainClock.advanceTimeBy(1_000)
        assertTrue(abs(face().red - atRest.red) < 0.01f, "let go it is ${face()}, at rest $atRest")
    }

    @Test
    fun aPressThatTurnsTheButtonOffDoesNotStayPressedIn() = runComposeUiTest {
        val on = mutableStateOf(true)
        show {
            Box(Modifier.testTag(PAGE).background(Color.Black).padding(PAGE_EDGE.dp)) {
                Button("Save", onClick = {}, variant = ButtonVariant.Secondary, enabled = on.value)
            }
        }
        // How it looks off, never having been touched.
        runOnIdle { on.value = false }
        val off = face()
        runOnIdle { on.value = true }
        waitForIdle()
        onNodeWithText("Save").performTouchInput { down(center) }
        mainClock.advanceTimeBy(400)
        runOnIdle { on.value = false }
        mainClock.advanceTimeBy(1_000)
        assertTrue(abs(face().red - off.red) < 0.01f, "off under the finger it is ${face()}, otherwise $off")
    }

    @Test
    fun buttonsKeepTheirHeightsUnderAFingerAndUnderAMouse() {
        for (desktop in listOf(false, true)) runComposeUiTest {
            show(desktop) { Column { for (size in ButtonSize.entries) Button(size.name, onClick = {}, size = size) } }
            for (size in ButtonSize.entries) onNodeWithText(size.name).assertHeightIsEqualTo(if (desktop) size.desktopHeight else size.height)
        }
    }

    @Test
    fun eachControlSaysItsWordsOnce() = runComposeUiTest {
        show {
            Column {
                Button("Save", onClick = {})
                Chip("Unread", selected = true, onClick = {}, count = 2)
                SegmentedControl(listOf("Hold", "Tap"), selected = "Tap", onSelect = {}, optionLabel = { it })
                StatusDot(Status.Neutral, "Not connected")
                SectionLabel("Today")
            }
        }
        for (words in listOf("Save", "Unread", "Hold", "Tap", "Not connected", "Today")) {
            onAllNodesWithText(words, useUnmergedTree = true).assertCountEquals(1)
        }
        onNodeWithText("Unread").assertIsSelected()
        onNodeWithText("Tap").assertIsSelected()
    }

    @Test
    fun theKeysInsideAFieldAreAFingersSizeAndDoNotMakeItTaller() = runComposeUiTest {
        val state = TextFieldState("orbit")
        show { Box(Modifier.width(320.dp)) { TextField(state, Modifier.testTag(FIELD), password = true, clearable = true) } }
        onNodeWithTag(FIELD).assertHeightIsEqualTo(52.dp)
        for (key in listOf("Clear", "Show password")) {
            onNodeWithContentDescription(key).assertWidthIsAtLeast(40.dp).assertHeightIsAtLeast(40.dp)
        }
    }

    @Test
    fun theClearKeyGoesWithTheTextAndIsNotOfferedOnAFieldThatIsOff() = runComposeUiTest {
        val state = TextFieldState("orbit")
        val on = mutableStateOf(false)
        show { Box(Modifier.width(320.dp)) { TextField(state, clearable = true, enabled = on.value) } }
        onNodeWithContentDescription("Clear").assertDoesNotExist()
        runOnIdle { on.value = true }
        onNodeWithContentDescription("Clear").performClick()
        runOnIdle { assertEquals("", state.text.toString()) }
        onNodeWithContentDescription("Clear").assertDoesNotExist()
    }

    @Test
    fun aFieldSaysWhatIsWrongWithItToAScreenReaderToo() = runComposeUiTest {
        val state = TextFieldState("ten")
        val problem = mutableStateOf<String?>("That isn’t a number")
        show { Box(Modifier.width(320.dp)) { TextField(state, label = "Amount", error = problem.value) } }
        onNode(hasSetTextAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "That isn’t a number"))
        onNodeWithText("That isn’t a number").assertExists()
        runOnIdle { problem.value = null }
        onNode(hasSetTextAction()).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
    }

    @Test
    fun arrowKeysPickTheOptionTheyPointAtWhenTheRowRunsRightToLeft() = runComposeUiTest {
        val picked = mutableStateOf("Two")
        show(desktop = true, rtl = true) {
            SegmentedControl(listOf("One", "Two", "Three"), picked.value, onSelect = { picked.value = it }, optionLabel = { it })
        }
        // One is at the right end, Three at the left.
        val two = onNodeWithText("Two")
        two.performSemanticsAction(SemanticsActions.RequestFocus)
        two.performKeyInput { pressKey(Key.DirectionLeft) }
        runOnIdle { assertEquals("Three", picked.value) }
        two.performKeyInput { pressKey(Key.DirectionRight) }
        runOnIdle { assertEquals("Two", picked.value) }
    }

    @Test
    fun aLongHeadingTakesASecondLineInsteadOfLosingItsEnd() = runComposeUiTest {
        val heading = "Approvals that wait for you"
        show(fontScale = 2f) { Box(Modifier.width(240.dp)) { SectionLabel(heading) } }
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(heading).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(2, layout.lineCount)
        assertFalse(layout.isLineEllipsized(1), "the heading lost its end")
    }

    @Test
    fun twoAnswersStayTheSameSizeWhenOneOfThemWraps() = runComposeUiTest {
        show(fontScale = 1.5f) {
            Box(Modifier.width(280.dp)) {
                DecisionButtons("Deny", onSafe = {}, confirm = "Allow for the rest of this chat", onConfirm = {})
            }
        }
        val safe = onNodeWithText("Deny").fetchSemanticsNode().size
        val confirm = onNodeWithText("Allow for the rest of this chat").fetchSemanticsNode().size
        assertEquals(safe.height, confirm.height, "the answers are $safe and $confirm")
        assertEquals(safe.width, confirm.width, "the answers are $safe and $confirm")
        assertTrue(safe.height > 48, "the longer answer should have wrapped")
    }

    private companion object {
        const val PAGE = "page"
        const val FIELD = "field"
        const val PAGE_EDGE = 20
    }
}
