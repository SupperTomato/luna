package dev.hermeskotlin.core.wear

import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.NativeSession
import dev.hermeskotlin.core.auth.NativeTokens
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.BotChats
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.profiles.ProfileStore
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.voice.AudioApi
import dev.hermeskotlin.wearlink.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** B3-1, the phone's side: each ask id answered once, and a turn's last update told again when the watch asks after it. */
class WatchTalk5PhoneTest {
    private class Outbox : WatchOutbox {
        val messages = mutableListOf<Pair<String, JsonObject>>()

        override suspend fun send(node: String, path: String, data: ByteArray): Boolean {
            synchronized(messages) { messages += path to WearJson.decode<JsonObject>(data)!! }
            return true
        }

        override suspend fun stream(node: String, path: String, data: ByteArray): Boolean = true

        fun replies(askId: String) = synchronized(messages) { messages.filter { it.first == WearPaths.REPLY && it.second["askId"]?.jsonPrimitive?.content == askId } }
    }

    private class Setup(val relay: WatchRelay, val gateway: FakeGateway, val outbox: Outbox)

    private suspend fun TestScope.setup(): Setup {
        val store = InMemoryKeyValueStore()
        val gateway = FakeGateway(backgroundScope).apply {
            ready = { FakeGateway.QUIET_READY }
            http = { json("""{"session_id":"ordinary","messages":[]}""") }
            answer = { call ->
                when (call.method) {
                    "session.resume" -> """{"session_id":"runtime","running":false}"""
                    "prompt.submit" -> {
                        backgroundScope.launch {
                            delay(100)
                            call.socket.push(event("message.start", "runtime"))
                            call.socket.push(event("message.complete", "runtime", """{"text":"Packed.","status":"complete"}"""))
                        }
                        """{"status":"streaming"}"""
                    }
                    else -> "{}"
                }
            }
        }
        gateway.start()
        val tokens = NativeTokens(store).apply { set(FakeGateway.URL, NativeSession("test-access", "test-refresh")) }
        val auth = AuthApi(gateway.client, PersistentCookiesStorage(store), tokens)
        val gateways = GatewayRepository(store).apply { save(SavedGateway(FakeGateway.URL.value)) }
        val sessions = SessionsApi(gateway.client)
        val outbox = Outbox()
        val bots = BotsApi(gateway.connection)
        val relay = WatchRelay(gateways, auth, ProfileStore(store), gateway.connection, sessions,
            AudioApi(gateway.client), ChatHost(gateway.connection, sessions, backgroundScope), backgroundScope, outbox, bots, BotChats(bots),
            SettingsStore(store, backgroundScope), ProfilesApi(gateway.client))
        return Setup(relay, gateway, outbox)
    }

    private suspend fun until(condition: () -> Boolean) = withTimeout(10_000) { while (!condition()) delay(10) }

    private fun done(message: Pair<String, JsonObject>) = message.second["phase"]?.jsonPrimitive?.content == "Done"

    private val ask = WatchAsk("held-1", "pack for the walk", "ordinary", speak = false, scope = WatchScope(FakeGateway.URL.value))

    @Test
    fun anAskSentAgainAfterAGapIsAnsweredOnce() = runTest {
        val s = setup()
        s.relay.ask("watch", ask)
        // The watch held it and sent it again: the same id, a moment later.
        s.relay.ask("watch", ask)
        until { s.outbox.replies("held-1").any(::done) }
        delay(500)
        assertEquals(1, s.gateway.sent("prompt.submit").size)
        assertEquals(1, s.outbox.replies("held-1").count(::done))
        // And again after the turn ended: still not answered twice.
        s.relay.ask("watch", ask)
        delay(500)
        assertEquals(1, s.gateway.sent("prompt.submit").size)
        assertFalse(s.relay.busy.value)
    }

    @Test
    fun aWatchThatMissedTheEndAcrossAGapGetsItWhenItAsks() = runTest {
        val s = setup()
        s.relay.ask("watch", ask)
        until { s.outbox.replies("held-1").any(::done) }
        val told = s.outbox.replies("held-1").size
        s.relay.recheck("watch", "held-1")
        until { s.outbox.replies("held-1").size > told }
        val again = s.outbox.replies("held-1").last().second
        assertEquals("Done", again["phase"]?.jsonPrimitive?.content)
        assertEquals(s.outbox.replies("held-1")[told - 1].second["seq"], again["seq"])
        // An ask the phone never had: nothing is told.
        s.relay.recheck("watch", "never-sent")
        delay(300)
        assertTrue(s.outbox.replies("never-sent").isEmpty())
    }

    @Test
    fun seenAsksForgetOnlyTheOldest() {
        val seen = WatchSeenAsks(keep = 3)
        assertTrue(seen.first("a"))
        assertFalse(seen.first("a"))
        assertTrue(seen.first("b"))
        assertTrue(seen.first("c"))
        assertTrue(seen.first("d"))
        // "a" fell out of the last three; "d" is still known.
        assertTrue(seen.first("a"))
        assertFalse(seen.first("d"))
    }

    @Test
    fun lastRepliesKeepTheNewestUpdatePerAsk() {
        val last = WatchLastReplies(keep = 2)
        last.note(ReplyUpdate("a", ReplyPhase.Working, seq = 1))
        last.note(ReplyUpdate("a", ReplyPhase.Done, seq = 2))
        last.note(ReplyUpdate("b", ReplyPhase.Working, seq = 1))
        assertEquals(ReplyPhase.Done, last.of("a")?.phase)
        last.note(ReplyUpdate("c", ReplyPhase.Working, seq = 1))
        assertNull(last.of("a"))
        assertEquals(1, last.of("c")?.seq)
    }

    @Test
    fun theHoldSwitchRidesWithTheStatusAndIsOffFromAnOlderPhone() {
        val status = WearJson.decode<PhoneStatus>(WearJson.encode(PhoneStatus(true, true, talk5 = WatchTalk5Settings(holdTurns = true))))
        assertEquals(true, status?.talk5?.holdTurns)
        val older = WearJson.decode<PhoneStatus>("""{"signedIn":true,"connected":true}""".encodeToByteArray())
        assertNull(older?.talk5)
        assertEquals(false, WatchTalk5Settings().holdTurns)
    }
}
