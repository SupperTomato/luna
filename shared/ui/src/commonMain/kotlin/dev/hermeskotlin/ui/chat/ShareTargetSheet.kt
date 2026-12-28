package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.shortAge
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Where something shared from another app goes: into a chat that is already open, or into a new one. Nothing is
 * sent from here. The share lands in the chosen chat's composer, unsent, as it did in a new chat before, so it can
 * be looked over with the rest of the message first. [loading] covers the chat list still arriving.
 */
@Composable
fun ShareTargetSheet(
    visible: Boolean,
    chats: List<SessionSummary>,
    loading: Boolean,
    onPick: (SessionSummary) -> Unit,
    onNewChat: () -> Unit,
    onDismiss: () -> Unit,
    unreadIds: Set<String> = emptySet(),
    /** One-tap actions on the share, above the chats (entry3/Entry3Chips.kt). */
    quickActions: @Composable () -> Unit = {},
) {
    // Partition before capping so older pinned chats stay visible ahead of recent ones.
    val (pinned, recent) = remember(chats) {
        val (allPinned, allRecent) = chats.partition { it.pinned }
        val shownPinned = allPinned.take(MAX_CHATS)
        shownPinned to allRecent.take((MAX_CHATS - shownPinned.size).coerceAtLeast(0))
    }

    LunaChatSheet(visible, onDismiss, onEscape = onDismiss) {
        TallSheet {
            SheetHead(stringResource(Res.string.chat_share_title))
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .then(if (LocalDesktopLayout.current) Modifier.heightIn(max = 440.dp) else Modifier)
                    .verticalScrollWithBar()
                    .padding(bottom = 4.dp),
            ) {
                quickActions()
                // Said over the chats, not under the title: the quick actions do send.
                SheetNote(stringResource(Res.string.composer3_forward_subtitle), Modifier.padding(bottom = 4.dp))
                ShareChats(Res.string.sessions_section_pinned, pinned, unreadIds, onPick)
                ShareChats(Res.string.sessions_section_recent, recent, unreadIds, onPick)
                if (loading && chats.isEmpty()) LunaSheetSkeleton(rows = 4)
            }
            // Not part of what scrolls, so starting a fresh chat stays one tap away.
            SheetKeys { Button(stringResource(Res.string.chat_new_chat), onClick = onNewChat, size = ButtonSize.Large) }
        }
    }
}

/** The [chats] of one kind as lines of the ledger, as the list they are from shows them; nothing where there are none. */
@Composable
private fun ShareChats(name: StringResource, chats: List<SessionSummary>, unreadIds: Set<String>, onPick: (SessionSummary) -> Unit) {
    if (chats.isEmpty()) return
    LunaSheetLabel(stringResource(name))
    for (chat in chats) {
        val unread = chat.id in unreadIds
        LedgerRow(
            time = shortAge(chat.activityAt),
            title = chat.displayTitle,
            modifier = Modifier.sheetLight { onPick(chat) },
            detail = chat.beginning(),
            fresh = unread,
            gutter = LunaSheetRowEdge,
            mark = if (unread) ({ PhaseMark(1f, size = 11.dp, contentDescription = stringResource(Res.string.sessions_status_new_reply)) }) else null,
        )
    }
}

/** How a chat with a title of its own began, on one line; nothing where that would only say the title again. */
private fun SessionSummary.beginning(): String? {
    if (title.isNullOrBlank()) return null
    return (preview?.takeIf { it.isNotBlank() } ?: snippet)
        ?.trim()
        ?.lineSequence()
        ?.firstOrNull()
        ?.trim()
        ?.takeIf { it.isNotBlank() && !it.equals(displayTitle.trim(), ignoreCase = true) }
}

/** The chats on offer: the ones in use, not the whole history. */
private const val MAX_CHATS = 12
