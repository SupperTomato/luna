package dev.hermeskotlin.ui.proactive

import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.cron.problem
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.core.proactive.ProactiveBrief
import dev.hermeskotlin.core.proactive.ProactiveBriefItem
import dev.hermeskotlin.core.proactive.ProactiveBriefJob
import dev.hermeskotlin.core.proactive.parseProactiveBrief
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.inbox.rowPreview
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

/*
 * What Today knows of the day, put together from what the app has at hand: the brief's timed items, the gateway's jobs
 * and the Inbox's reports. Plain functions, for the path, the lists and the words that show it.
 */

/** One thing of today, at a [minute] of the local day. */
internal data class TodayThing(
    val id: String,
    val minute: Int,
    val title: String,
    /** What is said of it under its title. */
    val detail: String? = null,
    /** The item of the brief it is, the user's own; null for a job, which Hermes sees to by itself. */
    val item: ProactiveBriefItem? = null,
    /** How often its job runs, while that is still to come. */
    val schedule: String? = null,
    val failed: Boolean = false,
    /** Its report in the Inbox ([InboxRun.key]), where there is one to read. */
    val report: String? = null,
    /** It is the daily brief being written, which has a page of its own. */
    val isBrief: Boolean = false,
)

/** Today at a [minute] of the local day. */
internal data class TodayDay(
    val minute: Int,
    /** What the brief says of today; null without one, or while the last one is about a day gone by. */
    val brief: ProactiveBrief? = null,
    /** Still to come, soonest first. */
    val ahead: List<TodayThing> = emptyList(),
    /** What Hermes did, the last first. */
    val done: List<TodayThing> = emptyList(),
    /** The brief's things whose time has passed. */
    val gone: List<TodayThing> = emptyList(),
) {
    /** How many things are left for the user; a job runs without them. */
    val left: Int get() = ahead.count { it.item != null }

    /** The brief's items that have their place on the day's path. */
    val placed: Set<ProactiveBriefItem> get() = (ahead + gone).mapNotNullTo(HashSet()) { it.item }
}

/**
 * Today as the app knows it at [nowMillis]. [runs] are the Inbox's reports, called what [nameOf] says; a job of [jobs]
 * that ran without one is listed by its last run. A job that ran many times is there once, with its newest run.
 */
internal fun todayDay(
    nowMillis: Long,
    brief: ProactiveBrief?,
    jobs: List<CronJob>,
    runs: List<InboxRun>,
    nameOf: (InboxRun) -> String = { it.title },
): TodayDay {
    val now = localMoment(nowMillis)
    val timed = brief?.takeIf { it.day(now.epochDay) == now.epochDay }?.timedItems().orEmpty()
    val coming = todayComingUp(jobs, nowMillis, todayEndOfDay(nowMillis))
        .map { TodayThing("job/${it.id}", localMoment((it.at * 1000).toLong()).ofDay, it.name, schedule = it.schedule) }
    val reported = runs.filter { localMoment(it.at * 1000).epochDay == now.epochDay }.sortedByDescending { it.at }.distinctBy { it.bot to it.job }
    val seen = reported.mapTo(HashSet()) { it.job }
    val done = reported.map { run ->
        val isBrief = ProactiveBriefJob.isBrief(run.title)
        // What the brief says heads the page already.
        TodayThing(run.key, localMoment(run.at * 1000).ofDay, nameOf(run), if (isBrief) null else run.rowPreview(), failed = run.failed, report = run.key, isBrief = isBrief)
    } + jobs.mapNotNull { job ->
        val at = job.lastRunEpochSeconds?.takeIf { job.id !in seen }?.let { localMoment((it * 1000).toLong()) }?.takeIf { it.epochDay == now.epochDay }
        at?.let { TodayThing("job/${job.id}", it.ofDay, job.displayName, job.problem, failed = job.problem != null, isBrief = ProactiveBriefJob.isBrief(job.name)) }
    }
    return TodayDay(
        minute = now.ofDay,
        brief = brief?.takeIf { it.isFresh(now.epochDay) },
        ahead = (timed.filter { it.minute >= now.ofDay } + coming).sortedBy { it.minute },
        done = done.sortedByDescending { it.minute }.take(DONE_SHOWN),
        gone = timed.filter { it.minute < now.ofDay },
    )
}

/** What of the day so far is worth a line on the page: the rest is in the Inbox and in Activity. */
private const val DONE_SHOWN = 4

private val LocalMoment.ofDay: Int get() = hour * 60 + minute

/**
 * The local day this brief is about ([LocalMoment.epochDay]): the one it was written on, or from the evening on the next,
 * which the brief's job is told to look ahead to by then. [today] where it doesn't say when it was written.
 */
private fun ProactiveBrief.day(today: Long): Long {
    val written = at?.let { localMoment((it * 1000).toLong()) } ?: return today
    return if (written.hour >= LOOKS_AHEAD_FROM) written.epochDay + 1 else written.epochDay
}

/** Whether what this brief says still holds: it was written today, or last evening about today. */
private fun ProactiveBrief.isFresh(today: Long): Boolean =
    day(today) == today || at?.let { localMoment((it * 1000).toLong()).epochDay } == today

private const val LOOKS_AHEAD_FROM = 17

/** This brief's items with a time of the day it is about, but for the decisions, which stand first on the page anyway. */
private fun ProactiveBrief.timedItems(): List<TodayThing> = sections.flatMap { section ->
    section.items.mapIndexedNotNull { i, item ->
        val minute = briefMinute(item.time)?.takeIf { !item.decision && (item.`when` == null || section.id == "today") }
        minute?.let { TodayThing("brief/${section.id}/$i", it, item.title, item.detail, item) }
    }
}

/** A brief item's "16:00" as a minute of the day; null for anything that isn't a time on a 24-hour clock. */
internal fun briefMinute(time: String?): Int? {
    val (hour, minute) = ClockTime.matchEntire(time.orEmpty().trim())?.destructured ?: return null
    return (hour.toInt() * 60 + minute.toInt()).takeIf { hour.toInt() < 24 && minute.toInt() < 60 }
}

private val ClockTime = Regex("(\\d{1,2}):(\\d{2})")

/**
 * What the brief job's [answer] says first: its headline, else its summary. Found by its name rather than parsed, as a
 * list of reports holds only the start of each. Null where it isn't there.
 */
internal fun briefHeadline(answer: String): String? = listOf("headline", "summary").firstNotNullOfOrNull { key ->
    val said = Regex("\"$key\"\\s*:\\s*(\"(?:[^\"\\\\]|\\\\.)*\")").find(answer)?.groupValues?.get(1)
    said?.let { runCatching { (Json.parseToJsonElement(it) as? JsonPrimitive)?.content }.getOrNull() }?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * The brief job's [answer] as Markdown to read, where the Inbox opens it as a report: Today draws the brief from its JSON,
 * a report has the words in it. Of an answer that was cut short it is what it says first; null for one that isn't a brief.
 */
internal fun briefAsReport(answer: String): String? {
    val brief = parseProactiveBrief(answer) ?: return briefHeadline(answer)
    return buildList {
        brief.headline?.let { add("## $it") }
        brief.summary?.let { add(it) }
        for (section in brief.sections) {
            add("### ${section.title}")
            add(section.items.joinToString("\n") { it.asListItem() })
        }
    }.joinToString("\n\n")
}

/** This item in a list: its time and what it is, and under it, a line each, when it is due, what is said of it and what Hermes would do. */
private fun ProactiveBriefItem.asListItem(): String =
    (listOf("- **${listOfNotNull(time, title).joinToString(" ")}**") + listOfNotNull(`when`, detail, action).map { "  $it" }).joinToString("\n")

/** The stretch of the day its path covers, in minutes from midnight; the [whole] day where nothing says when it starts and ends. */
internal data class TodayPath(val from: Int, val to: Int, val whole: Boolean = false) {
    /** How far along the path [minute] is, from 0 to 1. */
    fun along(minute: Int): Float = ((minute - from).toFloat() / (to - from)).coerceIn(0f, 1f)
}

/** The path from the first thing of the day to the last, or to where the day is by now. */
internal fun TodayDay.path(): TodayPath {
    val times = (gone + done + ahead).map { it.minute }
    val from = minOf(minute, times.minOrNull() ?: minute)
    val to = maxOf(minute, times.maxOrNull() ?: minute)
    // One thing alone, or a few at nearly the same time, are points in a day rather than its ends.
    return if (times.size < 2 || to - from < LEAST_PATH) TodayPath(0, MINUTES_OF_DAY, whole = true) else TodayPath(from, to)
}

private const val MINUTES_OF_DAY = 24 * 60
private const val LEAST_PATH = 4 * 60
