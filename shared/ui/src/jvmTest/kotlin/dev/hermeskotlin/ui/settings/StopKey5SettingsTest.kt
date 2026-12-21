package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.handsfree5.Handsfree5Settings
import dev.hermeskotlin.core.handsfree5.StopKey5Status
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.EInk4Settings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.magpie.*
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class StopKey5SettingsTest {
    @AfterTest
    fun serviceGone() = StopKey5Status.running(false)

    @Test
    fun offByDefaultAndTheSwitchTurnsItOn() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        var opened = 0
        StopKey5Status.running(false)
        setContent {
            HermesTheme(ColorScheme.Light) {
                StopKey5Group(settings, { settings = it(settings) }, openAccessibility = { opened++ })
            }
        }
        assertFalse(settings.handsfree5.stopKey)
        onNodeWithText("Open Accessibility").assertDoesNotExist()
        onNodeWithText("Volume down twice stops Hermes").assertIsOff().performClick()
        assertTrue(settings.handsfree5.stopKey)
        onNodeWithText("Volume down twice stops Hermes").assertIsOn()
        // Android still has to have the service turned on: the page says so and opens Accessibility.
        onNodeWithText("Turn on Luna stop key in Android’s Accessibility settings.").assertExists()
        onNodeWithText("Open Accessibility").performClick()
        assertEquals(1, opened)
        StopKey5Status.running(true)
        waitForIdle()
        onNodeWithText("The stop key is on. It looks at volume down only while a session runs.").assertExists()
        onNodeWithText("Open Accessibility").assertDoesNotExist()
    }

    @Test
    fun withEInkPagingItSaysHowTheKeysShare() = runComposeUiTest {
        setContent {
            HermesTheme(ColorScheme.Light) {
                StopKey5Group(PAGING, {}, openAccessibility = null)
            }
        }
        onNodeWithText("E Ink page turns", substring = true).assertExists()
        // No phone (previews, desktop): no setup rows.
        onNodeWithText("Open Accessibility").assertDoesNotExist()
    }

    @Test
    fun theScreenControlPageCarriesIt() = runComposeUiTest {
        setContent {
            HermesTheme(ColorScheme.Light) {
                PhoneControl4SettingsView(AppSettings(), {}, phone = null, session = null, now = 0L, onBack = {})
            }
        }
        onNodeWithText("Volume down twice stops Hermes").performScrollTo().assertIsOff()
    }

    @Test
    fun snapshots() {
        for (dark in listOf(false, true)) {
            val mode = if (dark) "night" else "dawn"
            StopKey5Status.running(false)
            magpieSnapshot("handsfree5-stopkey-setup-$mode", widthDp = 360, heightDp = 520, dark = dark) { Page(ON) }
            StopKey5Status.running(true)
            magpieSnapshot("handsfree5-stopkey-ready-$mode", widthDp = 360, heightDp = 560, dark = dark) { Page(PAGING) }
            magpieSnapshot("handsfree5-stopkey-$mode-cover", 340, 350, dark) { Page(ON) }
        }
        StopKey5Status.running(false)
    }

    @androidx.compose.runtime.Composable
    private fun Page(settings: AppSettings) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            StopKey5Group(settings, {}, openAccessibility = {})
        }
    }

    private companion object {
        val ON = AppSettings(handsfree5 = Handsfree5Settings(stopKey = true))
        val PAGING = ON.copy(eInk4 = EInk4Settings(enabled = true, volumePaging = true))
    }
}
