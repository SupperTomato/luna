package dev.hermeskotlin.core.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The yearly recap built from an invented 365-day Insights report. */
class YearRecap5Test {

    private val today = epochDayOf("2026-12-20")!!

    private fun day(iso: String, tokens: Long, calls: Int = 1) = UsageDay(day = iso, inputTokens = tokens / 2, outputTokens = tokens - tokens / 2, apiCalls = calls, sessions = 1)

    private val report = UsageReport(
        daily = listOf(
            day("2026-03-01", 100),
            day("2026-03-02", 200),
            day("2026-03-03", 5_000),
            day("2026-03-05", 50),
            day("2026-12-20", 300),
            // Outside the 365 days: left out.
            day("2025-12-01", 9_999_999),
        ),
        byModel = listOf(ModelUsage("model-a", inputTokens = 4_000, outputTokens = 1_000), ModelUsage("model-b", inputTokens = 500, outputTokens = 150)),
        totals = UsageTotals(input = 2_825, output = 2_825, sessions = 5, apiCalls = 5),
        periodDays = 365,
        skillsBlock = SkillsBlock(listOf(SkillUsage("skill-x", 3), SkillUsage("skill-y", 1))),
        tools = listOf(ToolUsage("terminal", 30), ToolUsage("read_file", 10)),
    )

    @Test
    fun theYearsFiguresStreakAndPeak() {
        val recap = YearRecap5.of(report, today)

        assertEquals(today, recap.lastDay)
        assertEquals(today - 364, recap.firstDay)
        assertEquals(365, recap.days.size)
        assertEquals(5_650, recap.tokens)
        assertEquals(5, recap.activeDays)
        assertEquals(3, recap.bestStreak)
        assertEquals(epochDayOf("2026-03-03"), recap.peakDay)
        assertEquals(5_000, recap.peakDayTokens)
        assertEquals(40, recap.toolCalls)
        assertEquals(epochDayOf("2026-03-01"), recap.firstActiveDay)
        assertTrue(recap.partialYear)
        assertTrue(recap.hasHistory)
    }

    @Test
    fun topModelToolAndSkillWithTheirShares() {
        val recap = YearRecap5.of(report, today)

        assertEquals(YearRecap5Top("model-a", 5_000, 88), recap.topModel)
        assertEquals(YearRecap5Top("terminal", 30, 75), recap.topTool)
        assertEquals(YearRecap5Top("skill-x", 3, 75), recap.topSkill)
    }

    @Test
    fun levelsGoByRankAmongActiveDays() {
        val recap = YearRecap5.of(report, today)
        fun level(iso: String) = recap.days.single { it.epochDay == epochDayOf(iso) }.level

        assertEquals(0, level("2026-03-04"))
        assertEquals(1, level("2026-03-05"))
        assertEquals(4, level("2026-03-03"))
        assertTrue(recap.days.all { it.level in 0..4 })
    }

    @Test
    fun theShareFiguresHoldOnlyNumbers() {
        val share = YearRecap5.of(report, today).shareFigures()
        val text = share.toString()

        for (name in listOf("model-a", "terminal", "skill-x", "read_file")) assertFalse(name in text, name)
        assertEquals(365, share.levels.size)
        assertEquals(5_650, share.tokens)
    }

    @Test
    fun anEmptyYearSaysSo() {
        val recap = YearRecap5.of(UsageReport(periodDays = 365), today)

        assertFalse(recap.hasHistory)
        assertNull(recap.peakDay)
        assertNull(recap.topModel)
        assertEquals(0, recap.bestStreak)
    }

    @Test
    fun theSeasonIsDecemberAndTheFirstWeekOfJanuary() {
        assertTrue(YearRecap5.inSeason(epochDayOf("2026-12-01")!!))
        assertTrue(YearRecap5.inSeason(epochDayOf("2027-01-07")!!))
        assertFalse(YearRecap5.inSeason(epochDayOf("2027-01-08")!!))
        assertFalse(YearRecap5.inSeason(epochDayOf("2026-11-30")!!))
    }

    @Test
    fun weekdaysStartOnMonday() {
        // 2026-12-21 is a Monday, 2026-12-20 a Sunday.
        assertEquals(0, yearRecap5Weekday(epochDayOf("2026-12-21")!!))
        assertEquals(6, yearRecap5Weekday(epochDayOf("2026-12-20")!!))
    }
}
