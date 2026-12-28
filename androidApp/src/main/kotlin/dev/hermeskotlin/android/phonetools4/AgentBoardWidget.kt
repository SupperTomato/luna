package dev.hermeskotlin.android.phonetools4

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.widget.QUIET_SP
import dev.hermeskotlin.android.widget.TITLE_SP
import dev.hermeskotlin.android.widget.WidgetRoom
import dev.hermeskotlin.android.widget.WidgetSky
import dev.hermeskotlin.android.widget.drawnForEach
import dev.hermeskotlin.android.widget.hangMoon
import dev.hermeskotlin.android.widget.headlineLines
import dev.hermeskotlin.android.widget.ledgerFit
import dev.hermeskotlin.android.widget.quietDp
import dev.hermeskotlin.android.widget.quietLines
import dev.hermeskotlin.android.widget.sayIf
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.enabledPhoneTools
import dev.hermeskotlin.core.phonetools4.AgentBoard
import dev.hermeskotlin.core.phonetools4.AgentBoardStore
import dev.hermeskotlin.core.phonetools4.AgentBoardText
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import java.text.DateFormat

/**
 * The Hermes board on the home screen, or the Flip's cover screen (round 4, phonetools4 [R4-1-18]): the few lines the
 * agent wrote with `phone_board`, drawn from what's kept on the phone, so it stays as the agent left it while Luna is
 * closed. Plain text only: the lines were cleaned when written ([AgentBoardText.plain]), the views have no links, and a
 * tap only opens Luna. With App lock on it shows no lines, as the status widgets show no titles then.
 */
class AgentBoardWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, ids)

    /** Resized: what fits has changed. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) = draw(context, intArrayOf(id))

    private fun draw(context: Context, ids: IntArray) {
        val koin = GlobalContext.getOrNull() ?: return
        val pending = goAsync()
        koin.get<CoroutineScope>().launch {
            try {
                AgentBoardWidgets.draw(context, koin, ids)
            } finally {
                pending.finish()
            }
        }
    }
}

object AgentBoardWidgets {
    private val ROWS = intArrayOf(R.id.ptl4_board_row1, R.id.ptl4_board_row2, R.id.ptl4_board_row3, R.id.ptl4_board_row4, R.id.ptl4_board_row5, R.id.ptl4_board_row6)

    /** The size the board asks for (ptl4_board_widget_info.xml), for a launcher that doesn't say which it gave it. */
    private val USUAL = SizeF(180f, 110f)

    fun ids(context: Context): IntArray =
        runCatching { AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, AgentBoardWidget::class.java)) }.getOrDefault(IntArray(0))

    /** Draws every placed board (or [only] these) from what's kept. */
    suspend fun draw(context: Context, koin: Koin, only: IntArray? = null) {
        val ids = only ?: ids(context)
        if (ids.isEmpty()) return
        val board = runCatching { koin.getOrNull<AgentBoardStore>()?.board() }.getOrNull() ?: AgentBoard()
        // A process woken for the widget is still reading the settings: wait a little, then draw what's known.
        val settings = withTimeoutOrNull(5_000) { koin.getOrNull<SettingsStore>()?.settings?.filterNotNull()?.first() }
        val manager = AppWidgetManager.getInstance(context)
        ids.forEach { id ->
            runCatching { manager.updateAppWidget(id, drawnForEach(context, manager.getAppWidgetOptions(id), USUAL) { views(context, board, settings, it) }) }
        }
    }

    internal fun views(context: Context, board: AgentBoard, settings: AppSettings?, room: WidgetRoom = WidgetRoom.Ample): RemoteViews =
        RemoteViews(context.packageName, R.layout.ptl4_board_widget).apply {
            setOnClickPendingIntent(R.id.ptl4_board_root, openApp(context))
            val on = settings?.enabledPhoneTools()?.contains(PhoneTool.Board) == true
            val locked = settings?.appLock == true
            val shown = if (on && !locked) board.lines.take(AgentBoardText.MAX_LINES) else emptyList()
            val title = board.title.takeIf { on && !locked && it.isNotBlank() } ?: context.getString(R.string.ptl4_board_title_default)
            val footer = when {
                settings != null && !on -> context.getString(R.string.ptl4_board_off)
                locked -> context.getString(R.string.ptl4_board_locked)
                board.lines.isEmpty() && board.title.isBlank() -> context.getString(R.string.ptl4_board_empty)
                board.updatedAtMillis > 0 -> context.getString(
                    R.string.ptl4_board_updated,
                    DateUtils.formatSameDayTime(board.updatedAtMillis, System.currentTimeMillis(), DateFormat.SHORT, DateFormat.SHORT).toString(),
                )
                else -> ""
            }
            val fit = ledgerFit(
                room,
                kicker = false,
                lines = headlineLines(context, title, room, most = 2),
                rows = shown.map { 8f + quietDp(TITLE_SP, quietLines(context, it, TITLE_SP, room, most = 2), room) },
                foot = if (footer.isEmpty()) 0 else quietLines(context, footer, QUIET_SP, room, most = 5),
                footFirst = true,
            )
            // With no lines the foot is all there is to say: without the room for both, the title gives way to it.
            val footAlone = shown.isEmpty() && footer.isNotEmpty() && !fit.foot
            hangMoon(context, if (footAlone) WidgetSky(null) else fit.sky, R.id.ptl4_board_title)
            setTextViewText(R.id.ptl4_board_title, title)
            setInt(R.id.ptl4_board_title, "setMaxLines", fit.lines)
            setViewVisibility(R.id.ptl4_board_title, if (footAlone) View.GONE else View.VISIBLE)
            // Plain Strings, never a Spanned: nothing in a line can become a link or markup.
            ROWS.forEachIndexed { i, id -> sayIf(id, shown.getOrNull(i)?.takeIf { i < fit.rows }.orEmpty()) }
            sayIf(R.id.ptl4_board_footer, if (fit.foot || footAlone) footer else "")
        }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        "ptl4-board-widget".hashCode(),
        Intent(context, LunaActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
