package dev.hermeskotlin.core.kanban4

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.map

/** A recovery offer is bound to this attempt, never to an arbitrary action URL, command or payload. */
sealed interface KanbanRecovery {
    data object Unblock : KanbanRecovery
    data class Reclaim(val runId: Long) : KanbanRecovery
}

fun Kanban4TaskDetail.recovery(): KanbanRecovery? {
    if (task.id.isBlank() || task.id == "." || task.id == ".." || '/' in task.id) return null
    if (task.status == "blocked" && task.currentRunId == null) return KanbanRecovery.Unblock
    if (task.status != "running" || task.diagnostics.none { d -> d.actions.any { it.kind == "reclaim" } }) return null
    val runId = task.currentRunId?.takeIf { it > 0 } ?: return null
    val run = runs.singleOrNull { it.id == runId } ?: return null
    return if (run.taskId == task.id && run.status == "running" && run.endedAt == null && run.outcome == null) {
        KanbanRecovery.Reclaim(runId)
    } else null
}

enum class RecoveryResult { Changed, Unconfirmed, Accepted }

/** Re-check the operator's snapshot after confirmation. The plugin has no conditional PATCH or idempotency key. */
suspend fun Kanban4Api.recover(
    url: GatewayUrl,
    profile: String?,
    board: String,
    reviewed: Kanban4TaskDetail,
    stillOpen: () -> Boolean,
): ApiResult<RecoveryResult> {
    val action = reviewed.recovery() ?: return ApiResult.Success(RecoveryResult.Changed)
    if (board.isBlank() || !stillOpen()) return ApiResult.Success(RecoveryResult.Changed)
    val id = reviewed.task.id
    val latest = task(url, profile, board, id)
    if (latest !is ApiResult.Success) return latest.map { RecoveryResult.Unconfirmed }
    val now = latest.value
    // Diagnostics include clock-dependent ages. Recheck the offer above those changing labels, and
    // compare the actual work, including edits that may not have produced a new event.
    fun Kanban4Task.work() = copy(diagnostics = emptyList(), warnings = null)
    if (!stillOpen() || now.recovery() != action || now.task.work() != reviewed.task.work() ||
        now.events.lastOrNull() != reviewed.events.lastOrNull() || now.links != reviewed.links || now.linkTasks != reviewed.linkTasks
    ) return ApiResult.Success(RecoveryResult.Changed)
    return when (action) {
        KanbanRecovery.Unblock -> unblock(url, profile, board, id)
        is KanbanRecovery.Reclaim -> reclaimRun(url, profile, board, id, action.runId)
    }.map { if (it) RecoveryResult.Accepted else RecoveryResult.Unconfirmed }
}
