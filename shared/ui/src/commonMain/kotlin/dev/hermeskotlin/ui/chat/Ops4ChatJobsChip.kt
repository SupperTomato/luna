package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.cron.CronApi
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.cron.Ops4ChatJobLinks
import dev.hermeskotlin.core.cron.Ops4ChatJobs
import dev.hermeskotlin.core.cron.Ops4JobsChip
import dev.hermeskotlin.core.cron.Ops4JobsChipKind
import dev.hermeskotlin.core.cron.ops4Running
import dev.hermeskotlin.core.cron.problem
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.proactive.LocalProactiveChat
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.readableScheduleText
import dev.hermeskotlin.ui.sessions.shortAge
import dev.hermeskotlin.ui.sessions.shortUntil
import dev.hermeskotlin.ui.sessions.untilOf
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * The line over a chat for the scheduled jobs it made (ported from Iris's `ChatJobsChip.svelte`): a job running, a failed
 * run in the danger colour, when the next one runs, or a while after the last one ended. A tap lists them, each with
 * Run now and Pause or Resume. The jobs are read only while the chat is on screen and only for a chat that made one
 * ([Ops4ChatJobs]): once when it opens, after each scheduled-jobs tool call, when a run comes due, and every minute
 * while one runs. Nothing reads in the background.
 */
@Composable
internal fun Ops4ChatJobsChip(state: ChatState) {
    if (!LocalAppSettings.current.ops4.chatJobsChip) return
    val chat = LocalProactiveChat.current ?: return
    val chatId = state.storedSessionId ?: chat.sessionId ?: return
    val api = remember { ops4Koin<CronApi>() } ?: return
    val links = remember { ops4Koin<Ops4ChatJobLinks>() }
    // The chat's own scheduled-jobs tool calls; a reply that can't be read leaves the line as it was.
    val (made, removed) = remember(state.messages) {
        runCatching { Ops4ChatJobs.fromMessages(state.messages) }.getOrDefault(emptyList<String>() to emptySet())
    }
    var linked by remember(chat.gateway, chatId) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(chat.gateway, chatId, made, removed) {
        linked = links?.record(chatId, made, removed) ?: (made - removed)
    }
    var jobs by remember(chat.gateway, chatId) { mutableStateOf<List<CronJob>>(emptyList()) }
    var refresh by remember { mutableStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val chatIds = setOfNotNull(chatId, state.runtimeSessionId)
    LaunchedEffect(chat.gateway, linked, refresh) {
        if (linked.isEmpty()) {
            jobs = emptyList()
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val read = api.jobs(chat.gateway)
                if (read is ApiResult.Success) jobs = Ops4ChatJobs.jobsFor(read.value, linked, chatIds)
                // Read again when something in the line changes: a run comes due, or one in progress ends.
                val now = nowSeconds()
                val wait = when {
                    jobs.any { it.ops4Running(now) } -> RUNNING_POLL_MS
                    else -> jobs.mapNotNull { it.nextRunEpochSeconds }.filter { it > now }.minOrNull()
                        ?.let { ((it - now) * 1000).toLong() + DUE_SLACK_MS }?.coerceAtLeast(RUNNING_POLL_MS)
                } ?: return@repeatOnLifecycle
                delay(wait)
            }
        }
    }
    val chip = remember(jobs, refresh) { Ops4ChatJobs.chip(jobs, nowSeconds()) } ?: return
    var open by remember { mutableStateOf(false) }
    Ops4JobsChipView(chip, onClick = { open = true })
    if (open) {
        Ops4ChatJobsSheet(chip.jobs, chat.gateway, api, onDismiss = { open = false }, onChanged = { refresh++ })
    }
}

/** The line itself, drawn from what [Ops4ChatJobs.chip] decided: how the jobs stand, then how many they are. */
@Composable
internal fun Ops4JobsChipView(chip: Ops4JobsChip, onClick: () -> Unit) {
    val count = pluralStringResource(Res.plurals.ops4_jobs_count, chip.jobs.size, chip.jobs.size)
    val words = when (chip.kind) {
        Ops4JobsChipKind.Running -> "${stringResource(Res.string.ops4_jobs_running)}, $count"
        Ops4JobsChipKind.Failed -> "${stringResource(Res.string.ops4_jobs_failed)}, $count"
        Ops4JobsChipKind.Scheduled -> untilOf(chip.nextRunEpochSeconds)?.let { "$count, ${stringResource(Res.string.ops4_jobs_next, shortUntil(it))}" }
            ?: "${stringResource(Res.string.ops4_jobs_scheduled)}, $count"
        Ops4JobsChipKind.Ended -> "${stringResource(Res.string.ops4_jobs_ended)}, $count"
    }
    val state = when (chip.kind) {
        Ops4JobsChipKind.Running -> WorkState.UnderWay
        Ops4JobsChipKind.Failed -> WorkState.Failed
        Ops4JobsChipKind.Scheduled -> WorkState.Waiting
        Ops4JobsChipKind.Ended -> WorkState.Done
    }
    Ops4StatusLine(
        words,
        label = stringResource(Res.string.ops4_jobs_open),
        onClick = onClick,
        ink = Theme[colors][if (state == WorkState.Failed) danger else textSecondary],
    ) {
        WorkMoon(state, size = 12.dp, breathes = false)
    }
}

/** The chat's jobs: how each stands, with Run now and Pause or Resume; a change is sent on its button only. */
@Composable
private fun Ops4ChatJobsSheet(jobs: List<CronJob>, gateway: GatewayUrl, api: CronApi, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    LunaChatSheet(visible = true, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.ops4_jobs_title), stringResource(Res.string.ops4_jobs_subtitle))
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar().padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            for (job in jobs) {
                Ops4ChatJobRow(job, busy = busy == job.id) { action ->
                    busy = job.id
                    failure = null
                    scope.launch {
                        val result = when (action) {
                            Ops4JobAction.RunNow -> api.trigger(gateway, job.id, job.profile)
                            Ops4JobAction.Pause -> api.pause(gateway, job.id, job.profile)
                            Ops4JobAction.Resume -> api.resume(gateway, job.id, job.profile)
                        }
                        busy = null
                        if (result is ApiResult.Success) onChanged() else failure = (result as? ApiResult.Failed)?.message ?: ""
                    }
                }
            }
            failure?.let { Text(stringResource(Res.string.ops4_jobs_action_failed, it), style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
        }
    }
}

private enum class Ops4JobAction { RunNow, Pause, Resume }

/** One job on the sheet itself: its moon, its name, when it runs and how it stands, and its two keys under the words. */
@Composable
private fun Ops4ChatJobRow(job: CronJob, busy: Boolean, onAction: (Ops4JobAction) -> Unit) {
    val running = job.ops4Running(nowSeconds())
    val problem = job.problem.takeUnless { running }
    val next = if (running || problem != null || job.paused) null else untilOf(job.nextRunEpochSeconds)?.let { stringResource(Res.string.ops4_jobs_next, shortUntil(it)) }
    val schedule = job.scheduleDisplay.takeIf { it.isNotBlank() && it != "?" }?.let { readableScheduleText(it) }
    val status = when {
        running -> stringResource(Res.string.ops4_jobs_running)
        problem != null -> problem
        job.paused -> stringResource(Res.string.ops4_jobs_paused)
        job.nextRunEpochSeconds == null && job.lastRunEpochSeconds != null -> stringResource(Res.string.ops4_jobs_last, shortAge(job.lastRunEpochSeconds))
        else -> null
    }
    val state = when {
        running -> WorkState.UnderWay
        problem != null -> WorkState.Failed
        job.paused || job.nextRunEpochSeconds != null -> WorkState.Waiting
        else -> WorkState.Done
    }
    val name = lunaRowWords
    Row(Modifier.fillMaxWidth()) {
        WorkMoon(state, Modifier.padding(start = 3.dp, end = 3.dp + WorkGap, top = ((name.lineHeightDp() - WorkMoonSize) / 2).coerceAtLeast(0.dp)), breathes = false)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(job.displayName, style = name, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            listOfNotNull(schedule, next).takeIf { it.isNotEmpty() }?.let {
                Text(it.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
            status?.let {
                Text(it, style = Theme[typography][bodySmall], color = Theme[colors][if (problem != null) danger else textSecondary], maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(stringResource(Res.string.ops4_jobs_run_now), onClick = { onAction(Ops4JobAction.RunNow) }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, loading = busy)
                if (job.state != "completed") {
                    Button(
                        stringResource(if (job.paused) Res.string.ops4_jobs_resume else Res.string.ops4_jobs_pause),
                        onClick = { onAction(if (job.paused) Ops4JobAction.Resume else Ops4JobAction.Pause) },
                        variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = !busy,
                    )
                }
            }
        }
    }
}

private fun nowSeconds(): Double = Clock.System.now().toEpochMilliseconds() / 1000.0

private inline fun <reified T : Any> ops4Koin(): T? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<T>() }.getOrNull()

private const val RUNNING_POLL_MS = 60_000L
private const val DUE_SLACK_MS = 20_000L
