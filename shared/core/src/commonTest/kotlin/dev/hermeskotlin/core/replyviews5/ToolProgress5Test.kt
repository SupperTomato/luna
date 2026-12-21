package dev.hermeskotlin.core.replyviews5

import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.reduce
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.GatewayEvent
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** `tool.progress` frames as tools/context.py `tool_progress_payload` builds them. */
class ToolProgress5Test {
    private fun event(type: String, payload: String) = GatewayEvent(type, HermesJson.parseToJsonElement(payload), sessionId = "rt", seq = null)

    private fun obj(s: String) = HermesJson.parseToJsonElement(s) as JsonObject

    @Test
    fun percentAndMessageAreRead() {
        val (id, p) = ToolProgress5.from(obj("""{"tool_id": "t1", "name": "mcp_x", "progress": 3, "total": 10, "percent": 30, "message": "Indexing 3 of 10\nmore"}"""))!!
        assertEquals("t1", id)
        assertEquals(ToolProgress5(30, "Indexing 3 of 10"), p)
    }

    @Test
    fun percentIsWorkedOutFromTotalWhenMissingAndClamped() {
        assertEquals(25, ToolProgress5.from(obj("""{"tool_id": "t", "progress": 1, "total": 4}"""))!!.second.percent)
        assertEquals(100, ToolProgress5.from(obj("""{"tool_id": "t", "percent": 140}"""))!!.second.percent)
        assertNull(ToolProgress5.from(obj("""{"tool_id": "t", "progress": 7, "total": null, "percent": null, "message": null}""")))
        assertNull(ToolProgress5.from(obj("""{"tool_id": "", "percent": 5}""")))
    }

    @Test
    fun aFrameUpdatesTheRunningCallOnlyAndLeavesTheMessagesAlone() {
        var state = ChatState()
            .reduce(event("message.start", "{}"))
            .reduce(event("tool.start", """{"tool_id": "t1", "name": "mcp_index"}"""))
        val messages = state.messages
        state = state.reduce(event("tool.progress", """{"tool_id": "t1", "name": "mcp_index", "progress": 1, "total": 2, "percent": 50, "message": "Halfway"}"""))
        assertEquals(ToolProgress5(50, "Halfway"), state.toolProgress5["t1"])
        assertSame(messages, state.messages)
        // A frame for a call that isn't running here is dropped.
        state = state.reduce(event("tool.progress", """{"tool_id": "other", "percent": 10}"""))
        assertTrue("other" !in state.toolProgress5)
        state = state.reduce(event("tool.complete", """{"tool_id": "t1", "name": "mcp_index"}"""))
        assertTrue(state.toolProgress5.isEmpty())
        assertTrue((state.messages.last() as ChatMessage.Assistant).tools.single().completed)
    }

    @Test
    fun theTurnsEndClearsWhatIsLeft() {
        var state = ChatState()
            .reduce(event("message.start", "{}"))
            .reduce(event("tool.start", """{"tool_id": "t1", "name": "mcp_index"}"""))
            .reduce(event("tool.progress", """{"tool_id": "t1", "percent": 10}"""))
        assertEquals(1, state.toolProgress5.size)
        state = state.reduce(event("message.complete", """{"text": "done"}"""))
        assertTrue(state.toolProgress5.isEmpty())
    }
}
