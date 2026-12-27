package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.GatewayEvent
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/** Compare allocation growth, not timings or the exact object layout of a particular JVM. */
class StreamingAllocationsTest {
    @Test
    fun streamingAnotherTokenDoesNotCopyTheSettledHistory() {
        val bean = ManagementFactory.getThreadMXBean()
        assumeTrue(bean is ThreadMXBean)
        bean as ThreadMXBean
        assumeTrue(bean.isThreadAllocatedMemorySupported && bean.isThreadAllocatedMemoryEnabled)
        val delta = GatewayEvent("message.delta", HermesJson.parseToJsonElement("""{"text":"x"}"""), "rt", null)
        fun perDelta(history: Int): Long {
            val rows = List(history) { ChatMessage.User("$it", "prompt") }
            var state = ChatState(messages = rows).reduce(delta).reduce(delta)
            val before = bean.currentThreadAllocatedBytes
            repeat(128) { state = state.reduce(delta) }
            val bytes = bean.currentThreadAllocatedBytes - before
            assertTrue((state.messages.last() as ChatMessage.Assistant).text.length == 130)
            return bytes / 128
        }
        repeat(4) { perDelta(1) }
        val small = perDelta(1)
        val large = perDelta(4_096)
        assertTrue(large <= small + 2_048, "Bytes per delta: short history $small, long history $large")
    }
}
