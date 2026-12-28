package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chatextras4.ForMeTask
import dev.hermeskotlin.core.chatextras4.forMeChatKey
import dev.hermeskotlin.core.chatextras4.forMeSessionId
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.Share2
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.home.LunaGutter
import dev.hermeskotlin.ui.home.LunaSectionLabel
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The chat menu's chatextras4 sheets: For me and Share replay. Remembered by the app beside the chat menu. */
@Stable
class ChatExtras4Panels {
    var forMeOpen by mutableStateOf(false)
    var replayOpen by mutableStateOf(false)
}

@Composable
fun rememberChatExtras4Panels(): ChatExtras4Panels = remember { ChatExtras4Panels() }

/** The chat menu's rows: For me (with its open count) and Share replay. */
@Composable
fun ChatExtras4MenuActions(panels: ChatExtras4Panels, dismiss: () -> Unit) {
    SheetAction(stringResource(Res.string.cx4_forme_title), Glyphs.ListChecks, {
        dismiss()
        panels.forMeOpen = true
    })
    SheetAction(stringResource(Res.string.cx4_replay_menu), Glyphs.Share2, {
        dismiss()
        panels.replayOpen = true
    })
}

/** The sheets the chat menu's rows open, for the chat [sessionId] in [profile] on [gateway]. */
@Composable
fun ChatExtras4Overlays(panels: ChatExtras4Panels, gateway: GatewayUrl, profile: String?, sessionId: String?, state: ChatState, title: String) {
    val store = remember { forMeStore() }
    ForMeSheet(panels.forMeOpen, store, sessionId?.let { forMeChatKey(gateway.value, profile, it) }, onDismiss = { panels.forMeOpen = false })
    ReplaySheet(panels.replayOpen, state, title, sessionId, onDismiss = { panels.replayOpen = false })
}

/**
 * The chat list's For me section, above Pinned: the open tasks of the chats [sessions] lists, each with its chat's
 * title (a tap opens the chat). Nothing shows while none is open. One item, so it costs the list nothing when empty.
 */
fun forMeListItems(list: LazyListScope, sessions: List<SessionSummary>, onOpen: (SessionSummary) -> Unit) {
    list.item(key = "chatextras4-forme", contentType = "chatextras4-forme") { ForMeListSection(sessions, onOpen) }
}

@Composable
private fun ForMeListSection(sessions: List<SessionSummary>, onOpen: (SessionSummary) -> Unit) {
    val store = remember { forMeStore() } ?: return
    LaunchedEffect(store) { store.load() }
    val all by store.tasks.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val byId = remember(sessions) { sessions.associateBy { it.id } }
    val open = remember(all, byId) {
        all.flatMap { (key, tasks) ->
            val chat = byId[forMeSessionId(key)] ?: return@flatMap emptyList()
            tasks.filter { it.open }.map { Triple(key, chat, it) }
        }.sortedByDescending { it.third.at }
    }
    if (open.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val shown = if (expanded) open else open.take(FOLDED_ROWS)
    val folds = open.size > FOLDED_ROWS
    // As the chats under them: a small list beside an open chat, a phone's whole page.
    val compact = LocalDesktopLayout.current
    val words = Theme[typography][body].copy(fontSize = if (compact) 14.5.sp else 16.5.sp, lineHeight = if (compact) 20.sp else 23.sp, fontWeight = FontWeight.Medium)
    val byHermes = stringResource(Res.string.cx4_forme_by_agent)
    val opens = stringResource(Res.string.chat_open)
    // How many there are is news only while some are folded away.
    val count: @Composable RowScope.() -> Unit = {
        Text("${open.size}", style = Theme[typography][caption], color = Theme[colors][textMuted], modifier = Modifier.padding(horizontal = LunaGutter))
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        LunaSectionLabel(
            stringResource(Res.string.cx4_forme_title),
            collapsed = (!expanded).takeIf { folds },
            onToggle = { expanded = !expanded }.takeIf { folds },
            toggleLabel = stringResource(if (expanded) Res.string.cx4_forme_show_less else Res.string.cx4_forme_show_all),
            tools = count.takeIf { folds },
        )
        shown.forEach { (list, chat, task) ->
            key(list, task.id) {
                ForMeTaskRow(
                    task,
                    edge = LunaGutter,
                    words = LunaGutter + ledgerTimeWidth(compact),
                    onToggle = { scope.launch { store.toggle(list, task.id) } },
                    onPress = { onOpen(chat) },
                    pressDoes = opens,
                    quiet = listOfNotNull(byHermes.takeIf { task.by == ForMeTask.BY_AGENT }, chat.title?.takeIf { it.isNotBlank() }).joinToString(", ").ifEmpty { null },
                    style = words,
                    lines = 2,
                )
            }
        }
    }
}

/** Rows shown before Show all. */
private const val FOLDED_ROWS = 3
