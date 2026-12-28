package dev.hermeskotlin.ui.journey

import dev.hermeskotlin.core.journey.JourneyNode
import dev.hermeskotlin.designsystem.components.MoonPhaseName
import dev.hermeskotlin.ui.components.LocalMoment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** How the journey's entries stand in its ledger, and the night whose Moon stands over a reader of it. */
class JourneyLinesTest {
    /** A calendar one can read off the number: 2026_12_26_09 is December 26, 2026, at nine. */
    private fun calendar(stamp: Long) = LocalMoment(
        epochDay = stamp / 100,
        year = (stamp / 1_000_000).toInt(),
        month = (stamp / 10_000 % 100).toInt(),
        day = (stamp / 100 % 100).toInt(),
        dayOfWeek = 1,
        hour = (stamp % 100).toInt(),
        minute = 0,
    )

    private fun ledger(vararg stamps: Long?): List<JourneyLine> =
        journeyLines(stamps.map { JourneyNode("entry-$it", "Entry", timestamp = it) }, ::calendar)

    @Test
    fun theNewestComesFirstAndWhatHasNoDateLast() {
        val lines = ledger(2026_11_15_08L, null, 2026_12_26_20L, 2026_12_26_09L)
        assertEquals(listOf<Long?>(2026_12_26_20L, 2026_12_26_09L, 2026_11_15_08L, null), lines.map { it.node.timestamp })
        assertEquals(listOf<Int?>(26, 26, 15, null), lines.map { it.at?.day })
    }

    @Test
    fun aDayAndAMonthAreNamedOnlyWhereTheyBegin() {
        val lines = ledger(2026_12_26_20L, 2026_12_26_09L, 2026_12_03_10L, 2026_11_03_10L, null, null)
        assertEquals(listOf(true, false, true, true, false, false), lines.map { it.startsDay })
        assertEquals(listOf(3, 0, 0, 1, 2, 0), lines.map { it.inMonth })
    }

    @Test
    fun theSameDayOfAnotherYearIsAnotherDayAndAnotherMonth() {
        val lines = ledger(2026_12_26_09L, 2025_12_26_09L)
        assertEquals(listOf(true, true), lines.map { it.startsDay })
        assertEquals(listOf(1, 1), lines.map { it.inMonth })
    }

    @Test
    fun bothEndsOfTheLedgerAreReached() {
        val lines = ledger(*Array(10) { 2026_12_20_09L - it * 100 })
        assertEquals(2026_12_20_09L, nightInView(lines, first = 0, last = 3))
        assertEquals(2026_12_11_09L, nightInView(lines, first = 6, last = 9))
        // One that all fits is at its newest night.
        assertEquals(2026_12_20_09L, nightInView(lines, first = 0, last = 9))
    }

    @Test
    fun whatHasNoDateLeavesTheReaderAtTheLastNightThereIs() {
        assertEquals(2026_12_26_09L, nightInView(ledger(2026_12_26_09L, null, null), first = 2, last = 2))
        assertNull(nightInView(ledger(null, null), first = 0, last = 1))
        assertNull(nightInView(emptyList(), first = 0, last = 0))
    }

    @Test
    fun nightsThatLookTheSameHaveTheSameMoon() {
        val halfADay = 12 * 60 * 60
        assertEquals(MoonPhaseName.Full, moonOf(FULL).name)
        assertEquals(moonOf(FULL - halfADay), moonOf(FULL + halfADay))
        assertEquals(MoonPhaseName.LastQuarter, moonOf(LAST_QUARTER).name)
        // The month's last sixteenth is its first again.
        assertEquals(MoonPhaseName.New, moonOf(NEW).name)
        assertEquals(moonOf(NEW - halfADay), moonOf(NEW + halfADay))
    }

    private companion object {
        /** Published moments, in epoch seconds: January 11, January 25 and February 2, 2024. */
        const val NEW = 1_704_974_220L
        const val FULL = 1_706_205_240L
        const val LAST_QUARTER = 1_706_915_880L
    }
}
