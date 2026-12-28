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
import dev.hermeskotlin.core.chat.AutoEffort5Level
import dev.hermeskotlin.core.chat.AutoEffort5Pick
import dev.hermeskotlin.core.chat.AutoEffort5Reason
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.settings.Chat5SettingsRows
import dev.hermeskotlin.ui.settings.LunaGroup

@OptIn(ExperimentalTestApi::class)
class AutoEffort5Snapshots {
    private val modes = listOf("night" to true, "dawn" to false)
    private val sizes = listOf(360 to 640, 340 to 350)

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

    private val prompt = ChatMessage.User("fixture-p1", "Think hard about the cheapest way to move the test rack")

    private fun seed() {
        AutoEffort5Turns.next.value = null
        AutoEffort5Turns.shown.value = mapOf(
            prompt.key to AutoEffort5Shown(prompt.text, AutoEffort5Pick(AutoEffort5Level.Deep, AutoEffort5Reason.AskedDeep), "high"),
        )
    }

    @Composable
    private fun On(content: @Composable () -> Unit) {
        val settings = LocalAppSettings.current
        CompositionLocalProvider(LocalAppSettings provides settings.copy(chat5 = settings.chat5.copy(autoEffort = true))) { content() }
    }

    @Test
    fun aTapPicksTheNextMessagesThinking() = runDesktopComposeUiTest(width = 360, height = 160) {
        seed()
        setContent { Themed { On { AutoEffort5Chip(prompt) } } }
        onNodeWithText("Thinking: Deep").assertExists().performClick()
        waitForIdle()
        assertEquals(Triple(prompt.key, prompt.text, AutoEffort5Level.Light), AutoEffort5Turns.next.value)
        onNodeWithText("Thinking: Deep, next: Light").assertExists()
        AutoEffort5Turns.next.value = null
    }

    @Test
    fun offShowsNothing() = runDesktopComposeUiTest(width = 360, height = 160) {
        seed()
        setContent { Themed { AutoEffort5Chip(prompt) } }
        assertTrue(onAllNodesWithText("Thinking", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun theChipAndTheSetting() {
        seed()
        shots("effort") {
            On {
                Text(prompt.text, style = Theme[typography][body], color = Theme[colors][text])
                AutoEffort5Chip(prompt)
                LunaGroup(null, Modifier.padding(top = 12.dp)) { Chat5SettingsRows(LocalAppSettings.current) {} }
            }
        }
    }
}
