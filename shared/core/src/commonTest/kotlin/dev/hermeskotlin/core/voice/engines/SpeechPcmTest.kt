package dev.hermeskotlin.core.voice.engines

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SpeechPcmTest {
    @Test
    fun readyMonoNeedsNoNewBufferButIncompleteSamplesStillDrop() {
        val ready = SpeechPcm(byteArrayOf(1, 2, 3, 4), 16_000, 1)
        assertSame(ready.bytes, ready.monoAt(16_000).bytes)
        assertContentEquals(ready.bytes, SpeechPcm(ready.bytes + 5, 16_000, 1).monoAt(16_000).bytes)
    }

    @Test
    fun mixingStillRoundsEachFrameBeforeLinearInterpolation() {
        val random = Random(15)
        for (channels in 1..3) for (inputRate in listOf(8_000, 16_000, 22_050, 44_100, 48_000)) {
            val input = ShortArray(257 * channels) { random.nextInt().toShort() }
            val bytes = littleEndian(input) + 42
            val mono = input.toList().chunked(channels).map { it.sum() / channels }
            val expected = ShortArray(mono.size * 16_000 / inputRate) { i ->
                val position = i * (inputRate / 16_000.0)
                val a = position.toInt()
                val b = minOf(a + 1, mono.lastIndex)
                val fraction = position - a
                (mono[a] * (1 - fraction) + mono[b] * fraction).toInt().toShort()
            }
            val result = SpeechPcm(bytes, inputRate, channels).monoAt(16_000)
            assertEquals(16_000, result.sampleRate)
            assertEquals(1, result.channels)
            assertContentEquals(littleEndian(expected), result.bytes, "$inputRate Hz, $channels channels")
        }
    }

    private fun littleEndian(samples: ShortArray) = ByteArray(2 * samples.size) {
        (samples[it / 2].toInt() shr (8 * (it % 2))).toByte()
    }
}
