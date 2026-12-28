package dev.hermeskotlin.ui.journey

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.journey.JourneyCommit
import dev.hermeskotlin.core.journey.JourneyNode
import dev.hermeskotlin.core.memorybots.DocumentVersions
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.ui.ResourceTest
import dev.hermeskotlin.ui.memorybots.journeyDocRef
import dev.hermeskotlin.ui.memorybots.journeySaveFlow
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MemoryCas86Test : ResourceTest() {
    private val gateway = GatewayUrl.parse("https://example.test")
    private val memory = JourneyNode("memory:memory:0:aaaaaaaaaaaa", "Notes", "memory", memorySource = "memory")
    private val profile = JourneyNode("memory:profile:1:bbbbbbbbbbbb", "Notes", "memory", memorySource = "profile")
    private val skill = JourneyNode("notes", "Notes")
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private val old = "a".repeat(64)
    private val newer = "b".repeat(64)
    private val anchor = "c".repeat(64)
    private val writes = mutableListOf<String>()
    private var read = ""
    private var status = HttpStatusCode.OK
    private var reply = """{"ok":true}"""
    private var afterFirstWrite: (() -> Unit)? = null
    private var block: CompletableDeferred<Unit>? = null
    private val started = CompletableDeferred<Unit>()

    private fun row(node: JourneyNode, revision: String = old, text: String = "first") =
        """{"id":"${node.id}","kind":"${node.kind}","content":"$text","ok":true,"revision":"$revision","anchor":"$anchor"}"""

    private fun TestScope.controller() = JourneyController(JourneyApi(createHttpClient(MockEngine(MockEngineConfig().apply {
        dispatcher = StandardTestDispatcher(testScheduler)
        addHandler { request ->
            when {
                request.url.encodedPath.endsWith("/graph") -> respond("""{"nodes":[]}""", HttpStatusCode.OK, headers)
                request.method == HttpMethod.Get -> {
                    if (block != null) {
                        started.complete(Unit)
                        block?.await()
                    }
                    respond(read, HttpStatusCode.OK, headers)
                }
                else -> {
                    writes += "${request.method.value} ${request.url.encodedPath}?${request.url.encodedQuery} ${request.body.toByteArray().decodeToString()}"
                    respond(reply, status, headers).also { if (writes.size == 1) afterFirstWrite?.invoke() }
                }
            }
        }
    }))), this).apply { load(gateway, "work") }

    @Test
    fun deleteAndArchivePinBothIdentityAndRevisionIncludingSameTextAndNoDowngrade() = runTest {
        val controller = controller()
        for (node in listOf(memory, profile, skill)) {
            val owner = controller.versionScope
            read = row(node)
            val snapshot = assertNotNull(controller.detail(node))
            read = row(node, newer)
            assertIs<JourneyCommit.Conflict>(controller.commit(node, owner, snapshot, null))
            read = """{"ok":true,"content":"first"}"""
            assertIs<JourneyCommit.Unsupported>(controller.commit(node, owner, snapshot, null))
            assertTrue(writes.isEmpty())
            read = row(node)
            status = HttpStatusCode.NotFound
            assertIs<JourneyCommit.Unsupported>(controller.commit(node, owner, snapshot, null))
            assertTrue(writes.single().startsWith("DELETE /api/learning/node/conditional?profile=work "))
            assertTrue(old in writes.single() && anchor in writes.single() && node.id in writes.single())
            writes.clear()
            status = HttpStatusCode.OK
            assertIs<JourneyCommit.Done>(controller.commit(node, owner, snapshot, null))
            assertEquals(1, writes.size)
            writes.clear()
        }
    }

    @Test
    fun lateConflictNeedsAnotherConfirmationAndOnlyTheConfirmedBaseBecomesHistory() = runTest {
        val controller = controller()
        val versions = DocumentVersions(InMemoryKeyValueStore())
        val flow = journeySaveFlow(skill, controller, versions) {}
        read = row(skill)
        val snapshot = assertNotNull(controller.detail(skill))
        val doc = assertNotNull(journeyDocRef(skill, controller))
        assertTrue(flow.request("first", "mine", snapshot))
        val initial = assertNotNull(flow.review)
        reply = """{"current":${row(skill, newer, "theirs")}}"""
        status = HttpStatusCode.Conflict
        assertFalse(flow.confirm(initial))
        assertFalse(flow.confirm(initial))
        assertEquals(1, writes.size)
        assertEquals("theirs", flow.review?.base)
        assertTrue(versions.list(doc).isEmpty())
        status = HttpStatusCode.OK
        reply = """{"ok":true}"""
        read = row(skill, newer, "theirs")
        assertTrue(flow.confirm())
        assertTrue(newer in writes.last())
        assertEquals(listOf("theirs"), versions.list(doc).map { it.text })
    }

    @Test
    fun oldUnavailableOrWrongSlotNeverAdoptsAnotherReviewAndCannotLoseTheDraft() = runTest {
        val controller = controller()
        val flow = journeySaveFlow(memory, controller, null) {}
        read = row(memory)
        val snapshot = assertNotNull(controller.detail(memory))
        flow.request("first", "mine", snapshot)
        for (bad in listOf("", "{}", row(profile), row(memory, "bad"), row(memory).replace(anchor, newer))) {
            read = bad
            assertFalse(flow.confirm())
            assertEquals("mine", flow.review?.draft)
            assertTrue(writes.isEmpty())
        }
        read = row(memory)
        status = HttpStatusCode.Conflict
        reply = """{"current":${row(profile, newer, "unrelated")}}"""
        assertFalse(flow.confirm())
        assertEquals("first", flow.review?.base)
        status = HttpStatusCode.OK
        reply = "{}"
        assertFalse(flow.confirm())
        assertEquals("mine", flow.review?.draft)
        assertTrue(writes.all { it.startsWith("PUT /api/learning/node/conditional?") && old in it })
    }

    @Test
    fun switchingAwayAndBackWhileCheckingStillInvalidatesTheTap() = runTest {
        val controller = controller()
        read = row(skill)
        val snapshot = assertNotNull(controller.detail(skill))
        val owner = controller.versionScope
        block = CompletableDeferred()
        val saving = async { controller.commit(skill, owner, snapshot, "mine") }
        started.await()
        controller.load(gateway, "other")
        controller.load(gateway, "work")
        block!!.complete(Unit)
        assertFalse(saving.await() is JourneyCommit.Done)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun closingOrChangingTheLiveChatCannotDowngradeToLegacySaveOrRemove() = runTest {
        val controller = controller()
        var active = true
        controller.load(gateway, "work") { active }
        read = row(memory)
        val snapshot = assertNotNull(controller.detail(memory))
        val owner = controller.versionScope
        assertIs<JourneyEditOutcome.Failed>(controller.save(memory, "mine"))
        assertIs<JourneyEditOutcome.Failed>(controller.delete(memory))
        active = false
        assertIs<JourneyCommit.Unchecked>(controller.commit(memory, owner, snapshot, "mine"))
        controller.close()
        active = true
        assertIs<JourneyCommit.Unchecked>(controller.commit(memory, owner, snapshot, null))
        assertTrue(writes.isEmpty())
    }

    @Test
    fun confirmationsDispatchedAtTheSameTimeCannotAcceptEachOthersRevision() = runTest {
        val controller = controller()
        val owner = controller.versionScope
        val newerId = memory.copy(id = "memory:memory:0:dddddddddddd")
        read = row(memory)
        val first = assertNotNull(controller.detail(memory))
        val second = assertNotNull(controller.detail(memory))
        block = CompletableDeferred()
        val a = async { controller.commit(memory, owner, first, "one") }
        val b = async { controller.commit(memory, owner, second, "two") }
        started.await()
        afterFirstWrite = {
            status = HttpStatusCode.Conflict
            reply = """{"current":${row(newerId, newer, "one")}}"""
        }
        block!!.complete(Unit)
        val results = listOf(a.await(), b.await())
        assertEquals(1, results.count { it is JourneyCommit.Done })
        assertEquals(newer, results.filterIsInstance<JourneyCommit.Conflict>().single().current?.revision)
        assertEquals(2, writes.size)
        assertTrue(writes.all { it.startsWith("PUT /api/learning/node/conditional?profile=work ") && old in it && anchor in it })
    }
}
