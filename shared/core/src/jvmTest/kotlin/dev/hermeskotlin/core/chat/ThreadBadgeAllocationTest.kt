package dev.hermeskotlin.core.chat

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

class ThreadBadgeAllocationTest {
    @Test
    fun repeatedBadgeLookupsDoNotRebuildTheThread() {
        val bean = ManagementFactory.getThreadMXBean()
        assumeTrue(bean is ThreadMXBean)
        bean as ThreadMXBean
        assumeTrue(bean.isThreadAllocatedMemorySupported && bean.isThreadAllocatedMemoryEnabled)
        fun bytesPerLookup(turns: Int): Long {
            var threads = BotReplyThreads.fromMetadata(null)
            repeat(turns) { threads = threads.withTurn(1, 2L * it + 2, 2L * it + 3) }
            threads = threads.withRead(1, 2L * turns + 1)
            repeat(64) { assertNull(threads.unreadAnswer(1)) }
            val before = bean.currentThreadAllocatedBytes
            repeat(256) { check(threads.unreadAnswer(1) == null) }
            return (bean.currentThreadAllocatedBytes - before) / 256
        }
        val short = bytesPerLookup(2)
        val long = bytesPerLookup(256)
        assertTrue(long <= short + 256, "Per unread check: $short bytes for two turns, $long for 256")
    }

    @Test
    fun badgesFollowOutOfOrderTurnsEditsAndReadReceiptsWithoutMutatingOldSnapshots() {
        val original = BotReplyThreads.fromMetadata(null)
            .withTurn(1, 2, 9).withTurn(1, 3, 4).withTurn(1, 5, null).withTurn(7, 8, 10)
        assertEquals(9L, original.unreadAnswer(1))
        assertNull(original.unreadAnswer(2))
        val changed = original.withTurn(1, 2, 6)
        assertEquals(6L, changed.unreadAnswer(1))
        val seen = changed.withRead(1, 6)
        assertNull(seen.unreadAnswer(1))
        assertEquals(10L, seen.unreadAnswer(7))
        assertEquals(11L, seen.withTurn(1, 5, 11).unreadAnswer(1))
        assertNull(seen.unreadAnswer(1))
        assertEquals(9L, original.unreadAnswer(1))
    }
}
