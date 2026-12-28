package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.models.HiddenTurnRunner
import dev.hermeskotlin.core.models.ModelOption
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
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ReplyCompareModel85Test {
    private class FakeTransport : RpcTransport {
        private val inbound = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{}}}""")
        }
        override val incoming = inbound.receiveAsFlow()
        val sent = mutableListOf<JsonObject>()
        fun calls(method: String) = sent.filter { it["method"]?.jsonPrimitive?.content == method }.map { it.getValue("params").jsonObject }

        override suspend fun send(text: String) {
            val call = Json.parseToJsonElement(text).jsonObject
            sent += call
            val id = call["id"] ?: return
            val result = when (call["method"]?.jsonPrimitive?.content) {
                "session.create" -> """{"session_id":"hidden","stored_session_id":"other"}"""
                "prompt.submit" -> {
                    inbound.send("""{"jsonrpc":"2.0","method":"event","params":{"type":"message.complete","session_id":"hidden","payload":{"text":"Alternative","status":"complete"}}}""")
                    "{}"
                }
                else -> "{}"
            }
            inbound.send("""{"jsonrpc":"2.0","id":$id,"result":$result}""")
        }

        override suspend fun close(code: Short, reason: String) { inbound.close() }
    }

    @Test
    fun aConsumedConfirmationCannotSubmitAnotherTurnOrDismissANewerPick() = runTest {
        val config = MockEngineConfig()
        config.dispatcher = StandardTestDispatcher(testScheduler)
        config.addHandler { request ->
            val body = when (request.url.encodedPath) {
                "/api/auth/ws-ticket" -> """{"ticket":"T","ttl_seconds":30}"""
                else -> """{"session_id":"chat","messages":[{"id":1,"role":"user","content":"Sample"},{"id":2,"role":"assistant","content":"Original"}]}"""
            }
            respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = createHttpClient(MockEngine(config))
        val socket = FakeTransport()
        val connection = GatewayConnection(AuthApi(client, PersistentCookiesStorage(InMemoryKeyValueStore())), { _, _ -> socket }, backgroundScope)
        val url = GatewayUrl.parse("https://gateway.example.test")
        connection.start(url)
        connection.state.first { it is ConnectionState.Connected }
        val chat = ChatSession(url, "chat", null, connection, SessionsApi(client), backgroundScope, profile = "work")
        chat.start()
        val reply = chat.state.first { it.historyLoaded }.messages.filterIsInstance<ChatMessage.Assistant>().single()
        val actions = ReplyModelActions(chat, HiddenTurnRunner(connection), backgroundScope)
        fun pick(provider: String): PendingReplyModel {
            actions.picking = ReplyModelAction.Compare to reply.key
            actions.pick(ModelOption("small", provider))
            return assertNotNull(actions.confirming)
        }
        val first = pick("one")
        assertTrue(socket.calls("session.create").isEmpty())
        actions.run(first)
        actions.run(first)
        runCurrent()
        assertEquals(1, socket.calls("prompt.submit").size)
        assertEquals("work", socket.calls("session.create").single()["profile"]?.jsonPrimitive?.content)
        val second = pick("two")
        actions.run(first)
        assertSame(second, actions.confirming)
        actions.run(second)
        runCurrent()
        assertEquals(2, socket.calls("prompt.submit").size)
        assertEquals(listOf("one", "two"), socket.calls("session.create").map { it.getValue("provider").jsonPrimitive.content })
        assertTrue(socket.calls("session.create").all { it.getValue("hidden").jsonPrimitive.content == "true" })
        assertTrue(socket.calls("prompt.submit").all { it.getValue("text").jsonPrimitive.content == "Sample" })
        assertTrue(socket.calls("config.set").isEmpty())
        assertEquals("Original", chat.state.value.messages.filterIsInstance<ChatMessage.Assistant>().single().text)
        val answers = actions.comparisons.getValue(reply.key)
        assertEquals(listOf("one", "two"), answers.map { it.requested.provider })
        assertTrue(answers.all { it.done && it.text == "Alternative" && it.error == null })
        actions.dismissComparison(reply.key, answers.first())
        assertEquals("two", actions.comparisons.getValue(reply.key).single().requested.provider)
        val third = pick("three")
        connection.stop()
        actions.run(third)
        runCurrent()
        assertEquals(2, socket.calls("prompt.submit").size)
        assertNotNull(actions.comparisons.getValue(reply.key).last().error)
        chat.stop()
    }
}
