package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.hermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** Pointing at the rail names the prompts there, and a click goes to the one pointed at. */
@OptIn(ExperimentalTestApi::class)
class PromptNavigatorRailUiTest {
    private val messages: List<ChatMessage> =
        (1..8).flatMap { listOf(ChatMessage.User("u$it", "Prompt number $it"), ChatMessage.Assistant("a$it", "reply")) }
    private val list = LazyListState()
    private var jumps = 0

    private fun ComposeUiTest.chat() = setContent {
        hermesTheme(AccentPalette.Moonlight)(ColorScheme.Dark) {
            Box(Modifier.size(900.dp, 600.dp)) {
                LazyColumn(Modifier.fillMaxSize(), list) { items(messages.size) { Spacer(Modifier.height(300.dp)) } }
                PromptNavigatorRail(messages, list, Modifier.align(Alignment.TopEnd).fillMaxHeight(), onJump = { jumps++ }, onLoadOlder = null)
            }
        }
    }

    @Test
    fun theTicksUnderThePointerSayWhichPromptsTheyAre() = runComposeUiTest {
        chat()
        val rail = onNodeWithContentDescription("Prompts in this chat")
        onNodeWithText("Prompt number 5").assertDoesNotExist()

        rail.performMouseInput { moveTo(Offset(centerX, height * promptRailFraction(4, 8))) }
        waitForIdle()
        onNodeWithText("Prompt number 5").assertExists()
        onNodeWithText("Prompt number 2").assertExists()
        onNodeWithText("Prompt number 1").assertDoesNotExist()

        rail.performMouseInput { click(Offset(centerX, height * promptRailFraction(4, 8))) }
        waitForIdle()
        assertEquals(1, jumps)
        assertEquals(8, list.firstVisibleItemIndex)

        rail.performMouseInput { moveTo(Offset(-300f, 10f)) }
        waitForIdle()
        onNodeWithText("Prompt number 5").assertDoesNotExist()
    }

    @Test
    fun aMouseThatLetsGoOffTheRailLeavesNoPromptsNamed() = runComposeUiTest {
        chat()
        val rail = onNodeWithContentDescription("Prompts in this chat")
        rail.performMouseInput {
            val fifth = height * promptRailFraction(4, 8)
            moveTo(Offset(centerX, fifth))
            press()
            moveTo(Offset(-300f, fifth))
        }
        waitForIdle()
        onNodeWithText("Prompt number 5").assertExists()

        rail.performMouseInput { release() }
        waitForIdle()
        assertEquals(1, jumps)
        onNodeWithText("Prompt number 5").assertDoesNotExist()
    }
}
