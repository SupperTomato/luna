package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the sheets of a room go by: each asking has one of its own, and work goes on while its sheet is put away. */
@OptIn(ExperimentalTestApi::class)
class RoomSheetsTest {
    private var visible by mutableStateOf(true)
    private var busy by mutableStateOf(true)

    /** As a desktop shows it, where Escape puts it away. */
    private fun ComposeUiTest.showWorkingSheet() = setContent {
        HermesTheme(ColorScheme.Dark) {
            CompositionLocalProvider(LocalDesktopLayout provides true) {
                WorkingSheet(visible, busy, onDismiss = { visible = false }) { BasicTextField(rememberTextFieldState()) }
            }
        }
    }

    private fun ComposeUiTest.pressEscape() {
        onNode(hasSetTextAction()).performTextInput("Painters")
        onNode(hasSetTextAction()).performKeyInput { pressKey(Key.Escape) }
    }

    @Test
    fun aSheetPutAwayAtWorkComesBackWithWhatCameOfIt() = runComposeUiTest {
        showWorkingSheet()
        pressEscape()
        onNode(hasSetTextAction()).assertDoesNotExist()
        runOnIdle {
            assertTrue(visible, "The work isn't given up with its sheet")
            busy = false
        }
        onNode(hasSetTextAction()).assertIsDisplayed()
        pressEscape()
        runOnIdle { assertFalse(visible, "With nothing under way it closes for good") }
    }

    @Test
    fun aSheetWhoseWorkIsDoneStaysAway() = runComposeUiTest {
        showWorkingSheet()
        pressEscape()
        runOnIdle {
            visible = false
            busy = false
        }
        onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun eachAskingHasASheetOfItsOwn() = runComposeUiTest {
        var what by mutableStateOf<String?>("painters")
        var started = 0
        setContent {
            Asked(what) { asked, open ->
                remember { started++ }
                BasicText("$asked ${if (open) "open" else "going"}")
            }
        }
        onNodeWithText("painters open").assertIsDisplayed()
        runOnIdle { what = null }
        onNodeWithText("painters going").assertIsDisplayed()
        runOnIdle { what = "painters" }
        onNodeWithText("painters open").assertIsDisplayed()
        runOnIdle { assertEquals(2, started, "The same asked for again starts from nothing") }
    }
}
