package dev.hermeskotlin.ui.skilltools

import dev.hermeskotlin.core.capabilities.HubScan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SkillScanTest {

    @Test
    fun whatTheGatewayRefusesIsNeverCalledSafe() {
        val refused = HubScan(verdict = "safe", policy = "block")
        assertTrue(refused.blocked)
        assertEquals(ScanTone.Danger, refused.tone())
    }

    @Test
    fun aDangerousSkillThatMayStillBeInstalledIsSaidToBeDangerous() {
        val risky = HubScan(verdict = "dangerous", policy = "ask")
        assertFalse(risky.blocked)
        assertEquals(ScanTone.Danger, risky.tone())
    }

    @Test
    fun onlyAPlainYesIsSafeAndAnythingUnknownAsksForALook() {
        assertEquals(ScanTone.Safe, HubScan(verdict = "Safe", policy = "allow").tone())
        assertEquals(ScanTone.Care, HubScan(verdict = "caution", policy = "ask").tone())
        assertEquals(ScanTone.Care, HubScan(verdict = "", policy = "").tone())
    }
}
