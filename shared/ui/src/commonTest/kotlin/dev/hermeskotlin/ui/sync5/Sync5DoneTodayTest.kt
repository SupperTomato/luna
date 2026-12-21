package dev.hermeskotlin.ui.sync5

import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.ui.sessions.RowStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class Sync5DoneTodayTest {
    private val day = 86_400_000L
    private val utcDay: (Long) -> Long = { it.floorDiv(day) }
    private val noon = 20_000 * day + day / 2

    private fun row(id: String, minutesAgo: Long, archived: Boolean = false) =
        SessionSummary(id, title = "Chat $id", lastActive = (noon - minutesAgo * 60_000) / 1000.0, archived = archived)

    @Test
    fun onlyTodaysUnreadFinishedRepliesNewestFirst() {
        val rows = listOf(
            row("a", 30), row("b", 5), row("c", 10), row("d", 20), row("e", 13 * 60), row("f", 2, archived = true), row("g", 40),
        )
        val statuses = mapOf(
            "a" to RowStatus(unread = true),
            "b" to RowStatus(unread = true),
            "c" to RowStatus(unread = true, running = true), // still answering
            "d" to RowStatus(unread = true, waiting = Waiting.Approval), // waiting on the user: Catch up's
            "e" to RowStatus(unread = true), // yesterday
            "f" to RowStatus(unread = true),
            "g" to RowStatus(unread = false), // opened since
        )
        assertEquals(listOf("b", "a"), Sync5DoneToday.list(rows, statuses, noon, utcDay).map { it.id })
    }

    @Test
    fun theListEmptiesAtMidnight() {
        val rows = listOf(row("a", 30))
        val statuses = mapOf("a" to RowStatus(unread = true))
        assertEquals(1, Sync5DoneToday.list(rows, statuses, noon, utcDay).size)
        assertEquals(0, Sync5DoneToday.list(rows, statuses, 20_001 * day + 1, utcDay).size)
    }

    @Test
    fun aRowListedTwiceCountsOnce() {
        val rows = listOf(row("a", 30), row("a", 30))
        assertEquals(1, Sync5DoneToday.list(rows, mapOf("a" to RowStatus(unread = true)), noon, utcDay).size)
    }
}
