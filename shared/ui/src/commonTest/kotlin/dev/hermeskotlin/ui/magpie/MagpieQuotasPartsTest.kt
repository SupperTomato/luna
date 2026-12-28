package dev.hermeskotlin.ui.magpie

import dev.hermeskotlin.core.magpie.QuotasAccount
import dev.hermeskotlin.core.magpie.QuotasHistoryCurrent
import dev.hermeskotlin.core.magpie.QuotasHistoryWindow
import dev.hermeskotlin.core.magpie.QuotasWindow
import dev.hermeskotlin.ui.components.TimeWords
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which window the Quotas tab leads with, and what its chart works out before it draws. */
class MagpieQuotasPartsTest {

    private fun account(id: String, vararg used: Double, serving: Boolean = false, hermes: Boolean = false) = QuotasAccount(
        id = id,
        name = id,
        serving = serving,
        hermes = hermes,
        windows = used.mapIndexed { i, share -> QuotasWindow(name = "window $i", used = share) },
    )

    @Test
    fun leadsWithTheFullestWindowOfWhoIsServing() {
        val lead = quotasLead(listOf(account("a", 97.0), account("b", 12.0, 40.0, serving = true), account("c", 60.0, hermes = true)))
        assertEquals("b", lead?.first?.id)
        assertEquals("window 1", lead?.second?.name)
    }

    @Test
    fun leadsWithHermessOwnAccountWhenNobodyServesAndWithTheFullestWithoutOne() {
        val others = listOf(account("a", 97.0), account("b", 12.0))
        assertEquals("c", quotasLead(others + account("c", 60.0, hermes = true))?.first?.id)
        assertEquals("a", quotasLead(others)?.first?.id)
        // One that serves but reports no window leaves the figure to the next in line.
        assertEquals("a", quotasLead(others + account("d", serving = true))?.first?.id)
    }

    @Test
    fun leadsWithNothingWhereNoWindowCounts() {
        val windows = listOf(
            QuotasWindow(name = "Credits", display = "120 left", text = true),
            QuotasWindow(name = "Monthly", unlimited = true),
            QuotasWindow(name = "model-a cap", used = 99.0, aside = true),
        )
        assertNull(quotasLead(listOf(QuotasAccount(id = "a", serving = true, windows = windows))))
        assertNull(quotasLead(emptyList()))
    }

    @Test
    fun saysWhatIsLeftAsAWholeShareAndNothingOnlyWhenItIsUsedUp() {
        assertEquals("100%", quotasLeft(0.0))
        assertEquals("14%", quotasLeft(86.0))
        assertEquals("1%", quotasLeft(99.4))
        assertEquals("0%", quotasLeft(99.5))
        assertEquals("0%", quotasLeft(120.0))
    }

    @Test
    fun breaksTheReadingsWhereAWindowStartedOver() {
        val readings = listOf(1L to 10.0, 2L to 80.0, 3L to 60.0, 4L to 5.0, 5L to 9.0)
        // From 80 to 60 is a correction, from 60 to 5 a reset.
        assertEquals(listOf(readings.take(3), readings.drop(3)), quotasStretches(readings))
        assertEquals(emptyList(), quotasStretches(emptyList()))
    }

    @Test
    fun readsTheLastReadingByAMomentAndThePaceAfterNow() {
        val window = QuotasHistoryWindow(
            points = listOf(listOf(100.0, 10.0), listOf(200.0, 30.0)),
            current = QuotasHistoryCurrent(reset = 400, used = 30.0, at = 200, projected = 50.0),
        )
        assertNull(window.quotasShareAt(50_000, nowMs = 200_000))
        assertEquals(10.0, window.quotasShareAt(150_000, nowMs = 200_000))
        assertEquals(30.0, window.quotasShareAt(200_000, nowMs = 200_000))
        assertEquals(40.0, window.quotasShareAt(300_000, nowMs = 200_000))
        assertEquals(50.0, window.quotasShareAt(400_000, nowMs = 200_000))
        // Nothing is known of the window after this one.
        assertNull(window.quotasShareAt(400_001, nowMs = 200_000))
        assertNull(window.copy(current = null).quotasShareAt(300_000, nowMs = 200_000))
        assertNull(window.copy(current = QuotasHistoryCurrent(reset = 400, used = 30.0, at = 200)).quotasShareAt(300_000, nowMs = 200_000))
    }

    @Test
    fun endsTheChartAtTheLastResetUnlessThatIsFarOff() {
        assertEquals(1200L, quotasChartEnd(startMs = 0, nowMs = 1000, resetMs = 1200))
        assertEquals(1450L, quotasChartEnd(startMs = 0, nowMs = 1000, resetMs = 9000))
        assertEquals(1000L, quotasChartEnd(startMs = 0, nowMs = 1000, resetMs = 0))
    }

    @Test
    fun namesEveryDayOfAWeekOnceUnderTheChart() {
        val marks = quotasAxis(START, START + 7 * QUOTAS_DAY_MS, use24Hour = true, words = TimeWords())
        assertEquals(TimeWords().weekdaysShort.toSet(), marks.map { it.second }.toSet())
        assertEquals(List(6) { QUOTAS_DAY_MS }, marks.zipWithNext { a, b -> b.first - a.first })
    }

    @Test
    fun namesEverySixthHourOfADayAndMidnightAsTheDayItStarts() {
        val marks = quotasAxis(START, START + QUOTAS_DAY_MS, use24Hour = true, words = TimeWords())
        assertEquals(4, marks.size)
        val (days, hours) = marks.map { it.second }.partition { it in TimeWords().weekdaysShort }
        assertEquals(1, days.size)
        assertEquals(setOf("06:00", "12:00", "18:00"), hours.toSet())
    }

    private companion object {
        /** A moment off the full minute, so that no mark falls on either end of a chart that starts there, whatever the time zone. */
        const val START = 1_800_000_030_000L
    }
}
