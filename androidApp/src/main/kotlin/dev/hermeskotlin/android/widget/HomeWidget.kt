package dev.hermeskotlin.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.net.toUri
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.entry3.Entry3WidgetButtons
import dev.hermeskotlin.core.gateway.GatewayList
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.shortlist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.math.ceil
import kotlin.math.max

/**
 * The home-screen widget, the app's ask line under tonight's Moon: New chat, Dictate and Call Hermes on the gateway in use
 * (the launcher shortcuts' `hermes://` links), and, with more than one gateway saved, up to six of them to switch to in a
 * tap. Drawn with plain RemoteViews, with as much of it as each placed widget has room for ([widgetFit], [askForm]);
 * [HomeWidgets] draws it again whenever the saved gateways change.
 */
class HomeWidget : AppWidgetProvider(), KoinComponent {
    private val gateways: GatewayRepository by inject()
    private val scope: CoroutineScope by inject()

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, ids)

    /** Resized: what fits has changed. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) =
        draw(context, intArrayOf(id))

    private fun draw(context: Context, ids: IntArray) {
        // The saved gateways are read from storage once per process; a widget placed first thing waits for them.
        val pending = goAsync()
        scope.launch {
            try {
                redraw(context, gateways, ids)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val drawing = Mutex()

        /**
         * Draws the placed widgets, [ids] or all of them, for the saved gateways as they are now. One redraw at a
         * time, each reading the gateways as it draws, so one started earlier can't finish later with an older list.
         */
        suspend fun redraw(context: Context, gateways: GatewayRepository, ids: IntArray? = null) {
            // A device without home-screen widgets (some TVs and cars) has no manager.
            val manager = context.getSystemService(AppWidgetManager::class.java) ?: return
            drawing.withLock {
                val list = gateways.all()
                (ids ?: manager.getAppWidgetIds(ComponentName(context, HomeWidget::class.java)))
                    .forEach { manager.updateAppWidget(it, views(context, list, manager.getAppWidgetOptions(it))) }
            }
        }

        /**
         * The saved gateway, by address, that [intent] asks the app to switch to, or null when it asks for none.
         * Only a tap on the widget can ask: it comes in through [SWITCH_ALIAS], which no other app can start, so
         * the same address sent to the app's public activity is ignored.
         */
        fun gatewayAsked(intent: Intent): String? = intent.data
            ?.takeIf { intent.component?.className == SWITCH_ALIAS && it.scheme == GATEWAY_SCHEME }
            ?.getQueryParameter(GATEWAY_URL)

        /** One widget's views, for every size the launcher may give it. */
        private fun views(context: Context, list: GatewayList, options: Bundle): RemoteViews =
            drawnForEach(context, options, LEAST) { views(context, list, it.height, it.width) }

        /** The widget as [heightDp] and [widthDp] have room for it. */
        internal fun views(context: Context, list: GatewayList, heightDp: Float, widthDp: Float = WidgetRoom.Ample.width): RemoteViews =
            RemoteViews(context.packageName, R.layout.home_widget).apply {
                val newChat = link(context, "hermes://new-chat", 0)
                ASKS.keys.forEach { setOnClickPendingIntent(it, newChat) }
                setOnClickPendingIntent(R.id.widget_dictate, link(context, "hermes://new-chat-voice", 1))
                setOnClickPendingIntent(R.id.widget_call, link(context, "hermes://voice-chat", 2))
                // Camera and Photos straight into a new chat (entry3/Entry3WidgetButtons.kt), beside Dictate.
                val quietKeys = if (Entry3WidgetButtons.apply(context, this)) 3 else 1

                val fontScale = context.resources.configuration.fontScale
                val saved = list.shortlist(GATEWAY_VIEWS.size)
                val fit = widgetFit(heightDp, saved.size, fontScale)
                val form = askForm(fit.labels, widthDp, quietKeys, askDp(context))
                ASKS.forEach { (id, its) -> setViewVisibility(id, if (form == its) View.VISIBLE else View.GONE) }
                // Without the width for them all, the keys share what there is: nothing between them takes any.
                val slack = form != AskForm.Line && keysDp(if (form == AskForm.Pencil) quietKeys + 1 else quietKeys) <= widthDp
                setViewVisibility(R.id.widget_slack, if (slack) View.VISIBLE else View.GONE)
                val over = if (fit.labels) heightDp - LINE_DP - fit.gatewayRows * gatewayRowDp(fontScale) else 0f
                hangMoon(context, skyOver(widthDp, over, said = 30f * LINE_OF_TEXT * fontScale), R.id.widget_new_chat_label, side = R.dimen.home_widget_side)

                // With room for one row only, the one in use is still on it.
                val shown = list.shortlist(fit.gatewayRows * GATEWAYS_PER_ROW)
                setViewVisibility(R.id.widget_gateways, if (shown.isEmpty()) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.widget_gateways_more, if (shown.size > GATEWAYS_PER_ROW) View.VISIBLE else View.GONE)
                GATEWAY_VIEWS.forEachIndexed { i, id ->
                    val gateway = shown.getOrNull(i)
                    setViewVisibility(id, if (gateway == null) View.GONE else View.VISIBLE)
                    if (gateway == null) return@forEachIndexed
                    // The one in use has a full moon by its name.
                    val inUse = gateway.url == list.currentUrl
                    setTextViewText(id, gateway.label)
                    setTextViewCompoundDrawablesRelative(id, if (inUse) R.drawable.widget_phase_full else 0, 0, 0, 0)
                    setContentDescription(id, context.getString(if (inUse) R.string.widget_gateway_in_use else R.string.widget_gateway_switch, gateway.label))
                    setOnClickPendingIntent(id, gatewayIntent(context, gateway.url))
                }
            }

        /** How wide the ask line's words are with the room they keep, in dp (home_widget.xml's widget_ask). */
        private fun askDp(context: Context): Float {
            val metrics = context.resources.displayMetrics
            val paint = Paint().apply { textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f, metrics) }
            return paint.measureText(context.getString(R.string.port2_automation_selection_label)) / metrics.density + 20f
        }

        private fun link(context: Context, uri: String, code: Int): PendingIntent = PendingIntent.getActivity(
            context,
            code,
            Intent(Intent.ACTION_VIEW, uri.toUri(), context, LunaActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /**
         * The tap that switches to the saved gateway at [url]. The address is in the intent's data, which is what
         * tells one PendingIntent from another: each gateway keeps its own, wherever it's drawn, so a tap on a
         * widget the launcher hasn't drawn again yet still switches to the gateway its label names.
         */
        internal fun gatewayIntent(context: Context, url: String): PendingIntent = PendingIntent.getActivity(
            context,
            GATEWAY_REQUEST,
            Intent(Intent.ACTION_VIEW, Uri.Builder().scheme(GATEWAY_SCHEME).authority("gateway").appendQueryParameter(GATEWAY_URL, url).build())
                .setComponent(ComponentName(context, SWITCH_ALIAS))
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** What asks for a new chat in each form of the widget. */
        private val ASKS = mapOf(
            R.id.widget_new_chat_label to AskForm.Page,
            R.id.widget_ask to AskForm.Line,
            R.id.widget_new_chat to AskForm.Pencil,
        )

        /** The gateways the widget has room for, in two rows of three; the rest are a tap further, in the app. */
        private val GATEWAY_VIEWS = listOf(
            R.id.widget_gateway_0, R.id.widget_gateway_1, R.id.widget_gateway_2,
            R.id.widget_gateway_3, R.id.widget_gateway_4, R.id.widget_gateway_5,
        )
        internal const val GATEWAYS_PER_ROW = 3

        /** Past the actions' request codes. */
        private const val GATEWAY_REQUEST = 100

        /** The manifest's alias of the app's activity for a gateway tapped on the widget; not exported. */
        internal const val SWITCH_ALIAS = "dev.hermeskotlin.android.WidgetGatewaySwitch"
        private const val GATEWAY_SCHEME = "widget"
        private const val GATEWAY_URL = "url"

        /** What always fits: home_widget_info.xml's minWidth and minResizeHeight. */
        private val LEAST = SizeF(250f, 70f)
    }
}

/** What of the widget a height has room for: how many rows of gateways, and whether it says its words over the keys. */
internal data class WidgetFit(val gatewayRows: Int, val labels: Boolean)

/**
 * The most of the widget that fits [heightDp] with [gateways] to show, at the system's [fontScale]. The keys are always
 * there. Short of room, the words over them go first (they stand on the keys' line then, [askForm]), then the second row of
 * gateways, then the first. The heights are home_widget.xml's and its styles'.
 */
internal fun widgetFit(heightDp: Float, gateways: Int, fontScale: Float): WidgetFit {
    val rowsWanted = ceil(gateways / HomeWidget.GATEWAYS_PER_ROW.toFloat()).toInt()
    val words = 17f * LINE_OF_TEXT * fontScale + 3f
    return (rowsWanted downTo 0)
        .flatMap { rows -> listOf(WidgetFit(rows, labels = true), WidgetFit(rows, labels = false)) }
        .firstOrNull { LINE_DP + it.gatewayRows * gatewayRowDp(fontScale) + (if (it.labels) words else 0f) <= heightDp }
        ?: WidgetFit(0, labels = false)
}

/** A row of gateways, at the system's [fontScale]. */
private fun gatewayRowDp(fontScale: Float): Float = max(40f, 14f * LINE_OF_TEXT * fontScale + 16f)

/**
 * How the widget asks for a new chat: with its words over the keys, large and in the book serif ([Page]); with the same words
 * on the keys' own line ([Line]); or, on a line too short for words, with a pencil ([Pencil]).
 */
internal enum class AskForm { Page, Line, Pencil }

/** The form for a widget that has the height for words over its keys ([labels]) or not, [quietKeys] beside the lit one, and words [askDp] wide. */
internal fun askForm(labels: Boolean, widthDp: Float, quietKeys: Int, askDp: Float): AskForm = when {
    labels -> AskForm.Page
    keysDp(quietKeys) + askDp <= widthDp -> AskForm.Line
    else -> AskForm.Pencil
}

/** How wide the ask line is with [quiet] keys beside the lit one, its margins included (home_widget.xml). */
internal fun keysDp(quiet: Int): Float = 14f + quiet * 48f + 62f

/** The height of the ask line, and of a line of text beside its size, the font's own padding included. */
private const val LINE_DP = 62f
private const val LINE_OF_TEXT = 1.4f

/** Draws the home-screen widgets again whenever the saved gateways, or the one in use, change. */
class HomeWidgets(private val context: Context, private val gateways: GatewayRepository, private val scope: CoroutineScope) {
    fun start() {
        scope.launch {
            // Read first: the list is empty until then, which would take the gateways off a widget showing them.
            gateways.all()
            gateways.list.collect { HomeWidget.redraw(context, gateways) }
        }
    }
}
