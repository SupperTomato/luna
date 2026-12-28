package dev.hermeskotlin.ui.apiserver

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.apiserver.ApiServerJob
import dev.hermeskotlin.core.apiserver.ApiServerJobAction
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Zap
import dev.hermeskotlin.ui.admin.AdminHint
import dev.hermeskotlin.ui.admin.AdminLoadError
import dev.hermeskotlin.ui.admin.AdminNotice
import dev.hermeskotlin.ui.admin.AdminRow
import dev.hermeskotlin.ui.admin.AdminRowsLoading
import dev.hermeskotlin.ui.admin.AdminScaffold
import dev.hermeskotlin.ui.admin.AdminSheet
import dev.hermeskotlin.ui.admin.AdminSheetKey
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import kotlin.time.Clock
import kotlin.time.Instant
import org.jetbrains.compose.resources.stringResource

/* The page of the server's scheduled jobs, and how a next run is said. */

/** The server's jobs, each with its world, its state in words and its next run; what can be done with one is in its sheet. */
@Composable
internal fun ApiServerJobsPage(ui: ApiServerPageUi, actions: ApiServerPageActions, onBack: () -> Unit) {
    val jobs = ui.jobs
    LaunchedEffect(Unit) { if (jobs !is ApiServerLoad.Ready) actions.loadJobs() }
    var picked by remember { mutableStateOf<String?>(null) }
    AdminScaffold(stringResource(Res.string.port4_polish9_api_jobs_heading), onBack, subtitle = ui.title, loading = jobs is ApiServerLoad.Loading, onRefresh = actions::loadJobs) {
        when (jobs) {
            ApiServerLoad.Loading -> AdminRowsLoading(rows = 3)
            is ApiServerLoad.Failed -> AdminLoadError(AdminNotice(raw = stringResource(Res.string.port4_endpoints4_api_jobs_failed, jobs.message), error = true), actions::loadJobs)
            is ApiServerLoad.Ready -> LunaGroup(title = null, flat = true) {
                if (jobs.value.isEmpty()) AdminHint(stringResource(Res.string.port4_endpoints4_api_jobs_empty))
                for (job in jobs.value) {
                    AdminRow(
                        job.name, jobState(job), more = job.nextRunAt?.takeIf { job.enabled }?.let { nextRunText(it) }, seed = job.name, state = jobMark(job),
                        end = if (ui.busyJob == job.id) { { Spinner(Modifier.size(18.dp)) } } else null, onClick = { picked = job.id },
                    )
                }
            }
        }
    }
    AdminSheet(
        (jobs as? ApiServerLoad.Ready)?.value?.firstOrNull { it.id == picked }, onDismiss = { picked = null },
        keys = { job ->
            AdminSheetKey(stringResource(Res.string.port4_endpoints4_api_job_run), enabled = ui.busyJob == null, icon = Glyphs.Zap, onClick = {
                picked = null
                actions.jobAction(job, ApiServerJobAction.Run)
            })
        },
    ) { job ->
        LunaSheetTitle(job.name, listOfNotNull(jobState(job), job.nextRunAt?.takeIf { job.enabled }?.let { nextRunText(it) }).joinToString("\n"), leading = { World(job.name, size = 44.dp, mark = jobMark(job)) })
        // One thing at a time: while the server does something with one job, the others wait.
        if (ui.busyJob == null) {
            val action = if (job.enabled) ApiServerJobAction.Pause else ApiServerJobAction.Resume
            SheetAction(
                stringResource(if (job.enabled) Res.string.port4_endpoints4_api_job_pause else Res.string.port4_endpoints4_api_job_resume), if (job.enabled) Glyphs.Pause else Glyphs.Play,
                onClick = {
                    picked = null
                    actions.jobAction(job, action)
                },
            )
        }
    }
}

/** Active or paused, and when it runs. */
@Composable
private fun jobState(job: ApiServerJob): String =
    listOf(stringResource(if (job.enabled) Res.string.port4_polish9_api_job_active else Res.string.port4_endpoints4_api_job_paused), job.schedule).filter { it.isNotBlank() }.joinToString(", ")

private fun jobMark(job: ApiServerJob): WorldMark = if (job.enabled) WorldMark(1f, PhaseTone.Lit) else WorldMark(0f, PhaseTone.Quiet)

/** The next run in the device's time: "Next run tomorrow at 08:00" when it's near, with the date otherwise. */
@Composable
private fun nextRunText(iso: String): String {
    val today = stringResource(Res.string.port4_polish9_api_next_today)
    val tomorrow = stringResource(Res.string.port4_polish9_api_next_tomorrow)
    val on = stringResource(Res.string.port4_polish9_api_next_on)
    val use24 = uses24HourClock()
    val at = runCatching { Instant.parse(iso).toEpochMilliseconds() }.getOrNull()
        ?: return stringResource(Res.string.port4_endpoints4_api_job_next, apiServerTime(iso))
    return apiServerNextRun(localMoment(at), localMoment(Clock.System.now().toEpochMilliseconds()), use24, NextRunWords(today, tomorrow, on))
}

/** The patterns [apiServerNextRun] fills: today's and tomorrow's take the clock; [on] the day (a weekday or a date) and the clock. */
internal class NextRunWords(val today: String, val tomorrow: String, val on: String)

/** [at] as the next run seen from [now]: today, tomorrow, a weekday within the week, or the date (with its year when not this one's). */
internal fun apiServerNextRun(at: LocalMoment, now: LocalMoment, use24Hour: Boolean, words: NextRunWords, time: TimeWords = TimeWords.current): String {
    val clock = clockTime(at, use24Hour, time)
    val date = fill(time.monthDay, time.monthsShort[at.month - 1], at.day)
    return when (at.epochDay - now.epochDay) {
        0L -> fill(words.today, clock)
        1L -> fill(words.tomorrow, clock)
        in 2L..6L -> fill(words.on, time.weekdays[at.dayOfWeek - 1], clock)
        else -> fill(words.on, if (at.year == now.year) date else fill(time.withYear, date, at.year), clock)
    }
}
