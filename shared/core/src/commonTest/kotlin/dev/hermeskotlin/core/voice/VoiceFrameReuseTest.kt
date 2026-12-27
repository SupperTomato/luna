package dev.hermeskotlin.core.voice

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class VoiceFrameReuseTest {
    @Test
    fun plannedTransformMatchesADirectSpectrumOfAMicrophoneFrame() {
        val random = Random(19)
        val pcm = ShortArray(320) { random.nextInt().toShort() }
        val windowed = DoubleArray(pcm.size) { i -> pcm[i] / 32768.0 * (0.5 - 0.5 * cos(2 * PI * i / 512)) }
        val magnitudes = (1..255).map { bin ->
            val step = 2 * PI * bin / 512
            val re = pcm.indices.sumOf { i -> windowed[i] * cos(step * i) }
            val im = pcm.indices.sumOf { i -> windowed[i] * sin(step * i) }
            sqrt(re * re + im * im)
        }
        val band = magnitudes.subList(8, 108).sumOf { it * it } / magnitudes.sumOf { it * it }
        val flatness = exp(magnitudes.map { ln(it + 1e-9) }.average()) / magnitudes.average()
        val result = VoiceFrameFeatures().of(pcm, pcm.size, 0.5f)
        assertEquals(band.toFloat(), result.speechBand!!, 1e-5f)
        assertEquals(flatness.toFloat(), result.flatness!!, 1e-5f)
    }

    @Test
    fun shortFramesAreZeroPaddedAndDoNotInheritPreviousSamples() {
        val features = VoiceFrameFeatures()
        val random = Random(17)
        val frame = ShortArray(512) { random.nextInt().toShort() }
        for (read in listOf(512, 320, 17, 511, 2)) {
            val padded = frame.copyOf(read).copyOf(512)
            assertEquals(VoiceFrameFeatures().of(padded, 512, 0.5f), features.of(frame, read, 0.5f))
        }
        assertEquals(VoiceFrame(0f, 0f, 0f), features.of(ShortArray(320), 320, 0f))
        assertEquals(VoiceFrame(0f), features.of(frame, 1, 0f))
    }
}
