package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.BackgroundEntry
import dev.hermeskotlin.core.chat.BackgroundPhase
import dev.hermeskotlin.core.chat.BackgroundRoster
import dev.hermeskotlin.core.chat.BackgroundWork
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.chat.SubagentCard
import dev.hermeskotlin.ui.home.worldSeed
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The rail can still be showing row marks when the sidebar stops observing the roster. */
internal fun Map<String, RowStatus>.withoutBackground(): Map<String, RowStatus> =
    filterValues { it.running || it.needsAttention }.mapValues { (_, row) -> row.copy(background = BackgroundWork()) }

/** The list can be paged or filtered. A roster-only chat still has a stored id and can be opened. */
private fun BackgroundRoster.conversations(known: List<SessionSummary>): List<Pair<SessionSummary, BackgroundEntry>> {
    if (sessions.isEmpty()) return emptyList()
    val remaining = sessions.keys.toMutableSet()
    return buildList {
        for (chat in known) {
            if (remaining.isEmpty()) break
            if (chat.id !in remaining && chat.lineageRootId !in remaining && chat.lineageIds.orEmpty().none { it in remaining }) continue
            add(chat to forSession(chat))
            remaining.remove(chat.id)
            chat.lineageRootId?.let(remaining::remove)
            remaining.removeAll(chat.lineageIds.orEmpty().toSet())
        }
        for (id in remaining) add(SessionSummary(id, title = id) to sessions.getValue(id))
    }
}

/**
 * A read-only view of background work in the selected profile, beside the chat list's filters: each chat that has some by its
 * name, how much there is, and the tasks the gateway tells of under it.
 */
@Composable
internal fun BackgroundWorkEntry(
    roster: BackgroundRoster,
    sessions: List<SessionSummary>,
    onRefresh: () -> Unit,
    onOpen: (SessionSummary) -> Unit,
) {
    if (roster.phase == BackgroundPhase.Disabled) return
    val rows = remember(roster.sessions, sessions) { roster.conversations(sessions) }
    val offline = roster.phase == BackgroundPhase.Offline
    val failed = roster.phase == BackgroundPhase.Failed
    val canAsk = roster.phase != BackgroundPhase.Loading && !offline
    val title = stringResource(Res.string.settings_background_work)
    var open by rememberSaveable { mutableStateOf(false) }
    Chip(title, selected = open, count = rows.size.takeIf { it > 0 }, onClick = {
        open = true
        if (canAsk) onRefresh()
    })
    BottomSheet(visible = open, onDismiss = { open = false }) {
        LunaSheetTitle(title, trailing = {
            IconButton(Glyphs.RefreshCw, stringResource(Res.string.background85_refresh), onRefresh, enabled = canAsk)
        })
        val notice = when (roster.phase) {
            BackgroundPhase.Offline -> Res.string.app_not_connected
            BackgroundPhase.Unsupported -> Res.string.background85_unsupported
            BackgroundPhase.Stale -> Res.string.background85_stale
            BackgroundPhase.Failed -> Res.string.background85_failed
            BackgroundPhase.Ready -> Res.string.background85_empty.takeIf { rows.isEmpty() }
            BackgroundPhase.Loading, BackgroundPhase.Disabled -> null
        }
        val told = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
        ScrollbarBox(Modifier.weight(1f, fill = false)) { listState ->
            LazyColumn(Modifier.fillMaxWidth(), listState, contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (notice != null) item(key = "notice") {
                    // With chats to show it is a line over them, else it is all the sheet has to say.
                    if (rows.isNotEmpty()) Box(told) { SheetNote(stringResource(notice), wrong = failed) }
                    else LunaSheetEmpty(if (offline || failed) Glyphs.CloudOff else Glyphs.SquareTerminal, stringResource(notice), modifier = told, error = failed)
                }
                if (notice == null && rows.isEmpty()) item(key = "loading") { LunaSheetSkeleton(rows = 3) }
                rows.forEachIndexed { at, (chat, entry) ->
                    item(key = "chat:${chat.id}") {
                        WorkingChat(chat, entry.work, Modifier.padding(top = if (at == 0) 0.dp else 12.dp)) { open = false; onOpen(chat) }
                    }
                    // No control ids or stop buttons here. A roster read does not grant control of another chat.
                    itemsIndexed(entry.tasks, key = { index, task -> "task:${chat.id.length}:${chat.id}:$index:${task.key}" }) { _, task ->
                        Box(Modifier.padding(horizontal = LunaSheetCardEdge)) { SubagentCard(task) }
                    }
                }
            }
        }
    }
}

/** A chat with [work] under way: its world, its name as the heading of its tasks, and how much there is. A tap opens the chat. */
@Composable
private fun WorkingChat(chat: SessionSummary, work: BackgroundWork, modifier: Modifier, onClick: () -> Unit) {
    val counts = listOfNotNull(
        work.subagents.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.chat_subagent_count, it, it) },
        work.processes.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.moon_lists_shell_processes, it, it) },
    )
    Row(
        modifier
            .fillMaxWidth()
            .sheetRow(stringResource(Res.string.port4_chatnav4_catchup_open), onClick)
            .semantics { heading() }
            .padding(horizontal = SheetRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(chat.worldSeed, size = 40.dp, mark = WorldMark(0.5f, PhaseTone.Working))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(chat.displayTitle, style = Theme[typography][section], color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (counts.isNotEmpty()) Text(counts.joinToString(), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
    }
}
