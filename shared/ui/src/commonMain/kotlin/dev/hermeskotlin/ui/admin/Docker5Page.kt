package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.Docker5Action
import dev.hermeskotlin.core.admin.Docker5Container
import dev.hermeskotlin.core.admin.Docker5Exception
import dev.hermeskotlin.core.admin.Docker5Failure
import dev.hermeskotlin.core.admin.Docker5Host
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetTiles
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.CirclePlay
import dev.hermeskotlin.designsystem.icons.CircleStop
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.ScrollText
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetDivider
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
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
    AdminConfirmSheet(confirm, commandLast = true)
}

/** The ports of Docker's own list that are open on the computer itself ("0.0.0.0:8080->80/tcp" is 8080), each once; one that is only open between containers isn't. */
internal fun docker5HostPorts(ports: String): List<String> = HOST_PORT.findAll(ports).map { it.groupValues[1] }.distinct().toList()

private val HOST_PORT = Regex(""":(\d+(?:-\d+)?)->""")

/** The panel drawn from plain data (also for the snapshots): the containers, or over them the log of the one it's open for. */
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
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    AdminEntryOver(state.logsFor, onClose = onCloseLogs, entry = { Docker5Logs(it, state, onRefreshLogs, onCloseLogs) }) {
        AdminScaffold(stringResource(Res.string.dk5_title), onBack, subtitle = state.sshLabel, loading = state.loading, onRefresh = onRefresh) {
            val list = state.containers
            val problem = state.problem
            if (list == null) {
                if (problem != null) AdminLoadError(AdminNotice(raw = docker5ProblemText(problem), error = true), onRefresh) else AdminRowsLoading()
                return@AdminScaffold
            }
            if (problem != null) AdminNoticeLine(AdminNotice(raw = docker5ProblemText(problem), error = true))
            if (list.isEmpty()) {
                AdminStatement(stringResource(Res.string.dk5_none), stringResource(Res.string.dk5_none_detail))
            } else {
                AdminStatement(stringResource(Res.string.moon_admin_containers_running, list.count { it.running }, list.size))
            }
            Column {
                for (c in list) {
                    Docker5Row(c, state.acting, onClick = { picked = c.name })
                    state.done?.takeIf { it.container == c.name }?.let { AdminSaid(docker5Notice(it), start = AdminWorldWords) }
                }
            }
            // A change to one that is gone since has no row to stand under.
            state.done?.takeIf { done -> list.none { it.name == done.container } }?.let { AdminNoticeLine(docker5Notice(it)) }
            AdminHint(stringResource(Res.string.dk5_intro))
        }
    }
    AdminSheet(state.containers?.firstOrNull { it.name == picked }, onDismiss = { picked = null }) { c ->
        LunaSheetTitle(c.name, c.status, leading = { World(c.name, size = 44.dp, mark = docker5Mark(c)) })
        val actions = if (state.acting != null) emptyList() else if (c.running) listOf(Docker5Action.Restart, Docker5Action.Stop) else listOf(Docker5Action.Start)
        SheetTiles {
            SheetAction(stringResource(Res.string.dk5_logs), Glyphs.ScrollText, onClick = {
                picked = null
                onLogs(c.name)
            })
            for (action in actions) {
                val command = commandFor(action, c.name) ?: continue
                val verb = docker5Verb(action)
                val ask = AdminAsk(
                    stringResource(Res.string.dk5_ask_title, verb, c.name), stringResource(Res.string.dk5_ask_message, command), verb,
                    destructive = action != Docker5Action.Start,
                ) { onAct(action, c.name) }
                SheetAction(verb, action.icon, onClick = {
                    picked = null
                    confirm.ask(ask)
                })
            }
        }
        LunaSheetCard(Modifier.padding(top = 10.dp)) {
            AdminValueRow(stringResource(Res.string.moon_admin_container_image), c.image, mono = true)
            if (c.ports.isNotBlank()) {
                LunaSheetDivider(start = LunaHermesInset)
                AdminValueRow(stringResource(Res.string.moon_admin_container_ports), c.ports.split(", ").joinToString("\n"), mono = true)
            }
        }
    }
}

/** A container: what Docker says of it, and at the end the ports it is reached at. While something is done to it, it says so there instead. */
@Composable
private fun Docker5Row(c: Docker5Container, acting: String?, onClick: () -> Unit) {
    val ports = remember(c.ports) { docker5HostPorts(c.ports).joinToString(", ") }
    AdminRow(
        c.name, c.status.ifBlank { c.state }, seed = c.name, state = docker5Mark(c),
        end = when {
            acting == c.name -> { { Spinner(Modifier.size(18.dp)) } }
            ports.isNotEmpty() -> { { Text(ports, style = Theme[typography][bodySmall].tabular(), color = Theme[colors][textSecondary], modifier = Modifier.padding(start = 4.dp)) } }
            else -> null
        },
        onClick = onClick,
    )
}

/** Lit while it runs, half while Docker starts it again, dark once it has stopped. */
private fun docker5Mark(c: Docker5Container): WorldMark = when (c.state) {
    "running" -> WorldMark(1f, PhaseTone.Lit)
    "restarting" -> WorldMark(0.5f, PhaseTone.Working)
    else -> WorldMark(0f, PhaseTone.Quiet)
}

private val Docker5Action.icon: ImageVector
    get() = when (this) {
        Docker5Action.Start -> Glyphs.CirclePlay
        Docker5Action.Stop -> Glyphs.CircleStop
        Docker5Action.Restart -> Glyphs.RotateCcw
    }

@Composable
private fun docker5Notice(done: Docker5Done): AdminNotice =
    if (done.problem == null) AdminNotice(raw = stringResource(Res.string.dk5_done, docker5Verb(done.action), done.container))
    else AdminNotice(raw = docker5ProblemText(done.problem), error = true)

/** The last lines of one container's log, as the whole page. */
@Composable
private fun Docker5Logs(name: String, state: Docker5UiState, onRefresh: () -> Unit, onClose: () -> Unit) {
    AdminTextPage(name, onBack = onClose, subtitle = stringResource(Res.string.dk5_logs), loading = state.logsLoading, onRefresh = onRefresh) { end ->
        val logs = state.logs
        when {
            state.logsProblem != null -> AdminOutcome(
                "${stringResource(Res.string.dk5_logs_failed)}. ${docker5ProblemText(state.logsProblem)}",
                running = false, failed = true, modifier = Modifier.padding(horizontal = PageGutter, vertical = 22.dp),
            )
            logs == null -> AdminTextLoading()
            logs.isEmpty() -> AdminTextNote(stringResource(Res.string.dk5_logs_empty))
            else -> AdminLogText(logs, end)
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
