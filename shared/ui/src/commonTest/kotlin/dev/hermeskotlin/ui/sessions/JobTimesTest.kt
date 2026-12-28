package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When a job runs, read from the words of its schedule, and how the Scheduled page says a time. */
class JobTimesTest {
    // A Thursday morning.
    private val now = LocalMoment(epochDay = 20_517, year = 2026, month = 3, day = 5, dayOfWeek = 4, hour = 10, minute = 15)
    private val friday = LocalMoment(epochDay = 20_518, year = 2026, month = 3, day = 6, dayOfWeek = 5, hour = 9, minute = 0)
    private val sunday = LocalMoment(epochDay = 20_520, year = 2026, month = 3, day = 8, dayOfWeek = 7, hour = 3, minute = 0)
    private val later = LocalMoment(epochDay = 20_537, year = 2026, month = 3, day = 25, dayOfWeek = 3, hour = 9, minute = 0)
    private val nextYear = LocalMoment(epochDay = 20_820, year = 2027, month = 1, day = 2, dayOfWeek = 6, hour = 9, minute = 0)
    private val words = TimeWords()

    @Test
    fun spansAreReadInMinutes() {
        assertEquals(JobTimes.Every(30), readTimes("every 30m"))
        assertEquals(JobTimes.Every(120), readTimes("every 2 hours"))
        assertEquals(JobTimes.Every(1_440), readTimes(" Every  1d "))
        assertEquals(JobTimes.After(120), readTimes("in 2h"))
        assertEquals(JobTimes.After(30), readTimes("30m"))
        assertNull(readTimes("every 0m"))
    }

    @Test
    fun cronLinesAreReadFieldByField() {
        assertEquals(JobTimes.Clock(listOf(0), listOf(9)), readTimes("0 9 * * *"))
        assertEquals(JobTimes.Clock(listOf(0), listOf(9), weekdays = listOf(1, 2, 3, 4, 5)), readTimes("0 9 * * 1-5"))
        assertEquals(JobTimes.Clock(listOf(0, 15, 30, 45), listOf(9, 10)), readTimes("*/15 9-10 * * *"))
        assertEquals(JobTimes.Clock(listOf(5), listOf(8, 20), days = listOf(1, 15), months = listOf(6)), readTimes("5 20,8 1,15 6 *"))
        // Sunday has two numbers.
        assertEquals(JobTimes.Clock(listOf(0), listOf(9), weekdays = listOf(0)), readTimes("0 9 * * 7"))
    }

    @Test
    fun namedDaysAndDatesAreRead() {
        assertEquals(JobTimes.Clock(listOf(0), listOf(9), weekdays = listOf(1)), readTimes("every monday 9am"))
        assertEquals(JobTimes.Clock(listOf(30), listOf(18), weekdays = listOf(1, 2, 3, 4, 5)), readTimes("every weekday at 18:30"))
        assertEquals(JobTimes.Clock(listOf(0), listOf(0)), readTimes("every day 12am"))
        assertEquals(JobTimes.Once(20_518, 14 * 60 + 5), readTimes("2026-03-06T14:05"))
    }

    @Test
    fun whatOnlyTheGatewayCanTellIsLeftToIt() {
        for (schedule in listOf("", "when the tide turns", "0 9 * *", "61 * * * *", "0 25 * * *", "0 9 31-1 * *", "every other day", "every monday", "2026-02-30 09:00")) {
            assertNull(readTimes(schedule), schedule)
        }
    }

    @Test
    fun theNextRunsFollowTheSchedule() {
        assertEquals(listOf("20517 10:45", "20517 11:15", "20517 11:45"), next("every 30m"))
        assertEquals(listOf("20518 09:00", "20519 09:00", "20520 09:00"), next("0 9 * * *"))
        assertEquals(listOf("20517 18:00", "20518 09:00", "20518 18:00"), next("0 9,18 * * *"))
        // Friday, then over the weekend.
        assertEquals(listOf("20518 09:00", "20521 09:00", "20522 09:00"), next("0 9 * * 1-5"))
        // With a day of the month and a weekday both named, cron takes either: Monday the 9th, the 10th, Monday the 16th.
        assertEquals(listOf("20521 09:00", "20522 09:00", "20528 09:00"), next("0 9 10 * 1"))
        assertEquals("21243 00:00", next("0 0 29 2 *").first())
    }

    @Test
    fun whatRunsOnceHasOneRunAndNoneOnceItHasPassed() {
        assertEquals(listOf("20517 11:15"), next("in 1h"))
        assertEquals(listOf("20517 10:16"), next("2026-03-05 10:16"))
        assertEquals(emptyList(), next("2026-03-05 10:15"))
        assertEquals(emptyList(), next("0 9 31 2 *"))
    }

    @Test
    fun aRunPastMidnightIsOnTheNextDay() {
        val runs = JobTimes.Every(600).nextRuns(now)
        assertEquals(LocalMoment(epochDay = 20_518, year = 2026, month = 3, day = 6, dayOfWeek = 5, hour = 6, minute = 15), runs[1])
    }

    @Test
    fun theWeekHasEachJobOnTheDaysItRuns() {
        val jobs = listOf(
            CronJob("daily", scheduleDisplay = "0 9 * * *"),
            CronJob("sundays", scheduleDisplay = "0 3 * * 0"),
            CronJob("alternate", scheduleDisplay = "every 2d", nextRunAt = "2026-03-07T08:00:00+00:00"),
            // Read by the gateway alone: only the run it names is known.
            CronJob("tide", scheduleDisplay = "when the tide turns", nextRunAt = "2026-03-08T08:00:00+00:00"),
            CronJob("off", scheduleDisplay = "0 9 * * *", state = "paused"),
            CronJob("done", scheduleDisplay = "0 9 * * *", state = "completed"),
        )
        val week = jobWeek(jobs, today = 20_517) { inZone("UTC", it) }.map { day -> day.map { it.id } }
        assertEquals(
            listOf(
                listOf("daily"),
                listOf("daily"),
                listOf("daily", "alternate"),
                listOf("daily", "sundays", "tide"),
                listOf("daily", "alternate"),
                listOf("daily"),
                listOf("daily", "alternate"),
            ),
            week,
        )
    }

    @Test
    fun theWeeksDaysAreThisDevicesWhereverTheGatewayIs() {
        val jobs = listOf(
            // Ten in the evening there is seven in the morning here, on the day after.
            CronJob("away", scheduleDisplay = "0 22 * * 5", nextRunAt = "2026-03-06T22:00:00+00:00"),
            // Read by a time zone of its own, which is this one.
            CronJob("home", scheduleDisplay = "0 22 * * 5", nextRunAt = "2026-03-06T13:00:00+00:00", timezone = "Asia/Tokyo"),
        )
        val week = jobWeek(jobs, today = 20_517) { inZone("Asia/Tokyo", it) }
        fun daysOf(id: String) = week.indices.filter { day -> week[day].any { it.id == id } }
        assertEquals(listOf(2), daysOf("away"))
        assertEquals(listOf(1), daysOf("home"))
    }

    @Test
    fun aJobSavedAsItIsGoesOnFromTheRunTheGatewayHasPlanned() {
        val job = CronJob("tides", scheduleDisplay = "every 120m", nextRunAt = "2026-03-05T10:40:00+00:00")
        assertEquals(listOf("20517 10:40", "20517 12:40", "20517 14:40"), form("every 120m", job))
        // Another schedule counts from the moment it is saved, and so does a new job's.
        assertEquals(listOf("20517 10:45", "20517 11:15", "20517 11:45"), form("every 30m", job))
        val fromHere = listOf("20517 12:15", "20517 14:15", "20517 16:15")
        assertEquals(fromHere, form("every 120m", job = null))
        // A paused job starts anew when it goes on, and a run that is due already isn't one to come.
        assertEquals(fromHere, form("every 120m", job.copy(state = "paused")))
        assertEquals(fromHere, form("every 120m", job.copy(nextRunAt = "2026-03-05T10:10:00+00:00")))
    }

    @Test
    fun whereTheWordsDoNotTellThePlannedRunStandsAlone() {
        val once = CronJob("once", scheduleDisplay = "once at 2026-03-08 08:00", nextRunAt = "2026-03-08T08:00:00+00:00")
        assertEquals(listOf("20520 08:00"), form("", once))
        val tide = CronJob("tide", scheduleDisplay = "when the tide turns", nextRunAt = "2026-03-08T08:00:00+00:00")
        assertEquals(listOf("20520 08:00"), form("when the tide turns", tide))
        assertEquals(emptyList(), form("when the moon rises", tide))
        // Asked for by hand, out of its turn.
        val byHand = CronJob("daily", scheduleDisplay = "0 9 * * *", nextRunAt = "2026-03-05T10:16:00+00:00")
        assertEquals(listOf("20517 10:16"), form("0 9 * * *", byHand))
    }

    @Test
    fun theFormReadsTheWordsByTheGatewaysClockAndSaysThemByThisOne() {
        // Nine in the evening there is six in the morning here, so that Friday's run is on a Saturday.
        val job = CronJob("tides", scheduleDisplay = "0 21 * * 1-5", nextRunAt = "2026-03-05T21:00:00+00:00")
        assertEquals(listOf("20518 06:00", "20519 06:00", "20522 06:00"), form("0 21 * * 1-5", job, here = "Asia/Tokyo"))
        // Any planned run tells the gateway's clock, so another schedule and a new job go by it too.
        val anHourSooner = listOf("20518 05:00", "20519 05:00", "20520 05:00")
        assertEquals(anHourSooner, form("0 20 * * *", job, here = "Asia/Tokyo"))
        assertEquals(anHourSooner, form("0 20 * * *", job = null, jobs = listOf(job), here = "Asia/Tokyo"))
        // A time zone of its own is the clock of both, the words and what is said.
        assertEquals(listOf("20517 20:00", "20518 20:00", "20519 20:00"), form("0 20 * * *", job, zone = "Asia/Tokyo", here = "Asia/Tokyo"))
    }

    @Test
    fun howFarOffARunIsHasOneUnit() {
        assertTrue(untilRun(now, now, seconds = 20.0).now)
        assertEquals(Age(25, AgeUnit.Minute), untilRun(now, now, seconds = 25 * 60.0))
        assertEquals(Age(23, AgeUnit.Hour), untilRun(friday, now, seconds = 22.75 * 3_600))
        assertEquals(Age(3, AgeUnit.Day), untilRun(sunday, now, seconds = 64.75 * 3_600))
    }

    @Test
    fun aMomentIsSaidByItsDay() {
        val patterns = DayPatterns(today = "Today at %1\$s", tomorrow = "Tomorrow at %1\$s", yesterday = "Yesterday at %1\$s", on = "%1\$s at %2\$s")
        fun said(at: LocalMoment, from: LocalMoment = now, use24Hour: Boolean = true) = dayAndClock(at, from, use24Hour, patterns, words)
        assertEquals("Today at 10:15", said(now))
        assertEquals("Today at 10:15 AM", said(now, use24Hour = false))
        assertEquals("Tomorrow at 09:00", said(friday))
        assertEquals("Yesterday at 10:15", said(now, from = friday))
        assertEquals("Sunday at 03:00", said(sunday))
        assertEquals("Mar 25 at 09:00", said(later))
        assertEquals("Jan 2, 2027 at 09:00", said(nextYear))
    }

    @Test
    fun aRowAndAColumnSayADayInAWord() {
        assertEquals("09:00", rowTime(friday, now, byTheClock = true, use24Hour = true, words = words))
        assertEquals("Fri", rowTime(friday, now, byTheClock = false, use24Hour = true, words = words))
        assertEquals("10:15", rowTime(now, now, byTheClock = false, use24Hour = true, words = words))
        assertEquals("Mar 25", rowTime(later, now, byTheClock = false, use24Hour = true, words = words))
        assertEquals(listOf("Today", "Tomorrow", "Sun", "Mar 25"), listOf(now, friday, sunday, later).map { runDay(it, now, tomorrow = "Tomorrow", words = words) })
    }

    private fun next(schedule: String): List<String> = readTimes(schedule)?.nextRuns(now).orEmpty().map(::dayAndTime)

    /** What the job form tells when it is [now] in UTC, by the clock of the zone [here]. */
    private fun form(
        schedule: String,
        job: CronJob?,
        jobs: List<CronJob> = listOfNotNull(job),
        zone: String = "",
        here: String = "UTC",
    ): List<String> = formRuns(schedule, zone, job, jobs, nowMillis = 1_772_705_700_000) { inZone(here, it) }.map(::dayAndTime)

    private fun inZone(zone: String, epochMillis: Long): LocalMoment = assertNotNull(momentIn(zone, epochMillis))

    private fun dayAndTime(at: LocalMoment): String = "${at.epochDay} ${clockTime(at, use24Hour = true, words = words)}"
}
