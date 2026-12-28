package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.insights.UsageDay
import dev.hermeskotlin.core.insights.isoDateOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The days of a period as Insights tells them: laid out in weeks, and how many of them were used. */
class InsightsDaysTest {
    private val sunday = 20_814L // 2026-12-27

    /** [count] days, [last] among them, each with the tokens [of] its place. */
    private fun days(count: Int, last: Long, of: (Int) -> Long = { 1L }): List<UsageDay> =
        List(count) { UsageDay(isoDateOf(last - count + 1 + it), inputTokens = of(it)) }

    @Test
    fun usedDaysAreCountedWithTheLongestRunOfThem() {
        val tokens = listOf(5L, 0L, 3L, 4L, 1L, 0L, 2L)
        assertEquals(UsedDays(days = 5, inARow = 3), usedDays(days(7, sunday) { tokens[it] }))
        assertEquals(UsedDays(days = 0, inARow = 0), usedDays(days(7, sunday) { 0L }))
        assertEquals(UsedDays(days = 0, inARow = 0), usedDays(emptyList()))
    }

    @Test
    fun aWeekIsOneRowFromItsOwnFirstDay() {
        val week = calendarWeeks(days(7, sunday - 2)).single()
        assertEquals("2026-12-19", week.first()?.day)
        assertEquals("2026-12-25", week.last()?.day)
        assertEquals(listOf("2026-12-26", "2026-12-27", null, null, null, null, null), calendarWeeks(days(2, sunday)).single().map { it?.day })
    }

    @Test
    fun moreDaysThanAWeekStartOnMonday() {
        val weeks = calendarWeeks(days(30, sunday))
        assertEquals(5, weeks.size)
        assertEquals(listOf(null, null, null, null, null, "2026-11-28", "2026-11-29"), weeks.first().map { it?.day })
        assertEquals("2026-12-27", weeks.last().last()?.day)
    }

    @Test
    fun aCalendarGoesOnToTheEndOfItsLastWeek() {
        val last = calendarWeeks(days(30, sunday - 3)).last()
        assertEquals("2026-12-27", last.last()?.day)
        assertEquals(listOf(1L, 1L, 1L, 1L, 0L, 0L, 0L), last.map { it?.tokens })
    }

    @Test
    fun aLongPeriodEndsWithItsLastDay() {
        val weeks = calendarWeeks(days(90, sunday - 3))
        assertEquals(14, weeks.size)
        assertEquals(listOf("2026-12-21", "2026-12-22", "2026-12-23", "2026-12-24", null, null, null), weeks.last().map { it?.day })
    }

    @Test
    fun aDateIsReadBackToItsDay() {
        for (day in 0L..36_600L) assertEquals(day, dayNumber(isoDateOf(day)))
        for (date in listOf("", "soon", "2026-12", "2026-13-01", "2026-02-30")) assertNull(dayNumber(date), date)
    }
}
