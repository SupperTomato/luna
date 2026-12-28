package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.TranscriptRows
import dev.hermeskotlin.core.chat.extractGenUiBoards
import dev.hermeskotlin.core.chat.extractReplyMedia
import dev.hermeskotlin.core.memorybots.DocDiff
import dev.hermeskotlin.core.memorybots.DocDiffLine
import dev.hermeskotlin.core.replycards.MemoryRecall
import dev.hermeskotlin.core.voice.isLiveCallRecord
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.dangerSoft
import dev.hermeskotlin.designsystem.icons.GitCompare
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SearchX
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.success
import dev.hermeskotlin.designsystem.successSoft
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.arrowFocus
import dev.hermeskotlin.ui.desktop4.localComputer4Shown
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import org.jetbrains.compose.resources.stringResource

/** Compare messages already in this transcript, never a new turn on another model. */
internal val LocalCompareMessage = staticCompositionLocalOf<((String) -> Unit)?> { null }

@Composable
internal fun compareMessageItem(message: ChatMessage): RowMenuItem? {
    val open = LocalCompareMessage.current ?: return null
    if (!message.canCompareText()) return null
    return RowMenuItem(stringResource(Res.string.chat85_compare_title), Glyphs.GitCompare) { open(message.key) }
}

private fun ChatMessage.canCompareText(): Boolean = when (this) {
    is ChatMessage.User -> !hidden && !pending && !queued && check == null && text.isNotBlank() && !isLiveCallRecord(text)
    is ChatMessage.Assistant -> !streaming && !silentBackground && text.isNotBlank() && !TranscriptRows.isSilence(text)
    else -> false
}

/** Only public message text. Never use the wire prompt, reasoning, tool output or an attachment as a fallback. */
internal fun ChatMessage.comparisonText(): String? {
    if (!canCompareText()) return null
    return when (this) {
        is ChatMessage.User -> {
            val words = MemoryRecall.lift(text)?.text ?: text
            localComputer4Shown(words) ?: words
        }
        is ChatMessage.Assistant -> {
            val words = extractGenUiBoards(phoneTilesText(text, true)).first
            extractReplyMedia(words, tools.mapNotNull { it.generatedImage }).first
        }
        else -> null
    }?.takeIf { it.isNotBlank() }
}

/** Save only keys across rotation. Changing the gateway, profile, chat or stored session drops both picks. */
@Composable
internal fun rememberMessageComparison(chatKey: Any?, sessionId: String?, listed: List<ChatMessage>): ((String) -> Unit)? {
    if (sessionId.isNullOrBlank()) return null
    return key(chatKey, sessionId) {
        // The picks outlast the sheet by the moment it takes to slide away.
        var open by rememberSaveable { mutableStateOf(false) }
        var first by rememberSaveable { mutableStateOf<String?>(null) }
        var second by rememberSaveable { mutableStateOf<String?>(null) }
        first?.let { anchor ->
            ComparisonSheet(open, listed, anchor, second, onPick = { second = it }, onClose = { open = false })
        }
        remember {
            { id: String ->
                first = id
                second = null
                open = true
            }
        }
    }
}

private data class ComparisonRow(val key: String, val user: Boolean, val words: String)

@Composable
private fun ComparisonSheet(
    visible: Boolean, listed: List<ChatMessage>, anchor: String, second: String?,
    onPick: (String?) -> Unit, onClose: () -> Unit,
) {
    val desktop = LocalDesktopLayout.current
    val back = { onPick(null) }
    LunaChatSheet(visible = visible, onDismiss = onClose, onEscape = back.takeIf { second != null }) {
        if (!desktop) PlatformBackHandler(enabled = second != null, onBack = back)
        // Media-only rows have no words to pick. Don't reparse every earlier reply on a streamed delta.
        val settled = remember(listed) { listed.filter { it.canCompareText() } }
        val messages = remember(settled) {
            settled.mapNotNull { row -> row.comparisonText()?.let { ComparisonRow(row.key, row is ChatMessage.User, it) } }
        }
        val firstIndex = messages.indexOfFirst { it.key == anchor }
        val secondIndex = messages.indexOfFirst { it.key == second }
        TallSheet {
            when {
                firstIndex < 0 || (second != null && secondIndex < 0) ->
                    LunaSheetEmpty(Glyphs.SearchX, stringResource(Res.string.chat85_compare_gone))
                // Earlier to later, even when the menu opened on the later message.
                secondIndex >= 0 -> DifferencePage(messages, minOf(firstIndex, secondIndex), maxOf(firstIndex, secondIndex))
                else -> MessagesPage(messages, firstIndex, onPick)
            }
            SheetKeys {
                if (second != null) Button(stringResource(Res.string.common_back), onClick = back, variant = ButtonVariant.Secondary)
                else Button(stringResource(Res.string.chat_close), onClick = onClose, variant = ButtonVariant.Secondary)
            }
        }
    }
}

/** The message to compare in the serif, then the others one can hold it against, the latest first. */
@Composable
private fun ColumnScope.MessagesPage(messages: List<ComparisonRow>, chosen: Int, onPick: (String) -> Unit) {
    val list = rememberLazyListState()
    ScrollbarBox(list, Modifier.fillMaxWidth().weight(1f, fill = false)) {
        LazyColumn(Modifier.fillMaxWidth().arrowFocus(), state = list) {
            item {
                Column {
                    LunaSheetTitle(stringResource(Res.string.chat85_compare_title))
                    MessageExcerpt(messages[chosen], chosen, Theme[typography][section], Modifier.padding(horizontal = LunaSheetEdge))
                    SheetNote(
                        stringResource(if (messages.size == 1) Res.string.chat85_compare_empty else Res.string.chat85_compare_pick),
                        Modifier.padding(top = 20.dp, bottom = 6.dp),
                    )
                }
            }
            items(messages.size, key = { messages[messages.lastIndex - it].key }) { row ->
                val index = messages.lastIndex - row
                if (index == chosen) return@items
                val message = messages[index]
                MessageExcerpt(message, index, Theme[typography][body], Modifier.sheetLine { onPick(message.key) })
            }
        }
    }
}

/** The start of a message in [style], and quiet under it whose it is and where it stands in the chat. */
@Composable
private fun MessageExcerpt(message: ComparisonRow, index: Int, style: TextStyle, modifier: Modifier) {
    Column(modifier) {
        Text(message.words.take(400), style = style, color = Theme[colors][textColor], maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(message.place(index), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ComparisonRow.place(index: Int) = stringResource(
    if (user) Res.string.moon_sheets_compare_you else Res.string.moon_sheets_compare_reply, index + 1,
)

/** What became of the earlier of two messages in the later one: what went, what came, and quieter what stayed. */
@Composable
private fun ColumnScope.DifferencePage(messages: List<ComparisonRow>, earlier: Int, later: Int) {
    val before = messages[earlier].words
    val after = messages[later].words
    // DocDiff bounds its line-pair table. Also bound the number of rows and the total material to lay out.
    val diff = remember(before, after) { if (before.length > LONGEST || after.length > LONGEST) null else DocDiff.of(before, after) }
    val list = rememberLazyListState()
    ScrollbarBox(list, Modifier.fillMaxWidth().weight(1f, fill = false)) {
        LazyColumn(Modifier.fillMaxWidth(), state = list) {
            item {
                Column(Modifier.padding(bottom = 14.dp)) {
                    LunaSheetTitle(stringResource(Res.string.chat85_compare_title))
                    Side("−", Theme[colors][danger], messages[earlier].place(earlier))
                    Side("+", Theme[colors][success], messages[later].place(later))
                    if (diff == null) SheetNote(stringResource(Res.string.chat85_compare_large), Modifier.padding(top = 14.dp))
                    else if (diff.unchanged) SheetNote(stringResource(Res.string.chat85_compare_same), Modifier.padding(top = 14.dp))
                }
            }
            if (diff != null) items(diff.lines.size) { DifferenceLine(diff.lines, it) }
        }
    }
}

/** Which message the lines with a [sign] before them are from. */
@Composable
private fun Side(sign: String, ink: Color, words: String) {
    Row(
        Modifier.padding(horizontal = LunaSheetEdge, vertical = 2.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(sign, style = Theme[typography][body], color = ink, modifier = Modifier.alignByBaseline())
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.alignByBaseline())
    }
}

/** One line of the two texts. Changed lines that follow each other make one soft block, round at its ends. */
@Composable
private fun DifferenceLine(lines: List<DocDiffLine>, index: Int) {
    val line = lines[index]
    val same = line.kind == DocDiffLine.Kind.Same
    val (sign, fill) = when (line.kind) {
        DocDiffLine.Kind.Removed -> "− " to Theme[colors][dangerSoft]
        DocDiffLine.Kind.Added -> "+ " to Theme[colors][successSoft]
        DocDiffLine.Kind.Same -> "  " to Color.Transparent
    }
    val round = Theme[radii][radiusXSmall]
    val top = if (lines.getOrNull(index - 1)?.kind == line.kind) 0.dp else round
    val bottom = if (lines.getOrNull(index + 1)?.kind == line.kind) 0.dp else round
    Text(
        sign + line.text,
        style = Theme[typography][body],
        color = Theme[colors][if (same) textSecondary else textColor],
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LunaSheetCardEdge)
            .background(fill, RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom))
            .padding(horizontal = LunaSheetRowEdge, vertical = 4.dp),
    )
}

/** The longest text that is compared line by line. */
private const val LONGEST = 65_536
