package dev.hermeskotlin.ui.voice

import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.voice.*
import dev.hermeskotlin.ui.ResourceTest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Two controllers, real voice jobs and event channels. No real microphone, socket or provider. */
class LiveHandoff86Test : ResourceTest() {
    private val gateway = GatewayUrl.parse("https://dashboard.example")
    private val key = "a".repeat(43)
    private val offer = "b".repeat(43)
    private val attempt = "c".repeat(43)
    private val newKey = "d".repeat(43)
    private val answer = """{"engine":"gpt-live","transport":{"sdp":"answer"},"call_key":"$key"}"""

    private class Peer : LiveCall {
        override val events = Channel<String>(Channel.UNLIMITED)
        var closed = false
        var mic = false
        var started = true
        override suspend fun connect(answer: suspend (String) -> String) {
            mic = true
            assertEquals("answer", answer("v=0\r\n"))
            if (started) events.send("""{"type":"session.started"}""")
        }
        override fun send(event: String) = true
        override fun micLevel() = 0f
        override fun speaking() = false
        override fun setMuted(muted: Boolean) = Unit
        override fun close() { mic = false; closed = true; events.close() }
    }

    private inner class Pairing(private val scope: TestScope) {
        val old = Peer()
        val next = Peer()
        var switched = false
        var refuse = false
        var live = true
        var releaseConfirmed = true
        var original = answer.dropLast(1) + ""","release_id":"managed"}"""
        var incoming = answer.replace(key, newKey).dropLast(1) + ""","release_id":"replacement"}"""
        var dialPause: CompletableDeferred<Unit>? = null
        val dialling = CompletableDeferred<Unit>()
        var closePause: CompletableDeferred<Unit>? = null
        val closing = CompletableDeferred<Unit>()
        val offeredKeys = mutableListOf<String>()
        var opens = 0
        var pause: CompletableDeferred<Unit>? = null
        val received = CompletableDeferred<Unit>()
        var state = "offered"
        val actions = mutableListOf<String>()
        var history = JsonArray(emptyList())
        val client = createHttpClient(MockEngine(MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(scope.testScheduler)
            addHandler { request ->
                val path = request.url.encodedPath
                var status = HttpStatusCode.OK
                val body = when {
                    path.endsWith("/status") -> """{"mode":"gpt-live","available":$live}"""
                    path.endsWith("/session") -> { opens++; original }
                    path.endsWith("/release") -> {
                        assertTrue(old.closed)
                        assertEquals("work", request.url.parameters["profile"])
                        val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
                        assertEquals("gpt-live", body["engine"]!!.jsonPrimitive.content)
                        if ("dial" in actions) {
                            assertEquals("replacement", body["release_id"]!!.jsonPrimitive.content)
                            assertTrue(next.closed && !next.mic)
                            actions += "settle-next"
                            closing.complete(Unit)
                            closePause?.await()
                        } else {
                            assertEquals("managed", body["release_id"]!!.jsonPrimitive.content)
                            actions += "settle"
                        }
                        if (releaseConfirmed) """{"outcome":"confirmed"}""" else """{"outcome":"unconfirmed"}"""
                    }
                    path.endsWith("/handoff") -> {
                        val data = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
                        val action = data["action"]!!.jsonPrimitive.content
                        actions += action
                        assertEquals("chat-1", data["session_id"]!!.jsonPrimitive.content)
                        assertEquals("work", request.url.parameters["profile"])
                        var fields = ""
                        when (action) {
                            "offer" -> {
                                offeredKeys += data["key"]!!.jsonPrimitive.content
                                received.complete(Unit)
                                pause?.await()
                            }
                            "claim" -> state = "claimed"
                            "reserve" -> {
                                assertTrue(old.mic && !next.mic)
                                assertEquals("123456", data["code"]!!.jsonPrimitive.content)
                                state = "reserved"
                            }
                            "release" -> {
                                assertTrue(old.closed && !next.mic)
                                assertTrue("settle" in actions)
                                history = data["history"] as JsonArray
                                state = "ready"
                            }
                            "accept" -> { assertFalse(next.mic); state = "accepted"; fields = ""","attempt":"$attempt"""" }
                            "dial" -> {
                                assertTrue(old.closed && next.mic)
                                assertEquals("v=0\r\n", data["sdp"]!!.jsonPrimitive.content)
                                assertEquals(attempt, data["attempt"]!!.jsonPrimitive.content)
                                state = "connecting"
                                dialling.complete(Unit)
                                dialPause?.await()
                                if (refuse) status = HttpStatusCode.BadGateway
                                fields = ""","history":$history,"answer":$incoming"""
                            }
                            "connected" -> state = "connected"
                            "failed" -> { assertFalse(next.mic); state = "ready" }
                            "cancel" -> state = "cancelled"
                        }
                        """{"state":"$state","offer":"$offer","ttl":120,"code":"123456"$fields}"""
                    }
                    else -> "{}"
                }
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        }))
        val api = AudioApi(client)
        val chat = ChatSession(gateway, "chat-1", null, GatewayConnection(
            AuthApi(client, PersistentCookiesStorage(InMemoryKeyValueStore())), { _, _ -> error("No RPC") }, scope.backgroundScope,
        ), SessionsApi(client), scope.backgroundScope, profile = "work")
        val recorder = object : VoiceRecorder {
            override suspend fun record(activity: VoiceActivity, onLevel: (Float) -> Unit, onSpeech: () -> Unit): Recording = error("No chained fallback")
            override fun finish() = Unit
        }
        val player = object : SpeechPlayer { override suspend fun play(audio: SpokenAudio) = Unit }
        fun controller(call: Peer) = VoiceController(api, recorder, player, scope.backgroundScope, scope.backgroundScope) { call }
        val first = controller(old)
        val second = controller(next)
        val send = LiveHandoff(chat, first, { !switched }) { LiveCallExtras() }
        val take = LiveHandoff(chat, second, { !switched }) { LiveCallExtras() }

        suspend fun start() {
            first.startChat(chat, gateway, "work")
            first.chat.first { it.live && it.phase == VoicePhase.Listening }
            old.events.send("""{"type":"session.input_transcript.delta","delta":"Sample context"}""")
            first.chat.first { it.caption == "Sample context" }
            assertTrue(actions.isEmpty())
        }
        suspend fun prepare() {
            start()
            send.offer()
            take.claim()
            send.refresh()
            assertTrue(old.mic && !next.mic)
            assertEquals("123456", send.view.value.code)
            send.confirm()
            take.refresh()
            assertEquals(HandoffPhase.Ready, take.view.value.phase)
            assertTrue(old.closed && !next.mic)
        }
    }

    @Test
    fun exclusiveTransferAfterFreshAcceptanceAndProviderReady() = runTest {
        val p = Pairing(this)
        p.prepare()
        assertTrue("Sample context" in p.history.toString())
        p.take.accept()
        p.take.view.first { it.phase == HandoffPhase.Connected }
        assertTrue(!p.old.mic && p.next.mic)
        assertEquals(listOf("offer", "claim", "status", "reserve", "settle", "release", "status", "accept", "dial", "connected"), p.actions)
        p.second.stopChat()
        p.second.chat.first { it.phase == VoicePhase.Off }
        assertTrue(p.next.closed)
    }

    @Test
    fun duplicateTapsAndSwitchDuringOfferDoNotStopOriginalOrExposeLateReply() = runTest {
        val p = Pairing(this)
        p.start()
        val pause = CompletableDeferred<Unit>()
        p.pause = pause
        val first = async { p.send.offer() }
        kotlinx.coroutines.withTimeout(5_000L) { p.received.await() }
        p.send.offer()
        p.switched = true
        pause.complete(Unit)
        first.await()
        assertEquals(listOf("offer"), p.actions)
        assertEquals(null, p.send.view.value.phase)
        assertTrue(p.old.mic)
        p.first.stopChat()
    }

    @Test
    fun cancelLeavesSenderTalkingAndNeverOpensReceiver() = runTest {
        val p = Pairing(this)
        p.start()
        p.send.offer()
        p.take.claim()
        p.send.cancel()
        assertEquals("cancel", p.actions.last())
        assertTrue(p.old.mic && !p.next.mic)
        p.first.stopChat()
    }

    @Test
    fun unconfirmedManagedCloseNeverGrantsAudio() = runTest {
        val p = Pairing(this)
        p.start()
        p.send.offer()
        p.take.claim()
        p.send.refresh()
        p.releaseConfirmed = false
        p.send.confirm()
        assertTrue(p.old.closed && !p.next.mic && "release" !in p.actions)
        assertTrue(p.send.view.value.problem != null)
    }

    @Test
    fun oldOrDisabledVoiceProviderCannotFallThroughToChainedRecording() = runTest {
        val p = Pairing(this)
        p.prepare()
        p.live = false
        p.take.accept()
        p.take.view.first { it.problem != null }
        assertFalse(p.next.mic)
        assertFalse("dial" in p.actions)
        assertEquals(listOf("accept", "failed"), p.actions.takeLast(2))
    }

    @Test
    fun denialOrStaleGrantNeverAcceptsAndOnlyAFreshTapCanConnect() = runTest {
        val p = Pairing(this)
        p.prepare()
        p.take.visible.value = true
        var denied = false
        p.take.askForMicrophone(MicrophonePermission { no, _ -> no() }, this) { denied = !it }
        assertTrue(denied)
        var late: (() -> Unit)? = null
        p.take.askForMicrophone(MicrophonePermission { _, yes -> late = yes }, this) {}
        p.take.visible.value = false
        late!!.invoke()
        p.take.visible.value = true
        late!!.invoke()
        kotlinx.coroutines.yield()
        assertFalse(p.next.mic || "accept" in p.actions)
        p.take.askForMicrophone(MicrophonePermission { _, yes -> yes(); yes() }, this) {}
        p.take.view.first { it.phase == HandoffPhase.Connected }
        assertEquals(1, p.actions.count { it == "accept" })
        p.second.stopChat()
        p.second.chat.first { it.phase == VoicePhase.Off }
    }

    @Test
    fun changedChatBeforeAcceptanceNeverOpensMicrophone() = runTest {
        val p = Pairing(this)
        p.prepare()
        p.switched = true
        p.take.accept()
        assertFalse(p.next.mic)
        assertFalse("accept" in p.actions)
    }

    @Test
    fun lostAfterAnswerButBeforeProviderReadyClosesPeerAndReturnsToManualRetry() = runTest {
        val p = Pairing(this)
        p.prepare()
        p.next.started = false
        p.take.accept()
        p.second.chat.first { it.live && it.phase == VoicePhase.Listening }
        p.next.events.close()
        p.take.view.first { it.problem != null }
        assertTrue(p.next.closed && !p.next.mic)
        assertEquals(HandoffPhase.Ready, p.take.view.value.phase)
        assertEquals(listOf("dial", "settle-next", "failed"), p.actions.takeLast(3))
        assertFalse("connected" in p.actions)
        assertEquals(1, p.actions.count { it == "dial" })
    }

    @Test
    fun failedDialClosesMicrophoneAndRequiresAnotherTap() = runTest {
        val p = Pairing(this)
        p.prepare()
        p.refuse = true
        p.take.accept()
        p.take.view.first { it.problem != null }
        assertTrue(p.next.closed && !p.next.mic)
        assertEquals("failed", p.actions.last())
        assertEquals(1, p.actions.count { it == "dial" })
        assertFalse("connected" in p.actions)
    }

    @Test
    fun unmanagedOrMissingProofNeverOffersOrInterruptsAnOrdinaryCall() = runTest {
        for (unavailable in listOf(answer, answer.replace("call_key", "unused").dropLast(1) + ""","release_id":"managed"}""")) {
            val p = Pairing(this)
            p.original = unavailable
            p.start()
            assertFalse(p.first.chat.value.canOfferHandoff)
            assertEquals(null, p.first.handoffSource(p.chat))
            p.send.offer()
            assertEquals(HandoffProblem.Unavailable, p.send.view.value.problem)
            assertTrue(p.actions.isEmpty() && p.old.mic && !p.next.mic)
            p.first.stopChat()
            p.first.chat.first { it.phase == VoicePhase.Off }
        }
    }

    @Test
    fun cancelledAfterAnswerWaitsForItsOwnCloseAndBlocksRetryOnUnknownOutcome() = runTest {
        val p = Pairing(this)
        p.prepare()
        p.next.started = false
        p.releaseConfirmed = false
        val pause = CompletableDeferred<Unit>()
        p.closePause = pause
        p.take.accept()
        p.second.chat.first { it.live && it.phase == VoicePhase.Listening }
        p.second.stopChat()
        p.closing.await()
        assertTrue(p.next.closed && !p.next.mic)
        assertFalse("failed" in p.actions)
        pause.complete(Unit)
        p.take.view.first { it.problem != null }
        assertFalse("failed" in p.actions || "connected" in p.actions)
        assertFalse(p.take.view.value.phase == HandoffPhase.Ready)
        p.take.accept()
        assertEquals(1, p.actions.count { it == "dial" })
        assertEquals(1, p.opens)
    }

    @Test
    fun anUnmanagedDialAnswerCannotConnectOrUnlockAnotherAttempt() = runTest {
        val p = Pairing(this)
        p.prepare()
        p.incoming = answer
        p.take.accept()
        p.take.view.first { it.problem != null || it.phase == HandoffPhase.Connected }
        assertTrue(p.next.closed && !p.next.mic)
        assertFalse("connected" in p.actions || "failed" in p.actions)
        assertFalse(p.take.view.value.phase == HandoffPhase.Ready)
    }

    @Test
    fun onlyTheWinnerCanOfferWithTheNewProofAndDroppingItNeverOpensAnOrdinaryCall() = runTest {
        val p = Pairing(this)
        p.prepare()
        p.take.accept()
        p.take.view.first { it.phase == HandoffPhase.Connected }
        assertEquals(null, p.first.handoffSource(p.chat))
        assertTrue(p.second.chat.value.canOfferHandoff)
        val again = LiveHandoff(p.chat, p.second, { true }) { LiveCallExtras() }
        again.offer()
        assertEquals(listOf(key, newKey), p.offeredKeys)
        p.next.events.close()
        p.second.chat.first { it.phase == VoicePhase.Off }
        assertEquals(1, p.opens)
        assertEquals(1, p.actions.count { it == "dial" })
        assertFalse("failed" in p.actions)
    }

    @Test
    fun cancellingDuringAnUnansweredDialNeverClaimsTheProviderIsClosed() = runTest {
        val p = Pairing(this)
        p.prepare()
        val pause = CompletableDeferred<Unit>()
        p.dialPause = pause
        p.take.accept()
        p.dialling.await()
        p.second.stopChat()
        pause.complete(Unit)
        p.take.view.first { it.problem != null }
        assertTrue(p.next.closed && !p.next.mic)
        assertFalse("failed" in p.actions || "connected" in p.actions)
        assertFalse(p.take.view.value.phase == HandoffPhase.Ready)
        assertEquals(1, p.opens)
    }
}
