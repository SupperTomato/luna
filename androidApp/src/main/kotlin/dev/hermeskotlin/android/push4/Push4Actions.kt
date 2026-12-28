package dev.hermeskotlin.android.push4

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.android.notify.runNotificationAction
import dev.hermeskotlin.android.push.PushStore
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.push4.Push4ConnectorStore
import dev.hermeskotlin.core.push4.push4ProposalCommand
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Buttons on push4's notifications ([158] proposals, [178] answers off-network). Each asks for the phone to be
 * unlocked first, as approvals do: from a locked phone, Approve would act for whoever holds it.
 */
object Push4Actions {
    const val ACTION_PROPOSAL = "io.github.suppertomato.luna.push4.PROPOSAL"
    const val ACTION_OFFLINE_ANSWER = "io.github.suppertomato.luna.push4.OFFLINE_ANSWER"
    const val EXTRA_GATEWAY = "push4_gateway"
    const val EXTRA_PROFILE = "push4_profile"
    const val EXTRA_SESSION = "push4_session"
    const val EXTRA_NUMBER = "push4_number"
    const val EXTRA_APPROVE = "push4_approve"
    const val EXTRA_TAG = "push4_tag"
    const val EXTRA_ID = "push4_id"
    const val EXTRA_REQUEST = "push4_request"
    const val EXTRA_CHOICE = "push4_choice"
    const val EXTRA_INSTANCE = "push4_instance"
    const val EXTRA_INSTALL = "push4_install"
    const val EXTRA_EXPIRES = "push4_expires"

    // One instance for the whole row: a replacement or a dismissal retires all its buttons together.
    internal fun stamp(builder: NotificationCompat.Builder): String = UUID.randomUUID().toString().also {
        builder.extras.putString(EXTRA_INSTANCE, it)
    }

    internal fun button(context: Context, intent: Intent, instance: String, choice: String): PendingIntent {
        intent.putExtra(EXTRA_INSTANCE, instance).addCategory("${context.packageName}.push.$instance.$choice")
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    internal fun current(context: Context, intent: Intent): Boolean {
        val instance = intent.getStringExtra(EXTRA_INSTANCE) ?: return false
        val tag = intent.getStringExtra(EXTRA_TAG) ?: return false
        val id = intent.getIntExtra(EXTRA_ID, -1)
        return NotificationManagerCompat.from(context).activeNotifications.any {
            it.tag == tag && it.id == id && it.notification.extras.getString(EXTRA_INSTANCE) == instance
        }
    }

    /** Approve and Deny for proposal [number] of [session]: `/proposal yes|no N` into that chat. */
    fun addProposalButtons(
        context: Context,
        builder: NotificationCompat.Builder,
        gateway: String,
        profile: String?,
        session: String,
        number: Int,
        tag: String,
        id: Int,
        install: String? = null,
    ) {
        val instance = stamp(builder)
        fun intent(approve: Boolean): PendingIntent {
            val intent = Intent(context, Push4ActionReceiver::class.java).setAction(ACTION_PROPOSAL)
                .putExtra(EXTRA_GATEWAY, gateway).putExtra(EXTRA_PROFILE, profile).putExtra(EXTRA_SESSION, session)
                .putExtra(EXTRA_NUMBER, number).putExtra(EXTRA_APPROVE, approve).putExtra(EXTRA_TAG, tag).putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_INSTALL, install)
                .putExtra(ChatNotifications.EXTRA_PUSH_REGISTRATION, builder.extras.getString(ChatNotifications.EXTRA_PUSH_REGISTRATION))
            return button(context, intent, instance, approve.toString())
        }
        builder.addAction(
            NotificationCompat.Action.Builder(0, context.getString(R.string.push4_proposal_approve, number), intent(true))
                .setAuthenticationRequired(true).build(),
        )
        builder.addAction(
            NotificationCompat.Action.Builder(0, context.getString(R.string.push4_proposal_deny), intent(false))
                .setAuthenticationRequired(true).build(),
        )
    }
}

/** Runs a push4 notification's button, off the app's screen. */
class Push4ActionReceiver : BroadcastReceiver(), KoinComponent {
    private val scope: CoroutineScope by inject()
    private val connection: GatewayConnection by inject()
    private val gateways: GatewayRepository by inject()
    private val auth: AuthApi by inject()
    private val settings: SettingsStore by inject()
    private val store: PushStore by inject()
    private val connector: Push4ConnectorStore by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val instance = intent.getStringExtra(Push4Actions.EXTRA_INSTANCE) ?: return
        if (!answering.add(instance)) return
        runNotificationAction(scope) {
            try {
                if (!allowed(context, intent)) return@runNotificationAction
                when (intent.action) {
                    Push4Actions.ACTION_PROPOSAL -> proposal(context, intent)
                    Push4Actions.ACTION_OFFLINE_ANSWER -> Push4OfflineAnswers.answerFrom(context, intent) { allowed(context, intent) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "push4 action failed: ${e::class.simpleName}")
            } finally {
                answering.remove(instance)
            }
        }
    }

    /** A waiting button belongs to the selected sign-in and pairing, not just to a still-open socket. */
    private suspend fun allowed(context: Context, intent: Intent): Boolean {
        val gateway = intent.getStringExtra(Push4Actions.EXTRA_GATEWAY) ?: return false
        val profile = intent.getStringExtra(Push4Actions.EXTRA_PROFILE)
        val selected = gateways.current()?.takeIf { it.url == gateway } ?: return false
        if (!auth.hasStoredSession(selected.gatewayUrl)) return false
        val id = intent.getIntExtra(Push4Actions.EXTRA_ID, -1)
        if (id == Push4ConnectorReceiver.ID) {
            val keys = connector.get(gateway) ?: return false
            if (keys.installId != intent.getStringExtra(Push4Actions.EXTRA_INSTALL) || profile !in keys.profiles) return false
        }
        val prefs = settings.settings.value ?: return false
        if (prefs.notifyHideContent || !prefs.push4.allows(gateway, profile)) return false
        if (id == Push4ConnectorReceiver.ID && !prefs.push4.connectorPush) return false
        if (intent.action == Push4Actions.ACTION_PROPOSAL && !prefs.push4.proposalButtons) return false
        val registration = intent.getStringExtra(ChatNotifications.EXTRA_PUSH_REGISTRATION)
        if (registration != null && store.registrationScope(gateway) != registration) return false
        return gateways.list.value.currentUrl == gateway && Push4Actions.current(context, intent)
    }

    private suspend fun proposal(context: Context, intent: Intent) {
        val gateway = intent.getStringExtra(Push4Actions.EXTRA_GATEWAY) ?: return
        val session = intent.getStringExtra(Push4Actions.EXTRA_SESSION) ?: return
        val number = intent.getIntExtra(Push4Actions.EXTRA_NUMBER, -1).takeIf { it >= 0 } ?: return
        val approve = intent.getBooleanExtra(Push4Actions.EXTRA_APPROVE, false)
        val tag = intent.getStringExtra(Push4Actions.EXTRA_TAG)
        val id = intent.getIntExtra(Push4Actions.EXTRA_ID, Push4ConnectorReceiver.ID)
        // Only over the gateway the proposal came from, once the connection is up (a few seconds at most).
        val connected = withTimeoutOrNull(CONNECT_WAIT_MS) {
            connection.state.first { it is ConnectionState.Connected && it.gateway.value == gateway }
        }
        if (!allowed(context, intent)) return
        val sent = connected != null && connection.state.value === connected && withTimeoutOrNull(SEND_WAIT_MS) {
            runCatching {
                BotsApi(connection).sendToChat(intent.getStringExtra(Push4Actions.EXTRA_PROFILE), session, push4ProposalCommand(number, approve))
            }.isSuccess
        } == true
        if (!allowed(context, intent)) return
        val manager = NotificationManagerCompat.from(context)
        if (sent) {
            manager.cancel(tag, id)
        } else {
            Push4Notices.failed(context, tag, id, context.getString(R.string.push4_proposal_failed))
        }
    }

    private companion object {
        const val TAG = "Push4Actions"
        const val CONNECT_WAIT_MS = 5_000L
        const val SEND_WAIT_MS = 30_000L
        val answering = ConcurrentHashMap.newKeySet<String>()
    }
}
