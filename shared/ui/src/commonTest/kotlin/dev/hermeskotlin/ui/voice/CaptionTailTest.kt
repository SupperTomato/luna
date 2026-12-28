package dev.hermeskotlin.ui.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the voice screen keeps of a long caption, and where the sentence being said starts in it. */
class CaptionTailTest {

    @Test
    fun shortWordsShowWhole() {
        assertEquals("Run it now", tail("  Run it now ", 40))
    }

    @Test
    fun aLongLineKeepsItsEndFromAWord() {
        val said = "Yes, run the backup now and then mail me the report when it's done please"
        val shown = tail(said, 30)

        assertTrue(shown.startsWith("…"))
        assertTrue(said.endsWith(shown.removePrefix("…")))
        // It starts on a word, not partway through one.
        assertTrue(said.contains(" " + shown.removePrefix("…")))
    }

    @Test
    fun oneLongWordIsCutRatherThanLost() {
        assertEquals("…" + "x".repeat(10), tail("x".repeat(50), 10))
    }

    /** What is said now, as [sentenceStart] finds it. */
    private fun now(words: String) = words.substring(sentenceStart(words))

    @Test
    fun theLastSentenceIsWhatIsBeingSaid() {
        assertEquals("Then read me the log", now("Check the disk. Then read me the log"))
        // Its own full stop doesn't end it before it has been read.
        assertEquals("Then read me the log.", now("Check the disk. Then read me the log."))
        assertEquals("Is it full?", now("Wait! Is it full?"))
        assertEquals("Then it went on", now("It said “Stop.” Then it went on"))
        assertEquals("然后看日志", now("先检查磁盘。然后看日志"))
    }

    @Test
    fun aFirstSentenceAndAnAbbreviationStayWhole() {
        for (whole in listOf("", "Check the disk", "Ask Dr. Bell about it", "Das geht, z. B. morgen", "It is 3.5 percent full")) {
            assertEquals(0, sentenceStart(whole), whole)
        }
    }

    @Test
    fun whatWasSaidBeforeKeepsItsLastWholeSentences() {
        val said = "The disk is half full. The backup ran at two. Nothing else came up."
        assertEquals(said, lastSentences("  $said ", 200))
        assertEquals("The backup ran at two. Nothing else came up.", lastSentences(said, 50))
        assertEquals("Nothing else came up.", lastSentences(said, 30))
        // A last sentence longer than the room keeps its end.
        assertTrue(lastSentences(said, 12).startsWith("…"))
    }
}
