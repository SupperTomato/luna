package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.DraftStart
import dev.hermeskotlin.core.entry3.Entry3ShareAction
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.EntryAutomation3Settings
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.entry3.Entry3WidgetAttach
import dev.hermeskotlin.ui.entry3.entry3QuickDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class EntryAutomation3SettingsTest {

    @Test
    fun aTriggerStartsOffAndShowsItsOwnRowsOnlyWhenOn() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        setContent {
            HermesTheme(ColorScheme.Light) {
                EntryAutomation3SettingsView(settings, { settings = it(settings) }, phone = null, onBack = {})
            }
        }
        val charging = onNodeWithText("Charging at night")
        charging.performScrollTo().assertIsOff()
        onNodeWithText("Night starts").assertDoesNotExist()
        charging.performClick()
        assertTrue(settings.entryAutomation3.chargingTrigger)
        onNodeWithText("Night starts").assertExists()
        charging.performScrollTo().performClick()
        assertFalse(settings.entryAutomation3.chargingTrigger)
    }

    @Test
    fun theChargingTriggerSaysItsHours() = runComposeUiTest {
        val own = EntryAutomation3Settings(chargingTrigger = true, chargingFrom = 22 * 60, chargingUntil = 6 * 60)
        var settings by mutableStateOf(AppSettings(entryAutomation3 = own))
        setContent {
            HermesTheme(ColorScheme.Light) {
                EntryAutomation3SettingsView(settings, { settings = it(settings) }, phone = null, onBack = {})
            }
        }
        onNode(hasText("Charging at night") and hasText("Plugging in from 22:00 to 06:00 sends your prompt.")).assertExists()
        // Hours that end where they start are the whole day.
        runOnIdle { settings = settings.copy(entryAutomation3 = own.copy(chargingUntil = 22 * 60)) }
        onNode(hasText("Charging at night") and hasText("Plugging in sends your prompt, at any hour.")).assertExists()
    }

    /** One picked earlier and no longer paired still keeps every other device from counting as the car. */
    @Test
    fun aCarNoLongerPairedCanBeTakenOut() = runComposeUiTest {
        val own = EntryAutomation3Settings(carTrigger = true, carDevices = listOf("00:00:5E:00:53:01"), carDeviceNames = listOf("Fixture car"))
        var settings by mutableStateOf(AppSettings(entryAutomation3 = own))
        setContent {
            HermesTheme(ColorScheme.Light) {
                EntryAutomation3SettingsView(settings, { settings = it(settings) }, phone = null, onBack = {})
            }
        }
        onNodeWithText("Your car").performScrollTo().performClick()
        onNode(hasText("Fixture car") and isToggleable()).assertIsOn().performClick()
        assertTrue(settings.entryAutomation3.carDevices.isEmpty())
        assertTrue(settings.entryAutomation3.carDeviceNames.isEmpty())
    }

    @Test
    fun hermesSeesNoSettingUntilOneIsTicked() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        setContent {
            HermesTheme(ColorScheme.Light) {
                EntryAutomation3SettingsView(settings, { settings = it(settings) }, phone = null, onBack = {})
            }
        }
        onNodeWithText("Wrap long code lines").assertDoesNotExist()
        onNodeWithText("Let Hermes change some settings").performScrollTo().assertIsOff().performClick()
        assertTrue(settings.entryAutomation3.agentSettings)
        assertTrue(settings.entryAutomation3.agentSettingsKeys.isEmpty())
        // Ticked in the list the row opens; the row itself names those ticked.
        onNodeWithText("Settings it may change").performScrollTo().performClick()
        val wrap = onNode(hasText("Wrap long code lines") and isToggleable())
        wrap.assertIsOff().performClick()
        wrap.assertIsOn()
        assertEquals(listOf("chat.wrap_code"), settings.entryAutomation3.agentSettingsKeys)
    }

    @Test
    fun aShareActionSendsTheShareWithItsInstructionOnTop() {
        val draft = ComposeDraft(text = "https://example.com/a", start = DraftStart.Typing)
        val quick = entry3QuickDraft(draft, Entry3ShareAction.Summarize)
        assertEquals("Summarize this.\n\nhttps://example.com/a", quick.text)
        assertEquals(DraftStart.Send, quick.start)
    }

    @Test
    fun theWidgetsCameraGoesOnlyToANewChatShownAfterTheTap() {
        val request = Entry3WidgetAttach.Request(Entry3WidgetAttach.Kind.Camera, atMs = 10_000L)
        assertTrue(Entry3WidgetAttach.takes(request, composedAtMs = 10_200L, nowMs = 10_500L))
        // The chat that was open before the tap never opens the camera.
        assertFalse(Entry3WidgetAttach.takes(request, composedAtMs = 5_000L, nowMs = 10_500L))
        // A request no screen took in time is dropped.
        assertFalse(Entry3WidgetAttach.takes(request, composedAtMs = 10_200L, nowMs = 30_000L))
    }
}
