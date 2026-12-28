package dev.hermeskotlin.android.proactive

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.widget.WIDGET_ROW_STILL
import dev.hermeskotlin.android.widget.WidgetLine
import dev.hermeskotlin.android.widget.WidgetPhase
import dev.hermeskotlin.android.widget.WidgetRoom
import dev.hermeskotlin.android.widget.drawnForEach
import dev.hermeskotlin.android.widget.hangMoon
import dev.hermeskotlin.android.widget.headlineLines
import dev.hermeskotlin.android.widget.ledgerFit
import dev.hermeskotlin.android.widget.putLine
import dev.hermeskotlin.android.widget.rowDp
import dev.hermeskotlin.android.widget.sayIf
import dev.hermeskotlin.android.widget.skyOver
import dev.hermeskotlin.android.widget.timesApart
import dev.hermeskotlin.core.proactive.ProactivePanel
import dev.hermeskotlin.core.proactive.ProactiveStore
import dev.hermeskotlin.core.proactive.ProactiveWidgetRow
import dev.hermeskotlin.core.proactive.ProactiveWidgetSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.math.roundToInt

/** A widget drawn with [views] from what the Today page last read, in the size it has or in its [usual] one. */
abstract class ProactiveWidgetProvider internal constructor(
    private val usual: SizeF,
    private val views: (Context, ProactiveWidgetSnapshot?, WidgetRoom) -> RemoteViews,
) : AppWidgetProvider(), KoinComponent {
    private val store: ProactiveStore by inject()
    private val scope: CoroutineScope by inject()

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, manager, ids)

    /** Resized: what fits has changed. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) = draw(context, manager, intArrayOf(id))

    private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        scope.launch {
            try {
                val snapshot = store.widget()
                for (id in ids) {
                    manager.updateAppWidget(id, drawnForEach(context, manager.getAppWidgetOptions(id), usual) { room -> views(context, snapshot, room) })
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * The daily brief on the home screen: its headline and up to six rows (an overdue one in the copper of what needs the user,
 * with the Moon in eclipse over it), as the Today page last read them. Drawn with plain RemoteViews; the app draws it again
 * when it reads a new brief.
 */
class ProactiveBriefWidget : ProactiveWidgetProvider(SizeF(250f, 110f), ProactiveWidgets::brief)

/** One pinned Home panel on the home screen (or the flip phone's cover screen): its title, glance line and age. */
class ProactivePanelWidget : ProactiveWidgetProvider(SizeF(110f, 70f), ProactiveWidgets::panel)

object ProactiveWidgets {
    private val ROWS = intArrayOf(
        R.id.proactive_brief_row1, R.id.proactive_brief_row2, R.id.proactive_brief_row3,
        R.id.proactive_brief_row4, R.id.proactive_brief_row5, R.id.proactive_brief_row6,
    )

    /** Asks both widgets, wherever placed, to draw again from what's kept. */
    fun redrawAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for (provider in listOf(ProactiveBriefWidget::class.java, ProactivePanelWidget::class.java)) {
            val ids = manager.getAppWidgetIds(ComponentName(context, provider))
            if (ids.isEmpty()) continue
            context.sendBroadcast(
                Intent(context, provider).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        "proactive-widget".hashCode(),
        Intent(context, LunaActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun brief(context: Context, snapshot: ProactiveWidgetSnapshot?, room: WidgetRoom = WidgetRoom.Ample): RemoteViews =
        RemoteViews(context.packageName, R.layout.proactive_brief_widget).apply {
            setOnClickPendingIntent(R.id.proactive_brief_root, openApp(context))
            val headline = snapshot?.headline ?: context.getString(R.string.proactive_widget_brief_empty)
            val lines = snapshot?.rows.orEmpty().take(ROWS.size).map { line(it) }
            val fit = ledgerFit(
                room,
                kicker = false,
                lines = headlineLines(context, headline, room, most = 3),
                rows = lines.map { rowDp(WIDGET_ROW_STILL, room) },
                foot = 0,
            )
            hangMoon(context, fit.sky, R.id.proactive_brief_headline, needsYou = lines.any { it.needsYou })
            setTextViewText(R.id.proactive_brief_headline, headline)
            setInt(R.id.proactive_brief_headline, "setMaxLines", fit.lines)
            val times = timesApart(room.width, lines)
            ROWS.forEachIndexed { i, place -> putLine(context, place, lines.getOrNull(i)?.takeIf { i < fit.rows }, times) }
        }

    internal fun panel(context: Context, snapshot: ProactiveWidgetSnapshot?, room: WidgetRoom = WidgetRoom.Ample): RemoteViews =
        RemoteViews(context.packageName, R.layout.proactive_panel_widget).apply {
            setOnClickPendingIntent(R.id.proactive_panel_root, openApp(context))
            val panel = snapshot?.panel
            // The figure is what the pane is for: the Moon and the line at the foot come where there is room for it as well.
            hangMoon(context, skyOver(room.width, room.height - 104f * room.words, said = 0f), R.id.proactive_panel_title)
            val stale = if (panel?.stale(System.currentTimeMillis()) == true) context.getString(R.string.proactive_widget_panel_stale) else null
            val footed = room.height >= 80f * room.words
            val separator = context.getString(R.string.phone_list_separator)
            val title = panel?.title ?: context.getString(R.string.proactive_widget_panel_empty)
            setTextViewText(R.id.proactive_panel_title, listOfNotNull(stale.takeUnless { footed }, title).joinToString(separator))
            setInt(R.id.proactive_panel_title, "setMaxLines", if (panel == null) 5 else 1)
            sayIf(R.id.proactive_panel_value, panel?.let { figure(it, separator) }.orEmpty())
            // A stale figure goes quiet. Before Android 12 a widget can't be handed a colour by its name: the word alone says it.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setColor(R.id.proactive_panel_value, "setTextColor", if (stale == null) R.color.widget_text else R.color.widget_text_quiet)
            }
            val share = panel?.takeIf { it.kind == "progress" }?.progress
            setViewVisibility(R.id.proactive_panel_share, if (share == null) View.GONE else View.VISIBLE)
            share?.let { setProgressBar(R.id.proactive_panel_share, 100, (it * 100).roundToInt(), false) }
            sayIf(R.id.proactive_panel_footer, if (footed) listOfNotNull(stale, panel?.subtitle).joinToString(separator) else "")
        }

    /** A row of the brief: "09:30 Dentist" has its time apart, as has one with nothing but a time to say of it. */
    internal fun line(row: ProactiveWidgetRow): WidgetLine {
        val timed = TIMED.matchEntire(row.text)?.destructured
        val time = timed?.component1() ?: row.detail?.takeIf { CLOCK.matches(it) }
        return WidgetLine(
            title = timed?.component2() ?: row.text,
            time = time,
            detail = row.detail?.takeUnless { it == time },
            phase = if (row.warn) WidgetPhase.NeedsYou else null,
        )
    }

    private val TIMED = Regex("""(\d{1,2}:\d{2}) (.+)""")
    private val CLOCK = Regex("""\d{1,2}:\d{2}""")

    /**
     * What the panel says at a glance: its facts joined as the phone's language joins a list, or how far along it is, without
     * the subtitle, which is at the foot.
     */
    private fun figure(panel: ProactivePanel, separator: String): String =
        if (panel.kind == "progress") panel.glance.substringBefore(" · ") else panel.glance.replace(" · ", separator)
}
