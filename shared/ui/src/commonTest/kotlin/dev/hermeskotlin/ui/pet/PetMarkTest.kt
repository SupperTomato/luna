package dev.hermeskotlin.ui.pet

import dev.hermeskotlin.core.pet.PetState
import dev.hermeskotlin.designsystem.components.PhaseTone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The small moon a pet's world wears for what the chat is doing. */
class PetMarkTest {

    @Test
    fun itIsHalfWhileHermesWorksAndFullWhenItWaitsForTheUser() {
        for (working in listOf(PetState.Run, PetState.Review)) {
            val mark = assertNotNull(petMark(working), "$working")
            assertEquals(0.5f, mark.lit)
            assertEquals(PhaseTone.Working, mark.tone)
        }
        val waits = assertNotNull(petMark(PetState.Waiting))
        assertEquals(1f, waits.lit)
        assertEquals(PhaseTone.NeedsYou, waits.tone)
    }

    @Test
    fun atRestAndForAPassingPoseThereIsNone() {
        for (pose in listOf(PetState.Idle, PetState.Wave, PetState.Jump, PetState.Failed)) assertNull(petMark(pose), "$pose")
    }
}
