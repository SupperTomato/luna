package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.BotSession
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.core.sessions.SessionPage
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.SideChatsState
import dev.hermeskotlin.ui.bots.botHistoryRows
import dev.hermeskotlin.ui.bots.botOrigin
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.app_collapsed
import dev.hermeskotlin.ui.resources.app_expanded
import dev.hermeskotlin.ui.resources.bots_try_again
import dev.hermeskotlin.ui.resources.sessions_filter_all
import dev.hermeskotlin.ui.resources.sessions_mode_chats
import dev.hermeskotlin.ui.resources.sessions_nav_archived
import dev.hermeskotlin.ui.resources.sessions_no_runs
import dev.hermeskotlin.ui.resources.sessions_runs
import dev.hermeskotlin.ui.resources.port_side_chats
import dev.hermeskotlin.ui.resources.port_side_chats_detail
import dev.hermeskotlin.ui.resources.port_side_chats_empty
import dev.hermeskotlin.ui.resources.port_side_chats_failed
import dev.hermeskotlin.ui.resources.port_side_chats_more
import dev.hermeskotlin.ui.resources.port_side_chats_new
import org.jetbrains.compose.resources.stringResource

/**
 * The side chats a folded section still shows: none, except the open one, so folding never hides where the user
 * is. Open, all of them.
 */
internal fun visibleSideChats(sessions: List<SessionSummary>, collapsed: Boolean, selectedId: String?): List<SessionSummary> =
    if (collapsed) sessions.filter { it.id == selectedId } else sessions

/**
 * The Bots list's Side chats, under the bots: a "Side chats · [label]" toggle with a + for a new chat with the bot,
 * then its conversations as the Chats list draws them, the open one filled, and "Show more" while there are more.
 */
internal fun LazyListScope.sideChats(
    state: SideChatsState,
    label: String,
    collapsed: Boolean,
    selectedId: String?,
    statuses: Map<String, RowStatus>,
    drafts: Set<String>,
    onToggle: () -> Unit,
    onNewChat: () -> Unit,
    onOpen: (SessionSummary) -> Unit,
    onActions: (SessionSummary) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onDismissNotice: () -> Unit,
) {
    item(key = "side-chats-label") { SideChatsToggle(label, collapsed, onToggle, onNewChat) }
    state.notice?.let { message ->
        item(key = "side-chats-notice") { MessageBanner(message, onDismiss = onDismissNotice, modifier = Modifier.padding(vertical = 4.dp)) }
    }
    items(visibleSideChats(state.sessions, collapsed, selectedId), key = { "side:${it.id}" }) { session ->
        SessionRow(
            session,
            selected = session.id == selectedId,
            showSnippet = false,
            status = statuses[session.id],
            draft = session.id in drafts,
            onClick = { onOpen(session) },
            onActions = { onActions(session) },
        )
    }
    if (collapsed) return
    sideChatsTail(state, label, onLoadMore, onRetry)
}

/** What follows the rows: Show more, a spinner, why they couldn't be read, or that there are none. */
private fun LazyListScope.sideChatsTail(
    state: SideChatsState, label: String, onLoadMore: () -> Unit, onRetry: () -> Unit, runsOnly: Boolean = false,
) {
    when {
        state.loading -> item(key = "side-chats-loading") { ListSpinner() }
        state.error != null -> item(key = "side-chats-error") {
            ListNotice(stringResource(Res.string.port_side_chats_failed, label, state.error), action = stringResource(Res.string.bots_try_again), onAction = onRetry)
        }
        state.canLoadMore -> item(key = "side-chats-more") {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp)) {
                Button(stringResource(Res.string.port_side_chats_more), onClick = onLoadMore, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            }
        }
        state.sessions.isEmpty() -> item(key = "side-chats-empty") {
            ListNotice(if (runsOnly) stringResource(Res.string.sessions_no_runs) else stringResource(Res.string.port_side_chats_empty, label))
        }
    }
}

/** "SIDE CHATS · VIVIAN" as a toggle, its chevron down while open, with a + for a new chat with the bot. */
@Composable
private fun SideChatsToggle(label: String, collapsed: Boolean, onToggle: () -> Unit, onNewChat: () -> Unit) {
    val state = stringResource(if (collapsed) Res.string.app_collapsed else Res.string.app_expanded)
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = MinTouchTarget)
                .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics(mergeDescendants = true) {
                    heading()
                    stateDescription = state
                }
                .padding(start = 6.dp, end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.port_side_chats, label).uppercase(),
                style = Theme[typography][eyebrow],
                color = Theme[colors][textTertiary],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            UnstyledIcon(
                Lucide.ChevronDown,
                contentDescription = null,
                tint = Theme[colors][textTertiary],
                modifier = Modifier.size(14.dp).rotate(if (collapsed) -90f else 0f),
            )
        }
        IconButton(Lucide.Plus, contentDescription = stringResource(Res.string.port_side_chats_new, label), onClick = onNewChat, tint = Theme[colors][textTertiary])
    }
}

/**
 * A bot's other chats in a sheet, from its long press: what a "New chat with <bot>" left behind, newest first, to
 * open one in the bot's profile. The Bot Chat is never listed; it is the card's own door.
 */
@Composable
internal fun BotChatsSheet(
    visible: Boolean,
    label: String,
    state: SideChatsState,
    selectedId: String?,
    statuses: Map<String, RowStatus>,
    onDismiss: () -> Unit,
    onOpen: (SessionSummary) -> Unit,
    onActions: (SessionSummary) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    permanent: BotSession?,
    loadHistory: suspend (Int) -> ApiResult<SessionPage>,
) {
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        var tab by remember(visible) { mutableStateOf(HistoryTab.Chats) }
        var history by remember(visible, state.revision) { mutableStateOf(SideChatsState()) }
        var fetch by remember(visible, state.revision) { mutableStateOf(visible && tab != HistoryTab.Chats) }
        // Runs and All share one on-demand, read-only snapshot. Nothing extra is polled on Home.
        LaunchedEffect(fetch, state.revision) {
            if (!fetch) return@LaunchedEffect
            val offset = history.nextOffset
            history = history.copy(loading = true, error = null)
            history = when (val result = loadHistory(offset)) {
                is ApiResult.Success -> history.page(result.value, offset, SessionsApi.PAGE_SIZE) { true }
                else -> history.copy(error = result.errorMessage.orEmpty(), loading = false)
            }
            fetch = false
        }
        SheetHeader(stringResource(Res.string.port_side_chats, label), stringResource(Res.string.port_side_chats_detail, label))
        val options = listOf(stringResource(Res.string.sessions_mode_chats), stringResource(Res.string.sessions_runs), stringResource(Res.string.sessions_filter_all))
        SegmentedControl(
            options = HistoryTab.entries,
            selected = tab,
            onSelect = { next ->
                tab = next
                if (next != HistoryTab.Chats && history.nextOffset == 0 && history.sessions.isEmpty() && history.error == null) fetch = true
            },
            optionLabel = { options[it.ordinal] },
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        val runs = tab == HistoryTab.Runs
        val rows = remember(history.sessions, permanent, runs) { history.sessions.botHistoryRows(permanent, runs) }
        key(tab) {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp).padding(horizontal = 8.dp)) {
                if (tab == HistoryTab.Chats) {
                    items(state.sessions, key = { "sheet:${it.id}" }) { session ->
                        SessionRow(
                            session, selected = session.id == selectedId, showSnippet = false, status = statuses[session.id],
                            onClick = { onOpen(session) }, onActions = { onActions(session) },
                        )
                    }
                    sideChatsTail(state, label, onLoadMore, onRetry)
                } else {
                    items(rows, key = { it.id }) { session -> HistoryRow(session) { onOpen(session) } }
                    sideChatsTail(history.copy(sessions = rows), label, { fetch = true }, { fetch = true }, runsOnly = runs)
                }
            }
        }
    }
}

private enum class HistoryTab { Chats, Runs, All }

@Composable
private fun HistoryRow(session: SessionSummary, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).clickable(role = Role.Button, onClick = onOpen).padding(12.dp)) {
        Text(session.displayTitle, style = Theme[typography][body], color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
        val labels = listOfNotNull(
            runAge(session.activityAt).takeIf { it.isNotBlank() },
            session.botOrigin.takeIf { it.isNotBlank() },
            if (session.archived) stringResource(Res.string.sessions_nav_archived) else null,
        )
        if (labels.isNotEmpty()) Text(labels.joinToString(" · "), style = Theme[typography][eyebrow], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
