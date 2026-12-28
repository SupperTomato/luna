package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TransferOutbox86Test {
    @Test
    fun pausedIntentSurvivesReconnectAndCanOnlyBeTransferredOnceFromItsWindow() = runTest {
        val server = FakeGateway(backgroundScope).apply {
            ready = { FakeGateway.QUIET_READY }
            http = { json("""{"messages":[]}""") }
            answer = { if (it.method == "session.resume") """{"session_id":"live","running":false}""" else "{}" }
        }
        val host = ChatHost(server.connection, SessionsApi(server.client), backgroundScope)
        val settings = SettingsStore(InMemoryKeyValueStore(), backgroundScope)
        settings.settings.first { it != null }
        val store = InMemoryKeyValueStore()
        val outbox = OfflineOutbox(store, server.connection, host, settings, backgroundScope, clock = { 42L })
        outbox.start()
        val chat = host.open(FakeGateway.URL, "saved", null, profile = "work")
        assertTrue(outbox.offer(chat, "first"))
        val row = outbox.waitingFor(chat).single()
        assertFalse(outbox.takeForTransfer(chat, row))
        assertTrue(outbox.pauseForTransfer(chat, row))
        val paused = outbox.waitingFor(chat).single()
        assertTrue(paused.reviewOnly && paused.pausedForTransfer)
        assertEquals(42L, paused.createdAtMillis)
        assertEquals(row.id, paused.id)
        assertTrue(store.get("offline_outbox").orEmpty().contains("pausedForTransfer"))
        server.start()
        runCurrent()
        assertTrue(server.sent("prompt.submit").isEmpty())
        assertFalse(outbox.takeForTransfer(chat, paused.copy(text = "different")))
        assertTrue(outbox.takeForTransfer(chat, paused))
        assertFalse(outbox.takeForTransfer(chat, paused))
        runCurrent()
        assertTrue(outbox.entries.value.isEmpty())
        assertTrue(server.sent("prompt.submit").isEmpty())
    }
}
