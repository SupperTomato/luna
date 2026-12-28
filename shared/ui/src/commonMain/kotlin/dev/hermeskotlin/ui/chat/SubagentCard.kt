package dev.hermeskotlin.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.SubagentRow
import dev.hermeskotlin.core.chat.SubagentStatus
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A subagent's world and the air after it: its words stand where the words of the app's rows do. */
internal val SubagentWorldSize = 30.dp
internal val SubagentWorldGap = 14.dp

/** The world a subagent goes by, the same wherever its goal is named, wearing how it stands. [said] names that for a screen reader. */
@Composable
internal fun SubagentWorld(row: SubagentRow, modifier: Modifier = Modifier, said: String? = null) =
    World(row.goal, modifier, SubagentWorldSize, row.status.workState().mark(), said)

/**
 * A subagent as a row on its sheet: its world, what it was sent to do, what it does right now or how it ended, and what
 * that took. It opens in place to the details. The subagents it started in turn stand under it, a little further in.
 */
@Composable
internal fun SubagentCard(row: SubagentRow) {
    var expanded by remember(row.key) { mutableStateOf(false) }
    val live = row.status.live
    val hasMore = row.activity.isNotEmpty() || row.summary != null || row.filesWritten.isNotEmpty() || row.goal.length > 80
    val detailsAction = stringResource(if (expanded) Res.string.chat_hide_details else Res.string.chat_show_details)
    val detailsState = stringResource(if (expanded) Res.string.chat_details_shown else Res.string.chat_details_hidden)
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val line = Theme[typography][body].lineHeightDp()
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(
                    if (hasMore) Modifier
                        .handCursor()
                        .clickable(
                            interactionSource = null, indication = rememberHoverIndication(Theme[colors][text], shape),
                            onClickLabel = detailsAction, role = Role.Button,
                        ) { expanded = !expanded }
                        .semantics { stateDescription = detailsState }
                    else Modifier.semantics(mergeDescendants = true) {},
                )
                .padding(horizontal = LunaSheetRowEdge, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(SubagentWorldGap),
        ) {
            // Level with the goal's first line, whatever the text size.
            SubagentWorld(row, Modifier.padding(top = ((line - SubagentWorldSize) / 2).coerceAtLeast(0.dp)), stringResource(statusWords(row.status)))
            Column(Modifier.weight(1f).padding(top = ((SubagentWorldSize - line) / 2).coerceAtLeast(0.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    row.goal,
                    style = Theme[typography][body].copy(fontWeight = FontWeight.Medium),
                    color = Theme[colors][text],
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // Folded, one line says where it's at: what it's doing now, or how it ended.
                val glance = if (live) row.thinking ?: row.activity.lastOrNull() else row.summary ?: row.activity.lastOrNull()
                if (!expanded && glance != null) Text(
                    glance,
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][if (row.status == SubagentStatus.Failed) danger else textSecondary],
                    maxLines = if (live) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                subagentMeta(row).takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        AnimatedVisibility(visible = expanded) {
            SubagentDetails(row, Modifier.padding(start = LunaSheetRowEdge + SubagentWorldSize + SubagentWorldGap, end = LunaSheetRowEdge, top = 4.dp, bottom = 14.dp))
        }
        if (row.children.isNotEmpty()) Column(Modifier.padding(start = 20.dp)) {
            row.children.forEach { child -> key(child.key) { SubagentCard(child) } }
        }
    }
}

@Composable
private fun SubagentDetails(row: SubagentRow, modifier: Modifier = Modifier) {
    val failed = row.status == SubagentStatus.Failed
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (row.activity.isNotEmpty()) DetailPart(stringResource(Res.string.chat_subagent_activity)) {
            CommentableSelection(CommentSource(row.key, "the activity of the subagent working on “${row.goal.take(80)}”", code = true)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.activity.forEach { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
                }
            }
        }
        row.summary?.let { summary ->
            DetailPart(stringResource(if (failed) Res.string.chat_subagent_what_went_wrong else Res.string.chat_subagent_result)) {
                CommentableSelection(CommentSource(row.key, "the result of the subagent working on “${row.goal.take(80)}”")) {
                    Text(summary, style = Theme[typography][bodySmall], color = Theme[colors][if (failed) danger else text])
                }
            }
        }
        if (row.filesWritten.isNotEmpty()) DetailPart(stringResource(Res.string.chat_subagent_files_written)) {
            CopyableOnDesktop {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.filesWritten.forEach { Text(it, style = Theme[typography][code], color = Theme[colors][textSecondary]) }
                }
            }
        }
    }
}

/** One part of the details under its quiet name. */
@Composable
private fun DetailPart(name: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(name, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        content()
    }
}

/** How a subagent stands, in words. */
internal fun statusWords(status: SubagentStatus): StringResource = when (status) {
    SubagentStatus.Running -> Res.string.chat_subagent_running
    SubagentStatus.Queued -> Res.string.chat_subagent_waiting
    SubagentStatus.Done -> Res.string.chat_subagent_done
    SubagentStatus.Failed -> Res.string.chat_tool_failed
    SubagentStatus.Interrupted -> Res.string.chat_process_stopped
    SubagentStatus.Unwatched -> Res.string.chat_subagent_running_background
}

/** How it stands, for its moon. One that was stopped never got there; one that nothing here watches can't claim to be at work. */
internal fun SubagentStatus.workState(): WorkState = when (this) {
    SubagentStatus.Queued -> WorkState.Waiting
    SubagentStatus.Running -> WorkState.UnderWay
    SubagentStatus.Done -> WorkState.Done
    SubagentStatus.Failed, SubagentStatus.Interrupted -> WorkState.Failed
    SubagentStatus.Unwatched -> WorkState.Unknown
}

/** "Claude Haiku 4.5, 12s, 5 tools", whichever are known. The state is among them unless the words before it say it. */
@Composable
internal fun subagentMeta(row: SubagentRow, includeStatus: Boolean = true, includeTime: Boolean = true): String = listOfNotNull(
    row.model?.let(::displayModelName),
    when (row.status.takeIf { includeStatus }) {
        SubagentStatus.Queued -> stringResource(Res.string.chat_subagent_waiting)
        SubagentStatus.Interrupted -> stringResource(Res.string.chat_process_stopped)
        SubagentStatus.Unwatched -> stringResource(Res.string.chat_subagent_in_background)
        else -> null
    },
    row.durationSeconds?.takeIf { includeTime && !row.status.live }?.let(::formatDuration),
    row.toolCount?.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.chat_tool_count, it, it) },
).joinToString(", ")
