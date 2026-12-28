package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.sessions.TimelineApi
import dev.hermeskotlin.core.sessions.TimelineTarget
import dev.hermeskotlin.core.sessions.isMissingRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TimelineEntry(@SerialName("row_id") val rowId: Long, val preview: String, val timestamp: Double? = null)

data class TimelineWindow(val anchorKey: String, val messages: List<ChatMessage>, val hasOlder: Boolean, val hasNewer: Boolean)

enum class TimelineProblem { Unsupported, Missing, Invalid, SignIn, Refused, Unavailable }

@ConsistentCopyVisibility
data class TimelineState internal constructor(
    internal val target: TimelineTarget,
    val entries: List<TimelineEntry> = emptyList(),
    val nextCursor: Long? = null,
    val total: Int = 0,
    val window: TimelineWindow? = null,
    val problem: TimelineProblem? = null,
    internal val requestedRow: Long? = null,
    internal val request: Job? = null,
) {
    val loading: Boolean get() = request != null
}

/** One explicit visit to this session's prompt index. Nothing here feeds the live reducer or its history pager. */
class ConversationTimeline internal constructor(
    private val chat: ChatSession,
    private val api: TimelineApi,
    private val scope: CoroutineScope,
) {
    private val shown = MutableStateFlow<TimelineState?>(null)
    val state = shown.asStateFlow()
    private val owner = MutableStateFlow<Pair<String, String?>?>(null)

    @kotlin.concurrent.Volatile private var revoked = false

    internal fun invalidateOwner() {
        revoked = true
        close()
    }

    internal fun historyOwner(id: String, profile: String?) {
        owner.value = id to profile
        // A newly resolved continuation or a changed launch profile invalidates every old address.
        if (shown.value?.target?.matchesHistory() == false) close()
    }

    private fun TimelineTarget.matchesHistory(): Boolean {
        val (id, ownerProfile) = owner.value ?: return true
        return resolvedId == id && (ownerProfile == null || resolvedProfile == null || resolvedProfile == ownerProfile)
    }

    fun open() {
        if (shown.value != null || revoked) return
        val id = chat.state.value.storedSessionId?.takeIf { it.isNotBlank() } ?: return
        val resolved = owner.value
        val target = TimelineTarget(chat.gateway, id, chat.profile, resolved?.first ?: id, resolved?.second ?: chat.profile)
        read(null, TimelineState(target), null)
    }

    fun more() {
        val current = shown.value?.takeIf { it.nextCursor != null && it.window == null } ?: return
        read(current, current, null)
    }

    fun jump(rowId: Long) {
        val current = shown.value ?: return
        if (current.window?.anchorKey == "row-$rowId" || current.entries.none { it.rowId == rowId }) return
        read(current, current, rowId)
    }

    fun retry() {
        val current = shown.value?.takeIf { it.problem != null } ?: return
        read(current, current, current.requestedRow)
    }

    fun back() {
        val current = shown.value ?: return
        if (current.window == null) return close()
        if (shown.compareAndSet(current, current.copy(window = null, problem = null, requestedRow = null, request = null))) {
            current.request?.cancel()
        }
    }

    fun close() {
        shown.getAndUpdate { null }?.request?.cancel()
    }

    // Claim the slot before starting I/O. The job also identifies this visit, even after closing and reopening
    // the very same chat while a transport is delivering its previous answer.
    private fun read(previous: TimelineState?, current: TimelineState, rowId: Long?) {
        if (current.loading || revoked || !scope.isActive) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val result = if (rowId == null) nextIndex(current) else when (val page = api.around(current.target, rowId)) {
                is ApiResult.Success -> current.copy(window = page.value, problem = null)
                else -> current.copy(problem = page.problem())
            }
            val request = coroutineContext[Job]
            shown.update { active ->
                when {
                    active?.request !== request -> active
                    revoked || !result.target.matchesHistory() -> null
                    else -> result.copy(requestedRow = rowId)
                }
            }
        }
        val loading = current.copy(request = job, problem = null, requestedRow = rowId)
        if (shown.compareAndSet(previous, loading)) job.start() else job.cancel()
    }

    private suspend fun nextIndex(current: TimelineState): TimelineState {
        val result = api.index(current.target, current.nextCursor)
        if (result !is ApiResult.Success) return current.copy(problem = result.problem())
        val page = result.value
        // Representative ids can be out of order after compaction. Only next_cursor advances the logical index.
        val entries = (current.entries + page.entries).distinctBy { it.rowId }
        val paging = page.pagination
        if (paging.hasMore && entries.size == current.entries.size) return current.copy(problem = TimelineProblem.Invalid)
        return current.copy(
            target = current.target.copy(resolvedProfile = page.profile),
            entries = entries, total = paging.total,
            nextCursor = paging.nextCursor.takeIf { paging.hasMore }, problem = null,
        )
    }
}

private fun ApiResult<*>.problem() = when {
    isMissingRoute() -> TimelineProblem.Unsupported
    this is ApiResult.Failed && status == 404 -> TimelineProblem.Missing
    this is ApiResult.Failed && status == 0 -> TimelineProblem.Invalid
    this is ApiResult.SessionExpired || this is ApiResult.InvalidCredentials -> TimelineProblem.SignIn
    this is ApiResult.Failed && status == 403 -> TimelineProblem.Refused
    else -> TimelineProblem.Unavailable
}
