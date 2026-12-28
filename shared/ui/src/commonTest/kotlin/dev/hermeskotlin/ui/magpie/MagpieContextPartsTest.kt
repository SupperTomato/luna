package dev.hermeskotlin.ui.magpie

import dev.hermeskotlin.core.magpie.ContextSession
import dev.hermeskotlin.core.magpie.ContextTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the Context tab leads with, and how it lays a prompt out as a page. */
class MagpieContextPartsTest {

    @Test
    fun theFullestWindowLeadsNotTheBiggestPrompt() {
        val big = ContextSession(id = "big", peak = 400_000.0, window = 1_000_000.0, fill = 0.4)
        val full = ContextSession(id = "full", peak = 180_000.0, window = 200_000.0, fill = 0.9)
        val unknown = ContextSession(id = "unknown", peak = 900_000.0)
        assertEquals("full", contextFullest(listOf(big, full, unknown))?.id)
    }

    @Test
    fun withoutAKnownWindowTheBiggestPromptLeads() {
        val small = ContextSession(id = "small", peak = 9_000.0)
        val big = ContextSession(id = "big", peak = 60_000.0)
        assertEquals("big", contextFullest(listOf(small, big))?.id)
        assertNull(contextFullest(emptyList()))
    }

    @Test
    fun aPartThatDoesNotFitItsLineGoesOnInTheNext() {
        // A line and a half of page: a quarter of it, then the rest.
        val stretches = contextStretches(listOf(1.0, 3.0), lines = 2, last = 0.5)
        assertEquals(
            listOf(ContextStretch(0, 0, 0.0, 0.375), ContextStretch(1, 0, 0.375, 1.0), ContextStretch(1, 1, 0.0, 0.5)),
            stretches,
        )
    }

    @Test
    fun aPageIsFilledWholeAndNothingOfItTwice() {
        val stretches = contextStretches(listOf(0.44, 0.31, 0.12, 0.08, 0.04, 0.01), lines = 5, last = 0.62)
        assertEquals(4.62, stretches.sumOf { it.to - it.from }, 1e-6)
        stretches.zipWithNext().forEach { (one, next) ->
            assertTrue(if (next.line == one.line) next.from >= one.to - 1e-6 else next.line == one.line + 1 && next.from == 0.0, "$one before $next")
        }
    }

    @Test
    fun nothingHeldIsAnEmptyPage() {
        assertTrue(contextStretches(emptyList(), lines = 5, last = 0.6).isEmpty())
        assertTrue(contextStretches(listOf(0.0, 0.0), lines = 5, last = 0.6).isEmpty())
    }

    @Test
    fun aProblemMattersMoreThanAWarningAndTheRestNotAtAll() {
        val good = ContextTag("cache-friendly", "good", 0.9)
        val warning = ContextTag("near-full", "warn", 0.8)
        val problem = ContextTag("flaky", "bad", 0.1)
        assertEquals(problem, contextMatter(listOf(good, warning, problem)))
        assertEquals(warning, contextMatter(listOf(good, warning)))
        assertNull(contextMatter(listOf(good, ContextTag("compacts", "info", 2.0))))
    }
}
