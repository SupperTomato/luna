package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.settings.RunningSend
import kotlin.test.Test
import kotlin.test.assertEquals

/** The ways a message written mid-task can go beside the one the lit key takes ([otherSends]). */
class RunningSegmentsTest {

    @Test
    fun everyWayButTheOneTheKeyTakesIsOffered() {
        assertEquals(listOf(RunningSend.Queue, RunningSend.StopAndSend, RunningSend.Redirect), otherSends(RunningSend.Steer, attachments = false))
        assertEquals(listOf(RunningSend.Steer, RunningSend.StopAndSend, RunningSend.Redirect), otherSends(RunningSend.Queue, attachments = false))
        assertEquals(listOf(RunningSend.Steer, RunningSend.Queue, RunningSend.Redirect), otherSends(RunningSend.StopAndSend, attachments = false))
    }

    @Test
    fun withFilesOnlyWhatCarriesThemIsOffered() {
        assertEquals(listOf(RunningSend.StopAndSend), otherSends(RunningSend.Queue, attachments = true))
        assertEquals(listOf(RunningSend.Queue), otherSends(RunningSend.StopAndSend, attachments = true))
    }

    @Test
    fun aReplyThreadSteersOrQueuesAndNothingElse() {
        assertEquals(listOf(RunningSend.Queue), otherSends(RunningSend.Steer, attachments = false, inThread = true))
        assertEquals(listOf(RunningSend.Steer), otherSends(RunningSend.Queue, attachments = false, inThread = true))
    }
}
