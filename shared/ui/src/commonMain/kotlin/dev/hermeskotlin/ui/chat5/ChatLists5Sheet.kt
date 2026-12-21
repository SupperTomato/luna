package dev.hermeskotlin.ui.chat5

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.composables.icons.lucide.Code
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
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
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Which list a sheet shows: the links, or the code blocks. */
internal enum class Chat5ListKind { Links, Code }

/** The chat-wide list asked for from the chat's menu; shown by [Chat5ListsHost] in the open chat. */
internal object Chat5Lists {
    val open = MutableStateFlow<Chat5ListKind?>(null)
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
        RowMenuItem(stringResource(Res.string.chat5_links_count, links.size), Lucide.Link) { open = Chat5ListKind.Links }.takeIf { links.isNotEmpty() },
        RowMenuItem(stringResource(Res.string.chat5_code_count, blocks.size), Lucide.Code) { open = Chat5ListKind.Code }.takeIf { blocks.isNotEmpty() },
    )
}

/** The chat menu's rows for the whole chat's links and code blocks, when it has any. */
@Composable
internal fun Chat5ChatListActions(messages: List<ChatMessage>, dismiss: () -> Unit) {
    val links = remember(messages) { runCatching { chatLinks5(messages).size }.getOrDefault(0) }
    val blocks = remember(messages) { runCatching { chatCodeBlocks5(messages).size }.getOrDefault(0) }
    if (links > 0) SheetAction(stringResource(Res.string.chat5_links_count, links), Lucide.Link, {
        dismiss()
        Chat5Lists.open.value = Chat5ListKind.Links
    })
    if (blocks > 0) SheetAction(stringResource(Res.string.chat5_code_count, blocks), Lucide.Code, {
        dismiss()
        Chat5Lists.open.value = Chat5ListKind.Code
    })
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
    BottomSheet(visible = visible, onDismiss = { visible = false; onClose() }) {
        Chat5ListContent(kind, links, blocks)
    }
}

/** The sheet's body, from plain lists (snapshots draw it alone). */
@Composable
internal fun Chat5ListContent(kind: Chat5ListKind, links: List<String>, blocks: List<CodeBlock5>) {
    val uri = LocalUriHandler.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    fun copy(text: String) = scope.launch { runCatching { clipboard.setClipEntry(plainTextClipEntry(text)) } }
    val title = when (kind) {
        Chat5ListKind.Links -> stringResource(Res.string.chat5_links_count, links.size)
        Chat5ListKind.Code -> stringResource(Res.string.chat5_code_count, blocks.size)
    }
    SheetHeader(title)
    val openLabel = stringResource(Res.string.chat5_list_open)
    val copyLabel = stringResource(Res.string.chat5_list_copy)
    val plain = stringResource(Res.string.chat5_list_code_plain)
    Column(
        Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (kind) {
            Chat5ListKind.Links -> links.forEachIndexed { index, link ->
                if (index > 0) Chat5RowLine()
                Chat5ListRow(link, null, mono = false) {
                    Button(openLabel, onClick = { runCatching { uri.openUri(link) } }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Lucide.ExternalLink)
                    Button(copyLabel, onClick = { copy(link) }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Lucide.Copy)
                }
            }
            Chat5ListKind.Code -> blocks.forEachIndexed { index, block ->
                if (index > 0) Chat5RowLine()
                val lines = block.code.lines()
                val preview = lines.take(4).joinToString("\n") + if (lines.size > 4) "\n…" else ""
                Chat5ListRow(preview, "${index + 1} · ${block.language ?: plain}", mono = true) {
                    Button(copyLabel, onClick = { copy(block.code) }, variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Lucide.Copy)
                }
            }
        }
    }
}

/** The thin line between two rows. */
@Composable
private fun Chat5RowLine() {
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().height(1.dp).background(Theme[colors][stroke]),
    )
}

@Composable
private fun Chat5ListRow(shown: String, note: String?, mono: Boolean, buttons: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = listOfNotNull(note, shown).joinToString(": ") },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            note?.let { Text(it, style = Theme[typography][caption], color = Theme[colors][textTertiary]) }
            Text(
                shown,
                style = if (mono) Theme[typography][code] else Theme[typography][bodySmall],
                color = Theme[colors][text],
                maxLines = if (mono) 5 else 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { buttons() }
    }
}
