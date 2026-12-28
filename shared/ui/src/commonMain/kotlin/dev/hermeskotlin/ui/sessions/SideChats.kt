package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.BotSession
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.core.sessions.SessionPage
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.bots.SideChatsState
import dev.hermeskotlin.ui.bots.botHistoryRows
import dev.hermeskotlin.ui.bots.botOrigin
import dev.hermeskotlin.ui.home.LunaChatRow
import dev.hermeskotlin.ui.home.LunaGutter
import dev.hermeskotlin.ui.home.LunaListSide
import dev.hermeskotlin.ui.home.LunaSectionLabel
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import org.jetbrains.compose.resources.stringResource

/**
 * The side chats a folded section still shows: none, except the open one, so folding never hides where the user
 * is. Open, all of them.
 */
internal fun visibleSideChats(sessions: List<SessionSummary>, collapsed: Boolean, selectedId: String?): List<SessionSummary> =
    if (collapsed) sessions.filter { it.id == selectedId } else sessions

/**
 * The Bots list's side chats, under the bots: their heading, which folds them, with a + for a new chat with the bot, then its
 * conversations as Home lists chats, the open one on its pane, and the way to more while there are more.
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
    item(key = "side-chats-label") {
        LunaSectionLabel(stringResource(Res.string.moon_lists_side_chats, label), collapsed = collapsed, onToggle = onToggle) {
            IconButton(Glyphs.Plus, contentDescription = stringResource(Res.string.port_side_chats_new, label), onClick = onNewChat)
        }
    }
    state.notice?.let { message ->
        item(key = "side-chats-notice") { MessageBanner(message, onDismiss = onDismissNotice, modifier = Modifier.padding(vertical = 4.dp)) }
    }
    items(visibleSideChats(state.sessions, collapsed, selectedId), key = { "side:${it.id}" }) { session ->
        LunaChatRow(
            session,
            status = statuses[session.id],
            draft = session.id in drafts,
            selected = session.id == selectedId,
            onClick = { onOpen(session) },
            onActions = { onActions(session) },
        )
    }
    if (collapsed) return
    sideChatsTail(state, label, onLoadMore, onRetry)
}

/** What follows the rows: the next page, that it's on its way, why they couldn't be read, or that there are none. */
private fun LazyListScope.sideChatsTail(
    state: SideChatsState, label: String, onLoadMore: () -> Unit, onRetry: () -> Unit, runsOnly: Boolean = false,
) {
    when {
        state.loading -> item(key = "side-chats-loading") { ListSpinner() }
        state.error != null -> item(key = "side-chats-error") {
            ListWords(
                stringResource(Res.string.port_side_chats_failed, label, state.error),
                action = stringResource(Res.string.bots_try_again), onAction = onRetry,
            )
        }
        state.canLoadMore -> item(key = "side-chats-more") { MoreRow(stringResource(Res.string.port_side_chats_more), onLoadMore) }
        state.sessions.isEmpty() -> item(key = "side-chats-empty") {
            ListWords(if (runsOnly) stringResource(Res.string.sessions_no_runs) else stringResource(Res.string.port_side_chats_empty, label))
        }
    }
}

/** In place of a list's rows, on their margin: why there are none, and the way on when there is one. */
@Composable
internal fun ListWords(words: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaGutter, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CopyableOnDesktop { Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
        if (action != null) Button(action, onClick = onAction, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
    }
}

/** The last line of a list that goes on, in the column of its titles: a tap reads the next page. */
@Composable
internal fun MoreRow(words: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .handCursor()
            .clickable(null, indication = rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button, onClick = onClick)
            .heightIn(min = MinTouchTarget)
            .padding(start = LunaGutter + ledgerTimeWidth(), end = LunaGutter),
        contentAlignment = Alignment.CenterStart,
    ) { Text(words, style = Theme[typography][labelStyle], color = Theme[colors][accentText]) }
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
        SheetHeader(stringResource(Res.string.moon_lists_side_chats, label), stringResource(Res.string.port_side_chats_detail, label))
        val options = listOf(stringResource(Res.string.sessions_mode_chats), stringResource(Res.string.sessions_runs), stringResource(Res.string.sessions_filter_all))
        SegmentedControl(
            options = HistoryTab.entries,
            selected = tab,
            onSelect = { next ->
                tab = next
                if (next != HistoryTab.Chats && history.nextOffset == 0 && history.sessions.isEmpty() && history.error == null) fetch = true
            },
            optionLabel = { options[it.ordinal] },
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
        )
        val runs = tab == HistoryTab.Runs
        val rows = remember(history.sessions, permanent, runs) { history.sessions.botHistoryRows(permanent, runs) }
        key(tab) {
            FadingColumn(Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = LunaListSide)) {
                if (tab == HistoryTab.Chats) {
                    items(state.sessions, key = { "sheet:${it.id}" }) { session ->
                        LunaChatRow(
                            session, status = statuses[session.id], draft = false, selected = session.id == selectedId,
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

/** One of a bot's past runs or chats: when it was, what it was, and where it came from. It is only there to open. */
@Composable
private fun HistoryRow(session: SessionSummary, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val from = session.botOrigin.takeIf { it.isNotBlank() }?.let(::chatPlatformName)
    val archived = if (session.archived) stringResource(Res.string.sessions_nav_archived) else null
    LedgerRow(
        time = ledgerTime(session.activityAt),
        title = session.displayTitle,
        modifier = Modifier
            .clip(shape)
            .handCursor()
            .clickable(null, indication = rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button, onClick = onOpen),
        detail = listOfNotNull(from, archived).joinToString(", "),
        gutter = LunaGutter,
    )
}
