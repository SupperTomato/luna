package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.sessions.SessionSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class SidebarDateWorkTest {
    @Test
    fun todayIsResolvedOncePerGroupingAndRefreshedAtMidnight() {
        val day = 86_400_000L
        val rows = List(50) { SessionSummary("s$it", title = "Chat", lastActive = 86_400.0 + it) }
        var calls = 0
        fun group(now: Long) = groupByDateBucket(rows, now) { calls++; it / day }.single()
        assertEquals(SessionDateBucket.Today to rows, group(2 * day - 1))
        assertEquals(rows.size + 1, calls)
        assertEquals(SessionDateBucket.Yesterday to rows, group(2 * day))
        assertEquals(2 * (rows.size + 1), calls)
    }

    @Test
    fun undatedRowsNeverNeedCalendarConversion() {
        val rows = listOf(SessionSummary("a", title = "Missing"), SessionSummary("b", title = "Zero", lastActive = 0.0))
        val grouped = groupByDateBucket(rows, 1L) { error("No dates to convert") }
        assertEquals(SessionDateBucket.Older to rows, grouped.single())
    }
}
