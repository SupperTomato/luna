package dev.hermeskotlin.ui.settings

import dev.hermeskotlin.core.settings.LIVE_CALLS3_CAP_DEFAULT
import kotlin.test.Test
import kotlin.test.assertEquals

/** A live call's limits come from other devices too, so a stored one need not be among those its menu offers. */
class LiveCallChoicesTest {

    @Test
    fun aStoredLengthShowsAsTheChoiceAtOrAboveIt() {
        assertEquals(LIVE_CALLS3_CAP_DEFAULT, liveCallsCapChoice(LIVE_CALLS3_CAP_DEFAULT))
        assertEquals(60, liveCallsCapChoice(45))
        assertEquals(120, liveCallsCapChoice(500))
        assertEquals(0, liveCallsCapChoice(0))
        assertEquals(0, liveCallsCapChoice(-5))
    }

    @Test
    fun aStoredSilenceShowsAsTheChoiceAtOrAboveIt() {
        assertEquals(10, liveCallsSilenceChoice(10))
        assertEquals(20, liveCallsSilenceChoice(12))
        assertEquals(60, liveCallsSilenceChoice(600))
        assertEquals(0, liveCallsSilenceChoice(0))
        assertEquals(0, liveCallsSilenceChoice(-1))
    }
}
