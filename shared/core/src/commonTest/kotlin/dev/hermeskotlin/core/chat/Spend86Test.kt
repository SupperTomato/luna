package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.models.HiddenTurnRunner
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.spendKey
import dev.hermeskotlin.core.settings.withSpendLimit
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class Spend86Test {
    private val account = "a".repeat(64)
    private val url = FakeGateway.URL
    private val key = spendKey(url, "work")

    private inner class Fixture(scope: TestScope, payload: String = """{"session_authority":true,"spend_account_v1":"$account"}""") {
        val settings = SettingsStore(InMemoryKeyValueStore(), scope.backgroundScope)
        var creates = 0
        val gateway = FakeGateway(scope.backgroundScope, spendSettings = settings).apply {
            ready = { event("gateway.ready", payload = payload) }
            http = { json("""{"messages":[]}""") }
            answer = { call ->
                when (call.method) {
                    "session.create" -> """{"session_id":"chat-${++creates}","stored_session_id":"id-$creates"}"""
                    "session.resume" -> """{"session_id":"live","subscription_id":"sub","running":false}"""
                    "prompt.submit" -> if (call.params.containsKey("spend_v1")) call.error(4001, "private text", "SPEND_LIMIT")
                        else """{"status":"queued"}"""
                    else -> "{}"
                }
            }
        }
        val connection = gateway.connection
        val host = ChatHost(connection, SessionsApi(gateway.client), scope.backgroundScope)
        val outbox = OfflineOutbox(InMemoryKeyValueStore(), connection, host, settings, scope.backgroundScope)
        val client get() = (connection.state.value as ConnectionState.Connected).client
        val calls get() = gateway.sent("prompt.submit")
        suspend fun arm() {
            settings.settings.first { it != null }
            settings.update { it.withSpendLimit(key, account, 2_500_000L) }
        }
    }

    @Test
    fun offKeepsTheWireAndOnlyTheRightProfileAndAccountAreGuarded() = runTest {
        val f = Fixture(this)
        f.gateway.start()
        val work = f.host.open(url, null, null, profile = "work")
        assertTrue(work.send("one"))
        assertNull(f.calls.single()["params"]?.jsonObject?.get("spend_v1"))
        f.arm()
        assertFalse(work.send("two"))
        assertTrue(work.state.value.error.orEmpty().contains("Insights"))
        assertFalse(work.state.value.error.orEmpty().contains("private text"))
        val other = f.host.open(url, null, null, profile = "other")
        assertTrue(other.send("three"))
        assertNull(f.calls.last()["params"]?.jsonObject?.get("spend_v1"))
        val second = Fixture(this, """{"session_authority":true,"spend_account_v1":"${"b".repeat(64)}"}""")
        second.arm()
        second.gateway.start()
        assertTrue(second.host.open(url, null, null, profile = "work").send("four"))
        assertNotEquals(key, spendKey(GatewayUrl.parse("https://other.example"), "work"))
        assertEquals(AppSettings(), AppSettings().withSpendLimit(key, account, 42).withSpendLimit(key, account, null))
    }

    @Test
    fun oldOrMalformedGatewaysNeverSeeThePromptAndNoLegacyFallbackRuns() = runTest {
        for (payload in listOf("{}", """{"session_authority":true}""", """{"spend_account_v1":true}""")) {
            val f = Fixture(this, payload)
            f.arm()
            f.gateway.start()
            val chat = f.host.open(url, null, null, profile = "work")
            assertEquals(SendOutcome.NotSent, chat.submit("keep this"))
            assertTrue(chat.state.value.error.orEmpty().contains("Insights"))
            assertTrue(f.calls.isEmpty())
            f.settings.update { it.withSpendLimit(key, account, null) }
            assertTrue(chat.send("explicit retry"))
            assertEquals("explicit retry", f.calls.single().param("text"))
        }
    }

    @Test
    fun concurrentComparisonAndChatEachRequireServerAdmissionWithoutFallback() = runTest {
        val f = Fixture(this)
        f.arm()
        f.gateway.start()
        val chat = f.host.open(url, null, null, profile = "work")
        val a = async { chat.submit("ordinary") }
        val b = async { HiddenTurnRunner(f.connection).run("work", "gpt-4o-mini", "openai", "comparison", timeoutMs = 100) }
        assertEquals(SendOutcome.NotSent, a.await())
        assertEquals("SPEND_LIMIT", b.await().errorCode)
        assertEquals(2, f.calls.size)
        assertEquals(2, f.calls.map { it.param("submission_id") }.filterNotNull().toSet().size)
        for (call in f.calls) {
            assertEquals("work", call.param("profile"))
            assertEquals("2500000", call.param("spend_v1"))
        }
    }

    @Test
    fun retriesAndReconnectedOutboxCannotBypassOrLoseARefusedPrompt() = runTest {
        val f = Fixture(this)
        f.arm()
        f.outbox.start()
        val chat = f.host.open(url, "saved", null, profile = "work")
        assertTrue(f.outbox.offer(chat, "wait"))
        f.gateway.start()
        runCurrent()
        assertEquals("2500000", f.calls.single().param("spend_v1"))
        assertEquals("wait", f.outbox.entries.value.single().text)
        assertTrue(chat.state.value.error.orEmpty().contains("Insights"))
        assertEquals(SendOutcome.NotSent, chat.submit("retry"))
        assertEquals(2, f.calls.size)
        assertTrue(f.calls.all { it.param("spend_v1") == "2500000" })
    }

    @Test
    fun outboxKeepsThePromptForExplicitReviewAfterAnAccountSwitch() = runTest {
        val f = Fixture(this, """{"session_authority":true,"spend_account_v1":"${"b".repeat(64)}"}""")
        f.arm()
        f.outbox.start()
        val chat = f.host.open(url, "saved", null, profile = "work")
        assertTrue(f.outbox.offer(chat, "private"))
        f.gateway.start()
        runCurrent()
        assertTrue(f.calls.isEmpty())
        val entry = f.outbox.waitingFor(chat).single()
        assertTrue(entry.reviewOnly)
        assertEquals("private", f.outbox.withdraw(entry.id))
    }

    @Test
    fun namedLaunchProfileCannotBypassTheLimitAndOtherGatewaysAreUnchanged() = runTest {
        val f = Fixture(this, """{"session_authority":true,"skin_profile":"work","spend_account_v1":"$account"}""")
        f.arm()
        f.gateway.start()
        val chat = f.host.open(url, null, null)
        assertFalse(chat.send("same profile"))
        assertEquals("2500000", f.calls.single().param("spend_v1"))
        val other = GatewayUrl.parse("https://different.test")
        f.settings.update { it.withSpendLimit(key, account, null).withSpendLimit(spendKey(other, null), account, 10) }
        assertTrue(chat.send("off here"))
        assertNull(f.calls.last().param("spend_v1"))
    }

    @Test
    fun noUnboundedMethodsOrUnattachedSessionsAndNoDestructiveRewind() = runTest {
        val f = Fixture(this)
        f.arm()
        f.gateway.start()
        f.client.request("session.resume", buildJsonObject { put("session_id", "old"); put("profile", "work") })
        for (method in listOf("prompt.background", "session.steer", "session.redirect", "prompt.btw", "prompt.replace_queued", "session.mutate")) {
            val failure = assertFailsWith<RpcException> {
                f.client.request(method, buildJsonObject { put("session_id", "live"); put("operation", "rewind") })
            }
            assertTrue(failure.reason.orEmpty().startsWith("SPEND_"))
            assertTrue(f.gateway.sent(method).isEmpty())
        }
        assertFailsWith<RpcException> {
            f.client.request("prompt.submit", buildJsonObject { put("session_id", "not-attached"); put("text", "x") })
        }
        assertTrue(f.calls.isEmpty())
    }
}
