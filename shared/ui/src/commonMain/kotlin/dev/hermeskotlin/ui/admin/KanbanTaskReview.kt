package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.kanban4.Kanban4Comment
import dev.hermeskotlin.core.kanban4.Kanban4Event
import dev.hermeskotlin.core.kanban4.Kanban4LinkedTask
import dev.hermeskotlin.core.kanban4.Kanban4Run
import dev.hermeskotlin.core.kanban4.Kanban4TaskDetail
import dev.hermeskotlin.core.kanban4.KanbanRecovery
import dev.hermeskotlin.core.kanban4.kanban4Age
import dev.hermeskotlin.core.kanban4.recovery
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.workspace.PartName
import dev.hermeskotlin.ui.workspace.WordKey
import dev.hermeskotlin.ui.workspace.rowPress
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource

/** Whether [KanbanTaskReview] has a key of its own to offer for [detail]: the page's lit one, then. */
internal fun kanbanCanRecover(detail: Kanban4TaskDetail?, board: String?, onRecover: ((Kanban4TaskDetail) -> Unit)?): Boolean =
    detail != null && onRecover != null && !board.isNullOrBlank() && detail.recovery() != null

/**
 * What stops a task, on the one pane its page has: why it's blocked, what failed and what the gateway noticed, and the key
 * that gets it going again where there is a safe one. The gateway's advice is text, not a command. Recovery always names
 * the reviewed card and board, and asks first.
 */
@Composable
internal fun KanbanTaskReview(
    detail: Kanban4TaskDetail,
    board: String?,
    busy: Boolean,
    onRecover: ((Kanban4TaskDetail) -> Unit)?,
) {
    val task = detail.task
    val blocked = task.status == "blocked"
    if (!blocked && task.diagnostics.isEmpty() && task.lastFailureError.isNullOrBlank() && task.consecutiveFailures <= 0) return
    val confirm = rememberAdminConfirm()
    LunaHermesCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val kind = task.blockKind?.takeIf { blocked && it.isNotBlank() }?.replace('_', ' ')
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PhaseMark(1f, size = 14.dp, tone = PhaseTone.NeedsYou)
                Text(
                    when {
                        kind != null -> stringResource(Res.string.tasks85_block_kind, kind)
                        blocked -> kanban4LaneName("blocked")
                        else -> stringResource(Res.string.tasks85_recovery)
                    },
                    style = Theme[typography][headingStyle],
                    color = Theme[colors][text],
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
            }
            if (blocked) {
                val reason = remember(detail) { detail.events.lastOrNull { it.kind == "blocked" }?.explanation() }
                if (reason != null) CopyableOnDesktop { Text(reason, style = Theme[typography][body], color = Theme[colors][text]) }
                if (task.blockRecurrences > 1) {
                    Text(stringResource(Res.string.tasks85_blocks, task.blockRecurrences), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                }
            }
            if (task.consecutiveFailures > 0 || !task.lastFailureError.isNullOrBlank()) {
                KanbanTrouble(stringResource(Res.string.tasks85_failures, task.consecutiveFailures), task.lastFailureError)
            }
            task.diagnostics.forEach { KanbanTrouble(it.text, it.detail, it.severity) }
            val action = remember(detail) { detail.recovery() }
            if (!board.isNullOrBlank() && action != null && onRecover != null) {
                val label = when (action) {
                    KanbanRecovery.Unblock -> stringResource(Res.string.tasks85_unblock)
                    is KanbanRecovery.Reclaim -> stringResource(Res.string.tasks85_reclaim, action.runId)
                }
                val message = stringResource(
                    if (action is KanbanRecovery.Reclaim) Res.string.tasks85_reclaim_warning else Res.string.tasks85_unblock_warning,
                    task.id, board,
                )
                Button(
                    label,
                    onClick = { confirm.ask(AdminAsk(label, message, label, destructive = true) { onRecover(detail) }) },
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    enabled = !busy,
                )
            }
        }
    }
    AdminConfirmDialog(confirm)
}

/** One thing that went wrong, in the gateway's words: what, the rest of it, and how bad it calls it. */
@Composable
internal fun KanbanTrouble(words: String, detail: String?, severity: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(words, style = lunaRowWords, color = Theme[colors][text])
        if (!detail.isNullOrBlank()) CopyableOnDesktop { Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
        if (!severity.isNullOrBlank()) Text(severity, style = Theme[typography][bodySmall], color = Theme[colors][if (severity == "warning") warning else danger])
    }
}

/** The tasks this one waits for, and those that wait for it, each with its own moon; a tap opens one ([onOpen]). */
@Composable
internal fun KanbanDependencies(detail: Kanban4TaskDetail, onOpen: ((String) -> Unit)?) {
    val linked = remember(detail.linkTasks) { detail.linkTasks.associateBy { it.id } }
    KanbanLinks(stringResource(Res.string.tasks85_parents), detail.links.parents, linked, detail.task.id, onOpen)
    KanbanLinks(stringResource(Res.string.tasks85_children), detail.links.children, linked, detail.task.id, onOpen)
}

@Composable
private fun KanbanLinks(title: String, ids: List<String>, linked: Map<String, Kanban4LinkedTask>, self: String, onOpen: ((String) -> Unit)?) {
    if (ids.isEmpty()) return
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Column(Modifier.fillMaxWidth()) {
        PartName(title, Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, bottom = 4.dp))
        ids.forEach { id ->
            val other = linked[id]
            val name = other?.title?.takeIf { it.isNotBlank() }
            val status = other?.status?.takeIf { it.isNotBlank() }
            val opens = onOpen != null && id != self && id.isNotBlank()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(shape)
                    .then(
                        if (opens) {
                            Modifier.handCursor().clickable(
                                interactionSource = null, indication = rowPress(shape), role = Role.Button,
                                onClickLabel = stringResource(Res.string.tasks85_open_task), onClick = { onOpen?.invoke(id) },
                            )
                        } else Modifier,
                    )
                    .padding(horizontal = LunaHermesInset, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(LunaMarkColumn), contentAlignment = Alignment.Center) {
                    val moon = kanban4Moon(status.orEmpty())
                    PhaseMark(moon.lit, size = 16.dp, tone = moon.tone)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(name ?: id, style = lunaRowWords, color = Theme[colors][text])
                    val quiet = listOfNotNull(status?.let { kanban4LaneName(it) }, id.takeIf { name != null }).joinToString(", ")
                    if (quiet.isNotEmpty()) Text(quiet, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                }
            }
        }
    }
}

/** One line of what happened to a task, and when ([at], in epoch seconds; null when the gateway doesn't say). */
internal sealed interface KanbanEntry {
    val at: Long?

    class Said(val comment: Kanban4Comment) : KanbanEntry {
        override val at: Long? get() = comment.createdAt
    }

    /** An attempt at the task, with the events the gateway attributes to it, in the order they came. */
    class Ran(val run: Kanban4Run, val steps: List<Kanban4Event>) : KanbanEntry {
        override val at: Long? get() = run.startedAt
    }

    class Noted(val event: Kanban4Event) : KanbanEntry {
        override val at: Long? get() = event.createdAt
    }
}

/**
 * A task's comments, runs and events as one story, newest first. Events the gateway attributes to a run are that run's
 * steps; older, unscoped ones stand by themselves, the last [KANBAN_EVENTS_SHOWN] of them. A comment is there in full, so
 * the event that says one was written isn't.
 */
internal fun kanbanHistory(detail: Kanban4TaskDetail): List<KanbanEntry> {
    val runs = detail.runs.mapTo(mutableSetOf<Long?>()) { it.id }
    val (steps, others) = detail.events.partition { it.runId in runs && (it.taskId == null || it.taskId == detail.task.id) }
    val byRun = steps.groupBy { it.runId }
    val told = others.filterNot { it.kind == "commented" && detail.comments.isNotEmpty() }.takeLast(KANBAN_EVENTS_SHOWN)
    val entries = detail.comments.asReversed().map { KanbanEntry.Said(it) } +
        detail.runs.asReversed().map { KanbanEntry.Ran(it, byRun[it.id].orEmpty()) } +
        told.asReversed().map { KanbanEntry.Noted(it) }
    return entries.sortedByDescending { it.at ?: Long.MIN_VALUE }
}

internal const val KANBAN_EVENTS_SHOWN = 20

/** What happened to a task as a ledger: when on the left, then who said or did what. Comment stands at the end of its name's line. */
@Composable
internal fun KanbanHistory(detail: Kanban4TaskDetail, now: Long, busy: Boolean, onComment: () -> Unit) {
    val entries = remember(detail) { kanbanHistory(detail) }
    var replayed by remember(detail.task.id) { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxWidth()) {
        PartName(stringResource(Res.string.files4_kanban_events), Modifier.padding(horizontal = LunaHermesInset)) {
            WordKey(stringResource(Res.string.files4_kanban_comment), onComment, enabled = !busy)
        }
        if (entries.isEmpty()) AdminHint(stringResource(Res.string.moon_workspace_nothing_yet))
        entries.forEach { entry ->
            when (entry) {
                is KanbanEntry.Said -> KanbanLine(entry.at, now, entry.comment.author ?: stringResource(Res.string.files4_kanban_comment)) {
                    CopyableOnDesktop { Text(entry.comment.body, style = Theme[typography][body], color = Theme[colors][textSecondary]) }
                }
                is KanbanEntry.Noted -> KanbanLine(entry.at, now, entry.event.words()) {
                    entry.event.explanation()?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
                }
                is KanbanEntry.Ran -> KanbanRunLine(entry, now, open = replayed == entry.run.id, onReplay = { replayed = if (replayed == entry.run.id) null else entry.run.id })
            }
        }
    }
}

/** A run: who tried and how it ended, what it left, and its events to go through one by one. */
@Composable
private fun KanbanRunLine(entry: KanbanEntry.Ran, now: Long, open: Boolean, onReplay: () -> Unit) {
    val run = entry.run
    KanbanLine(entry.at, now, listOfNotNull(run.profile, (run.outcome ?: run.status).replace('_', ' ')).filter { it.isNotBlank() }.joinToString(", ")) {
        val said = listOfNotNull(run.error, run.summary).filter { it.isNotBlank() }.distinct()
        said.forEach { words ->
            CopyableOnDesktop { Text(words, style = Theme[typography][bodySmall], color = Theme[colors][if (words == run.error) danger else textSecondary]) }
        }
        if (entry.steps.isNotEmpty()) {
            WordKey(stringResource(Res.string.tasks85_replay, run.id), onReplay)
            if (open) KanbanRunSteps(entry.steps, now)
        }
    }
}

/** A line of the ledger: its time in a column of its own, then [title] and what there is to say about it. */
@Composable
private fun KanbanLine(at: Long?, now: Long, title: String, content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset, vertical = 10.dp)) {
        Box(Modifier.width(ledgerTimeWidth())) {
            Text(
                kanban4Age(at, now)?.takeIf { now > 0 }.orEmpty(),
                style = Theme[typography][caption].copy(lineHeight = lunaRowWords.lineHeight),
                color = Theme[colors][textMuted], singleLine = true,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][text])
            content()
        }
    }
}

@Composable
private fun KanbanRunSteps(steps: List<Kanban4Event>, now: Long) {
    var index by remember(steps.first().runId) { mutableStateOf(0) }
    val at = index.coerceIn(steps.indices)
    val event = steps[at]
    Text(stringResource(Res.string.tasks85_replay_hint), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    Text(
        listOfNotNull(event.words(), kanban4Age(event.createdAt, now)?.takeIf { now > 0 }).joinToString(", "),
        style = lunaRowWords, color = Theme[colors][text], modifier = Modifier.padding(top = 8.dp),
    )
    event.explanation()?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(stringResource(Res.string.call_target_previous), { index = at - 1 }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, enabled = at > 0)
        Text("${at + 1} / ${steps.size}", style = Theme[typography][caption], color = Theme[colors][textSecondary])
        Button(stringResource(Res.string.call_target_next), { index = at + 1 }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, enabled = at < steps.lastIndex)
    }
}

/** What the gateway calls an event, as a line's title. */
private fun Kanban4Event.words(): String = kind.replace('_', ' ').replaceFirstChar { it.uppercase() }

/** Never dump a raw event (for instance, claimed carries the worker lock). */
private fun Kanban4Event.explanation(): String? {
    val fields = payload as? JsonObject ?: return null
    val key = when (kind) {
        "blocked", "scheduled", "reclaimed", "dependency_wait" -> "reason"
        "status", "unblocked" -> "status"
        "assigned", "claimed" -> "assignee"
        "commented" -> "author"
        else -> return null
    }
    return (fields[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
}
