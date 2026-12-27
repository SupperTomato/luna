package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.GatewayEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

class StreamingHistoryTest {
    private val delta = GatewayEvent("message.delta", HermesJson.parseToJsonElement("""{"text":"x"}"""), "rt", null)

    @Test
    fun deltasLeaveEarlierSnapshotsAloneEvenWithAQueuedPromptAfterTheReply() {
        val prompt = ChatMessage.User("a", "first")
        val reply = ChatMessage.Assistant(key = "b", streaming = true)
        val waiting = ChatMessage.User("c", "second", queued = true)
        val initial = mutableListOf<ChatMessage>(prompt, reply, waiting)
        val first = ChatState(messages = initial).reduce(delta)
        initial.clear()
        var current = first
        repeat(2_048) { current = current.reduce(delta) }
        val rows = current.messages
        assertEquals(listOf(prompt, reply.copy(text = "x"), waiting), first.messages)
        assertNotEquals(first.messages, rows)
        assertSame(prompt, rows.first())
        assertSame(waiting, rows.last())
        assertEquals("x".repeat(2_049), (rows[1] as ChatMessage.Assistant).text)
        assertEquals(rows.toList(), rows)
        assertEquals(rows, rows.toList())
        assertEquals(rows.toList().hashCode(), rows.hashCode())
        assertEquals(first.reduce(delta).messages, first.reduce(delta).messages)
    }
}
