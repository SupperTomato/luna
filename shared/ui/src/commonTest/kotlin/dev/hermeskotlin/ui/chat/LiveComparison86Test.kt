package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.ModelsApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private val first = ModelOption("studio/small", "one")
private val second = ModelOption("studio/small", "two")

private fun JsonObject.field(key: String) = this[key]?.jsonPrimitive?.content

internal class ComparisonFakeTransport(val authority: Boolean) : RpcTransport {
    private val frames = Channel<String>(Channel.UNLIMITED).apply {
        trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{"session_authority":$authority}}}""")
    }
    override val incoming = frames.receiveAsFlow()
    private val sent = mutableListOf<JsonObject>()
    fun calls(method: String) = sent.filter { it.field("method") == method }.map { it.getValue("params").jsonObject }
    var create: (Int, String) -> String = { _, reply -> reply }
    var afterCreate: (Int) -> Unit = {}
    var early = false
    var hold = false
    var refuse: String? = null
    fun event(sid: String, payload: String, type: String = "message.complete", admission: String? = "a-$sid") {
        val ticket = if (authority && admission != null) """"admission_id":"$admission","execution_generation":1,""" else ""
        frames.trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"$type","session_id":"$sid",$ticket"payload":$payload}}""")
    }
    override suspend fun send(text: String) {
        val call = Json.parseToJsonElement(text).jsonObject
        sent += call
        val id = call["id"] ?: return
        val params = call.getValue("params").jsonObject
        val result = when (call.field("method")) {
            "model.options" -> """{"providers":[{"slug":"one","models":["studio/small"]},{"slug":"two","models":["studio/small"]},{"slug":"other","models":["large"],"authenticated":false}]}"""
            "session.create" -> {
                val n = calls("session.create").size
                val stored = if (authority) "h$n" else "stored$n"
                val data = create(n, """{"session_id":"h$n","stored_session_id":"$stored","subscription_id":"s$n","running":false,"pending":[],"prompts":[],"message_count":0,"messages":[],"info":{"profile_name":"work","model":"studio/small","provider":${params["provider"]}}}""")
                afterCreate(n)
                data
            }
            "prompt.submit" -> {
                val sid = params.field("session_id")!!
                if (hold) return
                if (sid == refuse) {
                    frames.send("""{"jsonrpc":"2.0","id":$id,"error":{"code":402,"message":"private diagnostic","data":{"reason":"billing"}}}""")
                    return
                }
                if (early) event(sid, """{"status":"complete","text":"/compare this is just text"}""")
                if (authority) """{"status":"started","admission_id":"a-$sid","execution_generation":1}""" else """{"status":"streaming"}"""
            }
            else -> "{}"
        }
        frames.send("""{"jsonrpc":"2.0","id":$id,"result":$result}""")
    }
    override suspend fun close(code: Short, reason: String) { frames.close() }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class ComparisonFixture(val scope: TestScope, authority: Boolean) {
    val socket = ComparisonFakeTransport(authority)
    val client = createHttpClient(MockEngine(MockEngineConfig().apply {
        dispatcher = StandardTestDispatcher(scope.testScheduler)
        addHandler { req ->
            val data = when (req.url.encodedPath) {
                "/api/auth/ws-ticket" -> """{"ticket":"T","ttl_seconds":30}"""
                else -> """{"session_id":"normal","messages":[{"id":1,"role":"user","content":"Earlier"},{"id":2,"role":"assistant","content":"Original"}]}"""
            }
            respond(data, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
    }))
    val connection = GatewayConnection(AuthApi(client, PersistentCookiesStorage(InMemoryKeyValueStore())), { _, _ -> socket }, scope.backgroundScope)
    val url = GatewayUrl.parse("https://gateway.example.test")
    val chats = ChatHost(connection, SessionsApi(client), scope.backgroundScope)
    lateinit var chat: ChatSession
    var owner: ChatSession? = null
    val host = LiveComparisons(connection, ModelsApi(connection), scope.backgroundScope, chats) {
        owner?.takeIf { it === chats.session.value && it.ownerVersion == chats.ownerVersion.value }
    }
    lateinit var panel: LiveComparison
    suspend fun start() {
        connection.start(url)
        connection.state.first { it is ConnectionState.Connected }
        chat = chats.open(url, "normal", null, profile = "work")
        owner = chat
        chat.state.first { it.historyLoaded }
        scope.runCurrent()
        host.open(chat, "Question")
        scope.runCurrent()
        panel = assertNotNull(host.panel)
    }
    fun send() {
        panel.select(0, first)
        panel.select(1, second)
        panel.review()
        val approval = assertNotNull(panel.pending)
        panel.approve(approval)
        panel.approve(approval)
        scope.runCurrent()
    }
    fun stop() {
        host.close()
        chats.close()
        connection.stop()
        client.close()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LiveComparison86Test {
    @Test fun exactPaidPicksOnlyAfterConfirmationAndNoRecursiveSendOrMainChatChange() = runTest {
        val f = ComparisonFixture(this, false)
        f.start()
        val before = f.chat.state.value
        val panel = f.panel
        panel.select(0, first)
        panel.select(1, ModelOption("large", "other"))
        panel.review()
        assertNull(panel.pending)
        panel.select(1, first.copy(price = "Free"))
        panel.review()
        assertNull(panel.pending)
        panel.select(1, second)
        panel.review()
        val refused = assertNotNull(panel.pending)
        assertEquals(listOf(first, second), refused.routes)
        panel.back()
        panel.review()
        val accepted = assertNotNull(panel.pending)
        panel.approve(refused)
        assertSame(accepted, panel.pending)
        runCurrent()
        assertTrue(f.socket.calls("session.create").isEmpty())
        f.socket.early = true
        panel.approve(accepted)
        panel.approve(accepted)
        runCurrent()
        val created = f.socket.calls("session.create")
        assertEquals(listOf("one", "two"), created.map { it.field("provider") })
        assertTrue(created.all { it.field("model") == first.id && it.field("profile") == "work" && it.field("hidden") == "true" && "messages" !in it })
        val submits = f.socket.calls("prompt.submit")
        assertEquals(listOf("h1", "h2"), submits.map { it.field("session_id") })
        assertTrue(submits.all { it.field("text") == "Question" && it.field("profile") == "work" && "submission_id" !in it && "attachments" !in it })
        assertTrue(panel.answers.all { it.phase == ComparisonPhase.Complete && it.text.startsWith("/compare") })
        assertTrue(f.socket.calls("config.set").isEmpty() && f.socket.calls("session.mutate").isEmpty())
        assertEquals(before, f.chat.state.value)
        assertEquals("Original", f.chat.state.value.messages.filterIsInstance<ChatMessage.Assistant>().single().text)
        f.stop()
    }

    @Test fun oneFailureKeepsItsSiblingAndOnlyTheFailedSideMayRetryAfterAnotherYes() = runTest {
        val f = ComparisonFixture(this, true)
        f.start()
        f.send()
        val p = f.panel
        val s = f.socket
        s.event("h2", """{"text":"wrong"}""", admission = "different")
        s.event("h2", """{"admission_id":"wrong","text":"not this input"}""")
        s.event("h2", """{"text":"unmarked"}""", admission = null)
        s.event("unexpected", """{"text":"foreign"}""")
        s.event("h1", """{"text":"part"}""", type = "message.delta")
        s.event("h2", """{"text":"B","status":"complete","usage":{"model":"fallback","provider":"three"}}""")
        runCurrent()
        assertEquals("part", p.answers[0].text)
        assertEquals("fallback", p.answers[1].model)
        assertEquals("B", p.answers[1].text)
        s.event("h1", """{"status":"error","error":"private diagnostic","error_surface":{"code":"auth"}}""")
        runCurrent()
        assertEquals(ComparisonPhase.Failed, p.answers[0].phase)
        assertEquals("part", p.answers[0].text)
        p.review(1)
        assertNull(p.pending)
        p.review(0)
        val retry = assertNotNull(p.pending)
        assertEquals(listOf(first), retry.routes)
        assertEquals(2, s.calls("prompt.submit").size)
        p.approve(retry)
        p.approve(retry)
        runCurrent()
        s.event("h1", """{"text":"stale"}""")
        s.event("h3", """{"text":"A","status":"complete"}""")
        runCurrent()
        assertEquals(listOf("A", "B"), p.answers.map { it.text })
        assertEquals(listOf("one", "two", "one"), s.calls("session.create").map { it.field("provider") })
        val submits = s.calls("prompt.submit")
        assertEquals(3, submits.mapNotNull { it.field("submission_id") }.distinct().size)
        assertTrue(submits.all { it.field("profile") == "work" && it.field("text") == "Question" })
        assertEquals(setOf("s1", "s2", "s3"), s.calls("session.detach").map { it.field("subscription_id") }.toSet())
        assertTrue(s.calls("session.delete").isEmpty() && s.calls("session.close").isEmpty())
        f.stop()
    }

    @Test fun cancellationUsesTheExactAdmissionAndTimeoutDoesNotResend() = runTest {
        val f = ComparisonFixture(this, true)
        f.start()
        f.send()
        f.panel.cancel(0)
        runCurrent()
        assertEquals("a-h1", f.socket.calls("prompt.cancel").single().field("admission_id"))
        f.socket.event("h1", """{"text":"late","status":"complete"}""")
        advanceTimeBy(180_000)
        runCurrent()
        assertEquals(listOf(ComparisonPhase.Stopped, ComparisonPhase.TimedOut), f.panel.answers.map { it.phase })
        assertTrue(f.panel.answers.all { it.text.isEmpty() })
        assertEquals(2, f.socket.calls("prompt.submit").size)
        assertEquals(2, f.socket.calls("session.detach").size)
        f.stop()
    }

    @Test fun closingWhileAwaitingReceiptCancelsByInputAndDropsLateUpdates() = runTest {
        val f = ComparisonFixture(this, true)
        f.start()
        f.socket.hold = true
        f.send()
        f.host.close()
        runCurrent()
        assertNull(f.host.panel)
        assertEquals(2, f.socket.calls("prompt.cancel").size)
        assertEquals(f.socket.calls("prompt.submit").map { it.field("submission_id") }.toSet(), f.socket.calls("prompt.cancel").map { it.field("input_id") }.toSet())
        f.stop()
    }

    @Test fun reusedOrForeignSessionsNeverReceivePromptsOrCleanupOfTheMainChat() = runTest {
        val f = ComparisonFixture(this, false)
        f.start()
        f.socket.create = { n, data -> if (n == 1) data.replace("stored1", "normal") else data.replace("work", "other") }
        f.send()
        assertTrue(f.socket.calls("prompt.submit").isEmpty())
        assertTrue(f.socket.calls("session.delete").isEmpty())
        assertFalse(f.socket.calls("session.interrupt").any { it.field("session_id") == "normal" })
        assertTrue(f.panel.answers.all { it.phase == ComparisonPhase.Unverified })
        f.stop()
    }

    @Test fun duplicateHiddenSessionAndIgnoredRouteFailClosed() = runTest {
        val f = ComparisonFixture(this, false)
        f.start()
        f.socket.create = { n, data -> if (n == 1) data else data.replace("h2", "h1") }
        f.send()
        assertEquals(1, f.socket.calls("prompt.submit").size)
        assertEquals(ComparisonPhase.Unverified, f.panel.answers[1].phase)
        f.panel.cancel(0)
        runCurrent()
        assertEquals("h1", f.socket.calls("session.interrupt").single().field("session_id"))
        f.socket.create = { _, data -> data.replace("studio/small", "default") }
        f.panel.review(1)
        f.panel.approve(assertNotNull(f.panel.pending))
        runCurrent()
        assertEquals(1, f.socket.calls("prompt.submit").size)
        f.stop()
    }

    @Test fun noToolsNoFollowUpsAndOversizedOutputIsBounded() = runTest {
        val f = ComparisonFixture(this, true)
        f.start()
        f.send()
        f.socket.event("h1", """{"prompt_id":"approval"}""", type = "approval.request")
        f.socket.event("h2", """{"text":"${"x".repeat(80_000)}"}""", type = "message.delta")
        runCurrent()
        assertEquals(listOf(ComparisonPhase.Blocked, ComparisonPhase.TooLarge), f.panel.answers.map { it.phase })
        assertEquals(64_000, f.panel.answers[1].text.length)
        assertTrue(f.socket.calls("approval.respond").isEmpty())
        assertEquals(2, f.socket.calls("prompt.cancel").size)
        assertTrue(f.socket.calls("session.create").all { it["toolsets"].toString() == "[]" && it.field("max_turns") == "1" })
        assertEquals(2, f.socket.calls("prompt.submit").size)
        f.stop()
    }

    @Test fun aSwitchBetweenCreateAndSubmitOrBeforeApprovalCannotSend() = runTest {
        val f = ComparisonFixture(this, false)
        f.start()
        f.socket.afterCreate = { f.owner = null }
        f.send()
        assertTrue(f.socket.calls("prompt.submit").isEmpty())
        f.stop()
        val g = ComparisonFixture(this, true)
        g.start()
        g.panel.select(0, first)
        g.panel.select(1, second)
        g.panel.review()
        val stale = assertNotNull(g.panel.pending)
        g.connection.stop()
        g.panel.approve(stale)
        runCurrent()
        assertTrue(g.socket.calls("session.create").isEmpty())
        assertNull(g.host.panel)
        g.stop()
    }

    @Test fun refusalDoesNotTriggerFallbackAndStoppedSideNeedsFreshConsent() = runTest {
        val f = ComparisonFixture(this, true)
        f.start()
        f.socket.refuse = "h1"
        f.send()
        assertEquals(ComparisonPhase.Failed, f.panel.answers[0].phase)
        assertEquals("", f.panel.answers[0].text)
        f.panel.cancel(1)
        runCurrent()
        f.panel.review(1)
        val refused = assertNotNull(f.panel.pending)
        f.panel.back()
        f.panel.approve(refused)
        runCurrent()
        assertEquals(2, f.socket.calls("prompt.submit").size)
        f.panel.review(1)
        f.panel.approve(assertNotNull(f.panel.pending))
        runCurrent()
        f.socket.event("h3", """{"admission_id":"a-h3","status":"complete","text":"accepted"}""", admission = null)
        runCurrent()
        assertEquals(listOf("", "accepted"), f.panel.answers.map { it.text })
        assertEquals(listOf("one", "two", "two"), f.socket.calls("session.create").map { it.field("provider") })
        assertEquals(3, f.socket.calls("prompt.submit").size)
        f.stop()
    }

    @Test fun editedBlankAndOversizedQuestionsCannotUseOldConsent() = runTest {
        val f = ComparisonFixture(this, false)
        f.start()
        val p = f.panel
        p.select(0, first)
        p.select(1, second)
        p.review()
        val consent = assertNotNull(p.pending)
        p.question.setTextAndPlaceCursorAtEnd("Different")
        p.approve(consent)
        for (invalid in listOf("   ", "x".repeat(16_001))) {
            p.question.setTextAndPlaceCursorAtEnd(invalid)
            p.review()
            assertNull(p.pending)
        }
        runCurrent()
        assertTrue(f.socket.calls("session.create").isEmpty())
        assertTrue(f.socket.calls("prompt.submit").isEmpty())
        f.stop()
    }

    @Test fun ownerRevocationDropsThePanelAndReleasesBothSideChats() = runTest {
        val f = ComparisonFixture(this, true)
        f.start()
        f.send()
        assertEquals(setOf("h1", "h2"), f.chats.sideChats.value)
        f.chats.invalidateOwner()
        runCurrent()
        assertNull(f.host.panel)
        assertTrue(f.chats.sideChats.value.isEmpty())
        assertEquals(setOf("a-h1", "a-h2"), f.socket.calls("prompt.cancel").map { it.field("admission_id") }.toSet())
        f.socket.event("h2", """{"status":"complete","text":"too late"}""")
        f.host.open(f.chat, "stale")
        runCurrent()
        assertNull(f.host.panel)
        assertEquals(2, f.socket.calls("prompt.submit").size)
        assertSame(f.chat, f.chats.session.value)
        f.stop()
    }
}
