package dev.hermeskotlin.ui.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The one line of light a voice is drawn as: how much a level lights it, and how high a clip's stands along the way. */
class VoiceLinesTest {

    @Test
    fun aQuietVoiceAlreadyShowsAndALoudOneFillsIt() {
        assertEquals(0f, heardLight(0f))
        assertTrue(heardLight(0.01f) > 0.15f)
        assertEquals(1f, heardLight(0.25f))
        assertEquals(1f, heardLight(1f))
    }

    @Test
    fun aClipsLinePassesThroughEachOfItsHeightsAndRunsSmoothlyBetween() {
        val heights = floatArrayOf(0.2f, 0.8f, 0.4f)
        assertEquals(0.2f, ridgeAt(heights, 0f))
        assertEquals(0.8f, ridgeAt(heights, 0.5f))
        assertEquals(0.4f, ridgeAt(heights, 1f))
        // Halfway from one to the next, halfway up.
        assertEquals(0.5f, ridgeAt(heights, 0.25f), absoluteTolerance = 0.0001f)
        // It ends where the clip does.
        assertEquals(0.2f, ridgeAt(heights, -1f))
        assertEquals(0.4f, ridgeAt(heights, 2f))
        assertEquals(0f, ridgeAt(floatArrayOf(), 0.5f), "a clip not read yet")
    }
}
