package dev.hermeskotlin.ui.composer3

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.AppLink
import dev.hermeskotlin.core.chat.ChatLinks
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.DraftStart
import dev.hermeskotlin.core.composer3.Composer3Jobs
import dev.hermeskotlin.core.composer3.Composer3Reading
import dev.hermeskotlin.core.composer3.composer3Changed
import dev.hermeskotlin.core.composer3.composer3WatchedThing
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger as dangerColor
import dev.hermeskotlin.designsystem.icons.Binoculars
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.chat.WordKey
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.SubpageHeader
import dev.hermeskotlin.ui.sessions.readableScheduleText
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.LunaLinkRow
import dev.hermeskotlin.ui.settings.LunaRowInset
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** What the Scheduled page's composer3 parts act on: the gateway, and the bot whose Routines these are (if any). */
private fun koinJobs(): Composer3Jobs? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Composer3Jobs>() }.getOrNull()

private fun koinLinks(): ChatLinks? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ChatLinks>() }.getOrNull()

/** The words that hand a description to Hermes's cron tool (sorsama/coma's Automate box, MIT). */
internal fun composer3DescribePrompt(description: String): String =
    "Set this up as a scheduled job with your cron tool: ${description.trim()}"

/**
 * Over the Scheduled list (and a bot's Routines): a line to describe an automation on, handed to Hermes in a chat that
 * shows the words before they go, and the way to the Watchers page. What it does and costs is said once there is
 * something to send, by the key that sends it.
 */
@Composable
fun Composer3ScheduledExtras(botProfile: String?, onWatchers: (() -> Unit)?) {
    val links = remember { koinLinks() } ?: return
    val field = remember { TextFieldState() }
    Column(Modifier.widthIn(max = PAGE_MOST).fillMaxWidth().padding(horizontal = PageCardSide, vertical = 4.dp)) {
        TextField(field, Modifier.fillMaxWidth(), placeholder = stringResource(Res.string.composer3_describe_hint), singleLine = false, maxLines = 4)
        if (field.text.isNotBlank()) {
            Text(
                stringResource(Res.string.composer3_describe_detail),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                modifier = Modifier.padding(horizontal = LunaRowInset, vertical = 10.dp),
            )
            Button(
                stringResource(Res.string.composer3_describe_send),
                onClick = {
                    val words = field.text.toString().trim()
                    if (words.isEmpty()) return@Button
                    val prompt = composer3DescribePrompt(words)
                    if (botProfile != null) links.shareToBot(botProfile, ComposeDraft(text = prompt, start = DraftStart.Typing))
                    // A new chat that shows the words and sends them only on the user's Send.
                    else links.newChatFromLink(AppLink.NewChatWith(text = prompt, profile = null, title = null, send = true))
                    field.clearText()
                },
                modifier = Modifier.padding(start = LunaRowInset, end = LunaRowInset, bottom = 8.dp).heightIn(min = MinTouchTarget),
                // The page's own lit key is the one that writes a job by hand.
                variant = ButtonVariant.Secondary,
            )
        }
        if (onWatchers != null) {
            LunaLinkRow(stringResource(Res.string.composer3_watchers_title), stringResource(Res.string.moon_composer_tools_watch), Glyphs.Binoculars, onWatchers)
        }
    }
}

/** How wide a page of short lines gets on a desktop. */
private val PAGE_MOST = 640.dp

/**
 * Watchers: the gateway's "Watch: …" jobs, each a small ledger under the name of what it watches: when it was looked at
 * and what it was then, the newest first, with what changed. Pause, Check now and Delete stand under it. Readings come
 * from the runs' replies; nothing is stored on the device.
 */
@Composable
fun Composer3WatchersPage(gateway: GatewayUrl, onBack: () -> Unit) {
    val jobs = remember { koinJobs() }
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<CronJob>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    val readings = remember { mutableStateMapOf<String, List<Composer3Reading>>() }
    var deleting by remember { mutableStateOf<CronJob?>(null) }
    var creating by remember { mutableStateOf(false) }
    val failed = stringResource(Res.string.composer3_watchers_failed)
    LaunchedEffect(gateway, reload, jobs) {
        val api = jobs ?: return@LaunchedEffect
        when (val r = api.watchers(gateway)) {
            is ApiResult.Success -> {
                list = r.value
                error = null
                r.value.forEach { job -> readings[job.id] = api.readings(gateway, job) }
            }
            is ApiResult.Failed -> error = r.message.ifBlank { failed }
            else -> error = failed
        }
    }
    Column(Modifier.fillMaxSize().background(Theme[colors][groundColor])) {
        SubpageHeader(stringResource(Res.string.composer3_watchers_title), onBack = onBack, subtitle = stringResource(Res.string.composer3_watchers_subtitle)) {
            Button(
                stringResource(Res.string.composer3_watch_new_short),
                onClick = { creating = true },
                modifier = Modifier.heightIn(min = MinTouchTarget),
                size = ButtonSize.Small,
                leadingIcon = Glyphs.Plus,
            )
        }
        val shown = list
        val problem = error
        when {
            shown == null && problem == null -> ListSkeleton()
            shown == null -> EmptyState(Glyphs.Binoculars, failed, problem.orEmpty().takeIf { it != failed }.orEmpty(), error = true) {
                Button(
                    stringResource(Res.string.app_try_again),
                    onClick = {
                        error = null
                        reload++
                    },
                    variant = ButtonVariant.Secondary,
                )
            }
            shown.isEmpty() && problem == null -> EmptyState(
                Glyphs.Binoculars,
                stringResource(Res.string.moon_composer_watchers_none),
                stringResource(Res.string.moon_composer_watchers_none_detail),
            )
            else -> Column(Modifier.fillMaxSize().verticalScrollWithBar().padding(bottom = PageFoot), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                // What is on the page is from before the last look: still worth reading, so it stays.
                if (problem != null) Box(Modifier.padding(horizontal = PageGutter)) { ComposerSheetError(problem) }
                shown.forEach { job ->
                    Watcher(
                        job, readings[job.id],
                        onPause = { scope.launch { jobs?.pause(gateway, job); reload++ } },
                        onRun = { scope.launch { jobs?.runNow(gateway, job); reload++ } },
                        onDelete = { deleting = job },
                    )
                }
            }
        }
    }
    val named = remember { SheetSubject<CronJob>() }.follow(deleting).now
    Dialog(
        visible = deleting != null,
        onDismissRequest = { deleting = null },
        title = stringResource(Res.string.composer3_watcher_delete_title),
        message = stringResource(Res.string.composer3_watcher_delete_detail, named?.composer3WatchedThing.orEmpty()),
        actions = {
            Button(stringResource(Res.string.composer3_cancel), onClick = { deleting = null }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.composer3_delete), onClick = {
                val job = deleting ?: return@Button
                deleting = null
                scope.launch { jobs?.delete(gateway, job); reload++ }
            }, variant = ButtonVariant.Danger)
        },
    )
    NewWatcherSheet(creating, gateway, jobs, onDone = { made -> creating = false; if (made) reload++ })
}

@Composable
private fun NewWatcherSheet(visible: Boolean, gateway: GatewayUrl, jobs: Composer3Jobs?, onDone: (Boolean) -> Unit) {
    // Afresh with each opening, not on closing: what was typed stays, and its key stays spent, until the sheet has gone.
    val time = remember { SheetSubject<Unit>() }.follow(Unit.takeIf { visible }).time
    val what = remember(time) { TextFieldState() }
    val every = remember(time) { TextFieldState("every 1h") }
    var busy by remember(time) { mutableStateOf(false) }
    var error by remember(time) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val failed = stringResource(Res.string.composer3_schedule_failed)
    BottomSheet(visible = visible, onDismiss = { onDone(false) }) {
        ComposerSheetForm(
            stringResource(Res.string.composer3_watch_title),
            foot = {
                ComposerSheetKey(stringResource(Res.string.composer3_watch_confirm), onClick = {
                    val api = jobs ?: return@ComposerSheetKey
                    busy = true
                    scope.launch {
                        when (val r = api.watch(gateway, what.text.toString(), every.text.toString(), profile = null)) {
                            is ApiResult.Success -> onDone(true)
                            is ApiResult.Failed -> { busy = false; error = r.message.ifBlank { failed } }
                            else -> { busy = false; error = failed }
                        }
                    }
                }, loading = busy, enabled = !busy && what.text.isNotBlank() && every.text.isNotBlank())
            },
        ) {
            TextField(what, Modifier.fillMaxWidth(), label = stringResource(Res.string.composer3_watch_what), placeholder = stringResource(Res.string.composer3_watch_what_hint), singleLine = false, maxLines = 4)
            TextField(every, Modifier.fillMaxWidth(), label = stringResource(Res.string.composer3_watch_how_often), supportingText = stringResource(Res.string.composer3_schedule_when_detail))
            error?.let { ComposerSheetError(it) }
            Text(stringResource(Res.string.composer3_watch_cost), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
    }
}

/** One watcher: what it watches and how often, its readings, and what can be done with it. */
@Composable
private fun Watcher(job: CronJob, readings: List<Composer3Reading>?, onPause: () -> Unit, onRun: () -> Unit, onDelete: () -> Unit) {
    val schedule = job.scheduleDisplay.takeIf { it.isNotBlank() }?.let { readableScheduleText(it) }
    val pace = when {
        !job.paused -> schedule
        schedule == null -> stringResource(Res.string.composer3_watcher_paused)
        else -> stringResource(Res.string.moon_composer_watcher_paused, schedule)
    }
    Column(Modifier.widthIn(max = PAGE_MOST).fillMaxWidth().padding(horizontal = PageCardSide)) {
        LunaGroupLabel(job.composer3WatchedThing)
        if (pace != null) Text(pace, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = LunaRowInset))
        Column(Modifier.padding(horizontal = LunaRowInset, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val latest = readings?.firstOrNull()
            if (readings == null || latest == null) {
                Text(
                    stringResource(if (readings == null) Res.string.composer3_loading else Res.string.composer3_watcher_no_runs),
                    style = Theme[typography][bodySmall], color = Theme[colors][textSecondary],
                )
            } else {
                val changed = composer3Changed(readings)
                Reading(
                    latest,
                    // Said as the run said it, else in a word of the app's.
                    change = latest.change ?: changed?.let { stringResource(if (it) Res.string.composer3_watcher_changed else Res.string.composer3_watcher_same) },
                    newest = true,
                    mark = {
                        if (job.paused) PhaseMark(0f, tone = PhaseTone.Quiet)
                        else if (changed == true) PhaseMark(1f)
                    },
                )
                readings.drop(1).take(4).forEach { Reading(it) }
            }
        }
        // From where a pane would start, which puts their words on the page's margin.
        FlowRow {
            WordKey(stringResource(Res.string.composer3_watcher_run), onRun)
            WordKey(stringResource(if (job.paused) Res.string.composer3_watcher_resume else Res.string.composer3_watcher_pause), onPause)
            WordKey(stringResource(Res.string.composer3_delete), onDelete, tint = Theme[colors][dangerColor])
        }
    }
}

/**
 * A line of a watcher's ledger: when it was looked at, then what it was. The [newest] is the one that counts: larger, with
 * what [change]d under it and the watcher's [mark] at its end.
 */
@Composable
private fun Reading(reading: Composer3Reading, change: String? = null, newest: Boolean = false, mark: @Composable () -> Unit = {}) {
    val quiet = Theme[typography][bodySmall]
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(ledgerTime(reading.at), style = Theme[typography][caption], color = Theme[colors][textMuted], singleLine = true, modifier = Modifier.width(ledgerTimeWidth()).alignByBaseline())
        Column(Modifier.weight(1f).alignByBaseline()) {
            Text(
                reading.value,
                style = if (newest) Theme[typography][body].copy(fontWeight = FontWeight.Medium) else quiet,
                color = Theme[colors][if (newest) textColor else textTertiary],
                maxLines = if (newest) 6 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (change != null) Text(change, style = quiet, color = Theme[colors][textSecondary])
        }
        // On the line's own foot, as the moons of the chat list are.
        Box(Modifier.padding(start = 12.dp).alignBy { it.measuredHeight }) { mark() }
    }
}
