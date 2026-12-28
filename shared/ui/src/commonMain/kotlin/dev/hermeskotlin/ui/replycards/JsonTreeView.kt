package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.JsonTree
import dev.hermeskotlin.core.replycards.JsonTreeNode
import dev.hermeskotlin.core.replycards.JsonTreeRow
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalReplyMarkdownWords
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SyntaxColors
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.icons.ChevronsDownUp
import dev.hermeskotlin.designsystem.icons.ChevronsUpDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListTree
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * The action a reply's code blocks get in their header (designsystem LocalCodeBlockAction): "Open as tree" on a JSON
 * block, when [jsonTree] is on, ahead of [next] (another feature's action, such as Run in Termux), which still draws.
 * Null when there is nothing to add, so code blocks stay as they were.
 */
@Composable
internal fun replies4CodeBlockAction(jsonTree: Boolean, next: (@Composable (String, String?) -> Unit)?): (@Composable (String, String?) -> Unit)? =
    remember(jsonTree, next) {
        if (!jsonTree) next else { code: String, language: String? ->
            JsonTreeButton(code, language)
            if (next != null) next(code, language)
        }
    }

/** "Open as tree" in a JSON block's header: shown once the block reads as JSON (read off the main thread). */
@Composable
private fun JsonTreeButton(code: String, language: String?) {
    if (!JsonTree.looksLikeJson(language, code)) return
    val tree by produceState<JsonTreeNode?>(null, code) {
        value = withContext(Dispatchers.Default) { runCatching { JsonTree.parse(code) }.getOrNull() }
    }
    val root = tree ?: return
    var open by remember { mutableStateOf(false) }
    // As high as the code block's own Copy beside it.
    IconButton(
        Glyphs.ListTree,
        contentDescription = stringResource(Res.string.replies4_json_open),
        onClick = { open = true },
        modifier = Modifier.size(40.dp),
        tint = Theme[colors][textTertiary],
        iconSize = 16.dp,
    )
    // Composed only once opened: every JSON block of every reply has this button.
    if (open) JsonTreeSheet(root, onDismiss = { open = false })
}

@Composable
private fun JsonTreeSheet(root: JsonTreeNode, onDismiss: () -> Unit) {
    val (values, levels) = remember(root) { JsonTree.size(root) }
    LunaChatSheet(visible = true, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.replies4_json_title), stringResource(Res.string.replies4_json_summary, values, levels))
        // It gives way where the window is low, on a phone on its side.
        JsonTreeView(root, Modifier.weight(1f, fill = false).padding(horizontal = LunaSheetCardEdge), maxHeight = 520.dp)
    }
}

/** The tree itself, on the recessed ground code has: objects and arrays fold and unfold on a tap; a value copies on a tap. */
@Composable
internal fun JsonTreeView(root: JsonTreeNode, modifier: Modifier = Modifier, maxHeight: Dp = 460.dp) {
    var open by remember(root) { mutableStateOf(JsonTree.initiallyOpen(root)) }
    var showAll by remember(root) { mutableStateOf(emptySet<String>()) }
    var copied by remember(root) { mutableStateOf<String?>(null) }
    val rows = remember(root, open, showAll) { JsonTree.rows(root, open, showAll) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val ink = rememberJsonInk()
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = ReplyCardPadding), verticalAlignment = Alignment.CenterVertically) {
            CardQuiet(
                copied?.let { stringResource(Res.string.replies4_json_copied, it) } ?: stringResource(Res.string.replies4_json_copy_hint),
                // Said when a value is copied, which nothing else on screen shows.
                Modifier.weight(1f).padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                lines = 2,
            )
            IconButton(Glyphs.ChevronsUpDown, contentDescription = stringResource(Res.string.replies4_json_expand_all), onClick = { open = JsonTree.containers(root).toSet() }, iconSize = 18.dp)
            IconButton(Glyphs.ChevronsDownUp, contentDescription = stringResource(Res.string.replies4_json_collapse_all), onClick = { open = setOf(root.path) }, iconSize = 18.dp)
        }
        val shape = RoundedCornerShape(Theme[radii][radiusMedium])
        // Left to right like the code it was, in an Arabic reply too.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            ScrollbarBox(Modifier.fillMaxWidth().clip(shape).background(Theme[colors][well]).border(1.dp, softEdge(), shape)) { list ->
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = maxHeight), state = list, contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(rows, key = { row -> if (row is JsonTreeRow.Node) row.node.path else "more:" + (row as JsonTreeRow.More).parentPath }) { row ->
                        when (row) {
                            is JsonTreeRow.Node -> JsonRow(row, ink, onTap = {
                                val node = row.node
                                if (node.container) {
                                    open = if (row.open) open - node.path else open + node.path
                                } else {
                                    val value = node.plain
                                    scope.launch { clipboard.setClipEntry(plainTextClipEntry(value)) }
                                    copied = node.key ?: node.path
                                }
                            })
                            is JsonTreeRow.More -> MoreRow(row, ink) { showAll = showAll + row.parentPath }
                        }
                    }
                }
            }
        }
    }
}

/** The colours of a tree: those the reply's code blocks have, so a block and its tree read alike, with the names in full ink. */
private data class JsonInk(val name: Color, val words: Color, val number: Color, val literal: Color, val quiet: Color, val rail: Color)

@Composable
private fun rememberJsonInk(): JsonInk {
    val code = if (Theme[colors][background].luminance() < 0.5f) SyntaxColors.Dark else SyntaxColors.Light
    val name = Theme[colors][text]
    val quiet = Theme[colors][textTertiary]
    val rail = Theme[colors][stroke]
    return remember(code, name, quiet, rail) { JsonInk(name, code.string, code.literal, code.annotation, quiet, rail) }
}

/** A row's height: every one folds or copies on a tap, so a finger gets a row to itself; a mouse needs less. */
private val JsonRowHeight: Dp
    @Composable @ReadOnlyComposable
    get() = if (LocalDesktopLayout.current) 28.dp else MinTouchTarget

/** The column a fold's chevron stands in. */
private val JsonFold = 16.dp

/** Levels past this stop moving in, so what is in them keeps its width on a phone. */
private const val DEEPEST_INDENT = 8

/** Where a row at [depth] starts. */
private fun jsonIndent(depth: Int): Dp = 10.dp + (12 * depth.coerceAtMost(DEEPEST_INDENT)).dp

/** A hairline beside a row for each fold it is in, under that fold's chevron, so one sees where a branch ends. */
private fun Modifier.jsonRails(depth: Int, ink: Color): Modifier = drawBehind {
    // None for the outermost: every row is in that one.
    for (level in 1 until depth.coerceAtMost(DEEPEST_INDENT)) {
        val x = (jsonIndent(level) + JsonFold / 2).toPx()
        drawLine(ink, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
    }
}

/** One row as text: a name and its value, or how many things a folded object or array holds. */
private fun jsonLine(row: JsonTreeRow.Node, ink: JsonInk): AnnotatedString = buildAnnotatedString {
    fun put(words: String, color: Color) = withStyle(SpanStyle(color = color)) { append(words) }
    val node = row.node
    node.key?.let { key ->
        // An array's entries go by their place, without quotes.
        if (node.depth > 0 && key.isNotEmpty() && key.all { it.isDigit() }) {
            put(key, ink.quiet)
        } else {
            put("\"", ink.quiet)
            put(key, ink.name)
            put("\"", ink.quiet)
        }
        put(": ", ink.quiet)
    }
    when (node.kind) {
        JsonTreeNode.Kind.Object -> put(if (row.open) "{" else "{ ${node.children.size} }", ink.quiet)
        JsonTreeNode.Kind.Array -> put(if (row.open) "[" else "[ ${node.children.size} ]", ink.quiet)
        JsonTreeNode.Kind.Text -> put(node.value, ink.words)
        JsonTreeNode.Kind.Number -> put(node.value, ink.number)
        JsonTreeNode.Kind.Boolean, JsonTreeNode.Kind.Null -> put(node.value, ink.literal)
    }
}

@Composable
private fun JsonRow(row: JsonTreeRow.Node, ink: JsonInk, onTap: () -> Unit) {
    val node = row.node
    val words = LocalReplyMarkdownWords.current
    val line = remember(row, ink) { jsonLine(row, ink) }
    Row(
        Modifier
            .fillMaxWidth()
            .jsonRails(node.depth, ink.rail)
            .handCursor()
            .clickable(role = Role.Button, onClick = onTap)
            .then(if (node.container) Modifier.semantics { stateDescription = if (row.open) words.expanded else words.collapsed } else Modifier)
            .heightIn(min = JsonRowHeight)
            .padding(start = jsonIndent(node.depth), end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(JsonFold), contentAlignment = Alignment.Center) { if (node.container) FoldChevron(row.open) }
        BasicText(
            line,
            Modifier.weight(1f).padding(start = 4.dp),
            Theme[typography][code].copy(color = Theme[colors][text], textDirection = TextDirection.Ltr),
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The rest of a very long list, brought in on a tap. */
@Composable
private fun MoreRow(row: JsonTreeRow.More, ink: JsonInk, onTap: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .jsonRails(row.depth, ink.rail)
            .handCursor()
            .clickable(role = Role.Button, onClick = onTap)
            .heightIn(min = JsonRowHeight)
            .padding(start = jsonIndent(row.depth) + JsonFold + 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.replies4_json_more, row.hidden), style = Theme[typography][label], color = Theme[colors][accentText])
    }
}
