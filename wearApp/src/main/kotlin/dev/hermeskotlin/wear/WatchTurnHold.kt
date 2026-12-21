package dev.hermeskotlin.wear

import android.content.Context
import androidx.core.content.edit
import dev.hermeskotlin.wearlink.WatchQuickPrompt
import dev.hermeskotlin.wearlink.WatchTalk5Settings
import dev.hermeskotlin.wearlink.WearJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/*
 * B3-1: the watch's voice chat rides out brief gaps in the phone link. With the phone's switch on (Settings › Voice ›
 * Voice chat › Hold what you say through short gaps, off until it has run on a watch), a turn said while the phone is
 * out of reach (no link, or Luna there reconnecting to its gateway) is held here, tried again every few seconds, and
 * sent once the phone answers: "Reconnecting, will send" with Cancel meanwhile, a buzz when it goes, and after a
 * minute without the phone it's dropped with a message and a buzz, so a request given up on never runs late. Its
 * recording stays in the app's cache (never in a backup) and is deleted once sent, cancelled or dropped. The phone takes
 * each ask id once (core WatchTalk5Phone.kt), so a held ask that went just before a gap isn't answered twice.
 * Murmur's WristCallLink.queue(during:, after:) and its 12 s re-check (getumbrel/murmur, MIT) behave alike.
 */

/** What one try to reach the phone with a held turn came to. */
sealed interface HoldAttempt {
    /** It went. */
    data object Sent : HoldAttempt

    /** The phone is out of reach (or reconnecting): tried again shortly. */
    data object OutOfReach : HoldAttempt

    /** It can't go at all ([message], or nothing to say when the person moved on): not tried again. */
    data class Refused(val message: String?) : HoldAttempt
}

/** How a held turn ended. */
enum class HoldEnd { Sent, Expired, Cancelled, Replaced, Refused }

/**
 * Held turns, one per chat ([hold]'s `chat`, keyed by ask id): each [hold] tries at once and every [retryMs] until it
 * goes or can't, or [limitMs] pass. Its `end` runs once, after its `release` (which lets go of the recording).
 */
class WatchTurnHold(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val context: CoroutineContext = EmptyCoroutineContext,
    private val limitMs: Long = LIMIT_MS,
    private val retryMs: Long = RETRY_MS,
) {
    private class Held(val askId: String, val chat: String, val end: (HoldEnd, String?) -> Unit, val release: () -> Unit) {
        val ended = AtomicBoolean(false)
        lateinit var job: Job
    }

    private val held = LinkedHashMap<String, Held>()
    private val _ids = MutableStateFlow<Set<String>>(emptySet())

    /** The ask ids held now, for the screen ("Reconnecting, will send" and Cancel). */
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    fun hold(askId: String, chat: String, attempt: suspend () -> HoldAttempt, end: (HoldEnd, String?) -> Unit, release: () -> Unit) {
        val entry = Held(askId, chat, end, release)
        entry.job = scope.launch(context, start = CoroutineStart.LAZY) {
            val deadline = now() + limitMs
            while (true) {
                val left = deadline - now()
                if (left <= 0) return@launch finish(entry, HoldEnd.Expired, null)
                // A try still under way when the minute is up doesn't go on past it.
                val result = withTimeoutOrNull(left) {
                    try {
                        attempt()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        HoldAttempt.OutOfReach
                    }
                } ?: return@launch finish(entry, HoldEnd.Expired, null)
                when (result) {
                    HoldAttempt.Sent -> return@launch finish(entry, HoldEnd.Sent, null)
                    is HoldAttempt.Refused -> return@launch finish(entry, HoldEnd.Refused, result.message)
                    HoldAttempt.OutOfReach -> delay(minOf(retryMs, (deadline - now()).coerceAtLeast(0)))
                }
            }
        }
        // One per chat: the turn said before it in this chat is dropped (quietly: a newer one replaced it).
        val before = synchronized(held) { held.put(chat, entry).also { publish() } }
        before?.let {
            it.job.cancel()
            finish(it, HoldEnd.Replaced, null)
        }
        entry.job.start()
    }

    /** Cancel on the watch: the held turn [askId] is dropped and isn't sent. False when it isn't held. */
    fun cancel(askId: String): Boolean {
        val entry = synchronized(held) { held.values.firstOrNull { it.askId == askId } } ?: return false
        entry.job.cancel()
        finish(entry, HoldEnd.Cancelled, null)
        return true
    }

    fun isHeld(askId: String): Boolean = askId in _ids.value

    private fun finish(entry: Held, how: HoldEnd, message: String?) {
        if (!entry.ended.compareAndSet(false, true)) return
        synchronized(held) {
            if (held[entry.chat] === entry) held.remove(entry.chat)
            publish()
        }
        runCatching(entry.release)
        entry.end(how, message)
    }

    private fun publish() {
        _ids.value = held.values.mapTo(LinkedHashSet()) { it.askId }
    }

    companion object {
        /** A turn not sent within a minute is dropped: the person has likely given up on it. */
        const val LIMIT_MS = 60_000L

        /** How often a held turn tries the phone again. */
        const val RETRY_MS = 3_000L

        /** A running turn heard nothing of for this long asks after itself (Murmur re-checks after 12 s). */
        const val CHECK_MS = 12_000L
    }
}

/** Whether a running turn should ask after itself: nothing new ([seq] unchanged) since the last look. */
internal fun watchTurnCheckDue(lastSeen: Int?, seq: Int): Boolean = lastSeen != null && lastSeen == seq

/** The phone's talk settings for the watch (round 5), kept between launches; all off until the phone says otherwise. */
class WatchTalk5Prefs private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("talk5_watch", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(
        WatchTalk5Settings(
            holdTurns = prefs.getBoolean(HOLD, false),
            prompts = prefs.getString(PROMPTS, null)?.let { WearJson.decode<List<WatchQuickPrompt>>(it.encodeToByteArray()) }.orEmpty(),
        ),
    )

    val settings: StateFlow<WatchTalk5Settings> = _settings.asStateFlow()

    /**
     * Only Luna's own tile knows it (B1-8): a quick prompt is sent from a launch of the app only with it, so another app
     * can't send one by starting Luna. Made once, kept between launches (a tile drawn before a restart still works).
     */
    val promptToken: String = prefs.getString(TOKEN, null) ?: java.util.UUID.randomUUID().toString().also { prefs.edit { putString(TOKEN, it) } }

    /** What the phone said; true when the quick prompts changed (the tile is drawn again). */
    @Synchronized
    fun fromPhone(settings: WatchTalk5Settings): Boolean {
        val before = _settings.value
        if (before == settings) return false
        _settings.value = settings
        prefs.edit {
            putBoolean(HOLD, settings.holdTurns)
            putString(PROMPTS, WearJson.encode(settings.prompts).decodeToString())
        }
        return before.prompts != settings.prompts
    }

    companion object {
        private const val HOLD = "hold_turns"
        private const val PROMPTS = "quick_prompts"
        private const val TOKEN = "prompt_token"

        @Volatile private var instance: WatchTalk5Prefs? = null

        fun of(context: Context): WatchTalk5Prefs =
            instance ?: synchronized(this) { instance ?: WatchTalk5Prefs(context.applicationContext).also { instance = it } }
    }
}
