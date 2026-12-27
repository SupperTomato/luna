package dev.hermeskotlin.designsystem.components

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

class InlineCodeAllocationTest {
    @Test
    fun manyIdentifiersDoNotCopyTheRestOfTheReplyPerSpan() {
        val bean = ManagementFactory.getThreadMXBean()
        assumeTrue(bean is ThreadMXBean)
        bean as ThreadMXBean
        assumeTrue(bean.isThreadAllocatedMemorySupported && bean.isThreadAllocatedMemoryEnabled)
        val options = ReplyMarkdownOptions(commandNames = setOf("help"))
        fun allocated(count: Int): Long {
            val reply = "https://example.com/notes\n" + "`x` ".repeat(count)
            val before = bean.currentThreadAllocatedBytes
            val prepared = ReplyMarkdown.prepare(reply, options)
            val bytes = bean.currentThreadAllocatedBytes - before
            assertEquals(reply, prepared)
            return bytes
        }
        repeat(5) { allocated(256) }
        val small = allocated(256)
        val large = allocated(2_048)
        // Eight times the text, with headroom for JVM layout and growing collection capacities.
        assertTrue(large <= small * 16, "Allocated $small bytes for 256 spans, $large for 2048")
    }
}
