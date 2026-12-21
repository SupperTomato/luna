package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class ReplyQuote5Snapshots {
    private val modes = listOf("night" to true, "dawn" to false)
    private val sizes = listOf(360 to 320, 340 to 350)

    private fun shots(name: String, content: @Composable () -> Unit) {
        for ((mode, dark) in modes) for ((width, height) in sizes) {
            val file = dev.hermeskotlin.ui.magpie.magpieLunaSnapshot("chat5-$name-$mode-$width", widthDp = width, heightDp = height, dark = dark) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) { content() }
            }
            assertTrue(file.length() > 1000, file.path)
        }
    }

    @Composable
    private fun Themed(content: @Composable () -> Unit) = hermesTheme(AccentPalette.Gold)(MoonlightNight) { content() }

    @Test
    fun theQuoteAboveAPrompt() = shots("quote") {
        ReplyQuote5HeaderView("Hermes", "The night train is the cheapest way there: it leaves at 22:10 and arrives just after seven, with a couchette for two.")
        // A user's bubble, as the chat draws it at the right.
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.CenterEnd) {
            Text(
                "Book that one for Friday",
                style = Theme[typography][body],
                color = Theme[colors][text],
                modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(Theme[colors][surface2]).padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}
