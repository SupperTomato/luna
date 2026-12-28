package dev.hermeskotlin.ui.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.HermesLook
import dev.hermeskotlin.designsystem.LocalAccentPalette
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.voice.VoiceChatState
import dev.hermeskotlin.ui.voice.VoicePhase
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The incoming call and the call itself on a cover screen, a small phone, a usual one and a phone on its side: who's on the
 * line, what was said and the buttons each have their own room. All invented.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianCallScreenTest {
    private val windows = listOf(340f to 350f, 320f to 520f, 360f to 740f, 760f to 340f)

    @Test
    fun whoIsCallingStandsClearOfAnswerAndDecline() {
        for ((width, height) in windows) {
            runSkikoComposeUiTest(size = Size(width, height), density = Density(1f)) {
                setContent { Luna { IncomingCallView(CALLER, WHY, onAnswer = {}, onDecline = {}, onDeclineNote = {}) } }
                val decline = control("Decline", width, height)
                val answer = control("Answer", width, height)
                assertTrue(decline.right < answer.left, "$width by $height: $decline runs into $answer")
                val line = words("Luna call")
                val caller = words(CALLER)
                val why = words(WHY)
                assertTrue(line.bottom <= caller.top && caller.bottom <= why.top && why.bottom <= decline.top, "$width by $height: $line, $caller, $why, $decline")
            }
        }
    }

    /** Opened, the decline notes scroll under who's calling rather than over the two buttons. */
    @Test
    fun theDeclineNotesNeverCoverTheButtons() {
        for ((width, height) in windows) {
            runSkikoComposeUiTest(size = Size(width, height), density = Density(1f)) {
                setContent { Luna { IncomingCallView(CALLER, WHY, onAnswer = {}, onDecline = {}, onDeclineNote = {}, typedNote = true) } }
                val before = control("Answer", width, height)
                onNodeWithText("Decline with a note").performClick()
                waitForIdle()
                val after = control("Answer", width, height)
                assertTrue(before == after, "$width by $height: Answer moved from $before to $after")
                control("Decline", width, height)
            }
        }
    }

    @Test
    fun theCallKeepsItsCaptionBetweenWhoAndTheControls() {
        for ((width, height) in windows) {
            runSkikoComposeUiTest(size = Size(width, height), density = Density(1f)) {
                val voice = VoiceChatState(VoicePhase.Speaking, live = true, muted = true, caption = SAID, captionIsVoice = true)
                setContent { Luna { InCallView(PhoneCallState(CALLER, voice), seconds = 74, onMute = {}, onEnd = {}) } }
                // One line: what it's doing, that the microphone is shut, and at the end how long it has been.
                val status = words("Speaking")
                val muted = words("Muted")
                val length = words("1:14")
                val said = words(SAID)
                val end = control("End", width, height)
                val mute = control("Unmute", width, height)
                assertTrue(status.right <= muted.left && muted.right <= length.left && length.right <= width, "$width by $height: $status, $muted, $length")
                assertTrue(maxOf(status.bottom, muted.bottom, length.bottom) <= said.top, "$width by $height: $status, $muted, $length over $said")
                assertTrue(said.height >= 14f && said.bottom <= minOf(end.top, mute.top), "$width by $height: $said, $end, $mute")
            }
        }
    }

    private fun SkikoComposeUiTest.words(text: String): Rect =
        onNodeWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /** The one button named [name]: a thumb's size, all of it in the window. */
    private fun SkikoComposeUiTest.control(name: String, width: Float, height: Float): Rect {
        val bounds = onNode(hasContentDescription(name) and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.width >= 48f && bounds.height >= 48f, "$name is too small to tap at $width by $height: $bounds")
        assertTrue(bounds.left >= 0f && bounds.top >= 0f && bounds.right <= width && bounds.bottom <= height, "$name is off the screen at $width by $height: $bounds")
        return bounds
    }

    @Composable
    private fun Luna(content: @Composable () -> Unit) {
        ProvideAppLanguage("en") {
            hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) {
                CompositionLocalProvider(LocalLunaMotion provides false, LocalAccentPalette provides AccentPalette.Moonlight, content = content)
            }
        }
    }

    private companion object {
        const val CALLER = "Release notes"
        const val WHY = "Needs your approval"
        const val SAID = "The deploy finished."
    }
}
