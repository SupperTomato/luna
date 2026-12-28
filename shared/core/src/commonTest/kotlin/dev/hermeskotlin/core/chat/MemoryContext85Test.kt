package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import dev.hermeskotlin.core.sessions.SessionsApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MemoryContext85Test {
    @Test
    fun theInspectorKeepsSkippedFilesEvenWhenThereIsNoCategorySplit() {
        val reply = HermesJson.parseToJsonElement(
            """{"categories":[],"context_files":[
                {"label":"Notes","path":"/work/notes.md","status":"skipped","loaded":false,"chars":300,"est_tokens":0},
                {"path":"/other/notes.md","chars":null,"status":null}
            ]}""",
        ).jsonObject
        val result = ContextBreakdown.parse(reply)!!
        assertFalse(result.isEmpty)
        val skipped = result.files.first()
        assertFalse(skipped.loaded)
        assertEquals(300L, skipped.chars)
        assertEquals("skipped", skipped.status)
        assertEquals("notes.md", result.files.last().label)
        assertNull(result.files.last().status)
        assertNull(result.files.last().chars)
    }

    @Test
    fun contextAndExplicitHandoffUseTheAttachedRuntimeNotTheStoredId() = runTest {
        val gateway = FakeGateway(backgroundScope).apply {
            http = { json("""{"messages":[]}""") }
            answer = { call ->
                when (call.method) {
                    "session.resume" -> """{"session_id":"runtime","running":false}"""
                    "session.context_breakdown" -> """{"categories":[{"id":"memory","label":"Memory","tokens":42}],"context_used":42,"context_max":8000}"""
                    "handoff.request" -> """{"queued":true,"platform":"telegram","session_key":"stored","home_name":"Demo"}"""
                    "handoff.state" -> """{"state":"completed","platform":"telegram","error":""}"""
                    else -> "{}"
                }
            }
        }
        val chat = ChatSession(FakeGateway.URL, "stored", null, gateway.start(), SessionsApi(gateway.client), backgroundScope)
        chat.start()
        chat.state.first { it.runtimeSessionId == "runtime" && it.historyLoaded }
        assertEquals(42L, chat.contextBreakdown()?.categories?.single()?.tokens)
        assertTrue(gateway.sent("handoff.request").isEmpty())
        chat.handoff(" Telegram ")
        assertEquals("telegram", gateway.sent("handoff.request").single().param("platform"))
        for (method in listOf("session.context_breakdown", "handoff.request", "handoff.state")) {
            assertEquals("runtime", gateway.sent(method).single().param("session_id"))
        }
        assertTrue(gateway.sent("handoff.fail").isEmpty())
        assertTrue(gateway.sent("prompt.submit").isEmpty())
    }
}
