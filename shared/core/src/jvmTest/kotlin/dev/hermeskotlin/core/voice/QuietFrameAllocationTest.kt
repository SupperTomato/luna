package dev.hermeskotlin.core.voice

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

class QuietFrameAllocationTest {
    @Test
    fun framesWithUnchangedWordsDoNotKeepParsingTheTranscript() {
        val bean = ManagementFactory.getThreadMXBean()
        assumeTrue(bean is ThreadMXBean)
        bean as ThreadMXBean
        assumeTrue(bean.isThreadAllocatedMemorySupported && bean.isThreadAllocatedMemoryEnabled)
        val endpoint = TurnEndpoint()
        endpoint.heard("Tell me " + "a story about the moon ".repeat(30) + "tonight.")
        repeat(16) { endpoint.holdMs(2_000) }
        val before = bean.currentThreadAllocatedBytes
        repeat(128) { check(endpoint.holdMs(2_000) == 1_000L) }
        val bytes = (bean.currentThreadAllocatedBytes - before) / 128
        assertTrue(bytes < 256, "Allocated $bytes bytes per quiet frame with unchanged words")
    }

    @Test
    fun aProfileChangeAppliesEvenWhenTheSameWordsAreStillOnScreen() {
        val endpoint = TurnEndpoint()
        try {
            VoiceStopPhrases.configure(null)
            endpoint.heard("Close the book.")
            assertEquals(600, endpoint.holdMs(1_200))
            VoiceStopPhrases.configure(listOf("Close the book"))
            assertEquals(1_400, endpoint.holdMs(1_200))
            VoiceStopPhrases.configure(emptyList())
            assertEquals(600, endpoint.holdMs(1_200))
            assertEquals(1_000, endpoint.holdMs(2_000))
            endpoint.heard("Close the book and")
            assertEquals(1_400, endpoint.holdMs(1_200))
            endpoint.heard(" ")
            assertEquals(1_200, endpoint.holdMs(1_200))
        } finally {
            VoiceStopPhrases.configure(null)
        }
    }
}
