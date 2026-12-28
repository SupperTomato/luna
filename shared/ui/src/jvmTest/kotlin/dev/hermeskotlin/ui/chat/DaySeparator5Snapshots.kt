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

@OptIn(ExperimentalTestApi::class)
class DaySeparator5Snapshots {
    private val modes = listOf("night" to true, "dawn" to false)
    private val sizes = listOf(360 to 300, 340 to 350)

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
    fun screenReadersHearAHeading() = runDesktopComposeUiTest(width = 360, height = 120) {
        setContent { Themed { DaySeparator5View("Yesterday") } }
        onNode(isHeading()).assertExists()
        onNodeWithText("Yesterday").assertExists()
    }

    @Test
    fun headingsBetweenDays() = shots("days") {
        Text("Can you check the fixture.example build?", style = Theme[typography][body], color = Theme[colors][text])
        DaySeparator5View("Yesterday", Modifier.padding(vertical = 16.dp))
        Text("It passed: 412 tests, no failures.", style = Theme[typography][body], color = Theme[colors][text])
        DaySeparator5View("Today", Modifier.padding(vertical = 16.dp))
        Text("Thanks! Ship it.", style = Theme[typography][body], color = Theme[colors][text])
    }
}
