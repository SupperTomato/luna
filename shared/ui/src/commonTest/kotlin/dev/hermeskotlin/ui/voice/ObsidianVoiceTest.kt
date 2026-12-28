package dev.hermeskotlin.ui.voice

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.VoiceInputMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The voice screens' signs, meter and measures: every state has a glyph and a shape of its own, an open microphone never
 * looks shut, and the words, Mute and End keep their room on every window.
 */
class ObsidianVoiceTest {
    private val listening = VoiceChatState(VoicePhase.Listening)

    /** Widths by heights in dp: phones held upright, a cover screen, phones on their side, a small split and a desktop pane. */
    private val windows = listOf(
        320 to 520, 320 to 640, 360 to 592, 360 to 740, 412 to 860, 340 to 350, 760 to 340, 320 to 240, 560 to 900, 1000 to 700,
    )

    @Test
    fun theSignFollowsWhatTheVoiceIsDoing() {
        assertEquals(VoiceSign.Off, voiceSign(VoiceChatState()))
        assertEquals(VoiceSign.Connecting, voiceSign(VoiceChatState(VoicePhase.Connecting)))
        assertEquals(VoiceSign.Listening, voiceSign(listening))
        assertEquals(VoiceSign.Hearing, voiceSign(listening.copy(hearing = true)))
        assertEquals(VoiceSign.Ready, voiceSign(listening.copy(inputMode = VoiceInputMode.PushToTalk, waitingToTalk = true)))
        assertEquals(VoiceSign.Working, voiceSign(VoiceChatState(VoicePhase.Transcribing)))
        assertEquals(VoiceSign.Working, voiceSign(VoiceChatState(VoicePhase.Thinking)))
        assertEquals(VoiceSign.Speaking, voiceSign(VoiceChatState(VoicePhase.Speaking)))
        assertEquals(VoiceSign.Muted, voiceSign(listening.copy(muted = true, hearing = true)))
    }

    @Test
    fun aPhoneCallPausesTheVoiceWhateverItWasDoing() {
        for (phase in VoicePhase.entries - VoicePhase.Off) {
            for (muted in listOf(true, false)) {
                assertEquals(VoiceSign.Paused, voiceSign(VoiceChatState(phase, muted = muted, calls3 = LiveCalls3View(otherCall = true))), "$phase, muted $muted")
            }
        }
        assertEquals(VoiceSign.Off, voiceSign(VoiceChatState(calls3 = LiveCalls3View(otherCall = true))))
    }

    /** Mute is the microphone's: Hermes works and speaks on, so the sign and the light say that and Muted is said beside it. */
    @Test
    fun muteDoesNotHideHermesWorkingOrSpeaking() {
        val speaking = VoiceChatState(VoicePhase.Speaking, live = true, muted = true)
        assertEquals(VoiceSign.Speaking, voiceSign(speaking))
        assertTrue(speaking.mutedAside)
        assertEquals(VoiceRim.Speaking, voiceRim(voiceSign(speaking)))

        val thinking = VoiceChatState(VoicePhase.Thinking, live = true, muted = true)
        assertEquals(VoiceSign.Working, voiceSign(thinking))
        assertTrue(thinking.mutedAside)
        assertEquals(VoiceRim.Working, voiceRim(voiceSign(thinking)))

        // Where the headline says Muted already, it isn't said twice.
        assertFalse(listening.copy(muted = true).mutedAside)
        assertFalse(VoiceChatState(VoicePhase.Speaking).mutedAside)
        assertFalse(speaking.copy(calls3 = LiveCalls3View(otherCall = true)).mutedAside)
    }

    @Test
    fun noTwoStatesLookAlikeInAStillGreyPicture() {
        val shared = VoiceSign.entries.groupBy { it.icon }.values.filter { it.size > 1 }
        assertTrue(shared.isEmpty(), "signs share a glyph: $shared")
        // The five moments that matter most differ on the meter too, by shape alone.
        val shapes = listOf(VoiceSign.Listening, VoiceSign.Working, VoiceSign.Speaking, VoiceSign.Muted, VoiceSign.Ready).map { it.meter }
        assertEquals(shapes.size, shapes.toSet().size, "two moments share a meter: $shapes")
    }

    @Test
    fun onlyAnOpenMicrophoneIsLive() {
        assertEquals(listOf(VoiceSign.Listening, VoiceSign.Hearing), VoiceSign.entries.filter { it.live })
    }

    @Test
    fun aVoiceMessageInPartsSaysWhetherItsBeingRecorded() {
        val held = VoiceDraftState(open = true, parts = 2, millis = 64_000)
        assertEquals(VoiceSign.Ready, draftSign(VoiceDraftState(open = true)))
        assertEquals(VoiceSign.Paused, draftSign(held))
        assertEquals(VoiceSign.Listening, draftSign(held.copy(recording = true)))
        assertEquals(VoiceSign.Speaking, draftSign(held.copy(playing = true)))
        assertEquals(VoiceSign.Working, draftSign(held.copy(writing = true)))
    }

    /** Talk and Send wait for a press, so the ground asks for one in full ink; over a reply a press only cuts in. */
    @Test
    fun theGroundAsksForAPressOnlyWhileOneIsAwaited() {
        val pushToTalk = VoiceChatState(VoicePhase.Listening, inputMode = VoiceInputMode.PushToTalk)
        assertTrue(talkAwaited(pushToTalk.copy(waitingToTalk = true)))
        assertTrue(talkAwaited(pushToTalk.copy(talking = true)))
        assertFalse(talkAwaited(pushToTalk.copy(phase = VoicePhase.Speaking)))
        assertFalse(talkAwaited(pushToTalk.copy(phase = VoicePhase.Thinking)))
    }

    @Test
    fun anOpenMicrophoneNeverLiesFlatAndRisesWithTheVoice() {
        assertTrue(voiceSwell(VoiceMeter.Wave, 0f, level = 0f, time = 0f) > 0.1f, "a quiet room draws a flat line")
        for (x in listOf(-0.9f, -0.5f, 0f, 0.3f, 0.8f)) {
            val quiet = voiceSwell(VoiceMeter.Wave, x, level = 0f, time = 0f)
            val soft = voiceSwell(VoiceMeter.Wave, x, level = 0.3f, time = 0f)
            val loud = voiceSwell(VoiceMeter.Wave, x, level = 1f, time = 0f)
            assertTrue(quiet < soft && soft < loud, "at $x: $quiet, $soft, $loud")
            assertTrue(loud <= 1f)
            // A level past the top draws no taller than the meter.
            assertEquals(loud, voiceSwell(VoiceMeter.Wave, x, level = 4f, time = 0f))
        }
    }

    @Test
    fun hermessVoiceMovesOnABeatOfItsOwnNotTheMicrophones() {
        val along = listOf(-0.8f, -0.4f, 0f, 0.4f, 0.8f)
        for (x in along) {
            val swell = voiceSwell(VoiceMeter.Voice, x, level = 0f, time = 0.4f)
            assertTrue(swell in 0f..1f)
            assertEquals(swell, voiceSwell(VoiceMeter.Voice, x, level = 1f, time = 0.4f))
        }
        assertTrue(along.any { voiceSwell(VoiceMeter.Voice, it, 0f, 0f) != voiceSwell(VoiceMeter.Voice, it, 0f, 0.5f) })
    }

    /** What isn't a voice stays a line, and every shape closes at both of its ends. */
    @Test
    fun onlyAVoiceSwells() {
        for (meter in VoiceMeter.entries) {
            assertEquals(0f, voiceSwell(meter, -1f, level = 1f, time = 0.3f), "$meter")
            assertEquals(0f, voiceSwell(meter, 1f, level = 1f, time = 0.3f), "$meter")
        }
        for (meter in listOf(VoiceMeter.Dots, VoiceMeter.Cut, VoiceMeter.Rest)) assertEquals(0f, voiceSwell(meter, 0f, level = 1f, time = 0.3f), "$meter")
    }

    @Test
    fun onlyAWindowAsTallAsAPhoneHeldUprightIsRoomy() {
        for ((width, height) in listOf(340 to 350, 760 to 340, 320 to 520)) assertFalse(voiceLayout(width.dp, height.dp, 1f).roomy, "$width by $height")
        for ((width, height) in listOf(360 to 592, 360 to 740, 412 to 860, 1000 to 700)) assertTrue(voiceLayout(width.dp, height.dp, 1f).roomy, "$width by $height")
    }

    @Test
    fun theMoonsGroundGivesWayToTheWordsAndToLargeText() {
        val phone = voiceLayout(360.dp, 740.dp, 1f)
        assertTrue(phone.ground < 740.dp * 0.42f, "the ground takes ${phone.ground}")
        assertTrue(voiceLayout(360.dp, 592.dp, 1f).ground / 592.dp < phone.ground / 740.dp, "a small phone gives as much of its height")
        assertTrue(voiceLayout(360.dp, 740.dp, 1.5f).ground < phone.ground)
        // A smaller font than usual doesn't raise the Moon.
        assertEquals(phone.ground, voiceLayout(360.dp, 740.dp, 0.85f).ground)
        // A short window keeps only what the keys stand on.
        for ((width, height) in listOf(340 to 350, 760 to 340)) assertEquals(0.dp, voiceLayout(width.dp, height.dp, 1f).ground)
    }

    /** The three keys share the ground's width less 12 dp a side, and no more than 440 dp. */
    @Test
    fun theKeysFitEveryWindowAndStayAThumbWide() {
        for ((width, height) in windows) {
            val disc = voiceLayout(width.dp, height.dp, 1f).disc
            val place = minOf(width.dp - 24.dp, 440.dp) / 3
            assertTrue(disc <= place, "a key of $disc doesn't fit $place at $width by $height")
            assertTrue(disc >= 48.dp, "$disc is too small to tap at $width by $height")
        }
    }

    /** The Moon's edge falls away to the sides, but never past the glyph of an outer key, which would then hang in the sky. */
    @Test
    fun theOuterKeysStandOnTheMoon() {
        for ((width, height) in windows) {
            val layout = voiceLayout(width.dp, height.dp, 1f)
            val edge = HorizonEdge(width.toFloat(), layout.drop.value)
            // A glyph is 28 dp wide in the middle of its key, and there are at least 14 dp over the keys.
            val outer = minOf(width - 24, 440) / 3f + 14f
            val glyphTop = 14f + (layout.disc.value - 28f) / 2
            assertTrue(edge.below(outer) < glyphTop, "the edge is ${edge.below(outer)} down over a glyph at $glyphTop, $width by $height")
        }
    }

    @Test
    fun aLongPassageIsSetSmallerButNeverTooSmallForTheSerif() {
        for (roomy in listOf(true, false)) {
            val sizes = listOf(12, 90, 91, 220, 221, 1_200).map { voiceWordSize(it, roomy) }
            assertEquals(sizes.sortedDescending(), sizes, "longer words grow, roomy $roomy")
            assertTrue(sizes.first() > sizes.last())
            assertTrue(sizes.all { it >= 18f }, "$sizes")
        }
        assertTrue(voiceWordSize(20, roomy = false) < voiceWordSize(20, roomy = true))
    }
}
