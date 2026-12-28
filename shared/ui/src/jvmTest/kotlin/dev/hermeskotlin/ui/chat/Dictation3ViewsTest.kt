package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.voice.DictationState
import dev.hermeskotlin.ui.voice.VoiceMemoState
import kotlin.test.Test
import kotlin.test.assertEquals

/** The dictation pill and the memo being recorded: what they say is going on, and that each of their words does its own thing. */
@OptIn(ExperimentalTestApi::class)
class Dictation3ViewsTest {

    @Test
    fun thePillSaysWhereTheWordsGoAndItsKeysAreItsOwn() = runComposeUiTest {
        val did = mutableListOf<String>()
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Dictation3PillView(
                    DictationState(recording = true, level = 0.2f), chatName = "Garden plans", retryable = false,
                    onOpen = { did += "open" }, onStop = { did += "stop" }, onDiscard = { did += "discard" }, onRetry = { did += "retry" },
                )
            }
        }
        onNodeWithText("Into Garden plans").assertExists()
        onNodeWithContentDescription("Finish dictating").performClick()
        onNodeWithContentDescription("Discard dictation").performClick()
        // The rest of it leads back to the chat.
        onNodeWithText("Dictating…").performSemanticsAction(SemanticsActions.OnClick)
        runOnIdle { assertEquals(listOf("stop", "discard", "open"), did) }
        onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test
    fun aFailureStaysOnThePillAndOffersRetryOnlyWhereThereIsSomethingToRetry() = runComposeUiTest {
        var retryable by mutableStateOf(true)
        var retries = 0
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Dictation3PillView(
                    DictationState(error = "The gateway didn’t answer"), chatName = "Garden plans", retryable = retryable,
                    onOpen = {}, onStop = {}, onDiscard = {}, onRetry = { retries++ },
                )
            }
        }
        onNodeWithText("The gateway didn’t answer").assertExists()
        onNodeWithText("Retry").performClick()
        runOnIdle {
            assertEquals(1, retries)
            retryable = false
        }
        onNodeWithText("Retry").assertDoesNotExist()
        onNodeWithText("Dismiss").assertExists()
    }

    @Test
    fun aHeldMemoSaysWhatLettingGoDoesAndALockedOneHasItsKeys() = runComposeUiTest {
        var memo by mutableStateOf(VoiceMemoState(recording = true, levels = listOf(0.1f, 0.4f), startedAt = 1_000))
        var sends by mutableStateOf(false)
        val did = mutableListOf<String>()
        setContent {
            HermesTheme(ColorScheme.Dark) {
                VoiceMemoRecordingBar(memo, onCancel = { did += "cancel" }, onStop = { did += "stop" }, onSend = { did += "send" }, nowMs = { 6_000L }, sends = sends)
            }
        }
        onNodeWithText("0:05").assertExists()
        onNodeWithText("Let go to attach it").assertExists()
        runOnIdle { sends = true }
        onNodeWithText("Let go to send it").assertExists()

        runOnIdle { memo = memo.copy(locked = true) }
        onNodeWithText("Let go to send it").assertDoesNotExist()
        onNodeWithContentDescription("Discard voice memo").performClick()
        onNodeWithContentDescription("Stop and attach").performClick()
        onNodeWithContentDescription("Send voice memo").performClick()
        runOnIdle { assertEquals(listOf("cancel", "stop", "send"), did) }
    }
}
