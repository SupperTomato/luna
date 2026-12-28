package dev.hermeskotlin.ui.bedside

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.HermesLook
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.ProvideAppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Bedside mode's face as a reply starts and ends: it says so in words, and the clock doesn't jump. All invented. */
@OptIn(ExperimentalTestApi::class)
class ObsidianBedsideTest {

    @Test
    fun theClockStandsStillWhileAReplyStartsAndEnds() {
        for ((width, height) in listOf(360f to 720f, 320f to 520f, 340f to 350f)) {
            runSkikoComposeUiTest(size = Size(width, height), density = Density(1f)) {
                val mood = mutableStateOf(BedsideMood.Idle)
                setContent {
                    ProvideAppLanguage("en") {
                        hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) {
                            CompositionLocalProvider(LocalLunaMotion provides false, LocalAccentPalette provides AccentPalette.Moonlight) {
                                BedsideView(BedsideTime(21, CLOCK, "Thursday, 17 December"), mood.value, dim = false, onTalk = {}, onClose = {})
                            }
                        }
                    }
                }
                val at = "$width by $height"
                val idle = words(CLOCK)
                val talk = onNode(hasText("Tap to talk") and hasClickAction()).fetchSemanticsNode().boundsInRoot
                assertTrue(idle.left >= 0f && idle.right <= width, "$at: the clock at $idle runs off the screen")
                assertTrue(talk.height >= 48f && talk.top >= idle.bottom && talk.bottom <= height, "$at: $talk under $idle")

                runOnIdle { mood.value = BedsideMood.Working }
                val working = words("Working on a reply…")
                assertEquals(idle, words(CLOCK), "$at: the clock moved as the reply started")
                // In the button's place, on its middle line.
                assertEquals(talk.center.y, working.center.y, 1f, "$at: $working isn't where $talk was")
            }
        }
    }

    private fun SkikoComposeUiTest.words(text: String): Rect = onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private companion object {
        const val CLOCK = "9:41 PM"
    }
}
