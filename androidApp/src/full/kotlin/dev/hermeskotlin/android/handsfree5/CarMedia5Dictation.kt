package dev.hermeskotlin.android.handsfree5

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import dev.hermeskotlin.android.R

/**
 * One request said in the car, through the phone's speech recognizer (on the phone itself where it has one): the way
 * any media app listens while Android Auto projects, since the car's own microphone (car4's CarAudioRecord) belongs to
 * Car App Library apps. Every SpeechRecognizer call must be on the main thread, so all of it runs on the main looper.
 *
 * After PhilWheat/HermesAndroidAuto @233b9ee (MIT), car/DictationController.kt.
 */
internal class CarMedia5Dictation(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onError: (String) -> Unit,
) : CarMedia5Mic {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    /** A cancel the driver asked for isn't reported as a failure. */
    @Volatile private var cancelled = false

    override fun start() {
        handler.post {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                onError(context.getString(R.string.carmedia5_mic_missing))
                return@post
            }
            cancelled = false
            try {
                recognizer?.destroy()
                val made = (if (Build.VERSION.SDK_INT >= 31) runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() else null)
                    ?: SpeechRecognizer.createSpeechRecognizer(context)
                recognizer = made
                made.setRecognitionListener(listener)
                made.startListening(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true),
                )
            } catch (e: Exception) {
                // Never let it escape: a crash would end the car's surface for the whole drive.
                onError(context.getString(R.string.carmedia5_not_heard))
            }
        }
    }

    override fun cancel() {
        handler.post {
            cancelled = true
            recognizer?.cancel()
        }
    }

    override fun release() {
        handler.post {
            recognizer?.destroy()
            recognizer = null
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            partialResults.said()?.let(onPartial)
        }

        override fun onResults(results: Bundle?) {
            if (cancelled) return
            onFinal(results.said().orEmpty())
        }

        override fun onError(error: Int) {
            if (cancelled) return
            onError(
                context.getString(
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.carmedia5_mic_missing
                        SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> R.string.carmedia5_mic_busy
                        else -> R.string.carmedia5_not_heard
                    },
                ),
            )
        }
    }

    private fun Bundle?.said(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
}
