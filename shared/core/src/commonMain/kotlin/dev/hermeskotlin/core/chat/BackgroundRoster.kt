package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.sessions.SessionSummary
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Unsupported can still show the attached chat. Only Ready can say the whole profile is idle. */
enum class BackgroundPhase { Loading, Ready, Disabled, Offline, Failed, Unsupported, Stale }

/** Counts come from the gateway, not the optional task previews. A roster counts only top-level children. */
data class BackgroundEntry(val work: BackgroundWork = BackgroundWork(), val tasks: List<SubagentRow> = emptyList()) {
    internal operator fun plus(other: BackgroundEntry) = BackgroundEntry(
        BackgroundWork(work.processes.plusCount(other.work.processes), work.subagents.plusCount(other.work.subagents)),
        tasks + other.tasks,
    )
}

/** One complete `subagent.roster` snapshot, keyed by stored (not runtime) session id. */
data class BackgroundRoster(
    val phase: BackgroundPhase = BackgroundPhase.Loading,
    val sessions: Map<String, BackgroundEntry> = emptyMap(),
) {
    /** Work can outlive a compression. A branch's parent_session_id, by contrast, is not an alias. */
    fun forSession(row: SessionSummary): BackgroundEntry {
        if (sessions.isEmpty()) return NONE
        if (row.lineageIds.isNullOrEmpty() && row.lineageRootId == null) return sessions[row.id] ?: NONE
        val ids = (row.lineageIds.orEmpty() + listOfNotNull(row.id, row.lineageRootId)).toSet()
        return ids.mapNotNull(sessions::get).reduceOrNull(BackgroundEntry::plus) ?: NONE
    }

    private companion object {
        val NONE = BackgroundEntry()
    }
}

internal fun Int.plusCount(other: Int): Int = (toLong() + other).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

/** Older replies have counts but no tasks. An invalid envelope is not an all-clear. */
internal fun parseBackgroundRoster(result: JsonElement): BackgroundRoster {
    val rows = (result as? JsonObject)?.get("sessions") as? JsonArray ?: return BackgroundRoster(BackgroundPhase.Failed)
    val sessions = mutableMapOf<String, BackgroundEntry>()
    var valid = rows.isEmpty()
    for (item in rows) {
        val row = item as? JsonObject ?: continue
        val id = row.text("session_id") ?: continue
        valid = true
        val tasks = mutableMapOf<String, SubagentRow>()
        val finished = mutableSetOf<String>()
        for (task in (row["tasks"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()) {
            val child = task.text("subagent_id") ?: continue
            val status = when (task.text("status")) {
                "queued" -> SubagentStatus.Queued
                "running" -> SubagentStatus.Running
                "completed", "failed", "error", "timeout", "interrupted" -> {
                    finished += child
                    continue
                }
                else -> continue
            }
            tasks[child] = SubagentRow(child, task.text("goal") ?: child, status)
        }
        // The registry may still contain a terminal row while the child is being removed.
        finished.forEach(tasks::remove)
        val count = (row.count("subagents") - finished.size).coerceAtLeast(0)
        val work = BackgroundWork(row.count("background"), count)
        if (work.any) sessions[id] = BackgroundEntry(work, tasks.values.take(count))
    }
    return BackgroundRoster(if (valid) BackgroundPhase.Ready else BackgroundPhase.Failed, sessions)
}

private fun JsonObject.text(key: String): String? =
    string(key)?.takeIf { it.isNotBlank() }

private fun JsonObject.count(key: String): Int =
    (get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.coerceAtLeast(0) ?: 0
