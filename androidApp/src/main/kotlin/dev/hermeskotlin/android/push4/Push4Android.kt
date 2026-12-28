package dev.hermeskotlin.android.push4

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.android.notify.Notify3Gate
import dev.hermeskotlin.android.push.PushStore
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.notify3.Notify3Kind
import dev.hermeskotlin.core.push.PushCrypto
import dev.hermeskotlin.core.push.PushMessage
import dev.hermeskotlin.core.push4.Push4LogEntry
import dev.hermeskotlin.core.push4.Push4OfflineAnswer
import dev.hermeskotlin.core.push4.Push4PushLog
import dev.hermeskotlin.core.push4.push4Proposals
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import org.koin.dsl.module
import java.net.HttpURLConnection
import java.net.URL

/** What [ChatNotifications] asks push4 about a bot's message: whether its profile may notify, and its buttons. */
interface Push4NoticeHook {
    val relay: Push4ConnectorReceiver
    fun blocks(profile: String?, pushGateway: String?): Boolean
    fun botMessage(builder: NotificationCompat.Builder, bot: String, session: String, text: String, id: Int, pushGateway: String?)
}

/**
 * push4 on the phone: herald-push's messages checked against the profile list and kept in the push log ([156],
 * [158]), its approval pushes told ([159]) and, when the user allowed it, answered off-network ([178]); the
 * connector's pushes through Luna's relay ([relay], R3-0-10).
 */
class Push4Push(
    private val context: Context,
    private val settings: SettingsStore,
    private val gate: Notify3Gate,
    private val log: Push4PushLog,
    private val connection: GatewayConnection,
    override val relay: Push4ConnectorReceiver,
    private val notifications: ChatNotifications,
) : Push4NoticeHook {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The gateway shown now, which the socket's own notifications are about. */
    private fun currentGateway(): String? = (connection.state.value as? ConnectionState.Connected)?.gateway?.value

    // A push belongs to its selected gateway even while the previous socket is still up.
    override fun blocks(profile: String?, pushGateway: String?): Boolean =
        settings.settings.value?.push4?.allows(pushGateway ?: currentGateway(), profile) == false

    override fun botMessage(builder: NotificationCompat.Builder, bot: String, session: String, text: String, id: Int, pushGateway: String?) {
        val prefs = settings.settings.value ?: return
        if (!prefs.push4.proposalButtons || prefs.notifyHideContent) return
        val gateway = pushGateway ?: currentGateway() ?: return
        val number = push4Proposals(text).firstOrNull() ?: return
        Push4Actions.addProposalButtons(context, builder, gateway, bot, session, number, bot, id)
    }

    /** Whether herald-push's [message] for [gateway] may be told: its profile is allowed. Told ones go into the push log. */
    fun accept(message: PushMessage, gateway: String?): Boolean {
        val prefs = settings.settings.value ?: return true
        val profile = message.bot ?: message.profile
        if (!prefs.push4.allows(gateway, profile)) return false
        if (prefs.push4.pushLog && message.type != PushMessage.PING && message.type != PushMessage.PHONE_REQUEST) {
            val entry = Push4LogEntry(
                id = message.id,
                at = message.ts,
                gateway = gateway,
                source = "anywhere",
                kind = message.type,
                bot = profile,
                title = listOfNotNull(message.label, message.reason).joinToString(" · "),
                text = listOfNotNull(message.text, message.description, message.command, message.details).filter { it.isNotBlank() }.joinToString("\n\n"),
                session = message.session,
            )
            scope.launch { log.add(entry) }
        }
        return true
    }

    /** herald-push's approval push ([159]): what waits, a tap to its chat, and the answers when allowed off-network. */
    fun showApproval(message: PushMessage, gateway: String, registration: String) {
        val requestId = message.requestId?.takeIf { it.isNotBlank() } ?: return
        if (!Push4OfflineAnswer.stillOpen(message.expires)) return
        val prefs = settings.settings.value ?: return
        val who = message.label?.takeIf { it.isNotBlank() } ?: message.bot ?: context.getString(R.string.push4_connector_title)
        val text = listOfNotNull(message.command, message.description).filter { it.isNotBlank() }.joinToString("\n\n")
            .ifBlank { context.getString(R.string.push4_connector_open) }
        val tag = "push4-approval:$requestId"
        val builder = NotificationCompat.Builder(context, Push4ConnectorReceiver.CHANNEL_ASKS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(context.getString(R.string.push4_approval_title, who))
            .setContentText(message.command?.takeIf { it.isNotBlank() } ?: text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .pushTarget(notifications, gateway, message.session, message.bot, tag, registration)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        message.expires?.let { builder.setTimeoutAfter(((it - System.currentTimeMillis() / 1000) * 1000).coerceAtLeast(1_000)) }
        if (prefs.push4.offlineAnswers && !prefs.notifyHideContent) {
            val instance = Push4Actions.stamp(builder)
            val choices = message.choices.filter { it in Push4OfflineAnswer.CHOICES }.distinct()
            choices.forEach { choice ->
                val label = when (choice) {
                    "once" -> R.string.push4_answer_once
                    "session" -> R.string.push4_answer_session
                    else -> R.string.push4_answer_deny
                }
                val intent = Intent(context, Push4ActionReceiver::class.java).setAction(Push4Actions.ACTION_OFFLINE_ANSWER)
                    .putExtra(Push4Actions.EXTRA_GATEWAY, gateway).putExtra(Push4Actions.EXTRA_REQUEST, requestId)
                    .putExtra(Push4Actions.EXTRA_CHOICE, choice).putExtra(Push4Actions.EXTRA_TAG, tag).putExtra(Push4Actions.EXTRA_ID, APPROVAL_ID)
                    .putExtra(Push4Actions.EXTRA_PROFILE, message.bot)
                    .putExtra(ChatNotifications.EXTRA_PUSH_REGISTRATION, registration)
                message.expires?.let { intent.putExtra(Push4Actions.EXTRA_EXPIRES, it) }
                val pending = Push4Actions.button(context, intent, instance, choice)
                builder.addAction(NotificationCompat.Action.Builder(0, context.getString(label), pending).setAuthenticationRequired(true).build())
            }
        }
        gate.post(Notify3Kind.Request, tag, APPROVAL_ID, builder.build())
    }

    companion object {
        const val APPROVAL_ID = 402
        const val FAILED_ID = 403
    }
}

/** Use the same scoped tap as a socket notification. Extras alone don't distinguish pending intents. */
internal fun NotificationCompat.Builder.pushTarget(
    notifications: ChatNotifications, gateway: String, session: String?, profile: String?, tag: String,
    registration: String? = null, install: String? = null,
): NotificationCompat.Builder = apply {
    val scope = notifications.conversationScope(gateway)
    extras.putString(ChatNotifications.EXTRA_CONVERSATION_SCOPE, scope)
    registration?.let { extras.putString(ChatNotifications.EXTRA_PUSH_REGISTRATION, it) }
    setContentIntent(notifications.openApp(session, null, profile.orEmpty(), scope, tag, registration, install))
}

/** A button's work that didn't go through, said in its notification's place. */
object Push4Notices {
    fun failed(context: Context, tag: String?, id: Int, text: String) {
        val koin = GlobalContext.getOrNull() ?: return
        val gate = koin.get<Notify3Gate>()
        val notification = NotificationCompat.Builder(context, Push4ConnectorReceiver.CHANNEL_ASKS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(context.getString(R.string.push4_action_failed_title))
            .setContentText(text)
            .setContentIntent(koin.get<ChatNotifications>().openApp(null, null, noticeKey = "push4-failed"))
            .setAutoCancel(true)
            .build()
        // The result of the user’s action is not a gateway connection-status alert (off by default).
        gate.post(Notify3Kind.Other, tag, id, notification)
    }
}

/**
 * [178]: an approval answered from its push through herald-push's reply topic, sealed to the gateway and signed by
 * this phone ([Push4OfflineAnswer]). Only while the user allowed it in Settings, and only after an unlock (the
 * button asks for one).
 */
object Push4OfflineAnswers {
    suspend fun answerFrom(context: Context, intent: Intent, current: suspend () -> Boolean) {
        val koin = GlobalContext.get()
        val tag = intent.getStringExtra(Push4Actions.EXTRA_TAG)
        val id = intent.getIntExtra(Push4Actions.EXTRA_ID, Push4Push.APPROVAL_ID)
        fun enabled() = koin.get<SettingsStore>().settings.value?.let { it.push4.offlineAnswers && it.pushAnywhere } == true
        if (!enabled()) return
        val gateway = intent.getStringExtra(Push4Actions.EXTRA_GATEWAY) ?: return
        val requestId = intent.getStringExtra(Push4Actions.EXTRA_REQUEST) ?: return
        val choice = intent.getStringExtra(Push4Actions.EXTRA_CHOICE)?.takeIf { it in Push4OfflineAnswer.CHOICES } ?: return
        val store = koin.get<PushStore>()
        val registration = intent.getStringExtra(ChatNotifications.EXTRA_PUSH_REGISTRATION) ?: return
        val expires = intent.getLongExtra(Push4Actions.EXTRA_EXPIRES, Long.MAX_VALUE)
        val sent = withContext(Dispatchers.IO) {
            runCatching {
                val device = store.device()
                val pinned = store.pinned(gateway) ?: error("not pinned")
                if (store.registrationScope(gateway) != registration || !Push4OfflineAnswer.stillOpen(expires)) return@withContext false
                val text = Push4OfflineAnswer.seal(requestId, choice, device.replyTopic, PushCrypto.decodePublic(pinned.encPub), device.sig.private)
                if (!current() || !enabled() || !Push4OfflineAnswer.stillOpen(expires)) return@withContext false
                withTimeoutOrNull(10_000L) {
                    runInterruptible { post("${device.server.trimEnd('/')}/${device.replyTopic}", text) }
                } == true
            }.getOrDefault(false)
        }
        if (!current()) return
        if (sent) NotificationManagerCompat.from(context).cancel(tag, id)
        else Push4Notices.failed(context, tag, id, context.getString(R.string.push4_answer_failed))
    }

    private fun post(url: String, body: String): Boolean {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 3_000
            connection.readTimeout = 3_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "text/plain")
            connection.outputStream.use { it.write(body.encodeToByteArray()) }
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }
}

/** push4's Android parts. In HermesApplication's module list. */
val push4AndroidModule = module {
    // push5: chat replies from notifications off-network keep their list here (Push5Android.kt).
    includes(dev.hermeskotlin.android.push5.push5AndroidModule)
    single { Push4ConnectorReceiver(androidContext(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    single { Push4Push(androidContext(), get(), get(), get(), get(), get(), get()) }
    // Where the relay hands the connector's pushes: the UnifiedPush endpoint, else the ntfy topic Luna listens on.
    single<dev.hermeskotlin.core.push4.Push4RelayTarget> {
        val store = get<PushStore>()
        dev.hermeskotlin.core.push4.Push4RelayTarget {
            runCatching { store.up.endpoint.value ?: store.device().let { "${it.server.trimEnd('/')}/${it.pushTopic}" } }.getOrNull()
        }
    }
}

/** Once at start-up, after the notifiers: push4's channels, and its hooks in [ChatNotifications]. */
fun startPush4(koin: Koin) {
    val context = koin.get<Context>()
    Push4ConnectorReceiver.createChannels(context)
    koin.get<ChatNotifications>().push4 = koin.get<Push4Push>()
}
