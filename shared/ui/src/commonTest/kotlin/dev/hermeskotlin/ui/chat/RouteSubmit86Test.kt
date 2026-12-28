package dev.hermeskotlin.ui.chat

import androidx.lifecycle.ViewModelStore
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.activeModelFallback
import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.ModelsApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.pet.PetApi
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.slash.SlashApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.voice.AudioApi
import dev.hermeskotlin.core.voice.NoDeviceDictation
import dev.hermeskotlin.core.voice.Recording
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.core.voice.SpokenAudio
import dev.hermeskotlin.core.voice.VoiceActivity
import dev.hermeskotlin.core.voice.VoiceKeepAlive
import dev.hermeskotlin.core.voice.VoiceRecorder
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlinx.coroutines.flow.first
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertNull
import dev.hermeskotlin.core.auth.VerifiedAccounts
import dev.hermeskotlin.core.models.RouteKind86
import dev.hermeskotlin.core.models.RouteRules86
import dev.hermeskotlin.core.models.RouteTarget86
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@OptIn(ExperimentalCoroutinesApi::class)
class RouteSubmit86Test : dev.hermeskotlin.ui.ResourceTest() {
    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher)
    private val viewModels = ViewModelStore()
    private val gateway = SavedGateway("https://route.example")
    private val target = ChatTarget(gateway, "s1", "Chat", profile = "work")
    private val code = RouteTarget86("other", "shared")
    private val rules = RouteRules86(true, mapOf(RouteKind86.Code to code, RouteKind86.Attachment to code))
    private val store = InMemoryKeyValueStore()
    private var running = false
    private var me = 0
    private var user: String? = "alice"
    private var catalog = """{"providers":[{"slug":"first","models":["shared","plain"]},{"slug":"other","models":["shared"]}]}"""
    private var answer = """{"session_id":"rt1","operation":"model","model":"shared","provider":"other","revision":5,"execution_generation":3}"""
    private val calls = mutableListOf<JsonObject>()
    private lateinit var connection: GatewayConnection
    private lateinit var vm: ChatViewModel
    private lateinit var host: ChatHost
    private lateinit var socket: FakeTransport

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() {
        viewModels.clear()
        scope.cancel()
        Dispatchers.resetMain()
    }

    private object NoRecorder : VoiceRecorder {
        override suspend fun record(activity: VoiceActivity, onLevel: (Float) -> Unit, onSpeech: () -> Unit): Recording =
            error("not recording in tests")

        override fun finish() = Unit
    }

    private object NoPlayer : SpeechPlayer {
        override suspend fun play(audio: SpokenAudio) = Unit
    }

    private inner class FakeTransport(authority: Boolean) : RpcTransport {
        private val inbound = Channel<String>(Channel.UNLIMITED)
        override val incoming: Flow<String> = inbound.receiveAsFlow()
        init {
            inbound.trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{"session_authority":$authority}}}""")
        }
        override suspend fun send(text: String) {
            val call = Json.parseToJsonElement(text).jsonObject
            val id = call["id"] ?: return
            calls += call
            val result = when (call["method"]?.jsonPrimitive?.content) {
                "session.resume", "session.create" -> """{"session_id":"rt1","stored_session_id":"s1","revision":4,"execution_generation":2,"running":$running,"info":{"model":"shared","provider":"first"}}"""
                "model.options" -> catalog
                "session.mutate" -> answer
                "config.set" -> """{"key":"model","value":"shared","scope":"session"}"""
                "prompt.submit" -> """{"status":"streaming"}"""
                else -> "{}"
            }
            if (result == "conflict") {
                inbound.send("""{"jsonrpc":"2.0","id":$id,"error":{"code":4001,"message":"revision_conflict","data":{"reason":"revision_conflict","revision":8,"execution_generation":7}}}""")
                return
            }
            if (result != "hold") inbound.send("""{"jsonrpc":"2.0","id":$id,"result":$result}""")
        }
        fun fallback() {
            inbound.trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"status.update","session_id":"rt1","payload":{"kind":"fallback","text":"Model fallback; using backup via first."}}}""")
        }
        fun finishSwitch(id: JsonElement) {
            inbound.trySend("""{"jsonrpc":"2.0","id":$id,"result":{"model":"shared","provider":"other","operation":"model"}}""")
        }
        override suspend fun close(code: Short, reason: String) { inbound.close() }
    }

    private suspend fun open(chat: ChatTarget = target, authority: Boolean = true) {
        if (::connection.isInitialized) {
            connection.stop()
            host.close()
            viewModels.clear()
        }
        val cookies = PersistentCookiesStorage(InMemoryKeyValueStore())
        val engine = MockEngineConfig()
        engine.dispatcher = dispatcher
        engine.addHandler { request ->
            val reply = when (request.url.encodedPath) {
                "/api/auth/ws-ticket" -> """{"ticket":"T","ttl_seconds":30}"""
                "/api/auth/me" -> {
                    me++
                    user?.let { """{"provider":"local","user_id":"$it"}""" } ?: "{}"
                }
                else -> "{}"
            }
            respond(reply, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = createHttpClient(MockEngine(engine), cookies)
        val auth = AuthApi(client, cookies)
        connection = GatewayConnection(auth, { _, _ -> FakeTransport(authority).also { socket = it } }, scope)
        val sessions = SessionsApi(client)
        host = ChatHost(connection, sessions, scope)
        vm = ChatViewModel(
            connection, host, LastChatStore(InMemoryKeyValueStore()), DraftStore(InMemoryKeyValueStore()),
            ModelsApi(connection), MediaApi(client), SlashApi(connection), sessions, ProfilesApi(client),
            SettingsStore(store, scope), PetApi(connection), JourneyApi(client), AudioApi(client),
            NoRecorder, NoPlayer, scope, BotsApi(connection), { null },
            object : VoiceKeepAlive {
                override fun hold(onEnd: () -> Unit, onLost: () -> Unit) = false
                override fun release() = Unit
            }, NoDeviceDictation, { _, _ -> null }, routeAccounts86 = VerifiedAccounts(connection, auth::me),
        )
        viewModels.put("route", vm)
        connection.start(chat.gateway.gatewayUrl)
        kotlinx.coroutines.withTimeout(5_000) {
            connection.state.first { it is ConnectionState.Connected }
            vm.open(chat)
            vm.picker.first { it.catalog != null && !it.loading }
            if (chat.storedSessionId != null) vm.state.first { it.runtimeSessionId == "rt1" }
        }
        calls.clear()
    }

    private suspend fun enable() {
        vm.routing86.verify()
        assertTrue(vm.routing86.save(vm.routing86.state.value, rules))
    }

    private fun sent(method: String) = calls.filter { it["method"]?.jsonPrimitive?.content == method }
    private fun JsonObject.params() = getValue("params").jsonObject
    private fun TestScope.send(text: String = "Refactor this function") {
        vm.composer.setTextAndPlaceCursorAtEnd(text)
        vm.send(null)
        runCurrent()
    }

    @Test
    fun normalComposerIsUntouchedUntilEnabledAndUnassignedUsesCurrent() = runTest(dispatcher) {
        open()
        send()
        assertEquals(0, me)
        assertTrue(sent("session.mutate").isEmpty())
        assertEquals(1, sent("prompt.submit").size)
        open()
        enable()
        send("Hello")
        assertTrue(sent("session.mutate").isEmpty())
        assertEquals(1, sent("prompt.submit").size)
    }

    @Test
    fun actualComposerRoutesOnceAndUsesFencedSessionMutationBeforeTheOriginalPrompt() = runTest(dispatcher) {
        open()
        enable()
        send()
        val pick = sent("session.mutate").single()
        val prompt = sent("prompt.submit").single()
        assertTrue(calls.indexOf(pick) < calls.indexOf(prompt))
        assertEquals("4", pick.params()["expected_revision"]?.jsonPrimitive?.content)
        assertEquals("2", pick.params()["expected_generation"]?.jsonPrimitive?.content)
        assertEquals("model", pick.params()["operation"]?.jsonPrimitive?.content)
        assertEquals(Json.parseToJsonElement("""{"model":"shared","provider":"other"}"""), pick.params()["payload"])
        assertEquals("Refactor this function", prompt.params()["text"]?.jsonPrimitive?.content)
        assertNull(prompt.params()["model"])
        assertEquals("other", vm.state.value.provider)
        assertTrue(sent("config.set").isEmpty())
        assertTrue(sent("session.create").isEmpty())
        assertTrue(sent("model.options").isEmpty())
        assertEquals(1, me)
    }

    @Test
    fun newChatStillChecksCostAndRulesMoveOnlyToItsCreatedSession() = runTest(dispatcher) {
        open(target.copy(storedSessionId = null))
        enable()
        send()
        assertNull(sent("session.create").single().params()["model"])
        assertEquals(1, sent("session.mutate").size)
        assertEquals(1, sent("prompt.submit").size)
        open(target.copy(storedSessionId = null))
        send()
        assertTrue(sent("session.mutate").isEmpty())
        open()
        send()
        assertEquals(1, sent("session.mutate").size)
    }

    @Test
    fun guardedPickNeverAutoConfirmsOrUploadsAndKeepsTheDraft() = runTest(dispatcher) {
        open()
        enable()
        answer = """{"status":"confirmation_required","confirm":"ask","confirm_message":"Cost warning"}"""
        vm.addAttachments(listOf(OutgoingAttachment("file", "sample.png", "image/png", byteArrayOf(1))))
        send("picture")
        assertNull(sent("session.mutate").single().params()["payload"]?.jsonObject?.get("confirm"))
        assertTrue(sent("image.attach_bytes").isEmpty())
        assertTrue(sent("prompt.submit").isEmpty())
        assertEquals("picture", vm.composer.text.toString())
        assertEquals("file", vm.attachments.value.single().id)
        assertEquals("Cost warning", vm.picker.value.confirm?.message)
        assertEquals("first", vm.state.value.provider)
    }

    @Test
    fun legacyUsesSessionOnlyAndManualPickTurnsItOffEvenAfterReopening() = runTest(dispatcher) {
        open(authority = false)
        enable()
        send()
        assertEquals("shared --provider other --session", sent("config.set").single().params()["value"]?.jsonPrimitive?.content)
        assertEquals(1, sent("prompt.submit").size)
        open()
        vm.selectModel(ModelOption("plain", "first"))
        runCurrent()
        calls.clear()
        send()
        assertTrue(sent("session.mutate").isEmpty())
        open()
        send()
        assertTrue(sent("session.mutate").isEmpty())
    }

    @Test
    fun reopeningVerifiesOwnerAndIsolatesEachGatewayProfileSessionAndBot() = runTest(dispatcher) {
        open()
        enable()
        for (other in listOf(
            target.copy(profile = "elsewhere"), target.copy(storedSessionId = "s2"),
            target.copy(gateway = SavedGateway("https://elsewhere.example")), target.copy(bot = BotIdentity("work", "Work")),
        )) {
            open(other)
            send()
            assertTrue(sent("session.mutate").isEmpty())
        }
        user = "bob"
        open()
        send()
        assertTrue(sent("session.mutate").isEmpty())
        assertFalse(vm.routing86.state.value.rules.enabled)
        user = "alice"
        open()
        send()
        assertEquals(1, sent("session.mutate").size)
    }

    @Test
    fun unverifiedOrForgedSettingsAreRefused() = runTest(dispatcher) {
        user = null
        open()
        vm.routing86.verify()
        assertFalse(vm.routing86.save(vm.routing86.state.value, rules))
        user = "alice"
        open()
        vm.routing86.verify()
        val page = vm.routing86.state.value
        val missing = RouteTarget86("other", "plain")
        assertFalse(vm.routing86.save(page, RouteRules86(true, mapOf(RouteKind86.Code to missing))))
        vm.open(target.copy(storedSessionId = "s2"))
        assertFalse(vm.routing86.save(page, rules))
    }

    @Test
    fun missingCatalogPairAndWrongOrDeferredSwitchKeepTextWithoutSubmitting() = runTest(dispatcher) {
        open()
        enable()
        for (reply in listOf("{}", """{"status":"deferred","model":"shared","provider":"other"}""",
            """{"model":"shared","provider":"first"}""")) {
            answer = reply
            open()
            send()
            assertTrue(sent("prompt.submit").isEmpty())
            assertEquals("Refactor this function", vm.composer.text.toString())
        }
        catalog = """{"providers":[{"slug":"first","models":["shared"]}]}"""
        open()
        send()
        assertTrue(sent("session.mutate").isEmpty())
        assertTrue(sent("prompt.submit").isEmpty())
        assertEquals("Refactor this function", vm.composer.text.toString())
    }

    @Test
    fun exactPairNeedsNoChangeAndAQueuedPromptNeverMutatesTheRunningChat() = runTest(dispatcher) {
        open()
        enable()
        vm.selectModel(ModelOption("shared", "other"))
        runCurrent()
        enable()
        calls.clear()
        send()
        assertTrue(sent("session.mutate").isEmpty())
        assertEquals(1, sent("prompt.submit").size)
        running = true
        open()
        vm.composer.setTextAndPlaceCursorAtEnd("Refactor this function")
        vm.send(dev.hermeskotlin.core.settings.RunningSend.Queue)
        runCurrent()
        assertTrue(sent("session.mutate").isEmpty())
        assertEquals("true", sent("prompt.submit").single().params()["queued"]?.jsonPrimitive?.content)
    }

    @Test
    fun aLiveFallbackKeepsServingTheChatWithoutAnAutomaticSwitch() = runTest(dispatcher) {
        open()
        enable()
        socket.fallback()
        runCurrent()
        assertEquals("backup", vm.state.value.activeModelFallback?.model)
        send()
        assertTrue(sent("session.mutate").isEmpty())
        assertTrue(sent("config.set").isEmpty())
        assertEquals(1, sent("prompt.submit").size)
        assertEquals("backup", vm.state.value.activeModelFallback?.model)
    }

    @Test
    fun aConflictingSelectionIsNotRetriedAgainstAnotherClientsRevision() = runTest(dispatcher) {
        open()
        enable()
        answer = "conflict"
        send()
        assertEquals(1, sent("session.mutate").size)
        assertTrue(sent("config.set").isEmpty())
        assertTrue(sent("prompt.submit").isEmpty())
        assertEquals("first", vm.state.value.provider)
        assertEquals("Refactor this function", vm.composer.text.toString())
    }

    @Test
    fun unverifiableSavedChatKeepsTheDraftUntilAUserChoosesManually() = runTest(dispatcher) {
        open()
        enable()
        user = null
        open()
        send()
        assertTrue(vm.routing86.state.value.failed)
        assertTrue(vm.routing86.state.value.rules.targets.isEmpty())
        assertTrue(sent("session.mutate").isEmpty())
        assertTrue(sent("prompt.submit").isEmpty())
        assertEquals("Refactor this function", vm.composer.text.toString())
        vm.selectModel(ModelOption("plain", "first"))
        runCurrent()
        calls.clear()
        vm.send(null)
        runCurrent()
        assertTrue(sent("session.mutate").isEmpty())
        assertEquals(1, sent("prompt.submit").size)
    }

    @Test
    fun manualSelectionWinsWhileAnAutomaticChangeIsPending() = runTest(dispatcher) {
        open()
        enable()
        answer = "hold"
        send()
        val pending = sent("session.mutate").single()
        answer = """{"model":"plain","provider":"first"}"""
        vm.selectModel(ModelOption("plain", "first"))
        runCurrent()
        socket.finishSwitch(pending.getValue("id"))
        runCurrent()
        assertFalse(vm.routing86.state.value.rules.enabled)
        assertEquals("plain", vm.state.value.model)
        assertEquals("Refactor this function", vm.composer.text.toString())
        assertTrue(sent("prompt.submit").isEmpty())
    }

    @Test
    fun leftChatNeverSubmitsOrPublishesAfterLateSwitch() = runTest(dispatcher) {
        open()
        enable()
        answer = "hold"
        send()
        val switch = sent("session.mutate").single()
        vm.open(target.copy(storedSessionId = "s2"))
        socket.finishSwitch(switch.getValue("id"))
        runCurrent()
        assertTrue(sent("prompt.submit").isEmpty())
        assertFalse(vm.routing86.state.value.rules.enabled)
        assertTrue(vm.composer.text.isEmpty())
        assertNull(vm.picker.value.confirm)
    }
}
