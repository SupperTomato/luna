package dev.hermeskotlin.wear

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import dev.hermeskotlin.wearlink.*
import kotlinx.coroutines.Dispatchers

/*
 * watchwake5: the wake phrase on the watch heard by listen4's keyword model (Listen4KeywordWakeEngine, shared/wearlink),
 * not only by the watch's recognizer. Picked on the phone (Settings › Voice › Voice chat › Wake phrase on the watch ›
 * Watch listens with) and sent with the watch's other wake settings ([WatchWakeSettings.listenWith]); the model
 * comes from the phone (WatchKeywordModel.kt). It listens only inside the wake windows talkwatch4 opens (WatchWake.kt,
 * WatchWakeService.kt), with the same rules. The recognizer stays the default and the fallback: a phrase the model can't
 * spell, a model not here yet or one that won't load, a low battery.
 *
 * Battery: the model runs only during a window (about five seconds at a time, at most once per screen-on), on one CPU
 * thread, about 6 MB of model kept loaded while picked. Not measured on a watch: sherpa-onnx's 3.3M keyword model is
 * built to run far faster than real time on a phone core, so a few seconds of one watch core per window is the
 * expected cost. With battery saver on, or 15% or less and not charging, the recognizer listens instead.
 */

/** listen4's keyword engine as the watch's [WatchWakeEngine]: the same four outcomes, the microphone let go on return. */
class WatchKeywordWakeAdapter(private val engine: Listen4WakeEngine) : WatchWakeEngine {
    override fun available(): Boolean = runCatching { engine.available() }.getOrDefault(false)

    override suspend fun listen(phrases: List<String>, windowMs: Long): WakeHeard = when (engine.listen(phrases, windowMs).result) {
        Listen4WakeResult.Heard -> WakeHeard.Heard
        Listen4WakeResult.NotHeard -> WakeHeard.NotHeard
        Listen4WakeResult.Unavailable -> WakeHeard.Unavailable
        Listen4WakeResult.Failed -> WakeHeard.Failed
    }
}

/**
 * What listens in a wake window: [keyword] (null unless the keyword model is picked) while it's ready and the battery
 * isn't low ([lowBattery]), else [recognizer]. A keyword listen that can't run (no phrase it can spell, the model
 * missing or broken) hands what's left of the window to the recognizer.
 */
class WatchWake5Engine(
    private val recognizer: WatchWakeEngine,
    private val keyword: () -> WatchWakeEngine?,
    private val lowBattery: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
) : WatchWakeEngine {
    private fun keywordNow(): WatchWakeEngine? {
        if (runCatching(lowBattery).getOrDefault(false)) return null
        return runCatching(keyword).getOrNull()?.takeIf { it.available() }
    }

    override fun available(): Boolean = keywordNow() != null || recognizer.available()

    override suspend fun listen(phrases: List<String>, windowMs: Long): WakeHeard {
        val keyword = keywordNow() ?: return recognizer.listen(phrases, windowMs)
        val began = now()
        val heard = keyword.listen(phrases, windowMs)
        if (heard != WakeHeard.Unavailable) return heard
        val left = windowMs - (now() - began)
        return if (left > 0) recognizer.listen(phrases, left) else WakeHeard.NotHeard
    }
}

/** The wake engine for this watch: the recognizer, or the keyword model while it's picked (with the recognizer behind it). */
internal fun watchWakeEngine(context: Context): WatchWakeEngine {
    val app = context.applicationContext
    val prefs = WatchWakePrefs.of(app)
    return WatchWake5Engine(
        recognizer = AndroidWatchWakeEngine(app),
        keyword = {
            if (prefs.phone.value.listenWith != WatchWakeListenWith.KeywordModel) null
            else WatchKeywordWakeAdapter(
                Listen4KeywordWakeEngine(WatchKeywordModels.of(app).model, WatchKeywordMic(app), { prefs.phone.value.sensitivity }, io = Dispatchers.IO),
            )
        },
        lowBattery = { watchWake5BatteryLow(app) },
    )
}

/** Battery saver is on, or the battery is at [WATCH_WAKE5_LOW_PERCENT] or less and not charging. */
internal fun watchWake5BatteryLow(context: Context): Boolean {
    if (context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return true
    val battery = context.getSystemService(BatteryManager::class.java) ?: return false
    if (battery.isCharging) return false
    val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    return level in 0..WATCH_WAKE5_LOW_PERCENT
}

internal const val WATCH_WAKE5_LOW_PERCENT = 15

/**
 * The watch's microphone for the keyword model: 16 kHz mono 16-bit through the voice-recognition source (the plain
 * microphone where a watch has none), read a tenth of a second at a time. Opened only for a listen, released when it
 * ends; nothing is kept.
 */
class WatchKeywordMic(private val context: Context) : Listen4AudioSource {
    @SuppressLint("MissingPermission") // Checked just before.
    override fun open(): Listen4AudioInput? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return null
        val rate = Listen4KeywordWakeEngine.SAMPLE_RATE
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return null
        val record = SOURCES.firstNotNullOfOrNull { source -> start(source, rate, maxOf(min, rate)) } ?: return null
        return object : Listen4AudioInput {
            override fun read(buffer: ShortArray): Int {
                val n = record.read(buffer, 0, buffer.size)
                return if (n < 0) -1 else n
            }

            override fun close() {
                runCatching { record.stop() }
                record.release()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun start(source: Int, rate: Int, size: Int): AudioRecord? {
        val record = try {
            AudioRecord(source, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
        } catch (_: Exception) {
            return null
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        try {
            record.startRecording()
        } catch (_: Exception) {
            record.release()
            return null
        }
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            runCatching { record.stop() }
            record.release()
            return null
        }
        return record
    }

    private companion object {
        val SOURCES = listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
    }
}
