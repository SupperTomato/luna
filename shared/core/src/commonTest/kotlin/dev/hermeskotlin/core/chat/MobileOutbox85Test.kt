package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MobileOutbox85Test {
    private class Fixture(scope: TestScope) {
        var held: FakeGateway.Call? = null
        var creates = 0
        val gateway = FakeGateway(scope.backgroundScope).apply {
            ready = { FakeGateway.QUIET_READY }
            http = { json("""{"messages":[]}""") }
            answer = { call ->
                when (call.method) {
                    "session.resume" -> """{"session_id":"live-${call.param("session_id")}","running":false}"""
                    "session.create" -> {
                        val id = if (++creates == 1) "created" else "created-$creates"
                        """{"session_id":"live-$id","stored_session_id":"$id"}"""
                    }
                    "prompt.submit" -> if (call.param("text") == "first" && held == null) {
                        held = call
                        null
                    } else """{"status":"queued"}"""
                    else -> "{}"
                }
            }
        }
        val host = ChatHost(gateway.connection, SessionsApi(gateway.client), scope.backgroundScope)
        val settings = SettingsStore(InMemoryKeyValueStore(), scope.backgroundScope)
        val store = InMemoryKeyValueStore()
        val outbox = OfflineOutbox(store, gateway.connection, host, settings, scope.backgroundScope, clock = { 42L })
        val sent get() = gateway.sent("prompt.submit").map { it.param("text") }

        suspend fun queue(id: String? = "saved"): ChatSession {
            settings.settings.first { it != null }
            outbox.start()
            val chat = host.open(FakeGateway.URL, id, null, profile = "work")
            assertTrue(outbox.offer(chat, "first"))
            assertTrue(outbox.offer(chat, "second"))
            return chat
        }

        fun acknowledge() {
            val call = checkNotNull(held)
            call.socket.push(call.reply("""{"status":"streaming"}"""))
        }
    }

    @Test
    fun aSecondWindowEditsAndDeliversOnlyItsOwnChatsPrompts() = runTest {
        val f = Fixture(this)
        val main = f.queue()
        val window = ChatHost(f.gateway.connection, SessionsApi(f.gateway.client), backgroundScope)
        f.outbox.follow(window, backgroundScope)
        val side = window.open(FakeGateway.URL, "side", null, profile = "work")
        assertTrue(f.outbox.editable(side).first().isEmpty())
        assertTrue(f.outbox.offer(side, "other window"))
        assertTrue(f.outbox.offer(side, "take back"))
        val waiting = f.outbox.editable(side).first()
        assertEquals(listOf("other window", "take back"), waiting.map { it.text })
        assertTrue(f.outbox.withdraw(side, setOf(f.outbox.waitingFor(main).first().id)).isEmpty())
        assertEquals(listOf("take back"), f.outbox.withdraw(side, setOf(waiting.last().id)))
        f.gateway.start()
        runCurrent()
        f.acknowledge()
        runCurrent()
        val submits = f.gateway.sent("prompt.submit").groupBy { it.param("session_id") }
        assertEquals(listOf("other window"), submits["live-side"]?.map { it.param("text") })
        assertEquals(listOf("first", "second"), submits["live-saved"]?.map { it.param("text") })
        assertTrue(f.outbox.entries.value.isEmpty())
    }

    @Test
    fun twoBlankWindowsCannotClaimOneAnothersPrompts() = runTest {
        val f = Fixture(this)
        val main = f.queue(id = null)
        val window = ChatHost(f.gateway.connection, SessionsApi(f.gateway.client), backgroundScope)
        f.outbox.follow(window, backgroundScope)
        val side = window.open(FakeGateway.URL, null, null, profile = "work")
        assertTrue(f.outbox.editable(side).first().isEmpty())
        assertTrue(f.outbox.offer(side, "separate"))
        assertEquals(listOf("first", "second"), f.outbox.editable(main).first().map { it.text })
        assertEquals(listOf("separate"), f.outbox.editable(side).first().map { it.text })
        f.gateway.start()
        runCurrent()
        f.acknowledge()
        runCurrent()
        assertNotEquals(main.state.value.storedSessionId, side.state.value.storedSessionId)
        assertEquals("live-${side.state.value.storedSessionId}", f.gateway.sent("prompt.submit")
            .single { it.param("text") == "separate" }.param("session_id"))
        assertTrue(f.outbox.entries.value.isEmpty())
    }

    @Test
    fun twoWindowsOnTheSameSavedChatDoNotResubmitARefusedHead() = runTest {
        val f = Fixture(this)
        f.queue()
        val window = ChatHost(f.gateway.connection, SessionsApi(f.gateway.client), backgroundScope)
        f.outbox.follow(window, backgroundScope)
        val side = window.open(FakeGateway.URL, "saved", null, profile = "work")
        assertTrue(f.outbox.editable(side).first().isEmpty())
        f.gateway.start()
        runCurrent()
        val call = checkNotNull(f.held)
        call.socket.push(call.error(4003, "refused"))
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        assertEquals(2, f.outbox.entries.value.size)
    }

    @Test
    fun aRefusedFirstLegacySendFollowsTheRecreatedChatIncludingLaterOfflinePrompts() = runTest {
        val f = Fixture(this)
        val chat = f.queue(id = null)
        f.gateway.start()
        runCurrent()
        val call = checkNotNull(f.held)
        call.socket.push(call.error(4003, "refused"))
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        assertEquals(listOf("first", "second"), f.outbox.editable(chat).first().map { it.text })
        f.gateway.connection.stop()
        runCurrent()
        assertTrue(f.outbox.offer(chat, "third"))
        f.gateway.start()
        runCurrent()
        assertEquals("created-2", chat.state.value.storedSessionId)
        assertEquals(listOf("first", "first", "second", "third"), f.sent)
        assertEquals(listOf("live-created", "live-created-2", "live-created-2", "live-created-2"),
            f.gateway.sent("prompt.submit").map { it.param("session_id") })
        assertTrue(f.outbox.entries.value.isEmpty())
    }

    @Test
    fun aRefusalOnAnAuthorityStillPinsTheQueueToItsDurableRow() = runTest {
        val f = Fixture(this)
        f.gateway.ready = { event("gateway.ready", payload = """{"session_authority":true}""") }
        val chat = f.queue(id = null)
        f.gateway.start()
        runCurrent()
        val call = checkNotNull(f.held)
        call.socket.push(call.error(4003, "refused"))
        runCurrent()
        assertEquals(listOf("created", "created"), f.outbox.entries.value.map { it.storedSessionId })
        val blank = f.host.open(FakeGateway.URL, null, null, profile = "work")
        runCurrent()
        assertTrue(f.outbox.editable(blank).first().isEmpty())
        assertEquals(listOf("first"), f.sent)
        f.gateway.connection.stop()
        runCurrent()
        f.host.open(FakeGateway.URL, chat.state.value.storedSessionId, null, profile = "work")
        f.gateway.start()
        runCurrent()
        assertEquals(listOf("first", "first", "second"), f.sent)
        assertEquals(1, f.creates)
    }

    @Test
    fun anUnconfirmedLegacySubmitIsNeverRetriedAndItsTailIsManual() = runTest {
        val f = Fixture(this)
        val chat = f.queue(id = null)
        f.gateway.http = { json("{}", HttpStatusCode.ServiceUnavailable) }
        f.gateway.start()
        runCurrent()
        // No submit response and no readable transcript even after all delivery checks.
        advanceTimeBy(40_000)
        runCurrent()
        assertEquals(SendCheck.Unknown, chat.state.value.messages.filterIsInstance<ChatMessage.User>().single().check)
        f.gateway.connection.stop()
        runCurrent()
        f.gateway.start()
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        val draft = f.outbox.editable(chat).first().single()
        assertTrue(draft.reviewOnly)
        assertEquals("second", f.outbox.withdraw(draft.id))
    }

    @Test
    fun leavingAnUncreatedChatMakesItsTextRecoverableButNeverAutoSendsToTheNextOne() = runTest {
        val f = Fixture(this)
        f.queue(id = null)
        val blank = f.host.open(FakeGateway.URL, null, null, profile = "work")
        f.gateway.start()
        runCurrent()
        assertTrue(f.sent.isEmpty())
        val drafts = f.outbox.editable(blank).first()
        assertTrue(drafts.all { it.reviewOnly })
        assertEquals(listOf("first", "second"), f.outbox.withdraw(blank, drafts.map { it.id }.toSet()))
    }

    @Test
    fun restartingDuringSubmitLeavesAnExplicitDraftInsteadOfSendingAgain() = runTest {
        val f = Fixture(this)
        f.queue()
        f.gateway.start()
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        val restarted = Fixture(this)
        restarted.store.put("offline_outbox", checkNotNull(f.store.get("offline_outbox")))
        val chat = restarted.host.open(FakeGateway.URL, "saved", null, profile = "work")
        restarted.outbox.start()
        restarted.gateway.start()
        runCurrent()
        assertTrue(restarted.sent.isEmpty())
        val waiting = restarted.outbox.editable(chat).first()
        assertTrue(waiting.all { it.reviewOnly })
        assertEquals("first", restarted.outbox.withdraw(waiting.first().id))
        runCurrent()
        assertTrue(restarted.sent.isEmpty())
        assertEquals("second", restarted.outbox.withdraw(waiting.last().id))
    }

    @Test
    fun editingTheNextPromptWhileTheFirstIsSendingReallyWithdrawsIt() = runTest {
        val f = Fixture(this)
        val chat = f.queue()
        val next = f.outbox.waitingFor(chat).last()
        f.gateway.start()
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        assertEquals(listOf(next), f.outbox.editable(chat).first())
        assertEquals("second", f.outbox.withdraw(next.id))
        f.acknowledge()
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        assertNull(f.store.get("offline_outbox"))
    }

    @Test
    fun anAlreadySubmittedPromptCannotReturnToTheComposerForASecondSend() = runTest {
        val f = Fixture(this)
        val first = f.outbox.waitingFor(f.queue()).first()
        f.gateway.start()
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        assertNull(f.outbox.withdraw(first.id))
        f.acknowledge()
        runCurrent()
        assertEquals(listOf("first", "second"), f.sent)
        assertTrue(f.outbox.entries.value.isEmpty())
    }

    @Test
    fun removingThenAddingAtTheSameClockTickDoesNotAliasAnotherProfilesEntry() = runTest {
        val f = Fixture(this)
        val work = f.queue()
        val (first, second) = f.outbox.waitingFor(work)
        assertEquals("first", f.outbox.withdraw(first.id))
        val other = f.host.open(FakeGateway.URL, "saved", null, profile = "other")
        assertTrue(f.outbox.offer(other, "third"))
        val third = f.outbox.waitingFor(other).single()
        assertNotEquals(second.id, third.id)
        assertEquals("third", f.outbox.withdraw(third.id))
        assertEquals(listOf(second), f.outbox.entries.value)
    }

    @Test
    fun unsentTailStaysEditableInItsNewlyAssignedChatWhileTheFirstSubmitIsPending() = runTest {
        val f = Fixture(this)
        val chat = f.queue(id = null)
        val next = f.outbox.waitingFor(chat).last()
        f.gateway.start()
        runCurrent()
        assertEquals("created", chat.state.value.storedSessionId)
        assertEquals(listOf(next.id), f.outbox.editable(chat).first().map { it.id })
        assertEquals(listOf("second"), f.outbox.withdraw(chat, setOf(next.id)))
        f.acknowledge()
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        assertTrue(f.outbox.entries.value.isEmpty())
    }

    @Test
    fun aFreshBlankChatCannotTakeTheTailOfAnEarlierSubmit() = runTest {
        val f = Fixture(this)
        val chat = f.queue(id = null)
        val next = f.outbox.waitingFor(chat).last()
        f.gateway.start()
        runCurrent()
        val blank = f.host.open(FakeGateway.URL, null, null, profile = "work")
        assertTrue(f.outbox.editable(blank).first().isEmpty())
        assertTrue(f.outbox.withdraw(blank, setOf(next.id)).isEmpty())
        f.acknowledge()
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        assertEquals("created", f.outbox.entries.value.single().storedSessionId)
    }

    @Test
    fun leavingANewChatMidSendKeepsTheRestWithItsAssignedSessionUntilReopened() = runTest {
        val f = Fixture(this)
        val chat = f.queue(id = null)
        f.gateway.start()
        runCurrent()
        assertEquals("created", chat.state.value.storedSessionId)
        f.host.open(FakeGateway.URL, "another", null, profile = "work")
        f.acknowledge()
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        assertEquals("created", f.outbox.entries.value.single().storedSessionId)
        assertTrue(f.store.get("offline_outbox").orEmpty().contains("created"))
        f.host.open(FakeGateway.URL, null, null, profile = "work")
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        f.host.open(FakeGateway.URL, "created", null, profile = "work")
        runCurrent()
        assertEquals(listOf("first", "second"), f.sent)
    }

    @Test
    fun aStaleEditDoesNotTouchAnotherChatAndEditAllTakesOnlyItsSnapshotInQueueOrder() = runTest {
        val f = Fixture(this)
        val chat = f.queue()
        val ids = f.outbox.waitingFor(chat).asReversed().map { it.id }.toSet()
        val other = f.host.open(FakeGateway.URL, "elsewhere", null, profile = "work")
        assertTrue(f.outbox.withdraw(chat, ids).isEmpty())
        assertTrue(f.outbox.withdraw(other, ids).isEmpty())
        val reopened = f.host.open(FakeGateway.URL, "saved", null, profile = "work")
        assertTrue(f.outbox.offer(reopened, "later"))
        assertEquals(listOf("first", "second"), f.outbox.withdraw(reopened, ids))
        assertTrue(f.outbox.withdraw(reopened, ids).isEmpty())
        assertEquals("later", f.outbox.waitingFor(reopened).single().text)
    }

    @Test
    fun refusalKeepsTheHeadEditableWithoutSendingTheRestOrRetryingUntilReconnect() = runTest {
        val f = Fixture(this)
        val chat = f.queue()
        f.gateway.start()
        runCurrent()
        val call = checkNotNull(f.held)
        call.socket.push(call.error(4003, "refused"))
        runCurrent()
        assertEquals(listOf("first"), f.sent)
        assertEquals(listOf("first", "second"), f.outbox.editable(chat).first().map { it.text })
        f.gateway.connection.stop()
        runCurrent()
        f.gateway.start()
        runCurrent()
        assertEquals(listOf("first", "first", "second"), f.sent)
        assertTrue(f.outbox.entries.value.isEmpty())
    }

    @Test
    fun invalidatedOwnerDoesNotDrainEvenIfTheOldChatIsStillOpen() = runTest {
        val f = Fixture(this)
        f.queue()
        f.host.invalidateOwner()
        f.gateway.start()
        runCurrent()
        assertTrue(f.sent.isEmpty())
        assertEquals(2, f.outbox.entries.value.size)
    }
}
