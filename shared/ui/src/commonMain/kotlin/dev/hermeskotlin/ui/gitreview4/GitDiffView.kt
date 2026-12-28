package dev.hermeskotlin.ui.gitreview4

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.DiffLine
import dev.hermeskotlin.core.chat.DiffLineKind
import dev.hermeskotlin.core.chat.languageOfPath
import dev.hermeskotlin.core.chat.parseUnifiedDiff
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.HorizontalScrollbar
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SyntaxColors
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.highlightedLine
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.dangerSoft
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.success
import dev.hermeskotlin.designsystem.successSoft
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop

/**
 * The lines of a [diff] of one file. The headers that only name it are left out, as the page over them does; a change with
 * no lines to show (a mode, a binary file) keeps what Git says about it.
 */
internal fun gitDiffLines(diff: String): List<DiffLine> {
    val lines = parseUnifiedDiff(diff).flatMap { it.lines }.filterNot { it.kind == DiffLineKind.Note && it.text.isHeader() }
    if (lines.isNotEmpty()) return lines
    return diff.trimEnd().lines().filterNot { it.isBlank() || it.isHeader() }.map { DiffLine(DiffLineKind.Note, null, null, it) }
}

private fun String.isHeader() = startsWith("diff --git ") || startsWith("index ") || startsWith("--- ") || startsWith("+++ ")

/**
 * A file's [diff], line by line in the height it's given: the number a line has now (a removed one's, the one it had), its
 * sign, and the code in its colours, over green where a line came and red where one went. Read left to right in any app.
 * Long lines go on sideways, all of them together. [path] says what language it is.
 */
@Composable
internal fun GitDiffView(diff: String, path: String, modifier: Modifier = Modifier) {
    val lines = remember(diff) { gitDiffLines(diff) }
    val language = remember(path) { languageOfPath(path) }
    val palette = if (Theme[colors][background].luminance() < 0.5f) SyntaxColors.Dark else SyntaxColors.Light
    val style = Theme[typography][code].copy(color = Theme[colors][text])
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val letter = remember(style, density) { with(density) { measurer.measure("0000000000", style).size.width.toDp() / 10 } }
    val digits = remember(lines) { (lines.maxOfOrNull { maxOf(it.oldNumber ?: 0, it.newNumber ?: 0) } ?: 0).toString().length.coerceAtLeast(2) }
    val gutter = letter * digits + NUMBER_ROOM
    val longest = remember(lines) { (lines.maxOfOrNull { it.text.length } ?: 0).coerceAtMost(LONGEST_LINE) }
    val sideways = rememberScrollState()
    val bar = LocalDesktopLayout.current
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(Theme[radii][radiusMedium])).background(Theme[colors][well])) {
        // As wide as the longest line, so that every row's ground reaches as far as any code does.
        val width = maxOf(maxWidth, gutter + letter * (longest + 3) + LINE_END)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            CopyableOnDesktop {
                ScrollbarBox { list ->
                    Box(Modifier.fadeWhereMore(sideways, sideways = true).horizontalScroll(sideways)) {
                        LazyColumn(Modifier.width(width), state = list, contentPadding = PaddingValues(top = 10.dp, bottom = if (bar) 18.dp else 10.dp)) {
                            items(lines.size) { GitDiffRow(lines[it], gutter, letter, style, language, palette) }
                        }
                    }
                }
            }
            if (bar) HorizontalScrollbar(sideways, Modifier.align(Alignment.BottomStart).fillMaxWidth())
        }
    }
}

@Composable
private fun GitDiffRow(line: DiffLine, gutter: Dp, letter: Dp, style: TextStyle, language: String?, palette: SyntaxColors) {
    if (line.kind == DiffLineKind.Hunk || line.kind == DiffLineKind.Note) {
        // It says where, not what changed.
        BasicText(line.text, style = style.copy(color = Theme[colors][textTertiary]), modifier = Modifier.padding(start = gutter, end = LINE_END, top = 6.dp, bottom = 2.dp))
        return
    }
    val came = line.kind == DiffLineKind.Added
    val went = line.kind == DiffLineKind.Removed
    val ground = if (came) Theme[colors][successSoft] else if (went) Theme[colors][dangerSoft] else Color.Transparent
    val coloured = remember(line.text, language, palette) { if (line.text.length > LONGEST_LINE) AnnotatedString(line.text) else highlightedLine(line.text, language, palette) }
    Row(Modifier.fillMaxWidth().background(ground).padding(end = LINE_END)) {
        // Left out of a selection, so copied lines come without their numbers.
        DisableSelection {
            BasicText(
                (line.newNumber ?: line.oldNumber)?.toString().orEmpty(),
                style = style.copy(color = Theme[colors][textMuted], textAlign = TextAlign.End), softWrap = false,
                modifier = Modifier.width(gutter).padding(end = NUMBER_ROOM / 2),
            )
        }
        BasicText(
            if (came) "+" else if (went) "−" else " ",
            style = style.copy(color = Theme[colors][if (came) success else if (went) danger else textMuted]), softWrap = false,
            modifier = Modifier.width(letter * 2),
        )
        BasicText(coloured, style = style, softWrap = line.text.length > LONGEST_LINE)
    }
}

/** What a line's number keeps clear on both sides of it. */
private val NUMBER_ROOM = 24.dp
private val LINE_END = 14.dp

/** Longer lines (minified code) wrap within this many letters: a layout can't be asked for any width. */
private const val LONGEST_LINE = 1_500
