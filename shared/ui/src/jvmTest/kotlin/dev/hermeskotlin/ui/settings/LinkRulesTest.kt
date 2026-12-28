package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Markdown3LinkRule
import dev.hermeskotlin.core.settings.Markdown3Settings
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** The user's own link rules: the fields for one more come with the key, each saying what's wrong with what is in it. */
@OptIn(ExperimentalTestApi::class)
class LinkRulesTest {
    // Without the row for Obsidian's vault, which has a field of its own.
    private val start = AppSettings(markdown3 = Markdown3Settings(obsidianLinks = false))

    @Test
    fun aRuleIsKeptOnceBothItsFieldsAreRight() = runComposeUiTest {
        var settings by mutableStateOf(start)
        setContent {
            HermesTheme(ColorScheme.Light) {
                Column(Modifier.verticalScroll(rememberScrollState())) { Markdown3LinkRows(settings) { settings = it(settings) } }
            }
        }
        onNodeWithText("Pattern").assertDoesNotExist()
        onNodeWithText("Add rule").performScrollTo().performClick()
        onNodeWithText("Pattern").assertExists()
        onNodeWithText("Add rule").assertIsNotEnabled()

        val pattern = onAllNodes(hasSetTextAction())[0]
        val address = onAllNodes(hasSetTextAction())[1]
        pattern.performTextReplacement("(")
        address.performTextReplacement("https://tracker.example/\$0")
        onNodeWithText("This pattern isn’t a valid regular expression", substring = true).assertExists()
        onNodeWithText("Add rule").assertIsNotEnabled()

        pattern.performTextReplacement("ENG-[0-9]+")
        address.performTextReplacement("http://tracker.example/\$0")
        onNodeWithText("The address must start with https://").assertExists()
        onNodeWithText("Add rule").assertIsNotEnabled()

        address.performTextReplacement("https://tracker.example/\$0")
        onNodeWithText("Add rule").assertIsEnabled().performScrollTo().performClick()
        runOnIdle { assertEquals(listOf(Markdown3LinkRule("ENG-[0-9]+", "https://tracker.example/\$0")), settings.markdown3.autoLinkRules) }
        // The fields are gone again, and the rule stands in their place.
        onNodeWithText("Pattern").assertDoesNotExist()
        onNodeWithText("ENG-[0-9]+").assertExists()

        onNodeWithContentDescription("Remove rule").performScrollTo().performClick()
        runOnIdle { assertEquals(emptyList(), settings.markdown3.autoLinkRules) }
    }

    @Test
    fun cancellingKeepsNothing() = runComposeUiTest {
        var settings by mutableStateOf(start)
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Column(Modifier.verticalScroll(rememberScrollState())) { Markdown3LinkRows(settings) { settings = it(settings) } }
            }
        }
        onNodeWithText("Add rule").performScrollTo().performClick()
        onAllNodes(hasSetTextAction())[0].performTextReplacement("ENG-[0-9]+")
        onNodeWithText("Cancel").performScrollTo().performClick()
        onNodeWithText("Pattern").assertDoesNotExist()
        runOnIdle { assertEquals(start, settings) }
    }
}
