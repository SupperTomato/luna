package dev.hermeskotlin.ui.files

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog as WindowDialog
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Minus
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.FolderPageFrame
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.READING_WIDTH
import dev.hermeskotlin.ui.chat.kindIcon
import dev.hermeskotlin.ui.chat.kindTint
import dev.hermeskotlin.ui.chat.tabular
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A table being edited: a grid of cells, the first row its header. */
internal class FilesTableState(rows: List<List<String>>) {
    val rows = mutableStateListOf<MutableList<TextFieldState>>().apply {
        val width = rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
        (rows.ifEmpty { listOf(listOf("")) }).forEach { r -> add((r + List(width - r.size) { "" }).map { TextFieldState(it) }.toMutableList()) }
    }
    val columns: Int get() = rows.firstOrNull()?.size ?: 0

    fun addRow() {
        rows.add(MutableList(columns.coerceAtLeast(1)) { TextFieldState() })
    }

    fun addColumn() {
        val copy = rows.map { (it + TextFieldState()).toMutableList() }
        rows.clear()
        rows.addAll(copy)
    }

    fun removeRow() {
        if (rows.size > 1) rows.removeAt(rows.lastIndex)
    }

    fun removeColumn() {
        if (columns <= 1) return
        val copy = rows.map { it.dropLast(1).toMutableList() }
        rows.clear()
        rows.addAll(copy)
    }

    fun markdown(): String = filesTableMarkdown(rows.map { r -> r.map { it.text.toString() } })
}

/**
 * A reply's Open in canvas: straight to the editor when the reply is only text, else a chooser of its code blocks,
 * tables and the whole reply. Send back puts the result in the composer, after a draft already there.
 */
@Composable
internal fun filesCanvasItems(message: dev.hermeskotlin.core.chat.ChatMessage.Assistant, text: String): List<dev.hermeskotlin.ui.sessions.RowMenuItem> {
    val chat = LocalFilesChat.current ?: return emptyList()
    if (message.streaming || text.isBlank()) return emptyList()
    var choosing by remember { mutableStateOf<List<FilesCanvasBlock>?>(null) }
    var editing by remember { mutableStateOf<FilesCanvasBlock?>(null) }
    choosing?.let { blocks ->
        FilesCanvasChooser(blocks, onPick = { editing = it; choosing = null }, onDismiss = { choosing = null })
    }
    editing?.let { block ->
        FilesCanvasEditor(
            block,
            onSendBack = { result ->
                filesPutInComposer(chat.chat, result)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
    return listOf(
        dev.hermeskotlin.ui.sessions.RowMenuItem(stringResource(Res.string.files3_canvas_open), Glyphs.SquarePen) {
            val blocks = filesCanvasBlocks(text)
            if (blocks.size == 1) editing = blocks.single() else choosing = blocks
        },
    )
}

/** What [block] is, in a word or two. */
@Composable
private fun filesBlockKind(block: FilesCanvasBlock): String = stringResource(
    when (block) {
        is FilesCanvasBlock.Code -> Res.string.chat_kind_code
        is FilesCanvasBlock.Table -> Res.string.chat_kind_table
        is FilesCanvasBlock.Document -> Res.string.files3_canvas_document
    },
)

/** A block's language and lines, a table's rows (its headings aside) and columns; null for the whole reply. */
@Composable
private fun filesBlockFacts(block: FilesCanvasBlock): String? = when (block) {
    is FilesCanvasBlock.Code -> {
        val lines = remember(block) { block.code.lines().size }
        listOfNotNull(block.language.ifBlank { null }, pluralStringResource(Res.plurals.ops4_timing_lines, lines, lines)).joinToString(", ")
    }
    is FilesCanvasBlock.Table -> filesRows(block.rows.size - 1) + ", " + filesColumns(block.rows.firstOrNull()?.size ?: 0)
    is FilesCanvasBlock.Document -> null
}

@Composable
private fun filesRows(count: Int): String = count.coerceAtLeast(0).let { pluralStringResource(Res.plurals.chat_table_rows, it, it) }

@Composable
private fun filesColumns(count: Int): String = pluralStringResource(Res.plurals.chat_table_columns, count, count)

/** Which part of a reply to open, when it has code or tables besides its text: each known by how it begins. */
@Composable
internal fun FilesCanvasChooser(blocks: List<FilesCanvasBlock>, onPick: (FilesCanvasBlock) -> Unit, onDismiss: () -> Unit) {
    BottomSheet(visible = true, onDismiss = onDismiss) {
        val scroll = rememberScrollState()
        Column(Modifier.fadeWhereMore(scroll).verticalScroll(scroll)) {
            SheetHeader(stringResource(Res.string.files3_canvas_open), stringResource(Res.string.files3_canvas_choose))
            LunaSheetCard {
                blocks.forEach { block ->
                    val name = remember(block) { filesBlockName(block) }
                    val kind = when (block) {
                        is FilesCanvasBlock.Code -> GatewayFileKind.Code
                        is FilesCanvasBlock.Table -> GatewayFileKind.Table
                        is FilesCanvasBlock.Document -> GatewayFileKind.Text
                    }
                    LunaSheetRow(
                        name ?: filesBlockKind(block),
                        subtitle = listOfNotNull(if (name != null) filesBlockKind(block) else null, filesBlockFacts(block)).joinToString(", ").ifEmpty { null },
                        icon = kindIcon(kind),
                        tint = kindTint(kind),
                        onClick = { onPick(block) },
                    )
                }
            }
        }
    }
}

/**
 * The canvas: a reply's code, document or table, full screen, to change and send back. Send back puts the result into
 * the composer ([onSendBack]) for the user to send; nothing goes to the gateway from here.
 */
@Composable
internal fun FilesCanvasEditor(block: FilesCanvasBlock, onSendBack: (String) -> Unit, onDismiss: () -> Unit) {
    val text = remember(block) {
        TextFieldState(
            when (block) {
                is FilesCanvasBlock.Code -> block.code
                is FilesCanvasBlock.Document -> block.text
                is FilesCanvasBlock.Table -> ""
            },
        )
    }
    val table = remember(block) { (block as? FilesCanvasBlock.Table)?.let { FilesTableState(it.rows) } }
    var preview by remember { mutableStateOf(false) }
    fun result(): String = when (block) {
        is FilesCanvasBlock.Code -> filesCodeMarkdown(block.language, text.text.toString())
        is FilesCanvasBlock.Document -> text.text.toString()
        is FilesCanvasBlock.Table -> table?.markdown().orEmpty()
    }
    WindowDialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        PlatformBackHandler(enabled = true, onBack = onDismiss)
        FolderPageFrame {
            LunaPageHead(filesBlockKind(block), onBack = onDismiss, subtitle = filesBlockFacts(block), large = false)
            val page = Modifier.weight(1f).fillMaxWidth()
            when (block) {
                is FilesCanvasBlock.Code -> FilesCodeField(text, page)
                is FilesCanvasBlock.Document -> if (preview) {
                    Box(page.verticalScrollWithBar().padding(horizontal = PageGutter, vertical = 6.dp)) {
                        MarkdownText(text.text.toString(), Modifier.widthIn(max = READING_WIDTH))
                    }
                } else {
                    FilesCodeField(text, page, code = false)
                }
                is FilesCanvasBlock.Table -> if (table != null) FilesTableEditor(table, page)
            }
            Beside(
                start = {
                    if (block is FilesCanvasBlock.Document) Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(stringResource(Res.string.files3_canvas_edit), selected = !preview, onClick = { preview = false }, neutral = true)
                        Chip(stringResource(Res.string.files3_canvas_preview), selected = preview, onClick = { preview = true }, neutral = true)
                    }
                },
                end = { Button(stringResource(Res.string.files3_canvas_send), onClick = { onSendBack(result()) }) },
                modifier = Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 8.dp, bottom = 12.dp),
                onBaseline = false,
            )
        }
    }
}

/** The page's one field, set on the page itself like a file being edited. */
@Composable
private fun FilesCodeField(state: TextFieldState, modifier: Modifier, code: Boolean = true) {
    val ink = Theme[colors][textColor]
    val style = if (code) {
        // Code reads left to right in every language the app speaks.
        Theme[typography][dev.hermeskotlin.designsystem.code].copy(color = ink, textDirection = TextDirection.Ltr)
    } else {
        Theme[typography][body].copy(color = ink)
    }
    BasicTextField(
        state = state,
        textStyle = style,
        cursorBrush = SolidColor(Theme[colors][accent]),
        modifier = modifier,
        // Inside the field, so a tap on the margin lands in it too.
        decorator = { words -> Box(Modifier.fillMaxSize().padding(horizontal = PageGutter, vertical = 6.dp), propagateMinConstraints = true) { words() } },
    )
}

/** A table to change: the grid, which scrolls both ways, over how many rows and columns it has, each with one less and one more. */
@Composable
internal fun FilesTableEditor(table: FilesTableState, modifier: Modifier) {
    val across = rememberScrollState()
    Column(modifier) {
        Box(
            Modifier.weight(1f).fillMaxWidth().verticalScrollWithBar().fadeWhereMore(across, sideways = true).horizontalScroll(across)
                .padding(horizontal = PageCardSide, vertical = 6.dp),
        ) {
            Column(Modifier.clip(RoundedCornerShape(Theme[radii][radiusMedium])), verticalArrangement = Arrangement.spacedBy(CellGap)) {
                table.rows.forEachIndexed { r, row -> FilesTableRow(row, header = r == 0) }
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(start = PageGutter, end = PageCardSide), horizontalArrangement = Arrangement.SpaceBetween) {
            FilesTableSide(
                filesRows(table.rows.size - 1),
                less = stringResource(Res.string.files3_canvas_remove_row), onLess = table::removeRow, canLess = table.rows.size > 1,
                more = stringResource(Res.string.files3_canvas_add_row), onMore = table::addRow,
            )
            FilesTableSide(
                filesColumns(table.columns),
                less = stringResource(Res.string.files3_canvas_remove_column), onLess = table::removeColumn, canLess = table.columns > 1,
                more = stringResource(Res.string.files3_canvas_add_column), onMore = table::addColumn,
            )
        }
    }
}

/** How long the table is one way, in [words], and the keys that make it one shorter at its end and one longer. */
@Composable
private fun FilesTableSide(words: String, less: String, onLess: () -> Unit, canLess: Boolean, more: String, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(words, style = Theme[typography][bodySmall].tabular(), color = Theme[colors][textSecondary], maxLines = 1)
        IconButton(Glyphs.Minus, contentDescription = less, onClick = onLess, enabled = canLess)
        IconButton(Glyphs.Plus, contentDescription = more, onClick = onMore)
    }
}

/** A row of cells. It draws their grounds itself, so that they reach its whole height past a cell with less in it. */
@Composable
private fun FilesTableRow(cells: List<TextFieldState>, header: Boolean) {
    val ground = Theme[colors][if (header) surface2 else surface]
    val style = Theme[typography][if (header) label else bodySmall].copy(color = Theme[colors][textColor])
    Row(
        Modifier.drawBehind {
            val cell = Size(CellWidth.toPx(), size.height)
            repeat(cells.size) { drawRect(ground, Offset((cell.width + CellGap.toPx()) * it, 0f), cell) }
        },
        horizontalArrangement = Arrangement.spacedBy(CellGap),
    ) {
        cells.forEach { cell ->
            BasicTextField(
                state = cell,
                textStyle = style,
                cursorBrush = SolidColor(Theme[colors][accent]),
                modifier = Modifier.width(CellWidth).heightIn(min = MinTouchTarget),
                decorator = { words -> Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp), propagateMinConstraints = true) { words() } },
            )
        }
    }
}

private val CellWidth = 140.dp

/** The page showing between two cells is the only line in the grid. */
private val CellGap = 2.dp
