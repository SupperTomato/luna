package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.cron.DeliveryTarget
import dev.hermeskotlin.core.cron.Routines
import dev.hermeskotlin.core.cron.missedLastFire
import dev.hermeskotlin.core.cron.ops4Running
import dev.hermeskotlin.core.cron.problem
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.insights.isoDateOf
import dev.hermeskotlin.core.insights.yearRecap5Weekday
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ActionSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.AppWindow
import dev.hermeskotlin.designsystem.icons.CalendarClock
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LayoutTemplate
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.Zap
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.admin.BlueprintsPage
import dev.hermeskotlin.ui.admin.CronBlueprintsViewModel
import dev.hermeskotlin.ui.admin.inGroups
import dev.hermeskotlin.ui.arrowFocus
import dev.hermeskotlin.ui.chat.ModelSheet
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.inbox.ReportChat
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Scheduled lists jobs and their runs. Agent runs open as chats; script-only output stays here. With an [owner] it is that
 * bot's Routines: the jobs it runs as itself, each reporting to its chat if the user likes.
 */
@Composable
internal fun ScheduledPage(
    gateway: SavedGateway,
    visible: Boolean,
    selectedId: String?,
    onBack: () -> Unit,
    onOpenRun: (ReportChat) -> Unit,
    onSessionExpired: () -> Unit,
    owner: RoutineOwner? = null,
    /** Opens a run in a window of its own (a desktop's Ctrl+click or menu), where one can open. */
    onPopOutRun: ((ReportChat) -> Unit)? = null,
    // Each bot's routines keep their own page state, apart from the full list's.
    viewModel: ScheduledViewModel = koinViewModel(key = owner?.let { "routines-${it.profile}" }),
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val job = state.openJob

    LaunchedEffect(gateway, owner) { viewModel.bind(gateway, owner) }
    LaunchedEffect(Unit) { viewModel.refresh() }
    // A job's receipt card in a chat asked for this job's page (chatfinish5/ReceiptOpen5.kt).
    LaunchedEffect(gateway, owner, state.jobs, state.loading) { if (owner == null) dev.hermeskotlin.ui.chatfinish5.ChatFinish5JobFocus.take(gateway.gatewayUrl.value, state.jobs.map { it.id }, state.loading)?.let(viewModel::openJob) }
    // Consume before the callback: the route changes on it, and the view model outlives the screen,
    // so a stale flag must not bounce the next mount after a fresh sign-in.
    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            viewModel.consumeSessionExpired()
            onSessionExpired()
        }
    }
    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(4_000)
            viewModel.dismissMessage()
        }
    }
    // Ask before leaving an editor with unsaved changes.
    val edited = viewModel::editorChanged
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }
    // Whatever puts the editor away (Escape, Cancel, another job in the list) goes through here.
    val leaveEditor: (() -> Unit) -> Unit = { then ->
        when {
            viewModel.state.value.editor == null -> then()
            edited() -> leaving = then
            else -> {
                viewModel.closeEditor()
                then()
            }
        }
    }

    var blueprintsOpen by rememberSaveable { mutableStateOf(false) }
    var watchersOpen by rememberSaveable { mutableStateOf(false) }
    var stoppingRun by remember { mutableStateOf(false) }
    val blueprints: CronBlueprintsViewModel = koinViewModel()
    PlatformBackHandler(enabled = visible && job != null && state.editor == null && !blueprintsOpen) { viewModel.closeJob() }
    PlatformBackHandler(enabled = visible && state.editor != null) { leaveEditor {} }

    // The model picker over the open form; it closes with the form.
    var pickingModel by remember { mutableStateOf(false) }
    LaunchedEffect(state.editor == null) { if (state.editor == null) pickingModel = false }
    val editorPane: (@Composable () -> Unit)? = state.editor?.let { editor ->
        {
            JobEditorPage(
                editor,
                prompt = viewModel.prompt,
                schedule = viewModel.schedule,
                name = viewModel.name,
                deliveryTargets = state.deliveryTargets,
                onSetDeliver = viewModel::setDeliver,
                onPickModel = { pickingModel = true },
                onClearModel = viewModel::clearModel,
                onSave = viewModel::saveJob,
                onClose = { leaveEditor {} },
                routineOf = owner?.label,
                advanced = viewModel.advanced,
                timing = viewModel.timing,
                jobs = state.jobs,
            )
        }
    }
    // Describe a job for Hermes to set up; the Watchers (composer3/Composer3Watchers.kt).
    val scheduledExtras: (@Composable () -> Unit)? = if (job == null && state.editor == null) {
        { dev.hermeskotlin.ui.composer3.Composer3ScheduledExtras(owner?.profile, onWatchers = { watchersOpen = true }.takeIf { owner == null }) }
    } else {
        null
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            ScheduledView(
                state,
                viewModel,
                // A run opened from here is the one marked when the page comes back, as the page is put away for it.
                selectedId = selectedId ?: viewModel.lastOpenedRun,
                onBack = onBack,
                onOpenRun = { run ->
                    viewModel.lastOpenedRun = run.id
                    onOpenRun(state.runChat(gateway, run))
                },
                owner = owner,
                editorPane = editorPane,
                leaveEditor = leaveEditor,
                onPopOutRun = onPopOutRun?.let { popOut ->
                    { run: SessionSummary ->
                        viewModel.lastOpenedRun = run.id
                        popOut(state.runChat(gateway, run))
                    }
                },
                onBlueprints = { blueprintsOpen = true }.takeIf { owner == null },
                onStopRun = { stoppingRun = true },
                headerExtras = scheduledExtras,
            )
        }
        state.message?.let { MessageBanner(it.text(), onDismiss = viewModel::dismissMessage, modifier = Modifier.padding(bottom = PageFoot)) }
    }
    state.editor?.let { editor ->
        val picker by viewModel.modelPicker.collectAsStateWithLifecycle()
        ModelSheet(
            visible = pickingModel,
            onDismiss = { pickingModel = false },
            state = ChatState(model = editor.model, provider = editor.provider),
            picker = picker.forJob(),
            onRefresh = viewModel::loadModels,
            onSelectModel = { model ->
                viewModel.setModel(model)
                pickingModel = false
            },
            onSelectEffort = {},
            onFast = {},
            modelOnly = true,
            note = stringResource(Res.string.sessions_job_model_note),
        )
    }
    if (watchersOpen) {
        dev.hermeskotlin.ui.composer3.Composer3WatchersPage(gateway.gatewayUrl, onBack = { watchersOpen = false; viewModel.refresh() })
    }
    if (blueprintsOpen) {
        BlueprintsPage(
            gateway.gatewayUrl,
            profile = null,
            onBack = { blueprintsOpen = false },
            onMade = { made ->
                blueprintsOpen = false
                viewModel.refresh()
                viewModel.openJob(made.id)
            },
            onSessionExpired = onSessionExpired,
        )
    }
    Dialog(
        visible = stoppingRun,
        onDismissRequest = { stoppingRun = false },
        title = stringResource(Res.string.gwadmin_run_cancel),
        message = stringResource(Res.string.gwadmin_run_cancel_detail, job?.displayName.orEmpty()),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { stoppingRun = false }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.gwadmin_run_cancel), onClick = {
                stoppingRun = false
                val open = job ?: return@Button
                blueprints.cancelRun(gateway.gatewayUrl, open) { viewModel.refresh() }
            }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
    Dialog(
        visible = leaving != null,
        onDismissRequest = { leaving = null },
        title = stringResource(Res.string.sessions_discard_changes_title),
        message = stringResource(if (owner != null) Res.string.sessions_discard_routine_detail else Res.string.sessions_discard_job_detail),
        actions = {
            Button(stringResource(Res.string.sessions_keep_editing), onClick = { leaving = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.sessions_discard), onClick = {
                val then = leaving
                leaving = null
                viewModel.closeEditor()
                then?.invoke()
            }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
}

/** What the Scheduled list and a job's page can ask for; [ScheduledViewModel] does it all, previews nothing. */
interface ScheduledActions {
    fun refresh()
    fun newJob()
    fun openJob(jobId: String)
    fun closeJob()
    fun editJob()
    fun runNow()
    fun togglePaused()
    fun askDelete()
    fun cancelDelete()
    fun deleteJob()

    /** Pauses ([paused]) or resumes job [jobId] from its row's menu, without opening it. */
    fun setPaused(jobId: String, paused: Boolean) {}
}

/** The jobs list and a job's page, apart from the view model, so previews can draw them from sample data. */
@Composable
internal fun ScheduledView(
    state: ScheduledUiState,
    actions: ScheduledActions,
    selectedId: String?,
    onBack: () -> Unit,
    onOpenRun: (SessionSummary) -> Unit,
    owner: RoutineOwner? = null,
    /** The open editor, if any: beside the list on a wide desktop page, else the page itself. */
    editorPane: (@Composable () -> Unit)? = null,
    /** Runs what leaves the editor (another job picked, a new one started) once it's put away. */
    leaveEditor: (() -> Unit) -> Unit = { it() },
    onPopOutRun: ((SessionSummary) -> Unit)? = null,
    /** Opens the gateway's ready-made automations, to start a job from one. */
    onBlueprints: (() -> Unit)? = null,
    /** Stops the open job's run that's going now; asks first. */
    onStopRun: (() -> Unit)? = null,
    /** Drawn at the list's end: composer3's describe-a-job field and its Watchers key. */
    headerExtras: (@Composable () -> Unit)? = null,
) {
    val job = state.openJob
    val routines = owner != null
    val stopRun = onStopRun?.takeIf { state.runs.any { it.isActive } }
    // One moment for the whole page, so that what it says runs next, its week and its rows agree.
    val now = remember(state) { Clock.System.now().toEpochMilliseconds() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A desktop page wide enough for both lists the jobs on the left and the open one on the right, as a
        // desktop mail or task app does, so a job is a click away from the next one without a trip back. With no
        // jobs yet (or none loaded) the one message takes the page.
        val split = isDesktop && maxWidth >= SPLIT_WIDTH && !state.loading && state.error == null && state.jobs.isNotEmpty()
        if (split) {
            Column(Modifier.fillMaxSize()) {
                JobsHead(state, actions, owner, onBack, leaveEditor, onBlueprints)
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Box(Modifier.width(SPLIT_LIST_WIDTH).fillMaxHeight()) {
                        // A new job being written isn't the one that was open: nothing in the list is marked.
                        JobsList(state, actions, owner, now, openId = job?.id?.takeIf { state.editor?.isNew != true }, leaveEditor, headerExtras)
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().padding(bottom = PageFoot).background(Theme[colors][stroke]))
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        when {
                            editorPane != null -> editorPane()
                            job == null -> EmptyState(
                                Glyphs.CalendarClock,
                                stringResource(if (routines) Res.string.sessions_pick_routine else Res.string.sessions_pick_job),
                                stringResource(Res.string.sessions_pick_job_detail),
                            )
                            // Each job's page scrolls from its own top.
                            else -> key(job.id) {
                                JobDetail(job, state, actions, owner, now, selectedId, onOpenRun, onPopOutRun, stopRun, named = true)
                            }
                        }
                    }
                }
            }
        } else if (editorPane != null) {
            editorPane()
        } else if (job == null) {
            Column(Modifier.fillMaxSize()) {
                JobsHead(state, actions, owner, onBack, leaveEditor, onBlueprints)
                Box(Modifier.weight(1f).fillMaxWidth()) { JobsList(state, actions, owner, now, openId = null, leaveEditor, headerExtras) }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                SubpageHeader(job.displayName, onBack = actions::closeJob, subtitle = job.whenItRuns(now))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    JobDetail(job, state, actions, owner, now, selectedId, onOpenRun, onPopOutRun, stopRun)
                }
            }
        }
    }

    Dialog(
        visible = state.confirmingDelete,
        onDismissRequest = actions::cancelDelete,
        title = stringResource(if (routines) Res.string.sessions_delete_routine_title else Res.string.sessions_delete_job_title),
        message = stringResource(Res.string.sessions_delete_job_detail, job?.displayName.orEmpty()),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = actions::cancelDelete, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.sessions_delete), onClick = actions::deleteJob, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
}

/** Wide enough for the desktop's jobs list and a job's pane side by side. */
private val SPLIT_WIDTH = 720.dp

/** The desktop's jobs list beside a job's pane. */
private val SPLIT_LIST_WIDTH = 320.dp

/** The list's head: what it lists, how many, and one key that adds another; the gateway's blueprints beside it. */
@Composable
private fun JobsHead(
    state: ScheduledUiState,
    actions: ScheduledActions,
    owner: RoutineOwner?,
    onBack: () -> Unit,
    leaveEditor: (() -> Unit) -> Unit,
    onBlueprints: (() -> Unit)?,
) {
    val count = state.jobs.size
    SubpageHeader(
        owner?.let { stringResource(Res.string.sessions_bot_routines, it.label) } ?: stringResource(Res.string.sessions_nav_scheduled),
        onBack = onBack,
        subtitle = when {
            state.loading || state.error != null || count == 0 -> null
            owner != null -> pluralStringResource(Res.plurals.moon_pages_routines_count, count, count, owner.label)
            else -> pluralStringResource(Res.plurals.sessions_jobs_count, count, count)
        },
    ) {
        if (onBlueprints != null && owner == null) {
            IconButton(Glyphs.LayoutTemplate, contentDescription = stringResource(Res.string.gwadmin_blueprints), onClick = { leaveEditor(onBlueprints) })
        }
        IconButton(
            Glyphs.Plus,
            contentDescription = stringResource(if (owner != null) Res.string.sessions_new_routine else Res.string.sessions_new_job),
            onClick = { leaveEditor(actions::newJob) },
            tint = Theme[colors][textColor],
        )
    }
}

/**
 * What runs next, the week it opens, then the jobs in parts by how often they run; or why there are none. [openId] marks
 * the one open beside the list on the desktop, and [foot] stands at the end.
 */
@Composable
private fun JobsList(
    state: ScheduledUiState,
    actions: ScheduledActions,
    owner: RoutineOwner?,
    now: Long,
    openId: String?,
    leaveEditor: (() -> Unit) -> Unit,
    foot: (@Composable () -> Unit)?,
) {
    if (state.loading) return ListSkeleton()
    if (state.error != null || state.jobs.isEmpty()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) { NoJobs(state.error, actions, owner) }
            if (foot != null) Box(Modifier.padding(bottom = PageFoot)) { foot() }
        }
        return
    }
    val list = rememberLazyListState()
    val today = remember(now) { localMoment(now) }
    val parts = remember(state.jobs) { state.jobs.inParts() }
    val next = remember(state.jobs) { state.jobs.runsNext() }
    val week = remember(state.jobs, today) { jobWeek(state.jobs, today.epochDay) { localMoment(it) } }
    // A job that is paused or breaks moves within its part. The list keeps its place then: left to itself it follows the
    // first row in sight, which may be the one that moved to the end.
    val order = parts.flatMap { (_, jobs) -> jobs.map { it.id } }
    DisposableEffect(order) {
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        onDispose {}
    }
    val moves = lunaMotionAllowed()
    // The job whose menu is open, kept while the menu goes away.
    var menuOf by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    // Opens a job and acts on it there, so what it did (a run started, the delete to confirm) is in sight. The action waits
    // with the opening, so a "Discard changes?" asked first can't aim it at the job still open.
    fun openThen(id: String, then: () -> Unit) = leaveEditor {
        actions.openJob(id)
        then()
    }
    ScrollbarBox(list, Modifier.fillMaxSize().imePadding(), bottomInset = PageFoot) {
        LazyColumn(Modifier.fillMaxSize().arrowFocus(), state = list, contentPadding = PaddingValues(bottom = PageFoot)) {
            if (next != null) {
                item(key = "page:next") { NextRun(next, now, next.deliversTo(state.deliveryTargets, owner), onOpen = { openThen(next.id) {} }) }
            }
            if (week.any { it.isNotEmpty() }) item(key = "page:week") { WeekPane(week, today) }
            for ((part, jobs) in parts) {
                // Jobs that all run alike need no heading to say so.
                if (parts.size > 1) {
                    item(key = "part:${part.name}", contentType = "part") {
                        SectionLabel(
                            stringResource(part.title),
                            (if (moves) Modifier.animateItem() else Modifier).padding(start = PageGutter, end = PageGutter, top = 16.dp, bottom = 4.dp),
                        )
                    }
                }
                items(jobs, key = { it.id }, contentType = { "job" }) { job ->
                    JobRow(
                        job, now, today,
                        selected = job.id == openId,
                        held = menuOpen && job.id == menuOf,
                        onOpen = { openThen(job.id) {} },
                        onMenu = {
                            menuOf = job.id
                            menuOpen = true
                        },
                        modifier = if (moves) Modifier.animateItem() else Modifier,
                    )
                }
            }
            if (foot != null) item(key = "page:foot") { Kept { Box(Modifier.padding(top = 20.dp)) { foot() } } }
        }
    }
    val held = state.jobs.firstOrNull { it.id == menuOf }
    ActionSheet(menuOpen && held != null, onDismiss = { menuOpen = false }) {
        if (held != null) JobMenu(held, state.busy, actions, openThen = { then -> openThen(held.id, then) }, onDismiss = { menuOpen = false })
    }
}

/**
 * What a job's row offers when it's held or right-clicked: the job page's own actions. While a change is on its way ([busy])
 * only Open, as the page's own keys wait too.
 */
@Composable
private fun JobMenu(job: CronJob, busy: Boolean, actions: ScheduledActions, openThen: (then: () -> Unit) -> Unit, onDismiss: () -> Unit) {
    fun pick(run: () -> Unit) {
        onDismiss()
        run()
    }
    SheetHeader(job.displayName, job.scheduleWords())
    SheetAction(stringResource(Res.string.sessions_open), Glyphs.CalendarClock, onClick = { pick { openThen {} } })
    if (busy) return
    SheetAction(stringResource(Res.string.sessions_run_now), Glyphs.Zap, onClick = { pick { openThen(actions::runNow) } })
    SheetAction(
        stringResource(if (job.paused) Res.string.sessions_resume else Res.string.sessions_pause),
        if (job.paused) Glyphs.Play else Glyphs.Pause,
        onClick = { pick { actions.setPaused(job.id, !job.paused) } },
    )
    SheetAction(stringResource(Res.string.sessions_edit), Glyphs.Pencil, onClick = { pick { openThen(actions::editJob) } })
    SheetAction(stringResource(Res.string.sessions_delete), Glyphs.Trash2, onClick = { pick { openThen(actions::askDelete) } }, destructive = true)
}

/** Why the list is empty: it couldn't be read, or nothing is scheduled yet. */
@Composable
private fun NoJobs(error: String?, actions: ScheduledActions, owner: RoutineOwner?) {
    if (error != null) {
        EmptyState(
            Glyphs.CloudOff,
            stringResource(if (owner != null) Res.string.sessions_routines_load_failed else Res.string.sessions_jobs_load_failed),
            error,
            error = true,
        ) {
            Button(stringResource(Res.string.sessions_try_again), onClick = actions::refresh, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
        }
        return
    }
    EmptyState(
        Glyphs.CalendarClock,
        stringResource(if (owner != null) Res.string.sessions_no_routines else Res.string.sessions_no_jobs),
        if (owner != null) stringResource(Res.string.sessions_no_routines_detail, owner.label) else stringResource(Res.string.sessions_no_jobs_detail),
    ) {
        Button(stringResource(if (owner != null) Res.string.sessions_new_routine else Res.string.sessions_new_job), onClick = actions::newJob)
    }
}

/** Keeps an item of a lazy list composed once it has been seen, so that what was typed into it isn't lost by scrolling on. */
@Composable
private fun Kept(content: @Composable () -> Unit) {
    val container = LocalPinnableContainer.current
    DisposableEffect(container) {
        val pin = container?.pin()
        onDispose { pin?.release() }
    }
    content()
}

/**
 * What runs next, said once for the whole page: in how long, the job's name in the page's voice, then when, and where its
 * answer goes ([place]). It opens the job, and a screen reader has it as one sentence.
 */
@Composable
private fun NextRun(job: CronJob, now: Long, place: String?, onOpen: () -> Unit) {
    val at = job.nextRunEpochSeconds ?: return
    val soon = untilWords(at, now)
    val moment = momentWords(at, now)
    val way = when {
        place == null -> moment
        job.deliver == LOCAL_DELIVERY.id -> stringResource(Res.string.moon_pages_when_saved, moment)
        else -> stringResource(Res.string.moon_pages_when_to, moment, place)
    }
    val spoken = listOf(soon, job.displayName, way).joinToString(". ")
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val quiet = Theme[typography][bodySmall]
    val unsaid = Modifier.clearAndSetSemantics { }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageCardSide)
            .clip(shape)
            .handCursor()
            .clickable(
                interactionSource = null,
                indication = rememberHoverIndication(Theme[colors][textColor], shape),
                onClickLabel = stringResource(Res.string.sessions_open),
                role = Role.Button,
                onClick = onOpen,
            )
            .semantics { contentDescription = spoken }
            .padding(horizontal = PageGutter - PageCardSide, vertical = 6.dp),
    ) {
        Text(soon, style = quiet, color = Theme[colors][textSecondary], modifier = unsaid)
        Text(
            job.displayName, style = Theme[typography][titleStyle], color = Theme[colors][textColor],
            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp).then(unsaid),
        )
        Text(way, style = quiet, color = Theme[colors][textSecondary], modifier = Modifier.padding(top = 6.dp).then(unsaid))
    }
}

/**
 * The seven days from today on one pane, each with the worlds of the jobs that run on it under its name, so that a full day
 * stands taller than a quiet one. Today is in full ink on a soft ground. A screen reader has each day in one go: its name
 * and what runs.
 */
@Composable
private fun WeekPane(week: List<List<CronJob>>, today: LocalMoment) {
    val words = TimeWords.current
    val nothing = stringResource(Res.string.moon_pages_week_nothing)
    val name = Theme[typography][label].atMost(18.dp)
    val ground = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .padding(start = PageCardSide, end = PageCardSide, top = 16.dp, bottom = 8.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]))
            .padding(8.dp)
            .height(IntrinsicSize.Min),
    ) {
        week.forEachIndexed { i, jobs ->
            val day = (today.dayOfWeek - 1 + i) % 7
            val spoken = stringResource(Res.string.moon_pages_week_day, words.weekdays[day], jobs.joinToString(", ") { it.displayName }.ifEmpty { nothing })
            val shown = if (jobs.size > WEEK_WORLDS) WEEK_WORLDS - 1 else jobs.size
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (i == 0) Modifier.background(Theme[colors][surface2], ground) else Modifier)
                    .padding(top = 10.dp, bottom = 12.dp)
                    .clearAndSetSemantics { contentDescription = spoken },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    words.weekdaysShort[day],
                    style = name.copy(fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal),
                    color = Theme[colors][if (i == 0) textColor else textTertiary],
                    singleLine = true,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
                for (job in jobs.take(shown)) World(job.id, size = 13.dp)
                if (jobs.size > shown) Text("+${jobs.size - shown}", style = Theme[typography][caption].atMost(16.dp), color = Theme[colors][textTertiary], singleLine = true)
            }
        }
    }
}

/** How many of a day's jobs the week draws; the last place counts the rest when there are more. */
private const val WEEK_WORLDS = 3

/**
 * The parts the jobs are listed in, by how often they run; one that won't run again stands last. How a job stands (paused,
 * broken, running) its own row says, wherever it is.
 */
internal enum class JobGroup(val title: StringResource) {
    Often(Res.string.moon_pages_pace_often),
    Daily(Res.string.moon_pages_pace_daily),
    Sometimes(Res.string.moon_pages_pace_sometimes),
    Finished(Res.string.obsidian_workspace_jobs_finished),
}

internal val CronJob.jobGroup: JobGroup
    get() {
        if (state == "completed") return JobGroup.Finished
        return when (val times = readTimes(editableSchedule)) {
            is JobTimes.Every -> when {
                times.minutes < DAY_MINUTES -> JobGroup.Often
                times.minutes == DAY_MINUTES -> JobGroup.Daily
                else -> JobGroup.Sometimes
            }
            is JobTimes.Clock -> when {
                times.weekdays.size < 5 || times.days.size < 31 || times.months.size < 12 -> JobGroup.Sometimes
                // Morning and evening is still daily; every hour isn't.
                times.hours.size * times.minutes.size > 2 -> JobGroup.Often
                else -> JobGroup.Daily
            }
            else -> JobGroup.Sometimes
        }
    }

/** The jobs in their [JobGroup]s. In each, one that broke comes first and paused ones last, else they keep the gateway's own order. */
internal fun List<CronJob>.inParts(): List<Pair<JobGroup, List<CronJob>>> =
    sortedBy { if (it.problem != null) 0 else if (it.paused) 2 else 1 }.inGroups(JobGroup.entries) { it.jobGroup }

/** The job whose run is the soonest of those that will run at all. */
private fun List<CronJob>.runsNext(): CronJob? = filter { it.willRun && it.nextRunEpochSeconds != null }.minByOrNull { it.nextRunEpochSeconds ?: 0.0 }

/** Not paused, finished or stopped by an error. */
private val CronJob.willRun: Boolean get() = !paused && state != "completed" && state != "error"

/** How a job stands: the words for it where there is something to say, and the small moon that repeats them. */
private class JobStanding(val words: StringResource?, val lit: Float, val tone: PhaseTone)

private fun CronJob.standing(nowMillis: Long): JobStanding = when {
    ops4Running(nowMillis / 1000.0) -> JobStanding(Res.string.moon_pages_job_running, 0.34f, PhaseTone.Working)
    paused && problem != null -> JobStanding(Res.string.moon_pages_job_paused_failed, 1f, PhaseTone.NeedsYou)
    paused -> JobStanding(Res.string.moon_pages_job_paused, 0f, PhaseTone.Quiet)
    state == "error" -> JobStanding(Res.string.moon_pages_job_stopped, 1f, PhaseTone.NeedsYou)
    // The runner never got the fire, so nothing ran to fail.
    missedLastFire -> JobStanding(Res.string.moon_pages_job_missed, 1f, PhaseTone.NeedsYou)
    lastStatus == "delivery_failed" -> JobStanding(Res.string.moon_pages_job_undelivered, 1f, PhaseTone.NeedsYou)
    problem != null -> JobStanding(Res.string.moon_pages_job_failed, 1f, PhaseTone.NeedsYou)
    state == "completed" -> JobStanding(Res.string.moon_pages_job_finished, 1f, PhaseTone.Quiet)
    else -> JobStanding(null, 1f, PhaseTone.Lit)
}

/**
 * A job: its world with a small moon for how it stands, its name, what it does in a few words (or that it is paused, broken
 * or running), and at the right when it runs next. Holding it or a right-click asks for its menu ([onMenu]), and it stands
 * on a soft ground while that is open ([held]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun JobRow(
    job: CronJob,
    now: Long,
    today: LocalMoment,
    selected: Boolean,
    held: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val standing = remember(job, now) { job.standing(now) }
    val does = remember(job) { job.prompt.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }?.takeUnless { it.startsWith(job.displayName) } }
    val use24Hour = uses24HourClock()
    val time = remember(job, today, use24Hour) {
        job.nextRunEpochSeconds?.takeIf { job.willRun }?.let { rowTime(localMoment((it * 1000).toLong()), today, byTheClock = job.jobGroup <= JobGroup.Daily, use24Hour) }
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = PageCardSide)
            .clip(shape)
            .then(if (selected || held) Modifier.background(Theme[colors][surface2]) else Modifier)
            .then(if (isDesktop) Modifier.onSecondaryPress(onPress = onMenu) else Modifier)
            .handCursor()
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onMenu,
                onLongClickLabel = stringResource(Res.string.moon_pages_job_options),
                interactionSource = null,
                indication = rememberHoverIndication(Theme[colors][textColor], shape),
            )
            .semantics { this.selected = selected }
            .padding(horizontal = PageGutter - PageCardSide, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(job.id, size = 42.dp, mark = WorldMark(standing.lit, standing.tone))
        Column(Modifier.weight(1f)) {
            Text(job.displayName, style = lunaRowWords, color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis)
            (standing.words?.let { stringResource(it) } ?: does ?: job.scheduleWords())?.let {
                Text(
                    it,
                    style = Theme[typography][bodySmall],
                    color = if (standing.tone == PhaseTone.NeedsYou) standing.tone.color() else Theme[colors][textTertiary],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (time != null) Text(time, style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"), color = Theme[colors][textSecondary], singleLine = true)
    }
}

/**
 * A job's page under its name and schedule: what went wrong, if anything did; the run under way; what it said last, in the
 * page's voice, and what it said before that; then what one can do with it, what it was told to do, and at the end Delete.
 * [named] puts the name and the schedule at the top of what scrolls, for the desktop's pane, which has no head of its own.
 */
@Composable
private fun JobDetail(
    job: CronJob,
    state: ScheduledUiState,
    actions: ScheduledActions,
    owner: RoutineOwner?,
    now: Long,
    selectedId: String?,
    onOpenRun: (SessionSummary) -> Unit,
    onPopOutRun: ((SessionSummary) -> Unit)?,
    onStopRun: (() -> Unit)?,
    named: Boolean = false,
) {
    val list = rememberLazyListState()
    val routine = owner != null
    val (underWay, ended) = remember(state.runs) { state.runs.partition { it.isActive && !it.scriptOnly } }
    // The last run stands by itself where it left words; a run without any is a line like the others.
    val last = ended.firstOrNull()?.takeIf { it.said != null }
    val before = if (last != null) ended.drop(1) else ended
    var all by rememberSaveable(job.id) { mutableStateOf(false) }
    val lastFailed = job.lastStatus == "error"
    ScrollbarBox(list, Modifier.fillMaxSize(), bottomInset = PageFoot) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = PageFoot)) {
            if (named) item(key = "page:name") { JobName(job, now) }
            job.problem?.let { reason -> item(key = "page:problem") { JobProblem(reason) } }
            items(underWay, key = { it.id }) { run ->
                OpensRun(run, selectedId, onOpenRun, onPopOutRun) { RunLine(run, now, title = stringResource(Res.string.moon_pages_job_running), detail = run.said ?: run.messagesWords()) }
            }
            when {
                state.runsLoading -> item(key = "page:runs-loading") { ListSkeleton(rows = 3) }
                state.runsError != null -> item(key = "page:runs-error") {
                    Box(Modifier.padding(horizontal = PageCardSide)) {
                        ListNotice(
                            stringResource(Res.string.sessions_runs_load_failed, state.runsError.orEmpty()),
                            action = stringResource(Res.string.sessions_try_again),
                            onAction = actions::refresh,
                        )
                    }
                }
                state.runs.isEmpty() -> item(key = "page:runs-empty") { JobQuietLine(stringResource(Res.string.sessions_no_runs), Modifier.padding(top = 4.dp)) }
                last != null -> item(key = last.id) {
                    PartLabel(stringResource(Res.string.moon_pages_said_last))
                    if (last.scriptOnly) LastWords(last, now, lastFailed) else OpensRun(last, selectedId, onOpenRun, onPopOutRun) { LastWords(last, now, lastFailed) }
                }
            }
            if (before.isNotEmpty() && !state.runsLoading) {
                item(key = "page:before") { PartLabel(stringResource(if (last != null) Res.string.moon_pages_before_that else Res.string.sessions_runs)) }
                items(if (all) before else before.take(RUNS_SHOWN), key = { it.id }) { run ->
                    val failed = lastFailed && run === ended.first()
                    if (run.scriptOnly) ScriptLine(run, now) else OpensRun(run, selectedId, onOpenRun, onPopOutRun) { RunLine(run, now, failed = failed) }
                }
                if (!all && before.size > RUNS_SHOWN) {
                    item(key = "page:all") { JobWordKey(pluralStringResource(Res.plurals.moon_pages_all_runs, ended.size, ended.size), Theme[colors][textSecondary]) { all = true } }
                }
            }
            item(key = "page:keys") { JobKeys(job, routine, state.busy, actions, onStopRun) }
            item(key = "page:task") { JobTask(job, job.deliversTo(state.deliveryTargets, owner)) }
            item(key = "page:delete") {
                JobWordKey(
                    stringResource(if (routine) Res.string.sessions_delete_routine else Res.string.sessions_delete_job),
                    Theme[colors][danger],
                    Modifier.padding(top = 16.dp),
                    enabled = !state.busy,
                    onClick = actions::askDelete,
                )
            }
        }
    }
}

/** How many earlier runs a job's page shows until all are asked for. */
private const val RUNS_SHOWN = 4

/** The name of a part of a job's page. */
@Composable
private fun PartLabel(words: String) = SectionLabel(words, Modifier.padding(start = PageGutter, end = PageGutter, top = 20.dp, bottom = 4.dp))

/** A quiet line on the page's margin. */
@Composable
internal fun JobQuietLine(words: String, modifier: Modifier = Modifier) =
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = PageGutter).then(modifier))

/** Something to do that is only words, on the page's margin: what comes after the page's keys. */
@Composable
internal fun JobWordKey(words: String, ink: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Text(
        words,
        style = lunaRowWords,
        color = if (enabled) ink else Theme[colors][textMuted],
        modifier = modifier
            .padding(horizontal = PageCardSide)
            .clip(shape)
            .handCursor(enabled)
            .clickable(interactionSource = null, indication = rememberHoverIndication(ink, shape), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = PageGutter - PageCardSide, vertical = 13.dp),
    )
}

/** The open job's name and when it runs, over its pane beside the list. */
@Composable
private fun JobName(job: CronJob, now: Long) {
    Column(Modifier.padding(start = PageGutter, end = PageGutter, top = 8.dp, bottom = 8.dp)) {
        Text(job.displayName, style = Theme[typography][titleStyle], color = Theme[colors][textColor], modifier = Modifier.semantics { heading() })
        job.whenItRuns(now)?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(top = 5.dp)) }
    }
}

/** What went wrong ([reason], in the gateway's words), on the page's only pane: it is what needs the user now. */
@Composable
private fun JobProblem(reason: String) {
    Row(
        Modifier
            .padding(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = 4.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]))
            .padding(horizontal = PageGutter - PageCardSide, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PhaseMark(1f, Modifier.padding(top = 4.dp), size = 16.dp, tone = PhaseTone.NeedsYou)
        CopyableOnDesktop { Text(reason, style = Theme[typography][body], color = Theme[colors][textColor]) }
    }
}

/** A script's run left what it printed and no chat to open. */
private val SessionSummary.scriptOnly: Boolean get() = source == "cron_output" || id.startsWith("cron_output:")

/** What a run said, as the gateway's list of runs carries it; null for one that left no words. */
private val SessionSummary.said: String?
    get() = if (scriptOnly) scriptSummary() else (preview ?: snippet)?.trim()?.takeIf { it.isNotEmpty() }

/** How long a run's chat is: "6 messages"; null for one without any. */
@Composable
private fun SessionSummary.messagesWords(): String? =
    (messageCount ?: 0).takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.moon_pages_messages, it, it) }

/** The small moon of a run that ended: full, or copper for one that failed. */
@Composable
private fun RunMark(failed: Boolean, modifier: Modifier = Modifier) = PhaseMark(1f, modifier, size = 10.dp, tone = if (failed) PhaseTone.NeedsYou else PhaseTone.Lit)

/** A script's report that says itself that the run failed. */
private val SessionSummary.saysFailed: Boolean get() = scriptOnly && scriptSummary().startsWith("FAILED")

/** What the last run said, set as the page's own voice: a few words large, a longer answer in the text's size. When it was stands under it. */
@Composable
private fun LastWords(run: SessionSummary, now: Long, failed: Boolean) {
    val words = run.said ?: return
    val under = listOfNotNull(run.activityAt?.let { momentWords(it, now) }, run.messagesWords()).joinToString(", ")
    Column(Modifier.fillMaxWidth().padding(horizontal = if (run.scriptOnly) PageGutter else PageGutter - PageCardSide, vertical = 6.dp)) {
        Text(
            words,
            style = Theme[typography][if (words.length <= SHORT_WORDS) headingStyle else body],
            color = Theme[colors][textColor],
            // A chat has the rest; what a script printed is nowhere else.
            maxLines = if (run.scriptOnly) Int.MAX_VALUE else 8,
            overflow = TextOverflow.Ellipsis,
        )
        if (under.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RunMark(failed || run.saysFailed)
                Text(under, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
    }
}

/** Words up to this long are said in the serif. */
private const val SHORT_WORDS = 160

/** A run as a line of the ledger: when it was, what it said, how long its chat is, and its small moon. */
@Composable
private fun RunLine(run: SessionSummary, now: Long, failed: Boolean = false, title: String? = null, detail: String? = null) {
    LedgerRow(
        time = ledgerTime(run.activityAt, now),
        title = (title ?: run.said)?.replace('\n', ' ') ?: runAge(run.activityAt),
        detail = (detail ?: run.messagesWords())?.replace('\n', ' '),
        gutter = PageGutter - PageCardSide,
        mark = { if (run.isActive) PhaseMark(0.5f, size = 12.dp, tone = PhaseTone.Working) else RunMark(failed) },
    )
}

/** An earlier run of a script: all it printed, as there is no chat with the rest of it. */
@Composable
private fun ScriptLine(run: SessionSummary, now: Long) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 11.dp)) {
        Text(ledgerTime(run.activityAt, now), style = Theme[typography][caption], color = Theme[colors][textMuted], singleLine = true, modifier = Modifier.width(ledgerTimeWidth()))
        Box(Modifier.weight(1f)) { CopyableOnDesktop { Text(run.scriptSummary(), style = Theme[typography][bodySmall], color = Theme[colors][textColor]) } }
        RunMark(run.saysFailed, Modifier.padding(start = 12.dp, top = 5.dp))
    }
}

/**
 * Makes [content] open [run]'s chat. A Ctrl-click (⌘ on a Mac) opens it in a window of its own, as it does a chat in the
 * sidebar, so the page stays where it is; so does the right-click menu.
 */
@Composable
private fun OpensRun(
    run: SessionSummary,
    selectedId: String?,
    onOpen: (SessionSummary) -> Unit,
    onPopOut: ((SessionSummary) -> Unit)?,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val picked = run.id == selectedId
    var menuOpen by remember { mutableStateOf(false) }
    val windowInfo = LocalWindowInfo.current
    if (isDesktop) {
        val openWord = stringResource(Res.string.sessions_open)
        val windowWord = stringResource(Res.string.sessions_open_in_new_window)
        RowContextMenu(menuOpen, onDismiss = { menuOpen = false }, items = {
            listOfNotNull(
                RowMenuItem(openWord, Glyphs.MessageSquare) { onOpen(run) },
                onPopOut?.let { RowMenuItem(windowWord, Glyphs.AppWindow) { it(run) } },
            )
        })
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageCardSide)
            .clip(shape)
            .then(if (picked || menuOpen) Modifier.background(Theme[colors][surface2]) else Modifier)
            .then(if (isDesktop) Modifier.onSecondaryPress { menuOpen = true } else Modifier)
            .handCursor()
            .clickable(interactionSource = null, indication = rememberHoverIndication(Theme[colors][textColor], shape)) {
                val keys = windowInfo.keyboardModifiers
                if (isDesktop && onPopOut != null && (keys.isCtrlPressed || keys.isMetaPressed)) onPopOut(run) else onOpen(run)
            }
            .semantics { selected = picked },
    ) { content() }
}

/** What one can do with a job, the likeliest lit; while it runs that is to stop it, and nothing is lit. */
@Composable
private fun JobKeys(job: CronJob, routine: Boolean, busy: Boolean, actions: ScheduledActions, onStopRun: (() -> Unit)?) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            stringResource(Res.string.sessions_run_now),
            onClick = actions::runNow,
            variant = if (onStopRun == null) ButtonVariant.Primary else ButtonVariant.Secondary,
            loading = busy,
        )
        if (onStopRun != null) Button(stringResource(Res.string.gwadmin_run_cancel), onClick = onStopRun, variant = ButtonVariant.Secondary, enabled = !busy)
        Button(
            stringResource(if (job.paused) Res.string.sessions_resume else Res.string.sessions_pause),
            onClick = actions::togglePaused,
            variant = ButtonVariant.Secondary,
            enabled = !busy,
        )
        Button(
            stringResource(Res.string.sessions_edit),
            onClick = actions::editJob,
            variant = ButtonVariant.Secondary,
            enabled = !busy,
            accessibleLabel = stringResource(if (routine) Res.string.sessions_edit_routine else Res.string.sessions_edit_job),
        )
    }
}

/** What the job was told to do (a script-only one: the script it runs), where its answers go, and its own time zone and late-run rules. */
@Composable
private fun JobTask(job: CronJob, deliversTo: String?) {
    val prompt = job.prompt.trim()
    val script = job.script?.takeIf { it.isNotBlank() && prompt.isEmpty() }
    Column(Modifier.fillMaxWidth()) {
        PartLabel(stringResource(Res.string.luna_scheduled_section_task))
        Column(Modifier.padding(horizontal = PageGutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (prompt.isNotEmpty()) {
                CopyableOnDesktop { Text(prompt, style = Theme[typography][body], color = Theme[colors][textSecondary], maxLines = 12, overflow = TextOverflow.Ellipsis) }
            }
            if (script != null) Text(script, style = Theme[typography][code], color = Theme[colors][textSecondary])
            if (deliversTo != null) Text(stringResource(Res.string.sessions_delivers_to, deliversTo), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            Ops4CronTimingLine(job)
        }
    }
}

/** What a bot's chat is called as a place runs go: "Ops's chat", or "the bot's chat" without a name. */
@Composable
internal fun botChatName(botLabel: String?): String =
    botLabel?.let { stringResource(Res.string.sessions_delivery_bot_chat, it) } ?: stringResource(Res.string.sessions_delivery_the_bot_chat)

/**
 * Where runs go, said for people: the target's own name, a bot's chat ([botChat]), saving only ([local]), or
 * the platform and the chat's id for one chat the target list doesn't name.
 */
internal fun deliveryLabel(id: String, targets: List<DeliveryTarget>, botChat: String, local: String): String {
    // The bot's chat and the local fallback are this app's own entries; a name the gateway gives is shown as it is.
    if (id == Routines.BOT_CHAT_DELIVERY) return botChat
    val named = targets.firstOrNull { it.id == id }
    if (named == LOCAL_DELIVERY || named == null && id == LOCAL_DELIVERY.id) return local
    named?.name?.takeIf { it != id }?.let { return it }
    val platform = id.substringBefore(':', missingDelimiterValue = "")
    return if (platform.isEmpty()) id else "${platform.replaceFirstChar { it.uppercase() }} · ${id.substringAfter(':')}"
}

/** Where this job's answers go, as [deliveryLabel] says it, several joined by commas; null where the job doesn't say. */
@Composable
private fun CronJob.deliversTo(targets: List<DeliveryTarget>, owner: RoutineOwner?): String? {
    val botChat = botChatName(owner?.label ?: Routines.taggedBot(name))
    val local = stringResource(Res.string.sessions_delivery_local)
    val ids = deliver.orEmpty().split(',').map(String::trim).filter(String::isNotEmpty)
    if (ids.isEmpty()) return null
    // The targets are only fetched for the editor. Until then a platform goes by its id, written as the name it is.
    return ids.joinToString(", ") { id -> deliveryLabel(id, targets, botChat, local).let { if (it == id) it.replaceFirstChar { c -> c.uppercase() } else it } }
}

// Some gateways prepend the saved Markdown document header to the short output preview.
// Strip only a complete, recognizable wrapper. Preserve the execution status and the script's own text.
private val scriptHeader = Regex(
    """^([A-Z][A-Z ]* · )?# Cron Job: .+? \*\*Job ID:\*\* \S+ \*\*Run Time:\*\* .+? \*\*Mode:\*\* no_agent \(script\) --- (?=\S)""",
)

private fun SessionSummary.scriptSummary(): String {
    val label = title?.takeIf { it.isNotBlank() } ?: preview?.takeIf { it.isNotBlank() } ?: displayTitle
    val header = scriptHeader.find(label.take(256)) ?: return label
    return header.groupValues[1] + label.substring(header.value.length)
}

/** When a run was: "Just now", or "5 minutes ago". */
@Composable
internal fun runAge(activityAt: Double?): String {
    val age = ageOf(activityAt) ?: return ""
    return if (age.now) stringResource(Res.string.sessions_just_now_alone) else agoPhrase(age)
}

/** When the job runs, in a sentence or two under its name: "Weekdays at 09:00. Next, in 21 hours."; null when nothing is known. */
@Composable
private fun CronJob.whenItRuns(now: Long): String? {
    val schedule = scheduleWords()
    val then = when {
        paused -> stringResource(Res.string.moon_pages_job_paused)
        state == "completed" -> stringResource(Res.string.moon_pages_job_finished)
        else -> nextRunEpochSeconds?.let { untilWords(it, now) }
    }
    return if (schedule != null && then != null) stringResource(Res.string.moon_pages_two_sentences, schedule, then) else schedule ?: then
}

/** The job's schedule as the start of a sentence: "Weekdays at 09:00", "Every 30 minutes"; null when the gateway doesn't say. */
@Composable
private fun CronJob.scheduleWords(): String? {
    val display = scheduleDisplay.trim().takeIf { it.isNotEmpty() && it != "?" } ?: return null
    val every = remember(display) { readTimes(display) as? JobTimes.Every } ?: return readableScheduleText(display).replaceFirstChar { it.uppercase() }
    val minutes = every.minutes
    val (unit, count) = when {
        minutes % DAY_MINUTES == 0L -> Res.plurals.moon_pages_every_days to minutes / DAY_MINUTES
        minutes % 60 == 0L -> Res.plurals.moon_pages_every_hours to minutes / 60
        else -> Res.plurals.moon_pages_every_minutes to minutes
    }
    return pluralStringResource(unit, count.toInt(), count.toInt())
}

/**
 * How far off a run is, in the one unit people would say it in: minutes within the hour, hours until the day after
 * tomorrow, then days of the calendar; 0 minutes once it is due.
 */
internal fun untilRun(at: LocalMoment, now: LocalMoment, seconds: Double): Age {
    val minutes = (seconds / 60).roundToLong()
    val days = at.epochDay - now.epochDay
    return when {
        minutes < 1 -> Age(0, AgeUnit.Minute)
        minutes < 60 -> Age(minutes, AgeUnit.Minute)
        days < 2 -> Age((minutes / 60.0).roundToLong(), AgeUnit.Hour)
        else -> Age(days, AgeUnit.Day)
    }
}

/** "Next, in 21 hours", or "Due now" for one whose time has come. */
@Composable
private fun untilWords(epochSeconds: Double, nowMillis: Long): String {
    val until = remember(epochSeconds, nowMillis) { untilRun(localMoment((epochSeconds * 1000).toLong()), localMoment(nowMillis), epochSeconds - nowMillis / 1000.0) }
    if (until.now) return stringResource(Res.string.moon_pages_next_now)
    val unit = when (until.unit) {
        AgeUnit.Minute -> Res.plurals.moon_pages_next_minutes
        AgeUnit.Hour -> Res.plurals.moon_pages_next_hours
        else -> Res.plurals.moon_pages_next_days
    }
    return pluralStringResource(unit, until.count.toInt(), until.count.toInt())
}

/** The patterns [dayAndClock] fills: the days with a name of their own take the clock, [on] a weekday or a date and the clock. */
internal class DayPatterns(val today: String, val tomorrow: String, val yesterday: String, val on: String)

/** A run's moment as one says it: "Tomorrow at 7:00", "Thursday at 7:00" within a week either way, else the date. */
internal fun dayAndClock(at: LocalMoment, now: LocalMoment, use24Hour: Boolean, patterns: DayPatterns, words: TimeWords = TimeWords.current): String {
    val clock = clockTime(at, use24Hour, words)
    return when (at.epochDay - now.epochDay) {
        0L -> fill(patterns.today, clock)
        1L -> fill(patterns.tomorrow, clock)
        -1L -> fill(patterns.yesterday, clock)
        in -6L..6L -> fill(patterns.on, words.weekdays[at.dayOfWeek - 1], clock)
        else -> {
            val date = fill(words.monthDay, words.monthsShort[at.month - 1], at.day)
            fill(patterns.on, if (at.year == now.year) date else fill(words.withYear, date, at.year), clock)
        }
    }
}

/** The [DayPatterns] of the app's language. */
@Composable
internal fun dayPatterns(): DayPatterns = DayPatterns(
    today = stringResource(Res.string.moon_pages_today_at),
    tomorrow = stringResource(Res.string.moon_pages_tomorrow_at),
    yesterday = stringResource(Res.string.moon_pages_yesterday_at),
    on = stringResource(Res.string.moon_pages_day_at),
)

/** [dayAndClock] of a moment the gateway names, by this device's clock. */
@Composable
internal fun momentWords(epochSeconds: Double, nowMillis: Long): String =
    dayAndClock(localMoment((epochSeconds * 1000).toLong()), localMoment(nowMillis), uses24HourClock(), dayPatterns())

/**
 * A row's time, short enough to stand beside the job's name: the clock for one that runs daily or more often ([byTheClock])
 * or still today, the weekday within the week, else the day.
 */
internal fun rowTime(at: LocalMoment, today: LocalMoment, byTheClock: Boolean, use24Hour: Boolean, words: TimeWords = TimeWords.current): String = when {
    byTheClock || at.epochDay <= today.epochDay -> clockTime(at, use24Hour, words)
    at.epochDay - today.epochDay < 7 -> words.weekdaysShort[at.dayOfWeek - 1]
    else -> fill(words.monthDay, words.monthsShort[at.month - 1], at.day)
}

/**
 * When a job runs, read from the words its schedule is written in, so that the days ahead can be drawn before the gateway
 * has worked them out. Only the forms the gateway takes that need nothing but a calendar.
 */
internal sealed interface JobTimes {
    /** Again and again, [minutes] apart. */
    data class Every(val minutes: Long) : JobTimes

    /** Once, [minutes] after it's saved. */
    data class After(val minutes: Long) : JobTimes

    /** Once, [minute] minutes into the day [epochDay]. */
    data class Once(val epochDay: Long, val minute: Int) : JobTimes

    /** By the clock, at each of [hours] and [minutes] on the days that match; [weekdays] run from 0, Sunday, to 6. */
    data class Clock(
        val minutes: List<Int>,
        val hours: List<Int>,
        val days: List<Int> = EVERY_DAY,
        val months: List<Int> = EVERY_MONTH,
        val weekdays: List<Int> = EVERY_WEEKDAY,
    ) : JobTimes {
        /** The times of day it runs at, in minutes from midnight. */
        val clocks: List<Long> get() = hours.flatMap { hour -> minutes.map { hour * 60L + it } }

        fun runsOn(epochDay: Long): Boolean {
            val (_, month, day) = isoDateOf(epochDay).split('-').map { it.toInt() }
            val weekday = (yearRecap5Weekday(epochDay) + 1) % 7
            if (month !in months) return false
            // Cron takes either when a line names days of the month and of the week both.
            return if (days.size < 31 && weekdays.size < 7) day in days || weekday in weekdays else day in days && weekday in weekdays
        }
    }
}

private val EVERY_DAY = (1..31).toList()
private val EVERY_MONTH = (1..12).toList()
private val EVERY_WEEKDAY = (0..6).toList()

private const val DAY_MINUTES = 24 * 60L

/** Reads a schedule as the gateway does: five cron fields, "every 2h", "every monday 9am", "in 30m", a date and a clock. Null for what only the gateway can tell. */
internal fun readTimes(schedule: String): JobTimes? {
    val words = schedule.trim().lowercase().replace(SPACES, " ")
    val fields = words.split(' ')
    if (fields.size == 5 && fields.all { field -> field.all { it.isDigit() || it in "*/,-" } }) return cronTimes(fields)
    if (words.startsWith("every ")) {
        val rest = words.removePrefix("every ")
        return spanMinutes(rest)?.let { JobTimes.Every(it) } ?: namedDay(rest)
    }
    return onceAt(words) ?: spanMinutes(words.removePrefix("in "))?.let { JobTimes.After(it) }
}

private val SPACES = Regex("\\s+")
private val SPAN = Regex("(\\d{1,6}) ?(m|mins?|minutes?|h|hrs?|hours?|d|days?)")
private val NAMED_DAY = Regex("([a-z]+)(?: at)? (\\d{1,2})(?::(\\d{2}))? ?(am|pm)?")
private val DATE_AND_CLOCK = Regex("(\\d{4}-\\d{2}-\\d{2})[t ](\\d{2}):(\\d{2})(?::00)?")
private val WEEKDAY_NAMES = listOf("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday")

/** "30m", "2 hours", "1 day" in minutes. */
private fun spanMinutes(words: String): Long? {
    val (count, unit) = SPAN.matchEntire(words)?.destructured ?: return null
    val minutes = count.toLong() * when (unit.first()) {
        'm' -> 1L
        'h' -> 60L
        else -> DAY_MINUTES
    }
    return minutes.takeIf { it > 0 }
}

/** "monday 9am", "weekday at 18:30", "day 7:00". */
private fun namedDay(words: String): JobTimes? {
    val (day, hour, minute, half) = NAMED_DAY.matchEntire(words)?.destructured ?: return null
    val weekdays = when (day) {
        "day" -> EVERY_WEEKDAY
        "weekday" -> (1..5).toList()
        else -> listOf(WEEKDAY_NAMES.indexOfFirst { it == day || it.take(3) == day }.takeIf { it >= 0 } ?: return null)
    }
    val h = hour.toInt()
    val m = minute.ifEmpty { "0" }.toInt()
    if (m > 59 || h > 23 || half.isNotEmpty() && h !in 1..12) return null
    return JobTimes.Clock(minutes = listOf(m), hours = listOf(if (half.isEmpty()) h else h % 12 + if (half == "pm") 12 else 0), weekdays = weekdays)
}

/** "2027-02-03t14:00", without a zone. */
private fun onceAt(words: String): JobTimes.Once? {
    val (date, hour, minute) = DATE_AND_CLOCK.matchEntire(words)?.destructured ?: return null
    if (hour.toInt() > 23 || minute.toInt() > 59) return null
    return dayNumber(date)?.let { JobTimes.Once(it, hour.toInt() * 60 + minute.toInt()) }
}

/** The day [date] ("2027-02-03") names, in days since 1970; null for one that no calendar has. */
internal fun dayNumber(date: String): Long? {
    val parts = date.split('-').map { it.toIntOrNull() ?: return null }
    if (parts.size != 3) return null
    val (year, month, day) = parts
    // Near enough by the average month; the calendar itself then says which day it is, and that there is one.
    val about = ((year - 1970) * 365.2425 + (month - 1) * 30.44 + day).toLong()
    return (about - 4..about + 4).firstOrNull { isoDateOf(it) == date }
}

private fun cronTimes(fields: List<String>): JobTimes? {
    val minutes = cronField(fields[0], 0..59) ?: return null
    val hours = cronField(fields[1], 0..23) ?: return null
    val days = cronField(fields[2], 1..31) ?: return null
    val months = cronField(fields[3], 1..12) ?: return null
    // Sunday is 0 and 7 both.
    val weekdays = cronField(fields[4], 0..7)?.map { it % 7 }?.distinct() ?: return null
    return JobTimes.Clock(minutes, hours, days, months, weekdays)
}

/** The numbers one cron field names, in order: all of [range] for a star, "1,15", "9-17", and any of them with a step after a slash. */
private fun cronField(field: String, range: IntRange): List<Int>? {
    val numbers = field.split(',').flatMap { part ->
        val span = part.substringBefore('/')
        val stepped = '/' in part
        val stride = if (stepped) (part.substringAfter('/').toIntOrNull() ?: return null) else 1
        val first = if (span == "*") range.first else (span.substringBefore('-').toIntOrNull() ?: return null)
        val last = when {
            span == "*" -> range.last
            '-' in span -> span.substringAfter('-').toIntOrNull() ?: return null
            // One number with a step goes on to the end.
            stepped -> range.last
            else -> first
        }
        if (stride < 1 || first !in range || last !in range || first > last) return null
        (first..last step stride).toList()
    }
    return numbers.distinct().sorted()
}

/** The next [count] times it runs after [now], by the clock [now] was read from; one for what runs once, none when that has passed. */
internal fun JobTimes.nextRuns(now: LocalMoment, count: Int = 3): List<LocalMoment> {
    val minute = now.hour * 60L + now.minute
    return when (this) {
        is JobTimes.Every -> (1..count).map { momentOf(now.epochDay, minute + minutes * it) }
        is JobTimes.After -> listOf(momentOf(now.epochDay, minute + minutes))
        is JobTimes.Once -> if (epochDay > now.epochDay || epochDay == now.epochDay && this.minute > minute) listOf(momentOf(epochDay, this.minute.toLong())) else emptyList()
        is JobTimes.Clock -> (now.epochDay..now.epochDay + DAYS_AHEAD).asSequence()
            .filter { runsOn(it) }
            .flatMap { day -> clocks.asSequence().filter { day > now.epochDay || it > minute }.map { momentOf(day, it) } }
            .take(count)
            .toList()
    }
}

/** How far ahead a run is looked for: past the longest gap between two 29ths of February. */
private const val DAYS_AHEAD = 8 * 366L

/** The moment [minute] minutes from the start of the day [epochDay], carried over into the days around it. */
private fun momentOf(epochDay: Long, minute: Long): LocalMoment {
    val on = epochDay + minute.floorDiv(DAY_MINUTES)
    val (year, month, day) = isoDateOf(on).split('-').map { it.toInt() }
    val clock = minute.mod(DAY_MINUTES).toInt()
    return LocalMoment(on, year, month, day, yearRecap5Weekday(on) + 1, clock / 60, clock % 60)
}

/** This moment by a clock that is [minutes] ahead. */
private fun LocalMoment.shifted(minutes: Long): LocalMoment = momentOf(epochDay, hour * 60L + minute + minutes)

/** Whether the words make a run at [at] that others follow. */
private fun JobTimes.makes(at: LocalMoment): Boolean = when (this) {
    is JobTimes.Every -> true
    is JobTimes.Clock -> runsOn(at.epochDay) && (at.hour * 60L + at.minute) in clocks
    is JobTimes.After, is JobTimes.Once -> false
}

/** When the gateway has planned the job's next run, in epoch milliseconds. */
private val CronJob.nextRunMillis: Long? get() = nextRunEpochSeconds?.let { (it * 1000).toLong() }

/** The time zone the job names for itself; empty where its words are read by the gateway's clock. */
private val CronJob.ownZone: String get() = timezone?.trim().orEmpty()

/**
 * How many minutes the clock [moment] reads is ahead of the one this job's words are read by: its own time zone's, else the
 * gateway's, by which the gateway also writes its times ("2027-02-03T09:00:00+01:00"). Null where no planned run tells.
 */
private fun CronJob.clockAhead(moment: (epochMillis: Long) -> LocalMoment): Long? {
    val at = nextRunMillis ?: return null
    val here = moment(at)
    val there = if (ownZone.isNotEmpty()) {
        momentIn(ownZone, at)
    } else {
        onceAt(nextRunAt.orEmpty().take(16).lowercase())?.let { momentOf(it.epochDay, it.minute.toLong()) }
    }
    return there?.let { (here.epochDay - it.epochDay) * DAY_MINUTES + (here.hour - it.hour) * 60 + here.minute - it.minute }
}

/**
 * The next [count] runs of what the job form holds, read from the words of its [schedule] so that they show before anything
 * is saved, and said by the clock [moment] reads. A [job] saved with its schedule and its time [zone] as they are keeps the
 * run the gateway has planned for it, so its runs go on from that one. Where no [zone] is named the words are read by the
 * gateway's clock: this job's planned run tells how far off that is, else the soonest of all its [jobs].
 */
internal fun formRuns(
    schedule: String,
    zone: String,
    job: CronJob?,
    jobs: List<CronJob>,
    nowMillis: Long,
    count: Int = 3,
    moment: (epochMillis: Long) -> LocalMoment,
): List<LocalMoment> {
    val times = readTimes(schedule)
    val tellers = if (zone.isEmpty()) listOfNotNull(job) + jobs.sortedBy { it.nextRunMillis ?: Long.MAX_VALUE } else emptyList()
    val ahead = tellers.filter { it.ownZone.isEmpty() }.firstNotNullOfOrNull { it.clockAhead(moment) } ?: 0L
    val kept = job?.takeIf { it.willRun && schedule == it.editableSchedule && zone == it.ownZone }?.nextRunMillis?.takeIf { it > nowMillis }
    if (kept == null) return times?.nextRuns(moment(nowMillis).shifted(-ahead), count).orEmpty().map { it.shifted(ahead) }
    val first = moment(kept)
    val there = first.shifted(-ahead)
    // A run the words don't make, one asked for by hand say, tells nothing of those that follow.
    val later = if (times != null && times.makes(there)) times.nextRuns(there, count - 1) else emptyList()
    return listOf(first) + later.map { it.shifted(ahead) }
}

/**
 * What runs on each of the seven days from [today], in the jobs' own order: nothing paused, finished or stopped. The days are
 * those of the clock [moment] reads. A schedule that can't be read here shows only on the day of its next run, which the
 * gateway names.
 */
internal fun jobWeek(jobs: List<CronJob>, today: Long, moment: (epochMillis: Long) -> LocalMoment): List<List<CronJob>> {
    val running = jobs.filter { it.willRun }.map { WeekJob(it, moment) }
    return List(7) { i -> running.filter { it.runsOn(today + i) }.map { it.job } }
}

/** A [job] of the week, with the day of its next run and how far the week's clock is ahead of the one its words are read by. */
private class WeekJob(val job: CronJob, moment: (epochMillis: Long) -> LocalMoment) {
    private val times = readTimes(job.editableSchedule)
    private val next = job.nextRunMillis?.let { moment(it).epochDay }
    private val ahead = job.clockAhead(moment) ?: 0L

    fun runsOn(day: Long): Boolean = when {
        times is JobTimes.Clock -> times.clocks.any { times.runsOn(day - (it + ahead).floorDiv(DAY_MINUTES)) }
        times is JobTimes.Every && times.minutes <= DAY_MINUTES -> true
        times is JobTimes.Every && next != null -> day >= next && (day - next) % (times.minutes / DAY_MINUTES) == 0L
        else -> day == next
    }
}

/** The common five-field cron shapes, read: [time] is the 24-hour "09:00", or several, "09:00, 18:00". */
internal sealed interface ReadableSchedule {
    data class Daily(val time: String) : ReadableSchedule
    data class Weekdays(val time: String) : ReadableSchedule

    /** Each week on [day], 0 for Sunday to 6 for Saturday. */
    data class Weekly(val day: Int, val time: String) : ReadableSchedule

    /** Anything else, and the gateway's own phrasings like "every 30m", as they are. */
    data class AsIs(val display: String) : ReadableSchedule
}

/** Reads the common five-field cron shapes ("0 9 * * *" → daily at 09:00); anything else passes through. */
internal fun readableSchedule(display: String): ReadableSchedule {
    val asIs = ReadableSchedule.AsIs(display)
    val fields = display.trim().split(Regex("\\s+"))
    if (fields.size != 5) return asIs
    val (minute, hour, dayOfMonth, month, dayOfWeek) = fields
    val m = minute.toIntOrNull() ?: return asIs
    // One hour or a list of them: Luna's own brief job runs at "0 9,18 * * *".
    val hours = hour.split(',').map { it.toIntOrNull() ?: return asIs }
    if (dayOfMonth != "*" || month != "*" || m !in 0..59 || hours.any { it !in 0..23 }) return asIs
    val time = hours.distinct().sorted().joinToString(", ") { h -> "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}" }
    return when (dayOfWeek) {
        "*" -> ReadableSchedule.Daily(time)
        "1-5" -> ReadableSchedule.Weekdays(time)
        else -> dayOfWeek.toIntOrNull()?.takeIf { it >= 0 }?.let { ReadableSchedule.Weekly(it % 7, time) } ?: asIs
    }
}

/** [display] in plain words where it's a common shape: "Daily at 09:00", "Mondays at 07:05". */
@Composable
internal fun readableScheduleText(display: String): String = when (val s = readableSchedule(display)) {
    is ReadableSchedule.Daily -> stringResource(Res.string.sessions_schedule_daily, s.time)
    is ReadableSchedule.Weekdays -> stringResource(Res.string.sessions_schedule_weekdays, s.time)
    is ReadableSchedule.Weekly -> stringResource(WEEKLY[s.day], s.time)
    is ReadableSchedule.AsIs -> s.display
}

private val WEEKLY = listOf(
    Res.string.sessions_schedule_sundays,
    Res.string.sessions_schedule_mondays,
    Res.string.sessions_schedule_tuesdays,
    Res.string.sessions_schedule_wednesdays,
    Res.string.sessions_schedule_thursdays,
    Res.string.sessions_schedule_fridays,
    Res.string.sessions_schedule_saturdays,
)
