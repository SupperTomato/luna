package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import kotlin.test.*
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.MESSAGE_AGENT_TOOL
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.magpie.ServedTurn5

@OptIn(ExperimentalTestApi::class)
class MagpieServedBy5Snapshots {
    private val modes = listOf("night" to true, "dawn" to false)
    private val sizes = listOf(360 to 200, 340 to 350)

    private fun shots(name: String, content: @Composable () -> Unit) {
        for ((mode, dark) in modes) for ((width, height) in sizes) {
            val file = dev.hermeskotlin.ui.magpie.magpieLunaSnapshot("chat5-$name-$mode-$width", widthDp = width, heightDp = height, dark = dark) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) { content() }
            }
            assertTrue(file.length() > 1000, file.path)
        }
    }

    @Composable
    private fun Themed(content: @Composable () -> Unit) = hermesTheme(AccentPalette.Moonlight)(MoonlightNight) { content() }

    @Test
    fun onlyAWatchedRecentTurnIsMatched() {
        val now = 1_797_847_200.0
        val reply = ChatMessage.Assistant(
            "a1", "Done.", timestamp = now - 60, seconds = 12.0, answeredBy = "vendor/model-a",
            tools = listOf(ToolActivity(id = "t1", name = "terminal"), ToolActivity(id = "t2", name = MESSAGE_AGENT_TOOL)),
        )
        assertEquals(ServedTurn5("vendor/model-a", now - 72, now - 60, 2), servedTurn5(reply, now))
        assertNull(servedTurn5(reply.copy(answeredBy = null), now))
        assertNull(servedTurn5(reply.copy(seconds = null), now))
        assertNull(servedTurn5(reply.copy(streaming = true, timestamp = null), now))
        assertNull(servedTurn5(reply, now + 24 * 3600))
    }

    @Test
    fun whoServedAReplyAmongItsFacts() = shots("servedby") {
        // The line as ReplyFacts draws it once opened: a turn that went from one provider to the next.
        Text(
            factsLine(listOf("Took 12s", "3 steps", "first word after 1.2s", "48 tok/s", servedWords(listOf("Alpha Cloud", "Beta Inference")))),
            style = Theme[typography][caption],
            color = Theme[colors][textTertiary],
        )
    }
}
