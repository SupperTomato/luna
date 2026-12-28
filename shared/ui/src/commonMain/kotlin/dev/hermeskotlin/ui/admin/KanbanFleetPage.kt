package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.KanbanAssignees
import dev.hermeskotlin.core.admin.KanbanBoard
import dev.hermeskotlin.core.admin.KanbanBoards
import dev.hermeskotlin.core.admin.KanbanDiagnosticsList
import dev.hermeskotlin.core.admin.KanbanFleetApi
import dev.hermeskotlin.core.admin.KanbanOrchestration
import dev.hermeskotlin.core.admin.KanbanStats
import dev.hermeskotlin.core.admin.KanbanTaskDiagnostics
import dev.hermeskotlin.core.admin.KanbanWorkers
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.kanban4.Kanban4Workflow
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.eink4.eInk4Grey
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.workspace.LineWord
import dev.hermeskotlin.ui.workspace.PartName
import dev.hermeskotlin.ui.workspace.WordKey
import dev.hermeskotlin.ui.workspace.WordLine
import dev.hermeskotlin.ui.workspace.rowPress
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class KanbanFleetUiState(
    val boards: KanbanBoards? = null,
    /** The board looked at; null is the gateway's current one. */
    val board: String? = null,
    val stats: KanbanStats? = null,
    val workers: KanbanWorkers? = null,
    val diagnostics: KanbanDiagnosticsList? = null,
    val assignees: KanbanAssignees? = null,
    val orchestration: KanbanOrchestration? = null,
    val dispatch: List<String>? = null,
    val loading: Boolean = false,
    val loadError: AdminNotice? = null,
)

/** The Kanban plugin's fleet: boards, numbers, running workers, tasks in trouble, assignees, dispatch, orchestration. */
class KanbanFleetViewModel(private val api: KanbanFleetApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(KanbanFleetUiState())
    val state: StateFlow<KanbanFleetUiState> = _state.asStateFlow()

    private var reading: Job? = null

    internal fun boundTo(url: GatewayUrl, p: String?) = gateway == url && profile == p

    override fun reset() {
        reading?.cancel()
        _state.value = KanbanFleetUiState()
    }

    override fun refresh() {
        reading?.cancel()
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.boards(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { boards ->
            val board = _state.value.board?.takeIf { slug -> boards.boards.any { it.slug == slug && !it.archived } }
            _state.value = KanbanFleetUiState(boards = boards, board = board, loading = true)
            readBoard()
        }
    }

    fun pickBoard(slug: String) {
        if (busy.value != null) return
        dismissNotice()
        _state.value = KanbanFleetUiState(boards = _state.value.boards, board = slug, loading = true)
        readBoard()
    }

    private fun readBoard() {
        val url = gateway ?: return
        val p = profile
        val board = _state.value.board ?: _state.value.boards?.current
        fun ok() = boundTo(url, p) && (_state.value.board ?: _state.value.boards?.current) == board
        fun <T> read(result: ApiResult<T>): T? {
            if (result is ApiResult.Success) return result.value
            if (ok()) failure(result)?.let { e -> _state.update { it.copy(loadError = it.loadError ?: e) } }
            return null
        }
        reading?.cancel()
        reading = viewModelScope.launch {
            read(api.stats(url, p, board))?.let { v -> if (ok()) _state.update { it.copy(stats = v) } }
            read(api.workers(url, p, board))?.let { v -> if (ok()) _state.update { it.copy(workers = v) } }
            read(api.diagnostics(url, p, board))?.let { v -> if (ok()) _state.update { it.copy(diagnostics = v) } }
            read(api.assignees(url, p, board))?.let { v -> if (ok()) _state.update { it.copy(assignees = v) } }
            val settings = read(api.orchestration(url, p))
            if (ok()) _state.update { it.copy(orchestration = settings, loading = false) }
        }
    }

    fun dispatch(dryRun: Boolean) {
        val board = _state.value.board ?: _state.value.boards?.current
        act(if (dryRun) "dry-run" else "dispatch", { url, p -> api.dispatch(url, p, board, dryRun) }) { reply ->
            _state.update { it.copy(dispatch = KanbanFleetApi.dispatchSummary(reply)) }
            if (!dryRun) {
                notify(AdminNotice(res = Res.string.gwa3_kanban_dispatched))
                readBoard()
            }
        }
    }

    fun switchBoard(slug: String) = act("switch", { url, p -> api.switchBoard(url, p, slug) }) {
        notify(AdminNotice(res = Res.string.gwa3_kanban_switched, args = listOf(slug)))
        refresh()
    }

    fun setOrchestration(orchestrator: String? = null, assignee: String? = null, decompose: Boolean? = null, promote: Boolean? = null) =
        act("orchestration", { url, p -> api.setOrchestration(url, p, orchestrator, assignee, decompose, promote) }) { o ->
            _state.update { it.copy(orchestration = o) }
            notify(AdminNotice(res = Res.string.gwa3_saved))
        }
}

@Composable
internal fun KanbanFleetPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: KanbanFleetViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state = model.state.collectAsStateWithLifecycle().value
    if (!model.boundTo(gateway, profile)) return
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val shownBoard = state.board ?: state.boards?.current
    val confirm = key(gateway, profile, shownBoard) { rememberAdminConfirm() }
    val forms = key(gateway, profile) { rememberAdminForm() }
    var open by rememberSaveable(gateway.value, profile) { mutableStateOf(false) }
    var target by rememberSaveable(gateway.value, profile) { mutableStateOf<String?>(null) }
    var targetBoard by rememberSaveable(gateway.value, profile) { mutableStateOf<String?>(null) }
    val current = stringResource(Res.string.gwa3_kanban_make_current)
    val currentDetail = stringResource(Res.string.gwa3_kanban_make_current_detail, state.boards?.boards?.firstOrNull { it.slug == shownBoard }?.label.orEmpty())
    val dispatch = stringResource(Res.string.gwa3_kanban_dispatch_now)
    val dispatchDetail = stringResource(Res.string.gwa3_kanban_dispatch_detail)
    AdminScaffold(stringResource(Res.string.gwa3_kanban), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
        val error = state.loadError
        if (state.boards == null) {
            if (error != null) AdminLoadError(error.takeUnless { it.res == Res.string.gwadmin_not_on_gateway } ?: AdminNotice(res = Res.string.gwa3_kanban_missing, error = true), model::refresh)
            else AdminLoading()
            return@AdminScaffold
        }
        AdminNoticeLine(notice)
        AdminNoticeLine(error)
        KanbanFleetView(
            state = state,
            shownBoard = shownBoard,
            busy = busy,
            onPickBoard = model::pickBoard,
            onOpenBoard = { task ->
                targetBoard = shownBoard
                target = task
                open = true
            },
            onMakeCurrent = { board -> confirm.ask(AdminAsk(current, currentDetail, current) { model.switchBoard(board.slug) }) },
            onDryRun = { model.dispatch(dryRun = true) },
            onDispatch = { confirm.ask(AdminAsk(dispatch, dispatchDetail, dispatch) { model.dispatch(dryRun = false) }) },
        )
        state.orchestration?.let { o -> OrchestrationSection(o, busy, confirm, forms, model) }
    }
    AdminConfirmDialog(confirm)
    AdminFormDialog(forms.form, forms::dismiss)
    if (open) {
        Kanban4BoardPage(
            gateway, profile, onBack = { open = false; model.refresh() }, onSessionExpired = onSessionExpired,
            focusBoard = targetBoard, focusTask = target,
        )
    }
}

/**
 * The fleet at a glance: the boards as a line of words, how many tasks the one shown holds, and the key to it; then who
 * works now, which tasks are in trouble, who takes tasks at all, and the dispatcher. A tap on a task opens it on its
 * board. Drawn from [state] alone, for previews and snapshots.
 */
@Composable
internal fun ColumnScope.KanbanFleetView(
    state: KanbanFleetUiState,
    shownBoard: String?,
    busy: String?,
    onPickBoard: (String) -> Unit,
    /** Opens the board, at a task when one is given. */
    onOpenBoard: (task: String?) -> Unit,
    onMakeCurrent: (KanbanBoard) -> Unit,
    onDryRun: () -> Unit,
    onDispatch: () -> Unit,
) {
    val boards = state.boards?.boards.orEmpty().filterNot { it.archived }
    val board = boards.firstOrNull { it.slug == shownBoard }
    // A task only opens on a board that's known.
    val opens: (String) -> (() -> Unit)? = { task -> if (shownBoard.isNullOrBlank() || task.isBlank()) null else ({ onOpenBoard(task) }) }
    Column(Modifier.fillMaxWidth().eInk4Grey(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (boards.size > 1) {
            WordLine(boards.map { LineWord(it.slug, it.label, it.total) }, picked = shownBoard.orEmpty(), onPick = onPickBoard, modifier = Modifier.reach(LunaHermesEdge, LunaHermesEdge))
        }
        state.stats?.let { stats ->
            val total = stats.byStatus.values.sum()
            LunaHermesStat("$total", pluralStringResource(Res.plurals.moon_workspace_tasks_on, total, board?.label ?: shownBoard.orEmpty()), Modifier.padding(horizontal = LunaHermesInset), big = true)
        }
        Column(Modifier.padding(horizontal = LunaHermesInset), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            state.stats?.let { stats ->
                val lanes = kanbanLaneCounts(stats.byStatus)
                if (lanes.isNotEmpty()) Text(lanes, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                stats.oldestReadyAgeSeconds?.let {
                    Text(
                        stringResource(Res.string.moon_workspace_oldest_ready, durationText(it)),
                        style = Theme[typography][bodySmall], color = Theme[colors][if (it > 3_600) warning else textTertiary],
                    )
                }
            }
            if (board != null) {
                val project = board.projectName?.takeIf { it.isNotBlank() }
                val used = stringResource(Res.string.gwa3_kanban_current).takeIf { board.current }
                // Alone it starts the line; after a project's name it goes on with it.
                val facts = if (project == null) used?.replaceFirstChar { it.uppercase() } else listOfNotNull(project, used).joinToString(", ")
                if (facts != null) Text(facts, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                board.defaultWorkdir?.takeIf { it.isNotBlank() }?.let { path ->
                    CopyableOnDesktop { Text(path, style = Theme[typography][code], color = Theme[colors][textTertiary]) }
                }
                if (!board.current) WordKey(stringResource(Res.string.gwa3_kanban_make_current), onClick = { onMakeCurrent(board) }, enabled = busy == null)
            }
        }
        Button(
            stringResource(Res.string.files4_kanban_open_board), onClick = { onOpenBoard(null) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset), size = ButtonSize.Large,
        )
    }
    state.workers?.let { running ->
        KanbanFleetPart(stringResource(Res.string.moon_workspace_at_work), running.count.takeIf { it > 0 }) {
            if (running.workers.isEmpty()) AdminHint(stringResource(Res.string.gwa3_kanban_no_workers))
            running.workers.forEach { worker ->
                val who = worker.profile ?: worker.taskAssignee
                KanbanFleetRow(
                    seed = who ?: worker.taskId,
                    mark = WorldMark(0.5f, PhaseTone.Working),
                    title = worker.taskTitle?.takeIf { it.isNotBlank() } ?: worker.taskId,
                    quiet = listOfNotNull(who, worker.workerPid?.let { "pid $it" }, worker.taskId.takeIf { it.isNotBlank() }).joinToString(", "),
                    onClick = opens(worker.taskId),
                    clickLabel = stringResource(Res.string.tasks85_open_task),
                )
            }
        }
    }
    state.diagnostics?.diagnostics?.takeIf { it.isNotEmpty() }?.let { troubled ->
        // The plugin counts individual signals, not affected cards.
        KanbanFleetPart(stringResource(Res.string.moon_workspace_in_trouble), troubled.size) {
            troubled.forEach { task -> KanbanTroubled(task, opens(task.taskId)) }
        }
    }
    state.assignees?.assignees?.takeIf { it.isNotEmpty() }?.let { people ->
        KanbanFleetPart(stringResource(Res.string.gwa3_kanban_assignees)) {
            people.forEach { who -> KanbanFleetRow(who.name, null, who.name, kanbanLaneCounts(who.counts), onClick = null) }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PartName(stringResource(Res.string.gwa3_kanban_dispatch))
            Text(stringResource(Res.string.gwa3_kanban_dispatch_hint), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        LunaHermesActions {
            Button(stringResource(Res.string.gwa3_kanban_dispatch_now), onDispatch, variant = ButtonVariant.Secondary, enabled = busy == null, loading = busy == "dispatch")
            Button(stringResource(Res.string.gwa3_kanban_dry_run), onDryRun, variant = ButtonVariant.Ghost, enabled = busy == null, loading = busy == "dry-run")
        }
        state.dispatch?.let { AdminOutput(it, Modifier.clip(RoundedCornerShape(Theme[radii][radiusMedium]))) }
    }
}

/** How many tasks each lane holds, in the board's order and the lanes' own words, the empty ones left out: "To do 4, Running 2". */
@Composable
private fun kanbanLaneCounts(counts: Map<String, Int>): String =
    kanbanLaneOrder(counts).map { (lane, count) -> "${kanban4LaneName(lane)} $count" }.joinToString(", ")

/** [counts] in the board's order, lanes it doesn't know after those it does, and without the empty ones. */
internal fun kanbanLaneOrder(counts: Map<String, Int>): List<Pair<String, Int>> =
    counts.toList().filter { it.second > 0 }.sortedBy { (lane, _) -> Kanban4Workflow.LANES.indexOf(lane).let { if (it < 0) Kanban4Workflow.LANES.size else it } }

@Composable
private fun KanbanFleetPart(name: String, count: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().eInk4Grey()) {
        PartName(name, Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, bottom = 4.dp), count = count)
        content()
    }
}

/** Somebody of the fleet, or their task: their world, what it's about, a quiet line, and [more] under it. Opens what it's about when it can. */
@Composable
private fun KanbanFleetRow(
    seed: String,
    mark: WorldMark?,
    title: String,
    quiet: String,
    onClick: (() -> Unit)?,
    clickLabel: String? = null,
    more: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.handCursor().clickable(interactionSource = null, indication = rowPress(shape), onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
                } else Modifier,
            )
            .padding(horizontal = LunaHermesInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        World(seed, size = 40.dp, mark = mark)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][text])
            if (quiet.isNotEmpty()) Text(quiet, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            if (more != null) Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = more)
        }
    }
}

/** A task in trouble: what the gateway noticed about it, in its words, and the commands it suggests to run on its computer. */
@Composable
private fun KanbanTroubled(task: KanbanTaskDiagnostics, onClick: (() -> Unit)?) {
    val lane = task.taskStatus?.takeIf { it.isNotBlank() }
    KanbanFleetRow(
        seed = task.taskAssignee?.takeIf { it.isNotBlank() } ?: task.taskId,
        mark = WorldMark(1f, PhaseTone.NeedsYou),
        title = task.taskTitle?.takeIf { it.isNotBlank() } ?: task.taskId,
        quiet = listOfNotNull(lane?.let { kanban4LaneName(it) }, task.taskAssignee?.takeIf { it.isNotBlank() }).joinToString(", "),
        onClick = onClick,
        clickLabel = stringResource(Res.string.tasks85_recovery),
    ) {
        task.diagnostics.forEach { KanbanTrouble(it.text, it.detail, it.severity) }
        task.diagnostics.flatMap { it.actions }.filter { it.kind == "cli_hint" }.mapNotNull { it.command }.distinct().forEach { command ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Theme[radii][radiusSmall])).background(Theme[colors][well]).padding(horizontal = 12.dp, vertical = 10.dp)) {
                CopyableOnDesktop { Text(command, style = Theme[typography][code], color = Theme[colors][textSecondary]) }
            }
        }
    }
}

@Composable
private fun OrchestrationSection(o: KanbanOrchestration, busy: String?, confirm: AdminConfirmState, forms: AdminFormState, model: KanbanFleetViewModel) {
    val save = stringResource(Res.string.gwa3_save)
    val hint = stringResource(Res.string.gwa3_kanban_profile_hint)
    LunaGroup(stringResource(Res.string.gwa3_kanban_orchestration)) {
        val orchestrator = stringResource(Res.string.gwa3_kanban_orchestrator)
        LunaValueRow(orchestrator, null, o.orchestratorProfile.ifBlank { o.resolvedOrchestratorProfile.orEmpty() }, onClick = {
            if (busy == null) forms.open(AdminForm(orchestrator, hint, listOf(AdminField("v", orchestrator, initial = o.orchestratorProfile, required = false)), save) { v -> model.setOrchestration(orchestrator = v["v"].orEmpty()) })
        })
        Divider()
        val assignee = stringResource(Res.string.gwa3_kanban_default_assignee)
        LunaValueRow(assignee, null, o.defaultAssignee.ifBlank { o.resolvedDefaultAssignee.orEmpty() }, onClick = {
            if (busy == null) forms.open(AdminForm(assignee, hint, listOf(AdminField("v", assignee, initial = o.defaultAssignee, required = false)), save) { v -> model.setOrchestration(assignee = v["v"].orEmpty()) })
        })
        Divider()
        val decompose = stringResource(Res.string.gwa3_kanban_auto_decompose)
        val decomposeDetail = stringResource(Res.string.gwa3_kanban_change_detail, decompose)
        SwitchRow(decompose, null, checked = o.autoDecompose, onCheckedChange = { on -> confirm.ask(AdminAsk(decompose, decomposeDetail, save) { model.setOrchestration(decompose = on) }) }, enabled = busy == null)
        Divider()
        val promote = stringResource(Res.string.gwa3_kanban_auto_promote)
        val promoteDetail = stringResource(Res.string.gwa3_kanban_change_detail, promote)
        SwitchRow(promote, null, checked = o.autoPromoteChildren, onCheckedChange = { on -> confirm.ask(AdminAsk(promote, promoteDetail, save) { model.setOrchestration(promote = on) }) }, enabled = busy == null)
    }
}

/** A wait in seconds as "3 h 20 min" / "45 min" / "30 s". */
internal fun durationText(seconds: Long): String = when {
    seconds >= 3_600 -> "${seconds / 3_600} h ${seconds % 3_600 / 60} min"
    seconds >= 60 -> "${seconds / 60} min"
    else -> "$seconds s"
}
