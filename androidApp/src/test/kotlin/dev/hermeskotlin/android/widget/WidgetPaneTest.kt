package dev.hermeskotlin.android.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.entry3.Entry3BotWidget
import dev.hermeskotlin.android.phonetools4.AgentBoardWidgets
import dev.hermeskotlin.android.proactive.ProactiveWidgets
import dev.hermeskotlin.core.entry3.Entry3BotRow
import dev.hermeskotlin.core.gateway.GatewayList
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phonetools4.AgentBoard
import dev.hermeskotlin.core.proactive.ProactivePanel
import dev.hermeskotlin.core.proactive.ProactiveWidgetRow
import dev.hermeskotlin.core.proactive.ProactiveWidgetSnapshot
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.widgets4.WORDS_NEEDS_YOU
import dev.hermeskotlin.core.widgets4.WORDS_PAUSED
import dev.hermeskotlin.core.widgets4.Widgets4Counts
import dev.hermeskotlin.core.widgets4.Widgets4Kind
import dev.hermeskotlin.core.widgets4.Widgets4Mark
import dev.hermeskotlin.core.widgets4.Widgets4Row
import dev.hermeskotlin.core.widgets4.Widgets4Snapshot
import dev.hermeskotlin.designsystem.components.MoonPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

/** What the widgets share: how a pane is filled, its Moon, its rows; and that a launcher can draw every one of them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class WidgetPaneTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    // ── The ledger ──

    /** A pane of [width] by [height] with two lines to say, five rows under them and a foot. */
    private fun fit(width: Float, height: Float, words: Float = 1f, footFirst: Boolean = false): LedgerFit {
        val room = WidgetRoom(width, height, words)
        return ledgerFit(room, kicker = true, lines = 2, rows = List(5) { rowDp(WIDGET_ROW, room) }, foot = 1, footFirst = footFirst)
    }

    @Test
    fun theHeadlineComesBeforeTheMoonAndTheMoonBeforeTheRows() {
        // Two cells by one: the words alone. By two: the Moon over them, and one row.
        assertEquals(LedgerFit(kicker = true, lines = 2, rows = 0, foot = false, sky = WidgetSky(null)), fit(180f, 110f))
        assertEquals(LedgerFit(kicker = true, lines = 2, rows = 1, foot = true, sky = WidgetSky(WidgetMoon.Small)), fit(180f, 215f))
        // Four cells wide the words stand beside the large Moon, which leaves the height to two rows.
        assertEquals(LedgerFit(kicker = true, lines = 2, rows = 2, foot = false, sky = WidgetSky(WidgetMoon.Large, beside = true)), fit(360f, 215f))
        // With room for it all they stand under it.
        assertEquals(LedgerFit(kicker = true, lines = 2, rows = 5, foot = true, sky = WidgetSky(WidgetMoon.Large)), fit(360f, 640f))
    }

    @Test
    fun howOldItIsComesRightAfterTheFirstLine() {
        val stale = fit(180f, 110f, footFirst = true)
        assertTrue(stale.foot)
        assertEquals(1, stale.lines)
        // A pane too low for anything else still says one thing.
        assertEquals(LedgerFit(kicker = false, lines = 1, rows = 0, foot = false, sky = WidgetSky(null)), fit(110f, 45f, footFirst = true))
    }

    @Test
    fun whatIsShownFitsAtEverySizeAndEveryTextSize() {
        for (words in listOf(1f, 1.3f, 2f)) for (width in 110..400 step 10) for (height in 60..500 step 5) {
            val room = WidgetRoom(width.toFloat(), height.toFloat(), words)
            val fit = fit(room.width, room.height, words)
            val said = fit.lines * 21f * 1.37f * words + if (fit.kicker) 13f * 1.33f * words + 2f else 0f
            val moon = fit.sky.moon?.takeIf { !fit.sky.beside }?.shows ?: 0f
            val rest = fit.rows * rowDp(WIDGET_ROW, room) + if (fit.foot) quietDp(QUIET_SP, 1, room) + 8f else 0f
            // One line is always said; whatever comes with it is whole.
            if (fit != LedgerFit(false, 1, 0, false, WidgetSky(null))) {
                assertTrue("$room $fit", moon + said + rest + 8f <= room.height + 0.01f)
            }
        }
    }

    @Test
    fun aNarrowPaneHasNoMoonBesideItsWords() {
        assertEquals(WidgetSky(WidgetMoon.Large, beside = true), skyOver(wide = 360f, high = 90f, said = 42f))
        assertEquals(WidgetSky(WidgetMoon.Large), skyOver(wide = 360f, high = 130f, said = 42f))
        assertEquals(WidgetSky(WidgetMoon.Small, beside = true), skyOver(wide = 260f, high = 60f, said = 42f))
        assertEquals(WidgetSky(null), skyOver(wide = 200f, high = 60f, said = 42f))
        assertEquals(WidgetSky(null), skyOver(wide = 360f, high = 40f, said = 42f))
    }

    // ── The Moon and the words ──

    @Test
    fun aMonthRunsThroughTheSixteenPictures() {
        fun at(share: Double) = moonIndex(MoonPhase.ofAge(share * MoonPhase.SYNODIC_DAYS))
        assertEquals(0, at(0.0))
        assertEquals(4, at(0.25))
        assertEquals(8, at(0.5))
        assertEquals(15, at(15 / 16.0))
        // The last of the month is the new Moon again, not a seventeenth picture.
        assertEquals(0, at(0.99))
    }

    @Test
    fun aQuietLineReadsAsASentence() {
        assertEquals("Needs you, 5m", quietLine(listOf("needs you", "5m", null, " "), ", ", Locale.ENGLISH))
        assertEquals("iCloud sync", quietLine(listOf("iCloud sync"), ", ", Locale.ENGLISH))
        assertEquals("", quietLine(listOf(null, ""), ", ", Locale.ENGLISH))
    }

    @Test
    fun aSavedRowsDetailIsItsTimeAndTheRest() {
        assertEquals("5m" to null, timed("5m"))
        assertEquals("now" to null, timed("now"))
        assertEquals("07:00" to "every day", timed("07:00 · every day"))
        assertEquals(null to "@writer", timed("@writer"))
        assertEquals(null to null, timed(""))
    }

    @Test
    fun onlyWhatThereIsIsCounted() {
        assertEquals(listOf("2 running", "1 ready"), counted("2 running · 0 blocked · 0 review · 1 ready", 2, 0, 0, 1))
        assertEquals(emptyList<String>(), counted("0 active · 0 failed", 0, 0))
    }

    // ── The status widgets ──

    private fun chats(vararg rows: Widgets4Row) = Widgets4Snapshot(
        Widgets4Kind.Chats, rows.toList(), mapOf(Widgets4Counts.NEEDS_YOU to rows.count { it.mark == Widgets4Mark.NeedsYou }), savedAt = 1,
    )

    private fun RemoteViews.drawn(): View = apply(context, FrameLayout(context))
    private fun View.said(id: Int) = findViewById<TextView>(id).text.toString()
    private fun View.shows(id: Int) = findViewById<View>(id).visibility == View.VISIBLE

    @Test
    fun whatNeedsTheUserIsTheHeadlineAndTheRestAreRows() {
        val snapshot = chats(
            Widgets4Row("Plan the trip", "5m", Widgets4Mark.NeedsYou, words = WORDS_NEEDS_YOU),
            Widgets4Row("Holiday photos", "3h"),
        )
        val view = Widgets4.views(context, Widgets4Kind.Chats, snapshot, stale = false, locked = false).drawn()
        assertEquals("Plan the trip", view.said(R.id.w4_title))
        assertEquals("Needs you, 5m", view.said(R.id.w4_kicker_needs))
        assertFalse(view.shows(R.id.w4_kicker))
        val second = view.findViewById<View>(R.id.w4_row2)
        assertEquals("Holiday photos", second.said(R.id.widget_row_title))
        assertEquals("3h", second.said(R.id.widget_row_time))
        assertFalse(view.shows(R.id.w4_row3))
        assertEquals("1 waiting on you", view.said(R.id.w4_footer))
    }

    @Test
    fun aPausedJobIsDarkAndTheFirstToRunIsTheNext() {
        val jobs = Widgets4Snapshot(
            Widgets4Kind.Scheduled,
            listOf(
                Widgets4Row("Morning briefing", "07:00 · every day", Widgets4Mark.Waiting),
                Widgets4Row("Week in review", "every Friday", Widgets4Mark.Plain, words = WORDS_PAUSED),
            ),
            mapOf(Widgets4Counts.ACTIVE to 1, Widgets4Counts.FAILED to 0),
        )
        val view = Widgets4.views(context, Widgets4Kind.Scheduled, jobs, stale = false, locked = false).drawn()
        assertEquals("Next, 07:00, every day", view.said(R.id.w4_kicker))
        val paused = view.findViewById<View>(R.id.w4_row2)
        assertEquals("Paused, every Friday", paused.said(R.id.widget_row_words))
        assertTrue(paused.shows(R.id.widget_row_mark))
        assertEquals("1 active", view.said(R.id.w4_footer))
    }

    @Test
    fun withAppLockOnThereAreCountsAndNoTitles() {
        val snapshot = chats(Widgets4Row("Plan the trip", "5m", Widgets4Mark.NeedsYou, words = WORDS_NEEDS_YOU))
        val view = Widgets4.views(context, Widgets4Kind.Chats, snapshot, stale = false, locked = true).drawn()
        assertEquals(context.getString(R.string.w4_locked), view.said(R.id.w4_title))
        assertEquals("Chats", view.said(R.id.w4_kicker))
        assertFalse(view.shows(R.id.w4_row2))
        assertEquals("1 waiting on you", view.said(R.id.w4_footer))
    }

    // ── Every size, every Android ──

    @Test
    fun aLauncherGetsThePaneForEverySizeItNames() {
        val asked = mutableListOf<WidgetRoom>()
        fun draw(options: Bundle) {
            asked.clear()
            drawnForEach(context, options, SizeF(180f, 110f)) { asked += it; RemoteViews(context.packageName, R.layout.widgets4_widget) }
        }
        draw(Bundle().apply { putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(170f, 200f), SizeF(350f, 90f))) })
        assertEquals(listOf(WidgetRoom(170f, 200f), WidgetRoom(350f, 90f)), asked)
        // A range, as before Android 12: on its side, then upright.
        draw(
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 170)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 350)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 90)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200)
            },
        )
        assertEquals(listOf(WidgetRoom(350f, 90f), WidgetRoom(170f, 200f)), asked)
        draw(Bundle())
        assertEquals(listOf(WidgetRoom(180f, 110f)), asked)
    }

    @Test
    @Config(sdk = [30, 35], qualifiers = "notnight")
    fun everyWidgetDrawsByDay() = drawEverything()

    @Test
    @Config(sdk = [30, 35], qualifiers = "night")
    fun everyWidgetDrawsAtNight() = drawEverything()

    private fun drawEverything() {
        val gateways = listOf("One", "Two", "Three", "Four").map { SavedGateway("https://${it.lowercase()}.example", name = it) }
        val list = GatewayList(gateways, currentUrl = gateways[1].url, primaryUrl = gateways[0].url)
        val snapshot = chats(
            Widgets4Row("Plan the trip", "5m", Widgets4Mark.NeedsYou, words = WORDS_NEEDS_YOU),
            Widgets4Row("Holiday photos", "3h", Widgets4Mark.Running, words = "lane:running"),
            Widgets4Row("Garden gate", "@writer", Widgets4Mark.Waiting, words = "lane:ready"),
        )
        val bots = Entry3BotRow.State.entries.mapIndexed { i, state -> Entry3BotRow("bot$i", "Bot $i", state) }
        val brief = ProactiveWidgetSnapshot(
            headline = "Two meetings, then a free evening",
            rows = listOf(ProactiveWidgetRow("09:30 Dentist"), ProactiveWidgetRow("Rent", "Overdue", warn = true)),
            panel = ProactivePanel("book", "Reading list", "progress", subtitle = "Chapter 12", progress = 0.64),
        )
        val board = AgentBoard("Today", listOf("The parcel comes before noon", "Rain from four"), updatedAtMillis = 1_800_000_000_000L)
        val on = AppSettings(phoneTools = true, phoneToolsOn = listOf(PhoneTool.Board.id))
        CoverWidget.views(context).drawn()
        for (width in listOf(70f, 110f, 180f, 260f, 360f)) for (height in listOf(50f, 70f, 110f, 200f, 400f)) {
            val room = WidgetRoom(width, height)
            HomeWidget.views(context, list, height, width).drawn()
            Widgets4Kind.entries.forEach { kind ->
                Widgets4.views(context, kind, snapshot, stale = true, locked = false, room = room).drawn()
                Widgets4.views(context, kind, null, stale = true, locked = false, room = room).drawn()
            }
            Entry3BotWidget.views(context, bots, staleSince = 1, room = room).drawn()
            Entry3BotWidget.views(context, emptyList(), staleSince = 0, room = room).drawn()
            AgentBoardWidgets.views(context, board, on, room).drawn()
            AgentBoardWidgets.views(context, AgentBoard(), on, room).drawn()
            ProactiveWidgets.brief(context, brief, room).drawn()
            ProactiveWidgets.panel(context, brief, room).drawn()
            ProactiveWidgets.panel(context, null, room).drawn()
        }
        assertNull(skyOver(wide = 70f, high = 400f, said = 0f).moon)
    }

    @Test
    fun aViewDrawnOverAgainKeepsNothingOfWhatItShowed() {
        // The launcher draws a new state over the views it has: rows aren't added to the ones before.
        val two = chats(Widgets4Row("Plan the trip", "5m"), Widgets4Row("Holiday photos", "3h"))
        val view = Widgets4.views(context, Widgets4Kind.Chats, two, stale = false, locked = false).drawn()
        val other = chats(Widgets4Row("Garden gate", "1h"), Widgets4Row("Dinner for six", "2h"))
        Widgets4.views(context, Widgets4Kind.Chats, other, stale = false, locked = false).reapply(context, view)
        val second = view.findViewById<FrameLayout>(R.id.w4_row2)
        assertEquals(1, second.childCount)
        assertEquals("Dinner for six", second.said(R.id.widget_row_title))
    }
}
