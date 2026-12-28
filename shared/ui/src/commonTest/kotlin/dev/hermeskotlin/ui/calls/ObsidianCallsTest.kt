package dev.hermeskotlin.ui.calls

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.ui.calls.CallStatus.Doing
import dev.hermeskotlin.ui.voice.LiveCalls3View
import dev.hermeskotlin.ui.voice.VoiceChatState
import dev.hermeskotlin.ui.voice.VoicePhase
import dev.hermeskotlin.ui.voice.VoiceSign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The call screen's sign beside its status, and a call held by another one saying so. */
class ObsidianCallsTest {
    private val call = PhoneCallState("Hermes")

    private fun on(voice: VoiceChatState) = call.copy(voice = voice)

    @Test
    fun theSignIsTheVoicesFromTheFirstRingUntilItEnds() {
        assertEquals(VoiceSign.Connecting, callSign(call))
        // Picked up, the voice not started yet: still on its way, not over.
        assertEquals(VoiceSign.Connecting, callSign(on(VoiceChatState(VoicePhase.Off))))
        assertEquals(VoiceSign.Listening, callSign(on(VoiceChatState(VoicePhase.Listening))))
        assertEquals(VoiceSign.Muted, callSign(on(VoiceChatState(VoicePhase.Listening, live = true, muted = true))))
        assertEquals(VoiceSign.Working, callSign(on(VoiceChatState(VoicePhase.Thinking, working = "web_search"))))
        assertEquals(VoiceSign.Speaking, callSign(on(VoiceChatState(VoicePhase.Speaking))))
        // Over, whatever the voice was last seen doing.
        assertEquals(VoiceSign.Off, callSign(on(VoiceChatState(VoicePhase.Speaking)).copy(ended = true)))
    }

    @Test
    fun theCallersWorldGivesUpItsRoomBeforeTheWordsAndTheButtonsDo() {
        val measures = listOf(340, 520, 640, 740, 900).map { callMeasures(it.dp) }
        assertEquals(measures.map { it.world }.sorted(), measures.map { it.world })
        assertTrue(measures.first().world < measures.last().world)
        // Decline, Answer and End stay well over a thumb's width on every one of them.
        assertTrue(measures.all { it.main >= 60.dp }, "$measures")
    }

    /** The words and the glyph beside them never say different things: listening only while the microphone is open. */
    @Test
    fun theStatusSaysListeningOnlyWhileTheMicrophoneIsOpen() {
        val written = on(VoiceChatState(VoicePhase.Transcribing))
        assertEquals(CallStatus.Live("0:09", Doing.Thinking), callStatus(written, 9))
        assertEquals(VoiceSign.Working, callSign(written))
        for (phase in VoicePhase.entries) {
            for (muted in listOf(true, false)) {
                val state = on(VoiceChatState(phase, muted = muted))
                val says = (callStatus(state, 9) as? CallStatus.Live)?.doing == Doing.Listening
                assertEquals(says, callSign(state).live, "$phase, muted $muted")
            }
        }
    }

    @Test
    fun aCallHeldByAnotherOneSaysItsPausedNotListening() {
        val held = on(VoiceChatState(VoicePhase.Listening, live = true, calls3 = LiveCalls3View(otherCall = true)))
        assertEquals(CallStatus.Live("0:30", Doing.Paused), callStatus(held, 30))
        assertEquals(VoiceSign.Paused, callSign(held))
        // Not before it's on the line, nor once it's over.
        assertEquals(CallStatus.Connecting, callStatus(held.copy(voice = held.voice.copy(phase = VoicePhase.Connecting)), 1))
        assertEquals(CallStatus.Ended, callStatus(held.copy(ended = true), 30))
    }
}
