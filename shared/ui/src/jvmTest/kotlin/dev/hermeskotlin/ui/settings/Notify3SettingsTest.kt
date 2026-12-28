package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.notify3.Notify3Cue
import dev.hermeskotlin.core.notify3.Notify3CuePlayer
import dev.hermeskotlin.core.notify3.Notify3Tone
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** Settings › Notifications › More notification settings: its quiet hours as a sentence, its tones to be heard first. */
@OptIn(ExperimentalTestApi::class)
class Notify3SettingsTest {

    @Test
    fun aToneIsHeardWithoutBeingPicked() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings(replyFinishedSound = true))
        val heard = mutableListOf<Notify3Tone>()
        val player = object : Notify3CuePlayer {
            override fun tone(tone: Notify3Tone) {
                heard += tone
            }

            override fun buzz(cue: Notify3Cue) = Unit
        }
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Notify3SettingsView(settings, { settings = it(settings) }, onBack = {}, desktop = false, player = player)
            }
        }
        onNodeWithContentDescription("Play Ding").performScrollTo().performClick()
        assertEquals(listOf(Notify3Tone.Ding), heard)
        assertEquals(Notify3Tone.Chime, settings.replyFinishedTone)
        onNodeWithText("Chime").assertIsSelected()

        // Picked, it plays too.
        onNodeWithText("Ding").performScrollTo().assertIsNotSelected().performClick().assertIsSelected()
        assertEquals(Notify3Tone.Ding, settings.replyFinishedTone)
        assertEquals(listOf(Notify3Tone.Ding, Notify3Tone.Ding), heard)
    }

    @Test
    fun thePageSaysWhenItKeepsQuiet() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        setContent {
            HermesTheme(ColorScheme.Light) {
                Notify3SettingsView(settings, { settings = it(settings) }, onBack = {}, desktop = false)
            }
        }
        val usual = "Notifications ring as usual, day and night."
        onNodeWithText(usual).assertExists()
        onNodeWithText("Silent").performScrollTo().performClick()
        onNodeWithText("From 22:00 to 07:00 everything arrives without a sound.").assertExists()
        onNodeWithText("Digest").performScrollTo().performClick()
        onNodeWithText("From 22:00 to 07:00 only approvals and questions come through.").assertExists()

        runOnIdle { settings = settings.copy(notifyDailyCap = 25) }
        onNodeWithText("From 22:00 to 07:00 only approvals and questions come through. After 25 in a day, the rest arrive silently.").assertExists()
        // Hours that end where they start keep nothing quiet, whatever is picked for them.
        runOnIdle { settings = settings.copy(quietUntil = settings.quietFrom, notifyDailyCap = 0) }
        onNodeWithText(usual).assertExists()
    }
}
