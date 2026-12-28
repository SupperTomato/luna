package dev.hermeskotlin.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.StaticLayout
import android.text.TextPaint
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DimenRes
import androidx.annotation.DrawableRes
import dev.hermeskotlin.android.R
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.components.MoonPhase
import org.koin.core.context.GlobalContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import dev.hermeskotlin.designsystem.R as Pictures

/*
 * What Luna's widgets are made of: a black pane (paper by day) with tonight's Moon cut by its edge, one thing said large in
 * the book serif at the foot of that sky, and quiet rows under it, as many as fit whole. Plain RemoteViews, which the launcher
 * inflates: colours and pictures are handed over as resources, never as values looked up here, so that a pane turns with the
 * phone's day and night while Luna isn't running.
 */

/** The room a launcher gives a pane: its [width] and [height] in dp, and how much larger than usual the phone sets [words]. */
internal data class WidgetRoom(val width: Float, val height: Float, val words: Float = 1f) {
    companion object {
        /** A pane with room for everything there is. */
        val Ample = WidgetRoom(360f, 640f)
    }
}

/**
 * A pane drawn once for every size the launcher may give it ([options]); the launcher shows the one that fits. From Android
 * 12 it names the sizes. Before that it reports a range: as narrow and as tall as it is with the phone upright, as wide and
 * as short as it is with the phone on its side. A launcher that says nothing gets the pane in its [usual] size.
 */
internal fun drawnForEach(context: Context, options: Bundle, usual: SizeF, draw: (WidgetRoom) -> RemoteViews): RemoteViews {
    val words = context.resources.configuration.fontScale
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        @Suppress("DEPRECATION")
        val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
        if (sizes.isNotEmpty()) return RemoteViews(sizes.associateWith { draw(WidgetRoom(it.width, it.height, words)) })
    }
    val narrow = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val short = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    if (narrow <= 0 || short <= 0) return draw(WidgetRoom(usual.width, usual.height, words))
    val wide = max(narrow, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH))
    val tall = max(short, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT))
    return RemoteViews(
        draw(WidgetRoom(wide.toFloat(), short.toFloat(), words)),
        draw(WidgetRoom(narrow.toFloat(), tall.toFloat(), words)),
    )
}

// ── The sky ─────────────────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * The two Moons of widget_sky.xml: how far down the pane each [shows], how wide a pane it takes, and the [room] words beside
 * it keep from the pane's end.
 */
internal enum class WidgetMoon(val shows: Float, val fromWidth: Float, @param:DimenRes val room: Int) {
    Large(shows = 86f, fromWidth = 290f, room = R.dimen.widget_moon_large_room),
    Small(shows = 56f, fromWidth = 100f, room = R.dimen.widget_moon_room),
}

/**
 * A pane's sky: the [moon] that hangs in it, if there is room for one, and whether what the pane says stands [beside] it or,
 * on a narrow or a tall pane, under it.
 */
internal data class WidgetSky(val moon: WidgetMoon?, val beside: Boolean = false)

/** The sky in the [high] dp a pane [wide] has free over its keys, with words [said] dp tall at its foot. */
internal fun skyOver(wide: Float, high: Float, said: Float): WidgetSky {
    val moon = WidgetMoon.entries.firstOrNull { wide >= it.fromWidth && high >= it.shows } ?: return WidgetSky(null)
    val beside = high < moon.shows + said
    return if (beside && wide < BESIDE_FROM) WidgetSky(null) else WidgetSky(moon, beside)
}

/**
 * Hangs the Moon of [sky] on the pane: tonight's, or the one in eclipse while something [needsYou]. The view of what the pane
 * says ([words]) keeps clear of it, and stands in from the side by [side].
 */
internal fun RemoteViews.hangMoon(context: Context, sky: WidgetSky, words: Int, needsYou: Boolean = false, @DimenRes side: Int = R.dimen.widget_side) {
    for ((view, moon) in listOf(R.id.widget_moon to WidgetMoon.Small, R.id.widget_moon_large to WidgetMoon.Large)) {
        setViewVisibility(view, if (sky.moon == moon) View.VISIBLE else View.GONE)
        if (sky.moon == moon) setImageViewResource(view, if (needsYou) Pictures.drawable.moon_eclipse else tonightsMoon())
    }
    val resources = context.resources
    val start = resources.getDimensionPixelSize(side)
    val end = if (sky.moon != null && sky.beside) resources.getDimensionPixelSize(sky.moon.room) else start
    val top = if (sky.moon != null && !sky.beside) (sky.moon.shows * resources.displayMetrics.density).roundToInt() else 0
    val mirrored = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    setViewPadding(words, if (mirrored) end else start, top, if (mirrored) start else end, 0)
}

/** Tonight's Moon, one of its sixteen pictures, lit or in porcelain as the phone is dark or light; the calm crescent with Settings › Real moon off. */
@DrawableRes
internal fun tonightsMoon(nowMillis: Long = System.currentTimeMillis()): Int {
    val real = GlobalContext.getOrNull()?.getOrNull<SettingsStore>()?.settings?.value?.lunaRealMoon != false
    return MOONS[moonIndex(if (real) MoonPhase.at(nowMillis) else MoonPhase.CalmCrescent)]
}

/** Which of the sixteen pictures shows [phase]: they run from new (0) through full (8) by a sixteenth of a month, as in the app. */
internal fun moonIndex(phase: MoonPhase): Int = (phase.ageDays / MoonPhase.SYNODIC_DAYS * MOONS.size).roundToInt() % MOONS.size

private val MOONS = intArrayOf(
    R.drawable.widget_moon_00, R.drawable.widget_moon_01, R.drawable.widget_moon_02, R.drawable.widget_moon_03,
    R.drawable.widget_moon_04, R.drawable.widget_moon_05, R.drawable.widget_moon_06, R.drawable.widget_moon_07,
    R.drawable.widget_moon_08, R.drawable.widget_moon_09, R.drawable.widget_moon_10, R.drawable.widget_moon_11,
    R.drawable.widget_moon_12, R.drawable.widget_moon_13, R.drawable.widget_moon_14, R.drawable.widget_moon_15,
)

// ── Words ───────────────────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * [words] on one of a pair of views: the [quiet] one, or the copper one of what waits for the user ([needs]). The other steps
 * aside, and both do without words. Each has its colour in the layout, where it follows the phone's day and night.
 */
internal fun RemoteViews.say(quiet: Int, needs: Int, words: String, needsYou: Boolean) {
    for ((view, its) in listOf(quiet to !needsYou, needs to needsYou)) sayIf(view, if (its) words else "")
}

/** [words] on [view], or no view without any. */
internal fun RemoteViews.sayIf(view: Int, words: String) {
    setTextViewText(view, words)
    setViewVisibility(view, if (words.isEmpty()) View.GONE else View.VISIBLE)
}

/** [facts] as one quiet line, joined as the phone's language joins a list; empty without any. */
internal fun quietLine(context: Context, facts: List<String?>): String =
    quietLine(facts, context.getString(R.string.phone_list_separator), context.resources.configuration.locales[0])

/** [facts] joined by [separator], blank ones left out, starting as a sentence does; a name written small on purpose ("iCloud") stays so. */
internal fun quietLine(facts: List<String?>, separator: String, locale: Locale): String {
    val line = facts.filterNot { it.isNullOrBlank() }.joinToString(separator)
    if (line.length > 1 && line[1].isUpperCase()) return line
    return line.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}

/** How many lines [words] take as the headline of a pane with this [room], up to [most]. */
internal fun headlineLines(context: Context, words: String, room: WidgetRoom, most: Int): Int {
    val resources = context.resources
    val side = resources.getDimension(R.dimen.widget_side)
    val end = moonFor(room)?.takeIf { room.width >= BESIDE_FROM }?.let { resources.getDimension(it.room) } ?: side
    return linesOf(context, words, SAYS_SP, Typeface.SERIF, across = room.width * resources.displayMetrics.density - side - end).coerceIn(1, most)
}

/** How many lines [words] take at [sp] in the quiet sans on a pane with this [room], up to [most]. */
internal fun quietLines(context: Context, words: String, sp: Float, room: WidgetRoom, most: Int): Int {
    val resources = context.resources
    val across = room.width * resources.displayMetrics.density - 2 * resources.getDimension(R.dimen.widget_side)
    return linesOf(context, words, sp, Typeface.SANS_SERIF, across).coerceIn(1, most)
}

/** How many lines [words] take at [sp] in [face], [across] pixels wide. */
private fun linesOf(context: Context, words: String, sp: Float, face: Typeface, across: Float): Int {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, context.resources.displayMetrics)
    }
    return StaticLayout.Builder.obtain(words, 0, words.length, paint, across.roundToInt().coerceAtLeast(1)).build().lineCount
}

/** The height of so many [lines] at [sp] in the quiet sans, in dp. */
internal fun quietDp(sp: Float, lines: Int, room: WidgetRoom): Float = lines * sp * SANS_LINE * room.words

// ── Rows ────────────────────────────────────────────────────────────────────────────────────────────────────────────────

/** How a row stands, as the small moon at its end shows it (the app's PhaseMark): in copper, half lit, or dark. */
internal enum class WidgetPhase(@param:DrawableRes val picture: Int) {
    NeedsYou(R.drawable.widget_phase_copper),
    Working(R.drawable.widget_phase_half),
    Resting(R.drawable.widget_phase_dark),
}

/**
 * One row of a pane's ledger: its [title], when it was or will be ([time]), how it stands in words ([state]) with what else
 * there is to say ([detail]), and its [phase].
 */
internal data class WidgetLine(
    val title: String,
    val time: String? = null,
    val state: String? = null,
    val detail: String? = null,
    val phase: WidgetPhase? = null,
) {
    val needsYou: Boolean get() = phase == WidgetPhase.NeedsYou
}

/**
 * Puts [line] into its place on the pane ([holder]), or takes the place away when there is none. With [times] the rows stand
 * behind a column of times; without it each says its time with the rest. [tap] is what the row opens.
 */
internal fun RemoteViews.putLine(context: Context, holder: Int, line: WidgetLine?, times: Boolean, tap: PendingIntent? = null) {
    setViewVisibility(holder, if (line == null) View.GONE else View.VISIBLE)
    // The launcher may draw over the views it has: a place is emptied before it is filled again.
    removeAllViews(holder)
    if (line == null) return
    val row = RemoteViews(context.packageName, R.layout.widget_row).apply {
        setTextViewText(R.id.widget_row_time, line.time.orEmpty())
        setViewVisibility(R.id.widget_row_time, if (times) View.VISIBLE else View.GONE)
        setTextViewText(R.id.widget_row_title, line.title)
        val words = quietLine(context, listOf(line.state, line.time.takeUnless { times }, line.detail))
        say(R.id.widget_row_words, R.id.widget_row_needs, words, line.needsYou)
        setViewVisibility(R.id.widget_row_mark, if (line.phase == null) View.GONE else View.VISIBLE)
        line.phase?.let { setImageViewResource(R.id.widget_row_mark, it.picture) }
    }
    addView(holder, row)
    tap?.let { setOnClickPendingIntent(holder, it) }
}

/** Whether the rows of a pane this [wide] stand behind a column of times: it takes the width, and a time to put there. */
internal fun timesApart(wide: Float, lines: List<WidgetLine>): Boolean = wide >= TIMES_FROM && lines.any { it.time != null }

/**
 * How a pane with a headline and rows under it is filled: whether the quiet line over the headline ([kicker]) and the one at
 * the pane's [foot] are there, how many [lines] the headline may take, how many [rows] follow, all of them whole, and the
 * [sky] over it all.
 */
internal data class LedgerFit(val kicker: Boolean, val lines: Int, val rows: Int, val foot: Boolean, val sky: WidgetSky)

/**
 * The most of a ledger that [room] holds. One line of the headline is always there; then come the line over it (the [kicker]),
 * the Moon, the rest of the headline's [lines], the [rows] by their heights in dp, and the [foot], so many lines of it, 0 for
 * none. With [footFirst] the foot comes right after the headline's first line: it says how old all of it is. What is left
 * over is sky. The heights are widget.xml's.
 */
internal fun ledgerFit(room: WidgetRoom, kicker: Boolean, lines: Int, rows: List<Float>, foot: Int, footFirst: Boolean = false): LedgerFit {
    val overDp = quietDp(QUIET_SP, 1, room) + 2f
    val footDp = quietDp(QUIET_SP, foot, room) + FOOT_AIR
    val top = if (room.height < TIGHT) 8f else 14f
    fun words(said: Int, over: Boolean): Float = said * SAYS_SP * SERIF_LINE * room.words + if (over) overDp else 0f
    fun headline(said: Int, over: Boolean, moon: WidgetMoon?): Float = when {
        moon == null -> top + words(said, over)
        room.width >= BESIDE_FROM -> max(moon.shows, top + words(said, over))
        else -> moon.shows + words(said, over)
    }

    var height = room.height - PANE_END
    val over = kicker && headline(1, over = true, moon = null) <= height
    val early = foot > 0 && footFirst && headline(1, over, moon = null) + footDp <= height
    if (early) height -= footDp
    val moon = moonFor(room)?.takeIf { headline(1, over, it) <= height }
    val said = (lines downTo 2).firstOrNull { headline(it, over, moon) <= height } ?: 1
    var under = 0
    while (under < rows.size && headline(said, over, moon) + rows[under] <= height) height -= rows[under++]
    val late = foot > 0 && !early && headline(said, over, moon) + footDp <= height
    if (late) height -= footDp
    val beside = moon != null && height < moon.shows + words(said, over)
    return LedgerFit(over, said, under, early || late, WidgetSky(moon, beside))
}

/** The height of a row with this [room], [least] dp or more: a title, a quiet line under it and the air round them. */
internal fun rowDp(least: Float, room: WidgetRoom): Float = max(least, quietDp(TITLE_SP + QUIET_SP, 1, room) + ROW_AIR)

/** The Moon for a pane with this [room]: the large one where there is height for a row under it as well. */
private fun moonFor(room: WidgetRoom): WidgetMoon? =
    WidgetMoon.entries.firstOrNull { room.width >= it.fromWidth && (it != WidgetMoon.Large || room.height >= LARGE_FROM) }

/** The sizes of widget.xml's words, and the height of a line of each beside its size, the font's own padding included. */
private const val SAYS_SP = 21f
internal const val TITLE_SP = 15f
internal const val QUIET_SP = 13f
private const val SERIF_LINE = 1.37f
private const val SANS_LINE = 1.33f

/** The air in a row and over the foot, the air under a pane's last line, and the height below which a pane keeps less at its top. */
private const val ROW_AIR = 4f
private const val FOOT_AIR = 8f
private const val PANE_END = 8f
private const val TIGHT = 96f

/** From how wide a pane its headline has room beside the Moon, from how tall the Moon is the large one, and from how wide times stand apart. */
private const val BESIDE_FROM = 250f
private const val LARGE_FROM = 150f
private const val TIMES_FROM = 210f

/** The least height of a row that opens something, and of one that only tells something (WidgetRowPlace and its Still). */
internal const val WIDGET_ROW = 48f
internal const val WIDGET_ROW_STILL = 42f
