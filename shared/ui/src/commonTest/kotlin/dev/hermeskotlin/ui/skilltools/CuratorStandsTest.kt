package dev.hermeskotlin.ui.skilltools

import dev.hermeskotlin.core.skilltools.CuratorStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class CuratorStandsTest {
    private val ran = CuratorStatus(lastRunAt = "2026-01-02T03:04:05Z")

    @Test
    fun aPassUnderWayComesBeforeWhetherMoreMayFollow() {
        assertEquals(CuratorStands.Running, curatorStands(ran.copy(paused = true), running = true))
        assertEquals(CuratorStands.Paused, curatorStands(ran.copy(paused = true), running = false))
    }

    @Test
    fun switchedOffInTheConfigItIsOffWhateverElseIsSet() {
        assertEquals(CuratorStands.Off, curatorStands(ran.copy(enabled = false, paused = true), running = false))
    }

    @Test
    fun itHasTidiedOnlyOnceItRan() {
        assertEquals(CuratorStands.Never, curatorStands(CuratorStatus(), running = false))
        assertEquals(CuratorStands.Tidied, curatorStands(ran, running = false))
    }
}
