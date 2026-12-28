package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.composer3.Composer3SavedPrompt
import dev.hermeskotlin.core.composer3.Composer3Settings
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.magpie.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Settings › Voice › Voice chat › Quick prompts on the watch (B1-8): none until picked, in the order picked. */
@OptIn(ExperimentalTestApi::class)
class WatchQuickPromptRowTest {
    private val saved = listOf(
        Composer3SavedPrompt("weather", "Weather", "What's the weather for my walk?"),
        Composer3SavedPrompt("todo", "Shopping list", "Add milk to the shopping list."),
        Composer3SavedPrompt("plan", "Plan my evening around the concert", "Plan my evening around the fixture.example concert."),
    )
    private val base = AppSettings(watchWakePhrase = true, composer3 = Composer3Settings(savedPrompts = saved))

    @Test
    fun noChipsUntilPickedThenInThePickedOrder() = runComposeUiTest {
        assertTrue(AppSettings().watchQuickPrompts.isEmpty())
        var settings by mutableStateOf(base)
        setContent { HermesTheme(ColorScheme.Light) { LunaStack { LunaGroup("Talk on the watch") { WatchQuickPromptRow(settings) { settings = it(settings) } } } } }
        // Picked in the list the row opens; the row itself names those picked.
        fun prompt(name: String) = onNode(hasText(name) and isToggleable())
        onNodeWithText("Quick prompts on the watch").performClick()
        prompt("Shopping list").assertIsOff().performClick()
        prompt("Weather").assertIsOff().performClick()
        assertEquals(listOf("todo", "weather"), settings.watchQuickPrompts)
        prompt("Shopping list").assertIsOn().performClick()
        assertEquals(listOf("weather"), settings.watchQuickPrompts)
    }

    @Test
    fun withoutSavedPromptsItSaysWhereToMakeThem() = runComposeUiTest {
        setContent { HermesTheme(ColorScheme.Light) { LunaStack { LunaGroup("Talk on the watch") { WatchQuickPromptRow(AppSettings(composer3 = Composer3Settings(savedPrompts = emptyList()))) {} } } } }
        onNodeWithText("Quick prompts on the watch").assertExists()
    }

    @Test
    fun snapshots() {
        val picked = base.copy(watchQuickPrompts = listOf("plan", "weather"), watchHoldTurns = true)
        for (dark in listOf(true, false)) {
            val mode = if (dark) "night" else "dawn"
            magpieLunaSnapshot("watchtalk5-settings-$mode", widthDp = 360, heightDp = 1000, dark = dark) {
                LunaStack(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    LunaGroup("Talk on the watch") {
                        TalkWatch4SettingsRowsBody(picked) {}
                    }
                }
            }
            magpieLunaSnapshot("watchtalk5-settings-cover-$mode", widthDp = 340, heightDp = 350, dark = dark) {
                LunaStack(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    LunaGroup("Talk on the watch") { WatchQuickPromptRow(picked) {} }
                }
            }
        }
    }
}
