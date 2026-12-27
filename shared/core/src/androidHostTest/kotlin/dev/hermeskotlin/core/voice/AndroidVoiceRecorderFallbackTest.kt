package dev.hermeskotlin.core.voice

import android.media.AudioDeviceInfo
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.MediaRecorder.AudioSource.MIC
import android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION
import android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.AudioDeviceInfoBuilder
import java.io.ByteArrayOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE, shadows = [AndroidVoiceRecorderFallbackTest.ShadowMic::class, AndroidVoiceRecorderFallbackTest.ShadowSuppression::class, AndroidVoiceRecorderFallbackTest.ShadowEchoCancelling::class])
class AndroidVoiceRecorderFallbackTest {

    @Before fun reset() {
        silentSources = emptySet()
        unavailableSource = null
        readCount = null
        events.clear()
        shadowSources.clear()
        shadowReleased.set(0)
        shadowFrames.set(0)
    }

    @Test fun audioRecordFallsBackToMicWhenVoiceRecognitionDeliversNoFrames() = runBlocking {
        silentSources = setOf(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        var heardCallback = false
        val recording = withTimeout(5_000) {
            AndroidVoiceRecorder(noAudioMs = 2_500).record(activity(), onSpeech = { heardCallback = true })
        }
        assertEquals(listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC), shadowSources.toList())
        assertTrue(recording.heardSpeech && heardCallback && recording.bytes.size > 44)
        assertEquals(2, shadowReleased.get())
    }

    @Test fun fallsBackThroughMicToVoiceCommunicationAndReleasesEachBeforeOpeningNext() = runBlocking {
        silentSources = setOf(VOICE_RECOGNITION, MIC)
        val recorder = AndroidVoiceRecorder()
        val streamed = ByteArrayOutputStream()
        val recording = withTimeout(5_000) {
            recorder.recordLive(activity(), {}, {}) { streamed.write(it) }
        }
        assertTrue(recording.heardSpeech && recording.bytes.size > 44)
        assertContentEquals(recording.bytes.copyOfRange(44, recording.bytes.size), streamed.toByteArray())
        assertFalse(recorder.takeSwitchedToPhoneMic())
        assertLifecycle(VOICE_RECOGNITION, MIC, VOICE_COMMUNICATION)
    }

    @Test fun skipsUnavailableFallbackSourceToVoiceCommunication() = runBlocking {
        silentSources = setOf(VOICE_RECOGNITION)
        unavailableSource = MIC
        val recording = withTimeout(5_000) { AndroidVoiceRecorder().record(activity()) }
        assertTrue(recording.heardSpeech)
        assertLifecycle(VOICE_RECOGNITION, MIC, VOICE_COMMUNICATION)
    }

    @Test fun failsCleanlyAndReleasesEverySourceWhenAllStaySilent() = runBlocking {
        silentSources = setOf(VOICE_RECOGNITION, MIC, VOICE_COMMUNICATION)
        // One deadline: restarting the three seconds on the last source would take five seconds.
        withTimeout(4_500) { assertNoAudio(AndroidVoiceRecorder(noAudioMs = 3_000)) }
        assertLifecycle(VOICE_RECOGNITION, MIC, VOICE_COMMUNICATION)
    }

    @Test fun callAudioRouteStaysOnVoiceCommunicationWithoutFallback() = runBlocking {
        silentSources = setOf(VOICE_COMMUNICATION)
        val route = ChatAudioRoute().apply { check = { true } }
        withTimeout(3_000) { assertNoAudio(AndroidVoiceRecorder(noAudioMs = 1_300, route = route)) }
        assertLifecycle(VOICE_COMMUNICATION)
    }

    @Test fun silentHeadsetStillSwitchesToThePhoneAndReportsItOnce() = runBlocking {
        val route = ChatAudioRoute().apply { check = { true } }
        val recorder = AndroidVoiceRecorder(route = route, silentMicFallback = { true })
        readCount = { source, count -> if (source == VOICE_COMMUNICATION) count else null }
        val recording = withTimeout(3_000) { recorder.record(VoiceActivity(idleMs = 6_000)) }
        assertTrue(recording.heardSpeech)
        assertTrue(recorder.takeSwitchedToPhoneMic())
        assertFalse(recorder.takeSwitchedToPhoneMic())
        assertLifecycle(VOICE_COMMUNICATION, VOICE_RECOGNITION)
    }

    @Test fun finishDuringProbeStopsWithoutOpeningNextSource() = runBlocking {
        val recorder = AndroidVoiceRecorder()
        readCount = { _, _ -> recorder.finish(); 0 }
        assertFalse(withTimeout(2_000) { recorder.record(VoiceActivity()) }.heardSpeech)
        assertLifecycle(VOICE_RECOGNITION)
    }

    @Test fun cancellingDuringSecondProbeReleasesItWithoutOpeningTheThird() = runBlocking {
        val probingMic = CompletableDeferred<Unit>()
        readCount = { source, _ ->
            if (source == MIC) probingMic.complete(Unit)
            0
        }
        withTimeout(3_000) {
            val recording = async { AndroidVoiceRecorder().record(VoiceActivity()) }
            probingMic.await()
            recording.cancelAndJoin()
            assertTrue(recording.isCancelled)
        }
        assertLifecycle(VOICE_RECOGNITION, MIC)
    }

    @Test fun midStreamSilenceDoesNotSwitchSources() = runBlocking {
        readCount = { _, count -> if (shadowFrames.getAndIncrement() < 2) count else 0 }
        withTimeout(3_000) { assertNoAudio(AndroidVoiceRecorder(noAudioMs = 1_300)) }
        assertLifecycle(VOICE_RECOGNITION)
    }

    @Test fun evenOneZeroSampleCommitsToTheSource() = runBlocking {
        readCount = { _, _ -> if (shadowFrames.getAndIncrement() == 0) 1 else 0 }
        withTimeout(3_000) { assertNoAudio(AndroidVoiceRecorder(noAudioMs = 1_300)) }
        assertLifecycle(VOICE_RECOGNITION)
    }

    @Test fun firstSourceUnavailableFailsImmediately() = runBlocking {
        unavailableSource = VOICE_RECOGNITION
        val failure = withTimeout(2_000) { assertFailsWith<IllegalStateException> { AndroidVoiceRecorder().record(VoiceActivity()) } }
        assertEquals("The microphone isn't available.", failure.message)
        assertLifecycle(VOICE_RECOGNITION)
    }

    private suspend fun assertNoAudio(recorder: AndroidVoiceRecorder) {
        val failure = assertFailsWith<IllegalStateException> { recorder.record(VoiceActivity()) }
        assertEquals("The microphone stopped sending audio.", failure.message)
    }

    private fun assertLifecycle(vararg sources: Int) {
        assertEquals(sources.flatMap { listOf("open:$it", "close:$it") }, events.toList())
    }

    private fun activity() = VoiceActivity(silenceMs = 100, idleMs = 2_000, maxMs = 2_000)

    @Implements(AudioRecord::class)
    class ShadowMic {
        private var source = 0
        private val disposed = AtomicBoolean()
        @Implementation fun __constructor__(source: Int, rate: Int, channels: Int, format: Int, buffer: Int) {
            this.source = source
            shadowSources += source
            events += "open:$source"
        }
        @Implementation fun getState() = if (source == unavailableSource) AudioRecord.STATE_UNINITIALIZED else AudioRecord.STATE_INITIALIZED
        @Implementation fun getAudioSessionId() = 1
        @Implementation fun getRoutedDevice(): AudioDeviceInfo? = if (source == VOICE_COMMUNICATION) {
            AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_SCO).build()
        } else null
        @Implementation fun startRecording() = Unit
        @Implementation fun getRecordingState() = AudioRecord.RECORDSTATE_RECORDING
        @Implementation fun read(data: ShortArray, offset: Int, count: Int, readMode: Int): Int {
            if (source in silentSources) return 0
            readCount?.invoke(source, count)?.let { samples ->
                data.fill(0, offset, offset + samples)
                return samples
            }
            // A quiet room, 400 ms in the speech band (past the 300 ms confirmation), then quiet again.
            if (shadowFrames.getAndIncrement() in 16..35) voiceFrame.copyInto(data, offset, offset, offset + count)
            else data.fill(0, offset, offset + count)
            return count
        }
        @Implementation fun stop() = Unit
        @Implementation fun release() {
            if (disposed.compareAndSet(false, true)) {
                events += "close:$source"
                shadowReleased.incrementAndGet()
            }
        }
        companion object { @JvmStatic @Implementation fun getMinBufferSize(rate: Int, channels: Int, format: Int) = 2_560 }
    }

    @Implements(NoiseSuppressor::class) class ShadowSuppression { companion object { @JvmStatic @Implementation fun isAvailable() = false } }
    @Implements(AcousticEchoCanceler::class) class ShadowEchoCancelling { companion object { @JvmStatic @Implementation fun isAvailable() = false } }

    companion object {
        @Volatile private var silentSources: Set<Int> = emptySet()
        @Volatile private var unavailableSource: Int? = null
        @Volatile private var readCount: ((Int, Int) -> Int?)? = null
        private val voiceFrame = ShortArray(LIVE_SAMPLE_RATE / 50) { (12_000 * sin(2 * PI * 800 * it / LIVE_SAMPLE_RATE)).toInt().toShort() }
        private val events = CopyOnWriteArrayList<String>()
        private val shadowSources = CopyOnWriteArrayList<Int>()
        private val shadowReleased = AtomicInteger()
        private val shadowFrames = AtomicInteger()
    }
}