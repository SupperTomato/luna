package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.phonecontrol4.ControlSession
import dev.hermeskotlin.core.phonecontrol4.ControlWay
import dev.hermeskotlin.core.phonecontrol4.PhoneControl4Settings
import dev.hermeskotlin.core.phonecontrol4.ShizukuState
import dev.hermeskotlin.core.phonecontrol5.PhoneControl5Support
import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.magpie.*
import dev.hermeskotlin.ui.phonecontrol5.PhoneControl5WatchView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PhoneControl5SettingsTest {

    @Test
    fun theSwitchIsOffShownOnlyUnderShizukuAndTurnsOn() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings(phoneToolsOn = listOf("phone_control")))
        val phone = PhoneControl4PhoneState(serviceOn = false, shizuku = ShizukuState.Ready)
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalPhoneControl5State provides PhoneControl5PhoneState(PhoneControl5Support.of(35))) {
                    PhoneControl4SettingsView(settings, { settings = it(settings) }, phone = phone, session = null, now = 0L, onBack = {})
                }
            }
        }
        assertFalse(settings.phoneControl4.separateScreen)
        // Hidden while Through Shizuku is off.
        onNodeWithText(SEPARATE).assertDoesNotExist()
        onNodeWithText("Through Shizuku").performScrollTo().performClick()
        onNodeWithText(SEPARATE).performScrollTo().assertIsOff()
        onNodeWithText("Experimental").assertExists()
        onNodeWithText(SEPARATE).performClick()
        assertTrue(settings.phoneControl4.separateScreen)
        onNodeWithText(SEPARATE).assertIsOn()
        onNodeWithText(RULES, substring = true).performScrollTo().assertExists()
        // Shizuku off hides it again; the stored choice stays off-able from there.
        onNodeWithText("Through Shizuku").performScrollTo().performClick()
        onNodeWithText(SEPARATE).assertDoesNotExist()
    }

    @Test
    fun anOlderAndroidSaysWhyInsteadOfASwitch() = runComposeUiTest {
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalPhoneControl5State provides PhoneControl5PhoneState(PhoneControl5Support.of(31))) {
                    PhoneControl4SettingsView(SHIZUKU_ON, {}, phone = PhoneControl4PhoneState(false, ShizukuState.Ready), session = null, now = 0L, onBack = {})
                }
            }
        }
        onNodeWithText("its keyboard would open on your own screen", substring = true).performScrollTo().assertExists()
        onNodeWithText("Experimental").assertDoesNotExist()
    }

    @Test
    fun theLiveViewAlwaysShowsStop() = runComposeUiTest {
        var stopped = 0
        setContent {
            HermesTheme(ColorScheme.Dark) {
                PhoneControl5WatchView(frame = fixtureFrame(), session = SESSION, now = 0L, onStop = { stopped++ }, onClose = {})
            }
        }
        onNodeWithText("Hermes is in control").assertExists()
        onNodeWithText("Stop").performClick()
        assertEquals(1, stopped)
    }

    @Test
    fun snapshots() {
        for (dark in listOf(false, true)) {
            val mode = if (dark) "night" else "dawn"
            val on = PhoneControl5PhoneState(PhoneControl5Support.of(35), open = true)
            magpieSnapshot("phonecontrol5-settings-$mode", widthDp = 360, heightDp = 2300, dark = dark) {
                CompositionLocalProvider(LocalPhoneControl5State provides on) {
                    PhoneControl4SettingsView(ALL_ON, {}, phone = PhoneControl4PhoneState(serviceOn = false, shizuku = ShizukuState.Ready), session = null, now = 0L, onBack = {})
                }
            }
            magpieSnapshot("phonecontrol5-settings-old-$mode", widthDp = 360, heightDp = 2100, dark = dark) {
                CompositionLocalProvider(LocalPhoneControl5State provides PhoneControl5PhoneState(PhoneControl5Support.of(33))) {
                    PhoneControl4SettingsView(SHIZUKU_ON, {}, phone = PhoneControl4PhoneState(serviceOn = false, shizuku = ShizukuState.Ready), session = null, now = 0L, onBack = {})
                }
            }
            magpieSnapshot("phonecontrol5-watch-$mode", widthDp = 360, heightDp = 780, dark = dark) {
                PhoneControl5WatchView(frame = fixtureFrame(), session = SESSION, now = 0L, onStop = {}, onClose = {})
            }
            magpieSnapshot("phonecontrol5-watch-empty-$mode", widthDp = 360, heightDp = 780, dark = dark) {
                PhoneControl5WatchView(frame = null, session = SESSION, now = 0L, onStop = {}, onClose = {})
            }
            magpieSnapshot("phonecontrol5-watch-$mode-cover", 340, 350, dark) {
                PhoneControl5WatchView(frame = fixtureFrame(), session = SESSION, now = 0L, onStop = {}, onClose = {})
            }
            magpieSnapshot("phonecontrol5-settings-$mode-cover", 340, 350, dark) {
                CompositionLocalProvider(LocalPhoneControl5State provides on) {
                    LunaSettingsLook(target = null) {
                        LunaGroup("Through Shizuku") { PhoneControl5SettingsRows(ALL_ON, {}, ShizukuState.Ready) }
                    }
                }
            }
        }
    }

    private companion object {
        const val SEPARATE = "Work on a separate screen"
        const val RULES = "Every safeguard on this page holds there too"
        val SHIZUKU_ON = AppSettings(phoneToolsOn = listOf("phone_control"), phoneControl4 = PhoneControl4Settings(shizuku = true))
        val ALL_ON = AppSettings(phoneToolsOn = listOf("phone_control"), phoneControl4 = PhoneControl4Settings(shizuku = true, separateScreen = true, screenshots = true))
        val SESSION = ControlSession(1, "chat", ControlWay.SeparateScreen, startedAt = -120_000, endsAt = 8 * 60_000L - 30_000, steps = 6)
    }
}

/** An invented app's screen as the separate screen's frame: a bar, a list and a button, drawn inside the composition. */
@Composable
private fun fixtureFrame(): ImageBitmap = remember {
    val image = ImageBitmap(540, 1170)
    val canvas = Canvas(image)
    fun box(l: Float, t: Float, r: Float, b: Float, c: Color) = canvas.drawRect(Rect(l, t, r, b), Paint().apply { color = c })
    box(0f, 0f, 540f, 1170f, Color(0xFFF4F1EA))
    box(0f, 0f, 540f, 140f, Color(0xFF3D6B5A))
    for (i in 0 until 7) {
        val top = 170f + i * 120f
        box(24f, top, 516f, top + 96f, Color(0xFFFFFFFF))
        box(44f, top + 24f, 92f, top + 72f, Color(0xFF8FB8A6))
        box(112f, top + 30f, 400f - i * 20f, top + 46f, Color(0xFF55605A))
        box(112f, top + 56f, 300f, top + 68f, Color(0xFFB4BAB6))
    }
    box(400f, 1040f, 510f, 1150f, Color(0xFF3D6B5A))
    image
}
