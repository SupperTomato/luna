package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.components.Button
import kotlin.test.Test

/** The scene in which Luna learns a phrase or a voice: its moons, and what a screen reader hears of it. */
@OptIn(ExperimentalTestApi::class)
class WakeTeachSheetTest {

    @Test
    fun theMoonsSayHowOftenItWasHeardAndNothingIsReadIntoTheMicrophone() = runComposeUiTest {
        var heard by mutableStateOf(0)
        var lesson by mutableStateOf(WakeLesson.Rest)
        val state = "Say “Hey Hermes” now"
        setContent {
            HermesTheme(ColorScheme.Dark) {
                WakeTeachSheet(
                    name = "Teach it how you say it",
                    about = "Say it three times, each when asked.",
                    say = "Hey Hermes",
                    phrase = true,
                    heard = heard,
                    times = 3,
                    lesson = lesson,
                    state = state,
                    onDismiss = {},
                ) { Button("Listen", onClick = {}) }
            }
        }
        onNodeWithText("Hey Hermes").assertExists()
        onNodeWithContentDescription("0 of 3 heard").assertExists()
        onNodeWithText(state).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))

        // Read out while the microphone is open, the line would be what it hears.
        runOnIdle { lesson = WakeLesson.Listening }
        onNodeWithText(state).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))

        runOnIdle {
            heard = 1
            lesson = WakeLesson.Rest
        }
        onNodeWithContentDescription("1 of 3 heard").assertExists()
    }
}
