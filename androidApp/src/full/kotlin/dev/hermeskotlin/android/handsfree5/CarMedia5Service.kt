package dev.hermeskotlin.android.handsfree5

import android.content.Intent
import android.media.MediaDescription
import android.media.MediaMetadata
import android.media.browse.MediaBrowser.MediaItem
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.service.media.MediaBrowserService
import android.view.KeyEvent
import androidx.core.content.IntentCompat
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.car4.Car4Hermes
import dev.hermeskotlin.android.car4.Car4Presence
import dev.hermeskotlin.android.car4.Car4Text
import dev.hermeskotlin.android.car4.car4Backend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * Luna in Android Auto's media section (B1-1), beside car4's Car App Library screens: Android Auto lets a sideloaded
 * media app into a real car with its "Unknown sources" developer setting, which never covers Car App Library apps. The
 * list has Talk to Hermes, New chat and the latest chats (each opens to its last messages); the player card says
 * Listening, Working or the reply being read; play and the steering wheel's button talk, stop ends listening or a
 * reply; Android Auto's voice search and drive keyboard send their words as a request. The talking, chats and spoken
 * replies are car4's ([Car4Hermes]).
 *
 * Only Android Auto may browse it (its package), and nothing listens until Talk, play or the wheel's button is pressed;
 * a play Android Auto makes by itself as a drive starts is set aside ([CarMedia5Controller.play]).
 *
 * After PhilWheat/HermesAndroidAuto @233b9ee697de5306144a0868924f283d1b22b4d5 (MIT), car/HermesMediaService.kt.
 */
class CarMedia5Service : MediaBrowserService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null
    private var hermes: Car4Hermes? = null
    private var made: CarMedia5Controller? = null

    override fun onCreate() {
        super.onCreate()
        val backend = GlobalContext.getOrNull()?.let { koin -> runCatching { car4Backend(koin) }.getOrNull() }
        // Active only while the phone projects to a car (or the desktop head unit): it never takes the phone's own
        // headset buttons or shows among its media controls.
        val media = MediaSession(this, "LunaCar").apply { setCallback(callback) }
        session = media
        sessionToken = media.sessionToken
        scope.launch { Car4Presence.projecting.collect { media.isActive = it } }
        if (backend == null) {
            // Luna couldn't start its car side (signed out, say): the card says to start on the phone.
            showUnavailable(media)
            return
        }
        // While it's in use, the gateway socket stays awake, as for car4's screens (Car4Presence.orBusy).
        Car4Presence.screenOpened()
        hermes = backend
        val made = CarMedia5Controller(backend, words(), SystemClock::elapsedRealtime)
        made.attach(
            CarMedia5Dictation(this, onPartial = made::heardSoFar, onFinal = made::heard, onError = made::micFailed),
            scope,
        )
        this.made = made
        scope.launch { made.changes.collect { refresh() } }
    }

    override fun onDestroy() {
        if (hermes != null) Car4Presence.screenClosed()
        made?.release()
        scope.cancel()
        session?.release()
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot? {
        if (!carMedia5MayBrowse(clientPackageName, rootHints)) return null
        hermes?.refreshChats()
        val flags = rootHints?.getInt(KEY_ROOT_CHILDREN_SUPPORTED_FLAGS, 0) ?: 0
        return BrowserRoot(if ((flags and MediaItem.FLAG_PLAYABLE) != 0) ROOT_FLAT else ROOT, null)
    }

    override fun onLoadChildren(parentId: String, result: Result<List<MediaItem>>) {
        val backend = hermes
        result.sendResult(
            when {
                backend == null -> emptyList()
                parentId == ROOT -> listOf(item(FOLDER, getString(R.string.app_name), null, MediaItem.FLAG_BROWSABLE))
                parentId == ROOT_FLAT || parentId == FOLDER -> listOf(
                    item(TALK, getString(R.string.carmedia5_talk), getString(R.string.carmedia5_talk_detail), MediaItem.FLAG_PLAYABLE),
                    item(NEW, getString(R.string.carmedia5_new), getString(R.string.carmedia5_new_detail), MediaItem.FLAG_PLAYABLE),
                ) + backend.chats.value.chats.take(MAX_CHATS).map { chat ->
                    item(CHAT + chat.key, Car4Text.title(chat.title, getString(R.string.carmedia5_untitled)), null, MediaItem.FLAG_BROWSABLE)
                }
                parentId.startsWith(CHAT) -> {
                    val key = parentId.removePrefix(CHAT)
                    made?.openChat(key)
                    val thread = backend.thread.value?.takeIf { it.chat.key == key }
                    thread?.lines.orEmpty().mapIndexed { index, line ->
                        item(
                            "$parentId#$index",
                            carMedia5Line(line.text, TITLE_MAX),
                            getString(if (line.fromUser) R.string.carmedia5_you else R.string.carmedia5_hermes),
                            0,
                        )
                    }
                }
                else -> emptyList()
            },
        )
    }

    private fun item(id: String, title: String, subtitle: String?, flags: Int) = MediaItem(
        MediaDescription.Builder().setMediaId(id).setTitle(title).apply { subtitle?.let(::setSubtitle) }.build(),
        flags,
    )

    /** Commands count only while Android Auto runs: another app's media controller can't start the microphone. */
    private val controller: CarMedia5Controller?
        get() = made?.takeIf { Car4Presence.projecting.value }

    private val callback = object : MediaSession.Callback() {
        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
            when (mediaId) {
                TALK -> controller?.play(fromList = true)
                NEW -> controller?.newChat()
            }
        }

        override fun onPlayFromSearch(query: String?, extras: Bundle?) {
            controller?.search(query)
        }

        override fun onPlay() {
            controller?.play()
        }

        override fun onPause() {
            controller?.stop()
        }

        override fun onStop() {
            controller?.stop()
        }

        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            val event = IntentCompat.getParcelableExtra(mediaButtonIntent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                ?: return super.onMediaButtonEvent(mediaButtonIntent)
            val taken = controller?.key(event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount) ?: false
            return taken || super.onMediaButtonEvent(mediaButtonIntent)
        }
    }

    /** The card and the open lists follow the controller. */
    private fun refresh() {
        val media = session ?: return
        val card = (made ?: return).card()
        media.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, TALK)
                .putString(MediaMetadata.METADATA_KEY_TITLE, card.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, card.subtitle)
                .build(),
        )
        media.setPlaybackState(carMedia5Playback(card.phase))
        notifyChildrenChanged(ROOT_FLAT)
        notifyChildrenChanged(FOLDER)
        hermes?.thread?.value?.chat?.key?.let { notifyChildrenChanged(CHAT + it) }
    }

    private fun showUnavailable(media: MediaSession) {
        media.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, getString(R.string.app_name))
                .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.carmedia5_start_on_phone))
                .build(),
        )
        media.setPlaybackState(
            PlaybackState.Builder().setState(PlaybackState.STATE_ERROR, 0, 0f)
                .setErrorMessage(getString(R.string.carmedia5_start_on_phone)).build(),
        )
    }

    private fun words() = CarMedia5Words(
        appName = getString(R.string.app_name),
        listening = getString(R.string.carmedia5_listening),
        listeningHint = getString(R.string.carmedia5_listening_hint),
        working = getString(R.string.carmedia5_working),
        speaking = getString(R.string.carmedia5_hermes),
        idleHint = getString(R.string.carmedia5_idle_hint),
        playAgain = getString(R.string.carmedia5_play_again),
        notHeard = getString(R.string.carmedia5_not_heard),
    )

    internal companion object {
        const val ROOT = "luna5:root"
        const val ROOT_FLAT = "luna5:root-flat"
        const val FOLDER = "luna5:luna"
        const val TALK = "luna5:talk"
        const val NEW = "luna5:new"
        const val CHAT = "luna5:chat:"
        const val MAX_CHATS = 5
        const val TITLE_MAX = 160

        /** Android Auto: on a car or the desktop head unit. */
        const val ANDROID_AUTO = "com.google.android.projection.gearhead"

        /** androidx.media's MediaConstants key, as a literal: this service is the framework one. */
        const val KEY_ROOT_CHILDREN_SUPPORTED_FLAGS = "androidx.media.MediaBrowserCompat.Extras.KEY_ROOT_CHILDREN_SUPPORTED_FLAGS"
    }
}

/**
 * Only Android Auto may browse, and not for media resumption (the system's "recent" connection, which then presses
 * play by itself: it would start listening with nobody asking).
 */
internal fun carMedia5MayBrowse(client: String, hints: Bundle?): Boolean =
    client == CarMedia5Service.ANDROID_AUTO && hints?.getBoolean(MediaBrowserService.BrowserRoot.EXTRA_RECENT) != true

/** The card's buttons: play talks while idle; otherwise stop ends listening, a request or its voice. */
internal fun carMedia5Playback(phase: CarMedia5Phase): PlaybackState {
    var actions = PlaybackState.ACTION_PLAY_FROM_MEDIA_ID or PlaybackState.ACTION_PLAY_FROM_SEARCH
    actions = actions or if (phase == CarMedia5Phase.Idle) PlaybackState.ACTION_PLAY else PlaybackState.ACTION_STOP
    val state = when (phase) {
        CarMedia5Phase.Idle -> PlaybackState.STATE_PAUSED
        CarMedia5Phase.Listening, CarMedia5Phase.Speaking -> PlaybackState.STATE_PLAYING
        CarMedia5Phase.Working -> PlaybackState.STATE_CONNECTING
    }
    val speed = if (phase == CarMedia5Phase.Idle) 0f else 1f
    return PlaybackState.Builder().setActions(actions).setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, speed).build()
}
