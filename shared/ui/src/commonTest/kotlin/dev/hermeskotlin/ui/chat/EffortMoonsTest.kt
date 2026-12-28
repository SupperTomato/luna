package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.models.ReasoningEffort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EffortMoonsTest {
    private val thinking = ReasoningEffort.entries - ReasoningEffort.Off

    @Test
    fun theMoonsGrowFromACrescentToFull() {
        val light = thinking.map { effortLight(thinking, it) }
        assertEquals(0.12f, light.first(), 0.001f)
        assertEquals(1f, light.last(), 0.001f)
        assertTrue(light.zipWithNext().all { (less, more) -> less < more })
    }

    @Test
    fun offIsDarkAndLeavesTheOthersTheirLight() {
        val choices = listOf(ReasoningEffort.Off, ReasoningEffort.Low, ReasoningEffort.Medium, ReasoningEffort.High)
        assertEquals(0f, effortLight(choices, ReasoningEffort.Off))
        assertEquals(0.12f, effortLight(choices, ReasoningEffort.Low), 0.001f)
        assertEquals(0.56f, effortLight(choices, ReasoningEffort.Medium), 0.001f)
        assertEquals(1f, effortLight(choices, ReasoningEffort.High), 0.001f)
    }

    @Test
    fun aLevelTheModelDoesntOfferHasItsPlaceAmongAllThereAre() {
        val offered = listOf(ReasoningEffort.Low, ReasoningEffort.High)
        assertEquals(effortLight(thinking, ReasoningEffort.Medium), effortLight(offered, ReasoningEffort.Medium))
        assertEquals(1f, effortLight(listOf(ReasoningEffort.High), ReasoningEffort.High))
    }

    @Test
    fun aChatWithoutALevelOfItsOwnShowsTheGatewaysAndNeverOff() {
        assertEquals(1, effortIndex(listOf(ReasoningEffort.Low, ReasoningEffort.High), ReasoningEffort.High))
        assertEquals(1, effortIndex(listOf(ReasoningEffort.Low, ReasoningEffort.Medium), null))
        assertEquals(1, effortIndex(listOf(ReasoningEffort.Off, ReasoningEffort.High), null))
    }

    @Test
    fun aFingerFindsTheMoonUnderIt() {
        fun at(x: Float, rtl: Boolean = false) = effortAt(x, width = 700, count = 7, rtl = rtl)
        assertEquals(0, at(10f))
        assertEquals(3, at(350f))
        assertEquals(6, at(690f))
        // Drawn past an end it stays on the last one there.
        assertEquals(6, at(760f))
        assertEquals(0, at(-30f))
        assertEquals(0, at(690f, rtl = true))
        assertEquals(6, at(10f, rtl = true))
        assertNull(effortAt(0f, width = 0, count = 7, rtl = false))
    }
}
