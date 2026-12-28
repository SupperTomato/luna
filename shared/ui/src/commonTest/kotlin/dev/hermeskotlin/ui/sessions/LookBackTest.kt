package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.insights.Ops4DayDigest
import dev.hermeskotlin.core.insights.Ops4DayReplay
import dev.hermeskotlin.core.insights.Ops4ReplayHour
import dev.hermeskotlin.core.insights.Ops4ReplayItem
import dev.hermeskotlin.core.insights.Ops4ReplayKind
import dev.hermeskotlin.core.insights.YearRecap5
import dev.hermeskotlin.core.insights.YearRecap5Top
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the day's replay and the year's recap are laid out by. */
class LookBackTest {
    private val top = YearRecap5Top("example", 10, 50)

    private fun recap(tokens: Long = 0, sessions: Int = 0, activeDays: Int = 0, model: YearRecap5Top? = null, tool: YearRecap5Top? = null, skill: YearRecap5Top? = null) = YearRecap5(
        firstDay = 20_443,
        lastDay = 20_807,
        tokens = tokens,
        cacheReadTokens = 0,
        sessions = sessions,
        apiCalls = 0,
        toolCalls = 0,
        cost = 0.0,
        activeDays = activeDays,
        bestStreak = 0,
        peakDay = null,
        peakDayTokens = 0,
        firstActiveDay = null,
        days = emptyList(),
        topModel = model,
        topTool = tool,
        topSkill = skill,
    )

    @Test
    fun theYearHasAPageForEachThingThereIsToSay() {
        assertEquals(YearThought.entries.toList(), yearThoughts(recap(tokens = 1, sessions = 1, activeDays = 1, model = top, tool = top, skill = top)))
        assertEquals(listOf(YearThought.Chats, YearThought.Tools, YearThought.Picture), yearThoughts(recap(sessions = 1, skill = top)))
        assertEquals(listOf(YearThought.Picture), yearThoughts(recap()))
    }

    @Test
    fun aYearFromTheMiddleOfAMonthTouchesThirteen() {
        // 2025-12-21 to 2026-12-20.
        val months = yearMonths(firstDay = 20_443, count = 365)
        assertEquals(listOf(12) + (1..12), months.map { it.month })
        assertEquals(YearMonth(month = 12, firstDate = 21, days = 0..10), months[0])
        assertEquals(YearMonth(month = 1, firstDate = 1, days = 11..41), months[1])
        assertEquals(YearMonth(month = 12, firstDate = 1, days = 345..364), months.last())
        assertEquals((0..364).toList(), months.flatMap { it.days })
    }

    @Test
    fun aCalendarYearHasTwelve() {
        val months = yearMonths(firstDay = 20_454, count = 365)
        assertEquals((1..12).toList(), months.map { it.month })
        assertTrue(months.all { it.firstDate == 1 })
    }

    @Test
    fun theMoonsWayIsAnArcFromEndToEnd() {
        val arc = MoonArc(width = 240f, rise = 60f)
        assertEquals(150f, arc.radius, 0.01f)
        for ((place, x, y) in listOf(Triple(0f, 0f, 60f), Triple(0.5f, 120f, 0f), Triple(1f, 240f, 60f))) {
            assertEquals(x, arc.at(place).x, 0.01f)
            assertEquals(y, arc.at(place).y, 0.01f)
        }
    }

    @Test
    fun aPlaceOnTheArcIsFoundAgainByHowFarAcrossItIs() {
        val arc = MoonArc(width = 240f, rise = 60f)
        for (step in 0..24) assertEquals(step / 24f, arc.placeAt(arc.at(step / 24f).x), 0.001f)
        // A finger past an end is at that end.
        assertEquals(0f, arc.placeAt(-60f))
        assertEquals(1f, arc.placeAt(400f))
    }

    @Test
    fun theLedgerTellsTheDayFromItsFirstHour() {
        fun item(at: Double, title: String) = Ops4ReplayItem(at, title, Ops4ReplayKind.ChatActive)
        val replay = Ops4DayReplay(
            endEpochSeconds = 4 * 3_600.0,
            hours = List(4) { Ops4ReplayHour(it * 3_600.0, active = 0, started = 0, cronRuns = 0, failures = 0) },
            items = listOf(item(7_300.0, "fourth"), item(60.0, "first"), item(7_200.0, "third"), item(3_500.0, "second")),
            digest = Ops4DayDigest(chats = 4, chatsStarted = 0, tokensToday = null, costToday = null, cronRuns = 0, failures = 0, kanbanDone = null, kanbanRunning = null, busiestHour = null),
        )
        val lines = replayLines(replay)
        assertEquals(listOf(0 to "first", 0 to "second", 2 to "third", 2 to "fourth"), lines.map { it.hour to it.item.title })
        // An hour without a line of its own brings up what came next, and one after the last line that line.
        assertEquals(listOf(0, 2, 2, 3), (0..3).map { replayLineAt(lines, it) })
        assertEquals(0, replayLineAt(emptyList(), 2))
    }

    @Test
    fun scrollingTheLedgerReachesBothEndsOfTheDay() {
        // 20 lines, five of them in view.
        val read = (0..15).map { first -> lineInView(first, first + 4, count = 20) }
        assertEquals(0, read.first())
        assertEquals(19, read.last())
        assertEquals(read.sorted(), read)
        // All of them in view: there is nothing to scroll.
        assertEquals(0, lineInView(0, 4, count = 5))
    }
}
