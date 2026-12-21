package dev.hermeskotlin.wear

import android.os.Build
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import dev.hermeskotlin.wearlink.Listen4KeywordModel
import dev.hermeskotlin.wearlink.Listen4KeywordSensitivity
import dev.hermeskotlin.wearlink.Listen4KeywordStream
import dev.hermeskotlin.wearlink.Listen4KeywordTokens
import dev.hermeskotlin.wearlink.WatchKeywordModelFiles
import java.io.File

/**
 * sherpa-onnx's keyword spotter on the watch (watchwake5), over the model the phone sent ([store]); the phone's own
 * copy is androidApp's SherpaKeywordModel (listen4), which this follows. Typed phrases are spelled in the model's pieces
 * (Listen4KeywordTokens, from its own sentencepiece model) and written to a keywords file in [dir]; one spotter is kept
 * per set of phrases. Only ARM watches have its native library ([ABIS], wearApp/build.gradle.kts). Each decision logs
 * only that a phrase was heard, never audio.
 */
internal class WatchSherpaKeywordModel(private val store: WatchKeywordModelStore, private val dir: File) : Listen4KeywordModel {
    private var spelling: Listen4KeywordTokens? = null
    private var known: Set<String> = emptySet()
    private var failed = false
    private val spotters = LinkedHashMap<String, Held>()

    /** A loaded spotter; [alive] goes false (under its own lock) once it's released, so no stream touches it after. */
    private class Held(val spotter: KeywordSpotter) {
        var alive = true
    }

    override fun ready(): Boolean = store.ready.value && Build.SUPPORTED_ABIS.any { it in ABIS } && spelling() != null

    @Synchronized
    private fun spelling(): Listen4KeywordTokens? {
        spelling?.let { return it }
        if (failed || !store.ready.value) return null
        return try {
            val folder = store.folder
            val tokens = File(folder, WatchKeywordModelFiles.TOKENS).readLines().mapNotNull { line -> line.substringBeforeLast(' ', "").takeIf { it.isNotEmpty() } }.toSet()
            Listen4KeywordTokens.parse(File(folder, WatchKeywordModelFiles.SPELLING).readBytes()).also {
                known = tokens
                spelling = it
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read the keyword model's spelling", e)
            failed = true
            null
        }
    }

    override fun open(phrases: List<String>, sensitivity: Listen4KeywordSensitivity): Listen4KeywordStream? {
        val spell = spelling() ?: return null
        // Only phrases every piece of which the model has: one unknown piece fails the whole keywords file.
        val spelled = phrases.mapNotNull { phrase -> spell.encode(phrase)?.takeIf { pieces -> pieces.all { it in known } }?.let { phrase to it } }
        if (spelled.isEmpty()) return null
        val lines = spelled.mapIndexed { i, (_, pieces) -> "${pieces.joinToString(" ")} :${sensitivity.boost} #${sensitivity.threshold} @$i" }
        val held = spotter(lines.joinToString("\n", postfix = "\n"), sensitivity) ?: return null
        val stream = synchronized(held) { if (held.alive) held.spotter.createStream() else null } ?: return null
        return Stream(held, stream, spelled.map { it.first })
    }

    @Synchronized
    private fun spotter(keywords: String, sensitivity: Listen4KeywordSensitivity): Held? {
        spotters[keywords]?.let { return it }
        if (failed) return null
        return try {
            dir.mkdirs()
            val file = File(dir, "keywords-${keywords.hashCode().toUInt().toString(16)}.txt")
            file.writeText(keywords)
            val folder = store.folder
            val config = KeywordSpotterConfig().apply {
                featConfig = FeatureConfig().apply {
                    sampleRate = SAMPLE_RATE
                    featureDim = 80
                }
                modelConfig = OnlineModelConfig().apply {
                    transducer = OnlineTransducerModelConfig().apply {
                        encoder = File(folder, WatchKeywordModelFiles.ENCODER).absolutePath
                        decoder = File(folder, WatchKeywordModelFiles.DECODER).absolutePath
                        joiner = File(folder, WatchKeywordModelFiles.JOINER).absolutePath
                    }
                    tokens = File(folder, WatchKeywordModelFiles.TOKENS).absolutePath
                    numThreads = 1
                    provider = "cpu"
                    modelType = "zipformer2"
                    debug = false
                }
                maxActivePaths = 4
                keywordsFile = file.absolutePath
                keywordsScore = sensitivity.boost
                keywordsThreshold = sensitivity.threshold
                numTrailingBlanks = 1
            }
            val made = KeywordSpotter(config = config)
            // One set at a time on a watch (the wake phrases): an older one goes when the phrases change.
            while (spotters.size >= MAX_SPOTTERS) {
                val oldest = spotters.keys.first()
                spotters.remove(oldest)?.let(::drop)
            }
            Held(made).also { spotters[keywords] = it }
        } catch (e: Throwable) {
            // A missing native library (an ABI without it) lands here too: the recognizer listens instead.
            Log.w(TAG, "Couldn't load the keyword model", e)
            failed = true
            null
        }
    }

    /** Lets go of the model (its files are being deleted). */
    @Synchronized
    fun release() {
        spotters.values.forEach(::drop)
        spotters.clear()
        spelling = null
        known = emptySet()
        failed = false
    }

    private fun drop(held: Held) = synchronized(held) {
        held.alive = false
        runCatching { held.spotter.release() }
    }

    private class Stream(private val held: Held, private val stream: OnlineStream, private val phrases: List<String>) : Listen4KeywordStream {
        private var closed = false

        override fun accept(samples: FloatArray, count: Int): String? {
            synchronized(held) {
                if (closed || !held.alive) return null
                val spotter = held.spotter
                stream.acceptWaveform(if (count == samples.size) samples else samples.copyOf(count), SAMPLE_RATE)
                while (spotter.isReady(stream)) {
                    spotter.decode(stream)
                    val keyword = spotter.getResult(stream).keyword
                    if (keyword.isNotBlank()) {
                        spotter.reset(stream)
                        Log.i(TAG, "Heard a keyword")
                        return phrases.getOrNull(keyword.trim().toIntOrNull() ?: -1)
                    }
                }
                return null
            }
        }

        override fun close() {
            synchronized(held) {
                if (closed) return
                closed = true
                runCatching { stream.release() }
            }
        }
    }

    companion object {
        /** The ABIs wearApp carries sherpa-onnx's library for: 64-bit ARM, and 32-bit ARM, which many watches run. */
        val ABIS = setOf("arm64-v8a", "armeabi-v7a")
        private const val TAG = "WatchKeywords"
        private const val SAMPLE_RATE = 16_000
        private const val MAX_SPOTTERS = 2
    }
}
