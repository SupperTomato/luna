package dev.hermeskotlin.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.chrisbanes.haze.HazeState
import dev.hermeskotlin.core.chat.TodoItem
import dev.hermeskotlin.core.chat.TodoList
import dev.hermeskotlin.core.chat.TodoStatus
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.surfaceElevated
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Clock
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * The agent's plan above the composer. While its turn runs it's open and its moons fill as the agent works; afterwards
 * it folds to a line to look back at. Dismissing it hides that snapshot. A new plan replaces it, an emptied one removes
 * it. The pane is opaque, so [hazeState], kept for the caller, has nothing to blur.
 */
@Composable
fun TodoPanel(todos: TodoList?, live: Boolean, @Suppress("UNUSED_PARAMETER") hazeState: HazeState, onDismiss: (TodoList) -> Unit) {
    // Once a live plan finishes, let the last moon fill before it folds away.
    var settling by remember { mutableStateOf(false) }
    LaunchedEffect(live) {
        if (live) {
            settling = true
        } else if (settling) {
            delay(FINISHED_LINGER_MS)
            settling = false
        }
    }
    val visible = todos != null && todos.items.isNotEmpty()
    // Kept through the exit animation, so the panel doesn't empty before it leaves.
    var shown by remember { mutableStateOf(todos) }
    if (visible) shown = todos
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
    ) {
        (if (visible) todos else shown)?.let { list ->
            Plan(list, live = live || settling, onDismiss)
        }
    }
}

/** The plan by itself: one moon as full as the plan is done, the count in words, and the steps under it once opened. */
@Composable
private fun Plan(todos: TodoList, live: Boolean, onDismiss: (TodoList) -> Unit) {
    // Open while the agent works through it, folded once it's a past plan.
    var expanded by remember(live) { mutableStateOf(live) }
    DockPane {
        Row(
            Modifier.fillMaxWidth().handCursor().clickable { expanded = !expanded }.heightIn(min = MinTouchTarget)
                .padding(start = PageCardSide, end = if (live) PageCardSide else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(WorkGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhaseMark(todos.done / todos.total.coerceAtLeast(1).toFloat(), Modifier.padding(horizontal = 3.dp), WorkMoonSize)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (live) Res.string.chat_plan_done_of else Res.string.moon_work_last_plan, todos.done, todos.total),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][if (live) text else textSecondary],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Folded, the step in hand still shows.
                val current = todos.items.firstOrNull { it.status == TodoStatus.InProgress }
                if (live && !expanded && current != null) {
                    Text(current.content, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            UnstyledIcon(
                if (expanded) Glyphs.ChevronDown else Glyphs.ChevronUp,
                contentDescription = stringResource(if (expanded) Res.string.chat_tasks_fold else Res.string.chat_tasks_show),
                tint = Theme[colors][textTertiary],
                modifier = Modifier.size(14.dp),
            )
            if (!live) IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_dismiss), onClick = { onDismiss(todos) })
        }
        AnimatedVisibility(visible = expanded) {
            PlanSteps(todos, live, Modifier.heightIn(max = 220.dp).verticalScrollWithBar().padding(start = PageCardSide, end = PageCardSide, top = 4.dp, bottom = 16.dp))
        }
    }
}

/**
 * What the running turn is doing, above the composer: a half moon that breathes, the [step] in words, how long the turn
 * has run, and Stop. Under the step, a moon for each subagent at work and for each step of the plan, with the count in
 * words. The technical details stay folded underneath until asked for: the gateway's status text, the tool and what it
 * was given, and the plan step by step.
 */
@Composable
internal fun ProgressPanel(
    step: LiveStep,
    status: String?,
    tool: ToolActivity?,
    todos: TodoList?,
    /** The running turn, which the running time counts from; null hides the time. */
    turnKey: String?,
    /** When the running turn started (epoch ms); null falls back to when the panel appeared. */
    turnStartedAtMillis: Long? = null,
    onStop: () -> Unit,
    canStop: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    val plan = todos?.takeIf { it.items.isNotEmpty() }
    val statusDetail = status?.takeIf { it.isNotBlank() && Words.Said(it) != step.title }
    val toolDetail = tool?.let { t -> listOfNotNull(t.name, t.detail?.takeIf { it.isNotBlank() }).joinToString(": ") }
    val hasDetails = statusDetail != null || toolDetail != null || plan != null
    val detailsAction = stringResource(if (expanded) Res.string.chat_hide_details else Res.string.chat_show_details)
    val detailsState = stringResource(if (expanded) Res.string.chat_details_shown else Res.string.chat_details_hidden)
    val line = Theme[typography][bodySmall].lineHeightDp()
    val above = ((MinTouchTarget - line) / 2).coerceAtLeast(6.dp)
    DockPane {
        // The strip opens and folds the details; the details themselves scroll without folding.
        Row(
            Modifier.fillMaxWidth()
                .then(
                    if (hasDetails) Modifier
                        .handCursor()
                        .clickable(onClickLabel = detailsAction) { expanded = !expanded }
                        .semantics { stateDescription = detailsState }
                    else Modifier,
                )
                .padding(start = PageCardSide),
            verticalAlignment = Alignment.Top,
        ) {
            // The question the user is asked stands under it: the moon turns copper until it's answered.
            val waits = step.title == Words.Of(Res.string.chat_screen_waiting)
            WorkMoon(if (waits) WorkState.NeedsYou else WorkState.UnderWay, Modifier.padding(start = 3.dp, end = 3.dp + WorkGap, top = above + (line - WorkMoonSize) / 2))
            Column(Modifier.weight(1f).padding(top = above, bottom = above.coerceAtMost(14.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        step.title.text(),
                        modifier = Modifier.weight(1f, fill = false),
                        style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium),
                        color = Theme[colors][text],
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hasDetails) UnstyledIcon(
                        if (expanded) Glyphs.ChevronDown else Glyphs.ChevronUp,
                        contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(12.dp),
                    )
                }
                step.detail?.let {
                    Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                step.teamProgress?.let { Count(step.team.map { it.workState() }, it.text()) }
                if (plan != null) {
                    val inHand = planStep(plan)
                    Count(
                        plan.items.filter { it.status != TodoStatus.Cancelled }.map { it.status.workState() },
                        if (inHand != null) stringResource(Res.string.chat_plan_step_of, inHand, plan.total)
                        else stringResource(Res.string.chat_plan_done_of, plan.done, plan.total),
                    )
                }
            }
            turnKey?.let { key(it) { RunningTime(turnStartedAtMillis, Modifier.padding(start = 12.dp, top = above + (line - Theme[typography][caption].lineHeightDp()) / 2)) } }
            IconButton(Glyphs.Square, stringResource(Res.string.chat_stop_task), onStop, enabled = canStop, tint = Theme[colors][text], iconSize = 16.dp)
        }
        AnimatedVisibility(visible = expanded && hasDetails) {
            Column(
                Modifier.heightIn(max = 240.dp).verticalScrollWithBar().padding(start = PageCardSide, end = PageCardSide, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                statusDetail?.let { DetailLine(stringResource(Res.string.chat_detail_status), it) }
                toolDetail?.let { DetailLine(stringResource(Res.string.chat_detail_tool), it) }
                plan?.let { PlanSteps(it, live = true) }
            }
        }
    }
}

@Composable
private fun DetailLine(name: String, value: String) {
    Text(
        stringResource(Res.string.chat_detail_line, name, value),
        style = Theme[typography][bodySmall],
        color = Theme[colors][textSecondary],
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = WorkMark + WorkGap),
    )
}

/** The air between a pane over the composer and what stands above it. */
internal val DockGap = 6.dp

/** A pane over the composer, on the margin of the app's cards. Opaque: the transcript scrolls under it. */
@Composable
internal fun DockPane(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .padding(start = PageCardSide, end = PageCardSide, top = DockGap)
            .fillMaxWidth()
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surfaceElevated], floating = true),
        content = content,
    )
}

/**
 * How far a team or a plan has come: a small moon for each of its parts, or, past [MOST_MOONS], one as full as the
 * whole is done, and the count in words. The moons are silent, since the words say it.
 */
@Composable
private fun Count(parts: List<WorkState>, words: String) {
    Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (parts.size <= MOST_MOONS) parts.forEach { WorkMoon(it, size = 10.dp, breathes = false) }
            else PhaseMark(parts.count { it == WorkState.Done } / parts.size.toFloat(), size = 12.dp)
        }
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private const val MOST_MOONS = 8

/**
 * How long the turn has run, "0:42", ticking on the second from [startedAtMillis] (or from when this panel appeared if
 * the start time isn't known). Screen readers skip it: read out, it would change under them every second.
 */
@Composable
private fun RunningTime(startedAtMillis: Long?, modifier: Modifier = Modifier) {
    val fallback = remember { Clock.System.now().toEpochMilliseconds() }
    Text(
        runningTime(secondsSince(startedAtMillis ?: fallback)),
        style = Theme[typography][caption],
        color = PhaseTone.Working.color(),
        modifier = modifier.clearAndSetSemantics {},
        maxLines = 1,
    )
}

/** Seconds as a clock reads them: "0:42", "12:05", "1:02:03". */
internal fun runningTime(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val (h, m, sec) = Triple(s / 3600, s % 3600 / 60, s % 60)
    val mm = if (h > 0) m.toString().padStart(2, '0') else m.toString()
    return (if (h > 0) "$h:" else "") + "$mm:${sec.toString().padStart(2, '0')}"
}

/** The plan step by step, each under its parent. */
@Composable
private fun PlanSteps(plan: TodoList, live: Boolean, modifier: Modifier = Modifier) {
    val steps = remember(plan) { plan.tree() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        steps.forEach { (item, depth) -> PlanStep(item, depth, live) }
    }
}

/** One step: its moon full once it's done, half while it's in hand and dark until then. The one in hand is in full ink. */
@Composable
private fun PlanStep(item: TodoItem, depth: Int, live: Boolean) {
    val style = Theme[typography][bodySmall]
    val dropped = item.status == TodoStatus.Cancelled
    val inHand = item.status == TodoStatus.InProgress
    Row(Modifier.fillMaxWidth().padding(start = (depth * 20).dp), horizontalArrangement = Arrangement.spacedBy(WorkGap)) {
        val place = Modifier.padding(start = 3.dp, end = 3.dp, top = ((style.lineHeightDp() - WorkMoonSize) / 2).coerceAtLeast(0.dp))
        // A past plan's step isn't still running, whatever it was marked: it was left half way.
        if (inHand && !live) PhaseMark(0.5f, place, WorkMoonSize, PhaseTone.Quiet)
        else WorkMoon(item.status.workState(), place, breathes = false)
        Text(
            item.content,
            style = if (dropped) style.copy(textDecoration = TextDecoration.LineThrough) else style,
            color = Theme[colors][when {
                inHand && live -> text
                item.status == TodoStatus.Completed || dropped -> textTertiary
                else -> textSecondary
            }],
            modifier = Modifier.weight(1f),
        )
    }
}

private fun TodoStatus.workState(): WorkState = when (this) {
    TodoStatus.Completed -> WorkState.Done
    TodoStatus.InProgress -> WorkState.UnderWay
    TodoStatus.Pending, TodoStatus.Cancelled -> WorkState.Waiting
}

private const val FINISHED_LINGER_MS = 4_000L
