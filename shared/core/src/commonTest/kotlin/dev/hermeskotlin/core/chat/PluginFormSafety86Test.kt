package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import dev.hermeskotlin.core.sessions.SessionsApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PluginForms86LabelTest {
    private fun parse(fields: String) = pluginForm(Json.parseToJsonElement(
        """{"name":"luna-form-v1","attrs":{"revision":"1","fields":${JsonPrimitive(fields)}}}""",
    ), "studio", "job")

    private fun choice(a: String, b: String) = parse("""[["choice","color","Color",[["a","$a"],["b","$b"]]]]""")

    @Test
    fun emptyLookingFieldsAndOptionsInvalidateTheWholeForm() {
        for (blank in listOf("\u200B", " \uFEFF\u200D\u2060\u00A0", "\u034F\uFE0F", "\u3164", "\uDB40\uDD00")) {
            assertNull(parse("""[["toggle","ok","OK"],["text","title","$blank"]]"""))
            assertNull(choice("Blue", blank))
        }
    }

    @Test
    fun invisibleDifferencesDoNotMakeTwoChoicesDistinct() {
        assertNull(choice("Blue", "Bl\u200Bue"))
        assertNull(choice("Dark blue", " \u2060Dark\u00A0 blue\uFE0F "))
        assertNull(choice("Café", "Cafe\u0301"))
    }

    @Test
    fun comparisonDoesNotRewriteVisibleLabelsOrDiscardAccents() {
        val labels = listOf("👩\u200D🔬 Cafe", "👩\u200D🔬 Cafe\u0301")
        val field = assertNotNull(choice(labels.first(), labels.last())).fields.single() as PluginField.Choice
        assertEquals(labels, field.options.map { it.label })
    }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PluginForms86ReceiptTest {
    private val read = "plugin.studio.chat_result.v1"
    private val write = "plugin.studio.chat_form.v1"
    private val directive = """{"name":"luna-form-v1","attrs":{"revision":"1","fields":"[[\"toggle\",\"border\",\"Border\"]]"}}"""
    private val identity = """"plugin_id":"studio","kind":"result","id":"job","session_id":"s","revision":1"""

    private enum class Lost { Account, Visibility, Observer, Session, Snapshot }

    private suspend fun TestScope.afterHint(lost: Lost? = null, status: String = "accepted"): PluginFormStatus {
        val gateway = FakeGateway(backgroundScope)
        gateway.ready = { event("gateway.ready", payload = """{"session_authority":true}""") }
        gateway.http = { json("""{"session_id":"s","messages":[]}""") }
        var pending: FakeGateway.Call? = null
        gateway.answer = { call ->
            when (call.method) {
                "session.resume" -> """{"session_id":"s","stored_session_id":"s","subscription_id":"sub","running":false}"""
                "runtime.describe" -> """{"capabilities":["plugin-rpc-v1"]}"""
                "plugins.manage" -> """{"plugins":[{"key":"studio","name":"studio","status":"enabled","tools":["paint"]}]}"""
                read -> when {
                    pending == null -> """{"id":"job","revision":1,"text":"Label","directive":$directive}"""
                    lost == Lost.Snapshot -> """{"id":"job","revision":2,"text":"Updated"}"""
                    else -> call.error(4001)
                }
                write -> if (call.param("op") == "open") """{$identity,"status":"ready","directive":$directive}"""
                    else { pending = call; null }
                else -> "{}"
            }
        }
        val chat = ChatSession(FakeGateway.URL, "s", null, gateway.start(), SessionsApi(gateway.client), backgroundScope, "work")
        chat.start()
        chat.state.first { it.historyLoaded && it.runtimeSessionId == "s" }
        gateway.socket.push(event("tool.start", "s", """{"tool_id":"c","name":"paint"}"""))
        gateway.socket.push(event("tool.complete", "s", """{"tool_id":"c","result":{"luna_result_v1":"job"}}"""))
        testScheduler.runCurrent()
        val tool = chat.state.value.messages.filterIsInstance<ChatMessage.Assistant>().single().tools.single()
        val ref = assertNotNull(tool.pluginResult)
        val seen = mutableListOf<PluginResult>()
        val observer = backgroundScope.launch { chat.pluginResults(tool, StandardTestDispatcher(testScheduler)).collect { seen.add(it) } }
        testScheduler.runCurrent()
        val snapshot = seen.single()
        var account = true
        var visible = true
        val forms = assertNotNull(chat.pluginForms { account })
        val action = assertNotNull(forms.result(ref, snapshot) { visible })
        action.open()
        val answers = mapOf("border" to JsonPrimitive(true))
        val send = async { action.submit(answers) }
        testScheduler.runCurrent()
        assertEquals(PluginFormStatus.Sending, action.status.value)
        val submission = assertNotNull(pending)
        gateway.socket.push(event(read, "s", """{"id":"job","revision":2}"""))
        testScheduler.advanceTimeBy(300)
        testScheduler.runCurrent()
        assertEquals(2, gateway.sent(read).size)
        assertNull(forms.result(ref, snapshot) { true }) // No new interaction on the old revision.
        when (lost) {
            Lost.Account -> account = false
            Lost.Visibility -> visible = false
            Lost.Observer -> { observer.cancel(); observer.join() }
            Lost.Session -> chat.stop()
            Lost.Snapshot -> assertEquals(2L, seen.last().revision)
            null -> assertEquals(listOf(snapshot), seen)
        }
        gateway.socket.push(submission.reply("""{$identity,"status":"$status"}"""))
        send.await()
        action.submit(answers)
        assertEquals(listOf("open", "submit"), gateway.sent(write).map { it.param("op") })
        return action.status.value
    }

    @Test
    fun acceptedReceiptSurvivesANewerHintWhenRefreshFails() = runTest {
        assertEquals(PluginFormStatus.Accepted, afterHint())
    }

    @Test
    fun acceptedReceiptCannotCrossAnOwnershipChange() = runTest {
        for (lost in Lost.entries) assertEquals(PluginFormStatus.Stale, afterHint(lost), lost.name)
    }

    @Test
    fun invalidReceiptCannotReopenRetiredControls() = runTest {
        assertEquals(PluginFormStatus.Stale, afterHint(status = "invalid"))
    }
}
