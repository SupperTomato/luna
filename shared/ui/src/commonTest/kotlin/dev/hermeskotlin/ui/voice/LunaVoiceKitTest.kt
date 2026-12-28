package dev.hermeskotlin.ui.voice

import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.settings.VoiceInputMode
import dev.hermeskotlin.designsystem.components.MoonOrbState
import dev.hermeskotlin.ui.assistant.AssistantCardState
import dev.hermeskotlin.ui.assistant.AssistantPhase
import dev.hermeskotlin.ui.assistant.assistantMoonState
import dev.hermeskotlin.ui.voice.VoiceAudioFixtures.audio
import dev.hermeskotlin.ui.voice.VoiceAudioFixtures.gateway
import dev.hermeskotlin.ui.voice.VoiceAudioFixtures.offlineSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Luna's voice screens: what the light on the Moon's edge does in each moment, and the voice screen's Hands-free / Push to
 * talk / Talk choice.
 */
class LunaVoiceKitTest {

    private fun rimOf(state: VoiceChatState) = voiceRim(voiceSign(state))

    /** [ms] go by in steps of a frame. */
    private fun RimVoice.pass(ms: Int, rim: VoiceRim, level: Float = 0f) = repeat(ms / 16) { step(16f, rim, level) }

    @Test
    fun theLightOnTheMoonsEdgeFollowsTheVoice() {
        assertEquals(VoiceRim.Listening, rimOf(VoiceChatState(VoicePhase.Listening)))
        assertEquals(VoiceRim.Listening, rimOf(VoiceChatState(VoicePhase.Listening, hearing = true)))
        assertEquals(VoiceRim.Speaking, rimOf(VoiceChatState(VoicePhase.Speaking)))
        for (phase in listOf(VoicePhase.Connecting, VoicePhase.Transcribing, VoicePhase.Thinking)) {
            assertEquals(VoiceRim.Working, rimOf(VoiceChatState(phase)), "$phase")
        }
        // Waiting for a press it is an even line; muted, held by a phone call or over it gives no light.
        assertEquals(VoiceRim.Ready, rimOf(VoiceChatState(VoicePhase.Listening, waitingToTalk = true)))
        assertEquals(VoiceRim.Dark, rimOf(VoiceChatState(VoicePhase.Listening, muted = true, level = 0.8f)))
        assertEquals(VoiceRim.Dark, rimOf(VoiceChatState(VoicePhase.Speaking, calls3 = LiveCalls3View(otherCall = true))))
        assertEquals(VoiceRim.Dark, rimOf(VoiceChatState(VoicePhase.Off)))
        // Only what follows something is drawn anew with every frame.
        assertEquals(listOf(VoiceRim.Listening, VoiceRim.Working, VoiceRim.Speaking), VoiceRim.entries.filter { it.moves })
    }

    /** By its shape alone: how much of it is lit. */
    @Test
    fun theSmallMoonTellsTheMomentsApart() {
        val open = listOf(VoiceSign.Connecting, VoiceSign.Listening, VoiceSign.Hearing, VoiceSign.Working, VoiceSign.Speaking).map { voiceMark(it).first }
        assertEquals(open.size, open.toSet().size, "two moments share a moon: $open")
        assertTrue(open.all { it > 0f }, "$open")
        for (sign in listOf(VoiceSign.Ready, VoiceSign.Muted, VoiceSign.Paused, VoiceSign.Off)) assertEquals(0f, voiceMark(sign).first, "$sign")
    }

    @Test
    fun aSwellRisesInTheMiddleRunsOutToTheSidesAndDiesAway() {
        val voice = RimVoice()
        assertTrue(voice.resting)
        voice.pass(320, VoiceRim.Listening, level = 1f)
        assertTrue(voice.at(0) > 0.9f, "the middle is at ${voice.at(0)}")
        assertEquals(0f, voice.at(RIM_SAMPLES / 2), "it was heard halfway out at once")
        voice.pass(800, VoiceRim.Listening, level = 1f)
        assertTrue(voice.at(RIM_SAMPLES / 2) > 0.5f, "halfway out it is at ${voice.at(RIM_SAMPLES / 2)}")
        assertEquals(0f, voice.at(RIM_SAMPLES), "it stands at the screen's side")
        assertFalse(voice.resting)
        voice.pass(3_000, VoiceRim.Listening)
        assertTrue(voice.resting, "a quiet room keeps it at ${voice.highest}")
    }

    @Test
    fun thePointOfLightIsThereOnlyWhileItWorks() {
        val voice = RimVoice()
        voice.pass(1_600, VoiceRim.Working)
        assertTrue(voice.point > 0.9f)
        repeat(600) {
            voice.step(16f, VoiceRim.Working, 0f)
            assertTrue(abs(voice.pointAt()) < 0.9f, "it runs off the edge at ${voice.pointAt()}")
        }
        voice.pass(2_000, VoiceRim.Listening)
        assertTrue(voice.resting, "it still shines at ${voice.point}")
    }

    @Test
    fun hermessVoiceSpreadsTheLightAndAMutedMicrophoneGivesNone() {
        val voice = RimVoice()
        voice.pass(1_600, VoiceRim.Speaking)
        val between = voice.spread
        assertTrue(between > 0.2f, "between two words the light goes out: $between")
        voice.pass(1_600, VoiceRim.Speaking, level = 0.8f)
        assertTrue(voice.spread > between + 0.2f, "it doesn't follow the voice: ${voice.spread}")

        val muted = RimVoice()
        muted.pass(1_600, VoiceRim.Dark, level = 1f)
        assertTrue(muted.resting)
    }

    /** A live call's loudness comes over WebRTC and isn't known here: its light rises and falls as speech does. */
    @Test
    fun aVoiceWhoseLoudnessIsntKnownStillRisesAndFalls() {
        val heard = List(1_500) { speechSwell(it * 40f) }
        assertTrue(heard.all { it in 0f..1f })
        assertTrue(heard.max() - heard.min() > 0.4f, "${heard.min()} to ${heard.max()}")
    }

    @Test
    fun theMoonsEdgeIsHighestInTheMiddleAndFallsAlikeToBothSides() {
        val edge = HorizonEdge(width = 360f, drop = 63f)
        assertEquals(0f, edge.below(0f), absoluteTolerance = 0.05f)
        assertEquals(63f, edge.below(180f), absoluteTolerance = 0.05f)
        assertEquals(edge.below(-90f), edge.below(90f))
        assertTrue(edge.radius > 180f, "the Moon fits on the screen")
        // Before it's measured there is nothing to divide by.
        assertTrue(HorizonEdge(width = 0f, drop = 0f).radius.isFinite())
    }

    @Test
    fun aQuietMicStillMovesTheLightAndALoudOneTopsOut() {
        assertEquals(0f, lunaVoiceLevel(0f))
        assertTrue(lunaVoiceLevel(0.05f) > 0.4f)
        assertEquals(1f, lunaVoiceLevel(0.5f))
        assertEquals(1f, lunaVoiceLevel(3f))
    }

    @Test
    fun theAssistantsMoonFollowsTheMicrophoneTheAnswerAndTheWork() {
        val ready = AssistantCardState(AssistantPhase.Ready, connected = true)
        assertEquals(MoonOrbState.Idle, assistantMoonState(ready))
        assertIs<MoonOrbState.Listening>(assistantMoonState(ready.copy(dictation = DictationState(recording = true, level = 0.2f))))
        assertEquals(MoonOrbState.Thinking, assistantMoonState(ready.copy(chat = ChatState(running = true))))
        assertIs<MoonOrbState.Speaking>(assistantMoonState(ready.copy(speaking = true)))
        assertEquals(MoonOrbState.Thinking, assistantMoonState(AssistantCardState(AssistantPhase.Loading)))
    }

    @Test
    fun switchingToHandsFreeWhileWaitingForAPressListensAtOnceWithPausesEndingIt() = runTest {
        val mic = HeldMicrophone()
        // Nothing comes of the first request, so the chat goes back to waiting for the next press.
        val voice = VoiceController(audio(""), mic, LoggingPlayer(), backgroundScope, backgroundScope)
        voice.options = VoiceOptions(inputMode = VoiceInputMode.PushToTalk)

        voice.startChat(offlineSession(), gateway, null)
        mic.started.receive()
        voice.chat.first { it.talking }
        voice.talk()
        voice.chat.first { it.waitingToTalk }

        voice.switchInputMode(VoiceInputMode.Automatic)

        assertEquals(2, mic.started.receive())
        val listening = voice.chat.first { it.phase == VoicePhase.Listening && !it.waitingToTalk }
        assertEquals(VoiceInputMode.Automatic, listening.inputMode)
        assertTrue(!listening.talking, "a hands-free listen isn't a press-held recording")
        assertTrue(mic.activities[1].silenceMs < Long.MAX_VALUE, "a pause ends a hands-free listen")
        voice.stopChat()
    }

    @Test
    fun switchingMidRecordingToHandsFreeSendsWhatWasSaid() = runTest {
        val mic = HeldMicrophone()
        val voice = VoiceController(audio("Stop."), mic, LoggingPlayer(), backgroundScope, backgroundScope)
        voice.options = VoiceOptions(inputMode = VoiceInputMode.Talk)

        voice.startChat(offlineSession(), gateway, null)
        mic.started.receive()
        voice.chat.first { it.talking }

        voice.switchInputMode(VoiceInputMode.Automatic)

        voice.chat.first { it.phase == VoicePhase.Off }
        assertEquals(1, mic.finishes)
    }

    @Test
    fun theSameModeOrAChatNotRunningChangesNothing() = runTest {
        val voice = VoiceController(audio(""), HeldMicrophone(), LoggingPlayer(), backgroundScope, backgroundScope)
        voice.switchInputMode(VoiceInputMode.Talk)
        assertEquals(VoiceInputMode.Automatic, voice.chat.value.inputMode)
    }
}
