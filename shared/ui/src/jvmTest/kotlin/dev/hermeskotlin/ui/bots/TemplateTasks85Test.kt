package dev.hermeskotlin.ui.bots

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.bots.BotDraft
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TemplateTasks85Test {
    @Test
    fun catalogPreviewsAndFillsTheDraftOnlyUntilMakeBot() = runDesktopComposeUiTest(width = 360, height = 800) {
        val made = mutableListOf<BotDraft>()
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalDesktopLayout provides false) {
                    BotEditor(bot = null, taken = emptySet(), busy = null, loadDetails = { null }, onBack = {},
                        onCreate = { made += it }, onSave = { _, _, _, _ -> })
                }
            }
        }
        onAllNodes(hasSetTextAction())[0].performTextInput("scribe")
        onNodeWithText("Persona catalog").performScrollTo().assertIsDisplayed().performTouchInput { click() }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Historian").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Historian").performClick()
        onNodeWithText("Use this persona").assertIsDisplayed().performClick()
        waitForIdle()
        assertTrue(made.isEmpty())
        onNodeWithText("Make bot").assertIsDisplayed().performTouchInput { click() }
        waitForIdle()
        assertEquals("scribe", made.single().profile)
        assertTrue(made.single().soul.isNotBlank())
        assertTrue(made.single().description.isNotBlank())
    }

    @Test
    fun cancellingTemplateReplacementKeepsWhatWasTyped() = runDesktopComposeUiTest(width = 360, height = 800) {
        val made = mutableListOf<BotDraft>()
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalDesktopLayout provides false) {
                    BotEditor(bot = null, taken = emptySet(), busy = null, loadDetails = { null }, onBack = {},
                        onCreate = { made += it }, onSave = { _, _, _, _ -> })
                }
            }
        }
        // The name and what it is for stand open; the persona is folded away until it is wanted.
        onAllNodes(hasSetTextAction())[0].performTextInput("scribe")
        onAllNodes(hasSetTextAction())[1].performTextInput("My role")
        onNodeWithText("Persona (SOUL.md)").performScrollTo().performTouchInput { click() }
        onAllNodes(hasSetTextAction())[2].performTextInput("My draft")
        onNodeWithText("Persona catalog").performScrollTo().assertIsDisplayed().performTouchInput { click() }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Historian").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Historian").performClick()
        onNodeWithText("Use this persona").performClick()
        onNodeWithText("Replace this persona?").assertIsDisplayed()
        onAllNodesWithText("Cancel").onLast().performClick()
        waitForIdle()
        onNodeWithText("Make bot").assertIsDisplayed().performTouchInput { click() }
        waitForIdle()
        assertEquals("My draft", made.single().soul)
        assertEquals("My role", made.single().description)
    }
}
