package dev.hermeskotlin.android.chatfinish5

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.notify.AppVisibility
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.android.notify.Notify3Gate
import dev.hermeskotlin.core.chatextras4.ForMeTasks
import dev.hermeskotlin.core.chatextras4.openCount
import dev.hermeskotlin.core.chatfinish5.ForMeAgentBatches
import dev.hermeskotlin.core.chatfinish5.ForMeAgentFiler
import dev.hermeskotlin.core.chatfinish5.ForMeBatch
import dev.hermeskotlin.core.chatfinish5.forMeBadgeCount
import dev.hermeskotlin.core.notify3.Notify3Kind
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.ui.chatfinish5.ChatFinish5ForMeOpen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.core.Koin

/**
 * chatfinish5 on the phone: steps Hermes files on a chat's For me list while Luna is out of sight come as one
 * notification per batch (through [Notify3Gate]: its categories, quiet hours, daily cap and hidden words), opening
 * that chat's For me list, with the open count as the notification's number for the launcher badge. With Settings ›
 * Chats › Replies › "Count For me on the app icon" on, a silent notification keeps that count on the icon while Luna
 * is out of sight. Tasks the user adds never notify.
 */
object ChatFinish5Android {
    /** On a For me notification's tap: open the chat's For me list, not only the chat. */
    const val EXTRA_OPEN_FOR_ME = "chatfinish5_open_for_me"

    fun start(context: Context, koin: Koin) {
        koin.get<ForMeAgentFiler>().start()
        ForMeNotices(context, koin.get(), koin.get(), koin.get(), koin.get(), koin.get()).start()
    }

    /** LunaActivity, before it opens the chat a notification names: a For me notification's tap asks for the list. */
    fun takeForMeOpen(intent: Intent) {
        if (!intent.getBooleanExtra(EXTRA_OPEN_FOR_ME, false)) return
        intent.removeExtra(EXTRA_OPEN_FOR_ME)
        intent.getStringExtra(ChatNotifications.EXTRA_OPEN_SESSION)?.let(ChatFinish5ForMeOpen::request)
    }
}

internal class ForMeNotices(
    private val context: Context,
    private val gate: Notify3Gate,
    private val settings: SettingsStore,
    private val visibility: AppVisibility,
    private val batches: ForMeAgentBatches,
    private val tasks: ForMeTasks,
) {
    private val manager = NotificationManagerCompat.from(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The chats whose batch notification may still be up. */
    private val posted = mutableSetOf<String>()

    fun start() {
        createChannels()
        scope.launch { batches.batches.collect(::tell) }
        scope.launch {
            tasks.load()
            // Nothing left open: no notification keeps saying there is.
            tasks.tasks.map { it.openCount() }.distinctUntilChanged().collect { if (it == 0) cancelBatches() }
        }
        scope.launch {
            // In sight, the app takes every notification down (ChatNotifications.cancelAttention); out of sight again,
            // the count goes back up.
            combine(forMeBadgeCount(settings, tasks), visibility.visible) { count, visible -> count to visible }
                .distinctUntilChanged()
                .collect { (count, visible) ->
                    when {
                        count == 0 -> manager.cancel(null, COUNT_ID)
                        !visible -> postCount(count)
                    }
                }
        }
    }

    private fun createChannels() {
        manager.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(CHANNEL_FOR_ME, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(context.getString(R.string.cf5_forme_channel)).setShowBadge(true).build(),
                NotificationChannelCompat.Builder(CHANNEL_COUNT, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(context.getString(R.string.cf5_forme_channel_count)).setShowBadge(true).build(),
            ),
        )
    }

    /** One batch, as one notification: only while Hermes may file steps, and only while Luna is out of sight. */
    private fun tell(batch: ForMeBatch) {
        val prefs = settings.settings.value ?: return
        if (!prefs.forMeFromHermes || visibility.visible.value) return
        val tag = TAG_PREFIX + batch.sessionId
        val style = NotificationCompat.InboxStyle().also { s -> batch.items.take(MAX_LINES).forEach { s.addLine(it) } }
        if (batch.items.size > MAX_LINES) style.setSummaryText(context.getString(R.string.cf5_forme_more, batch.items.size - MAX_LINES))
        val notification = NotificationCompat.Builder(context, CHANNEL_FOR_ME)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(context.resources.getQuantityString(R.plurals.cf5_forme_added, batch.items.size, batch.items.size))
            .setContentText(batch.items.joinToString(" · "))
            .setStyle(style)
            .setSubText(batch.title)
            // The launcher's badge: the open count, unless the count's own notification carries it (it would add up).
            .setNumber(if (prefs.forMeBadge) 0 else batch.openCount)
            .setContentIntent(openForMe(batch))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        if (gate.post(Notify3Kind.Reply, tag, BATCH_ID, notification)) posted += tag
    }

    @SuppressLint("MissingPermission") // canPost is checked.
    private fun postCount(count: Int) {
        if (!gate.canPost()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_COUNT)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(context.resources.getQuantityString(R.plurals.cf5_forme_count, count, count))
            .setContentText(context.getString(R.string.cf5_forme_count_text))
            .setNumber(count)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp())
            .build()
        manager.notify(null, COUNT_ID, notification)
    }

    private fun cancelBatches() {
        posted.forEach { gate.cancel(it, BATCH_ID) }
        posted.clear()
    }

    private fun openForMe(batch: ForMeBatch): PendingIntent {
        val intent = Intent(context, LunaActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(ChatNotifications.EXTRA_OPEN_SESSION, batch.sessionId)
            .putExtra(ChatNotifications.EXTRA_OPEN_TITLE, batch.title)
            .putExtra(ChatFinish5Android.EXTRA_OPEN_FOR_ME, true)
        batch.profile?.let { intent.putExtra(ChatNotifications.EXTRA_OPEN_PROFILE, it) }
        return PendingIntent.getActivity(context, ("cf5:" + batch.sessionId).hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, COUNT_ID,
        Intent(context, LunaActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CHANNEL_FOR_ME = "chatfinish5_forme"
        const val CHANNEL_COUNT = "chatfinish5_forme_count"

        /** Apart from ChatNotifications' (1 to 11, 73) and Notify3Gate's (301 to 306). */
        const val BATCH_ID = 501
        const val COUNT_ID = 502
        private const val TAG_PREFIX = "forme:"
        private const val MAX_LINES = 5
    }
}
