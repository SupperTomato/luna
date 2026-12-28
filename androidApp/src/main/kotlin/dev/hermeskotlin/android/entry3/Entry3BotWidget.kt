package dev.hermeskotlin.android.entry3

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.notify.WorldIcons
import dev.hermeskotlin.android.widget.QUIET_SP
import dev.hermeskotlin.android.widget.WidgetRoom
import dev.hermeskotlin.android.widget.drawnForEach
import dev.hermeskotlin.android.widget.quietDp
import dev.hermeskotlin.android.widget.quietLine
import dev.hermeskotlin.android.widget.say
import dev.hermeskotlin.android.widget.sayIf
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.chat.AttentionTracker
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.entry3.Entry3BotRow
import dev.hermeskotlin.core.entry3.entry3BotRows
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.context.GlobalContext
import java.util.Date
import kotlin.math.roundToInt

/**
 * The bots on the home screen (R3-27-5, after hermes-os-android's wall widget, no licence: reimplemented without its
 * plugin): each bot as its own world, needing you, working or idle, from the roster and the chats waiting on the user; the
 * first of them large. It redraws when Android's inexact repeating alarm comes round (Settings › Triggers and shortcuts ›
 * Bot status widget: 30 min by default; never waking the phone) and when the app sees a chat start or stop waiting on the
 * user. It never opens a connection itself: with none up, it shows what it last read, with its time.
 */
class Entry3BotWidget : AppWidgetProvider(), KoinComponent {
    private val scope: CoroutineScope by inject()

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, ids, fromGateway = true)

    /** Resized: what fits has changed, and what was read last still stands. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) =
        draw(context, intArrayOf(id), fromGateway = false)

    private fun draw(context: Context, ids: IntArray, fromGateway: Boolean) {
        val pending = goAsync()
        scope.launch {
            try {
                redraw(context, ids, fromGateway)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onEnabled(context: Context) = schedule(context)

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(tick(context))
    }

    companion object {
        private val drawing = Mutex()
        private const val PREFS = "ea3_bot_widget"

        /** The places of the bots in line. */
        private val PLACES = intArrayOf(R.id.ea3_bot_row2, R.id.ea3_bot_row3, R.id.ea3_bot_row4, R.id.ea3_bot_row5, R.id.ea3_bot_row6)

        /** The size the widget asks for (ea3_bot_widget_info.xml), for a launcher that doesn't say which it gave it. */
        private val USUAL = SizeF(180f, 110f)

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, Entry3BotWidget::class.java))

        /** The inexact repeating alarm, at the interval Settings has, while a widget is placed. */
        fun schedule(context: Context) {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            if (ids(context).isEmpty()) return alarms.cancel(tick(context))
            val minutes = GlobalContext.getOrNull()?.getOrNull<SettingsStore>()?.settings?.value?.entryAutomation3?.botWidgetMinutes ?: 30
            val every = minutes.coerceIn(30, 24 * 60) * 60_000L
            // ELAPSED_REALTIME (no _WAKEUP): it waits for the phone to be awake anyway.
            alarms.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + every, every, tick(context))
        }

        private fun tick(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 7320,
            Intent(context, Entry3BotWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /**
         * Reads the roster once (only over a connection already up) and draws every placed widget, or [only] these; or, not
         * [fromGateway], draws them from what was read last.
         */
        suspend fun redraw(context: Context, only: IntArray? = null, fromGateway: Boolean = true) {
            val ids = only?.takeIf { it.isNotEmpty() } ?: ids(context)
            if (ids.isEmpty()) return
            drawing.withLock {
                val koin = GlobalContext.getOrNull()
                val connected = koin?.getOrNull<GatewayConnection>()?.state?.value is ConnectionState.Connected
                val fresh = if (connected && fromGateway) readRows(koin?.getOrNull(), koin?.getOrNull()) else null
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                if (fresh != null) prefs.edit().putString("rows", encode(fresh)).putLong("at", System.currentTimeMillis()).apply()
                val rows = fresh ?: decode(prefs.getString("rows", null))
                val at = prefs.getLong("at", 0L)
                val manager = AppWidgetManager.getInstance(context)
                val worlds = DrawnWorlds(context)
                for (id in ids) {
                    val views = drawnForEach(context, manager.getAppWidgetOptions(id), USUAL) { room ->
                        views(context, rows, if (fresh != null) 0L else at, room, worlds)
                    }
                    manager.updateAppWidget(id, views)
                }
            }
        }

        private suspend fun readRows(bots: BotsApi?, attention: AttentionTracker?): List<Entry3BotRow>? {
            bots ?: return null
            val roster = withTimeoutOrNull(10_000) { runCatching { bots.roster() }.getOrNull() } ?: return null
            val waiting = attention?.waiting?.value?.keys.orEmpty()
            return entry3BotRows(roster.bots, waiting, System.currentTimeMillis() / 1000.0)
        }

        private fun encode(rows: List<Entry3BotRow>): String =
            rows.joinToString("\n") { listOf(it.name, it.label, it.state.name).joinToString("\t") { s -> s.replace('\t', ' ').replace('\n', ' ') } }

        private fun decode(raw: String?): List<Entry3BotRow> = raw.orEmpty().lines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 3) null else Entry3BotRow(parts[0], parts[1], Entry3BotRow.State.entries.firstOrNull { it.name == parts[2] } ?: Entry3BotRow.State.Idle)
        }

        /** The pane for [rows] in the [room] it has; [staleSince] is when they were read, 0 for just before. */
        internal fun views(
            context: Context, rows: List<Entry3BotRow>, staleSince: Long, room: WidgetRoom = WidgetRoom.Ample, worlds: DrawnWorlds = DrawnWorlds(context),
        ): RemoteViews = RemoteViews(context.packageName, R.layout.ea3_bot_widget).apply {
            setOnClickPendingIntent(R.id.ea3_bot_root, open(context, null))
            setViewVisibility(R.id.ea3_bot_empty, if (rows.isEmpty()) View.VISIBLE else View.GONE)
            val footer = if (staleSince > 0) context.getString(R.string.ea3_bot_as_of, DateFormat.getTimeFormat(context).format(Date(staleSince))) else ""
            val fit = botsFit(room, rows.size, footer.isNotEmpty())

            val lead = rows.firstOrNull()?.takeIf { fit.lead > 0 }
            setViewVisibility(R.id.ea3_bot_row1, if (lead == null) View.GONE else View.VISIBLE)
            if (lead != null) {
                setImageViewBitmap(R.id.ea3_bot_world, worlds.of(lead.name, fit.lead))
                putMark(R.id.ea3_bot_mark, lead.state)
                setTextViewText(R.id.ea3_bot_name, lead.label)
                say(R.id.ea3_bot_state, R.id.ea3_bot_needs, quietLine(context, listOf(state(context, lead))), lead.needsYou)
                setOnClickPendingIntent(R.id.ea3_bot_row1, open(context, lead.name))
            }

            val inLine = rows.drop(if (lead == null) 0 else 1).take(fit.inLine)
            setViewVisibility(R.id.ea3_bot_others, if (inLine.isEmpty()) View.GONE else View.VISIBLE)
            PLACES.forEachIndexed { i, place ->
                val row = inLine.getOrNull(i)
                setViewVisibility(place, if (row == null) View.GONE else View.VISIBLE)
                // The launcher may draw over the views it has: a place is emptied before it is filled again.
                removeAllViews(place)
                if (row == null) return@forEachIndexed
                addView(place, bot(context, row, fit, worlds.of(row.name, BOT_WORLD)))
                setContentDescription(place, listOf(row.label, state(context, row)).joinToString(context.getString(R.string.phone_list_separator)))
                setOnClickPendingIntent(place, open(context, row.name))
            }
            sayIf(R.id.ea3_bot_footer, if (fit.foot) footer else "")
        }

        /** A bot in line with others. */
        private fun bot(context: Context, row: Entry3BotRow, fit: BotsFit, world: Bitmap): RemoteViews =
            RemoteViews(context.packageName, R.layout.widget_bot).apply {
                setImageViewBitmap(R.id.widget_bot_world, world)
                putMark(R.id.widget_bot_mark, row.state)
                sayIf(R.id.widget_bot_name, if (fit.names) row.label else "")
                say(R.id.widget_bot_state, R.id.widget_bot_needs, if (fit.states) quietLine(context, listOf(state(context, row))) else "", row.needsYou)
            }

        /** The small moon at a world's side: in copper while the bot waits for the user, half lit while it works, none at rest. */
        private fun RemoteViews.putMark(view: Int, state: Entry3BotRow.State) {
            setViewVisibility(view, if (state == Entry3BotRow.State.Idle) View.GONE else View.VISIBLE)
            if (state != Entry3BotRow.State.Idle) {
                setImageViewResource(view, if (state == Entry3BotRow.State.NeedsYou) R.drawable.widget_mark_needs else R.drawable.widget_mark_working)
            }
        }

        private val Entry3BotRow.needsYou: Boolean get() = state == Entry3BotRow.State.NeedsYou

        private fun state(context: Context, row: Entry3BotRow): String = context.getString(
            when (row.state) {
                Entry3BotRow.State.NeedsYou -> R.string.ea3_bot_needs_you
                Entry3BotRow.State.Working -> R.string.ea3_bot_working
                Entry3BotRow.State.Idle -> R.string.ea3_bot_idle
            },
        )

        private fun open(context: Context, bot: String?): PendingIntent {
            val intent = if (bot == null) {
                Intent(context, LunaActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse("hermes://bot/" + Uri.encode(bot)), context, LunaActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return PendingIntent.getActivity(context, ("ea3bot:" + bot).hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}

/** The bots' worlds as they were drawn for one redraw, by name and size in dp: the sizes of a widget share them. */
internal class DrawnWorlds(private val context: Context) {
    private val drawn = mutableMapOf<Pair<String, Int>, Bitmap>()

    fun of(bot: String, dp: Int): Bitmap =
        drawn.getOrPut(bot to dp) { WorldIcons.world(context, bot, size = (dp * context.resources.displayMetrics.density).roundToInt()) }
}

/**
 * What of the bots a pane has room for: the first one's world, [lead] dp across with its name beside it (0 when it stands in
 * line like the rest), so many of them [inLine], with their [names] and [states] under them or not, and the [foot].
 */
internal data class BotsFit(val lead: Int, val inLine: Int, val names: Boolean, val states: Boolean, val foot: Boolean)

/**
 * The most of [bots] that fits [room], the heights as in ea3_bot_widget.xml. A narrow pane has no width for a name beside a
 * world, and a low, wide one no height for a line under the first bot: there they all stand in line. The [foot], which says
 * how old it all is, comes before the names.
 */
internal fun botsFit(room: WidgetRoom, bots: Int, foot: Boolean): BotsFit {
    val line = quietDp(QUIET_SP, 1, room)
    val height = room.height - 12f
    val lead = when {
        room.width < 170f -> 0
        bots > 1 && room.width >= 300f && height < 58f + IN_LINE -> 0
        room.width >= 250f && height >= 68f + IN_LINE -> 64
        else -> 48
    }
    var left = height - if (lead == 0) 0f else maxOf(58f, lead + 4f, 50f * room.words)
    val footed = foot && left >= 6f + line + (if (lead == 0) IN_LINE else 0f)
    if (footed) left -= 6f + line
    val abreast = ((room.width - 16f) / 64f).toInt().coerceIn(1, 5)
    val inLine = if (lead == 0) minOf(bots, abreast) else if (left >= IN_LINE) minOf(bots - 1, abreast) else 0
    left -= IN_LINE
    return BotsFit(lead, inLine.coerceAtLeast(0), names = left >= 4f + line, states = lead == 0 && left >= 4f + 2 * line, foot = footed)
}

/** A world in line, in dp, and the height of its place with the air over it. */
private const val BOT_WORLD = 40
private const val IN_LINE = 52f
