package dev.hermeskotlin.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Hash
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.sessions.RowContextMenu
import dev.hermeskotlin.ui.sessions.RowMenuItem
import dev.hermeskotlin.ui.sessions.RowStatus
import dev.hermeskotlin.ui.sessions.RowTone
import dev.hermeskotlin.ui.sessions.chatDoneFaint
import dev.hermeskotlin.ui.sessions.chatIsDone
import dev.hermeskotlin.ui.sessions.menuKeys
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.sessions.rowStatusWords
import dev.hermeskotlin.ui.sessions.rowTone
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/**
 * The name of a part of the list ("Today", "Threads"), in the page's serif, where its rows' times stand; [onToggle] folds
 * the part away. [tools] stand at the line's end, over the marks.
 */
@Composable
internal fun LunaSectionLabel(
    words: String,
    modifier: Modifier = Modifier,
    tint: Color = Theme[colors][textSecondary],
    collapsed: Boolean? = null,
    onToggle: (() -> Unit)? = null,
    toggleLabel: String? = null,
    tools: (@Composable RowScope.() -> Unit)? = null,
) {
    val folded = collapsed?.let { stringResource(if (it) Res.string.sessions_collapsed else Res.string.sessions_expanded) }
    val named = Theme[typography][section]
    val style = if (LocalDesktopLayout.current) named.copy(fontSize = 17.sp, lineHeight = 22.sp) else named
    Row(
        modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(start = LunaGutter, top = if (LocalDesktopLayout.current) 8.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .then(
                    if (onToggle != null) {
                        Modifier.heightIn(min = MinTouchTarget).clip(RoundedCornerShape(Theme[radii][radiusSmall])).handCursor()
                            .combinedClickable(onClick = onToggle, onClickLabel = toggleLabel)
                    } else Modifier,
                )
                .semantics(mergeDescendants = true) {
                    heading()
                    if (folded != null) stateDescription = folded
                },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(words, style = style, color = tint, singleLine = true, modifier = Modifier.weight(1f, fill = false))
            if (collapsed != null) {
                UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp).rotate(if (collapsed) -90f else 0f))
            }
        }
        if (tools != null) tools()
    }
}

/**
 * When something was, as the ledger's column of times says it: the clock today and yesterday, the weekday within the
 * week, the day this year, the month before that.
 */
internal fun ledgerTime(at: LocalMoment, now: LocalMoment, use24Hour: Boolean, words: TimeWords = TimeWords.current): String {
    val daysAgo = now.epochDay - at.epochDay
    return when {
        // The column is narrow and what is around the time says which half of the day it was: no AM or PM.
        daysAgo <= 1L -> if (use24Hour) clockTime(at, true, words) else "${(at.hour % 12).let { if (it == 0) 12 else it }}:${at.minute.toString().padStart(2, '0')}"
        daysAgo < 7 -> words.weekdaysShort[at.dayOfWeek - 1]
        at.year == now.year -> fill(words.monthDay, words.monthsShort[at.month - 1], at.day)
        else -> "${words.monthsShort[at.month - 1]} \u2019${(at.year % 100).toString().padStart(2, '0')}"
    }
}

/** [ledgerTime] of a moment in epoch seconds; empty without one. */
@Composable
internal fun ledgerTime(epochSeconds: Double?, nowMillis: Long? = null): String {
    if (epochSeconds == null || epochSeconds <= 0 || !epochSeconds.isFinite()) return ""
    val use24Hour = uses24HourClock()
    val now = nowMillis ?: Clock.System.now().toEpochMilliseconds()
    return remember(epochSeconds, now / 60_000, use24Hour, TimeWords.current) {
        ledgerTime(localMoment((epochSeconds * 1000).toLong()), localMoment(now), use24Hour)
    }
}

/**
 * The line under a chat's title: what it's doing or waits on, else how it began; and that line's colour. What was said
 * stays quiet once read, so new replies and what goes on now stand out down the list.
 */
@Composable
internal fun lunaRowLine(session: SessionSummary, status: RowStatus?, draft: Boolean, snippet: Boolean): Pair<String?, Color> {
    val tone = rowTone(status, draft)
    val words = rowStatusWords(status, draft).map { stringResource(it) }.joinToString(", ").ifEmpty { null }
    val color = when (tone) {
        RowTone.Approval, RowTone.Question -> PhaseTone.NeedsYou.color()
        RowTone.Running, RowTone.Background, RowTone.Reply -> Theme[colors][textSecondary]
        else -> Theme[colors][textTertiary]
    }
    if (tone == RowTone.Running) return stringResource(Res.string.luna_shell_writing) to color
    val said = (if (snippet) session.snippet else null) ?: session.preview
    val line = said?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() && it != session.displayTitle }
    // A new reply shows what was said, with the full moon beside it; a draft or a wait says so in words.
    if (tone == RowTone.Reply && line != null) return line to color
    if (words != null) return words to color
    return line to Theme[colors][textTertiary]
}

/**
 * A chat in the list, a line of the ledger ([LedgerRow]): when it was last active, its title, then what it's doing or how
 * it began, and a small moon at the end when it has news: full for a reply not yet read, half for a chat Hermes works in,
 * copper for one that waits, dark for a draft. The open chat ([selected]) stands on a soft pane. Hold it (or right-click,
 * for its [menu]) for its actions. In [selectionMode] a tick takes the time's place. [compact] is the wide sidebar's row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LunaChatRow(
    session: SessionSummary,
    status: RowStatus?,
    draft: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onActions: () -> Unit,
    modifier: Modifier = Modifier,
    menu: (() -> List<RowMenuItem>)? = null,
    selectionMode: Boolean = false,
    checked: Boolean = false,
    thread: Boolean = false,
    projectLabel: String? = null,
    snippet: Boolean = false,
    compact: Boolean = false,
    /** A branched chat sits indented under the chat it was branched from. */
    indent: Dp = 0.dp,
    /** Another gateway's chat: its gateway (and profile) in a badge at the end of the preview line; null for this gateway's. */
    origin: String? = null,
    nowMillis: Long? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val title = dev.hermeskotlin.ui.sessions.chatListTitle5(session)
    // Another gateway's chat can only be opened on that gateway, not changed or selected here.
    val local = origin == null
    val (line, lineColor) = lunaRowLine(session, status, draft, snippet)
    val done = chatIsDone(session.id)
    val selectedWords = if (selectionMode) {
        stringResource(if (checked) Res.string.sessions_row_selected else Res.string.sessions_row_not_selected)
    } else null
    val tone = rowTone(status, draft)
    LedgerRow(
        time = ledgerTime(session.activityAt, nowMillis),
        title = title,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                when {
                    selectionMode && checked -> Modifier.background(Theme[colors][surface3])
                    selected || menuOpen -> Modifier.background(Theme[colors][surface2])
                    else -> Modifier
                },
            )
            .then(if (menu != null && !selectionMode) Modifier.onSecondaryPress { menuOpen = true }.menuKeys(menu) else Modifier)
            .handCursor()
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (local) onActions else null,
                onLongClickLabel = when {
                    !local -> null
                    selectionMode -> stringResource(Res.string.sessions_select)
                    else -> stringResource(Res.string.sessions_session_actions)
                },
                interactionSource = null,
                indication = rememberHoverIndication(Theme[colors][text], shape),
            )
            .then(if (selectedWords != null) Modifier.semantics { stateDescription = selectedWords } else Modifier)
            .chatDoneFaint(done)
            .padding(start = indent),
        detail = listOfNotNull(projectLabel, line).joinToString(" \u00b7 ").ifEmpty { null },
        fresh = status?.newReply == true,
        detailColor = if (line != null) lineColor else Theme[colors][textTertiary],
        detailLines = if (snippet) 2 else 1,
        gutter = LunaGutter,
        compact = compact,
        lead = if (selectionMode) ({ LunaTick(checked) }) else null,
        beside = {
            // The chat's emoji when the user turned it on and one was picked (chatnav4).
            dev.hermeskotlin.ui.chatnav4.ChatEmojiFace(session.id, 20.dp)
            if (thread) UnstyledIcon(Glyphs.Hash, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(14.dp))
            if (session.pinned && !thread) {
                UnstyledIcon(Glyphs.Pin, contentDescription = stringResource(Res.string.sessions_section_pinned), tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
            }
            if (done) UnstyledIcon(Glyphs.Check, contentDescription = null, tint = Theme[colors][success], modifier = Modifier.size(14.dp))
            dev.hermeskotlin.ui.chats3.Chats3TagChips(session.title)
        },
        after = if (origin != null) ({ dev.hermeskotlin.ui.sessions.ChatOriginBadge(origin) }) else null,
        mark = when (tone) {
            RowTone.Approval, RowTone.Question -> ({ PhaseMark(1f, tone = PhaseTone.NeedsYou) })
            RowTone.Running, RowTone.Background -> ({ PhaseMark(0.5f, tone = PhaseTone.Working) })
            RowTone.Reply -> ({ LunaUnreadDot() })
            RowTone.Draft -> ({ PhaseMark(0f, tone = PhaseTone.Quiet) })
            RowTone.Idle -> null
        },
    )
    if (menu != null) RowContextMenu(menuOpen, onDismiss = { menuOpen = false }, items = menu)
}

/** A small full moon for something not yet read, said as "Unread". */
@Composable
internal fun LunaUnreadDot(modifier: Modifier = Modifier) =
    PhaseMark(1f, modifier, size = 11.dp, contentDescription = stringResource(Res.string.luna_shell_unread_dot))

/** A row's tick while picking several chats, in the time's place. */
@Composable
private fun LunaTick(checked: Boolean) {
    Box(Modifier.size(24.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        if (checked) {
            Box(Modifier.size(23.dp).background(Theme[colors][accent], CircleShape), contentAlignment = Alignment.Center) {
                UnstyledIcon(Glyphs.Check, contentDescription = null, tint = Theme[colors][onAccent], modifier = Modifier.size(14.dp))
            }
        } else {
            Box(Modifier.size(23.dp).border(1.5.dp, Theme[colors][textMuted], CircleShape))
        }
    }
}

/** Lays an element out [start] and [end] wider than its place: to the screen's side, or level with what is drawn wider. */
internal fun Modifier.reach(start: Dp, end: Dp): Modifier = layout { measurable, constraints ->
    val before = start.roundToPx()
    val width = constraints.maxWidth + before + end.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-before, 0) }
}
