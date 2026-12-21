package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Settings › Voice › Voice chat › Hold requests through short gaps (B3-1): off until turned on. */
@OptIn(ExperimentalTestApi::class)
class WatchTalk5RowsTest {
    @Test
    fun holdingIsOffUntilTurnedOn() = runComposeUiTest {
        assertFalse(AppSettings().watchHoldTurns)
        var settings by mutableStateOf(AppSettings())
        setContent { HermesTheme(ColorScheme.Light) { LunaStack { LunaGroup("Talk on the watch") { WatchTalk5HoldRow(settings) { settings = it(settings) } } } } }
        onNodeWithText("Hold requests through short gaps").assertIsOff().performClick()
        assertTrue(settings.watchHoldTurns)
    }
}
