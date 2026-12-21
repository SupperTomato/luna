package dev.hermeskotlin.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.onAccent

/**
 * What Find is looking for, for the text drawn under it: every place [words] appear gets a soft background, and in
 * the message Find is on ([strong]) a strong one. From usual-bot's FindHighlight (Apache-2.0), drawn as the comment
 * quotes' highlighter is.
 */
@Immutable
data class FindMarks(val words: String, val strong: Boolean = false)

/** The find marks for the text drawn under it; null while no Find is open. */
val LocalFindMarks = compositionLocalOf<FindMarks?> { null }

/**
 * Where [words] appear in [text], ignoring case, without overlaps, in order: the words together where they appear
 * together, else each word of two characters or more (as a search result's words are found).
 */
fun findMarkRanges(text: String, words: String): List<IntRange> {
    val needle = words.trim()
    if (needle.isEmpty() || text.isEmpty()) return emptyList()
    val together = occurrences(text, needle)
    if (together.isNotEmpty()) return together
    val parts = needle.split(Regex("\\s+")).filter { it.length >= 2 }.distinct()
    if (parts.size < 2) return emptyList()
    val all = parts.flatMap { occurrences(text, it) }.sortedBy { it.first }
    val out = mutableListOf<IntRange>()
    all.forEach { range -> if (out.isEmpty() || range.first > out.last().last) out += range }
    return out
}

private fun occurrences(text: String, needle: String): List<IntRange> {
    val out = mutableListOf<IntRange>()
    var from = 0
    while (from <= text.length - needle.length) {
        val at = text.indexOf(needle, from, ignoreCase = true)
        if (at < 0) break
        out += at until at + needle.length
        from = at + needle.length
    }
    return out
}

/**
 * [this] with [marks]' words on a [soft] background, or a [strong] one in the message Find is on, its words then in
 * [strongInk] (unspecified: the text's own color).
 */
fun AnnotatedString.withFindMarks(marks: FindMarks?, soft: Color, strong: Color, strongInk: Color = Color.Unspecified): AnnotatedString {
    marks ?: return this
    val ranges = findMarkRanges(text, marks.words)
    if (ranges.isEmpty()) return this
    val style = if (marks.strong) SpanStyle(color = strongInk, background = strong) else SpanStyle(background = soft)
    return buildAnnotatedString {
        append(this@withFindMarks)
        ranges.forEach { addStyle(style, it.first, it.last + 1) }
    }
}

/** [text] with the find marks under it, for text drawn without Markdown (a sent message). */
@Composable
fun findMarked(text: String): AnnotatedString {
    val marks = LocalFindMarks.current
    val (soft, strong, ink) = findMarkColors()
    return AnnotatedString(text).withFindMarks(marks, soft, strong, ink)
}

/** Find's mark colors: [soft] for every match, [strong] (with its words in [ink]) for the match Find is on. */
@Immutable
data class FindMarkColors(val soft: Color, val strong: Color, val ink: Color)

/** The find marks from the theme's accent, so every theme (E Ink too) draws them from its own accent. */
@Composable
fun findMarkColors(): FindMarkColors {
    val tint = Theme[colors][accent]
    return FindMarkColors(soft = tint.fade(0.45f), strong = tint.fade(0.9f), ink = Theme[colors][onAccent])
}
