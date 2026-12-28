package dev.hermeskotlin.ui.chatnav4

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.home.LunaGutter
import dev.hermeskotlin.ui.home.LunaListSide
import dev.hermeskotlin.ui.home.LunaSectionLabel
import dev.hermeskotlin.ui.home.LunaUnreadDot
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The recents switcher's page while [host] says it shows, over the transcript; live while shown. */
@Composable
internal fun ChatNav4RecentsLayer(host: ChatNav4Host, top: Dp, bottom: Dp) {
    if (!host.recentsShown) return
    val tick by host.changes.collectAsState(null)
    val cards = remember(tick, host) { host.recents() }
    PlatformBackHandler(enabled = true) { host.recentsShown = false }
    RecentsCards(
        cards = cards,
        openId = host.openId,
        top = top,
        bottom = bottom,
        onOpen = { session ->
            host.recentsShown = false
            if (session.id != host.openId) host.open(session)
        },
        onRefresh = host.refresh,
        onClose = { host.recentsShown = false },
    )
}

/** Why a chat is on the page, in a word or two. */
private val RecentKind.words: StringResource
    get() = when (this) {
        RecentKind.Waiting -> Res.string.port4_chatnav4_recents_waiting
        RecentKind.Running -> Res.string.port4_chatnav4_recents_running
        RecentKind.Unread -> Res.string.port4_chatnav4_recents_unread
        RecentKind.Recent -> Res.string.sessions_section_recent
    }

/** The chats that are there for one reason; [headed] unless the page's own title says it already. */
internal data class RecentGroup(val kind: RecentKind, val cards: List<RecentCard>, val headed: Boolean)

/**
 * [cards] by why they're there, in the order they came, which [chatNav4Recents] sorts that way: a swipe still goes to
 * the next one down. Chats that are all merely recent need no heading, as the page is called that.
 */
internal fun recentGroups(cards: List<RecentCard>): List<RecentGroup> {
    val byKind = cards.groupBy { it.kind }
    return byKind.map { (kind, group) -> RecentGroup(kind, group, headed = byKind.size > 1 || kind != RecentKind.Recent) }
}

/**
 * The recent chats on a page of their own over the open one, listed as Home lists chats: what needs the user first, then
 * what's running, unread, and the rest, each kind under its heading, the open one on a pane. A tap opens one; pulling the
 * list down past its top reads it again.
 */
@Composable
internal fun RecentsCards(
    cards: List<RecentCard>,
    openId: String?,
    top: Dp,
    bottom: Dp,
    onOpen: (SessionSummary) -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
) {
    val pulled = remember { mutableFloatStateOf(0f) }
    val pull = remember(onRefresh) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Only what the list couldn't take at its top counts toward a pull.
                if (source == NestedScrollSource.UserInput && available.y > 0f) pulled.floatValue += available.y
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulled.floatValue > PULL_TO_REFRESH_PX) onRefresh()
                pulled.floatValue = 0f
                return Velocity.Zero
            }
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            // The chat behind goes: its lines showing through made these hard to read.
            .background(Theme[colors][groundColor])
            // A tap beside the chats closes the page. No button for a screen reader, which would find a nameless one the
            // size of the screen here: it has Close and Back.
            .pointerInput(onClose) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(top = top)) {
            LunaPageHead(
                stringResource(Res.string.port4_chatnav4_recents_title),
                onBack = null,
                subtitle = if (cards.isEmpty()) null else stringResource(Res.string.port4_chatnav4_recents_hint),
            ) {
                IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.port4_chatnav4_recents_refresh), onClick = onRefresh)
                IconButton(Glyphs.X, contentDescription = stringResource(Res.string.port4_chatnav4_recents_close), onClick = onClose)
            }
            if (cards.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f).padding(bottom = bottom)) {
                    EmptyState(Glyphs.MessageSquare, stringResource(Res.string.port4_chatnav4_recents_none), body = "")
                }
            } else {
                val groups = remember(cards) { recentGroups(cards) }
                FadingColumn(
                    Modifier.fillMaxWidth().weight(1f).nestedScroll(pull),
                    contentPadding = PaddingValues(start = LunaListSide, end = LunaListSide, bottom = bottom + 16.dp),
                ) {
                    groups.forEach { group ->
                        if (group.headed) {
                            item(key = "kind:${group.kind}", contentType = "kind") {
                                // Only what waits on the user is in colour.
                                LunaSectionLabel(
                                    stringResource(group.kind.words),
                                    tint = if (group.kind == RecentKind.Waiting) PhaseTone.NeedsYou.color() else Theme[colors][textSecondary],
                                )
                            }
                        }
                        items(group.cards, key = { it.session.id }, contentType = { "card" }) { card ->
                            RecentRow(card, open = card.session.id == openId, onClick = { onOpen(card.session) })
                        }
                    }
                }
            }
        }
    }
}

/** One of the chats: when it was last active, its title, and how it began, after "Open now" for the one under the page. */
@Composable
private fun RecentRow(card: RecentCard, open: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val kind = stringResource(card.kind.words)
    val openNow = if (open) stringResource(Res.string.port4_chatnav4_recents_open_now) else null
    val preview = card.session.preview?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() }
    LedgerRow(
        time = ledgerTime(card.session.activityAt),
        title = card.session.displayTitle,
        modifier = Modifier
            .clip(shape)
            .then(if (open) Modifier.background(Theme[colors][surface2]) else Modifier)
            .handCursor()
            .clickable(
                null, indication = rememberHoverIndication(Theme[colors][textColor], shape), onClickLabel = card.session.displayTitle,
                role = Role.Button, onClick = onClick,
            ),
        // The heading over the row says its kind; the line repeats it only with nothing else to say.
        detail = listOfNotNull(openNow, preview ?: kind.takeIf { card.kind != RecentKind.Recent }).joinToString(", "),
        fresh = card.kind == RecentKind.Unread,
        detailColor = Theme[colors][if (card.kind == RecentKind.Recent) textTertiary else textSecondary],
        gutter = LunaGutter,
        // Read out on its own, away from its heading, the row still says its kind.
        mark = when (card.kind) {
            RecentKind.Waiting -> ({ PhaseMark(1f, tone = PhaseTone.NeedsYou, contentDescription = kind) })
            RecentKind.Running -> ({ PhaseMark(0.5f, tone = PhaseTone.Working, contentDescription = kind) })
            RecentKind.Unread -> ({ LunaUnreadDot() })
            RecentKind.Recent -> null
        },
    )
}

/** How far the list is pulled down past its top before letting go reads it again, in px. */
private const val PULL_TO_REFRESH_PX = 180f
