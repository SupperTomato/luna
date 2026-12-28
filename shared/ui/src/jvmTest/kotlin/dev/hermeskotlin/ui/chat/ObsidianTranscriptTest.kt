package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.composeunstyled.Text
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.TranscriptEvent
import dev.hermeskotlin.core.chat.TurnUsage
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The transcript's quiet rows in the narrowest window the app supports: each that opens something is a full touch
 * target, and what it says wraps rather than being cut off.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianTranscriptTest {
    private val tools = listOf(
        ToolActivity("list", "terminal", detail = "List the archives", output = "12 archives", completed = true, durationSeconds = 3.0),
        ToolActivity("check", "terminal", detail = "Check the archives", output = "Timed out", failed = true, durationSeconds = 8.0),
    )
    private val toolsTitle = "Ran 2 commands, 1 tool call failed"

    @Test
    fun aDisclosureTakesOneLineOfTheReplyAndAFullTarget() = runComposeUiTest {
        var toggles = 0
        phone {
            Text("Above")
            Disclosure(icon = {}, label = "Reasoning", expanded = false, onToggle = { toggles++ })
            Text("Below")
        }
        val target = onNodeWithText("Reasoning").getUnclippedBoundsInRoot()
        val line = onNodeWithText("Below").getUnclippedBoundsInRoot().top - onNodeWithText("Above").getUnclippedBoundsInRoot().bottom
        assertTrue(target.height >= 48.dp, "The target is only $target")
        assertTrue(line < 32.dp, "The line pushes the reply's text $line apart")

        // The part of the target drawn over the line above takes taps too.
        onNodeWithText("Reasoning").performTouchInput { click(Offset(centerX, 2f)) }
        runOnIdle { assertEquals(1, toggles) }
    }

    @Test
    fun aRunOfToolsSaysThatOneFailedWithoutGrowing() = runComposeUiTest {
        phone { Tools(tools, "reply") }
        assertFalse(onNodeWithText(toolsTitle, useUnmergedTree = true).textLayout().hasVisualOverflow, "The failure is cut off")
        val row = onNodeWithText(toolsTitle).getUnclippedBoundsInRoot().height
        assertTrue(row in 48.dp..49.dp, "Two lines should fit the row's own height, not make it $row")
    }

    @Test
    fun everyStepOfAnOpenedRunIsAFullTarget() = runComposeUiTest {
        phone { Tools(tools, "reply") }
        onNodeWithText(toolsTitle).performClick()
        for (step in listOf("Ran List the archives", "Ran Check the archives")) {
            val row = onNodeWithText(step).getUnclippedBoundsInRoot()
            assertTrue(row.height >= 48.dp, "$step is only $row")
            assertTrue(row.left >= 16.dp && row.right <= 304.dp, "$step leaves the transcript: $row")
        }
    }

    @Test
    fun aFailedTurnSaysAllOfWhyItFailed() = runComposeUiTest {
        val why = "The provider refused the request because the account is out of credit. Add some, or pick another model, and send it again."
        phone(fontScale = 1.3f) { TranscriptEventRow(TranscriptEvent.FailedTurn(why)) }
        assertFalse(onNodeWithText(why).textLayout().hasVisualOverflow)
    }

    @Test
    fun aReplysFactsWrapBetweenThem() = runComposeUiTest {
        val reply = ChatMessage.Assistant(
            "reply", text = "Done.", tools = tools, usage = TurnUsage(input = 1_200, output = 421, reasoning = 0, calls = 1),
            seconds = 14.5, generationSeconds = 10.0, firstTokenSeconds = 1.2,
        )
        phone { ReplyFacts(reply) }
        // How fast it wrote is among those a tap adds.
        val speed = "42.1\u00A0tok"
        onNodeWithText(speed, substring = true).assertDoesNotExist()
        onNodeWithText("Took\u00A014.5s", substring = true).performClick()
        val layout = onNodeWithText(speed, substring = true, useUnmergedTree = true).textLayout()
        assertFalse(layout.hasVisualOverflow)
        val words = layout.layoutInput.text.text
        val lines = (0 until layout.lineCount).map { words.substring(layout.getLineStart(it), layout.getLineEnd(it)).trim() }
        assertTrue(lines.size > 1, "All of it on one line says nothing about where it wraps: $lines")
        assertTrue(lines.dropLast(1).all { it.endsWith(",") }, "A part is split: $lines")
    }

    @Test
    fun aLongDateStaysInsideTheTranscriptAtLargeText() = runComposeUiTest {
        val date = "Wednesday, 30 September 2026"
        phone(fontScale = 2f) { DaySeparator5View(date) }
        onNode(isHeading()).assertExists()
        val label = onNodeWithText(date, useUnmergedTree = true)
        val bounds = label.getUnclippedBoundsInRoot()
        assertTrue(bounds.left >= 16.dp && bounds.right <= 304.dp, "The date leaves the transcript: $bounds")
        assertFalse(label.textLayout().hasVisualOverflow)
    }

    /** Lays [content] out as a phone's transcript, 320dp wide with its 16dp gutters. */
    private fun ComposeUiTest.phone(fontScale: Float = 1f, content: @Composable () -> Unit) = setContent {
        HermesTheme(ColorScheme.Dark) {
            CompositionLocalProvider(
                LocalDesktopLayout provides false,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) {
                Column(Modifier.width(320.dp).padding(horizontal = 16.dp)) { content() }
            }
        }
    }

    private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }
}
