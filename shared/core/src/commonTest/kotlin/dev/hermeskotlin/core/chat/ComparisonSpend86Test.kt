package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.models.ComparisonIssue
import dev.hermeskotlin.core.models.ComparisonTurns
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.spendKey
import dev.hermeskotlin.core.settings.withSpendLimit
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ComparisonSpend86Test {
    private val a = "a".repeat(64)
    private val b = "b".repeat(64)
    private val url = FakeGateway.URL

    private inner class Fixture(scope: TestScope, login: String = a, reported: String = "work") {
        val settings = SettingsStore(InMemoryKeyValueStore(), scope.backgroundScope)
        val gateway = FakeGateway(scope.backgroundScope, spendSettings = settings).apply {
            ready = { event("gateway.ready", payload = """{"session_authority":true,"skin_profile":"work","spend_account_v1":"$login"}""") }
            http = { json("""{"messages":[]}""") }
            answer = { call ->
                when (call.method) {
                    "session.resume" -> """{"session_id":"saved","subscription_id":"sub","running":false}"""
                    "session.create" -> """{"session_id":"fresh","stored_session_id":"fresh","subscription_id":"side",
                        "running":false,"pending":[],"prompts":[],"message_count":0,"messages":[],
                        "info":{"profile_name":"$reported","model":"small","provider":"one"}}"""
                    "prompt.submit" -> {
                        call.socket.push(event("message.complete", call.param("session_id"), """{"text":"done","admission_id":"turn"}"""))
                        """{"status":"started","admission_id":"turn"}"""
                    }
                    else -> "{}"
                }
            }
        }
        val host = ChatHost(gateway.connection, SessionsApi(gateway.client), scope.backgroundScope)
        val outbox = OfflineOutbox(InMemoryKeyValueStore(), gateway.connection, host, settings, scope.backgroundScope)
        val submissions get() = gateway.sent("prompt.submit")
        val link get() = gateway.connection.state.value as ConnectionState.Connected

        suspend fun arm(profile: String?, account: String = a, limit: Long = 100) {
            settings.settings.first { it != null }
            settings.update { it.withSpendLimit(spendKey(url, profile), account, limit) }
        }

        suspend fun queue(profile: String?): ChatSession {
            outbox.start()
            val chat = host.open(url, "saved", null, profile)
            assertTrue(outbox.offer(chat, "draft"))
            return chat
        }

        suspend fun compare() = ComparisonTurns(host.open(url, null, null), link, host) { true }
            .ask(ModelOption("small", "one"), "question") {}
    }

    @Test
    fun offlineLaunchAliasesCannotSendThroughAnotherLogin() = runTest {
        for ((guarded, requested) in listOf("work" to null, null to "work")) {
            val f = Fixture(this, login = b)
            f.arm(guarded)
            val chat = f.queue(requested)
            f.gateway.start()
            runCurrent()
            assertTrue(f.submissions.isEmpty())
            val draft = f.outbox.waitingFor(chat).single()
            assertTrue(draft.reviewOnly)
            assertEquals("draft", f.outbox.withdraw(draft.id))
        }
    }

    @Test
    fun removingTheLimitWhileOfflineCannotReassignTheDraft() = runTest {
        val f = Fixture(this, login = b)
        f.arm("work")
        val chat = f.queue(null)
        f.settings.update { it.withSpendLimit(spendKey(url, "work"), a, null) }
        f.gateway.start()
        runCurrent()
        assertTrue(f.submissions.isEmpty())
        assertTrue(f.outbox.waitingFor(chat).single().reviewOnly)
    }

    @Test
    fun aNewAliasGuardCannotSilentlyClaimAnUnboundDraft() = runTest {
        val f = Fixture(this)
        f.settings.settings.first { it != null }
        val chat = f.queue(null)
        f.arm("work")
        f.gateway.start()
        runCurrent()
        assertTrue(f.submissions.isEmpty())
        assertTrue(f.outbox.waitingFor(chat).single().reviewOnly)
    }

    @Test
    fun conflictingLoginsAcrossAliasesRequireReviewEvenIfOneMatches() = runTest {
        val f = Fixture(this)
        f.arm(null)
        f.arm("work", b)
        val chat = f.queue(null)
        f.gateway.start()
        runCurrent()
        assertTrue(f.submissions.isEmpty())
        assertTrue(f.outbox.waitingFor(chat).single().reviewOnly)
    }

    @Test
    fun matchingAliasesSendOnceUnderTheLowerLimit() = runTest {
        val f = Fixture(this)
        f.arm(null)
        f.arm("work", limit = 50)
        f.queue(null)
        f.gateway.start()
        runCurrent()
        assertEquals("50", f.submissions.single().param("spend_v1"))
        assertTrue(f.outbox.entries.value.isEmpty())
    }

    @Test
    fun unrelatedNamedProfileDoesNotInheritTheLaunchLogin() = runTest {
        val f = Fixture(this, login = b)
        f.arm(null)
        f.queue("other")
        f.gateway.start()
        runCurrent()
        assertNull(f.submissions.single().param("spend_v1"))
    }

    @Test
    fun comparisonRejectsAConflictingLaunchProfileEvenWithoutLimits() = runTest {
        val f = Fixture(this, reported = "other")
        f.gateway.start()
        val answer = f.compare()
        assertNull(f.gateway.sent("session.create").single().param("profile"))
        assertTrue(f.submissions.isEmpty())
        assertEquals(ComparisonIssue.Unverified, answer.comparisonIssue)
    }

    @Test
    fun matchingLaunchComparisonUsesTheNamedGuard() = runTest {
        val f = Fixture(this)
        f.arm("work")
        f.gateway.start()
        assertEquals("done", f.compare().text)
        assertEquals("100", f.submissions.single().param("spend_v1"))
    }

    @Test
    fun admissionDoesNotBindAConflictingReplyToAnUnguardedProfile() = runTest {
        val f = Fixture(this, reported = "other")
        f.arm("other")
        f.gateway.start()
        f.link.client.request("session.create")
        val failure = assertFailsWith<RpcException> {
            f.link.client.request("prompt.submit", buildJsonObject { put("session_id", "fresh"); put("text", "draft") })
        }
        assertEquals("SPEND_CHANGED", failure.reason)
        assertTrue(f.submissions.isEmpty())
    }
}
