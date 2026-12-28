package dev.hermeskotlin.android.push5

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.android.notify.Notify3Gate
import dev.hermeskotlin.android.push.PushStore
import dev.hermeskotlin.android.push4.Push4ConnectorReceiver
import dev.hermeskotlin.android.push4.pushTarget
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.notify3.Notify3Kind
import dev.hermeskotlin.core.push.PushCrypto
import dev.hermeskotlin.core.push.PushMessage
import dev.hermeskotlin.core.push5.Push5PendingReply
import dev.hermeskotlin.core.push5.Push5Reply
import dev.hermeskotlin.core.push5.Push5ReplyBook
import dev.hermeskotlin.core.push5.Push5ReplyFailure
import dev.hermeskotlin.core.push5.Push5ReplyPersistence
import dev.hermeskotlin.core.push5.Push5ReplySeal
import dev.hermeskotlin.core.push5.Push5Route
import dev.hermeskotlin.core.push5.push5Route
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.dsl.module
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * push5 ([178]): Reply on a bot's chat notification while the gateway is out of reach. With the switch on (Settings ›
 * Notifications › Push and approvals, off by default) and no connection within a few seconds, the typed words go to
 * herald-push sealed `p2g` for this phone's reply topic and signed ([Push5ReplySeal]); the gateway queues them in that
 * bot's chat and says so with a `reply_status` push ([Push5Status]). The button already asked for an unlock
 * (`setAuthenticationRequired`). When the gateway is reachable, the reply takes the usual way.
 */
object Push5OfflineReplies {
    /** How long the reply waits for the connection before it goes through push: within the receiver's few seconds. */
    private const val REACH_WAIT_MS = 3_000L
    private const val TAG = "Push5"

    /**
     * Sends [text] to [bot]'s chat [session] through push when it should go that way; false leaves it to the usual
     * path (the switch is off, the connection is up, or this phone has no pinned gateway).
     */
    suspend fun replied(bot: String, session: String, text: String, current: suspend () -> Boolean = { true }): Boolean = try {
        reply(bot, session, text, current)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Never in the way of the usual path: anything odd here leaves the reply to it.
        Log.w(TAG, "push5 skipped: ${e::class.simpleName}")
        false
    }

    private suspend fun reply(bot: String, session: String, text: String, current: suspend () -> Boolean): Boolean {
        val koin = GlobalContext.getOrNull() ?: return false
        val prefs = koin.getOrNull<SettingsStore>()?.settings?.value ?: return false
        if (!prefs.push4.offlineReplies || !prefs.pushAnywhere) return false
        val connection = koin.getOrNull<GatewayConnection>() ?: return false
        val store = koin.getOrNull<PushStore>() ?: return false
        val book = koin.getOrNull<Push5ReplyBook>() ?: return false
        val context = koin.getOrNull<Context>() ?: return false
        val gateways = koin.getOrNull<GatewayRepository>() ?: return false
        val gateway = gateways.current()?.gatewayUrl?.value ?: return false
        val registration = store.registrationScope(gateway)
        val pinned = registration != null
        when (push5Route(reachable(connection, gateway), offlineReplies = true, pinned = pinned)) {
            Push5Route.Direct, Push5Route.Unavailable -> return false
            Push5Route.Sealed -> Unit
        }
        suspend fun stillOwned() = current() && gateways.list.value.currentUrl == gateway && store.registrationScope(gateway) == registration
        fun enabled() = koin.get<SettingsStore>().settings.value?.let { it.pushAnywhere && it.push4.offlineReplies } == true
        // A new account must see nothing. A revoked route, on the other hand, still owes this user a result.
        if (!stillOwned()) return true
        if (!enabled()) return false
        val id = UUID.randomUUID().toString()
        val words = Push5Reply.clean(text)
        if (words == null) {
            Push5Notices.failed(context, gateway, session, bot, Push5ReplyFailure.TooLong)
            return true
        }
        book.sending(id, gateway, bot, session, words)
        Push5Notices.sending(context, gateway, session, bot)
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val device = store.device()
                val keys = store.pinned(gateway) ?: error("not pinned")
                val body = Push5ReplySeal.seal(bot, session, words, device.replyTopic, PushCrypto.decodePublic(keys.encPub), device.sig.private, id = id)
                if (!stillOwned() || !enabled()) return@withContext false
                withTimeoutOrNull(10_000L) {
                    runInterruptible { post("${device.server.trimEnd('/')}/${device.replyTopic}", body) }
                } == true
            }.onFailure { Log.w(TAG, "reply through push failed: ${it::class.simpleName}") }.getOrDefault(false)
        }
        book.posted(id, ok)
        if (!stillOwned()) return true
        if (ok) Push5Notices.sent(context, gateway, session, bot) else Push5Notices.failed(context, gateway, session, bot, Push5ReplyFailure.Post)
        return true
    }

    /** Whether the connection to [gateway] is up, or comes up within [REACH_WAIT_MS] of asking it to try again. */
    private suspend fun reachable(connection: GatewayConnection, gateway: String): Boolean {
        fun up(state: ConnectionState) = state is ConnectionState.Connected && state.gateway.value == gateway
        if (up(connection.state.value)) return true
        runCatching { connection.retry() }
        return withTimeoutOrNull(REACH_WAIT_MS) { connection.state.first(::up) } != null
    }

    private fun post(url: String, body: String): Boolean {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 3_000
            connection.readTimeout = 3_000
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "text/plain")
            connection.outputStream.use { it.write(body.encodeToByteArray()) }
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * The gateway's word on replies sent from notifications, read off the push channel by PushListener: a `reply_status`
 * moves the reply on (and is used up here), and a bot's answer in a chat means its waiting replies got there.
 */
object Push5Status {
    /** True when [message] was push5's own and nothing else should handle it. */
    fun heard(message: PushMessage, gateway: String?): Boolean {
        val koin = GlobalContext.getOrNull() ?: return false
        val book = koin.getOrNull<Push5ReplyBook>() ?: return false
        if (message.type == PushMessage.BOT_MESSAGE) {
            val session = message.session
            if (gateway != null && !message.bot.isNullOrBlank() && !session.isNullOrBlank()) {
                book.answered(message.bot, session, gateway)
            }
            return false
        }
        if (message.type != Push5Reply.STATUS_TYPE) return false
        if (gateway == null) return true
        val id = message.requestId ?: return true
        val reply = book.replies.value.firstOrNull { it.id == id } ?: return true
        if (!book.status(id, gateway, message.status, message.reason)) return true
        val context = koin.getOrNull<Context>() ?: return true
        val now = book.replies.value.firstOrNull { it.id == id } ?: return true
        if (now.state == Push5PendingReply.State.Failed) {
            Push5Notices.failed(context, gateway, reply.session, reply.bot, now.failure ?: Push5ReplyFailure.Other)
        } else {
            Push5Notices.clear(context, gateway, reply.session, reply.bot)
        }
        return true
    }
}

/** The quiet notification of a reply sent through push: on its way, then gone or what went wrong. */
internal object Push5Notices {
    const val ID = 404

    private fun tag(gateway: String, session: String, bot: String) =
        "push5:" + UUID.nameUUIDFromBytes("$gateway\u0000$bot\u0000$session".encodeToByteArray())

    fun sending(context: Context, gateway: String, session: String, bot: String) =
        post(context, gateway, session, bot, context.getString(R.string.push5_sending), failed = false)

    fun sent(context: Context, gateway: String, session: String, bot: String) =
        post(context, gateway, session, bot, context.getString(R.string.push5_sent), failed = false)

    fun failed(context: Context, gateway: String, session: String, bot: String, why: Push5ReplyFailure) =
        post(context, gateway, session, bot, context.getString(R.string.push5_failed, context.getString(reason(why))), failed = true)

    fun clear(context: Context, gateway: String, session: String, bot: String) = NotificationManagerCompat.from(context).cancel(tag(gateway, session, bot), ID)

    private fun post(context: Context, gateway: String, session: String, bot: String, text: String, failed: Boolean) {
        val koin = GlobalContext.getOrNull() ?: return
        val gate = koin.getOrNull<Notify3Gate>() ?: return
        val notifications = koin.getOrNull<ChatNotifications>() ?: return
        val registration = koin.getOrNull<PushStore>()?.registrationScope(gateway) ?: return
        val tag = tag(gateway, session, bot)
        val notification = NotificationCompat.Builder(context, if (failed) Push4ConnectorReceiver.CHANNEL_ASKS else Push4ConnectorReceiver.CHANNEL_NEWS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(context.getString(if (failed) R.string.push5_failed_title else R.string.push5_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .pushTarget(notifications, gateway, session, bot, tag, registration)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(!failed)
            .apply { if (!failed) setTimeoutAfter(Push5Reply.ANSWER_WAIT_SECONDS * 1000) }
            .build()
        gate.post(Notify3Kind.Other, tag, ID, notification)
    }

    fun reason(why: Push5ReplyFailure): Int = when (why) {
        Push5ReplyFailure.Post -> R.string.push5_reason_post
        Push5ReplyFailure.NoAnswer -> R.string.push5_reason_no_answer
        Push5ReplyFailure.NotOpen -> R.string.push5_reason_not_open
        Push5ReplyFailure.NotAllowed -> R.string.push5_reason_not_allowed
        Push5ReplyFailure.Stale -> R.string.push5_reason_stale
        Push5ReplyFailure.Rate -> R.string.push5_reason_rate
        Push5ReplyFailure.Session -> R.string.push5_reason_session
        Push5ReplyFailure.TooLong -> R.string.push5_reason_too_long
        Push5ReplyFailure.Profile -> R.string.push5_reason_profile
        Push5ReplyFailure.NotEnabled -> R.string.push5_reason_not_enabled
        Push5ReplyFailure.Other -> R.string.push5_reason_other
    }
}

/**
 * The replies' list on the phone, between runs: ids, chats, times and states only. The words are never written
 * ([Push5PendingReply.text] is transient), so nothing a user typed sits in plain text in the app's storage.
 */
class Push5PrefsPersistence(context: Context) : Push5ReplyPersistence {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val serializer = ListSerializer(Push5PendingReply.serializer())

    override fun load(): List<Push5PendingReply> =
        prefs.getString(KEY, null)?.let { runCatching { HermesJson.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()

    override fun save(replies: List<Push5PendingReply>) {
        prefs.edit { putString(KEY, HermesJson.encodeToString(serializer, replies.map { it.copy(text = null) })) }
    }

    companion object {
        const val PREFS = "luna_push5"
        private const val KEY = "replies"
    }
}

/** push5's Android parts: the reply list's storage. Included by push4AndroidModule. */
val push5AndroidModule = module {
    single<Push5ReplyPersistence> { Push5PrefsPersistence(androidContext()) }
}
