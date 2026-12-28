package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.voice.LiveAudioOutput
import dev.hermeskotlin.core.voice.LiveAudioRoute
import dev.hermeskotlin.core.voice.LiveAudioRouteKind
import dev.hermeskotlin.core.voice.LiveAudioRoutes
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.calls.InCallView
import dev.hermeskotlin.ui.calls.PhoneCallState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CallAudioOutputButtonTest {
    @Test
    fun aRejectedSwitchIsKeptForTheCallToSayAndAnOpenPickerClosesWhenOnlyOneRouteRemains() = runComposeUiTest {
        val output = FakeOutput()
        var switch: RouteSwitch? = null
        setContent {
            HermesTheme(ColorScheme.Dark) {
                switch = rememberRouteSwitch(output)
                CallAudioOutputButton(switch) { label, _, open ->
                    BasicText(label, Modifier.clickable(onClick = open))
                }
            }
        }

        onNodeWithText("Audio output").performClick()
        onNodeWithText("Phone earpiece").performClick()
        onNodeWithText("Audio output").performClick()
        onNodeWithText("Phone earpiece").performClick()
        runOnIdle {
            assertEquals(listOf(1), output.requests)
            assertEquals(0, switch?.refused)
            output.result.complete(false)
        }
        runOnIdle { assertEquals(1, switch?.refused) }

        onNodeWithText("Audio output").performClick()
        onNodeWithText("Phone earpiece").assertExists()
        runOnIdle { output.state.value = LiveAudioRoutes(listOf(speaker), selectedId = speaker.id) }
        onNodeWithText("Phone earpiece").assertDoesNotExist()
        onNodeWithText("Audio output").assertDoesNotExist()
    }

    @Test
    fun aThrowingSwitchRecoversAndALaterSuccessClearsTheError() = runComposeUiTest {
        var attempt = 0
        val output = object : LiveAudioOutput {
            override val state = MutableStateFlow(LiveAudioRoutes(listOf(earpiece, speaker), selectedId = speaker.id))
            val requests = mutableListOf<Int>()
            override suspend fun select(id: Int): Boolean {
                requests += id
                attempt++
                if (attempt == 1) throw IllegalStateException("AudioService error")
                state.value = state.value.copy(selectedId = id)
                return true
            }
        }
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Box(Modifier.size(360.dp, 800.dp)) { CallAudioRoutes(rememberRouteSwitch(output)) }
            }
        }

        onNodeWithText("Phone earpiece").performClick()
        onNodeWithText("Couldn’t switch audio output.").assertExists()

        // Subsequent tap is not wedged, and succeeding clears the stale error immediately.
        onNodeWithText("Phone earpiece").performClick()
        runOnIdle { assertEquals(listOf(1, 1), output.requests) }
        onNodeWithText("Couldn’t switch audio output.").assertDoesNotExist()
    }

    /** A refusal is said where the switch was asked for: opened again, More doesn't bring the old one up. */
    @Test
    fun closingMoreForgetsARefusedSwitch() = runComposeUiTest {
        val output = FakeOutput()
        val open = mutableStateOf(true)
        setContent {
            HermesTheme(ColorScheme.Dark) {
                val switch = rememberRouteSwitch(output)
                if (open.value) CallAudioRoutes(switch)
            }
        }

        onNodeWithText("Phone earpiece").performClick()
        runOnIdle { output.result.complete(false) }
        onNodeWithText("Couldn’t switch audio output.").assertExists()

        runOnIdle { open.value = false }
        onNodeWithText("Phone earpiece").assertDoesNotExist()
        runOnIdle { open.value = true }
        onNodeWithText("Phone earpiece").assertExists()
        onNodeWithText("Couldn’t switch audio output.").assertDoesNotExist()
    }

    @Test
    fun inCallViewKeepsTwoButtonLayoutWithoutTwoRoutesAndNeverShiftsEndOnRejection() = runComposeUiTest {
        val output = FakeOutput(initial = LiveAudioRoutes(listOf(speaker), selectedId = speaker.id))
        val useOutputState = MutableStateFlow(false)
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Box(Modifier.size(360.dp, 800.dp)) {
                    val active = useOutputState.collectAsState().value
                    InCallView(
                        state = PhoneCallState(
                            caller = "Hermes",
                            voice = VoiceChatState(VoicePhase.Listening, live = true, audioOutput = if (active) output else null),
                        ),
                        seconds = 5,
                        onMute = {},
                        onEnd = {},
                    )
                }
            }
        }

        val baselineEndBounds = onNodeWithContentDescription("End").getUnclippedBoundsInRoot()

        // Non-null output with only 1 route must keep the exact same 2-button End position.
        useOutputState.value = true
        waitForIdle()
        val singleRouteEndBounds = onNodeWithContentDescription("End").getUnclippedBoundsInRoot()
        assertEquals(baselineEndBounds.left, singleRouteEndBounds.left)
        assertEquals(baselineEndBounds.right, singleRouteEndBounds.right)

        // Adding a second route shows 3 buttons with End centered at 180dp.
        runOnIdle { output.state.value = LiveAudioRoutes(listOf(earpiece, speaker), selectedId = speaker.id) }
        onNodeWithContentDescription("Audio output").assertExists()
        val threeMute = onNodeWithContentDescription("Mute").getUnclippedBoundsInRoot()
        val threeEnd = onNodeWithContentDescription("End").getUnclippedBoundsInRoot()
        val threeOutput = onNodeWithContentDescription("Audio output").getUnclippedBoundsInRoot()
        val endCenter = (threeEnd.left.value + threeEnd.right.value) / 2f
        assertTrue(abs(endCenter - 180f) <= 2f, "Expected End centered near 180dp in 3-button row, got $endCenter")
        assertTrue(threeMute.right < threeEnd.left)
        assertTrue(threeEnd.right < threeOutput.left)

        // Rejecting a switch as the route disappears shows the error without shifting End to the middle.
        onNodeWithContentDescription("Audio output").performClick()
        onNodeWithText("Phone earpiece").performClick()
        runOnIdle {
            output.state.value = LiveAudioRoutes(listOf(speaker), selectedId = speaker.id)
            output.result.complete(false)
        }
        onNodeWithText("Couldn’t switch audio output.").assertExists()
        onNodeWithContentDescription("Audio output").assertDoesNotExist()
        val afterDropEnd = onNodeWithContentDescription("End").getUnclippedBoundsInRoot()
        assertEquals(baselineEndBounds.left, afterDropEnd.left)
        assertEquals(baselineEndBounds.right, afterDropEnd.right)
    }

    private class FakeOutput(
        initial: LiveAudioRoutes = LiveAudioRoutes(listOf(earpiece, speaker), selectedId = speaker.id),
    ) : LiveAudioOutput {
        override val state = MutableStateFlow(initial)
        val requests = mutableListOf<Int>()
        val result = CompletableDeferred<Boolean>()

        override suspend fun select(id: Int): Boolean {
            requests += id
            return result.await()
        }
    }

    private companion object {
        val earpiece = LiveAudioRoute(1, LiveAudioRouteKind.Earpiece)
        val speaker = LiveAudioRoute(2, LiveAudioRouteKind.Speaker)
    }
}
