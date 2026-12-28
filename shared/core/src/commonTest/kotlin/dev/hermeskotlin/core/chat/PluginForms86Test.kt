package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.GatewayEvent
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import dev.hermeskotlin.core.sessions.SessionMessage
import dev.hermeskotlin.core.sessions.SessionsApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PluginForms86Test {
    private val fields = """[["choice","size","Size",[["s","Small"],["l","Large"]]],["text","title","Title"],["toggle","border","Border"]]"""
    private fun directive(body: String = fields, rev: String = "1") =
        """{"name":"luna-form-v1","attrs":{"revision":"$rev","fields":${JsonPrimitive(body)}}}"""
    private fun card(d: String = directive(), plugin: String = "studio", id: String = "job") =
        """{"plugin_id":"$plugin","card_id":"$id","text":"Make a label","directive":$d}"""
    private fun live(payload: String) = (ChatState().reduce(GatewayEvent("plugin.card",
        Json.parseToJsonElement(payload), sessionId = "s", seq = null)).messages.single() as ChatMessage.Event).event as TranscriptEvent.PluginCard
    private val values = mapOf("size" to JsonPrimitive("l"), "title" to JsonPrimitive("Demo"), "border" to JsonPrimitive(false))

    @Test
    fun liveStoredAndResultUseTheSameTypedControlsAndKeepTheirTextAndFiles() {
        val shown = live(card())
        val form = assertNotNull(shown.form)
        assertEquals(1L, form.revision)
        assertEquals(listOf("size", "title", "border"), form.fields.map { it.id })
        assertEquals(listOf("Small", "Large"), assertIs<PluginField.Choice>(form.fields.first()).options.map { it.label })
        assertIs<PluginField.Text>(form.fields[1])
        assertIs<PluginField.Toggle>(form.fields.last())
        val meta = """{"display_text":"Make a label","plugin_card":{"plugin_id":"studio","card_id":"job","directive":${directive()}}}"""
        val row = SessionMessage(id = 2, sessionId = "s", role = "user", content = JsonPrimitive("note"),
            displayKind = "plugin_card", displayMetadata = Json.parseToJsonElement(meta))
        fun stored(message: SessionMessage) = (historyToMessages(listOf(message), "s").single() as ChatMessage.Event).event
        assertEquals(shown, stored(row))
        assertEquals(shown, stored(row.copy(displayMetadata = JsonPrimitive(meta))))
        assertNull((stored(row.copy(sessionId = "other")) as TranscriptEvent.PluginCard).form)
        assertNull((stored(row.copy(compacted = true)) as TranscriptEvent.PluginCard).form)
        val result = Json.parseToJsonElement("""{"id":"job","revision":1,"text":"Make a label","files":[{"name":"label.txt","base64":"YQ=="}],"directive":${directive()}}""").jsonObject
        val snapshot = assertNotNull(result.snapshot("studio", "job"))
        assertEquals(form, snapshot.form)
        assertEquals("label.txt", snapshot.media.single().name)
        assertEquals("Make a label", snapshot.text)
        assertNull(result.plusRevision(2).snapshot("studio", "job")?.form)
    }

    private fun JsonObject.plusRevision(n: Int) = JsonObject(this + ("revision" to JsonPrimitive(n)))

    @Test
    fun malformedUnownedOrUnboundedDirectivesStayInert() {
        val invalid = listOf(
            directive().replace("luna-form-v1", "other"), directive().replace("\"attrs\":", "\"method\":\"prompt.submit\",\"attrs\":"),
            directive().replace("\"revision\":", "\"url\":\"https://example.org\",\"revision\":"),
            directive(rev = "-1"), directive(rev = "01"), directive(rev = "9223372036854775808"),
            directive().replace("\"1\"", "1"), directive("[]"), directive("[".repeat(1800)),
            directive(fields.replace("title", "size")), directive(fields.replace("\"l\"", "\"s\"")),
            directive(fields.replace("Title", "x".repeat(97))), directive(fields.replace("text", "webview")),
            directive(fields.replace("Title", "\\u202eTitle")), directive(fields.replace("Title", "Title\",\"unexpected")),
            directive((1..9).joinToString(",", "[", "]") { """["text","f$it","Text"]""" }),
            directive(fields + " ".repeat(2048)), directive("{}"), "null",
        ).map { card(it) } + listOf(card(plugin = "studio.other"), card(plugin = " studio"), card(id = "../x"), card(id = "job "))
        for (payload in invalid) {
            val row = live(payload)
            assertNull(row.form, payload.take(200))
            assertEquals("Make a label", row.text)
        }
    }

    private val method = "plugin.studio.chat_form.v1"
    private val read = "plugin.studio.chat_result.v1"
    private val owner = """{"key":"studio","name":"studio","status":"enabled","tools":["paint"]}"""
    private val inventory = """{"plugins":[$owner]}"""
    private val capability = """{"capabilities":["plugin-rpc-v1"]}"""
    private fun receipt(status: String, kind: String = "card", revision: Int = 1): String {
        val extra = if (status == "ready") """, "directive":${directive()}""" else ""
        return """{"plugin_id":"studio","kind":"$kind","id":"job","session_id":"s","revision":$revision,"status":"$status"$extra}"""
    }
    private suspend fun TestScope.chat(authority: Boolean = true, profile: String? = "work"): Pair<ChatSession, FakeGateway> {
        val gateway = FakeGateway(backgroundScope)
        gateway.ready = { event("gateway.ready", payload = """{"session_authority":$authority}""") }
        gateway.http = { json("""{"session_id":"s","messages":[]}""") }
        gateway.answer = { call ->
            when (call.method) {
                "session.resume" -> """{"session_id":"s","stored_session_id":"s","subscription_id":"sub","running":false}"""
                "runtime.describe" -> capability
                "plugins.manage" -> inventory
                method -> receipt(if (call.param("op") == "open") "ready" else "accepted", call.param("kind")!!)
                read -> """{"id":"job","revision":1,"text":"Label","directive":${directive()}}"""
                else -> "{}"
            }
        }
        val chat = ChatSession(FakeGateway.URL, "s", null, gateway.start(), SessionsApi(gateway.client), backgroundScope, profile)
        chat.start()
        chat.state.first { it.historyLoaded && it.runtimeSessionId == "s" }
        gateway.socket.push(event("plugin.card", "s", card()))
        chat.state.first { it.messages.isNotEmpty() }
        return chat to gateway
    }
    private fun ChatSession.card() = (state.value.messages.first() as ChatMessage.Event).event as TranscriptEvent.PluginCard
    private fun ChatSession.action(current: () -> Boolean = { true }) = assertNotNull(pluginForms(current)?.card(card()))

    @Test
    fun onlyAValidatedExplicitSubmitSendsValuesAndOnlyOnceOnTheOriginalRoute() = runTest {
        val (chat, gateway) = chat()
        val action = chat.action()
        action.submit(values)
        assertTrue(gateway.sent(method).isEmpty())
        action.open()
        assertEquals(PluginFormStatus.Editing, action.status.value)
        assertEquals("work", gateway.sent("plugins.manage").single().param("profile"))
        assertFalse("values" in gateway.sent(method).single().getValue("params").jsonObject)
        for (bad in listOf(values - "border", values + ("other" to JsonPrimitive(true)),
            values + ("border" to JsonPrimitive("true")), values + ("size" to JsonPrimitive("other")),
            values + ("title" to JsonPrimitive(" ")), values + ("title" to JsonPrimitive("a".repeat(161))))) {
            action.submit(bad)
            assertEquals(PluginFormStatus.Invalid, action.status.value)
        }
        val first = async { action.submit(values) }
        val second = async { action.submit(values) }
        first.await(); second.await()
        action.submit(values)
        assertEquals(PluginFormStatus.Accepted, action.status.value)
        assertEquals(listOf("open", "submit"), gateway.sent(method).map { it.param("op") })
        val params = gateway.sent(method).last().getValue("params").jsonObject
        assertEquals(Json.parseToJsonElement("""{"session_id":"s","profile":"work","kind":"card","id":"job","revision":1,"op":"submit","values":{"size":"l","title":"Demo","border":false}}"""), params)
        assertTrue(gateway.sent("prompt.submit").isEmpty())
    }

    @Test
    fun lostCapabilityAmbiguousInventoryAndChangedOwnerNeverGetValues() = runTest {
        val (chat, gateway) = chat()
        val original = gateway.answer
        for (bad in listOf("{}", inventory.replace("enabled", "disabled"), inventory.replace("studio", "other"),
            """{"plugins":[$owner,$owner]}""", inventory.replace("\"key\":\"studio\"", "\"key\":\"other\""))) {
            val action = chat.action()
            gateway.answer = original
            action.open()
            gateway.answer = { call -> if (call.method == "plugins.manage") bad else original(call) }
            action.submit(values)
            assertEquals(PluginFormStatus.Unavailable, action.status.value)
        }
        gateway.answer = { if (it.method == "runtime.describe") "{}" else original(it) }
        val action = chat.action()
        action.open()
        assertEquals(PluginFormStatus.Unavailable, action.status.value)
        assertTrue(gateway.sent(method).all { it.param("op") == "open" })
        val (old, legacy) = chat(authority = false)
        assertNull(old.pluginForms { true })
        assertTrue(legacy.sent(method).isEmpty())
    }

    @Test
    fun staleAndMismatchedRepliesAreNotSuccessOrPermissionToSubmit() = runTest {
        val (chat, gateway) = chat()
        val original = gateway.answer
        for (bad in listOf(receipt("ready", revision = 2), receipt("ready", "result"), receipt("stale"),
            receipt("ready").replace("Title", "Other"), receipt("ready").replace("studio", "other"),
            receipt("ready").replace("job", "another"), receipt("ready").replace("\"session_id\":\"s\"", "\"session_id\":\"t\""))) {
            gateway.answer = { if (it.method == method) bad else original(it) }
            val action = chat.action()
            action.open(); action.submit(values)
            assertEquals(PluginFormStatus.Stale, action.status.value)
        }
        assertTrue(gateway.sent(method).all { it.param("op") == "open" })
        gateway.answer = original
        val action = chat.action()
        action.open()
        gateway.answer = { if (it.method == method) receipt("accepted", revision = 3) else original(it) }
        action.submit(values)
        assertEquals(PluginFormStatus.Unconfirmed, action.status.value)
        action.submit(values)
        assertEquals(1, gateway.sent(method).count { it.param("op") == "submit" })
    }

    @Test
    fun closedChatOwnerChangeAndLostSocketFencePendingAndLateCalls() = runTest {
        val (chat, gateway) = chat()
        var current = true
        val action = chat.action { current }
        action.open()
        val original = gateway.answer
        gateway.answer = { if (it.method == "plugins.manage") { current = false; inventory } else original(it) }
        action.submit(values)
        assertEquals(PluginFormStatus.Stale, action.status.value)
        current = true
        gateway.answer = original
        val pending = chat.action { current }
        pending.open()
        gateway.answer = { if (it.method == method) { current = false; receipt("accepted") } else original(it) }
        pending.submit(values)
        assertEquals(PluginFormStatus.Stale, pending.status.value)
        gateway.answer = original
        val stopped = chat.action()
        stopped.open(); chat.stop(); stopped.submit(values)
        assertEquals(PluginFormStatus.Stale, stopped.status.value)
        assertEquals(1, gateway.sent(method).count { it.param("op") == "submit" })
        val (next, other) = chat()
        val detached = next.action()
        detached.open(); other.connection.stop(); detached.submit(values)
        assertEquals(PluginFormStatus.Stale, detached.status.value)
        assertEquals(1, other.sent(method).size)
    }

    @Test
    fun missingMethodTimeoutCancellationAndRejectedEditsNeverAutoRetry() = runTest {
        val (chat, gateway) = chat()
        val original = gateway.answer
        val action = chat.action()
        gateway.answer = { if (it.method == method) it.error(-32601) else original(it) }
        action.open()
        assertEquals(PluginFormStatus.Unavailable, action.status.value)
        gateway.answer = original
        action.open()
        gateway.answer = { if (it.method == method) receipt("invalid") else original(it) }
        action.submit(values)
        assertEquals(PluginFormStatus.Invalid, action.status.value)
        gateway.answer = { if (it.method == method) null else original(it) }
        val pending = async { action.submit(values) }
        testScheduler.runCurrent()
        assertEquals(PluginFormStatus.Sending, action.status.value)
        pending.await()
        assertEquals(PluginFormStatus.Unconfirmed, action.status.value)
        action.submit(values)
        assertEquals(2, gateway.sent(method).count { it.param("op") == "submit" })
        val checking = launch { action.open() }
        testScheduler.runCurrent()
        assertEquals(PluginFormStatus.Opening, action.status.value)
        checking.cancel(); checking.join()
        assertEquals(PluginFormStatus.Unavailable, action.status.value)
    }

    @Test
    fun resultSubmitIsScopedToTheRegisteredToolAndItsLiveSnapshotNotAParsedCopy() = runTest {
        val (chat, gateway) = chat(profile = null)
        val original = gateway.answer
        gateway.answer = { if (it.method == read) original(it)!!.dropLast(1) + ",\"final\":true}" else original(it) }
        gateway.socket.push(event("tool.start", "s", """{"tool_id":"c","name":"paint"}"""))
        gateway.socket.push(event("tool.complete", "s", """{"tool_id":"c","result":{"luna_result_v1":"job"}}"""))
        testScheduler.runCurrent()
        val tool = chat.state.value.messages.filterIsInstance<ChatMessage.Assistant>().single().tools.single()
        val ref = assertNotNull(tool.pluginResult)
        val snapshots = mutableListOf<PluginResult>()
        val job = backgroundScope.launch { chat.pluginResults(tool, StandardTestDispatcher(testScheduler)).collect { snapshots.add(it) } }
        testScheduler.runCurrent()
        val result = snapshots.single()
        val forms = assertNotNull(chat.pluginForms { true })
        assertNull(forms.result(ref, result.copy()) { true })
        assertNull(pluginResultId(Json.parseToJsonElement("""{"luna_result_v1":"job","kyllene_result_v1":"other"}""")))
        val action = assertNotNull(forms.result(ref, result) { true })
        action.open(); action.submit(values)
        assertEquals(PluginFormStatus.Accepted, action.status.value)
        assertEquals(listOf("open", "submit"), gateway.sent(method).map { it.param("op") })
        assertTrue(gateway.sent(method).all { it.param("kind") == "result" && it.param("profile") == null })
        val changed = assertNotNull(forms.result(ref, result) { true })
        changed.open()
        gateway.answer = { if (it.method == "plugins.manage") inventory.replace("paint", "renamed") else original(it) }
        changed.submit(values)
        assertEquals(PluginFormStatus.Unavailable, changed.status.value)
        assertEquals(1, gateway.sent(method).count { it.param("op") == "submit" })
        gateway.answer = original
        val retired = assertNotNull(forms.result(ref, result) { true })
        retired.open()
        // Even a final snapshot cannot authorize another send after an unexpected newer hint.
        gateway.socket.push(event(read, "s", """{"id":"job","revision":2}"""))
        testScheduler.runCurrent()
        retired.submit(values)
        assertEquals(PluginFormStatus.Stale, retired.status.value)
        assertEquals(1, gateway.sent(read).size)
        assertEquals(1, gateway.sent(method).count { it.param("op") == "submit" })
        job.cancel(); job.join()
        assertNull(forms.result(ref, result) { true })
    }

    @Test
    fun resultOwnershipAndNewHintsFenceEditsEvenWhenTheNextReadFails() = runTest {
        val (chat, gateway) = chat()
        gateway.socket.push(event("tool.start", "s", """{"tool_id":"c","name":"paint"}"""))
        gateway.socket.push(event("tool.complete", "s", """{"tool_id":"c","result":{"kyllene_result_v1":"job"}}"""))
        testScheduler.runCurrent()
        val tool = chat.state.value.messages.filterIsInstance<ChatMessage.Assistant>().single().tools.single()
        val snapshots = mutableListOf<PluginResult>()
        backgroundScope.launch { chat.pluginResults(tool, StandardTestDispatcher(testScheduler)).collect { snapshots.add(it) } }
        testScheduler.runCurrent()
        val snapshot = snapshots.single()
        val forms = assertNotNull(chat.pluginForms { true })
        val ref = assertNotNull(tool.pluginResult)
        assertNull(forms.result(ref.copy(tool = "other"), snapshot) { true })
        val action = assertNotNull(forms.result(ref, snapshot) { true })
        action.open()
        assertEquals("result", gateway.sent(method).single().param("kind"))
        val original = gateway.answer
        gateway.answer = { if (it.method == read) it.error(4001) else original(it) }
        gateway.socket.push(event(read, "s", """{"id":"job","revision":2}"""))
        testScheduler.runCurrent()
        action.submit(values)
        assertEquals(PluginFormStatus.Stale, action.status.value)
        assertEquals(1, gateway.sent(method).size)
    }
}
