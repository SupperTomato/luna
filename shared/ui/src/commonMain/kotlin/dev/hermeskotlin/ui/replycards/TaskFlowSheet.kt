package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.replycards.TaskFlow
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.earthshine
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Crosshair
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.Workflow
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.chat.LocalOpenToolDetails
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.chat.formatDuration
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Under the newest reply that ran two or more tools: "Task flow", which opens the task step by step. A quiet row without
 * a ground of its own, so it never reads as one of the answers above it.
 */
@Composable
internal fun TaskFlowButton(message: ChatMessage.Assistant, last: Boolean) {
    if (!last || message.tools.size < 2) return
    var open by remember { mutableStateOf(false) }
    CardRow(
        stringResource(Res.string.rcards_flow),
        Modifier.widthIn(max = CardRowsWidth),
        mark = { CardMark(Glyphs.Workflow) },
        onClick = { open = true },
    )
    if (open) TaskFlowSheet(message, onDismiss = { open = false })
}

/**
 * The current or latest task from top to bottom: a moon per step (prompt, thinking, each tool, the answer) that shows how
 * far it is, joined by a hairline. Follow keeps the running step in view; a tap on a tool's step opens that call in the
 * tool details.
 */
@Composable
internal fun TaskFlowSheet(message: ChatMessage.Assistant, onDismiss: () -> Unit) {
    val host = LocalReplyCardsHost.current
    val openDetails = LocalOpenToolDetails.current
    val prompt = remember(host?.messages, message.key) {
        host?.messages?.let { all ->
            val at = all.indexOfFirst { it.key == message.key }
            (at - 1 downTo 0).asSequence().map { all[it] }.firstOrNull { it is ChatMessage.User } as? ChatMessage.User
        }
    }
    val steps = remember(prompt, message, host?.questionOpen) { runCatching { TaskFlow.steps(prompt, message, host?.questionOpen == true) }.getOrDefault(emptyList()) }
    val took = remember(message.tools) { message.tools.associate { it.id to it.durationSeconds } }
    val current = TaskFlow.current(steps)
    var follow by remember { mutableStateOf(message.streaming) }
    val list = rememberLazyListState()
    val moves = lunaMotionAllowed()
    LaunchedEffect(follow, current, steps.size) {
        if (!follow || current < 0) return@LaunchedEffect
        if (moves) list.animateScrollToItem(current) else list.scrollToItem(current)
    }
    LunaChatSheet(visible = true, onDismiss = onDismiss) {
        LunaSheetTitle(
            stringResource(Res.string.rcards_flow),
            stringResource(Res.string.rcards_flow_steps, steps.size),
            trailing = {
                Button(
                    stringResource(if (follow) Res.string.rcards_flow_following else Res.string.rcards_flow_follow),
                    onClick = { follow = !follow },
                    size = ButtonSize.Small,
                    variant = if (follow) ButtonVariant.Secondary else ButtonVariant.Ghost,
                    leadingIcon = Glyphs.Crosshair,
                )
            },
        )
        FadingColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), state = list, contentPadding = PaddingValues(bottom = 12.dp)) {
            itemsIndexed(steps) { i, step ->
                FlowStep(
                    step,
                    first = i == 0,
                    last = i == steps.lastIndex,
                    seconds = step.toolId?.let { took[it] },
                    onOpen = step.toolId?.let { id -> openDetails?.let { open -> { onDismiss(); open(message.key, id) } } },
                )
            }
        }
    }
}

/** One step on the rail: what it was and what it was about, and at the row's end how long it took, or how it stands. */
@Composable
private fun FlowStep(step: TaskFlow.Step, first: Boolean, last: Boolean, seconds: Double?, onOpen: (() -> Unit)?) {
    val (state, ink) = when (step.state) {
        TaskFlow.State.Running -> stringResource(Res.string.rcards_flow_running) to Theme[colors][earthshine]
        TaskFlow.State.Waiting -> stringResource(Res.string.rcards_flow_waiting) to Theme[colors][eclipse]
        TaskFlow.State.Queued -> stringResource(Res.string.rcards_flow_queued) to Theme[colors][textTertiary]
        // The full moon says it's done; the end of the row is free for its time.
        TaskFlow.State.Done -> seconds?.let { formatDuration(it) }.orEmpty() to Theme[colors][textTertiary]
        TaskFlow.State.Failed -> stringResource(Res.string.rcards_flow_failed) to Theme[colors][danger]
        TaskFlow.State.Stopped -> stringResource(Res.string.rcards_flow_stopped) to Theme[colors][textTertiary]
    }
    CardRailRow(
        first,
        last,
        mark = { FlowMoon(step.state) },
        modifier = Modifier
            .padding(horizontal = LunaSheetEdge)
            .then(if (onOpen != null) Modifier.cardRowPress(onClick = onOpen) else Modifier.semantics(mergeDescendants = true) {}),
        pad = 14.dp,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f).alignByBaseline()) {
                CardWords(
                    when (step.kind) {
                        TaskFlow.Kind.Prompt -> stringResource(Res.string.rcards_flow_prompt)
                        TaskFlow.Kind.Thinking -> stringResource(Res.string.rcards_flow_thinking)
                        TaskFlow.Kind.Reply -> stringResource(Res.string.rcards_flow_reply)
                        else -> toolWords(step.label)
                    },
                )
                // A prompt is its own words; any other step says beside its name what it was about.
                val about = if (step.kind == TaskFlow.Kind.Prompt) step.label else step.detail
                if (about.isNotEmpty()) CardQuiet(about, Modifier.padding(top = 1.dp), lines = 3)
            }
            if (state.isNotEmpty()) CardCaption(state, Modifier.alignByBaseline(), color = ink, lines = 1)
        }
    }
}

@Composable
private fun FlowMoon(state: TaskFlow.State) = when (state) {
    TaskFlow.State.Done -> StateMoon(done = true)
    TaskFlow.State.Running -> PhaseMark(0.5f, size = CardRailMark, tone = PhaseTone.Working)
    TaskFlow.State.Waiting -> PhaseMark(1f, size = CardRailMark, tone = PhaseTone.NeedsYou)
    TaskFlow.State.Queued, TaskFlow.State.Stopped -> PhaseMark(0f, size = CardRailMark, tone = PhaseTone.Quiet)
    TaskFlow.State.Failed -> UnstyledIcon(Glyphs.TriangleAlert, contentDescription = null, tint = Theme[colors][danger], modifier = Modifier.size(CardRailMark))
}

/** A tool's name as words: `web_search` is "Web search", and one a server brings along drops the server's part. */
internal fun toolWords(name: String): String =
    name.substringAfterLast("__").replace('_', ' ').replace('-', ' ').trim().replaceFirstChar { it.uppercaseChar() }.ifEmpty { name }
