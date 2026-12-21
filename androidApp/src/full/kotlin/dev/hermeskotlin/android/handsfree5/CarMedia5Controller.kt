package dev.hermeskotlin.android.handsfree5

import android.view.KeyEvent
import dev.hermeskotlin.android.car4.Car4Chat
import dev.hermeskotlin.android.car4.Car4Hermes
import dev.hermeskotlin.android.car4.Car4Turn
import dev.hermeskotlin.wearlink.ReplyPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/*
 * Luna as a media app in Android Auto (B1-1): what its player card says and what its buttons and the steering wheel do,
 * apart from Android's media classes so it can be tested with fakes. The talking, the chats and the spoken replies are
 * car4's (Car4Hermes); only the way in differs. Android Auto's "Unknown sources" developer setting lets a sideloaded
 * media app into a real car, which it never does for a Car App Library app (car4's screens): Google's "Test Android
 * apps for cars", Allow unknown sources.
 *
 * Source: PhilWheat/HermesAndroidAuto @233b9ee697de5306144a0868924f283d1b22b4d5 (MIT): car/HermesMediaService.kt (the
 * card's phases, the drive-start play set aside once, the wheel's double press counted once, search as a request).
 */

/** What the player card shows. */
enum class CarMedia5Phase { Idle, Listening, Working, Speaking }

/** The card: its phase, its two lines. */
data class CarMedia5Card(val phase: CarMedia5Phase, val title: String, val subtitle: String)

/** The card's words, from the app's strings (tests give their own). */
data class CarMedia5Words(
    val appName: String,
    val listening: String,
    val listeningHint: String,
    val working: String,
    val speaking: String,
    val idleHint: String,
    val playAgain: String,
    val notHeard: String,
)

/** The microphone the media surface listens with: the phone's speech recognizer (CarMedia5Dictation.kt). */
interface CarMedia5Mic {
    fun start()
    fun cancel()
    fun release()
}

/** The card for the moment: listening first, then a request under way, then its reply being read, else idle. */
internal fun carMedia5Card(
    turn: Car4Turn?,
    speaking: Boolean,
    listening: Boolean,
    partial: String,
    notice: String?,
    chat: Car4Chat?,
    words: CarMedia5Words,
): CarMedia5Card = when {
    listening -> CarMedia5Card(CarMedia5Phase.Listening, words.listening, partial.ifBlank { words.listeningHint })
    turn != null && !turn.finished ->
        CarMedia5Card(CarMedia5Phase.Working, words.working, turn.heard?.takeIf { it.isNotBlank() }?.let(::carMedia5Line) ?: turn.activity.orEmpty())
    turn != null && turn.phase == ReplyPhase.Done && speaking ->
        CarMedia5Card(CarMedia5Phase.Speaking, words.speaking, carMedia5Line(turn.text))
    else -> CarMedia5Card(
        CarMedia5Phase.Idle,
        words.appName,
        notice
            ?: turn?.takeIf { it.phase == ReplyPhase.Failed }?.error?.takeIf { it.isNotBlank() }
            ?: chat?.title?.takeIf { it.isNotBlank() }
            ?: words.idleHint,
    )
}

/** One line of a card or a list row: no line breaks, at most [max] characters. */
internal fun carMedia5Line(text: String, max: Int = 120): String {
    val flat = text.replace(Regex("\\s+"), " ").trim()
    return if (flat.length <= max) flat else flat.take(max - 1).trimEnd() + "…"
}

class CarMedia5Controller(
    private val hermes: Car4Hermes,
    private val words: CarMedia5Words,
    private val now: () -> Long,
) {
    private val startedAt = now()
    private var mic: CarMedia5Mic? = null
    private var autoplaySetAside = false
    private var lastKeyAt = Long.MIN_VALUE / 2

    private val listening = MutableStateFlow(false)
    private val partial = MutableStateFlow("")
    private val notice = MutableStateFlow<String?>(null)
    private val speaking = MutableStateFlow(false)

    /** Anything the card or the browse list shows changed. */
    val changes: Flow<Unit> = combine(
        listOf<Flow<Any?>>(hermes.turn, hermes.chats, hermes.thread, listening, partial, notice, speaking),
    ) { }

    fun attach(mic: CarMedia5Mic, scope: CoroutineScope) {
        this.mic = mic
        scope.launch { hermes.busy.collect { speaking.value = it } }
    }

    fun card(): CarMedia5Card =
        carMedia5Card(hermes.turn.value, speaking.value, listening.value, partial.value, notice.value, hermes.currentChat, words)

    /**
     * Play: talk. Android Auto (its "Start music automatically") or the car presses play by itself as a drive starts,
     * so the first play within [AUTOPLAY_GRACE_MS] of the service starting is set aside once and the card asks for
     * another press. Choosing Talk in the list ([fromList]) is never set aside.
     */
    fun play(fromList: Boolean = false) {
        if (listening.value) return stopListening()
        if (!fromList && !autoplaySetAside && now() - startedAt < AUTOPLAY_GRACE_MS) {
            autoplaySetAside = true
            notice.value = words.playAgain
            return
        }
        autoplaySetAside = true
        notice.value = null
        // Talking over a reply stops it first.
        if (card().phase != CarMedia5Phase.Idle) hermes.stop()
        partial.value = ""
        listening.value = true
        mic?.start()
    }

    /** Stop: listening ends with nothing sent; a request under way, or its voice, stops. */
    fun stop() {
        if (listening.value) stopListening() else hermes.stop()
    }

    private fun stopListening() {
        listening.value = false
        partial.value = ""
        mic?.cancel()
    }

    /**
     * A steering-wheel or headset button. Presses closer together than [KEY_GUARD_MS] count as one, so a double press
     * can't start and stop at once. True when the key was this surface's.
     */
    fun key(keyCode: Int, down: Boolean, repeat: Int): Boolean {
        if (keyCode !in HANDLED_KEYS) return false
        if (!down || repeat != 0) return true
        val at = now()
        if (at - lastKeyAt < KEY_GUARD_MS) return true
        lastKeyAt = at
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> play()
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> stop()
            else -> if (card().phase == CarMedia5Phase.Idle) play() else stop()
        }
        return true
    }

    /** Android Auto's voice search or the drive keyboard: the words are the request. */
    fun search(query: String?) {
        val words = query?.trim().orEmpty()
        if (words.isEmpty()) return
        notice.value = null
        hermes.ask(words)
    }

    fun heardSoFar(text: String) {
        if (listening.value) partial.value = text
    }

    /** What was said, written down: sent to the car's chat, its reply read aloud. */
    fun heard(text: String) {
        if (!listening.value) return
        listening.value = false
        partial.value = ""
        val said = text.trim()
        if (said.isEmpty()) {
            notice.value = words.notHeard
            return
        }
        notice.value = null
        hermes.ask(said)
    }

    fun micFailed(reason: String) {
        if (!listening.value) return
        listening.value = false
        partial.value = ""
        notice.value = reason
    }

    /** The next request starts a new chat. */
    fun newChat() {
        hermes.newChat()
        notice.value = null
    }

    /** A chat opened in the list: its latest messages are read, and what's asked next goes there. */
    fun openChat(key: String): Boolean {
        val chat = hermes.chats.value.chats.firstOrNull { it.key == key } ?: return false
        if (hermes.thread.value?.chat?.key != key) hermes.open(chat)
        return true
    }

    fun release() {
        mic?.release()
        mic = null
    }

    companion object {
        /** Android Auto's automatic play at the start of a drive comes within this of connecting. */
        const val AUTOPLAY_GRACE_MS = 5_000L

        /** Steering-wheel presses closer together than this count as one. */
        const val KEY_GUARD_MS = 1_500L

        val HANDLED_KEYS = setOf(
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_HEADSETHOOK,
        )
    }
}
