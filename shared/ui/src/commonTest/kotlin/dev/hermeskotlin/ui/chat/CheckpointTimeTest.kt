package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.chat.Checkpoint
import kotlin.test.Test
import kotlin.test.assertEquals

class CheckpointTimeTest {

    private val now = 1_791_540_000_000L // 2026-10-09T10:00:00Z

    @Test
    fun theSameMomentReadsTheSameWhateverOffsetGitWrote() {
        // Shown in the phone's zone, like a message's time, not as the gateway's wall clock.
        val gateway = checkpointTime(Checkpoint("9d752f94aa", "2026-10-09T11:17:03+02:00", ""), use24Hour = true, nowMillis = now)
        val utc = checkpointTime(Checkpoint("9d752f94aa", "2026-10-09T09:17:03Z", ""), use24Hour = true, nowMillis = now)
        assertEquals(utc, gateway)
    }

    @Test
    fun withoutATimeTheHashStandsIn() {
        assertEquals("9d752f94", checkpointTime(Checkpoint("9d752f94aa", "", ""), use24Hour = true, nowMillis = now))
        assertEquals("sometime", checkpointTime(Checkpoint("9d752f94aa", "sometime", ""), use24Hour = true, nowMillis = now))
    }

    @Test
    fun checkpointsStandUnderTheirDayInTheOrderTheyCame() {
        val latest = Checkpoint("dd", "2026-10-09T09:50:00Z", "")
        val sameDay = Checkpoint("cc", "2026-10-09T09:49:00Z", "")
        val dayBefore = Checkpoint("bb", "2026-10-08T09:49:00Z", "")
        val timeless = Checkpoint("aa", "sometime", "")
        val days = checkpointDays(listOf(latest, sameDay, dayBefore, timeless), nowMillis = now)
        assertEquals(listOf(listOf(latest, sameDay), listOf(dayBefore), listOf(timeless)), days.values.toList())
        // Without a time there is no day to name.
        assertEquals(null, days.keys.last())
        assertEquals(1, days.keys.count { it == null })
    }
}
