package dev.hermeskotlin.core.sessions

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.rpc.RpcTimeoutException
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.isCall
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StoredBranch85Test {
    private val parent = SessionSummary("tip", title = "Notes", parentSessionId = "earlier", lineageIds = listOf("root", "tip"), cwd = "/work")
    private val copied = """{"session_id":"live-child","stored_session_id":"copy","messages_omitted":true,"message_count":4,"info":{}}"""
    private val attached = """{"session_id":"owner","stored_session_id":"owner","subscription_id":"sub","revision":6,"execution_generation":3}"""
    private val receipt = """{"session_id":"owner","operation":"branch","branched_session_id":"copy","copied_messages":4}"""

    private suspend fun FakeGateway.connect(authority: Boolean = false): ConnectionState.Connected {
        ready = { event("gateway.ready", payload = """{"session_authority":$authority}""") }
        return start().state.value as ConnectionState.Connected
    }

    private fun FakeGateway.child(profile: String?) {
        http = { request ->
            assertEquals(FakeGateway.URL.host, request.url.host)
            assertEquals("/api/sessions/copy", request.url.encodedPath)
            assertEquals(profile, request.url.parameters["profile"])
            json("""{"id":"copy","title":"Notes #2","message_count":4}""")
        }
    }

    private val FakeGateway.calls get() = sent.filterNot { it.isCall("client.capabilities") }
    private val FakeGateway.methods get() = calls.map { it.getValue("method").jsonPrimitive.content }

    @Test
    fun copiesTheSelectedStoredTipOnItsProfileAndVerifiesTheStoredChildNotItsLiveHandle() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { copied }
        fake.child("work")
        val child = SessionsApi(fake.client).branchStored(fake.connect(), "work", parent)

        assertEquals("copy", assertNotNull(child).id)
        assertEquals("Notes #2", child.title)
        assertEquals(listOf("session.branch_stored"), fake.methods)
        val call = fake.calls.single()
        assertEquals(setOf("parent_session_id", "profile", "source", "cwd", "idempotency_key"), call.getValue("params").jsonObject.keys)
        assertEquals("tip", call.param("parent_session_id"))
        assertEquals("work", call.param("profile"))
        assertEquals("desktop", call.param("source"))
        assertEquals("/work", call.param("cwd"))
        assertTrue(!call.param("idempotency_key").isNullOrBlank())
    }

    @Test
    fun aBackendWithoutBranchStoredGetsNoEmptyCreateOrPrompt() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { it.error(-32601, "unknown method: session.branch_stored") }
        val socket = fake.connect()
        val error = assertFailsWith<RpcException> { SessionsApi(fake.client).branchStored(socket, null, SessionSummary("tip")) }
        assertEquals(-32601, error.code)
        assertEquals(listOf("session.branch_stored"), fake.methods)
        assertNull(fake.calls.single().param("profile"))
        assertNull(fake.calls.single().param("cwd"))
    }

    @Test
    fun retriesOnlyAnExplicitUnknownKeyRefusalWithoutThatKey() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = {
            if (it.param("idempotency_key") != null) it.error(4000, "invalid params for session.branch_stored: idempotency_key: Extra inputs are not permitted")
            else copied
        }
        fake.child(null)
        val child = SessionsApi(fake.client).branchStored(fake.connect(), null, parent)
        assertEquals("copy", child?.id)
        assertEquals(listOf("session.branch_stored", "session.branch_stored"), fake.methods)
        assertEquals(fake.calls.first().getValue("params").jsonObject - "idempotency_key", fake.calls.last().getValue("params").jsonObject.toMap())
    }

    @Test
    fun aLostKeylessWriteCannotBeSafelyRepeated() = runTest {
        val fake = FakeGateway(backgroundScope)
        val api = SessionsApi(fake.client)
        val socket = fake.connect()
        val attempt = StoredBranchAttempt(socket, null, parent)
        fake.answer = {
            if (it.param("idempotency_key") != null) it.error(4000, "invalid params for session.branch_stored: idempotency_key: unknown")
            else null
        }
        assertFailsWith<RpcTimeoutException> { api.branchStored(socket, null, parent, attempt) }
        assertNull(api.branchStored(socket, null, parent, attempt))
        assertEquals(2, fake.calls.size)
        assertNull(fake.calls.last().param("idempotency_key"))
    }

    @Test
    fun aManualRetryReusesTheKeyAfterTimeoutAndOnlyReadsAfterALostLookup() = runTest {
        val fake = FakeGateway(backgroundScope)
        val api = SessionsApi(fake.client)
        val socket = fake.connect()
        val attempt = StoredBranchAttempt(socket, null, parent)
        fake.answer = { null }
        assertFailsWith<RpcTimeoutException> { api.branchStored(socket, null, parent, attempt) }
        assertEquals(listOf("session.branch_stored"), fake.methods)
        val key = assertNotNull(fake.calls.single().param("idempotency_key"))

        fake.answer = { copied }
        fake.http = { json("{}", HttpStatusCode.NotFound) }
        assertNull(api.branchStored(socket, null, parent.copy(title = "Renamed"), attempt))
        assertEquals(listOf(key, key), fake.calls.map { it.param("idempotency_key") })
        fake.child(null)
        assertEquals("copy", api.branchStored(socket, null, parent, attempt)?.id)
        assertEquals(2, fake.calls.size)

        assertEquals("copy", api.branchStored(socket, null, parent)?.id)
        assertNotEquals(key, fake.calls.last().param("idempotency_key"))
    }

    @Test
    fun aManualAuthorityRetryKeepsTheLastSentFencesAndCannotFollowADifferentOwnerOrRoute() = runTest {
        val fake = FakeGateway(backgroundScope)
        val api = SessionsApi(fake.client)
        val socket = fake.connect(authority = true)
        val attempt = StoredBranchAttempt(socket, null, parent)
        var snapshot = attached
        var resumeFailed = false
        var answer: String? = null
        fake.answer = { call ->
            when (call.method) {
                "session.resume" -> if (resumeFailed) call.error(5000) else snapshot
                "session.mutate" -> answer
                else -> "{}"
            }
        }
        assertFailsWith<RpcTimeoutException> { api.branchStored(socket, null, parent, attempt) }
        val original = fake.sent("session.mutate").single()
        val sent = original.getValue("params")
        assertEquals(1, fake.sent("session.detach").size)

        assertNull(api.branchStored(socket, "work", parent, attempt))
        assertNull(api.branchStored(socket, null, parent.copy(id = "root"), attempt))
        assertEquals(1, fake.sent("session.resume").size)
        answer = receipt
        resumeFailed = true
        assertNull(api.branchStored(socket, null, parent, attempt))
        resumeFailed = false
        snapshot = attached.replace("owner", "different")
        assertNull(api.branchStored(socket, null, parent, attempt))
        snapshot = attached.dropLast(1) + """, "info":{"profile_name":"other"}}"""
        assertNull(api.branchStored(socket, null, parent, attempt))
        assertEquals(1, fake.sent("session.mutate").size)

        fake.child(null)
        snapshot = attached.replace(":6", ":12").replace(":3", ":8")
        assertEquals("copy", api.branchStored(socket, null, parent, attempt)?.id)
        assertEquals(listOf(sent, sent), fake.sent("session.mutate").map { it.getValue("params") })
        assertEquals(4, fake.sent("session.detach").size)
        assertEquals("copy", api.branchStored(socket, null, parent)?.id)
        assertNotEquals(original.param("request_id"), fake.sent("session.mutate").last().param("request_id"))
    }

    @Test
    fun neverOpensTheParentARuntimeOrAnUnverifiedCopy() = runTest {
        val fake = FakeGateway(backgroundScope)
        val api = SessionsApi(fake.client)
        val socket = fake.connect()
        val reads = mutableListOf<String>()
        fake.http = { request ->
            reads += request.url.encodedPath
            json("""{"id":"other"}""")
        }
        for (result in listOf("{}", """{"session_id":"live"}""", """{"stored_session_id":" "}""", """{"stored_session_id":7}""",
            """{"stored_session_id":"tip"}""", """{"stored_session_id":"root"}""", copied)) {
            fake.answer = { result }
            assertNull(api.branchStored(socket, null, parent))
        }
        assertEquals(listOf("/api/sessions/copy"), reads)
        // Legacy seeding is best effort: a runtime can exist without a persisted row.
        fake.http = { json("{}", HttpStatusCode.NotFound) }
        assertNull(api.branchStored(socket, null, parent))
        assertTrue(fake.methods.all { it == "session.branch_stored" })
    }

    @Test
    fun theCopyMustBelongToTheRequestedParentAndProfileAndHaveSavedContent() = runTest {
        val fake = FakeGateway(backgroundScope)
        val api = SessionsApi(fake.client)
        val socket = fake.connect()
        fake.answer = { copied }
        for (row in listOf(
            """{"id":"copy","profile":"another"}""",
            """{"id":"copy","parent_session_id":"different"}""",
            """{"id":"copy","message_count":0}""",
        )) {
            fake.http = { json(row) }
            assertNull(api.branchStored(socket, "work", parent))
        }
        // An implicit launch profile isn't necessarily called default. Check its stamp when both sides supply one.
        fake.answer = { copied.replace("{}", """{"profile_name":"launch"}""") }
        fake.http = { json("""{"id":"copy","profile":"another"}""") }
        assertNull(api.branchStored(socket, null, parent))
        fake.http = { json("""{"id":"copy","profile":"launch","parent_session_id":"tip","message_count":4}""") }
        assertNull(api.branchStored(socket, "other", parent))
        assertEquals("copy", api.branchStored(socket, null, parent)?.id)
    }

    @Test
    fun onAuthorityResolvesTheSegmentWithoutHistoryFencesTheOwnerAndReleasesOnlyItsSubscription() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { call ->
            when (call.method) {
                "session.resume" -> attached
                "session.mutate" -> receipt
                else -> "{}"
            }
        }
        fake.child("work")
        val child = SessionsApi(fake.client).branchStored(fake.connect(authority = true), "work", parent)
        assertEquals("copy", child?.id)
        assertEquals(listOf("session.resume", "session.mutate", "session.detach"), fake.methods)
        val (resume, mutate, detach) = fake.calls
        assertEquals("tip", resume.param("session_id"))
        assertEquals("true", resume.param("omit_messages"))
        assertEquals("true", resume.param("defer_history"))
        assertTrue(fake.calls.all { it.param("profile") == "work" })
        assertEquals("owner", mutate.param("session_id"))
        assertEquals("branch", mutate.param("operation"))
        assertEquals(JsonObject(emptyMap()), mutate.getValue("params").jsonObject["payload"])
        assertEquals("6", mutate.param("expected_revision"))
        assertEquals("3", mutate.param("expected_generation"))
        assertTrue(!mutate.param("request_id").isNullOrBlank())
        assertEquals("owner", detach.param("session_id"))
        assertEquals("sub", detach.param("subscription_id"))
    }

    @Test
    fun onlyFreshFencesOnAnExplicitRefusalCanRetryAndOnlyOnce() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { call ->
            when (call.method) {
                "session.resume" -> attached
                "session.mutate" -> """{"jsonrpc":"2.0","id":${call.id},"error":{"code":4001,"message":"conflict","data":{"reason":"revision_conflict","revision":9,"execution_generation":5}}}"""
                else -> "{}"
            }
        }
        val socket = fake.connect(authority = true)
        assertFailsWith<RpcException> { SessionsApi(fake.client).branchStored(socket, null, parent) }
        val attempts = fake.sent("session.mutate")
        assertEquals(2, attempts.size)
        assertEquals("9", attempts.last().param("expected_revision"))
        assertEquals("5", attempts.last().param("expected_generation"))
        assertTrue(attempts.first().param("request_id") != attempts.last().param("request_id"))
        assertEquals(1, fake.sent("session.detach").size)
    }

    @Test
    fun losingTheAnswerAfterAnExplicitFenceRefusalKeepsTheReplacementRequest() = runTest {
        val fake = FakeGateway(backgroundScope)
        val api = SessionsApi(fake.client)
        val socket = fake.connect(authority = true)
        val attempt = StoredBranchAttempt(socket, "work", parent)
        var writes = 0
        fake.answer = { call ->
            when (call.method) {
                "session.resume" -> attached
                "session.mutate" -> when (++writes) {
                    1 -> """{"jsonrpc":"2.0","id":${call.id},"error":{"code":4001,"message":"conflict","data":{"reason":"revision_conflict","revision":9,"execution_generation":5}}}"""
                    2 -> null
                    else -> receipt
                }
                else -> "{}"
            }
        }
        assertFailsWith<RpcTimeoutException> { api.branchStored(socket, "work", parent, attempt) }
        assertEquals(2, writes)
        fake.child("work")
        assertEquals("copy", api.branchStored(socket, "work", parent, attempt)?.id)
        val requests = fake.sent("session.mutate").map { it.getValue("params") }
        assertEquals(3, requests.size)
        assertNotEquals(requests[0], requests[1])
        assertEquals(requests[1], requests[2])
    }

    @Test
    fun neverMutatesOnMissingFencesOrWrongProfile() = runTest {
        val fake = FakeGateway(backgroundScope)
        val socket = fake.connect(authority = true)
        for (snapshot in listOf(attached.replace("\"revision\":6,", ""), attached.dropLast(1) + """, "info":{"profile_name":"other"}}""")) {
            fake.answer = { if (it.method == "session.resume") snapshot else "{}" }
            assertNull(SessionsApi(fake.client).branchStored(socket, "work", parent))
        }
        assertTrue(fake.sent("session.mutate").isEmpty())
        assertEquals(2, fake.sent("session.detach").size)
    }

    @Test
    fun aRefusalDoesNotDetachAnAlreadyOpenChatOrFallThroughToLegacy() = runTest {
        val fake = FakeGateway(backgroundScope)
        fake.answer = { if (it.method == "session.resume") attached else it.error(4001, "session_busy", "session_busy") }
        val socket = fake.connect(authority = true)
        socket.client.request("session.resume", buildJsonObject { put("session_id", "owner"); put("profile", "work") })
        val error = assertFailsWith<RpcException> { SessionsApi(fake.client).branchStored(socket, "work", parent) }
        assertEquals("session_busy", error.reason)
        assertEquals(listOf("session.resume", "session.resume", "session.mutate"), fake.methods)
        assertEquals("sub", socket.client.subscriptionOf("owner"))
    }

    @Test
    fun implicitLaunchProfileDoesNotBorrowOrReplaceAnOpenChatsRoute() = runTest {
        val fake = FakeGateway(backgroundScope)
        val socket = fake.connect(authority = true)
        fake.answer = { """{"session_id":"owner","subscription_id":"other-sub"}""" }
        socket.client.request("session.resume", buildJsonObject { put("session_id", "owner"); put("profile", "other") })
        fake.answer = { call ->
            when (call.method) {
                "session.resume" -> attached.dropLast(1) + """, "info":{"profile_name":"launch"}}"""
                "session.mutate" -> receipt
                else -> "{}"
            }
        }
        fake.child(null)
        assertEquals("copy", SessionsApi(fake.client).branchStored(socket, null, SessionSummary("owner"))?.id)
        assertNull(fake.sent("session.resume").last().param("profile"))
        assertEquals("launch", fake.sent("session.mutate").single().param("profile"))
        assertEquals("launch", fake.sent("session.detach").single().param("profile"))
        assertEquals("other-sub", socket.client.subscriptionOf("owner"))
    }
}
