package dev.hermeskotlin.core.handsfree5

import dev.hermeskotlin.core.approvals3.EmergencyStop
import dev.hermeskotlin.core.approvals3.EmergencyStopLevel
import dev.hermeskotlin.core.phonecontrol4.ControlEnd
import dev.hermeskotlin.core.phonecontrol4.ControlWay
import dev.hermeskotlin.core.phonecontrol4.PhoneControl4Sessions
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StopKey5Test {
    @Test
    fun twoPressesWithinTheWindowTrip() {
        val presses = StopKey5Presses()
        assertFalse(presses.onKey(volumeDown = true, down = true, repeat = 0, at = 1_000))
        // The release in between counts for nothing.
        assertFalse(presses.onKey(volumeDown = true, down = false, repeat = 0, at = 1_080))
        assertTrue(presses.onKey(volumeDown = true, down = true, repeat = 0, at = 1_600))
        // A third press starts over rather than tripping again.
        assertFalse(presses.onKey(volumeDown = true, down = true, repeat = 0, at = 1_700))
    }

    @Test
    fun slowPressesHeldKeysAndOtherKeysDont() {
        val presses = StopKey5Presses()
        presses.onKey(true, true, 0, 0)
        // 601 ms later: too slow, but this press starts a new pair.
        assertFalse(presses.onKey(true, true, 0, 601))
        assertTrue(presses.onKey(true, true, 0, 900))

        // Volume up between the two: not a double press of volume down.
        presses.onKey(true, true, 0, 5_000)
        presses.onKey(false, true, 0, 5_100)
        assertFalse(presses.onKey(true, true, 0, 5_200))

        // A held key's repeats aren't presses.
        presses.reset()
        presses.onKey(true, true, 0, 9_000)
        assertFalse(presses.onKey(true, true, 1, 9_050))
        assertFalse(presses.onKey(true, true, 0, 9_200))
    }

    @Test
    fun aDoublePressDuringASessionEndsItAndStopsPhoneActions() = runTest {
        val sessions = PhoneControl4Sessions { 0L }
        val stop = EmergencyStop(InMemoryKeyValueStore(), local = { emptyList() }, gateway = { null })
        var buzzed = 0
        val key = StopKey5(sessions = { sessions }, stop = { stop }, enabled = { true }, scope = backgroundScope, onTripped = { buzzed++ })
        sessions.start("chat-fixture", ControlWay.Accessibility, minutes = 5)
        assertTrue(key.watching())
        // The key is never taken: the volume still changes.
        assertFalse(key.onKey(true, true, 0, 100))
        assertFalse(key.onKey(true, true, 0, 400))
        testScheduler.runCurrent()
        assertNull(sessions.active.value)
        assertEquals(ControlEnd.Stopped, sessions.ended.value)
        assertEquals(1, buzzed)
        waitFor { stop.blocksPhoneActions }
        assertEquals(EmergencyStopLevel.PhoneActions, stop.state.value.level)
    }

    @Test
    fun itWatchesOnlyWithTheSwitchOnAndASessionRunning() = runTest {
        val sessions = PhoneControl4Sessions { 0L }
        val stop = EmergencyStop(InMemoryKeyValueStore(), local = { emptyList() }, gateway = { null })
        var on = false
        val key = StopKey5(sessions = { sessions }, stop = { stop }, enabled = { on }, scope = backgroundScope)
        // No session: two presses are only the volume.
        on = true
        key.onKey(true, true, 0, 100)
        key.onKey(true, true, 0, 300)
        assertFalse(key.watching())
        // A session, but the switch off.
        on = false
        sessions.start("chat-fixture", ControlWay.Shizuku, minutes = 5)
        key.onKey(true, true, 0, 1_000)
        key.onKey(true, true, 0, 1_200)
        assertTrue(sessions.active.value != null)
        // A press made before watching began doesn't pair with one after.
        on = true
        key.onKey(true, true, 0, 1_300)
        assertTrue(sessions.active.value != null)
        testScheduler.runCurrent()
        assertFalse(stop.blocksPhoneActions)
    }

    @Test
    fun offByDefault() = assertFalse(Handsfree5Settings().stopKey)

    /** The engage runs on its own coroutine; it's done within a few scheduler turns. */
    private suspend fun kotlinx.coroutines.test.TestScope.waitFor(check: () -> Boolean) {
        repeat(50) {
            if (check()) return
            testScheduler.runCurrent()
            testScheduler.advanceTimeBy(1)
            kotlinx.coroutines.yield()
        }
        assertTrue(check())
    }
}
