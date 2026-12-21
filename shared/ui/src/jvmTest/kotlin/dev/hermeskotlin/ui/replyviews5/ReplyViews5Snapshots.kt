package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.replyviews5.Places5Format
import dev.hermeskotlin.core.replyviews5.ToolBodies5
import dev.hermeskotlin.core.replyviews5.ToolProgress5
import dev.hermeskotlin.designsystem.components.DefaultReplyFenceRenderers
import dev.hermeskotlin.designsystem.components.LocalReplyFenceRenderers
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.ui.chat.LiveSteps
import dev.hermeskotlin.ui.chat.LocalMediaLoader
import dev.hermeskotlin.ui.chat.ToolDetailsContent
import dev.hermeskotlin.ui.magpie.magpieLunaSnapshot
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

/** Pictures of the tool views, the tool row's progress and pictures, the sources row and the places card (build/magpie-snapshots/rv5-*.png). Invented data. */
class ReplyViews5Snapshots {
    private val search = """{"success": true, "data": {"web": [
        {"title": "Kyoto's quiet temples at dawn", "url": "https://www.fixture.example/kyoto-temples", "description": "Arrive before seven: Fushimi Inari's upper gates are nearly empty and the light is soft.", "position": 1},
        {"title": "Getting around Kyoto by bus", "url": "https://travel.fixture.example/bus", "description": "A day pass covers most temple routes.", "position": 2},
        {"title": "Tea houses in Higashiyama", "url": "https://tea.example.org/higashiyama", "description": "Small rooms, early openings.", "position": 3}
    ]}}"""

    private val extract = """{"results": [
        {"url": "https://www.fixture.example/kyoto-temples", "title": "Kyoto's quiet temples at dawn", "content": "# Temples at dawn\n\nMost temples open their gates at six. Kiyomizu-dera is busiest from ten; before eight you share it with a few monks."},
        {"url": "https://blocked.example/x", "title": "", "content": "", "error": "Blocked: URL targets a private or internal network address"}
    ]}"""

    private val read = (40..52).joinToString("\n") { n ->
        val code = listOf(
            "class Notifier(private val channel: String) {", "    // Sends one alert per event", "    fun send(event: Event) {",
            "        val text = event.title.take(80)", "        if (text.isBlank()) return", "        post(channel, text)", "    }", "",
            "    private fun post(to: String, text: String) {", "        println(\"→ \$to: \$text\")", "    }", "}", "",
        )[n - 40]
        "${n.toString().padStart(6)}|$code"
    }

    private val rows = """{"items": [
        {"host": "alpha.fixture.example", "cpu": "12%", "memory": "1.2 GB", "up": true},
        {"host": "beta.fixture.example", "cpu": "71%", "memory": "3.8 GB", "up": true},
        {"host": "gamma.fixture.example", "cpu": "0%", "memory": "—", "up": false}
    ]}"""

    private val places = """
        Three cafés near the station:

        ```places
        {"title": "Coffee near the station", "places": [
          {"name": "Example Roasters", "area": "Old Town", "category": "Café", "why": "Quiet, good pour-over and a window bench.", "do": "Try the filter of the day", "cost": "$$", "directions": "5 min walk north", "lat": 48.2082, "lon": 16.3738, "website": "https://fixture.example/roasters"},
          {"name": "Second Cup", "area": "Riverside", "category": "Bakery café", "why": "Fresh pastries from seven.", "cost": "$", "lat": 48.2120, "lon": 16.3800},
          {"name": "Corner Kiosk", "area": "Market", "category": "Stand", "why": "Fast espresso on the way.", "cost": "$"}
        ]}
        ```
    """.trimIndent()

    private val picture: ByteArray by lazy { png(320, 200) { g, w, h ->
        g.color = Color(0x3B, 0x4C, 0x8C); g.fillRect(0, 0, w, h)
        g.color = Color(0xF3, 0xC2, 0x7E); g.fillOval(w / 2 - 40, h / 2 - 40, 80, 80)
    } }

    /** A plain map-like tile: a pale ground with a grid and a road, standing in for OpenStreetMap's. */
    private val tile: ByteArray by lazy { png(256, 256) { g, w, h ->
        g.color = Color(0xEC, 0xE8, 0xDF); g.fillRect(0, 0, w, h)
        g.color = Color(0xD6, 0xD0, 0xC4); for (i in 0..w step 32) { g.drawLine(i, 0, i, h); g.drawLine(0, i, w, i) }
        g.color = Color(0xFF, 0xFF, 0xFF); g.fillRect(0, 120, w, 14)
        g.color = Color(0xA8, 0xD0, 0xE6); g.fillRect(180, 0, 30, h)
    } }

    private fun png(w: Int, h: Int, draw: (java.awt.Graphics2D, Int, Int) -> Unit): ByteArray {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        draw(g, w, h)
        g.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
    }

    @Composable
    private fun Fakes(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalMediaLoader provides { _: String -> picture },
            LocalPlacesTiles5 provides { _: Int, _: Int, _: Int -> tile },
            LocalToolProgress5 provides mapOf("idx" to ToolProgress5(62, "Indexing 62 of 100 files")),
            LocalReplyFenceRenderers provides listOf(Places5FenceRenderer) + DefaultReplyFenceRenderers,
            content = content,
        )
    }

    private fun tool(id: String, name: String, input: String?, output: String?) =
        ToolActivity(id, name, input = input, output = output, completed = true, durationSeconds = 1.4)

    @Composable
    private fun ToolViews() {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // A running call with its progress, and one looking at two pictures (a gateway file and a web picture).
            LiveSteps(
                listOf(
                    ToolActivity("idx", "mcp_docs_index", detail = "Index the project's docs", running = true),
                    ToolActivity("vis", "vision_analyze", running = true, input = """{"image_url": "/srv/shots/screen.png", "question": "What app is this?"}"""),
                    ToolActivity("web", "vision_analyze", running = true, input = """{"image_url": "https://img.fixture.example/cat.jpg", "question": "Breed?"}"""),
                ),
                "live",
            )
            ToolDetailsContent(tool("s", "web_search", "kyoto temples early morning", search), "m")
            ReplySourcesChips5(ToolBodies5.turnSources(listOf(tool("s", "web_search", "q", search))), "m")
        }
    }

    @Composable
    private fun FileViews() {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ToolDetailsContent(tool("e", "web_extract", """{"urls": ["https://www.fixture.example/kyoto-temples"]}""", extract), "m")
            ToolDetailsContent(tool("r", "read_file", """{"path": "/srv/app/notify/Notifier.kt", "offset": 40}""", read), "m")
            ToolDetailsContent(tool("t", "mcp_fleet_status", null, rows), "m")
        }
    }

    @Composable
    private fun PlacesViews() {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MarkdownText(places)
            val parsed = Places5Format.parse("places", places.substringAfter("```places").substringBefore("```"))!!
            PlacesCardBody5(parsed, startWithMap = true)
        }
    }

    @Test
    fun toolViews() = listOf(true, false).forEach { dark ->
        val mode = if (dark) "night" else "dawn"
        listOf(
            magpieLunaSnapshot("rv5-tools-$mode", heightDp = 800, dark = dark) { Fakes { ToolViews() } },
            magpieLunaSnapshot("rv5-files-$mode", heightDp = 1100, dark = dark) { Fakes { FileViews() } },
            magpieLunaSnapshot("rv5-places-$mode", heightDp = 1050, dark = dark) { Fakes { PlacesViews() } },
        ).forEach { assertTrue(it.exists()) }
    }

    @Test
    fun coverScreen() = listOf(true, false).forEach { dark ->
        val mode = if (dark) "night" else "dawn"
        assertTrue(magpieLunaSnapshot("rv5-cover-tools-$mode", widthDp = 340, heightDp = 350, dark = dark) { Fakes { ToolViews() } }.exists())
        assertTrue(magpieLunaSnapshot("rv5-cover-places-$mode", widthDp = 340, heightDp = 350, dark = dark) { Fakes { PlacesViews() } }.exists())
    }
}
