package dev.hermeskotlin.core.voice.engines

/** 16-bit little-endian PCM: the samples, their rate and how many channels are interleaved in them. */
class SpeechPcm(val bytes: ByteArray, val sampleRate: Int, val channels: Int) {
    /** How long it plays, in milliseconds. */
    val durationMs: Long get() = if (sampleRate <= 0 || channels <= 0) 0 else bytes.size / 2L / channels * 1000 / sampleRate

    /**
     * Mix to mono and linearly resample directly into the output. Treat the result as read-only:
     * an already matching recording needs no conversion and shares its bytes.
     */
    fun monoAt(rate: Int): SpeechPcm {
        if (channels == 1 && sampleRate == rate && bytes.size % 2 == 0) return this
        val frames = bytes.size / 2 / channels.coerceAtLeast(1)
        if (frames == 0) return SpeechPcm(byteArrayOf(), sampleRate, 1)
        val count = if (rate == sampleRate) frames.toLong() else frames.toLong() * rate / sampleRate
        require(count in 0L..Int.MAX_VALUE / 2L) { "PCM output is too large" }
        val out = ByteArray(count.toInt() * 2)
        val step = if (rate == sampleRate) 1.0 else sampleRate.toDouble() / rate
        for (i in 0 until count.toInt()) {
            val at = i * step
            val left = at.toInt().coerceAtMost(frames - 1)
            val fraction = at - left
            val a = monoSample(left)
            val value = if (fraction == 0.0) a else {
                val b = monoSample((left + 1).coerceAtMost(frames - 1))
                (a * (1 - fraction) + b * fraction).toInt()
            }
            out[2 * i] = value.toByte()
            out[2 * i + 1] = (value shr 8).toByte()
        }
        return SpeechPcm(out, rate, 1)
    }

    private fun monoSample(frame: Int): Int {
        if (channels == 1) return sample(frame)
        val start = frame * channels
        var sum = 0
        for (channel in 0 until channels) sum += sample(start + channel)
        return sum / channels
    }

    /** The samples as floats in -1..1, as sherpa-onnx takes them. */
    fun floats(): FloatArray = FloatArray(bytes.size / 2) { sample(it) / 32768f }

    private fun sample(index: Int): Int = (bytes[2 * index].toInt() and 0xFF) or (bytes[2 * index + 1].toInt() shl 8)

    companion object {
        /**
         * The PCM inside a WAV file: its `fmt ` chunk must say 16-bit integer PCM (format 1, or the extensible format
         * 0xFFFE). Null for anything else (a compressed recording, a broken file), which only the gateway can read.
         */
        fun fromWav(wav: ByteArray): SpeechPcm? {
            if (wav.size < 12 || wav.decodeToString(0, 4) != "RIFF" || wav.decodeToString(8, 12) != "WAVE") return null
            var at = 12
            var rate = 0
            var channels = 0
            var bits = 0
            var format = 0
            while (at + 8 <= wav.size) {
                val id = wav.decodeToString(at, at + 4)
                val size = wav.intLe(at + 4)
                val body = at + 8
                when (id) {
                    "fmt " -> if (body + 16 <= wav.size) {
                        format = wav.shortLe(body)
                        channels = wav.shortLe(body + 2)
                        rate = wav.intLe(body + 4)
                        bits = wav.shortLe(body + 14)
                    }
                    "data" -> {
                        if ((format != 1 && format != 0xFFFE) || bits != 16 || channels <= 0 || rate <= 0) return null
                        // A recorder that never went back to write the size leaves it 0 or too big: the rest is data.
                        val end = if (size <= 0 || body + size > wav.size) wav.size else body + size
                        val length = (end - body) / (2 * channels) * (2 * channels)
                        return SpeechPcm(wav.copyOfRange(body, body + length), rate, channels)
                    }
                }
                if (size < 0) return null
                at = body + size + (size and 1)
            }
            return null
        }

        private fun ByteArray.intLe(at: Int): Int =
            (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8) or ((this[at + 2].toInt() and 0xFF) shl 16) or (this[at + 3].toInt() shl 24)

        private fun ByteArray.shortLe(at: Int): Int = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)
    }
}
