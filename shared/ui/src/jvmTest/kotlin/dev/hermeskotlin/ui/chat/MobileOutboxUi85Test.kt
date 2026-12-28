package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.OutboxEntry
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MobileOutboxUi85Test {
    private val entries = listOf(
        OutboxEntry("a", "gateway", text = "First prompt", createdAtMillis = 1),
        OutboxEntry("b", "gateway", text = "Second prompt", createdAtMillis = 2),
    )

    @Test fun editOneInLightMode() = choose(ColorScheme.Light, "Second prompt", listOf(entries.last()))
    @Test fun editAllInDarkMode() = choose(ColorScheme.Dark, "Edit all", entries)

    private fun choose(scheme: ColorScheme, choice: String, expected: List<OutboxEntry>) = runComposeUiTest {
        val edits = mutableListOf<List<OutboxEntry>>()
        setContent {
            HermesTheme(scheme) {
                CompositionLocalProvider(LocalDesktopLayout provides false, LocalDensity provides Density(1f, 1.3f)) {
                    Box(Modifier.size(360.dp, 480.dp)) {
                        OutboxControls(entries) { edits += it }
                    }
                }
            }
        }
        onNodeWithText("Edit").assertIsDisplayed().performClick()
        runOnIdle { assertTrue(edits.isEmpty(), "Opening the queue must not take anything out") }
        onNodeWithText(choice).assertIsDisplayed().performClick()
        runOnIdle { assertEquals(listOf(expected), edits) }
    }

    @Test
    fun aSecondTapAsTheSheetGoesTakesNothingMoreOut() = runComposeUiTest {
        val edits = mutableListOf<List<OutboxEntry>>()
        setContent { HermesTheme(ColorScheme.Light) { OutboxControls(entries) { edits += it } } }
        onNodeWithText("Edit").performClick()
        val all = onNodeWithText("Edit all").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        runOnIdle {
            all()
            all()
        }
        runOnIdle { assertEquals(listOf(entries), edits) }
    }

    @Test
    fun aSinglePromptStillComesBackInOneTap() = runComposeUiTest {
        val edits = mutableListOf<List<OutboxEntry>>()
        val single = entries.take(1)
        setContent { HermesTheme(ColorScheme.Light) { OutboxControls(single) { edits += it } } }
        onNodeWithText("Edit").performClick()
        runOnIdle { assertEquals(listOf(single), edits) }
    }
}
