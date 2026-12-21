package dev.hermeskotlin.ui.voice

import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.handsfree5.Handsfree5Settings
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.voice.AudioApi
import dev.hermeskotlin.core.voice.Recording
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.core.voice.SpokenAudio
import dev.hermeskotlin.core.voice.VoiceActivity
import dev.hermeskotlin.core.voice.VoiceRecorder
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Hermes ending the chained voice chat after a goodbye (B3-2, Hangup5Voice.kt). Invented words, a fake gateway. */
class Hangup5VoiceTest {
    private val gateway = GatewayUrl.parse("https://hermes.example.ts.net")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    /** The gateway's socket: creates the chat and takes prompts; the test writes the replies. */
    private class Socket : RpcTransport {
        private val inbound = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{}}}""")
        }
        val submits = MutableStateFlow<List<JsonObject>>(emptyList())
        override val incoming: Flow<String> = inbound.receiveAsFlow()
        override suspend fun send(text: String) {
            val message = Json.parseToJsonElement(text).jsonObject
            val id = message["id"] ?: return
            val result = when (message["method"]?.jsonPrimitive?.contentOrNull) {
                "session.create" -> """{"session_id":"rt9","stored_session_id":"stored-9","message_count":0,"messages":[],"info":{}}"""
                "prompt.submit" -> """{"status":"streaming"}""".also { submits.update { it + message } }
                else -> "{}"
            }
            inbound.trySend("""{"jsonrpc":"2.0","id":$id,"result":$result}""")
        }
        override suspend fun close(code: Short, reason: String) = Unit

        fun event(type: String, payload: String = "{}") {
            inbound.trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"$type","session_id":"rt9","payload":$payload}}""")
        }

        fun reply(text: String) {
            event("message.start")
            event("message.delta", """{"text":${kotlinx.serialization.json.JsonPrimitive(text)}}""")
            event("message.complete")
        }
    }

    /** Answers the first listen; every later one waits until it's cancelled. */
    private class OneSentence : VoiceRecorder {
        val recordings = MutableStateFlow(0)
        override suspend fun record(activity: VoiceActivity, onLevel: (Float) -> Unit, onSpeech: () -> Unit): Recording {
            recordings.update { it + 1 }
            onSpeech()
            if (recordings.value > 1) awaitCancellation()
            return Recording(byteArrayOf(1, 2, 3), "audio/wav", heardSpeech = true)
        }

        override fun finish() = Unit
    }

    private object Silent : SpeechPlayer {
        override suspend fun play(audio: SpokenAudio) = Unit
    }

    private suspend fun TestScope.chat(
        recorder: VoiceRecorder,
        spoken: SharedLog,
        on: Boolean,
        carried: Boolean = true,
    ): Pair<Socket, VoiceController> {
        val client = createHttpClient(
            MockEngine { request ->
                when (request.url.encodedPath) {
                    "/api/auth/ws-ticket" -> respond("""{"ticket":"T","ttl_seconds":30}""", HttpStatusCode.OK, json)
                    "/api/audio/transcribe" -> respond("""{"ok":true,"transcript":"That's all for now, thanks"}""", HttpStatusCode.OK, json)
                    "/api/audio/speak" -> {
                        val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
                        val said = body["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        spoken.add(said)
                        @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
                        val data = kotlin.io.encoding.Base64.encode(said.encodeToByteArray())
                        respond("""{"data_url":"data:audio/mpeg;base64,$data","mime_type":"audio/mpeg"}""", HttpStatusCode.OK, json)
                    }
                    else -> respond("""{"ok":true}""", HttpStatusCode.OK, json)
                }
            },
            PersistentCookiesStorage(InMemoryKeyValueStore()),
        )
        val socket = Socket()
        val connection = GatewayConnection(AuthApi(client, PersistentCookiesStorage(InMemoryKeyValueStore())), { _, _ -> socket }, backgroundScope)
        connection.start(gateway)
        connection.state.first { it is ConnectionState.Connected }
        val session = ChatSession(gateway, null, null, connection, SessionsApi(client), backgroundScope)
        session.start()
        val voice = VoiceController(AudioApi(client), recorder, Silent, backgroundScope, backgroundScope, speechStreams = { _, _ -> null })
        voice.options = VoiceOptions(handsfree5 = Handsfree5Settings(goodbyeEnds = on))
        // This fake gateway has no session authority; the instruction's own path is ChatSession's (core Hangup5Test).
        voice.hangup5.carried = { carried }
        voice.startChat(session, gateway, null)
        socket.submits.first { it.isNotEmpty() }
        return socket to voice
    }

    @Test
    fun theGoodbyePlaysWithoutTheMarkerAndThenTheChatEnds() = runTest {
        val recorder = OneSentence()
        val spoken = SharedLog()
        val (socket, voice) = chat(recorder, spoken, on = true)
        socket.reply("You're welcome, have a lovely evening!\n::hangup")
        val ended = voice.chat.first { it.phase == VoicePhase.Off }
        assertEquals(1, recorder.recordings.value, "the chat listened again after Hermes's goodbye")
        assertTrue(spoken.all.any { "lovely evening" in it }, "the goodbye wasn't said: ${spoken.all}")
        assertFalse(spoken.all.any { "::" in it || "hangup" in it }, "the marker was voiced: ${spoken.all}")
        assertFalse(ended.caption.orEmpty().contains("::"))
    }

    @Test
    fun offTheMarkerIsStillNeverSaidButTheChatGoesOn() = runTest {
        val recorder = OneSentence()
        val spoken = SharedLog()
        val (socket, voice) = chat(recorder, spoken, on = false)
        socket.reply("Bye for now!\n::hangup")
        recorder.recordings.first { it >= 2 }
        assertFalse(spoken.all.any { "::" in it }, "the marker was voiced: ${spoken.all}")
        assertTrue(voice.chat.value.phase != VoicePhase.Off)
        voice.stopChat()
    }

    @Test
    fun aReplyWithoutTheMarkerNeverEndsIt() = runTest {
        val recorder = OneSentence()
        val (socket, voice) = chat(recorder, SharedLog(), on = true)
        socket.reply("Sure, I've added it to the list.")
        recorder.recordings.first { it >= 2 }
        assertTrue(voice.chat.value.phase != VoicePhase.Off)
        voice.stopChat()
    }

    @Test
    fun aGatewayThatCantTakeTheInstructionSaysSoOnceAndTheChatGoesOn() = runTest {
        val recorder = OneSentence()
        val (socket, voice) = chat(recorder, SharedLog(), on = true, carried = false)
        socket.reply("Bye for now!\n::hangup")
        recorder.recordings.first { it >= 2 }
        assertTrue(voice.chat.value.phase != VoicePhase.Off)
        // Nothing was asked of Hermes, so a marker it wrote anyway ends nothing; the screen says why.
        assertTrue(socket.submits.value.single().let { it["params"]!!.jsonObject["api_text"] == null })
        voice.stopChat()
    }

    @Test
    fun theSwitchReachesTheVoiceOptionsAndStartsOff() {
        assertFalse(voiceOptionsOf(AppSettings()).handsfree5.goodbyeEnds)
        assertTrue(voiceOptionsOf(AppSettings(handsfree5 = Handsfree5Settings(goodbyeEnds = true))).handsfree5.goodbyeEnds)
    }
}
