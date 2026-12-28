package dev.hermeskotlin.ui.journey

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.journey.JourneyNode
import dev.hermeskotlin.core.memorybots.DocumentVersions
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.ui.ResourceTest
import dev.hermeskotlin.ui.memorybots.DocSaveFlow
import dev.hermeskotlin.ui.memorybots.journeyDocRef
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MemoryJourney85Test : ResourceTest() {
    private val gateway = GatewayUrl.parse("https://example.test")
    private val node = JourneyNode("memory:profile:1:aaaaaaaaaaaa", "Tea", "memory", memorySource = "profile")
    private val skill = JourneyNode("notes", "Notes")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val mutations = mutableListOf<String>()
    private var read = """{"ok":true,"content":"Tea"}"""
    private var answer = """{"ok":true,"message":"saved"}"""
    private var graphs = 0
    private var gate: CompletableDeferred<Unit>? = null
    private val started = CompletableDeferred<Unit>()

    private fun TestScope.controller(): JourneyController {
        val engine = MockEngine(MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { request ->
                when {
                    request.url.encodedPath == "/api/learning/graph" -> {
                        graphs++
                        respond("""{"nodes":[]}""", HttpStatusCode.OK, json)
                    }
                    request.method == HttpMethod.Get -> {
                        started.complete(Unit)
                        gate?.await()
                        if (read.isEmpty()) respond("""{"detail":"stale"}""", HttpStatusCode.NotFound, json)
                        else respond(read, HttpStatusCode.OK, json)
                    }
                    else -> {
                        mutations += "${request.method.value} ${request.url.encodedPath}?${request.url.encodedQuery} ${request.body.toByteArray().decodeToString()}"
                        respond(answer, HttpStatusCode.OK, json)
                    }
                }
            }
        })
        return JourneyController(JourneyApi(createHttpClient(engine)), this).apply { load(gateway, "work") }
    }

    @Test
    fun missingStaleOrMismatchedDetailsMustNotAuthorizeAWritingReview() = runTest {
        val edits = controller()
        val versions = DocumentVersions(InMemoryKeyValueStore())
        val flow = DocSaveFlow({ journeyDocRef(node, edits) }, versions, { edits.current(node) }) {
            (edits.save(node, it) as? JourneyEditOutcome.Failed)?.message
        }
        flow.request("Tea", "Green tea")
        for (bad in listOf("", "{}", """{"ok":false,"content":"Tea"}""", """{"ok":true,"content":"Tea","id":"wrong"}""",
            """{"ok":true,"kind":"skill","content":"Tea"}""", """{"ok":true,"content":""}""")) {
            read = bad
            assertNull(edits.current(node), bad)
            assertFalse(flow.confirm())
            assertEquals("Green tea", flow.review?.draft)
            assertTrue(mutations.isEmpty())
        }
        read = """{"ok":true,"kind":"memory","content":"Tea"}"""
        assertTrue(flow.confirm())
        assertEquals("""PUT /api/learning/node?profile=work {"id":"memory:profile:1:aaaaaaaaaaaa","content":"Green tea","profile":"work"}""", mutations.single())
        assertEquals("Tea", versions.list(journeyDocRef(node, edits)!!).single().text)
    }

    @Test
    fun staleProfileDetailIsDroppedEvenIfTheNewProfileUsesTheSameId() = runTest {
        val edits = controller()
        gate = CompletableDeferred()
        val result = async { edits.detail(node) }
        started.await()
        edits.load(gateway, "home")
        gate!!.complete(Unit)
        assertNull(result.await())
    }

    @Test
    fun unsuccessfulAcknowledgementDoesNotCloseEditorOrRefreshAsSaved() = runTest {
        val edits = controller()
        answer = """{"ok":false,"message":"pinned"}"""
        assertEquals(JourneyEditOutcome.Failed("pinned"), edits.save(skill, "local"))
        answer = "{}"
        assertIs<JourneyEditOutcome.Failed>(edits.delete(skill))
        assertEquals(1, graphs)
    }

    @Test
    fun deleteAndArchiveCannotUseStaleOrUnverifiedContentOrAnotherOwner() = runTest {
        val edits = controller()
        val owner = edits.versionScope
        suspend fun remove(item: JourneyNode) = edits.deleteReviewed(item, "Tea", owner, "unavailable", "changed")
        read = """{"ok":true,"content":"Coffee"}"""
        assertEquals(JourneyEditOutcome.Failed("changed"), remove(node))
        assertEquals(JourneyEditOutcome.Failed("changed"), remove(skill))
        read = ""
        assertEquals(JourneyEditOutcome.Failed("unavailable"), remove(skill))
        read = """{"ok":true,"content":"Tea"}"""
        assertIs<JourneyEditOutcome.Done>(remove(skill))
        edits.load(gateway, "other")
        assertIs<JourneyEditOutcome.Failed>(remove(node))
        assertEquals("""DELETE /api/learning/node?profile=work {"id":"notes","profile":"work"}""", mutations.single())
    }
}
