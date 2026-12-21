package dev.hermeskotlin.wear

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** B3-1: a turn said while the phone is out of reach is held, sent once it's back, or dropped after a minute. */
class WatchTurnHoldTest {
    private class Turn(var answers: MutableList<HoldAttempt> = mutableListOf()) {
        val tries = mutableListOf<Long>()
        val ends = mutableListOf<Pair<HoldEnd, String?>>()
        var released = 0
    }

    private fun TestScope.holder() = WatchTurnHold(this, now = { currentTime })

    private fun TestScope.hold(h: WatchTurnHold, turn: Turn, askId: String = "ask-1", chat: String = "chat-a", fallback: HoldAttempt = HoldAttempt.OutOfReach) =
        h.hold(askId, chat, attempt = {
            turn.tries += currentTime
            turn.answers.removeFirstOrNull() ?: fallback
        }, end = { how, message -> turn.ends += how to message }, release = { turn.released++ })

    @Test
    fun heldThroughAGapItGoesOnceThePhoneAnswers() = runTest {
        val h = holder()
        val turn = Turn(mutableListOf(HoldAttempt.OutOfReach, HoldAttempt.OutOfReach, HoldAttempt.Sent))
        hold(h, turn)
        runCurrent()
        assertTrue(h.isHeld("ask-1"))
        advanceUntilIdle()
        assertEquals(listOf(0L, WatchTurnHold.RETRY_MS, 2 * WatchTurnHold.RETRY_MS), turn.tries)
        assertEquals(listOf<Pair<HoldEnd, String?>>(HoldEnd.Sent to null), turn.ends)
        // The recording is let go once, and nothing is held any more.
        assertEquals(1, turn.released)
        assertTrue(h.ids.value.isEmpty())
    }

    @Test
    fun aMinuteWithoutThePhoneDropsItAndNothingIsTriedAfter() = runTest {
        val h = holder()
        val turn = Turn()
        hold(h, turn)
        advanceUntilIdle()
        assertEquals(listOf<Pair<HoldEnd, String?>>(HoldEnd.Expired to null), turn.ends)
        assertTrue(turn.tries.all { it < WatchTurnHold.LIMIT_MS }, "tried at ${turn.tries}")
        assertTrue(currentTime <= WatchTurnHold.LIMIT_MS)
        assertEquals(1, turn.released)
        assertFalse(h.isHeld("ask-1"))
    }

    @Test
    fun aTryStillUnderWayWhenTheMinuteIsUpDoesntGoOn() = runTest {
        val h = holder()
        val turn = Turn()
        h.hold("slow", "chat-a", attempt = { awaitCancellation() }, end = { how, message -> turn.ends += how to message }, release = { turn.released++ })
        advanceTimeBy(WatchTurnHold.LIMIT_MS + 1)
        runCurrent()
        assertEquals(listOf<Pair<HoldEnd, String?>>(HoldEnd.Expired to null), turn.ends)
        assertEquals(1, turn.released)
    }

    @Test
    fun cancelDropsItUnsent() = runTest {
        val h = holder()
        val turn = Turn()
        hold(h, turn)
        advanceTimeBy(4_000)
        assertTrue(h.cancel("ask-1"))
        val tried = turn.tries.size
        advanceUntilIdle()
        assertEquals(tried, turn.tries.size)
        assertEquals(listOf<Pair<HoldEnd, String?>>(HoldEnd.Cancelled to null), turn.ends)
        assertEquals(1, turn.released)
        // A second Cancel, or one for a turn not held, changes nothing.
        assertFalse(h.cancel("ask-1"))
        assertFalse(h.cancel("other"))
        assertEquals(1, turn.ends.size)
    }

    @Test
    fun aTurnThatCantGoIsntTriedAgain() = runTest {
        val h = holder()
        val turn = Turn(mutableListOf(HoldAttempt.OutOfReach, HoldAttempt.Refused("Signed out on the phone")))
        hold(h, turn)
        advanceUntilIdle()
        assertEquals(2, turn.tries.size)
        assertEquals(listOf<Pair<HoldEnd, String?>>(HoldEnd.Refused to "Signed out on the phone"), turn.ends)
    }

    @Test
    fun oneHeldTurnPerChatTheNewerReplacesTheOlder() = runTest {
        val h = holder()
        val older = Turn()
        val newer = Turn(mutableListOf(HoldAttempt.OutOfReach, HoldAttempt.Sent))
        val elsewhere = Turn(mutableListOf(HoldAttempt.OutOfReach, HoldAttempt.Sent))
        hold(h, older, askId = "old")
        runCurrent()
        hold(h, newer, askId = "new")
        hold(h, elsewhere, askId = "other-chat", chat = "chat-b")
        runCurrent()
        assertEquals(listOf<Pair<HoldEnd, String?>>(HoldEnd.Replaced to null), older.ends)
        assertEquals(1, older.released)
        assertEquals(setOf("new", "other-chat"), h.ids.value)
        val olderTries = older.tries.size
        advanceUntilIdle()
        assertEquals(olderTries, older.tries.size)
        assertEquals(HoldEnd.Sent, newer.ends.single().first)
        assertEquals(HoldEnd.Sent, elsewhere.ends.single().first)
    }

    @Test
    fun aRunningTurnAsksAfterItselfOnlyWhenNothingCameSinceTheLastLook() {
        assertFalse(watchTurnCheckDue(null, 0))
        assertTrue(watchTurnCheckDue(3, 3))
        assertFalse(watchTurnCheckDue(3, 4))
    }
}
