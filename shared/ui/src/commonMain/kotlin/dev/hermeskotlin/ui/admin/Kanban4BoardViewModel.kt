package dev.hermeskotlin.ui.admin

import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.core.admin.KanbanBoards
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.kanban4.Kanban4Api
import dev.hermeskotlin.core.kanban4.Kanban4BoardView
import dev.hermeskotlin.core.kanban4.Kanban4Events
import dev.hermeskotlin.core.kanban4.Kanban4TaskDetail
import dev.hermeskotlin.core.kanban4.KanbanRecovery
import dev.hermeskotlin.core.kanban4.RecoveryResult
import dev.hermeskotlin.core.kanban4.recover
import dev.hermeskotlin.core.kanban4.recovery
import dev.hermeskotlin.core.kanban4.kanban4Changed
import dev.hermeskotlin.core.kanban4.kanban4Moved
import dev.hermeskotlin.core.kanban4.kanban4Slug
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the native Kanban board shows. */
data class Kanban4UiState(
    val boards: KanbanBoards? = null,
    /** The board looked at; null is the gateway's current one. */
    val board: String? = null,
    val view: Kanban4BoardView? = null,
    /** The lane shown on a narrow screen. */
    val lane: String = "ready",
    val loading: Boolean = false,
    val loadError: AdminNotice? = null,
    /** The task whose sheet is open, and what was read of it. */
    val open: String? = null,
    val detail: Kanban4TaskDetail? = null,
    val detailError: AdminNotice? = null,
    /** The board's event socket is open: changes show as they happen. */
    val live: Boolean = false,
) {
    /** The board the calls name: the one picked, else the gateway's current one. */
    val shownBoard: String? get() = board ?: boards?.current
}

/**
 * The kanban plugin's board, natively (kshishtovsky's fork, upstream PRs #411/#432): its eight lanes, a task's sheet
 * (comments, events, runs, files), create, assign and move with the change shown at once and put back if the gateway
 * refuses it, the board's live event tail while it is open, and boards made, renamed and archived. Read only while the
 * page is open.
 */
class Kanban4BoardViewModel(
    private val api: Kanban4Api,
    private val events: Kanban4Events?,
    diagnostics: DiagnosticsLog?,
) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(Kanban4UiState())
    val state: StateFlow<Kanban4UiState> = _state.asStateFlow()

    private var quietRead: Job? = null
    private var taskRead: Job? = null

    internal fun boundTo(url: GatewayUrl, p: String?) = gateway == url && profile == p

    /** A task to show once the board is read (a receipt card's tap, chatfinish5): the board it's on and its id. */
    private var focus: Pair<String?, String>? = null

    override fun reset() {
        quietRead?.cancel()
        taskRead?.cancel()
        focus = null
        _state.value = Kanban4UiState()
    }

    /**
     * Shows task [id] on [board] (null: the board shown) once it's read: its lane picked and its sheet open. A task
     * the board no longer holds, or a board that's gone, is said in words ([chatFinish5TaskGone]).
     */
    fun focusTask(board: String?, id: String) {
        closeTask()
        dismissNotice()
        focus = board to id
        val s = _state.value
        when {
            board != null && s.boards == null -> _state.update { it.copy(board = board) }
            board != null && board != s.shownBoard -> selectBoard(board)
            // Read again: the task was made since the board was last read.
            s.view != null -> readBoard(showLoading = false)
        }
    }

    private fun applyFocus(view: Kanban4BoardView) {
        val (board, id) = focus ?: return
        focus = null
        val task = view.task(id)
        if (task == null || id.isBlank() || id == "." || id == ".." || '/' in id || (board != null && board != _state.value.shownBoard)) {
            notify(chatFinish5TaskGone(id))
            return
        }
        _state.update { it.copy(lane = task.status, open = id, detail = null, detailError = null) }
        readTask(id)
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.boards(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { boards ->
            val previous = _state.value.shownBoard
            val picked = _state.value.board?.takeIf { slug -> boards.boards.any { it.slug == slug && !it.archived } }
            if ((picked ?: boards.current) != previous) {
                closeTask()
                _state.update { it.copy(view = null, live = false) }
            }
            _state.update { it.copy(boards = boards, board = picked) }
            readBoard(showLoading = true)
        }
    }

    fun pickBoard(slug: String) {
        focus = null
        selectBoard(slug)
    }

    private fun selectBoard(slug: String) {
        closeTask()
        dismissNotice()
        _state.update { it.copy(board = slug, view = null, loadError = null, live = false) }
        if (_state.value.boards != null) readBoard(showLoading = true)
    }

    fun pickLane(lane: String) = _state.update { it.copy(lane = lane) }

    /** Reads the board shown; a quiet read (after a change or an event) keeps what's on screen until it answers. */
    private fun readBoard(showLoading: Boolean) {
        val url = gateway ?: return
        val p = profile
        val board = _state.value.shownBoard
        if (showLoading) _state.update { it.copy(loading = true) }
        quietRead?.cancel()
        quietRead = viewModelScope.launch {
            val result = api.board(url, p, board)
            if (gateway != url || profile != p || _state.value.shownBoard != board) return@launch
            when (result) {
                is ApiResult.Success -> {
                    applyFocus(result.value)
                    _state.update { it.copy(view = result.value, loading = false, loadError = null) }
                }
                else -> {
                    val notice = failure(result)
                    _state.update { it.copy(loading = false, loadError = if (it.view == null) notice else it.loadError) }
                    if (_state.value.view != null) notice?.let(::notify)
                }
            }
        }
    }

    private var recoveryNumber = 0L

    /** Only called by the confirmation on the task sheet. A stale dialog cannot target a new card. */
    internal fun recover(expected: Kanban4TaskDetail) {
        val snapshot = _state.value
        val board = snapshot.shownBoard ?: return
        val id = expected.task.id
        if (busy.value != null || snapshot.open != id) return
        if (snapshot.detail !== expected) {
            notify(AdminNotice(res = Res.string.tasks85_changed, error = true))
            return
        }
        val action = expected.recovery() ?: return
        act("recover:${++recoveryNumber}", { url, p ->
            api.recover(url, p, board, expected) {
                val current = _state.value
                boundTo(url, p) && current.shownBoard == board && current.open == id && current.detail === expected
            }
        }) { result ->
            if (_state.value.shownBoard != board || _state.value.open != id) return@act
            val message = when (result) {
                RecoveryResult.Changed -> Res.string.tasks85_changed
                RecoveryResult.Unconfirmed -> Res.string.tasks85_invalid
                RecoveryResult.Accepted -> if (action == KanbanRecovery.Unblock) Res.string.tasks85_unblocked else Res.string.tasks85_reclaimed
            }
            notify(AdminNotice(res = message, error = result != RecoveryResult.Accepted))
            if (result == RecoveryResult.Accepted) {
                _state.update { it.copy(detail = null) }
                readBoard(showLoading = false)
                readTask(id)
            } else {
                _state.update { it.copy(detail = null, detailError = AdminNotice(res = message, error = true)) }
            }
        }
    }

    fun openTask(id: String) {
        val task = _state.value.view?.task(id)
        if (task == null || id.isBlank() || id == "." || id == ".." || '/' in id) {
            notify(chatFinish5TaskGone(id))
            return
        }
        dismissNotice()
        _state.update { it.copy(lane = task.status, open = id, detail = null, detailError = null) }
        readTask(id)
    }

    fun closeTask() {
        taskRead?.cancel()
        _state.update { it.copy(open = null, detail = null, detailError = null) }
    }

    private fun readTask(id: String) {
        val url = gateway ?: return
        val p = profile
        val board = _state.value.shownBoard
        taskRead?.cancel()
        taskRead = viewModelScope.launch {
            val result = api.task(url, p, board, id)
            if (!boundTo(url, p) || _state.value.shownBoard != board || _state.value.open != id) return@launch
            val detail = (result as? ApiResult.Success)?.value?.takeIf { it.task.id == id }
            val error = when {
                detail != null -> null
                result is ApiResult.Success -> AdminNotice(res = Res.string.tasks85_invalid, error = true)
                else -> failure(result)
            }
            _state.update { it.copy(detail = detail, detailError = error) }
        }
    }

    /** Moves [id] to [lane] on screen at once, then on the gateway; put back where it was if the gateway refuses. */
    fun move(id: String, lane: String) {
        val before = _state.value.view?.task(id) ?: return
        if (before.status == lane) return
        // A Move form may already have been open when the task became blocked.
        val shown = _state.value.detail?.task?.takeIf { it.id == id }
        if (lane == "ready" && (before.status == "blocked" || shown?.status == "blocked")) {
            notify(AdminNotice(res = Res.string.tasks85_changed, error = true))
            return
        }
        optimistic(
            id,
            show = { view -> kanban4Moved(view, id, lane) },
            undo = { view -> kanban4Moved(view, id, before.status) },
            call = { url, p, board -> api.move(url, p, board, id, lane) },
        )
    }

    /** Gives [id] to [assignee] (blank: nobody), shown at once. */
    fun assign(id: String, assignee: String) {
        val before = _state.value.view?.task(id) ?: return
        val who = assignee.trim().ifEmpty { null }
        optimistic(
            id,
            show = { view -> kanban4Changed(view, id) { it.copy(assignee = who) } },
            undo = { view -> kanban4Changed(view, id) { it.copy(assignee = before.assignee) } },
            call = { url, p, board -> api.assign(url, p, board, id, assignee) },
        )
    }

    private fun optimistic(
        id: String,
        show: (Kanban4BoardView) -> Kanban4BoardView,
        undo: (Kanban4BoardView) -> Kanban4BoardView,
        call: suspend (url: GatewayUrl, profile: String?, board: String?) -> ApiResult<Unit>,
    ) {
        if (busy.value != null || gateway == null) return
        val board = _state.value.shownBoard
        fun change(transform: (Kanban4BoardView) -> Kanban4BoardView) {
            _state.update { state ->
                val updated = state.view?.let(transform)
                val task = updated?.task(id)
                // A late refusal must not replace the sheet of another task, or its full summary with a preview.
                val detail = state.detail
                state.copy(view = updated, detail = if (task != null && detail?.task?.id == id) {
                    detail.copy(task = detail.task.copy(assignee = task.assignee, status = task.status))
                } else detail)
            }
        }
        change(show)
        act("edit", { url, p ->
            val result = call(url, p, board)
            if (result !is ApiResult.Success && boundTo(url, p) && _state.value.shownBoard == board) change(undo)
            result
        }) {
            if (_state.value.shownBoard == board) {
                readBoard(showLoading = false)
                if (_state.value.open == id) readTask(id)
            }
        }
    }

    fun comment(id: String, body: String) {
        if (body.isBlank()) return
        val board = _state.value.shownBoard
        act("comment", { url, p -> api.comment(url, p, board, id, body) }) {
            if (_state.value.shownBoard == board && _state.value.open == id) readTask(id)
        }
    }

    fun create(title: String, body: String, assignee: String) {
        if (title.isBlank()) return
        val board = _state.value.shownBoard
        act("create", { url, p -> api.create(url, p, board, title, body, assignee) }) { task ->
            task?.let { _state.update { s -> s.copy(lane = it.status) } }
            notify(AdminNotice(res = Res.string.files4_kanban_created))
            readBoard(showLoading = false)
        }
    }

    fun createBoard(name: String) {
        if (name.isBlank()) return
        val slug = kanban4Slug(name)
        act("board", { url, p -> api.createBoard(url, p, slug, name) }) {
            closeTask()
            _state.update { it.copy(board = slug, view = null, live = false) }
            refresh()
        }
    }

    fun renameBoard(slug: String, name: String) {
        if (name.isBlank()) return
        act("board", { url, p -> api.renameBoard(url, p, slug, name) }) { refresh() }
    }

    fun archiveBoard(slug: String) = act("board", { url, p -> api.archiveBoard(url, p, slug) }) {
        _state.update { it.copy(board = null, view = null, open = null, detail = null) }
        refresh()
    }

    /**
     * Follows the shown board's event socket while the page is open (run from the page, so it ends with it): each batch
     * reads the board again (and the open task's sheet when the batch names it). A dropped socket is opened again
     * after a pause that grows to a minute; after [MAX_FAILURES] failures in a row it stays closed until the page is
     * opened again, and Refresh still works.
     */
    suspend fun follow() {
        val source = events ?: return
        var failures = 0
        while (failures < MAX_FAILURES) {
            val url = gateway
            val view = _state.value.view
            if (url == null || view == null) {
                delay(500)
                continue
            }
            val board = _state.value.shownBoard
            var cursor = view.latestEventId
            try {
                source.tail(url, profile, board, cursor).collect { batch ->
                    _state.update { it.copy(live = true) }
                    failures = 0
                    cursor = batch.cursor
                    if (_state.value.shownBoard != board) throw BoardChanged()
                    readBoard(showLoading = false)
                    _state.value.open?.takeIf { open -> batch.events.any { it.taskId == open } }?.let(::readTask)
                }
                failures++
            } catch (e: BoardChanged) {
                failures = 0
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failures++
            }
            _state.update { it.copy(live = false) }
            if (failures > 0) delay((2_000L shl (failures - 1).coerceAtMost(5)).coerceAtMost(60_000))
        }
    }

    private class BoardChanged : Exception()

    companion object {
        const val MAX_FAILURES = 6
    }
}

/** What a receipt card's task that the board no longer holds says (chatfinish5). */
internal fun chatFinish5TaskGone(id: String) = AdminNotice(res = Res.string.cf5_kanban_task_gone, args = listOf(id), error = true)
