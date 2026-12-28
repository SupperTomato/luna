package dev.hermeskotlin.android.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.app.RemoteInput
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.push5.Push5OfflineReplies
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.chat.ApprovalChoice
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.InputAnswers
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.chat.SessionWatcher
import dev.hermeskotlin.core.chat.TurnOutcome
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.inbox.InboxStore
import dev.hermeskotlin.core.inbox.markNoticeRead
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.wear.WatchRelay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keep Android's broadcast alive for a quick action, never for a slow connection or a blocked write.
 * The app job owns the result (including late failure); the deadline only releases the PendingResult.
 */
internal fun BroadcastReceiver.runNotificationAction(scope: CoroutineScope, action: suspend () -> Unit) {
    val pending = goAsync()
    val handler = Handler(Looper.getMainLooper())
    val finished = AtomicBoolean()
    val release = Runnable { if (finished.compareAndSet(false, true)) pending.finish() }
    handler.postDelayed(release, 8_000L)
    scope.launch { action() }.invokeOnCompletion {
        handler.removeCallbacks(release)
        release.run()
    }
}

/** The buttons and inline replies of [ChatNotifications], applied to the chat [ChatHost] has open or to one [SessionWatcher] follows. */
class NotificationActionReceiver : BroadcastReceiver(), KoinComponent {

    private val host: ChatHost by inject()
    private val gateways: dev.hermeskotlin.core.gateway.GatewayRepository by inject()
    private val notifications: ChatNotifications by inject()
    private val scope: CoroutineScope by inject()
    private val bots: BotsApi by inject()
    private val auth: AuthApi by inject()
    private val connection: GatewayConnection by inject()
    private val push: PushSetup by inject()
    private val watcher: SessionWatcher by inject()
    private val relay: WatchRelay by inject()
    private val answers: RequestAnswers by inject()
    private val inbox: InboxStore by inject()
    private val settings: SettingsStore by inject()

    override fun onReceive(context: Context, intent: Intent) {
        runNotificationAction(scope) { handle(intent) }
    }

    private suspend fun handle(intent: Intent) {
        if (intent.hasExtra(ChatNotifications.EXTRA_CONVERSATION_SCOPE) || intent.action == ACTION_REPLY || intent.action == ACTION_BOT_REPLY) {
            gateways.all() // Also on a cold start, before any UI has read the saved connection.
            if (!notifications.owns(intent)) return
        }
        val session = host.session.value
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_TEXT)?.toString()?.trim()
        // A reply typed into a notification: the voice falls quiet rather than talking over it (TypedInputs).
        if (!text.isNullOrEmpty()) withContext(Dispatchers.Main) { dev.hermeskotlin.ui.voice.TypedInputs.sent(null) }
        if (intent.action in dev.hermeskotlin.android.approvals3.Approvals3Actions.ACTIONS) {
            // Deny with a note, Snooze, a call's Decline with a note, Call back (approvals3/Approvals3Actions.kt).
            getKoin().get<dev.hermeskotlin.android.approvals3.Approvals3Actions>().handle(intent, text)
            return
        }
        when (intent.action) {
            ACTION_DISCONNECT -> {
                // Notifications anywhere is what keeps the quiet notification up between turns.
                withTimeoutOrNull(RECEIVER_BUDGET_MS) { push.disable() }
            }
            ACTION_APPROVE -> {
                val choice = ApprovalChoice.fromWire(intent.getStringExtra(EXTRA_CHOICE).orEmpty()) ?: return
                val id = intent.getStringExtra(EXTRA_REQUEST_ID) ?: return
                if (answers.approve(id, intent.getStringExtra(EXTRA_APPROVAL_ACTION), choice) == RequestAnswers.Outcome.NotConnected) {
                    notifications.postFailure(id, ChatNotifications.REQUEST_ID, R.string.notification_answer_not_connected)
                }
            }
            ACTION_CLARIFY -> {
                if (text.isNullOrEmpty()) return
                answer(intent.getStringExtra(EXTRA_REQUEST_ID) ?: return) { request ->
                    (request as? InputRequest.Clarify)?.let { InputAnswers.clarify(it, listOf(listOf(text))) }
                }
            }
            ACTION_DECLINE_CALL -> intent.getStringExtra(EXTRA_REQUEST_ID)?.let(notifications::decline)
            ACTION_INBOX_READ -> {
                // The run this notification showed, of the gateway that sent it: not whichever the app is on now.
                val key = intent.getStringExtra(ChatNotifications.EXTRA_OPEN_INBOX) ?: return
                val gateway = intent.getStringExtra(ChatNotifications.EXTRA_INBOX_GATEWAY) ?: return
                if (inbox.markNoticeRead(gateway, key)) notifications.runsRead(gateway, listOf(key))
            }
            ACTION_LIVE_UPDATE_CLEARED -> notifications.dismissLiveUpdate(intent.getIntExtra(EXTRA_LIVE_UPDATE, -1))
            // Round 3's actions: Stop and Steer, a queued prompt's Send now and Cancel, a Kanban card's Reply.
            in Notify3Actions.ACTIONS -> getKoin().get<Notify3Actions>().handle(intent, text)
            ACTION_BOT_CLEARED -> intent.getStringExtra(EXTRA_BOT)?.let(notifications::forgetBot)
            ACTION_ROOM_CLEARED -> intent.getStringExtra(ChatNotifications.EXTRA_OPEN_ROOM)?.let(notifications::forgetRoom)
            ACTION_BOT_REPLY -> {
                val bot = intent.getStringExtra(EXTRA_BOT) ?: return
                val storedId = intent.getStringExtra(EXTRA_SESSION_ID) ?: return
                if (text.isNullOrEmpty()) return
                val owner = gateways.current() ?: return
                suspend fun current() = auth.hasStoredSession(owner.gatewayUrl) &&
                    gateways.list.value.currentUrl == owner.url && notifications.owns(intent)
                if (!current()) return
                notifications.cancelBot(bot)
                // The selected account can change while we wait, even with the old socket still up.
                if (Push5OfflineReplies.replied(bot, storedId, text, ::current)) return
                val sent = try {
                    awaitConnection()
                    if (!current()) return
                    if (!connection.isConnectedTo(owner.url)) false else {
                        bots.sendToBot(bot, storedId, text)
                        true
                    }
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    false
                }
                if (!sent && current()) notifications.postFailure(bot, ChatNotifications.BOT_ID, R.string.notification_bot_send_failed)
            }
            ACTION_REPLY -> {
                val storedId = intent.getStringExtra(EXTRA_SESSION_ID) ?: return
                if (text.isNullOrEmpty()) return
                // Sent from this phone: its reply isn't one to a computer's prompt (Notify3DesktopAway.kt).
                withContext(Dispatchers.Main) { dev.hermeskotlin.core.notify3.Notify3LocalTurns.sent(storedId, System.currentTimeMillis()) }
                // Clears the inline reply's spinner; a failure posts in its place.
                notifications.cancelReply(storedId)
                // The open chat's, else the watch's chat's.
                val profile = intent.getStringExtra(ChatNotifications.EXTRA_OPEN_PROFILE)
                val chat = listOfNotNull(session, relay.session.value).firstOrNull {
                    it.state.value.storedSessionId == storedId && it.profile == profile && notifications.owns(intent, it.gateway.value)
                }
                if (chat == null) {
                    // A chat followed without being open takes the reply straight to its live session.
                    if (watcher.chats.value[storedId]?.let { it.profile == profile } != true) {
                        notifications.postFailure(storedId, ChatNotifications.REPLY_ID, R.string.notification_chat_closed)
                        return
                    }
                    awaitConnection()
                    val sent = notifications.owns(intent) && watcher.chats.value[storedId]?.let { it.profile == profile } == true &&
                        watcher.reply(storedId, text)
                    if (!sent && notifications.owns(intent)) {
                        notifications.postFailure(storedId, ChatNotifications.REPLY_ID, R.string.notification_reply_send_failed)
                    }
                    return
                }
                // The watch's chat, with no watch asking: the relay tells no one how this turn ends, so it's told here.
                val watchChat = chat !== session
                if (watchChat) relay.phoneTurnStarts(storedId)
                awaitConnection()
                val sent = notifications.owns(intent) && chat.send(text)
                if (watchChat) scope.launch { tellWatchChat(chat, storedId, sent) }
                if (!sent && notifications.owns(intent)) {
                    val error = chat.state.value.error
                    if (error != null) {
                        notifications.postFailure(storedId, ChatNotifications.REPLY_ID, error)
                    } else {
                        notifications.postFailure(storedId, ChatNotifications.REPLY_ID, R.string.notification_reply_open_app)
                    }
                }
            }
        }
    }

    /**
     * The turn a notification's reply started in the watch's chat: Luna stays connected until it ends, and its
     * reply comes as a notification, as the one that was answered did.
     */
    private suspend fun tellWatchChat(chat: ChatSession, storedId: String, sent: Boolean) {
        val reply = relay.phoneTurnEnds(chat, sent) ?: return
        if (reply.outcome == TurnOutcome.Interrupted || settings.settings.value?.notifyReplies == false) return
        val failed = reply.outcome == TurnOutcome.Error
        val text = if (failed) reply.error ?: reply.text else reply.text
        // Notifications are posted from the main thread, as the notifiers do.
        withContext(Dispatchers.Main) { notifications.postReply(storedId, chat.state.value.title, text, failed, profile = chat.profile) }
    }

    private suspend fun answer(requestId: String, result: (InputRequest) -> kotlinx.serialization.json.JsonObject?) {
        if (answers.answer(requestId, result) == RequestAnswers.Outcome.NotConnected) {
            notifications.postFailure(requestId, ChatNotifications.REQUEST_ID, R.string.notification_answer_not_connected)
        }
    }

    private suspend fun awaitConnection() = answers.awaitConnection()

    companion object {
        const val ACTION_APPROVE = "dev.hermeskotlin.action.APPROVE"
        const val ACTION_CLARIFY = "dev.hermeskotlin.action.CLARIFY"
        const val ACTION_REPLY = "dev.hermeskotlin.action.REPLY"
        const val ACTION_DISCONNECT = "dev.hermeskotlin.action.DISCONNECT"
        const val ACTION_BOT_REPLY = "dev.hermeskotlin.action.BOT_REPLY"
        const val ACTION_LIVE_UPDATE_CLEARED = "dev.hermeskotlin.action.LIVE_UPDATE_CLEARED"
        const val EXTRA_LIVE_UPDATE = "live_update"
        const val ACTION_BOT_CLEARED = "dev.hermeskotlin.action.BOT_CLEARED"
        const val ACTION_ROOM_CLEARED = "dev.hermeskotlin.action.ROOM_CLEARED"
        const val ACTION_DECLINE_CALL = "dev.hermeskotlin.action.DECLINE_CALL"
        const val ACTION_INBOX_READ = "dev.hermeskotlin.action.INBOX_READ"
        const val EXTRA_BOT = "bot"

        const val EXTRA_REQUEST_ID = "request_id"
        const val EXTRA_CHOICE = "choice"
        const val EXTRA_APPROVAL_ACTION = "approval_action"
        const val EXTRA_SESSION_ID = "session_id"
        const val KEY_TEXT = "text"

        private const val RECEIVER_BUDGET_MS = 4_000L
    }
}
