package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import com.composeunstyled.theme.ThemeToken
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.code as codeStyle
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.Bold
import dev.hermeskotlin.designsystem.icons.Code
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Italic
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.designsystem.icons.List as ListIcon
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.ListOrdered
import dev.hermeskotlin.designsystem.icons.SquareCode
import dev.hermeskotlin.designsystem.icons.TextQuote
import dev.hermeskotlin.designsystem.prompt as promptStyleToken
import dev.hermeskotlin.designsystem.section as sectionStyle
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

// ── Drawing a sent prompt as Markdown ──────────────────────────────────────────────────────────────────────────────

private val LOOKS_LIKE_MARKDOWN = Regex(
    """(\*\*\S|__\S|~~\S|`[^`\n]+`|^\s{0,3}#{1,6}\s|^\s*[-*+]\s+\S|^\s*\d+[.)]\s+\S|^\s*>|\[[^\]\n]+]\([^)\s]+\)|^\s*\|.*\|\s*$|^\s*(```|~~~))""",
    RegexOption.MULTILINE,
)

/** Whether [prompt] has Markdown in it worth drawing; plain words keep the bubble as it was. */
internal fun markdown3LooksLikeMarkdown(prompt: String): Boolean = LOOKS_LIKE_MARKDOWN.containsMatchIn(prompt)

/** Whether the user's prompts are drawn as Markdown (Settings › Chat, Markdown in my messages; off by default). */
@Composable
internal fun markdown3PromptsOn(prompt: String): Boolean =
    LocalAppSettings.current.markdown3.markdownInPrompts && remember(prompt) { markdown3LooksLikeMarkdown(prompt) }

/**
 * What a sent [prompt] is set in: the serif, as the headline over its reply, and a step smaller the more there is of it, so
 * that a list or a page of notes still reads as text.
 */
internal fun markdown3PromptSize(prompt: String): ThemeToken<TextStyle> {
    val written = prompt.trim()
    val lines = written.count { it == '\n' } + 1
    return when {
        lines == 1 && written.length <= 80 -> promptStyleToken
        lines <= 4 && written.length <= 240 -> headingStyle
        else -> sectionStyle
    }
}

/**
 * A sent prompt drawn as Markdown in [color] and [style], folded to [foldLines] lines' height while [folded]; tells
 * [onLong] whether it runs past that. Only the look changes: the prompt sent, copied and edited is what was typed.
 */
@Composable
internal fun Markdown3PromptText(
    prompt: String,
    color: Color,
    folded: Boolean,
    foldLines: Int,
    style: TextStyle = Theme[typography][markdown3PromptSize(prompt)],
    onLong: (Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val lineHeight = with(density) { (if (style.lineHeight.isSp) style.lineHeight else style.fontSize * 1.4f).toPx() }
    val foldPx = (lineHeight * foldLines).toInt()
    Box(
        Modifier.clipToBounds().layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
            onLong(placeable.height > foldPx)
            val height = if (folded) minOf(placeable.height, foldPx) else placeable.height
            layout(placeable.width, height.coerceAtMost(constraints.maxHeight)) { placeable.place(0, 0) }
        },
    ) {
        MarkdownText(prompt, textStyle = style.copy(color = color), linkTint = color)
    }
}

// ── Styling Markdown as it's typed ─────────────────────────────────────────────────────────────────────────────────

/** What a run of the composer's text is, for styling. */
internal enum class Markdown3Mark { Marker, Bold, Italic, Strike, Code, Heading, ListMarker, Quote, Link }

/**
 * The Markdown in [source] as runs to style: the text itself, every character kept (markers are dimmed, not hidden),
 * so offsets map one to one and nothing about what is sent changes. Fenced code first, then code spans, so the inline
 * rules skip their insides.
 */
internal fun markdown3Marks(source: String): List<Pair<Markdown3Mark, IntRange>> {
    if (source.isEmpty()) return emptyList()
    val marks = ArrayList<Pair<Markdown3Mark, IntRange>>()
    val masked = source.toCharArray()
    fun mask(range: IntRange) = range.forEach { masked[it] = ' ' }
    Regex("""(?ms)^[ \t]*(`{3,}|~{3,})[^\n]*\n.*?(?:^[ \t]*\1[ \t]*$|\z)""").findAll(source).forEach { m ->
        marks += Markdown3Mark.Code to m.range
        mask(m.range)
    }
    Regex("""`[^`\n]+`""").findAll(masked.concatToString()).forEach { m ->
        marks += Markdown3Mark.Code to m.range
        marks += Markdown3Mark.Marker to m.range.first..m.range.first
        marks += Markdown3Mark.Marker to m.range.last..m.range.last
        mask(m.range)
    }
    val text = masked.concatToString()
    var offset = 0
    for (line in text.split('\n')) {
        Regex("""^(#{1,6})\s""").find(line)?.let { h ->
            if (line.isNotBlank()) marks += Markdown3Mark.Heading to (offset until offset + line.length)
            marks += Markdown3Mark.Marker to (offset until offset + h.value.length)
        }
        Regex("""^\s*(?:[-*+]|\d+[.)])\s(?:\[[ xX]]\s)?""").find(line)?.let { l ->
            marks += Markdown3Mark.ListMarker to (offset + l.range.first until offset + l.range.last + 1)
        }
        if (line.trimStart().startsWith(">")) marks += Markdown3Mark.Quote to (offset until offset + line.length)
        offset += line.length + 1
    }
    val inline = listOf(
        Markdown3Mark.Bold to Regex("""(\*\*|__)(?=\S)(.+?)(?<=\S)\1"""),
        Markdown3Mark.Italic to Regex("""(?<![\w*])(\*)(?=[^\s*])(.+?)(?<=[^\s*])\*(?![\w*])"""),
        Markdown3Mark.Italic to Regex("""(?<![\w_])(_)(?=[^\s_])(.+?)(?<=[^\s_])_(?![\w_])"""),
        Markdown3Mark.Strike to Regex("""(~~)(?=\S)(.+?)(?<=\S)~~"""),
    )
    for ((kind, pattern) in inline) {
        pattern.findAll(text).forEach { m ->
            val inner = m.groups[2]!!.range
            marks += kind to inner
            marks += Markdown3Mark.Marker to (m.range.first until inner.first)
            marks += Markdown3Mark.Marker to inner.last + 1..m.range.last
        }
    }
    Regex("""\[([^\]\n]+)]\(([^)\s]+)\)""").findAll(text).forEach { m ->
        val label = m.groups[1]!!.range
        marks += Markdown3Mark.Link to label
        marks += Markdown3Mark.Marker to m.range.first..m.range.first
        marks += Markdown3Mark.Marker to label.last + 1..m.range.last
    }
    return marks.filter { !it.second.isEmpty() && it.second.first >= 0 && it.second.last < source.length }
}

/** The colours the composer's Markdown takes, and the face of its code. */
@Immutable
internal class Markdown3ComposerLook(val dim: Color, val accent: Color, val codeBackground: Color, val codeFace: FontFamily?)

/** Styles the composer's Markdown as it is typed; display only (an [OutputTransformation] never changes the text). */
internal class Markdown3ComposerStyle(private val look: Markdown3ComposerLook) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        val marks = markdown3Marks(asCharSequence().toString())
        // Markers last, so they dim over the run they belong to.
        for ((kind, range) in marks.sortedBy { if (it.first == Markdown3Mark.Marker) 1 else 0 }) {
            addStyle(styleOf(kind), range.first, range.last + 1)
        }
    }

    private fun styleOf(kind: Markdown3Mark): SpanStyle = when (kind) {
        Markdown3Mark.Marker -> SpanStyle(color = look.dim)
        Markdown3Mark.Bold -> SpanStyle(fontWeight = FontWeight.Bold)
        Markdown3Mark.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
        Markdown3Mark.Strike -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        Markdown3Mark.Code -> SpanStyle(fontFamily = look.codeFace, background = look.codeBackground)
        Markdown3Mark.Heading -> SpanStyle(fontWeight = FontWeight.Bold)
        Markdown3Mark.ListMarker -> SpanStyle(color = look.accent, fontWeight = FontWeight.SemiBold)
        Markdown3Mark.Quote -> SpanStyle(fontStyle = FontStyle.Italic, color = look.dim)
        Markdown3Mark.Link -> SpanStyle(color = look.accent, textDecoration = TextDecoration.Underline)
    }
}

/** The composer's styling while Markdown in my messages is on, else null (the composer as it was). */
@Composable
internal fun markdown3ComposerStyle(): OutputTransformation? {
    if (!LocalAppSettings.current.markdown3.markdownInPrompts) return null
    val look = Markdown3ComposerLook(
        dim = Theme[colors][textTertiary],
        accent = Theme[colors][accentText],
        codeBackground = Theme[colors][textColor].copy(alpha = 0.07f),
        codeFace = Theme[typography][codeStyle].fontFamily,
    )
    return remember(look.dim, look.accent, look.codeBackground, look.codeFace) { Markdown3ComposerStyle(look) }
}

// ── The format bar ─────────────────────────────────────────────────────────────────────────────────────────────────

/** [marker] around the selection (or an empty pair with the cursor between), taken off again when it's already there. */
internal fun TextFieldBuffer.markdown3Wrap(marker: String, closing: String = marker) {
    val start = selection.min
    val end = selection.max
    val chars = asCharSequence()
    val wrapped = start >= marker.length && end + closing.length <= chars.length &&
        chars.substring(start - marker.length, start) == marker && chars.substring(end, end + closing.length) == closing
    if (wrapped) {
        replace(end, end + closing.length, "")
        replace(start - marker.length, start, "")
        selection = TextRange(start - marker.length, end - marker.length)
        return
    }
    replace(end, end, closing)
    replace(start, start, marker)
    selection = TextRange(start + marker.length, end + marker.length)
}

/** Each line the selection touches starts with [prefix] (numbered from 1 when [numbered]), or stops when all did. */
internal fun TextFieldBuffer.markdown3LinePrefix(prefix: String, numbered: Boolean = false) {
    val chars = asCharSequence().toString()
    val from = if (selection.min == 0) 0 else chars.lastIndexOf('\n', selection.min - 1) + 1
    val toBreak = chars.indexOf('\n', selection.max)
    val to = if (toBreak < 0) chars.length else toBreak
    val lines = chars.substring(from, to).split('\n')
    val pattern = if (numbered) Regex("""^\d+\.\s""") else Regex("^" + Regex.escape(prefix))
    val all = lines.all { pattern.containsMatchIn(it) }
    val changed = lines.mapIndexed { i, line ->
        when {
            all -> pattern.replaceFirst(line, "")
            numbered -> "${i + 1}. $line"
            else -> prefix + line
        }
    }.joinToString("\n")
    replace(from, to, changed)
    selection = TextRange(from + changed.length)
}

/** The selection (or an empty line) inside a fenced code block. */
internal fun TextFieldBuffer.markdown3CodeBlock() {
    val start = selection.min
    val end = selection.max
    val chars = asCharSequence()
    val before = if (start > 0 && chars[start - 1] != '\n') "\n" else ""
    replace(end, end, "\n```" + if (end < chars.length && chars[end] != '\n') "\n" else "")
    replace(start, start, "$before```\n")
    selection = TextRange(start + before.length + 4, end + before.length + 4)
}

/** The selection as a link's words, the cursor where its address goes. */
internal fun TextFieldBuffer.markdown3Link() {
    val start = selection.min
    val end = selection.max
    replace(end, end, "]()")
    replace(start, start, "[")
    selection = TextRange(end + 3)
}

/**
 * Over the writing line, while Markdown in my messages is on and the composer is in use: what can be done to a few words
 * (bold, italic, code, a link), then, after a little air, what is done to whole lines (lists, a checklist, a quote, a code
 * block). Each one edits the text as typing would: what's sent is what's there. A phone hasn't the width for all of them at
 * a finger's size, so the row scrolls, and fades where there is more of it.
 */
@Composable
internal fun Markdown3FormatBar(state: TextFieldState, shown: Boolean) {
    if (!LocalAppSettings.current.markdown3.markdownInPrompts || !shown) return
    val scroll = rememberScrollState()
    Row(Modifier.fillMaxWidth().fadeWhereMore(scroll, sideways = true).horizontalScroll(scroll)) {
        FormatKey(state, Glyphs.Bold, stringResource(Res.string.markdown3_format_bold)) { markdown3Wrap("**") }
        FormatKey(state, Glyphs.Italic, stringResource(Res.string.markdown3_format_italic)) { markdown3Wrap("_") }
        FormatKey(state, Glyphs.Code, stringResource(Res.string.markdown3_format_code)) { markdown3Wrap("`") }
        FormatKey(state, Glyphs.Link, stringResource(Res.string.markdown3_format_link)) { markdown3Link() }
        Spacer(Modifier.width(12.dp))
        FormatKey(state, Glyphs.ListIcon, stringResource(Res.string.markdown3_format_list)) { markdown3LinePrefix("- ") }
        FormatKey(state, Glyphs.ListOrdered, stringResource(Res.string.markdown3_format_numbered)) { markdown3LinePrefix("", numbered = true) }
        FormatKey(state, Glyphs.ListChecks, stringResource(Res.string.markdown3_format_checklist)) { markdown3LinePrefix("- [ ] ") }
        FormatKey(state, Glyphs.TextQuote, stringResource(Res.string.markdown3_format_quote)) { markdown3LinePrefix("> ") }
        FormatKey(state, Glyphs.SquareCode, stringResource(Res.string.markdown3_format_code_block)) { markdown3CodeBlock() }
    }
}

/** One of the bar's keys: its [change] is made to what is written and selected in [state]. */
@Composable
private fun FormatKey(state: TextFieldState, icon: ImageVector, label: String, change: TextFieldBuffer.() -> Unit) {
    IconButton(icon, contentDescription = label, onClick = { state.edit(change) }, iconSize = 20.dp)
}
