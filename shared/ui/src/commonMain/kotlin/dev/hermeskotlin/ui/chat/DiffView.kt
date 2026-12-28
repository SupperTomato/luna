package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.DiffFile
import dev.hermeskotlin.core.chat.DiffLine
import dev.hermeskotlin.core.chat.DiffLineKind
import dev.hermeskotlin.core.chat.languageOfPath
import dev.hermeskotlin.core.chat.parseUnifiedDiff
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SyntaxColors
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.highlightedLine
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.dangerSoft
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.success
import dev.hermeskotlin.designsystem.successSoft
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A file tool's edit, set as a page: each file by its name, with what it gained and lost in words, then its lines. An
 * added line stands on a soft green and a removed one on a soft red, its sign beside its number in the gutter; all the
 * rest is the code in its own colours.
 *
 * The number and the sign hold their place; only the code slides sideways, every line of a file on one shared scroll
 * state and given the widest line's width, so dragging any row moves them all.
 *
 * The lines are a list: only those on screen are built and measured, where laying out a whole file at once stalled the
 * frame it landed in. Lines past [MAX_LINES] are cut: a gateway diff can be thousands of lines, and the phone needn't
 * hold them all. The file then says so, and Copy still takes the whole diff.
 */
@Composable
internal fun DiffView(diff: String, title: String = "Changes", source: CommentSource? = null) {
    val files = remember(diff) { parseUnifiedDiff(diff) }
    val single = files.singleOrNull()
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    CommentableSelection(source) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    // Under a title that is the file's own name, the heading below says it already.
                    if (title.isNotBlank() && title != single?.path) DisableSelection {
                        Text(title, style = Theme[typography][label], color = Theme[colors][textSecondary])
                    }
                    // One file's name stays in view while its lines scroll; of several, each stands over its own.
                    if (single != null) FileHeading(single) else if (files.isNotEmpty()) DisableSelection {
                        val changed = pluralStringResource(Res.plurals.rcards_files_changed, files.size, files.size)
                        val lines = changedLines(remember(files) { files.sumOf { it.added } }, remember(files) { files.sumOf { it.removed } })
                        Text(listOf(changed, lines).filter { it.isNotEmpty() }.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                    }
                }
                DisableSelection { CopyButton(diff) }
            }
            // Code is laid out left to right even in an Arabic app: the numbers and signs keep their side.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                // A file's widths are measured here, since a row of the list sees only its own line.
                val rows = files.map { file -> key(file.path) { rememberFileRows(file) } }
                Box(Modifier.fillMaxWidth().heightIn(max = 380.dp).clip(shape).background(Theme[colors][well])) {
                    // One list for all of them, so the files scroll together.
                    ScrollbarBox { list ->
                        LazyColumn(Modifier.fillMaxWidth(), state = list, contentPadding = PaddingValues(vertical = 10.dp)) {
                            if (files.isEmpty()) item {
                                // Not a diff at all: show what the tool said rather than nothing.
                                BasicText(
                                    diff.trimEnd(),
                                    style = Theme[typography][code].copy(color = Theme[colors][textColor]),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = DIFF_EDGE),
                                )
                            }
                            rows.forEachIndexed { index, of ->
                                if (single == null) item(contentType = FileNameType) {
                                    FileHeading(of.file, Modifier.padding(start = DIFF_EDGE, end = DIFF_EDGE, top = if (index == 0) 0.dp else 22.dp, bottom = 8.dp))
                                }
                                fileLines(of)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "12 added, 3 removed": what an edit does to a file's lines, each half only when there is any of it. */
@Composable
private fun changedLines(added: Int, removed: Int): String = listOfNotNull(
    if (added > 0) pluralStringResource(Res.plurals.moon_media_lines_added, added, added) else null,
    if (removed > 0) pluralStringResource(Res.plurals.moon_media_lines_removed, removed, removed) else null,
).joinToString(", ")

/** [path] as its folders, up to and with the last slash, and its name. A folder keeps its own trailing slash. */
internal fun splitPath(path: String): Pair<String, String> {
    val cut = path.trimEnd('/', '\\').lastIndexOfAny(charArrayOf('/', '\\')) + 1
    return path.take(cut) to path.substring(cut)
}

/**
 * What a hunk's header says beyond the numbers its lines carry themselves: the function or the heading they're in, or
 * nothing.
 */
internal fun hunkPlace(header: String): String = header.substringAfter("@@").substringAfter("@@", "").trim { it == '@' || it.isWhitespace() }

/**
 * A changed file: its name as a heading, the edit in words, and the folders it's in, which on a narrow screen lose their
 * middle. A screen reader hears the path whole.
 */
@Composable
private fun FileHeading(file: DiffFile, modifier: Modifier = Modifier) {
    val (folders, name) = remember(file.path) { splitPath(file.path) }
    Column(modifier) {
        if (name.isNotEmpty()) BasicText(
            name,
            style = Theme[typography][section].copy(color = Theme[colors][textColor]),
            modifier = Modifier.clearAndSetSemantics {
                heading()
                text = AnnotatedString(file.path)
            },
        )
        val lines = changedLines(file.added, file.removed)
        if (lines.isNotEmpty()) Text(lines, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        if (folders.isNotEmpty()) BasicText(
            folders,
            style = Theme[typography][code].copy(color = Theme[colors][textTertiary]),
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** Everything one file's rows draw with, measured once: the list builds a row at a time and can't measure the file. */
private class FileRows(
    val file: DiffFile,
    val lines: List<DiffLine>,
    val style: TextStyle,
    val palette: SyntaxColors,
    val language: String?,
    val gutter: Dp,
    val codeWidth: Dp,
    val sideways: ScrollState,
)

@Composable
private fun rememberFileRows(file: DiffFile): FileRows {
    val style = Theme[typography][code]
    val palette = if (Theme[colors][background].luminance() < 0.5f) SyntaxColors.Dark else SyntaxColors.Light
    val language = remember(file.path) { languageOfPath(file.path) }
    // A first hunk that says nothing but where it starts is only what every edit begins with.
    val lines = remember(file) {
        file.lines.take(MAX_LINES).let { all -> if (all.firstOrNull()?.let { it.kind == DiffLineKind.Hunk && hunkPlace(it.text).isEmpty() } == true) all.drop(1) else all }
    }
    // Numbers share a width per file, so the columns line up down the whole diff.
    val widest = remember(file) { file.lines.maxOfOrNull { maxOf(it.oldNumber ?: 0, it.newNumber ?: 0) }?.toString()?.length ?: 1 }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Measured, so large text gets a wider gutter instead of numbers pushed out of line.
    val gutter = remember(widest, style, density) { with(density) { measurer.measure("0".repeat(widest), style).size.width.toDp() } }
    val sideways = rememberScrollState()
    // Every line is given the widest line's room, so a short line still scrolls with the rest of the file.
    val codeWidth = remember(lines, style, density) {
        val widestCode = lines.maxOfOrNull { measurer.measure(AnnotatedString(it.text), style, softWrap = false).size.width } ?: 0
        with(density) { widestCode.toDp() } + DIFF_EDGE
    }
    return FileRows(file, lines, style, palette, language, gutter, codeWidth, sideways)
}

/** One file's lines, each a row the list builds as it comes into view, and how many of them were left out. */
private fun LazyListScope.fileLines(rows: FileRows) {
    // The item's own index is its key, so a line keeps its slot as long as the diff it came from stands.
    items(rows.lines.size, contentType = { rows.lines[it].kind }) { index ->
        val line = rows.lines[index]
        when (line.kind) {
            // Where the file goes on after a stretch left out: air, and the name of the part it goes on in.
            DiffLineKind.Hunk -> {
                val place = hunkPlace(line.text)
                if (place.isEmpty()) Spacer(Modifier.height(14.dp)) else BasicText(
                    place,
                    style = rows.style.copy(color = Theme[colors][textTertiary]),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(start = DIFF_EDGE, end = DIFF_EDGE, top = if (index == 0) 0.dp else 14.dp, bottom = 4.dp),
                )
            }
            DiffLineKind.Note -> BasicText(
                line.text,
                style = rows.style.copy(color = Theme[colors][textTertiary]),
                modifier = Modifier.fillMaxWidth().padding(horizontal = DIFF_EDGE, vertical = 2.dp),
            )
            else -> DiffRow(line, rows)
        }
    }
    if (rows.file.lines.size > MAX_LINES) {
        item(contentType = CutType) {
            Text(
                stringResource(Res.string.obsidian_studio_diff_cut, MAX_LINES, rows.file.lines.size),
                style = Theme[typography][caption],
                color = Theme[colors][textSecondary],
                modifier = Modifier.fillMaxWidth().padding(start = DIFF_EDGE, end = DIFF_EDGE, top = 10.dp),
            )
        }
    }
}

/** One changed or unchanged line: the number it has in the file, the sign, and the code in its colours over the row's ground. */
@Composable
private fun DiffRow(line: DiffLine, rows: FileRows) {
    val added = line.kind == DiffLineKind.Added
    val removed = line.kind == DiffLineKind.Removed
    val ground = when {
        added -> Theme[colors][successSoft]
        removed -> Theme[colors][dangerSoft]
        else -> Color.Transparent
    }
    val sign = Theme[colors][if (added) success else if (removed) danger else textMuted]
    val words = remember(line.text, rows.language, rows.palette) { highlightedLine(line.text, rows.language, rows.palette) }
    // The ground stays on the row, which never moves; only the code inside it slides under it.
    Row(Modifier.fillMaxWidth().background(ground).padding(start = DIFF_EDGE)) {
        // One column: a removed line has the number it had, every other the one it has.
        BasicText(
            (line.newNumber ?: line.oldNumber)?.toString().orEmpty(),
            style = rows.style.copy(color = Theme[colors][textMuted], textAlign = TextAlign.End),
            modifier = Modifier.widthIn(min = rows.gutter),
        )
        BasicText(if (added) "+" else if (removed) "-" else " ", style = rows.style.copy(color = sign), modifier = Modifier.padding(horizontal = 8.dp))
        Box(Modifier.weight(1f).fadeWhereMore(rows.sideways, sideways = true).horizontalScroll(rows.sideways)) {
            BasicText(
                words,
                style = rows.style.copy(color = Theme[colors][textColor]),
                softWrap = false,
                modifier = Modifier.defaultMinSize(minWidth = rows.codeWidth).padding(end = DIFF_EDGE),
            )
        }
    }
}

/** How far a file's name, its numbers and its longest line keep from the well's sides, as words do in any pane. */
private val DIFF_EDGE = 12.dp

/** A diff longer than this is cut; the box scrolls, and the phone stays quick. */
private const val MAX_LINES = 400

// A file's name, a line and the note that it was cut lay out differently, so the list keeps their slots apart.
private const val FileNameType = "file-name"
private const val CutType = "cut"
