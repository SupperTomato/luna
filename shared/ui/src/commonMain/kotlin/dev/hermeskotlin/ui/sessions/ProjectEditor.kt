package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects.ProjectManagement
import dev.hermeskotlin.core.projects.ProjectRecords
import dev.hermeskotlin.core.projects.StoredProject
import dev.hermeskotlin.core.rpc.JsonRpcClient
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.lastProjectKey
import dev.hermeskotlin.core.settings.withLastProject
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class ProjectAction { Add, Remove, Primary, Archive, Restore }

/** The exact change being confirmed, including the path even if the text field later changes. */
internal data class ProjectEdit(
    val action: ProjectAction,
    val id: String,
    val path: String = "",
    val label: String? = null,
    val primary: Boolean = false,
)

internal data class ProjectEditorState(
    val owner: Pair<GatewayUrl, String?>,
    /** Null opens the archive, including when the sidebar has no projects left. */
    val target: Project?,
    val records: ProjectRecords? = null,
    val pending: ProjectEdit? = null,
    val busy: Boolean = false,
    val error: Said? = null,
    val unsupported: Set<ProjectAction> = emptySet(),
) {
    val current: StoredProject? get() = records?.projects?.find { it.id == target?.id }
}

/** The sidebar owns this editor. No polling: a read on open or retry, then the gateway's own mutation replies. */
internal class ProjectEditor(
    private val scope: CoroutineScope,
    private val bound: StateFlow<Pair<GatewayUrl, String?>?>,
    private val connection: StateFlow<ConnectionState>,
    private val changed: (ProjectEditorState, StoredProject) -> Unit,
) {
    private val _state = MutableStateFlow<ProjectEditorState?>(null)
    val state = _state.asStateFlow()
    private var job: Job? = null
    private var readOn: JsonRpcClient? = null

    fun open(gateway: GatewayUrl, profile: String?, target: Project?) {
        val owner = gateway to profile
        if (bound.value != owner || target?.isUserMade == false || state.value != null) return
        request(ProjectEditorState(owner, target))
    }

    fun retry() {
        val old = state.value ?: return
        if (!old.busy) request(ProjectEditorState(old.owner, old.target))
    }

    fun close() {
        if (state.value?.busy != true || state.value?.pending == null) reset()
    }

    fun reset() {
        job?.cancel()
        readOn = null
        _state.value = null
    }

    fun ask(edit: ProjectEdit) {
        val old = state.value ?: return
        val records = old.records ?: return
        if (old.busy || old.pending != null || edit.action in old.unsupported) return
        val row = records.projects.find { it.id == edit.id } ?: return
        if (row.archived != (edit.action == ProjectAction.Restore)) return
        if (old.target == null && !row.archived || old.target != null && old.target.id != row.id) return
        val allowed = when (edit.action) {
            ProjectAction.Add -> validProjectPath(edit.path, row)
            ProjectAction.Remove -> row.folders.any { it.path == edit.path }
            ProjectAction.Primary -> row.primary != edit.path && row.folders.any { it.path == edit.path }
            ProjectAction.Archive, ProjectAction.Restore -> records.canArchive
        }
        if (allowed) _state.value = old.copy(pending = edit, error = null)
    }

    fun cancel() {
        val old = state.value ?: return
        if (!old.busy) _state.value = old.copy(pending = null)
    }

    fun confirm() {
        val old = state.value ?: return
        if (old.pending != null && !old.busy) request(old)
    }

    private fun request(old: ProjectEditorState) {
        val edit = old.pending
        _state.value = old.copy(busy = true, error = null)
        job = scope.launch {
            val socket = connection.value as? ConnectionState.Connected
            if (socket == null || socket.gateway != old.owner.first || bound.value != old.owner ||
                (edit != null && readOn !== socket.client)
            ) {
                _state.value = ProjectEditorState(old.owner, old.target, error = said(Res.string.sessions_not_connected))
                return@launch
            }
            val api = ProjectManagement(socket.client, old.owner.second)
            val records = try {
                if (edit == null) api.records(old.target?.id) else api.applyEdit(old.records!!, edit)
            } catch (e: Exception) {
                ensureActive()
                val missing = e is RpcException && e.code == ProjectManagement.METHOD_NOT_FOUND
                _state.value = old.copy(
                    pending = null,
                    unsupported = if (missing && edit != null) old.unsupported + edit.action else old.unsupported,
                    error = if (missing) said(Res.string.projects85_unsupported) else saidOr(e.message, said(Res.string.sessions_project_change_failed)),
                )
                return@launch
            }
            ensureActive()
            if (bound.value != old.owner || connection.value !== socket) {
                _state.value = ProjectEditorState(old.owner, old.target, error = said(Res.string.sessions_not_connected))
                return@launch
            }
            readOn = socket.client
            val target = old.target.takeUnless { edit?.action == ProjectAction.Archive || edit?.action == ProjectAction.Restore }
            _state.value = old.copy(target = target, records = records, pending = null, error = null)
            if (edit != null) changed(old, records.projects.first { it.id == edit.id })
        }
    }
}

private suspend fun ProjectManagement.applyEdit(old: ProjectRecords, edit: ProjectEdit): ProjectRecords {
    val updated = when (edit.action) {
        ProjectAction.Add -> addFolder(edit.id, edit.path, edit.label, edit.primary)
        ProjectAction.Remove -> removeFolder(edit.id, edit.path)
        ProjectAction.Primary -> setPrimary(edit.id, edit.path)
        ProjectAction.Archive, ProjectAction.Restore -> return archive(edit.id, restore = edit.action == ProjectAction.Restore)
    }
    return old.copy(projects = old.projects.map { if (it.id == updated.id) updated else it })
}

internal fun validProjectPath(path: String, row: StoredProject): Boolean =
    path.isNotBlank() && path.none { it == '\u0000' || it == '\r' || it == '\n' } && FolderPath.isAbsolute(FolderPath.dirOf(path)) &&
        row.folders.none { FolderPath.dirOf(it.path) == FolderPath.dirOf(path) }

/** Follow only the last chat started in this primary, not a sidebar selection or a newer choice. */
internal fun SettingsStore.followProjectEdit(owner: Pair<GatewayUrl, String?>, previous: StoredProject?, saved: StoredProject) {
    if (previous == null || previous.archived || previous.id != saved.id) return
    val from = previous.primary ?: return
    val to = if (saved.archived) null else saved.primary
    val (gateway, profile) = owner
    val key = lastProjectKey(gateway, profile)
    // Skip unloaded settings and unrelated edits. Recheck inside the atomic update in case a chat was picked meanwhile.
    if (from == to || settings.value?.lastProjects?.get(key) != from) return
    update { current ->
        if (current.lastProjects[key] == from) current.withLastProject(gateway, profile, to) else current
    }
}

/** Publish the confirmed primary immediately, even if the grouping read fails. Only the tree knows membership. */
internal fun SessionsUiState.afterProjectEdit(saved: StoredProject): SessionsUiState {
    val paths = saved.folders.map { it.path }
    fun Project.updated() = copy(label = saved.name, path = saved.primary, folders = paths)
    val rows = when {
        saved.archived -> projects.filterNot { it.id == saved.id }.takeIf { list -> list.any { !it.isNoProject } }.orEmpty()
        projects.none { it.id == saved.id } -> projects + Project(saved.id, saved.name, saved.primary, 0, folders = paths)
        else -> projects.map { if (it.id == saved.id) it.updated() else it }
    }
    val selected = project?.let { picked -> rows.find { it.id == picked.id } }
    return copy(projects = rows, project = selected, projectSessions = projectSessions.takeIf { selected != null })
}
