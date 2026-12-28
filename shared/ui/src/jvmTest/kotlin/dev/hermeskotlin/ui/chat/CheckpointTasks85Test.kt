package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.Checkpoint
import dev.hermeskotlin.core.chat.Checkpoints
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class CheckpointTasks85Test {
    @Test
    fun confirmationDoesNotFollowASwitchOrSurviveATurnStarting() = runSkikoComposeUiTest(size = Size(360f, 800f)) {
        val checkpoint = Checkpoint("aa112233", "", "Before edit")
        val state = mutableStateOf(CheckpointsState(list = Checkpoints(true, listOf(checkpoint))))
        val running = mutableStateOf(false)
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalDesktopLayout provides false) {
                    CheckpointsSheetView(true, state.value, {}, { error("No restore was confirmed") }, running.value, {})
                }
            }
        }
        onNodeWithText("Restore").performClick()
        onNodeWithText("Restore this checkpoint?").assertExists()
        state.value = CheckpointsState(list = Checkpoints(true, listOf(checkpoint.copy(hash = "bb112233"))))
        waitForIdle()
        onNodeWithText("Restore this checkpoint?").assertDoesNotExist()
        onNodeWithText("Restore").performClick()
        onNodeWithText("Restore this checkpoint?").assertExists()
        running.value = true
        waitForIdle()
        onNodeWithText("Restore this checkpoint?").assertDoesNotExist()
        running.value = false
        waitForIdle()
        onNodeWithText("Restore this checkpoint?").assertDoesNotExist()
    }
}
