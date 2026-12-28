package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.PluginField
import dev.hermeskotlin.core.chat.PluginForm
import dev.hermeskotlin.core.chat.PluginFormStatus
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PluginFormView86Test {
    private val form = PluginForm("studio", "job", 1, listOf(
        PluginField.Choice("size", "Size", listOf(PluginField.Option("s", "Small"), PluginField.Option("l", "Large"))),
        PluginField.Text("title", "Title"), PluginField.Toggle("border", "Border"),
    ))

    @Test
    fun opensOnlyOnTapAndSendsOnlyVisibleAnswersInBothThemes() {
        for (theme in listOf(ColorScheme.Light, ColorScheme.Dark)) runComposeUiTest {
            var status by mutableStateOf(PluginFormStatus.Closed)
            val sent = mutableListOf<Map<String, JsonPrimitive>>()
            var opens = 0
            setContent {
                HermesTheme(theme) {
                    Column(Modifier.size(360.dp, 280.dp).verticalScroll(rememberScrollState())) {
                        PluginFormView(form, status, onOpen = { opens++; status = PluginFormStatus.Opening }) {
                            sent.add(it)
                            status = PluginFormStatus.Sending
                        }
                    }
                }
            }
            onNodeWithText("Open form").assertIsDisplayed()
            assertEquals(0, opens)
            onNodeWithText("Open form").performClick()
            onNodeWithText("Checking form…").assertIsDisplayed()
            assertEquals(1, opens)
            runOnUiThread { status = PluginFormStatus.Editing }
            onNodeWithText("Send answers").assertIsNotEnabled()
            onNodeWithText("Large").performScrollTo().performClick().assertIsSelected()
            onNode(hasSetTextAction()).performScrollTo().performTextInput("Example")
            onNodeWithText("Border").performScrollTo().performClick().assertIsOn()
            assertTrue(sent.isEmpty())
            onNodeWithText("Send answers").performScrollTo().assertIsDisplayed().performClick()
            onNodeWithText("Sending…").performScrollTo().assertIsNotEnabled()
            assertEquals(mapOf("size" to JsonPrimitive("l"), "title" to JsonPrimitive("Example"), "border" to JsonPrimitive(true)), sent.single())
            runOnUiThread { status = PluginFormStatus.Invalid }
            onNodeWithText("Check your answers and try again.").performScrollTo().assertIsDisplayed()
            onNodeWithText("Example").performScrollTo().assertIsDisplayed()
            runOnUiThread { status = PluginFormStatus.Accepted }
            onNodeWithText("Answers received.").assertIsDisplayed()
            onNodeWithText("Send answers").assertDoesNotExist()
        }
    }

    @Test
    fun newRevisionClearsDraftAndAnUncertainWriteCanOnlyBeChecked() = runComposeUiTest {
        var shown by mutableStateOf(form)
        var status by mutableStateOf(PluginFormStatus.Editing)
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Column(Modifier.size(360.dp, 440.dp).verticalScroll(rememberScrollState())) {
                    PluginFormView(shown, status, onOpen = {}, onSubmit = { error("No automatic submit") })
                }
            }
        }
        onNode(hasSetTextAction()).performTextInput("Private draft")
        onNodeWithText("Private draft").assertExists()
        runOnUiThread { shown = form.copy(revision = 2) }
        onNodeWithText("Private draft").assertDoesNotExist()
        runOnUiThread { status = PluginFormStatus.Unconfirmed }
        onNodeWithText("Send answers").assertDoesNotExist()
        onNodeWithText("Check form").performScrollTo().assertIsDisplayed()
        runOnUiThread { status = PluginFormStatus.Stale }
        onNodeWithText("This form is no longer current.").assertIsDisplayed()
        onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun aStoredTranscriptCardOpensAndSubmitsThroughTheRealChatBinding() = roundTrip(result = false)

    @Test
    fun resultWithFileOpensAndSubmitsThenDismissesWithoutHidingTheReply() = roundTrip(result = true)

    private fun roundTrip(result: Boolean) = runComposeUiTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val socket = FormTransport()
        val client = createHttpClient(MockEngine { request ->
            val body = when (request.url.encodedPath) {
                "/api/auth/ws-ticket" -> """{"ticket":"T","ttl_seconds":30}"""
                "/api/sessions/chat/messages" -> if (result) """{"session_id":"chat","messages":[
                    {"id":1,"role":"assistant","content":"","tool_calls":[{"id":"c","function":{"name":"paint","arguments":"{}"}}]},
                    {"id":2,"role":"tool","tool_call_id":"c","content":"{\"luna_result_v1\":\"job\"}"},
                    {"id":3,"role":"assistant","content":"Ordinary reply"}]}"""
                else """{"session_id":"chat","messages":[{"role":"user","id":1,
                    "session_id":"chat","content":"note","display_kind":"plugin_card","display_metadata":{
                    "display_text":"Label preview","plugin_card":{"plugin_id":"studio","card_id":"job","directive":${socket.directive}}}}]}"""
                else -> error("Unexpected route")
            }
            respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val link = GatewayConnection(AuthApi(client, PersistentCookiesStorage(InMemoryKeyValueStore())), { _, _ -> socket }, scope)
        val url = GatewayUrl.parse("https://gateway.example.test")
        val chat = ChatSession(url, "chat", null, link, SessionsApi(client), scope, profile = "work")
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.STARTED }
        }
        try {
            link.start(url)
            chat.start()
            waitUntil(timeoutMillis = 10_000) { chat.state.value.historyLoaded && chat.state.value.runtimeSessionId == "chat" }
            val messages = chat.state.value.messages
            setContent {
                HermesTheme(ColorScheme.Light) {
                    val screenScope = rememberCoroutineScope()
                    val session = remember { ResultSession(chat, screenScope, owner.lifecycle, mutableStateSetOf()) { true } }
                    CompositionLocalProvider(LocalResultSession provides session) {
                        Column(Modifier.size(360.dp, 460.dp).verticalScroll(rememberScrollState())) {
                            if (result) AssistantReply(messages.filterIsInstance<ChatMessage.Assistant>().single(), null, null, true)
                            else TranscriptEventRow(messages.filterIsInstance<ChatMessage.Event>().single().event)
                        }
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Label preview").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Label preview").performScrollTo().assertIsDisplayed()
            if (result) onNodeWithText("label.txt").performScrollTo().assertIsDisplayed()
            assertTrue(socket.calls.isEmpty())
            onNodeWithText("Open form").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Border").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Border").performScrollTo().performClick()
            onNodeWithText("Send answers").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Answers received.").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(listOf("open", "submit"), socket.calls.map { it.getValue("op").jsonPrimitive.content })
            val kind = if (result) "result" else "card"
            assertEquals(Json.parseToJsonElement("""{"session_id":"chat","profile":"work","kind":"$kind","id":"job","revision":1,"op":"submit","values":{"border":true}}"""), socket.calls.last())
            if (result) {
                onNodeWithContentDescription("Dismiss").performScrollTo().performClick()
                onNodeWithText("Label preview").assertDoesNotExist()
                onNodeWithText("label.txt").assertDoesNotExist()
                onNodeWithText("Answers received.").assertDoesNotExist()
                onNodeWithText("Ordinary reply", substring = true).performScrollTo().assertIsDisplayed()
            }
        } finally {
            chat.stop(); link.stop(); scope.cancel(); client.close()
        }
    }

    private class FormTransport : RpcTransport {
        val directive = """{"name":"luna-form-v1","attrs":{"revision":"1","fields":"[[\"toggle\",\"border\",\"Border\"]]"}}"""
        val calls = CopyOnWriteArrayList<JsonObject>()
        private val frames = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{"session_authority":true}}}""")
        }
        override val incoming = frames.receiveAsFlow()
        override suspend fun close(code: Short, reason: String) { frames.close() }
        override suspend fun send(text: String) {
            val frame = Json.parseToJsonElement(text).jsonObject
            val id = frame["id"] ?: return
            val result = when (frame["method"]?.jsonPrimitive?.content) {
                "session.resume" -> """{"session_id":"chat","running":false}"""
                "runtime.describe" -> """{"capabilities":["plugin-rpc-v1"]}"""
                "plugins.manage" -> """{"plugins":[{"key":"studio","name":"studio","status":"enabled","tools":["paint"]}]}"""
                "plugin.studio.chat_result.v1" -> """{"id":"job","revision":1,"text":"Label preview","directive":$directive,
                    "files":[{"name":"label.txt","base64":"YQ=="}]}"""
                "plugin.studio.chat_form.v1" -> {
                    val params = frame.getValue("params").jsonObject
                    calls.add(params)
                    val status = if (params["op"] == JsonPrimitive("open")) "ready" else "accepted"
                    val extra = if (status == "ready") """, "directive":$directive""" else ""
                    """{"plugin_id":"studio","kind":${params["kind"]},"id":"job","session_id":"chat","revision":1,"status":"$status"$extra}"""
                }
                "prompt.submit" -> error("A plugin card is not a prompt")
                else -> "{}"
            }
            // The RPC reader accepts one JSON document per line, also for batched frames.
            frames.send("""{"jsonrpc":"2.0","id":$id,"result":${Json.parseToJsonElement(result)}}""")
        }
    }
}
