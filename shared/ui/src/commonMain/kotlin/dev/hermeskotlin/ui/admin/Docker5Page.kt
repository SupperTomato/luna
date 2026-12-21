package dev.hermeskotlin.ui.admin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composables.icons.lucide.CirclePlay
import com.composables.icons.lucide.CircleStop
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Package
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.ScrollText
import com.composables.icons.lucide.X
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.Docker5Action
import dev.hermeskotlin.core.admin.Docker5Container
import dev.hermeskotlin.core.admin.Docker5Exception
import dev.hermeskotlin.core.admin.Docker5Failure
import dev.hermeskotlin.core.admin.Docker5Host
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.success
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.Section
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.mp.KoinPlatform

/** Why a read or a change failed, for the page's words. */
data class Docker5Problem(val kind: Docker5Failure, val detail: String = "")

/** A change that went through, or didn't: which, on what. */
data class Docker5Done(val action: Docker5Action, val container: String, val problem: Docker5Problem? = null)

data class Docker5UiState(
    /** `user@host` the commands run on; null until known. */
    val sshLabel: String? = null,
    val containers: List<Docker5Container>? = null,
    val loading: Boolean = false,
    val problem: Docker5Problem? = null,
    /** The container whose log is open, its lines, and how the last look went. */
    val logsFor: String? = null,
    val logs: List<String>? = null,
    val logsLoading: Boolean = false,
    val logsProblem: Docker5Problem? = null,
    /** The container a change runs on now, and how the last change went. */
    val acting: String? = null,
    val done: Docker5Done? = null,
)

/**
 * The Docker panel's state: the gateway computer's containers over SSH, a container's last log lines, and start, stop
 * or restart (one at a time; the page confirms with the exact command first). Nothing runs before the page opens.
 */
class Docker5ViewModel(private val host: Docker5Host?) : ViewModel() {
    private val _state = MutableStateFlow(Docker5UiState())
    val state: StateFlow<Docker5UiState> = _state.asStateFlow()
    private var gateway: String? = null
    private var listJob: Job? = null
    private var logsJob: Job? = null

    fun bind(gateway: String) {
        if (this.gateway == gateway) return
        this.gateway = gateway
        listJob?.cancel()
        logsJob?.cancel()
        _state.value = Docker5UiState()
        viewModelScope.launch {
            val ssh = host?.sshFor(gateway)
            if (this@Docker5ViewModel.gateway == gateway) _state.update { it.copy(sshLabel = ssh?.let { s -> "${s.user}@${s.host}" }) }
        }
        refresh()
    }

    fun refresh() {
        val g = gateway ?: return
        val h = host
        listJob?.cancel()
        _state.update { it.copy(loading = true, problem = null) }
        listJob = viewModelScope.launch {
            val result = attempt { h?.list(g) ?: throw Docker5Exception(Docker5Failure.NoWay) }
            if (gateway != g) return@launch
            _state.update { s ->
                result.fold(
                    { list -> s.copy(containers = list.sortedWith(compareByDescending<Docker5Container> { it.running }.thenBy { it.name.lowercase() }), loading = false) },
                    { p -> s.copy(loading = false, problem = p) },
                )
            }
        }
    }

    fun openLogs(container: String) {
        _state.update { it.copy(logsFor = container, logs = null, logsProblem = null) }
        refreshLogs()
    }

    fun refreshLogs() {
        val g = gateway ?: return
        val name = _state.value.logsFor ?: return
        val listed = _state.value.containers.orEmpty()
        logsJob?.cancel()
        _state.update { it.copy(logsLoading = true, logsProblem = null) }
        logsJob = viewModelScope.launch {
            val result = attempt { host?.logs(g, name, listed) ?: throw Docker5Exception(Docker5Failure.NoWay) }
            if (gateway != g || _state.value.logsFor != name) return@launch
            _state.update { s -> result.fold({ s.copy(logs = it, logsLoading = false) }, { s.copy(logsLoading = false, logsProblem = it) }) }
        }
    }

    fun closeLogs() {
        logsJob?.cancel()
        _state.update { it.copy(logsFor = null, logs = null, logsLoading = false, logsProblem = null) }
    }

    /** The exact command a change would run, for its confirmation; null when [container] isn't listed. */
    fun commandFor(action: Docker5Action, container: String): String? =
        host?.commandFor(action, container, _state.value.containers.orEmpty())

    /** Runs a change the page confirmed; a second while one runs is ignored. Reads the list again after. */
    fun act(action: Docker5Action, container: String) {
        val g = gateway ?: return
        if (_state.value.acting != null) return
        val listed = _state.value.containers.orEmpty()
        _state.update { it.copy(acting = container, done = null) }
        viewModelScope.launch {
            val result = attempt { host?.act(g, action, container, listed) ?: throw Docker5Exception(Docker5Failure.NoWay) }
            if (gateway != g) return@launch
            _state.update { it.copy(acting = null, done = Docker5Done(action, container, result.exceptionOrNull())) }
            refresh()
            if (_state.value.logsFor == container) refreshLogs()
        }
    }

    private class Attempt<T>(val value: T?, val problem: Docker5Problem?) {
        @Suppress("UNCHECKED_CAST")
        fun <R> fold(ok: (T) -> R, failed: (Docker5Problem) -> R): R = if (problem != null) failed(problem) else ok(value as T)
        fun exceptionOrNull(): Docker5Problem? = problem
    }

    private suspend fun <T> attempt(block: suspend () -> T): Attempt<T> = try {
        Attempt(block(), null)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Docker5Exception) {
        Attempt(null, Docker5Problem(e.kind, e.detail))
    } catch (e: Exception) {
        Attempt(null, Docker5Problem(Docker5Failure.Failed, e.message.orEmpty()))
    }
}

/** Whether [gateway] has an SSH way in the Docker panel can use (the hub shows it only then); read without running anything. */
@Composable
internal fun rememberDocker5Ready(gateway: String): Boolean {
    val host = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Docker5Host>() }.getOrNull() }
    val ready by produceState(false, host, gateway) { value = host?.sshFor(gateway) != null }
    return ready
}

@Composable
internal fun Docker5Page(gateway: String, onBack: () -> Unit, model: Docker5ViewModel = koinViewModel()) {
    LaunchedEffect(gateway) { model.bind(gateway) }
    val state by model.state.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    Docker5View(
        state,
        onBack = onBack,
        onRefresh = model::refresh,
        onLogs = model::openLogs,
        onRefreshLogs = model::refreshLogs,
        onCloseLogs = model::closeLogs,
        commandFor = model::commandFor,
        confirm = confirm,
        onAct = model::act,
    )
    AdminConfirmDialog(confirm)
}

/** The panel drawn from plain data (also for the snapshots). */
@Composable
internal fun Docker5View(
    state: Docker5UiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLogs: (String) -> Unit,
    onRefreshLogs: () -> Unit,
    onCloseLogs: () -> Unit,
    commandFor: (Docker5Action, String) -> String?,
    confirm: AdminConfirmState,
    onAct: (Docker5Action, String) -> Unit,
) {
    // The load error (EmptyState) scrolls on its own, so the page scrolls only once there is a list.
    AdminScaffold(stringResource(Res.string.dk5_title), onBack, subtitle = state.sshLabel, loading = state.loading, onRefresh = onRefresh, scroll = state.containers != null) {
        AdminHint(stringResource(Res.string.dk5_intro))
        state.done?.let { done ->
            AdminNoticeLine(
                if (done.problem == null) AdminNotice(raw = stringResource(Res.string.dk5_done, docker5Verb(done.action), done.container))
                else AdminNotice(raw = docker5ProblemText(done.problem), error = true),
            )
        }
        val list = state.containers
        val problem = state.problem
        if (list == null) {
            if (problem != null) AdminLoadError(AdminNotice(raw = docker5ProblemText(problem), error = true), onRefresh) else AdminLoading()
            return@AdminScaffold
        }
        if (problem != null) AdminNoticeLine(AdminNotice(raw = docker5ProblemText(problem), error = true))
        state.logsFor?.let { name -> Docker5Logs(name, state, onRefreshLogs, onCloseLogs) }
        Section(stringResource(Res.string.dk5_section, list.count { it.running }, list.size)) {
            if (list.isEmpty()) AdminValueRow(stringResource(Res.string.dk5_none), stringResource(Res.string.dk5_none_detail))
            list.forEachIndexed { i, c ->
                if (i > 0) Divider()
                Docker5Row(c, state.acting, commandFor, confirm, onLogs, onAct)
            }
        }
    }
}

@Composable
private fun Docker5Row(
    c: Docker5Container,
    acting: String?,
    commandFor: (Docker5Action, String) -> String?,
    confirm: AdminConfirmState,
    onLogs: (String) -> Unit,
    onAct: (Docker5Action, String) -> Unit,
) {
    val facts = listOf(c.status, c.ports.takeIf { it.isNotBlank() }).filterNotNull().joinToString(" · ")
    AdminItemRow(
        title = c.name,
        detail = c.image,
        icon = Lucide.Package,
        extra = facts,
        extraColor = if (c.running) Theme[colors][success] else Theme[colors][textTertiary],
    ) {
        val busy = acting != null
        Button(stringResource(Res.string.dk5_logs), onClick = { onLogs(c.name) }, size = ButtonSize.Small, variant = ButtonVariant.Ghost, leadingIcon = Lucide.ScrollText)
        val actions = if (c.running) listOf(Docker5Action.Restart, Docker5Action.Stop) else listOf(Docker5Action.Start)
        for (action in actions) {
            val command = commandFor(action, c.name) ?: continue
            val title = stringResource(Res.string.dk5_ask_title, docker5Verb(action), c.name)
            val message = stringResource(Res.string.dk5_ask_message, command)
            val ask = AdminAsk(title, message, docker5Verb(action), destructive = action != Docker5Action.Start) { onAct(action, c.name) }
            Button(
                docker5Verb(action),
                onClick = { confirm.ask(ask) },
                size = ButtonSize.Small,
                variant = if (action == Docker5Action.Start) ButtonVariant.Secondary else ButtonVariant.Ghost,
                leadingIcon = when (action) {
                    Docker5Action.Start -> Lucide.CirclePlay
                    Docker5Action.Stop -> Lucide.CircleStop
                    Docker5Action.Restart -> Lucide.RotateCcw
                },
                enabled = !busy,
                loading = acting == c.name,
            )
        }
    }
}

@Composable
private fun Docker5Logs(name: String, state: Docker5UiState, onRefresh: () -> Unit, onClose: () -> Unit) {
    Section(stringResource(Res.string.dk5_logs_of, name)) {
        AdminButtons {
            Button(stringResource(Res.string.gwadmin_refresh), onClick = onRefresh, size = ButtonSize.Small, variant = ButtonVariant.Secondary, leadingIcon = Lucide.RefreshCw, loading = state.logsLoading)
            Button(stringResource(Res.string.dk5_logs_close), onClick = onClose, size = ButtonSize.Small, variant = ButtonVariant.Ghost, leadingIcon = Lucide.X)
        }
        Divider()
        val logs = state.logs
        when {
            state.logsProblem != null -> AdminValueRow(stringResource(Res.string.dk5_logs_failed), docker5ProblemText(state.logsProblem), valueColor = Theme[colors][danger])
            logs == null -> AdminValueRow(stringResource(Res.string.dk5_logs_reading), "")
            logs.isEmpty() -> AdminValueRow(stringResource(Res.string.dk5_logs_empty), "")
            else -> AdminOutput(logs)
        }
    }
}

@Composable
internal fun docker5Verb(action: Docker5Action): String = stringResource(
    when (action) {
        Docker5Action.Start -> Res.string.dk5_start
        Docker5Action.Stop -> Res.string.dk5_stop
        Docker5Action.Restart -> Res.string.dk5_restart
    },
)

@Composable
internal fun docker5ProblemText(problem: Docker5Problem): String {
    val res: StringResource = when (problem.kind) {
        Docker5Failure.NoWay -> Res.string.dk5_fail_noway
        Docker5Failure.Unreachable -> Res.string.dk5_fail_unreachable
        Docker5Failure.Missing -> Res.string.dk5_fail_missing
        Docker5Failure.Denied -> Res.string.dk5_fail_denied
        Docker5Failure.DaemonDown -> Res.string.dk5_fail_daemon
        Docker5Failure.NotListed -> Res.string.dk5_fail_not_listed
        Docker5Failure.Failed -> Res.string.dk5_fail_failed
    }
    val words = stringResource(res)
    return if (problem.detail.isBlank() || problem.kind == Docker5Failure.NoWay) words else "$words (${problem.detail})"
}
