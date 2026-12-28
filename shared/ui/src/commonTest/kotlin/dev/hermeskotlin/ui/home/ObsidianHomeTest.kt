package dev.hermeskotlin.ui.home

import dev.hermeskotlin.ui.components.LocalMoment
import kotlin.test.Test
import kotlin.test.assertEquals

/** What Home says and names, worked out without drawing it. */
class ObsidianHomeTest {

    @Test
    fun theCardNamesWhatWaitsFirstAndKeepsALineForWork() {
        fun shown(waiting: Int, working: Int) = lunaNowShown(List(waiting) { it }, List(working) { it }).let { (waits, works) -> waits.size to works.size }
        assertEquals(0 to 0, shown(0, 0))
        assertEquals(0 to 4, shown(0, 6))
        assertEquals(4 to 0, shown(6, 0))
        assertEquals(3 to 1, shown(6, 3))
        assertEquals(1 to 3, shown(1, 5))
    }

    @Test
    fun aGreetingBreaksBeforeItsKeyWordOnlyWhereThereIsASpace() {
        assertEquals("Good\nevening", lunaGreetingLines("Good *evening*"))
        assertEquals("\u665A\u4E0A\u597D", lunaGreetingLines("\u665A\u4E0A*\u597D*"))
        assertEquals("Bonsoir", lunaGreetingLines("*Bonsoir*"))
        assertEquals("Hello there", lunaGreetingLines("Hello there"))
    }

    private val now = LocalMoment(epochDay = 20_367, year = 2025, month = 10, day = 6, dayOfWeek = 1, hour = 14, minute = 5)

    private fun ledger(at: LocalMoment, use24Hour: Boolean = true) = ledgerTime(at, now, use24Hour)

    @Test
    fun theColumnOfTimesSaysNoMoreThanItHasTo() {
        assertEquals("9:41", ledger(now.copy(hour = 9, minute = 41)).removePrefix("0"))
        // Yesterday's still says the clock: the heading over it says the day.
        assertEquals("22:10", ledger(now.copy(epochDay = now.epochDay - 1, day = 5, dayOfWeek = 7, hour = 22, minute = 10)))
        assertEquals("Fri", ledger(now.copy(epochDay = now.epochDay - 3, day = 3, dayOfWeek = 5)))
        assertEquals("Sep 20", ledger(now.copy(epochDay = now.epochDay - 16, month = 9, day = 20, dayOfWeek = 6)))
        assertEquals("Dec \u201924", ledger(now.copy(epochDay = now.epochDay - 300, year = 2024, month = 12, day = 10, dayOfWeek = 2)))
    }

    @Test
    fun aTwelveHourClockLeavesOutWhichHalfOfTheDay() {
        assertEquals("2:05", ledger(now, use24Hour = false))
        assertEquals("12:00", ledger(now.copy(hour = 0, minute = 0), use24Hour = false))
    }
}
