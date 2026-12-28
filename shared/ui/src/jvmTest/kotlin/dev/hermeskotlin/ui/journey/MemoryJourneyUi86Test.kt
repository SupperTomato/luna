package dev.hermeskotlin.ui.journey

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MemoryJourneyUi86Test {
    private val gateway = GatewayUrl.parse("https://example.test")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val writes = CopyOnWriteArrayList<String>()
    private val anchor = "a".repeat(64)
    private val original = "b".repeat(64)
    private val current = "c".repeat(64)
    private val id = "memory:profile:1:aaaaaaaaaaaa"
    private val next = "memory:profile:1:bbbbbbbbbbbb"
    private fun detail(id: String, text: String, revision: String) =
        """{"ok":true,"kind":"memory","id":"$id","content":"$text","revision":"$revision","anchor":"$anchor"}"""

    private fun api(legacy: Boolean) = JourneyApi(createHttpClient(MockEngine { request ->
        assertEquals("work", request.url.parameters["profile"])
        val fresh = detail(next, "first\\nsecond\\ntheirs", current)
        when {
            request.url.encodedPath == "/api/learning/graph" -> respond(
                """{"nodes":[{"id":"$id","label":"Notes","kind":"memory","memorySource":"profile"}]}""", HttpStatusCode.OK, json,
            )
            request.method == HttpMethod.Get -> respond(
                when {
                    legacy -> """{"ok":true,"kind":"memory","content":"first","id":"$id"}"""
                    writes.isEmpty() -> detail(id, "first\\nsecond\\nthird", original)
                    else -> fresh
                }, HttpStatusCode.OK, json,
            )
            else -> {
                writes += "${request.method.value} ${request.url.encodedPath} ${request.body.toByteArray().decodeToString()}"
                if (writes.size == 1) respond("""{"detail":"changed","current":$fresh}""", HttpStatusCode.Conflict, json)
                else respond("""{"ok":true,"message":"Saved notes"}""", HttpStatusCode.OK, json)
            }
        }
    }))

    @Test
    fun conflictBetweenReadAndWriteShowsANewMergeReviewForTheNewFingerprint() = runDesktopComposeUiTest(width = 360, height = 740) {
        val api = api(false)
        setContent {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                HermesTheme(ColorScheme.Dark) {
                    val scope = rememberCoroutineScope()
                    val controller = remember { JourneyController(api, scope) }
                    JourneySheet(true, controller, { controller.load(gateway, "work") }, {})
                }
            }
        }
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Notes").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Notes").performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("second", substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Edit").performClick()
        onNodeWithContentDescription("Text of Notes").performTextReplacement("mine\nsecond\nthird")
        onNodeWithText("Save").performClick()
        onAllNodesWithText("Save").let { it[it.fetchSemanticsNodes().lastIndex].performClick() }
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Merge changes").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(writes.single().startsWith("PUT /api/learning/node/conditional "))
        assertTrue(original in writes.single() && id in writes.single())
        onNodeWithText("Merge changes").assertIsDisplayed().performClick()
        assertEquals(1, writes.size)
        onAllNodesWithText("Save").let { it[it.fetchSemanticsNodes().lastIndex].performClick() }
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Saved notes").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(2, writes.size)
        assertTrue(current in writes.last() && next in writes.last() && "mine\\nsecond\\ntheirs" in writes.last())
    }

    @Test
    fun oldHostStillShowsTheDocumentButNeverOffersAnUnguardedDelete() = runDesktopComposeUiTest(width = 360, height = 640) {
        val api = api(true)
        setContent {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                HermesTheme(ColorScheme.Light) {
                    val scope = rememberCoroutineScope()
                    val controller = remember { JourneyController(api, scope) }
                    JourneySheet(true, controller, { controller.load(gateway, "work") }, {})
                }
            }
        }
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Notes").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Notes").performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("first").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Update the gateway", substring = true).assertIsDisplayed()
        onNodeWithContentDescription("Delete").assertDoesNotExist()
        onNodeWithContentDescription("Edit").performClick()
        onNodeWithText("Save").assertIsNotEnabled()
        assertTrue(writes.isEmpty())
    }

    @Test
    fun archiveAfterAConcurrentSkillChangeDoesNotDismissThePageOrRetryDelete() = runDesktopComposeUiTest(width = 360, height = 640) {
        val api = JourneyApi(createHttpClient(MockEngine { request ->
            when {
                request.url.encodedPath.endsWith("/graph") -> respond(
                    """{"nodes":[{"id":"notes","label":"Notes","kind":"skill"}]}""", HttpStatusCode.OK, json,
                )
                request.method == HttpMethod.Get -> respond(
                    """{"ok":true,"kind":"skill","id":"notes","content":"first","revision":"$original","anchor":"$anchor"}""",
                    HttpStatusCode.OK, json,
                )
                else -> {
                    writes += "${request.method.value} ${request.url.encodedPath} ${request.body.toByteArray().decodeToString()}"
                    respond("""{"detail":"changed"}""", HttpStatusCode.Conflict, json)
                }
            }
        }))
        setContent {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                HermesTheme(ColorScheme.Light) {
                    val scope = rememberCoroutineScope()
                    val controller = remember { JourneyController(api, scope) }
                    JourneySheet(true, controller, { controller.load(gateway, "work") }, {})
                }
            }
        }
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Notes").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Notes").performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("first").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Archive").performClick()
        assertTrue(writes.isEmpty())
        onNodeWithText("Archive").performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Nothing was removed", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(writes.single().startsWith("DELETE /api/learning/node/conditional "))
        assertTrue(original in writes.single() && anchor in writes.single())
        onNodeWithText("first").assertIsDisplayed()
    }

    @Test
    fun deleteFromUserFileChecksThePromptAndOnlySendsItsReviewedRevision() = runDesktopComposeUiTest(width = 360, height = 680) {
        val api = api(false)
        setContent {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                HermesTheme(ColorScheme.Dark) {
                    val scope = rememberCoroutineScope()
                    val controller = remember { JourneyController(api, scope) }
                    JourneySheet(true, controller, { controller.load(gateway, "work") }, {})
                }
            }
        }
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Notes").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Notes").performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("second", substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Delete").performClick()
        onNodeWithText("Delete this memory?").assertIsDisplayed()
        onNodeWithText("Cancel").performClick()
        assertTrue(writes.isEmpty())
        onNodeWithContentDescription("Delete").performClick()
        onNodeWithText("Delete").performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodesWithText("Nothing was removed", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(writes.single().startsWith("DELETE /api/learning/node/conditional "))
        assertTrue(original in writes.single() && anchor in writes.single() && id in writes.single())
        assertTrue("content" !in writes.single())
    }
}
