package dev.hermeskotlin.android.admin5

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.notify.Notify3Gate
import dev.hermeskotlin.core.admin.GatewayRestartWait5
import dev.hermeskotlin.core.admin.RestartWait5State
import dev.hermeskotlin.core.notify3.Notify3Kind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.Koin

/**
 * The phone's word on a gateway restart that waits for live chats ([GatewayRestartWait5]): while it waits, a quiet
 * ongoing notification says how many chats are live, with Cancel; when it gives up or fails, a notification says
 * nothing was restarted. The wait itself runs in Luna's process; the notification times out with the wait, so one
 * left behind by a process Android ended doesn't claim a wait that is gone.
 */
class RestartWait5Android(
    private val context: Context,
    private val wait: GatewayRestartWait5,
    private val gate: Notify3Gate,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun start() {
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.action == ACTION_CANCEL) wait.cancel()
                }
            },
            IntentFilter(ACTION_CANCEL),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch { wait.state.collect(::show) }
    }

    private fun show(state: RestartWait5State) {
        when (state) {
            is RestartWait5State.Checking -> post(context.getString(R.string.rw5_notify_title), context.getString(R.string.rw5_notify_checking), ongoing = true)
            is RestartWait5State.Waiting ->
                post(context.getString(R.string.rw5_notify_title), context.getString(R.string.rw5_notify_text, state.live), ongoing = true)
            is RestartWait5State.GaveUp ->
                post(context.getString(R.string.rw5_notify_gave_up_title), context.getString(R.string.rw5_notify_gave_up_text, state.live), ongoing = false)
            is RestartWait5State.Failed ->
                post(context.getString(R.string.rw5_notify_gave_up_title), context.getString(R.string.rw5_notify_failed_text, state.message), ongoing = false)
            // Restarting, started (Maintenance follows it), cancelled or taken in by the page: nothing more to say.
            is RestartWait5State.Restarting, is RestartWait5State.Started, RestartWait5State.Idle -> gate.cancel(TAG, NOTIFICATION_ID)
        }
    }

    private fun post(title: String, text: String, ongoing: Boolean) {
        val builder = NotificationCompat.Builder(context, Notify3Gate.CHANNEL_SYSTEM)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setSilent(ongoing)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setContentIntent(openApp())
        if (ongoing) {
            builder.setTimeoutAfter(GatewayRestartWait5.MAX_WAIT_MS + 60_000L)
            builder.addAction(0, context.getString(R.string.rw5_notify_cancel), cancelIntent())
        }
        gate.post(Notify3Kind.System, TAG, NOTIFICATION_ID, builder.build())
    }

    private fun cancelIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CANCEL,
        Intent(ACTION_CANCEL).setPackage(context.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, REQUEST_OPEN,
        Intent(context, dev.hermeskotlin.android.LunaActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        internal const val ACTION_CANCEL = "io.github.suppertomato.luna.admin5.RESTART_WAIT_CANCEL"
        private const val TAG = "admin5.restart-wait"
        private const val NOTIFICATION_ID = 0x41443531
        private const val REQUEST_CANCEL = 0x41443532
        private const val REQUEST_OPEN = 0x41443533

        /** Starts it from the app's Koin graph (one line in HermesApplication); nothing shows until a wait starts. */
        fun start(context: Context, koin: Koin) {
            val wait = koin.getOrNull<GatewayRestartWait5>() ?: return
            RestartWait5Android(context, wait, koin.get()).start()
        }
    }
}
