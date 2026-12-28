package dev.hermeskotlin.ui.chat5

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import kotlin.test.*
import dev.hermeskotlin.core.chat.CodeBlock5

@OptIn(ExperimentalTestApi::class)
class ChatLists5Snapshots {
    private val modes = listOf("night" to true, "dawn" to false)
    private val sizes = listOf(360 to 560, 340 to 350)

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

    private val links = listOf(
        "https://docs.fixture.example/getting-started",
        "https://fixture.example/a/very/long/path/that/keeps/going/so/the/row/has/to/wrap/onto/a/second/line",
    )
    private val blocks = listOf(
        CodeBlock5("kotlin", "fun main() {\n    println(\"hello\")\n}"),
        CodeBlock5(null, "line 1\nline 2\nline 3\nline 4\nline 5\nline 6"),
    )

    @Test
    fun eachRowIsReadAsOneItemWithItsKey() {
        val opened = mutableListOf<String>()
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        runDesktopComposeUiTest(width = 360, height = 640) {
            setContent {
                CompositionLocalProvider(LocalUriHandler provides browser) {
                    Themed { Column { Chat5ListContent(Chat5ListKind.Links, links, blocks) } }
                }
            }
            onNodeWithText("Links (2)").assertExists()
            onAllNodesWithContentDescription("Copy").assertCountEquals(2)
            onNodeWithContentDescription(links[0]).assertHasClickAction().performClick()
            runOnIdle { assertEquals(listOf(links[0]), opened) }
        }
    }

    @Test
    fun codeRowsNameTheirLanguage() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { Themed { Column { Chat5ListContent(Chat5ListKind.Code, links, blocks) } } }
        onNodeWithText("Code blocks (2)").assertExists()
        onNodeWithContentDescription("1, kotlin", substring = true).assertExists()
        onNodeWithContentDescription("2, text", substring = true).assertExists()
        onAllNodesWithContentDescription("Copy").assertCountEquals(2)
    }

    @Test
    fun aLinkIsItsSiteAndTheRestOfItsAddress() {
        assertEquals("docs.fixture.example" to "getting-started", linkParts(links[0]))
        assertEquals("fixture.example" to null, linkParts("https://www.fixture.example/"))
        assertEquals("fixture.example" to "?page=2", linkParts("https://fixture.example?page=2"))
        assertEquals("someone@fixture.example:8080" to "a/b", linkParts("http://someone@fixture.example:8080/a/b/"))
    }

    @Test
    fun theLinksList() = shots("links") { Chat5ListContent(Chat5ListKind.Links, links, blocks) }

    @Test
    fun theCodeList() = shots("code") { Chat5ListContent(Chat5ListKind.Code, links, blocks) }
}
