package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.handsfree5.Handsfree5Settings
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.magpie.*
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class Hangup5SettingsTest {
    @Test
    fun offByDefaultAndTheSwitchTurnsItOn() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        setContent {
            HermesTheme(ColorScheme.Light) {
                Hangup5SettingsRow(settings) { settings = it(settings) }
            }
        }
        assertFalse(settings.handsfree5.goodbyeEnds)
        onNodeWithText("Hermes can end the voice chat").assertIsOff().performClick()
        assertTrue(settings.handsfree5.goodbyeEnds)
        onNodeWithText("Hermes can end the voice chat").assertIsOn()
        onNodeWithText("Not for live calls", substring = true).assertExists()
    }

    @Test
    fun snapshots() {
        for (dark in listOf(false, true)) {
            val mode = if (dark) "night" else "dawn"
            for ((name, on) in listOf("off" to false, "on" to true)) {
                magpieSnapshot("handsfree5-goodbye-$name-$mode", widthDp = 360, heightDp = 260, dark = dark) { Page(on) }
            }
            magpieSnapshot("handsfree5-goodbye-$mode-cover", 340, 350, dark) { Page(true) }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Page(on: Boolean) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            LunaGroup(null) {
                Hangup5SettingsRow(AppSettings(handsfree5 = Handsfree5Settings(goodbyeEnds = on))) {}
            }
        }
    }
}
