package dev.hermeskotlin.ui.proactive

import dev.hermeskotlin.core.approvals3.Approvals3Waiting
import dev.hermeskotlin.core.chat.ApprovalChoice
import dev.hermeskotlin.core.chat.ClarifyQuestion
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.core.proactive.ProactiveBrief
import dev.hermeskotlin.core.proactive.ProactiveBriefItem
import dev.hermeskotlin.core.proactive.ProactiveBriefJob
import dev.hermeskotlin.core.proactive.ProactiveBriefSection
import dev.hermeskotlin.core.proactive.ProactiveGoal
import dev.hermeskotlin.core.proactive.ProactiveMilestone
import dev.hermeskotlin.ui.inbox.LunaNeedsYouItem
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Today as the app puts it together, what its pages work out by themselves, and what the Inbox's Needs-you cards are made from. */
class LunaTodayLogicTest {

    private fun iso(millis: Long) = Instant.ofEpochMilli(millis).toString()

    private fun job(id: String, nextAt: String?, state: String = "scheduled", enabled: Boolean = true) =
        CronJob(id, name = "Job $id", scheduleDisplay = "every day", state = state, enabled = enabled, nextRunAt = nextAt)

    @Test
    fun comingUpIsTheRestOfTodaySoonestFirst() {
        val now = 1_766_000_000_000L
        val end = now + 6 * 3_600_000L
        val jobs = listOf(
            job("late", iso(now + 5 * 3_600_000L)),
            job("soon", iso(now + 3_600_000L)),
            job("tomorrow", iso(end + 3_600_000L)),
            job("paused", iso(now + 2 * 3_600_000L), state = "paused"),
            job("off", iso(now + 2 * 3_600_000L), enabled = false),
            job("never", null),
            job("past", iso(now - 60_000L)),
        )
        val shown = todayComingUp(jobs, now, end)
        assertEquals(listOf("soon", "late"), shown.map { it.id })
        assertEquals("Job soon", shown.first().name)
        assertEquals(1, todayComingUp(jobs, now, end, max = 1).size)
    }

    @Test
    fun theEndOfTheDayIsLaterTheSameDay() {
        val now = 1_766_000_000_000L
        val end = todayEndOfDay(now)
        assertTrue(end > now)
        assertTrue(end - now <= 24 * 3_600_000L)
    }

    // The day, put together

    /** A time on the clock of whatever zone the tests run in, on a [day] in the middle of a month. */
    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 10, day, hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val parcel = ProactiveBriefItem("A parcel", time = "9:30")
    private val meeting = ProactiveBriefItem("Sample meeting", detail = "In the small room", time = "14:00")
    private val decision = ProactiveBriefItem("A decision", time = "15:00", kind = "decision")
    private val errand = ProactiveBriefItem("An errand")
    private val trip = ProactiveBriefItem("A trip", time = "8:00", `when` = "In 3 days")

    private fun brief(writtenAt: Long? = null) = ProactiveBrief(
        headline = "A calm day",
        sections = listOf(
            ProactiveBriefSection("today", "Today", listOf(parcel, meeting, decision, errand)),
            ProactiveBriefSection("coming_up", "Coming up", listOf(trip)),
        ),
        at = writtenAt?.let { it / 1000.0 },
    )

    @Test
    fun theDayHasTheBriefsTimesAndTheJobsStillToRun() {
        val jobs = listOf(job("evening", iso(at(14, 18))), job("tomorrow", iso(at(15, 6))))
        val day = todayDay(at(14, 12), brief(at(14, 7)), jobs, emptyList())
        assertEquals(12 * 60, day.minute)
        assertEquals(listOf("Sample meeting" to 14 * 60, "Job evening" to 18 * 60), day.ahead.map { it.title to it.minute })
        assertEquals(listOf("A parcel"), day.gone.map { it.title })
        // A job runs without the user, and a decision stands first on the page whenever it is due.
        assertEquals(1, day.left)
        assertEquals(setOf(parcel, meeting), day.placed)
    }

    @Test
    fun aBriefFromTheEveningIsAboutTheDayAfter() {
        val evening = brief(at(13, 18))
        // The evening it was written it is worth reading, but its times aren't that day's.
        val thatEvening = todayDay(at(13, 20), evening, emptyList(), emptyList())
        assertEquals(evening, thatEvening.brief)
        assertTrue(thatEvening.placed.isEmpty())
        val nextMorning = todayDay(at(14, 8), evening, emptyList(), emptyList())
        assertEquals(evening, nextMorning.brief)
        assertEquals(listOf("A parcel", "Sample meeting"), nextMorning.ahead.map { it.title })
    }

    @Test
    fun aBriefOfADayGoneByIsntTodays() {
        val stale = todayDay(at(14, 8), brief(at(13, 7)), emptyList(), emptyList())
        assertNull(stale.brief)
        assertTrue(stale.ahead.isEmpty())
        // One that doesn't say when it was written is taken at its word.
        assertEquals(brief(), todayDay(at(14, 8), brief(), emptyList(), emptyList()).brief)
    }

    @Test
    fun whatHermesDidIsEachJobsNewestRunTheLastFirst() {
        fun report(job: String, run: String, at: Long, status: String = InboxRun.OK) =
            InboxRun(job = job, run = run, label = "Job $job", status = status, at = at / 1000, text = "Sample output")
        val runs = listOf(
            report("backup", "first", at(14, 2)),
            report("backup", "second", at(14, 6), InboxRun.FAILED),
            report("digest", "yesterday", at(13, 21)),
            InboxRun(job = "brief", run = "today", label = ProactiveBriefJob.NAME, at = at(14, 7) / 1000, text = """{"headline": "A calm day"}"""),
        )
        // One that ran and reported nothing, and one whose last run is its report.
        val jobs = listOf(
            CronJob("quiet", name = "Job quiet", lastRunAt = iso(at(14, 9))),
            CronJob("backup", name = "Job backup", lastRunAt = iso(at(14, 6))),
        )
        val (quiet, written, backup) = todayDay(at(14, 12), null, jobs, runs).done.also { assertEquals(3, it.size) }
        assertEquals("Job quiet", quiet.title)
        assertNull(quiet.report)
        // What the brief says heads the page already.
        assertTrue(written.isBrief)
        assertNull(written.detail)
        assertEquals("default/backup/second", backup.report)
        assertEquals("Sample output", backup.detail)
        assertTrue(backup.failed)
    }

    @Test
    fun aBriefsTimeIsAMinuteOfTheDayOrNothing() {
        assertEquals(16 * 60, briefMinute("16:00"))
        assertEquals(7 * 60 + 5, briefMinute(" 7:05 "))
        for (other in listOf(null, "", "noon", "24:00", "12:60", "9:30 PM")) assertNull(briefMinute(other), "$other")
    }

    @Test
    fun aBriefCutShortStillSaysWhatItPutFirst() {
        val cut = """{"greeting": "Good morning", "headline": "Take the \"long\" way", "summary": "Rain aft"""
        assertEquals("Take the \"long\" way", briefHeadline(cut))
        assertEquals("Take the \"long\" way", briefAsReport(cut))
        assertEquals("A quiet day.", briefHeadline("""{"summary": "A quiet day.", "sections": ["""))
        assertNull(briefHeadline("All backups finished."))
        assertNull(briefAsReport("All backups finished."))
    }

    @Test
    fun todayLeavesOutOfTheBriefWhatStandsElsewhereOnIt() {
        fun rest(placed: Set<ProactiveBriefItem>, most: Int) = briefRest(brief(), placed, most).map { it.items }
        assertEquals(listOf(listOf(errand), listOf(trip)), rest(setOf(parcel, meeting), most = 3))
        assertEquals(listOf(listOf(errand)), rest(setOf(parcel, meeting), most = 1))
        // The brief's own page has all of it but the decisions, which come first there too.
        assertEquals(listOf(listOf(parcel, meeting, errand), listOf(trip)), rest(emptySet(), most = Int.MAX_VALUE))
    }

    // The day's path

    @Test
    fun thePathRunsFromTheFirstThingOfTheDayToTheLast() {
        fun thing(minute: Int) = TodayThing("at-$minute", minute, "Sample")
        val day = TodayDay(minute = 780, ahead = listOf(thing(1_140)), done = listOf(thing(420)))
        val path = day.path()
        assertEquals(TodayPath(420, 1_140), path)
        assertEquals(0.5f, path.along(day.minute))
        assertEquals(0f, path.along(0))
        assertEquals(1f, path.along(1_439))
        // Past its last thing the day goes on, and its path with it.
        assertEquals(TodayPath(420, 1_300), day.copy(minute = 1_300).path())
        // One thing alone, or two at nearly the same time, don't say where a day starts and ends.
        val whole = TodayPath(0, 1_440, whole = true)
        assertEquals(whole, TodayDay(minute = 780, ahead = listOf(thing(1_140))).path())
        assertEquals(whole, TodayDay(minute = 780, ahead = listOf(thing(800), thing(900))).path())
    }

    @Test
    fun theMoonStandsHighestHalfwayAlongThePath() {
        val top = todayPathPoint(0.5f, width = 412f)
        assertEquals(206f, top.x, 0.01f)
        assertEquals(18f, top.y, 0.01f)
        val rise = todayPathPoint(0f, width = 412f)
        val set = todayPathPoint(1f, width = 412f)
        assertEquals(rise.y, set.y, 0.01f)
        assertEquals(412f, rise.x + set.x, 0.01f)
        assertTrue(rise.x > 0f && rise.y > top.y)
        // The same path on a page twice as wide.
        assertEquals(36f, todayPathPoint(0.5f, width = 824f).y, 0.02f)
    }

    // Goals and panels

    @Test
    fun aGoalsMoonIsAsFullAsTheGoalIsFar() {
        val goal = ProactiveGoal(id = "goal", title = "Sample goal", current = 3.0, target = 12.0)
        assertEquals(0.25f, goal.lit())
        assertEquals(1f, goal.copy(state = "done").lit())
        assertEquals(0f, goal.copy(state = "dropped").lit())
        assertEquals(0f, ProactiveGoal(title = "Not measured").lit())
        for (far in listOf(0.0, 0.25, 0.5, 0.9)) {
            val moon = goalMoon(far)
            assertEquals(far, moon.litFraction, 1e-6)
            assertTrue(moon.waxing, "At $far")
        }
        assertEquals(1.0, goalMoon(1.0).litFraction, 1e-6)
    }

    @Test
    fun aTapTicksOneMilestoneOrTakesItBack() {
        val goal = ProactiveGoal(id = "goal", title = "Sample goal", milestones = listOf(ProactiveMilestone("First", done = true), ProactiveMilestone("Second")))
        assertEquals(listOf(true, true), goal.ticked(1).milestones.map { it.done })
        assertEquals(listOf(false, false), goal.ticked(0).milestones.map { it.done })
    }

    @Test
    fun onlyColumnsOfFiguresStandAtTheirEnd() {
        val rows = listOf(listOf("nas", "412 GB", "+3%", "2026-10-04"), listOf("photos", "88 GB", "", "2026-10-05"))
        assertEquals(setOf(1, 2), figureColumns(rows))
        assertEquals(emptySet<Int>(), figureColumns(emptyList()))
    }

    // What waits for the user

    @Test
    fun anApprovalBecomesACardWithItsCommand() {
        val approval = InputRequest.Approval("a1", command = "git push origin main", description = "git push origin main", toolName = "terminal", choices = listOf(ApprovalChoice.Once, ApprovalChoice.Deny))
        val item = LunaNeedsYouItem.of(Approvals3Waiting("s1", "Fix the link", approval, profile = "coder"))!!
        assertTrue(item.approval)
        assertEquals("git push origin main", item.command)
        // The description says nothing the command doesn't.
        assertNull(item.detail)
        assertEquals("coder", item.profile)
    }

    @Test
    fun aQuestionBecomesACardWithTheQuestion() {
        val question = InputRequest.Clarify("q1", listOf(ClarifyQuestion(qid = null, question = "Which branch?")))
        val item = LunaNeedsYouItem.of(Approvals3Waiting("s2", "Release", question))!!
        assertEquals(false, item.approval)
        assertEquals("Which branch?", item.detail)
        assertNull(item.command)
        // It is answered on the card.
        assertEquals(question, item.ask)
    }

    @Test
    fun aFormOfSeveralQuestionsIsAnsweredInItsChat() {
        val first = ClarifyQuestion(qid = "a", question = "Which branch?")
        val form = InputRequest.Clarify("q2", listOf(first, ClarifyQuestion(qid = "b", question = "When?")))
        val item = LunaNeedsYouItem.of(Approvals3Waiting("s2", "Release", form))!!
        assertEquals("Which branch?", item.detail)
        assertNull(item.ask)
    }
}
