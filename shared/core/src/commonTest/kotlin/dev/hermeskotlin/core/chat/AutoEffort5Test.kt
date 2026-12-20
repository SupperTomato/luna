package dev.hermeskotlin.core.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AutoEffort5Test {
    private fun level(text: String, spoken: Boolean = false) = AutoEffort5.pick(text, spoken).level
    private fun reason(text: String, spoken: Boolean = false) = AutoEffort5.pick(text, spoken).reason

    @Test
    fun theUsersOwnWordsComeFirst() {
        assertEquals(AutoEffort5Reason.AskedDeep, reason("Think hard about where the queue could deadlock"))
        assertEquals(AutoEffort5Reason.AskedDeep, reason("Walk me through it step by step, please."))
        assertEquals(AutoEffort5Reason.AskedLight, reason("Quick question: is the fixture.example server up?"))
        assertEquals(AutoEffort5Reason.AskedLight, reason("Don\u2019t overthink it, which colour reads better?"))
        // Asking for depth wins over a short or spoken prompt.
        assertEquals(AutoEffort5Level.Deep, level("think hard", spoken = true))
    }

    @Test
    fun spokenPromptsLeanLight() {
        assertEquals(AutoEffort5Pick(AutoEffort5Level.Light, AutoEffort5Reason.Spoken), AutoEffort5.pick("what should I cook tonight with leeks and rice", spoken = true))
    }

    @Test
    fun demandingRequestsGoDeep() {
        assertEquals(AutoEffort5Reason.Demanding, reason("```kotlin\nfun main() = println(1)\n```\nwhy won\u2019t this build"))
        assertEquals(AutoEffort5Reason.Demanding, reason("Can you refactor the parser into two passes?"))
        assertEquals(AutoEffort5Reason.Demanding, reason("Why does the sync job stop at midnight?"))
        assertEquals(AutoEffort5Reason.Demanding, reason("It crashed:\n    at com.example.Queue.take(Queue.kt:12)"))
        assertEquals(AutoEffort5Reason.Demanding, reason("x".repeat(AutoEffort5.LONG_PROMPT)))
    }

    @Test
    fun shortReactionsAreLightAndTheRestKeepsTheChatsEffort() {
        assertEquals(AutoEffort5Reason.Brief, reason("thanks, that worked"))
        assertEquals(AutoEffort5Reason.Brief, reason("ok"))
        assertEquals(AutoEffort5Reason.Plain, reason("What is the capital of Hungary?"))
        assertEquals(AutoEffort5Reason.Plain, reason("Write a short birthday note for a colleague who loves hiking and old maps."))
    }

    @Test
    fun anExplicitChoiceAlwaysWins() {
        assertEquals(AutoEffort5Pick(AutoEffort5Level.Light, AutoEffort5Reason.Chosen), AutoEffort5.pick("think hard about this proof", false, AutoEffort5Level.Light))
    }

    @Test
    fun theEffortSetOnlyMovesTowardsThePick() {
        assertEquals("low", AutoEffort5.effortFor(AutoEffort5Level.Light, "high"))
        assertEquals("low", AutoEffort5.effortFor(AutoEffort5Level.Light, "medium"))
        assertNull(AutoEffort5.effortFor(AutoEffort5Level.Light, "low"))
        assertNull(AutoEffort5.effortFor(AutoEffort5Level.Light, "none"))
        assertEquals("high", AutoEffort5.effortFor(AutoEffort5Level.Deep, "medium"))
        assertNull(AutoEffort5.effortFor(AutoEffort5Level.Deep, "xhigh"))
        // Thinking switched off stays off; an unknown effort couldn't be put back, so nothing changes.
        assertNull(AutoEffort5.effortFor(AutoEffort5Level.Deep, "none"))
        assertNull(AutoEffort5.effortFor(AutoEffort5Level.Deep, null))
        assertNull(AutoEffort5.effortFor(AutoEffort5Level.Deep, "turbo"))
        assertNull(AutoEffort5.effortFor(AutoEffort5Level.Normal, "high"))
    }
}
