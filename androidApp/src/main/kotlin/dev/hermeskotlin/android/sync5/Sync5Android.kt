package dev.hermeskotlin.android.sync5

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import dev.hermeskotlin.android.notify.AppVisibility
import dev.hermeskotlin.android.notify.BotNotifier
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.android.push4.Push4Push
import dev.hermeskotlin.core.approvals3.Approvals3Requests
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.SessionWatcher
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.push.PushApi
import dev.hermeskotlin.core.push.PushMessage
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.sync5.Sync5ClearRules
import dev.hermeskotlin.core.sync5.Sync5ClearSignal
import dev.hermeskotlin.core.sync5.Sync5Notice
import dev.hermeskotlin.core.sync5.Sync5ReadReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.Koin

/**
 * sync5 (B2-1): this phone's notifications for a chat read, or an approval or question answered, on another device go
 * too, while Settings › Notifications › "Clear notifications read on another device" is on (off by default):
 * - a reconcile pass on reconnect and after each push, against the gateway's shared read watermark (`last_read_at`,
 *   stock Hermes) and the requests still waiting in the chats this phone follows;
 * - at once, from herald-push's clear message (ids only), while the app sleeps;
 * - and the chats read here are told to herald-push, for the other devices ([Sync5ReadReporter]).
 * In sight, Luna takes every notification down already (ChatNotifier's cancelAttention). The watch shows the phone's
 * notifications through Android's bridge, so they leave the watch with the phone's.
 */
class Sync5NotificationClear(
    private val context: Context,
    private val settings: SettingsStore,
    private val connection: GatewayConnection,
    private val visibility: AppVisibility,
    private val notifications: ChatNotifications,
    private val bots: BotNotifier,
    private val sessions: SessionsApi,
    private val requests: Approvals3Requests?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private var pending: Job? = null

    private val on: Boolean get() = settings.settings.value?.sync5?.clearReadElsewhere == true

    fun start() {
        scope.launch {
            var wasConnected = false
            connection.state.collect { state ->
                val now = state is ConnectionState.Connected
                if (now && !wasConnected) schedule(RECONNECT_DELAY_MS)
                wasConnected = now
            }
        }
    }

    /** A push came in ([dev.hermeskotlin.android.push.PushListener]): true when it was a clear, which is handled here. */
    fun onPush(message: PushMessage): Boolean {
        if (message.type != PushMessage.CLEAR) {
            if (on) schedule(PUSH_DELAY_MS)
            return false
        }
        if (!on) return true
        val signal = Sync5ClearSignal.parse(message) ?: return true
        scope.launch { cancel(shown().filter { Sync5ClearRules.matches(signal, it.notice) }) }
        return true
    }

    private fun schedule(delayMs: Long) {
        pending?.cancel()
        pending = scope.launch {
            delay(delayMs)
            try {
                reconcile()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "reconcile failed: ${e::class.simpleName}")
            }
        }
    }

    /** One pass: takes down what the gateway says was read or answered elsewhere. Nothing while in sight or offline. */
    suspend fun reconcile() {
        if (!on || visibility.visible.value) return
        val connected = connection.state.value as? ConnectionState.Connected ?: return
        val shown = shown()
        if (shown.isEmpty()) return
        val profiles = shown.mapNotNull { (it.notice as? Sync5Notice.Reply)?.let { reply -> reply.profile ?: NO_PROFILE } }
            .distinct().take(MAX_PROFILES)
        val lists = HashMap<String?, List<SessionSummary>>()
        for (profile in profiles) {
            val p = profile.takeUnless { it == NO_PROFILE }
            val page = withContext(Dispatchers.IO) { sessions.list(connected.gateway, limit = LIST_LIMIT, profile = p) }
            if (page is ApiResult.Success) lists[p] = page.value.sessions
        }
        // A reconnect may have happened to another gateway meanwhile: its lists say nothing about these.
        if ((connection.state.value as? ConnectionState.Connected)?.gateway != connected.gateway) return
        val read = Sync5ClearRules.repliesRead(shown.map { it.notice }, lists).toSet()
        val tracked = HashSet<String>()
        ChatHostHolder.host?.session?.value?.state?.value?.takeIf { it.historyLoaded }?.storedSessionId?.let(tracked::add)
        ChatHostHolder.watcher?.chats?.value?.values?.forEach { tracked.add(it.storedId) }
        val waiting = requests?.waiting()?.mapTo(HashSet()) { it.request.id }.orEmpty()
        val gone = Sync5ClearRules.requestsGone(shown.map { it.notice }, tracked, waiting).toSet()
        cancel(shown.filter { it.notice in read || it.notice in gone })
    }

    private data class Shown(val tag: String?, val id: Int, val notice: Sync5Notice)

    /** The notifications the clear rules know about, as Android holds them now. A bubble open over the app stays. */
    private fun shown(): List<Shown> {
        val active = runCatching { manager?.activeNotifications?.toList() }.getOrNull().orEmpty()
        return active.mapNotNull { sbn ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sbn.notification.bubbleMetadata != null) return@mapNotNull null
            noticeOf(sbn)?.let { Shown(sbn.tag, sbn.id, it) }
        }
    }

    private fun noticeOf(sbn: StatusBarNotification): Sync5Notice? {
        val tag = sbn.tag ?: return null
        val extras = sbn.notification.extras
        return when (sbn.id) {
            ChatNotifications.REPLY_ID -> Sync5Notice.Reply(tag, Sync5Notices.profile(extras), sbn.postTime)
            ChatNotifications.BOT_ID -> {
                // A bot's message: its name is the tag, and its permanent chat lives in its own profile.
                val chat = bots.knownBot(tag)?.canonicalSession?.id ?: return null
                Sync5Notice.Reply(chat, tag, sbn.postTime)
            }
            ChatNotifications.REQUEST_ID -> Sync5Notice.Request(tag, Sync5Notices.session(extras), Sync5Notices.profile(extras))
            ChatNotifications.ROOM_ID -> Sync5Notice.Room(tag)
            Push4Push.APPROVAL_ID -> tag.removePrefix(PUSH_APPROVAL_PREFIX).takeIf { tag.startsWith(PUSH_APPROVAL_PREFIX) }
                ?.let { Sync5Notice.Request(it, null, null) }
            else -> null
        }
    }

    private fun cancel(which: List<Shown>) {
        for (item in which) {
            val tag = item.tag ?: continue
            when (item.id) {
                ChatNotifications.REPLY_ID -> notifications.cancelReply(tag)
                ChatNotifications.BOT_ID -> notifications.cancelBot(tag)
                ChatNotifications.REQUEST_ID -> notifications.cancelRequest(tag)
                else -> NotificationManagerCompat.from(context).cancel(tag, item.id)
            }
        }
    }

    /** The open chat and the followed ones, for which requests still wait (set by [startSync5]). */
    internal object ChatHostHolder {
        var host: ChatHost? = null
        var watcher: SessionWatcher? = null
    }

    companion object {
        private const val TAG = "Sync5Clear"
        private const val NO_PROFILE = "\u0000"
        private const val PUSH_APPROVAL_PREFIX = "push4-approval:"
        private const val RECONNECT_DELAY_MS = 2_000L
        private const val PUSH_DELAY_MS = 3_000L
        private const val LIST_LIMIT = 60
        private const val MAX_PROFILES = 4
    }
}

/** What sync5 adds to a chat's notification, so a later pass knows its chat and profile (ChatNotifications.base). */
object Sync5Notices {
    private const val SESSION = "luna.sync5.session"
    private const val PROFILE = "luna.sync5.profile"

    fun extras(storedSessionId: String?, profile: String?): Bundle = Bundle().apply {
        storedSessionId?.let { putString(SESSION, it) }
        profile?.let { putString(PROFILE, it) }
    }

    fun session(extras: Bundle?): String? = extras?.getString(SESSION)
    fun profile(extras: Bundle?): String? = extras?.getString(PROFILE)
}

/** The phone's sync5 pieces: the hooks in PushListener and the app's start. */
object Sync5Android {
    @Volatile
    private var clear: Sync5NotificationClear? = null

    /** PushListener's hook: true when [message] was a clear (handled, nothing more to show). */
    fun onPush(message: PushMessage): Boolean = clear?.onPush(message) ?: (message.type == PushMessage.CLEAR)

    internal fun install(instance: Sync5NotificationClear) {
        clear = instance
    }
}

/** Starts sync5 on the phone (HermesApplication). */
fun startSync5(context: Context, koin: Koin) {
    Sync5NotificationClear.ChatHostHolder.host = koin.getOrNull<ChatHost>()
    Sync5NotificationClear.ChatHostHolder.watcher = koin.getOrNull<SessionWatcher>()
    val clear = Sync5NotificationClear(
        context, koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.getOrNull<Approvals3Requests>(),
    )
    clear.start()
    Sync5Android.install(clear)
    Sync5ReadReporter(koin.get(), koin.get<PushApi>(), koin.get()).start(CoroutineScope(SupervisorJob() + Dispatchers.Default))
}
