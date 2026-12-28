package dev.hermeskotlin.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Layers
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.sessions.RowStatus
import dev.hermeskotlin.ui.sessions.RowTone
import dev.hermeskotlin.ui.sessions.chatListTitle5
import dev.hermeskotlin.ui.sessions.rowTone
import org.jetbrains.compose.resources.stringResource

/** What a chat's [World] is picked by: the first id of its lineage, so it keeps its world when it is compressed and goes on under a new id. */
internal val SessionSummary.worldSeed: String get() = lineageRootId ?: id

/** The small moon a chat's [World] wears for [status]: copper while it waits for the user, half lit while Hermes works in it. */
internal fun worldMark(status: RowStatus?): WorldMark? = when (rowTone(status, draft = false)) {
    RowTone.Approval, RowTone.Question -> WorldMark(1f, PhaseTone.NeedsYou)
    RowTone.Running, RowTone.Background -> WorldMark(0.5f, PhaseTone.Working)
    else -> null
}

/** Which chats Home's card names, of those [waiting] for the user and those Hermes is [working] in: at most four, one of each at least. */
internal fun <T> lunaNowShown(waiting: List<T>, working: List<T>): Pair<List<T>, List<T>> {
    val first = waiting.take(if (working.isEmpty()) NOW_ROWS else NOW_ROWS - 1)
    return first to working.take(NOW_ROWS - first.size)
}

private const val NOW_ROWS = 4

/**
 * What goes on right now, over the foot of Home's Moon: the chats that wait for the user, the first with the page's one
 * lit key, those Hermes works in, and a way through everything new ([catchUp] chats). Those it has no room for are one
 * tap away ([onMore]). Nothing of it when nothing does.
 */
@Composable
internal fun LunaNowCard(
    waiting: List<SessionSummary>,
    working: List<SessionSummary>,
    statuses: Map<String, RowStatus>,
    onOpen: (SessionSummary) -> Unit,
    onActions: (SessionSummary) -> Unit,
    modifier: Modifier = Modifier,
    catchUp: Int = 0,
    onCatchUp: () -> Unit = {},
    onMore: (waiting: Boolean) -> Unit = {},
) {
    val (waits, works) = lunaNowShown(waiting, working)
    val rows = buildList<@Composable () -> Unit> {
        waits.forEachIndexed { i, chat -> add { NowChat(chat, statuses[chat.id], first = i == 0, onOpen, onActions) } }
        if (waiting.size > waits.size) add { NowMore(stringResource(Res.string.moon_home_more_waiting, waiting.size - waits.size)) { onMore(true) } }
        works.forEach { chat -> add { NowChat(chat, statuses[chat.id], first = false, onOpen, onActions) } }
        if (working.size > works.size) add { NowMore(stringResource(Res.string.moon_home_more_working, working.size - works.size)) { onMore(false) } }
        if (catchUp > 0) add {
            NowMore(if (catchUp == 1) stringResource(Res.string.moon_home_catch_up_one) else stringResource(Res.string.moon_home_catch_up, catchUp), onClick = onCatchUp)
        }
    }
    if (rows.isEmpty()) return
    val line = Theme[colors][stroke]
    // Wider than the rows under it, as a pane laid over the page is.
    Surface(modifier.reach(4.dp, 4.dp).fillMaxWidth(), overMoon = true) {
        Column(Modifier.padding(vertical = 5.dp)) {
            rows.forEachIndexed { i, row ->
                if (i > 0) Box(Modifier.padding(start = 70.dp, end = 14.dp).fillMaxWidth().height(1.dp).background(line))
                row()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NowChat(chat: SessionSummary, status: RowStatus?, first: Boolean, onOpen: (SessionSummary) -> Unit, onActions: (SessionSummary) -> Unit) {
    val waits = status?.waiting != null
    val (line, _) = lunaRowLine(chat, status, draft = false, snippet = false)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .handCursor()
            .combinedClickable(
                onClick = { onOpen(chat) },
                onLongClick = { onActions(chat) },
                onLongClickLabel = stringResource(Res.string.sessions_session_actions),
                interactionSource = null,
                indication = rememberHoverIndication(Theme[colors][text]),
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(chat.worldSeed, size = 42.dp, mark = worldMark(status))
        Column(Modifier.weight(1f)) {
            Text(
                chatListTitle5(chat), style = Theme[typography][body].copy(fontWeight = FontWeight.SemiBold), color = Theme[colors][text],
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (line != null) Text(
                line, style = Theme[typography][bodySmall], color = if (waits) PhaseTone.NeedsYou.color() else Theme[colors][textSecondary],
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        // The row opens the chat too; the key says what for.
        if (waits) Button(
            stringResource(Res.string.moon_home_review), onClick = { onOpen(chat) }, size = ButtonSize.Small,
            variant = if (first) ButtonVariant.Primary else ButtonVariant.Secondary,
        )
    }
}

/** The card's last line of a kind: the rest of them, or a walk through everything new. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NowMore(words: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .handCursor()
            .combinedClickable(onClick = onClick, interactionSource = null, indication = rememberHoverIndication(Theme[colors][text]))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(42.dp), contentAlignment = Alignment.Center) { TintedIcon(Glyphs.Layers, Theme[colors][accentText], size = TintedIconSize.Medium) }
        Text(words, style = Theme[typography][body].copy(fontWeight = FontWeight.Medium), color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
        UnstyledIcon(Glyphs.ChevronRight, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(16.dp))
    }
}

/**
 * The pinned chats as worlds in a row, five to a phone's width and the rest a sideways scroll away: a lit dot on one with
 * a reply not yet read, a small moon on one that is busy or waits. Hold one for its actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LunaPinnedWorlds(
    chats: List<SessionSummary>,
    statuses: Map<String, RowStatus>,
    selectedId: String?,
    onOpen: (SessionSummary) -> Unit,
    onActions: (SessionSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val row = stringResource(Res.string.luna_shell_section_pinned)
    BoxWithConstraints(modifier.reach(LunaListSide, LunaListSide).fillMaxWidth().semantics { contentDescription = row }) {
        // All of them side by side where they fit; else the last one in view is half there, which says that there are more.
        val whole = (maxWidth - PINS_SIDE * 2 - PIN * chats.size) / (chats.size - 1).coerceAtLeast(1)
        val across = ((maxWidth - PINS_SIDE) / PIN - 0.5f).toInt().coerceAtLeast(1)
        val gap = if (whole >= 0.dp) whole.coerceAtMost(18.dp) else ((maxWidth - PINS_SIDE - PIN * (across + 0.5f)) / across).coerceIn(0.dp, 18.dp)
        Row(Modifier.sidewaysScroll().padding(horizontal = PINS_SIDE), horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (chat in chats) {
                val status = statuses[chat.id]
                val unread = status?.newReply == true
                val unreadWords = stringResource(Res.string.luna_shell_unread_dot)
                val open = chat.id == selectedId
                val shape = RoundedCornerShape(20.dp)
                val interaction = remember(chat.id) { MutableInteractionSource() }
                Column(
                    Modifier
                        .width(PIN)
                        .clip(shape)
                        .then(if (open) Modifier.background(Theme[colors][surface2]) else Modifier)
                        .handCursor()
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = rememberHoverIndication(Theme[colors][text], shape),
                            onClick = { onOpen(chat) },
                            onLongClick = { onActions(chat) },
                            onLongClickLabel = stringResource(Res.string.sessions_session_actions),
                        )
                        .semantics(mergeDescendants = true) {
                            selected = open
                            if (unread) stateDescription = unreadWords
                        }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box {
                        World(chat.worldSeed, size = 58.dp, mark = worldMark(status))
                        if (unread) Box(Modifier.align(Alignment.TopEnd).offset(x = 1.dp, y = 1.dp).size(11.dp).background(Theme[colors][accent], CircleShape))
                    }
                    Text(
                        chatListTitle5(chat),
                        style = Theme[typography][caption].copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Medium),
                        color = Theme[colors][if (unread) text else textSecondary],
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

private val PIN = 74.dp
private val PINS_SIDE = 14.dp
