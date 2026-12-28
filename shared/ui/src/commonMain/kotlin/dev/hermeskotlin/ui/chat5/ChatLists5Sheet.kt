package dev.hermeskotlin.ui.chat5

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.CodeBlock5
import dev.hermeskotlin.core.chat.chatCodeBlocks5
import dev.hermeskotlin.core.chat.chatLinks5
import dev.hermeskotlin.core.chat.codeBlocksIn5
import dev.hermeskotlin.core.chat.linksIn5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Code
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.ui.chat.ChatHeadMenu
import dev.hermeskotlin.ui.chat.ChatHeadRows
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.chat.keyOverhang
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Which list a sheet shows: the links, or the code blocks. */
internal enum class Chat5ListKind { Links, Code }

/** What the open chat and its menu, which the app draws, tell each other. */
internal object Chat5Lists {
    /** The chat-wide list the menu asked for; shown by [Chat5ListsHost] in the open chat. */
    val open = MutableStateFlow<Chat5ListKind?>(null)

    /** What the open chat's head keeps in that menu. */
    val head = MutableStateFlow<ChatHeadMenu?>(null)
}

/**
 * "Links (N)" and "Code blocks (N)" in a settled reply's More menu, when it has any: a sheet listing each, to open or
 * copy. Composed only once opened, as every reply's menu offers them.
 */
@Composable
internal fun chat5ReplyListItems(message: ChatMessage.Assistant, text: String): List<RowMenuItem> {
    if (message.streaming || text.isBlank()) return emptyList()
    val links = remember(text) { runCatching { linksIn5(text) }.getOrDefault(emptyList()) }
    val blocks = remember(text) { runCatching { codeBlocksIn5(text) }.getOrDefault(emptyList()) }
    var open by remember { mutableStateOf<Chat5ListKind?>(null) }
    open?.let { kind -> Chat5ListSheet(kind, links, blocks) { open = null } }
    return listOfNotNull(
        RowMenuItem(stringResource(Res.string.chat5_links_count, links.size), Glyphs.Link) { open = Chat5ListKind.Links }.takeIf { links.isNotEmpty() },
        RowMenuItem(stringResource(Res.string.chat5_code_count, blocks.size), Glyphs.Code) { open = Chat5ListKind.Code }.takeIf { blocks.isNotEmpty() },
    )
}

/**
 * The open chat's own part of its menu: what its head has no keys for (how Hermes asks first, the reply threads, a second
 * pane), and the whole chat's links and code blocks, when it has any.
 */
@Composable
internal fun Chat5ChatListActions(messages: List<ChatMessage>, dismiss: () -> Unit) {
    val links = remember(messages) { runCatching { chatLinks5(messages).size }.getOrDefault(0) }
    val blocks = remember(messages) { runCatching { chatCodeBlocks5(messages).size }.getOrDefault(0) }
    val head by Chat5Lists.head.collectAsState()
    val lists: @Composable () -> Unit = {
        if (links > 0) SheetAction(stringResource(Res.string.chat5_links_count, links), Glyphs.Link, {
            dismiss()
            Chat5Lists.open.value = Chat5ListKind.Links
        })
        if (blocks > 0) SheetAction(stringResource(Res.string.chat5_code_count, blocks), Glyphs.Code, {
            dismiss()
            Chat5Lists.open.value = Chat5ListKind.Code
        })
    }
    ChatHeadRows(head, dismiss, if (links > 0 || blocks > 0) lists else null)
}

/** Shows the chat-wide list the chat menu asked for, from the open chat's [messages]. */
@Composable
internal fun Chat5ListsHost(messages: List<ChatMessage>) {
    val kind by Chat5Lists.open.collectAsState()
    val open = kind ?: return
    val links = remember(messages) { runCatching { chatLinks5(messages) }.getOrDefault(emptyList()) }
    val blocks = remember(messages) { runCatching { chatCodeBlocks5(messages) }.getOrDefault(emptyList()) }
    Chat5ListSheet(open, links, blocks) { Chat5Lists.open.value = null }
}

@Composable
internal fun Chat5ListSheet(kind: Chat5ListKind, links: List<String>, blocks: List<CodeBlock5>, onClose: () -> Unit) {
    var visible by remember { mutableStateOf(true) }
    LunaChatSheet(visible = visible, onDismiss = { visible = false; onClose() }) {
        Chat5ListContent(kind, links, blocks)
    }
}

/** The sheet's body, from plain lists (snapshots draw it alone). */
@Composable
internal fun Chat5ListContent(kind: Chat5ListKind, links: List<String>, blocks: List<CodeBlock5>) {
    val uri = LocalUriHandler.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    fun copy(text: String) {
        scope.launch { runCatching { clipboard.setClipEntry(plainTextClipEntry(text)) } }
    }
    LunaSheetTitle(
        when (kind) {
            Chat5ListKind.Links -> stringResource(Res.string.chat5_links_count, links.size)
            Chat5ListKind.Code -> stringResource(Res.string.chat5_code_count, blocks.size)
        },
    )
    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScrollWithBar().padding(bottom = 12.dp)) {
        when (kind) {
            Chat5ListKind.Links -> LunaSheetCard {
                for (link in links) LinkRow(link, onOpen = { runCatching { uri.openUri(link) } }, onCopy = { copy(link) })
            }
            Chat5ListKind.Code -> blocks.forEachIndexed { index, block -> CodeBlockRow(index + 1, block, onCopy = { copy(block.code) }) }
        }
    }
}

/** A link: the site it leads to over the rest of its address. A tap opens it; the key at its end copies it. */
@Composable
private fun LinkRow(link: String, onOpen: () -> Unit, onCopy: () -> Unit) {
    val (site, rest) = remember(link) { linkParts(link) }
    LunaSheetRow(
        site,
        Modifier.semantics { contentDescription = link },
        subtitle = rest,
        onClick = onOpen,
        titleMaxLines = 2,
        subtitleMaxLines = 3,
    ) { CopyKey(onCopy) }
}

/**
 * A code block: its place among the others and its language, then the first of its lines in a well. The key at its end
 * copies all of it. Read out as one item.
 */
@Composable
private fun CodeBlockRow(number: Int, block: CodeBlock5, onCopy: () -> Unit) {
    val language = block.language ?: stringResource(Res.string.chat5_list_code_plain)
    val shown = remember(block) {
        val lines = block.code.lines()
        lines.take(CODE_LINES).joinToString("\n") + if (lines.size > CODE_LINES) "\n…" else ""
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).semantics(mergeDescendants = true) { contentDescription = "$number, $language: $shown" }) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$number", style = Theme[typography][caption], color = Theme[colors][textTertiary])
            Text(language, style = Theme[typography][label], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
            CopyKey(onCopy)
        }
        Text(
            shown,
            style = Theme[typography][code],
            color = Theme[colors][text],
            maxLines = CODE_LINES + 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(horizontal = LunaSheetCardEdge)
                .fillMaxWidth()
                .background(Theme[colors][well], RoundedCornerShape(Theme[radii][radiusMedium]))
                .padding(12.dp),
        )
    }
}

/** Copies its row. The glyph, not the space around it, ends where the rows' words do. */
@Composable
private fun CopyKey(onClick: () -> Unit) =
    IconButton(Glyphs.Copy, stringResource(Res.string.chat5_list_copy), onClick, Modifier.offset(x = keyOverhang()))

/** [link] as a site and the rest of its address, which is null for a site's own front page. */
internal fun linkParts(link: String): Pair<String, String?> {
    val address = link.substringAfter("://").removePrefix("www.")
    val end = address.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) address.length else it }
    // A sender's name before the site ("user@site") is part of what it leads to, so it stays in sight.
    return address.take(end) to address.drop(end).removePrefix("/").trimEnd('/').takeIf { it.isNotEmpty() }
}

/** How many lines of a block are shown: enough to know it by. */
private const val CODE_LINES = 4
