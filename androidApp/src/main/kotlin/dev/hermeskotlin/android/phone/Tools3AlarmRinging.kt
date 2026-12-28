package dev.hermeskotlin.android.phone

import dev.hermeskotlin.core.phone.tools3.Tools3KeptAlarm
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.atNight
import dev.hermeskotlin.android.blackToTheEdges
import dev.hermeskotlin.android.clearOfBars
import dev.hermeskotlin.android.dp
import dev.hermeskotlin.android.font
import dev.hermeskotlin.android.horizon
import dev.hermeskotlin.android.hungMoon
import dev.hermeskotlin.android.key
import dev.hermeskotlin.android.quiet
import dev.hermeskotlin.android.serif
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import dev.hermeskotlin.designsystem.R as Pictures

/**
 * How Luna's own alarms ring: an exact alarm clock (AlarmManager.setAlarmClock, which also shows the next one in
 * the status bar), then the alarm sound over and over on an alarm channel that gets through Do Not Disturb, with a
 * full-screen alarm over the lock screen and Stop and Snooze. It stops by itself after [RING_MS] (counted as stopped).
 * After talaria's AlarmRinging (dawnforge-lab/talaria, MIT).
 */
class AndroidTools3AlarmRinger(private val context: Context) : Tools3AlarmRinger {

    private val alarms get() = context.getSystemService(AlarmManager::class.java)
    private val notifications get() = context.getSystemService(NotificationManager::class.java)

    override fun canSchedule(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms?.canScheduleExactAlarms() == true

    override fun schedule(alarm: Tools3KeptAlarm, atMillis: Long) {
        val manager = alarms ?: return
        val show = PendingIntent.getActivity(
            context, alarm.id.hashCode(), Tools3AlarmActivity.intent(context, null),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching { manager.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), action(Tools3AlarmReceiver.ACTION_RING, alarm.id)) }
    }

    override fun unschedule(id: String) {
        alarms?.cancel(action(Tools3AlarmReceiver.ACTION_RING, id))
    }

    @SuppressLint("MissingPermission") // Without it Android drops the notification: nothing else can ring.
    override fun ring(alarm: Tools3KeptAlarm) {
        val manager = notifications ?: return
        channel(manager)
        val title = alarm.label ?: context.getString(if (alarm.kind == Tools3AlarmBook.KIND_TIMER) R.string.pt3_alarm_timer else R.string.pt3_alarm_alarm)
        val screen = PendingIntent.getActivity(
            context, alarm.id.hashCode() + 1, Tools3AlarmActivity.intent(context, alarm.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(title)
            .setContentText(context.getString(R.string.pt3_alarm_from_agent))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(screen, true)
            .setContentIntent(screen)
            .setTimeoutAfter(RING_MS)
            .setDeleteIntent(action(Tools3AlarmReceiver.ACTION_STOP, alarm.id))
            .addAction(0, context.getString(R.string.pt3_alarm_stop), action(Tools3AlarmReceiver.ACTION_STOP, alarm.id))
            .addAction(0, context.getString(R.string.pt3_alarm_snooze), action(Tools3AlarmReceiver.ACTION_SNOOZE, alarm.id))
            .build()
            .apply { flags = flags or Notification.FLAG_INSISTENT }
        runCatching { manager.notify(TAG, alarm.id.hashCode(), notification) }
    }

    override fun silence(id: String) {
        notifications?.cancel(TAG, id.hashCode())
        Tools3AlarmActivity.closeFor(id)
    }

    private fun action(what: String, id: String): PendingIntent = PendingIntent.getBroadcast(
        context, (what + id).hashCode(),
        Intent(context, Tools3AlarmReceiver::class.java).setAction(what).putExtra(Tools3AlarmReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun channel(manager: NotificationManager) {
        val sound = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.pt3_alarm_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.pt3_alarm_channel_detail)
                setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(true)
                // Alarms get through Do Not Disturb as alarms; with Do Not Disturb access, past "alarms off" too.
                if (manager.isNotificationPolicyAccessGranted) setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    companion object {
        const val CHANNEL = "pt3_alarms"
        private const val TAG = "pt3_alarm"

        /** How long an alarm rings before it stops by itself. */
        const val RING_MS = 10 * 60_000L
    }
}

/** An alarm due, Stop or Snooze tapped, and the times Android forgets alarms (a clock or time-zone change). */
class Tools3AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val book = GlobalContext.getOrNull()?.getOrNull<Tools3AlarmBook>() ?: return
        val pending = goAsync()
        scope.launch {
            try {
                val id = intent.getStringExtra(EXTRA_ID)
                when (intent.action) {
                    ACTION_RING -> id?.let { book.ringing(it) }
                    ACTION_STOP -> id?.let { book.stop(it) }
                    ACTION_SNOOZE -> id?.let { book.snooze(it) }
                    else -> book.rescheduleAll()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_RING = "dev.hermeskotlin.phone.alarm.RING"
        const val ACTION_STOP = "dev.hermeskotlin.phone.alarm.STOP"
        const val ACTION_SNOOZE = "dev.hermeskotlin.phone.alarm.SNOOZE"
        const val EXTRA_ID = "alarm_id"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}

/**
 * The alarm over the lock screen while one rings, with Stop and Snooze; opened from the status bar's alarm clock,
 * the alarms and timers Luna keeps, each with Cancel. Black like the voice pages, at any hour. Plain views: it must draw at
 * once, on any screen.
 */
class Tools3AlarmActivity : Activity() {
    private val scope = MainScope()
    private var ringing: String? = null
    private val night by lazy { atNight() }

    /** A flip phone's cover screen, or a phone on its side: the sky gives way to the words and the keys. */
    private val low get() = resources.configuration.screenHeightDp < 480

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ringing = intent.getStringExtra(Tools3AlarmReceiver.EXTRA_ID)
        if (ringing != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        blackToTheEdges()
        open += this
        draw()
    }

    override fun onDestroy() {
        open -= this
        scope.cancel()
        super.onDestroy()
    }

    private fun draw() {
        val book = GlobalContext.getOrNull()?.getOrNull<Tools3AlarmBook>() ?: return finish()
        scope.launch {
            val kept = withContext(Dispatchers.IO) { book.list() }
            val id = ringing
            val page = if (id == null) keptPage(book, kept) else kept.firstOrNull { it.id == id }?.let { ringingPage(book, it) } ?: keptPage(book, emptyList())
            setContentView(ScrollView(night).apply {
                isFillViewport = true
                addView(page)
            })
        }
    }

    /** The one that rings: what time it is and what for, under a large Moon; and on the horizon Stop, the one lit key, and Snooze. */
    private fun ringingPage(book: Tools3AlarmBook, alarm: Tools3KeptAlarm): View {
        val clock = TextClock(night).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            typeface = night.font(Pictures.font.newsreader_display)
            letterSpacing = -0.02f
            includeFontPadding = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (low) 56f else 92f)
            setTextColor(ContextCompat.getColor(night, R.color.widget_text))
        }
        val words = column().apply {
            gravity = Gravity.BOTTOM
            setPadding(dp(24), dp(24), dp(24), dp(20))
            clearOfBars(bottom = false)
            addView(clock)
            addView(night.serif(nameOf(alarm), if (low) 24f else 32f), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
            addView(night.quiet(getString(R.string.pt3_alarm_from_agent)), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
        }
        val sky = FrameLayout(night).apply {
            addView(night.hungMoon(if (low) 180 else 340))
            addView(words, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        val foot = night.horizon(
            night.key(getString(R.string.pt3_alarm_stop), lit = true) { act { book.stop(alarm.id) } }.apply { minHeight = dp(64) },
            night.key(getString(R.string.pt3_alarm_snooze), lit = false) { act { book.snooze(alarm.id) } },
        ).apply { clearOfBars(top = false) }
        return column().apply {
            addView(sky, LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(foot, LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }

    /** What Luna keeps: each alarm by its time, its name and day under it, and Cancel beside it. */
    private fun keptPage(book: Tools3AlarmBook, kept: List<Tools3KeptAlarm>): View {
        val page = column().apply {
            setPadding(dp(24), dp(if (low) 24 else 132), dp(24), dp(24))
            clearOfBars()
            addView(night.serif(getString(R.string.pt3_alarm_channel), 40f).also { ViewCompat.setAccessibilityHeading(it, true) })
        }
        if (kept.isEmpty()) {
            page.addView(night.quiet(getString(R.string.pt3_alarm_none)), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(12) })
        }
        for (alarm in kept) page.addView(row(book, alarm), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(24) })
        return FrameLayout(night).apply {
            addView(night.hungMoon(if (low) 120 else 200))
            addView(page, FrameLayout.LayoutParams(MATCH, WRAP))
        }
    }

    private fun row(book: Tools3AlarmBook, alarm: Tools3KeptAlarm): View {
        val zone = ZoneId.systemDefault()
        val at = Tools3AlarmBook.nextRing(alarm, System.currentTimeMillis(), zone)
        val name = nameOf(alarm)
        val separator = getString(R.string.phone_list_separator)
        val words = column().apply {
            if (at == null) {
                addView(night.serif(name, 28f))
            } else {
                val day = DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL)
                addView(night.serif(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(zone).format(Instant.ofEpochMilli(at)), 28f))
                addView(night.quiet(name + separator + day))
            }
        }
        val cancel = night.key(getString(R.string.pt3_alarm_cancel), lit = false) {
            scope.launch {
                withContext(Dispatchers.IO) { book.cancel(alarm.id) }
                draw()
            }
        }.apply {
            // A screen reader hears which one: every row has this key.
            contentDescription = getString(R.string.pt3_alarm_cancel) + separator + name
            setPadding(dp(18), 0, dp(18), 0)
        }
        return LinearLayout(night).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(words, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(cancel, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(16) })
        }
    }

    private fun nameOf(alarm: Tools3KeptAlarm): String =
        alarm.label ?: getString(if (alarm.kind == Tools3AlarmBook.KIND_TIMER) R.string.pt3_alarm_timer else R.string.pt3_alarm_alarm)

    private fun column() = LinearLayout(night).apply { orientation = LinearLayout.VERTICAL }

    private fun act(what: suspend () -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) { what() }
            finish()
        }
    }

    companion object {
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        private val open = mutableSetOf<Tools3AlarmActivity>()

        /** The alarm screen for [ringing], or the list of kept alarms for null. */
        fun intent(context: Context, ringing: String?): Intent = Intent(context, Tools3AlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .apply { if (ringing != null) putExtra(Tools3AlarmReceiver.EXTRA_ID, ringing) }

        /** Closes the screen of alarm [id], stopped elsewhere (the notification's Stop, the agent cancelling it). */
        fun closeFor(id: String) {
            android.os.Handler(android.os.Looper.getMainLooper()).post { open.filter { it.ringing == id }.forEach { it.finish() } }
        }
    }
}
