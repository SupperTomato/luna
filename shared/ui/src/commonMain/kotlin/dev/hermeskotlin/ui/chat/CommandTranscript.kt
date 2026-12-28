package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.CommandEntry
import dev.hermeskotlin.core.chat.CommandLog
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaMirrored
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Under a finished reply that ran commands, a small line, "4 commands, 6.1 s, 1 failed", opening a sheet of every command
 * it ran, in order, with output, exit code and time, failures marked; filtered to commands or all tools.
 */
@Composable
internal fun CommandRunMarker(reply: ChatMessage.Assistant) {
    val summary = remember(reply.tools) { CommandLog.summary(reply) } ?: return
    var open by rememberSaveable(reply.key) { mutableStateOf(false) }
    val ran = listOfNotNull(
        pluralStringResource(Res.plurals.port2_commands_count, summary.commands, summary.commands),
        if (summary.seconds > 0) stringResource(Res.string.port2_commands_seconds, tenths(summary.seconds)) else null,
    ).joinToString(", ")
    val failed = if (summary.failed > 0) pluralStringResource(Res.plurals.port2_commands_failed, summary.failed, summary.failed) else null
    val trouble = Theme[colors][danger]
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    Row(
        Modifier
            // Its light reaches a little past the words, which keep to the transcript's lines.
            .offset(x = -MARKER_LIGHT)
            .clip(shape)
            .handCursor()
            .clickable(
                interactionSource = null, indication = rememberHoverIndication(Theme[colors][textSecondary], shape), role = Role.Button,
            ) { open = true }
            .heightIn(min = 32.dp)
            .padding(horizontal = MARKER_LIGHT, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(Glyphs.SquareTerminal, Theme[colors][textTertiary], Modifier.size(WorkMark), TintedIconSize.Small)
        Text(
            buildAnnotatedString {
                append(ran)
                if (failed != null) {
                    append(", ")
                    withStyle(SpanStyle(color = trouble)) { append(failed) }
                }
            },
            Modifier.weight(1f, fill = false).padding(start = WorkGap, end = 6.dp),
            style = Theme[typography][caption],
            color = Theme[colors][textTertiary],
        )
        UnstyledIcon(
            Glyphs.ChevronRight, contentDescription = null, tint = Theme[colors][textTertiary],
            modifier = Modifier.size(11.dp).lunaMirrored(),
        )
    }
    CommandTranscriptSheet(open, reply, onDismiss = { open = false })
}

private val MARKER_LIGHT = 8.dp

private enum class CommandFilter { Commands, All }

/** Every command of a reply one under another, as a timeline of moons, each with what it printed; or every tool it used. */
@Composable
internal fun CommandTranscriptSheet(visible: Boolean, reply: ChatMessage.Assistant, onDismiss: () -> Unit) {
    var filter by remember { mutableStateOf(CommandFilter.Commands) }
    LunaChatSheet(visible = visible, onDismiss = onDismiss) {
        val entries = remember(reply.tools, filter) { CommandLog.entries(reply, commandsOnly = filter == CommandFilter.Commands) }
        val tools = remember(reply.tools) { reply.tools.associateBy { it.id } }
        LunaSheetTitle(stringResource(Res.string.port2_commands_title))
        FlowRow(Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(Res.string.port2_commands_filter_commands), filter == CommandFilter.Commands, onClick = { filter = CommandFilter.Commands })
            Chip(stringResource(Res.string.port2_commands_filter_all), filter == CommandFilter.All, onClick = { filter = CommandFilter.All })
        }
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar().padding(horizontal = LunaSheetEdge)) {
            entries.forEachIndexed { index, entry ->
                key(entry.id) { CommandStep(entry, tools[entry.id], hasPrevious = index > 0, hasNext = index < entries.lastIndex) }
            }
        }
    }
}

/**
 * One call of the transcript: its moon, the command as it was given, how it ended and what it printed. Another tool's
 * call, whose input is no command line, is said in words, as the reply's own timeline says it.
 */
@Composable
private fun CommandStep(entry: CommandEntry, tool: ToolActivity?, hasPrevious: Boolean, hasNext: Boolean) {
    val inWords = if (entry.isCommand || tool == null) null else toolStepTitle(tool)
    val style = Theme[typography][if (inWords != null) bodySmall else code]
    val line = style.lineHeightDp()
    val middle = STEP_TOP + line / 2
    Box {
        WorkRail(middle, hasPrevious, hasNext)
        WorkMoon(entry.workState(), Modifier.padding(start = (WorkMark - WorkMoonSize) / 2, top = middle - WorkMoonSize / 2))
        Column(
            Modifier.fillMaxWidth().padding(start = WorkMark + WorkGap, top = STEP_TOP, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // The copy glyph ends on the margin, its target a little past it, as over a well.
            Row(Modifier.reach(0.dp, 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    inWords ?: entry.command ?: entry.tool,
                    Modifier.weight(1f),
                    style = style,
                    color = Theme[colors][text],
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                entry.command?.let { CopyButton(stripAnsi(it), Modifier.lunaReachOver((COPY_BOX - line) / 2)) }
            }
            val exit = entry.exitCode
            val ended = listOfNotNull(
                when {
                    entry.running -> stringResource(Res.string.port2_commands_running)
                    exit != null -> stringResource(Res.string.port2_commands_exit, exit)
                    entry.failed -> stringResource(Res.string.port2_commands_failed_plain)
                    else -> null
                },
                entry.durationSeconds?.let { stringResource(Res.string.port2_commands_seconds, tenths(it)) },
            )
            if (ended.isNotEmpty()) {
                Text(ended.joinToString(", "), style = Theme[typography][caption], color = Theme[colors][if (entry.failed) danger else textTertiary])
            }
            entry.output?.let { OutputWell(it.takeLast(OUTPUT_SHOWN), Modifier.padding(top = 4.dp), maxHeight = 240.dp) }
        }
    }
}

/** Over a step's first line, and how large a copy button's own box is. */
private val STEP_TOP = 10.dp
private val COPY_BOX = 32.dp

/** How a call stands, for its moon. A command nobody saw the exit code of can't claim that it went well. */
private fun CommandEntry.workState(): WorkState = when {
    running -> WorkState.UnderWay
    failed -> WorkState.Failed
    isCommand && exitCode == null -> WorkState.Unknown
    else -> WorkState.Done
}

/** Seconds to one decimal, "6.1". */
private fun tenths(seconds: Double): String {
    val t = (seconds * 10).roundToLong()
    return "${t / 10}.${t % 10}"
}

private const val OUTPUT_SHOWN = 6_000
