package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.ToolRisk
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.HorizontalScrollbar
import dev.hermeskotlin.designsystem.components.LocalTextHighlights
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.highlightColor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.components.withHighlights
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ShieldAlert
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A step of the timeline that opens where it stands to what it was given and what came back, or the edit it made. A
 * subagent's transcript is made of these; the chat's own steps open on their details page instead ([StepRow]).
 */
@Composable
internal fun ToolRow(
    tool: ToolActivity, messageKey: String? = null, offset: String? = null, hasPrevious: Boolean = false, hasNext: Boolean = false,
) {
    val hasDetails = tool.input != null || tool.output != null || tool.savedOutput != null || tool.diff != null || tool.risk != null
    // Saved: what was opened stays open when the activity is made again, as on unfolding a foldable.
    var expanded by rememberSaveable(tool.id) { mutableStateOf(false) }
    Column {
        StepRow(
            tool, offset, hasPrevious, hasNext,
            current = tool.running || expanded,
            clickLabel = if (expanded) Res.string.chat_hide_details else Res.string.chat_show_details,
            onClick = if (hasDetails) ({ expanded = !expanded }) else null,
        )
        Column(Modifier.padding(start = WorkMark + WorkGap)) {
            // A memory write's outcome: saved, waiting for you (approve here), full (memorybots/MemoryToolBadge.kt).
            dev.hermeskotlin.ui.memorybots.MemoryToolOutcomeLine(tool.name, tool.output)
            // `claude -p` / `codex exec` run through the terminal, as a delegation card (replycards/CliDelegationCard.kt).
            dev.hermeskotlin.ui.replycards.CliDelegationCard(tool)
        }
        if (hasDetails && expanded) ToolDetailsContent(tool, messageKey, Modifier.padding(top = 4.dp, bottom = 16.dp))
    }
}

/** What went into a call and what came out, each under its name in a well of its own, the edit it made between them. */
@Composable
internal fun ToolDetailsContent(tool: ToolActivity, messageKey: String?, modifier: Modifier = Modifier) {
    // The input, changes and output can each be commented on, named after the call so the agent finds it.
    fun source(part: String) = messageKey?.let {
        val what = tool.detail?.lineSequence()?.firstOrNull()?.trim()?.takeIf { d -> d.isNotEmpty() }?.let { d -> " (“${d.take(80)}”)" }.orEmpty()
        CommentSource(it, "the $part of your ${tool.name} tool call$what", code = true)
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tool.risk?.let { RiskNote(it) }
        tool.input?.let { OutputBlock(stringResource(Res.string.chat_tool_input), it, maxHeight = DETAIL_HEIGHT, source = source("input")) }
        // An edit reads as GitHub shows a commit: each file with its counts, both sides' line numbers, the code coloured.
        tool.diff?.let { DiffView(it, title = stringResource(Res.string.chat_tool_changes), source = source("changes")) }
        // A `ui` part or an MCP result drawn as a card, above the raw output (replycards/ToolResultCardView.kt).
        dev.hermeskotlin.ui.replycards.ToolResultCardView(tool)
        ExpandableToolOutput(tool, messageKey) {
            tool.output?.let {
                // Folded behind “Raw output” when the result is drawn above (replyviews5/ToolBody5Views.kt).
                dev.hermeskotlin.ui.replyviews5.ToolRawOutput5(tool) {
                    val title = when {
                        tool.failed -> Res.string.chat_tool_error
                        tool.savedOutput != null -> Res.string.tools85_preview
                        else -> Res.string.chat_tool_output
                    }
                    OutputBlock(
                        stringResource(title), it, failed = tool.failed, maxHeight = DETAIL_HEIGHT,
                        source = source(if (tool.failed) "error" else "output"),
                    )
                }
            }
        }
        if (tool.running && tool.output == null) {
            Text(stringResource(Res.string.chat_tool_still_running), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
    }
}

/** What the scan found in the output, in the colour of a warning and without a box. The agent still saw it, fenced off as untrusted. */
@Composable
private fun RiskNote(risk: ToolRisk) {
    val style = Theme[typography][bodySmall]
    // Level with the first line, whatever the text size.
    val iconTop = ((style.lineHeightDp() - WorkMark) / 2).coerceAtLeast(0.dp)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(WorkGap)) {
        UnstyledIcon(Glyphs.ShieldAlert, contentDescription = null, tint = Theme[colors][warning], modifier = Modifier.padding(top = iconTop).size(WorkMark))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.chat_tool_risk), style = style, color = Theme[colors][text])
            risk.labels.takeIf { it.isNotEmpty() }?.let { labels ->
                Text(stringResource(Res.string.chat_tool_risk_found, labels.joinToString(", ")), style = style, color = Theme[colors][textSecondary])
            }
            if (risk.redacted) Text(stringResource(Res.string.chat_tool_redacted), style = style, color = Theme[colors][textSecondary])
        }
    }
}

/**
 * A recess for code and output. It reaches past the margin on both sides, as the app's panes do, so that the lines in it
 * start where the words over it do once they stand [PageCardSide] in.
 */
@Composable
internal fun Modifier.workWell(): Modifier =
    reach(PageCardSide, PageCardSide).clip(RoundedCornerShape(Theme[radii][radiusMedium])).background(Theme[colors][well])

/** What a well holds, said over it, with a way to copy [copy] at the line's end. */
@Composable
internal fun WellTitle(words: String, copy: String, modifier: Modifier = Modifier, color: Color = Theme[colors][textSecondary], copyLabel: String? = null) {
    // The copy glyph stands in some air of its own: the line reaches past the margin by that much, so the glyph ends on it.
    Row(modifier.reach(0.dp, 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(words, style = Theme[typography][bodySmall], color = color, modifier = Modifier.weight(1f))
        CopyButton(copy, label = copyLabel)
    }
}

/** Its [title] over [content] in a well, with a way to copy it. */
@Composable
internal fun OutputBlock(
    title: String, content: String, failed: Boolean = false, maxHeight: Dp = Dp.Unspecified, source: CommentSource? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // Copy takes the words, without the terminal's colour codes.
        WellTitle(title, stripAnsi(content), color = Theme[colors][if (failed) danger else textSecondary])
        OutputWell(content, maxHeight = maxHeight, source = source)
    }
}

/**
 * Code or output as it was printed, in its well: in the terminal's own colours, its long lines scrolling sideways rather
 * than wrapping, so that columns stay columns. With a [maxHeight] it scrolls within that too. [source] lets what is
 * selected in it be commented on.
 */
@Composable
internal fun OutputWell(content: String, modifier: Modifier = Modifier, maxHeight: Dp = Dp.Unspecified, source: CommentSource? = null) {
    val sideways = rememberScrollState()
    Box(modifier.workWell()) {
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (maxHeight.isSpecified) Modifier.heightIn(max = maxHeight).verticalScrollWithBar() else Modifier)
                .fadeWhereMore(sideways, sideways = true).horizontalScroll(sideways)
                .padding(horizontal = PageCardSide, vertical = 12.dp),
        ) {
            CommentableSelection(source) {
                BasicText(
                    rememberAnsiText(content).withHighlights(LocalTextHighlights.current, highlightColor()),
                    style = Theme[typography][code].copy(color = Theme[colors][text]),
                    softWrap = false,
                )
            }
        }
        // The desktop's bar along the foot, for the long lines.
        if (isDesktop) Box(Modifier.matchParentSize()) { HorizontalScrollbar(sideways, Modifier.align(Alignment.BottomStart).fillMaxWidth()) }
    }
}

/** How tall what went into a step and what came out may stand before each scrolls in its own well. */
private val DETAIL_HEIGHT = 260.dp

internal fun formatDuration(seconds: Double): String = when {
    seconds < 1 -> "<1s"
    seconds < 60 -> "${seconds.toInt()}s"
    else -> "${(seconds / 60).toInt()}m ${(seconds % 60).toInt()}s"
}
