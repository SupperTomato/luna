package dev.hermeskotlin.android.widget

import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.util.SizeF
import android.widget.RemoteViews
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.core.chat.AttentionTracker
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.cron.CronApi
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.kanban4.Kanban4Api
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.sessions.SessionListFilter
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.widgets4.WORDS_FAILED
import dev.hermeskotlin.core.widgets4.WORDS_NEEDS_YOU
import dev.hermeskotlin.core.widgets4.WORDS_NEXT
import dev.hermeskotlin.core.widgets4.WORDS_PAUSED
import dev.hermeskotlin.core.widgets4.Widgets4Counts
import dev.hermeskotlin.core.widgets4.Widgets4Kind
import dev.hermeskotlin.core.widgets4.Widgets4Mark
import dev.hermeskotlin.core.widgets4.Widgets4Row
import dev.hermeskotlin.core.widgets4.Widgets4Snapshot
import dev.hermeskotlin.core.widgets4.widgets4Chats
import dev.hermeskotlin.core.widgets4.widgets4Now
import dev.hermeskotlin.core.widgets4.widgets4Scheduled
import dev.hermeskotlin.core.widgets4.widgets4Tasks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.Koin
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.context.GlobalContext
import java.util.Date

/**
 * The four status widgets (upstream PR #412's Now, Chats, Tasks and Scheduled): what comes first as a headline under
 * tonight's Moon, which is in eclipse while something waits for the user, and the rest as rows under it. They read the
 * gateway only over a connection the app already has up (never opening one themselves): when the app sees fresh data, and
 * when Android's own update comes round (`updatePeriodMillis`, 30 minutes, its floor). With none up, each shows what it
 * last read, with its time. Home screen only (no lock screen, no cover screen); with App lock on they show counts and no
 * titles.
 */
abstract class Widgets4Provider(private val kind: Widgets4Kind) : AppWidgetProvider(), KoinComponent {
    private val scope: CoroutineScope by inject()

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, fromGateway = true)

    /** Resized: what fits has changed, and what was read last still stands. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) = draw(context, fromGateway = false)

    private fun draw(context: Context, fromGateway: Boolean) {
        val pending = goAsync()
        scope.launch {
            try {
                Widgets4.redraw(context, setOf(kind), fromGateway)
            } finally {
                pending.finish()
            }
        }
    }

    /** The last of this kind removed: what it saved goes too. */
    override fun onDisabled(context: Context) = Widgets4.forget(context, kind)
}

class NowWidget4 : Widgets4Provider(Widgets4Kind.Now)
class ChatsWidget4 : Widgets4Provider(Widgets4Kind.Chats)
class TasksWidget4 : Widgets4Provider(Widgets4Kind.Tasks)
class ScheduledWidget4 : Widgets4Provider(Widgets4Kind.Scheduled)

object Widgets4 {
    private const val PREFS = "widgets4"
    private val drawing = Mutex()

    /** The places under the headline, which has the first row. */
    private val PLACES = intArrayOf(R.id.w4_row2, R.id.w4_row3, R.id.w4_row4, R.id.w4_row5, R.id.w4_row6)

    /** The counts of what waits for the user, by their names. */
    private val WAITING = listOf(Widgets4Counts.NEEDS_YOU, Widgets4Counts.BLOCKED, Widgets4Counts.REVIEW, Widgets4Counts.FAILED)

    /** The size the widgets ask for (widgets4_*_info.xml), for a launcher that doesn't say which it gave them. */
    private val USUAL = SizeF(180f, 110f)

    private fun provider(kind: Widgets4Kind): Class<out AppWidgetProvider> = when (kind) {
        Widgets4Kind.Now -> NowWidget4::class.java
        Widgets4Kind.Chats -> ChatsWidget4::class.java
        Widgets4Kind.Tasks -> TasksWidget4::class.java
        Widgets4Kind.Scheduled -> ScheduledWidget4::class.java
    }

    private fun ids(context: Context, kind: Widgets4Kind): IntArray =
        context.getSystemService(AppWidgetManager::class.java)?.getAppWidgetIds(ComponentName(context, provider(kind))) ?: IntArray(0)

    /**
     * Keeps the placed widgets current while the app runs: on connecting, and when a chat starts or stops waiting on
     * the user. Does nothing (reads nothing) while no widget of this kind is placed.
     */
    @OptIn(FlowPreview::class)
    fun start(app: Application, koin: Koin) {
        val scope = koin.get<CoroutineScope>()
        scope.launch {
            koin.get<GatewayConnection>().state.map { it is ConnectionState.Connected }.distinctUntilChanged().collect { if (it) redraw(app) }
        }
        scope.launch {
            koin.getOrNull<AttentionTracker>()?.waiting?.map { it.keys }?.distinctUntilChanged()?.debounce(3_000)?.collect { redraw(app, setOf(Widgets4Kind.Now, Widgets4Kind.Chats)) }
        }
    }

    fun forget(context: Context, kind: Widgets4Kind) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(kind.name).apply()
    }

    /**
     * Reads (over a connection already up) what the placed widgets of [kinds] need, saves it and draws them; or, not
     * [fromGateway], draws them from what was saved last.
     */
    suspend fun redraw(context: Context, kinds: Set<Widgets4Kind> = Widgets4Kind.entries.toSet(), fromGateway: Boolean = true) {
        val placed = kinds.filter { ids(context, it).isNotEmpty() }
        if (placed.isEmpty()) return
        drawing.withLock {
            val koin = GlobalContext.getOrNull()
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            // Signed out of every gateway: nothing saved may outlive it.
            val signedIn = runCatching { koin?.getOrNull<GatewayRepository>()?.all()?.gateways?.isNotEmpty() }.getOrNull() ?: true
            if (!signedIn) prefs.edit().clear().apply()
            val fresh = if (signedIn && fromGateway) read(koin, placed.toSet()) else emptyMap()
            fresh.forEach { (kind, snapshot) -> prefs.edit().putString(kind.name, snapshot.encode()).apply() }
            val locked = koin?.getOrNull<SettingsStore>()?.settings?.value?.appLock == true
            val manager = context.getSystemService(AppWidgetManager::class.java) ?: return
            for (kind in placed) {
                val shown = fresh[kind] ?: Widgets4Snapshot.decode(prefs.getString(kind.name, null))
                for (id in ids(context, kind)) {
                    val views = drawnForEach(context, manager.getAppWidgetOptions(id), USUAL) { room ->
                        views(context, kind, shown, stale = fresh[kind] == null, locked = locked, room = room)
                    }
                    manager.updateAppWidget(id, views)
                }
            }
        }
    }

    /** Fresh snapshots of [kinds] (Now needs the other three's data); empty with no connection up. */
    private suspend fun read(koin: Koin?, kinds: Set<Widgets4Kind>): Map<Widgets4Kind, Widgets4Snapshot> {
        koin ?: return emptyMap()
        val url = (koin.getOrNull<GatewayConnection>()?.state?.value as? ConnectionState.Connected)?.gateway ?: return emptyMap()
        val now = System.currentTimeMillis()
        val wantChats = Widgets4Kind.Chats in kinds || Widgets4Kind.Now in kinds
        val wantTasks = Widgets4Kind.Tasks in kinds || Widgets4Kind.Now in kinds
        val wantJobs = Widgets4Kind.Scheduled in kinds || Widgets4Kind.Now in kinds
        val chats = if (wantChats) readChats(koin, url, now) else null
        val tasks = if (wantTasks) readTasks(koin, url, now) else null
        val jobs = if (wantJobs) readJobs(koin, url, now) else null
        val out = mutableMapOf<Widgets4Kind, Widgets4Snapshot>()
        chats?.let { out[Widgets4Kind.Chats] = it }
        tasks?.let { out[Widgets4Kind.Tasks] = it }
        jobs?.let { out[Widgets4Kind.Scheduled] = it }
        if (Widgets4Kind.Now in kinds && (chats != null || tasks != null || jobs != null)) out[Widgets4Kind.Now] = widgets4Now(chats, tasks, jobs, now)
        return out.filterKeys { it in kinds }
    }

    private suspend fun readChats(koin: Koin, url: GatewayUrl, now: Long): Widgets4Snapshot? {
        val api = koin.getOrNull<SessionsApi>() ?: return null
        val owner = koin.get<ChatNotifications>().conversationScope(url.value)
        val page = when (val read = withTimeoutOrNull(READ_MS) { api.list(url, limit = 12, filter = SessionListFilter.Recent) }) {
            is ApiResult.Success -> read.value
            else -> return null
        }
        val waiting = koin.getOrNull<AttentionTracker>()?.waiting?.value?.keys.orEmpty()
        return widgets4Chats(page.sessions, waiting, now / 1000.0, now, chatScope = owner)
    }

    private suspend fun readTasks(koin: Koin, url: GatewayUrl, now: Long): Widgets4Snapshot? {
        val api = koin.getOrNull<Kanban4Api>() ?: return null
        return when (val board = withTimeoutOrNull(READ_MS) { api.board(url, null, null) }) {
            is ApiResult.Success -> widgets4Tasks(board.value, now)
            // No kanban plugin on this gateway: the widget says so.
            is ApiResult.Failed -> if (board.status == 404) widgets4Tasks(null, now) else null
            else -> null
        }
    }

    private suspend fun readJobs(koin: Koin, url: GatewayUrl, now: Long): Widgets4Snapshot? {
        val api = koin.getOrNull<CronApi>() ?: return null
        val jobs = when (val read = withTimeoutOrNull(READ_MS) { api.jobs(url) }) {
            is ApiResult.Success -> read.value
            else -> return null
        }
        return widgets4Scheduled(jobs, now)
    }

    /** The pane of [kind] in the [room] it has, for what [snapshot] holds: read just before, or [stale]. */
    internal fun views(
        context: Context, kind: Widgets4Kind, snapshot: Widgets4Snapshot?, stale: Boolean, locked: Boolean, room: WidgetRoom = WidgetRoom.Ample,
    ): RemoteViews = RemoteViews(context.packageName, R.layout.widgets4_widget).apply {
        val rows = if (locked) emptyList() else snapshot?.rows.orEmpty()
        val lines = rows.map { line(context, it) }
        val lead = lines.firstOrNull()?.let { it.copy(state = it.state ?: context.stands(kind, rows.first())) }
            ?: WidgetLine(context.getString(says(kind, snapshot, locked)), state = context.name(kind))
        val age = snapshot?.savedAt?.takeIf { stale && it > 0 }?.let { context.getString(R.string.w4_as_of, DateFormat.getTimeFormat(context).format(Date(it))) }
        val foot = quietLine(context, listOf(age) + snapshot?.let { counts(context, it) }.orEmpty())
        val fit = ledgerFit(
            room,
            kicker = true,
            lines = headlineLines(context, lead.title, room, most = if (rows.isEmpty()) 4 else 2),
            rows = lines.drop(1).map { rowDp(WIDGET_ROW, room) },
            foot = if (foot.isEmpty()) 0 else 1,
            footFirst = age != null,
        )

        // The counts tell as much as the Moon does: with App lock on it is in eclipse just the same.
        hangMoon(context, fit.sky, R.id.w4_row1, needsYou = lead.needsYou || WAITING.any { (snapshot?.counts?.get(it) ?: 0) > 0 })
        val over = quietLine(context, listOf(lead.state, lead.time, lead.detail))
        say(R.id.w4_kicker, R.id.w4_kicker_needs, if (fit.kicker) over else "", lead.needsYou)
        setTextViewText(R.id.w4_title, lead.title)
        setInt(R.id.w4_title, "setMaxLines", fit.lines)
        setOnClickPendingIntent(R.id.w4_root, open(context, null, kind.name))
        setOnClickPendingIntent(R.id.w4_row1, open(context, rows.firstOrNull()?.link, "${kind.name}:0", snapshot?.chatScope))

        val times = timesApart(room.width, lines.drop(1))
        PLACES.forEachIndexed { i, place ->
            val at = i + 1
            val row = rows.getOrNull(at)?.takeIf { i < fit.rows }
            putLine(context, place, row?.let { lines[at] }, times, tap = row?.let { open(context, it.link, "${kind.name}:$at", snapshot?.chatScope) })
        }
        sayIf(R.id.w4_footer, if (fit.foot) foot else "")
    }

    /** What the pane says instead of a row. */
    private fun says(kind: Widgets4Kind, snapshot: Widgets4Snapshot?, locked: Boolean): Int = when {
        locked -> R.string.w4_locked
        snapshot == null -> R.string.w4_waiting
        !snapshot.available -> R.string.w4_no_kanban
        kind == Widgets4Kind.Now -> R.string.w4_quiet
        else -> R.string.w4_empty
    }

    /** What the line over the headline says of a [row] without words of its own: that a job is the next one, or whose pane this is. */
    private fun Context.stands(kind: Widgets4Kind, row: Widgets4Row): String =
        if (kind == Widgets4Kind.Scheduled && row.mark == Widgets4Mark.Waiting) getString(R.string.w4_next) else name(kind)

    /** The widget's own name, as its label in the launcher's list has it after the app's. */
    private fun Context.name(kind: Widgets4Kind): String = getString(
        when (kind) {
            Widgets4Kind.Now -> R.string.w4_now_label
            Widgets4Kind.Chats -> R.string.w4_chats_label
            Widgets4Kind.Tasks -> R.string.w4_tasks_label
            Widgets4Kind.Scheduled -> R.string.w4_scheduled_label
        },
    ).substringAfter(" · ")

    /** How many there are of each, but for those there are none of. */
    private fun counts(context: Context, s: Widgets4Snapshot): List<String> {
        fun n(key: String) = s.counts[key] ?: 0
        fun told(text: Int, vararg numbers: Int) = counted(context.getString(text, *numbers.toTypedArray()), *numbers)
        return when (s.kind) {
            // Those that need the user in the Chats widget's words, which are as right for one.
            Widgets4Kind.Now -> told(R.string.w4_counts_chats, n(Widgets4Counts.NEEDS_YOU)) + told(R.string.w4_counts_now, 0, n(Widgets4Counts.RUNNING))
            Widgets4Kind.Chats -> told(R.string.w4_counts_chats, n(Widgets4Counts.NEEDS_YOU))
            Widgets4Kind.Tasks -> told(
                R.string.w4_counts_tasks, n(Widgets4Counts.RUNNING), n(Widgets4Counts.BLOCKED), n(Widgets4Counts.REVIEW), n(Widgets4Counts.READY),
            )
            Widgets4Kind.Scheduled -> told(R.string.w4_counts_scheduled, n(Widgets4Counts.ACTIVE), n(Widgets4Counts.FAILED))
        }
    }

    private fun line(context: Context, row: Widgets4Row): WidgetLine {
        val (time, detail) = timed(row.detail)
        return WidgetLine(row.title, time, row.words?.let { words(context, it) }, detail, phase(row))
    }

    private fun phase(row: Widgets4Row): WidgetPhase? = when (row.mark) {
        Widgets4Mark.NeedsYou, Widgets4Mark.Failed -> WidgetPhase.NeedsYou
        Widgets4Mark.Running -> WidgetPhase.Working
        // A card nobody has begun is dark; a job that waits for its time has the time to say so.
        Widgets4Mark.Waiting -> WidgetPhase.Resting.takeIf { row.words?.startsWith("lane:") == true }
        Widgets4Mark.Plain -> WidgetPhase.Resting.takeIf { row.words == WORDS_PAUSED }
    }

    private fun words(context: Context, key: String): String? = when {
        key == WORDS_NEEDS_YOU -> context.getString(R.string.w4_needs_you)
        key == WORDS_FAILED -> context.getString(R.string.w4_failed)
        key == WORDS_PAUSED -> context.getString(R.string.w4_paused)
        key == WORDS_NEXT -> context.getString(R.string.w4_next)
        key.startsWith("lane:") -> when (key.removePrefix("lane:")) {
            "blocked" -> context.getString(R.string.w4_lane_blocked)
            "review" -> context.getString(R.string.w4_lane_review)
            "running" -> context.getString(R.string.w4_lane_running)
            "ready" -> context.getString(R.string.w4_lane_ready)
            else -> null
        }
        else -> null
    }

    private fun open(context: Context, link: String?, key: String, chatScope: String? = null): PendingIntent {
        // An older snapshot has no owner: open Luna, not a same-named chat on a different gateway.
        val intent = if (link == null || chatScope == null) {
            Intent(context, LunaActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(link), context, LunaActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(ChatNotifications.EXTRA_CONVERSATION_SCOPE, chatScope)
                // The URI identifies the chat; extras alone cannot distinguish its gateway to Android.
                .addCategory("${context.packageName}.widget.$chatScope")
        }
        return PendingIntent.getActivity(context, ("w4:$key").hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private const val READ_MS = 8_000L
}

/** A saved row's [detail] ("5m", "07:00 · every day", "@writer") as its time, if it starts with one, and what else it says. */
internal fun timed(detail: String): Pair<String?, String?> {
    val time = detail.substringBefore(" · ").takeIf { TIME.matches(it) }
    val rest = if (time == null) detail else detail.substringAfter(" · ", "")
    return time to rest.ifBlank { null }
}

private val TIME = Regex("""\d{2}:\d{2}|now|\d+[mhd]""")

/** The parts of [text], a list of counts with a middot between each, that count something; [numbers] are their counts in order. */
internal fun counted(text: String, vararg numbers: Int): List<String> = text.split(" · ").filterIndexed { i, _ -> numbers.getOrElse(i) { 1 } > 0 }
