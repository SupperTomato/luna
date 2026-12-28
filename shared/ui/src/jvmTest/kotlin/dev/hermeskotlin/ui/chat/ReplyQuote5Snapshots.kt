package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.ui.components.PageGutter
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReplyQuote5Snapshots {
    private val modes = listOf("night" to true, "dawn" to false)
    private val sizes = listOf(360 to 320, 340 to 350)

    private fun shots(name: String, content: @Composable () -> Unit) {
        for ((mode, dark) in modes) for ((width, height) in sizes) {
            val file = dev.hermeskotlin.ui.magpie.magpieLunaSnapshot("chat5-$name-$mode-$width", widthDp = width, heightDp = height, dark = dark) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = PageGutter, vertical = 12.dp)) { content() }
            }
            assertTrue(file.length() > 1000, file.path)
        }
    }

    @Test
    fun theQuoteAboveAPrompt() = shots("quote") {
        ReplyQuote5HeaderView("Hermes", "The night train is the cheapest way there: it leaves at 22:10 and arrives just after seven, with a couchette for two.")
        // The prompt under it, in the serif on the same margin.
        val prompt = "Book that one for Friday"
        Text(prompt, style = promptStyle(prompt), color = Theme[colors][text])
    }
}
