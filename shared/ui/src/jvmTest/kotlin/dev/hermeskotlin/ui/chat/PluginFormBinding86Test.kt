package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.PluginResultRef
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.TranscriptEvent
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.designsystem.HermesTheme
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertSame

@OptIn(ExperimentalTestApi::class)
class PluginFormView86BindingTest {
    @Test
    fun replayedCardReplacesTheActionEvenWhenItsContentIsIdentical() = withSession { session, card ->
        var shown by mutableStateOf(card.copy(), referentialEqualityPolicy())
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalResultSession provides session) { TranscriptEventRow(shown) }
            }
        }
        onNodeWithText("Open form").performClick()
        awaitText("This form is no longer current.")
        runOnUiThread { shown = card }
        onNodeWithText("Open form").performClick()
        awaitText("Border")
    }

    @Test
    fun anEqualUnobservedSnapshotCannotInheritTheObservedAction() = withSession { session, _ ->
        val ref = PluginResultRef("paint", "job")
        val tool = ToolActivity("c", "paint", completed = true, pluginResult = ref)
        val reply = ChatMessage.Assistant("reply", tools = listOf(tool))
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalResultSession provides session) { AssistantReply(reply, null, null, true) }
            }
        }
        awaitText("Open form")
        val entry = runOnUiThread { session.visible.getValue(ref) }
        val live = assertNotNull(entry.snapshot)
        val copy = live.copy()
        // The observer can stop and publish equal content again before the next frame.
        runOnUiThread { entry.snapshot = null; entry.snapshot = copy }
        onNodeWithText("Open form").assertDoesNotExist()
        onNodeWithText("Preview").assertExists()
        runOnUiThread { entry.snapshot = live }
        assertSame(live, entry.snapshot)
        onNodeWithText("Open form").assertExists()
    }

    private fun ComposeUiTest.awaitText(text: String) = waitUntil(timeoutMillis = 5_000) {
        onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun withSession(test: ComposeUiTest.(ResultSession, TranscriptEvent.PluginCard) -> Unit) = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val socket = BindingTransport()
        val client = createHttpClient(MockEngine { request ->
            val body = when (request.url.encodedPath) {
                "/api/auth/ws-ticket" -> """{"ticket":"T","ttl_seconds":30}"""
                "/api/sessions/s/messages" -> """{"session_id":"s","messages":[]}"""
                else -> error("Unexpected route")
            }
            respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val link = GatewayConnection(AuthApi(client, PersistentCookiesStorage(InMemoryKeyValueStore())), { _, _ -> socket }, scope)
        val url = GatewayUrl.parse("https://gateway.example.test")
        val chat = ChatSession(url, "s", null, link, SessionsApi(client), scope, profile = "work")
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.STARTED }
        }
        try {
            link.start(url)
            chat.start()
            waitUntil(timeoutMillis = 10_000) { chat.state.value.historyLoaded && chat.state.value.runtimeSessionId == "s" }
            socket.postCard()
            waitUntil(timeoutMillis = 5_000) { chat.state.value.messages.isNotEmpty() }
            val card = (chat.state.value.messages.single() as ChatMessage.Event).event as TranscriptEvent.PluginCard
            test(ResultSession(chat, scope, owner.lifecycle, mutableStateSetOf()) { true }, card)
        } finally {
            chat.stop(); link.stop(); scope.cancel(); client.close()
        }
    }
}

private class BindingTransport : RpcTransport {
    private val directive = """{"name":"luna-form-v1","attrs":{"revision":"1","fields":"[[\"toggle\",\"border\",\"Border\"]]"}}"""
    private val frames = Channel<String>(Channel.UNLIMITED).apply {
        trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{"session_authority":true}}}""")
    }
    override val incoming = frames.receiveAsFlow()
    override suspend fun close(code: Short, reason: String) { frames.close() }

    fun postCard() {
        val payload = """{"plugin_id":"studio","card_id":"job","text":"Label","directive":$directive}"""
        frames.trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"plugin.card","session_id":"s","payload":$payload}}""")
    }

    override suspend fun send(text: String) {
        val frame = Json.parseToJsonElement(text).jsonObject
        val id = frame["id"] ?: return
        val result = when (frame["method"]?.jsonPrimitive?.content) {
            "session.resume" -> """{"session_id":"s","running":false}"""
            "runtime.describe" -> """{"capabilities":["plugin-rpc-v1"]}"""
            "plugins.manage" -> """{"plugins":[{"key":"studio","name":"studio","status":"enabled","tools":["paint"]}]}"""
            "plugin.studio.chat_result.v1" -> """{"id":"job","revision":1,"text":"Preview","directive":$directive}"""
            "plugin.studio.chat_form.v1" -> """{"plugin_id":"studio","kind":"card","id":"job","session_id":"s","revision":1,"status":"ready","directive":$directive}"""
            else -> "{}"
        }
        frames.send("""{"jsonrpc":"2.0","id":$id,"result":$result}""")
    }
}
