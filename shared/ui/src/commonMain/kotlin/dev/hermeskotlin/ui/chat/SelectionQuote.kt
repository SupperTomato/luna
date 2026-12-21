package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import dev.hermeskotlin.designsystem.components.stripBidiIsolates

/*
 * Quote selected words of a reply into the composer (behaviour of cedricziel/hermes-app's quote selection,
 * Apache-2.0): the selection menu's Quote puts the words at the composer's cursor as a "> " quote and a blank line
 * after it. It never sends and keeps whatever was typed.
 */

/** The most of a selection one Quote takes, as the source app caps it. */
internal const val SELECTION_QUOTE_MAX = 4_000

/**
 * [selected] as a Markdown quote block ending in a blank line, cut to [SELECTION_QUOTE_MAX] characters; null when
 * nothing but blanks was selected. Each `@` gets a word joiner, as the one-line quote does, so a quoted `@file:` can't
 * pull in a file the user never asked for.
 */
internal fun selectionQuote(selected: String): String? {
    val text = stripBidiIsolates(selected).replace("\r\n", "\n").replace('\r', '\n').trim { it.isWhitespace() }
    if (text.isEmpty()) return null
    val cut = text.take(SELECTION_QUOTE_MAX).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
        .trimEnd() + if (text.length > SELECTION_QUOTE_MAX) "…" else ""
    return cut.lines().joinToString("\n") { line -> if (line.isBlank()) ">" else "> " + line.trimEnd() }
        .replace("@", "@\u2060") + "\n\n"
}

/**
 * Puts [quote] (a [selectionQuote]) at [composer]'s cursor, after any text selected there, on lines of its own, and
 * leaves the cursor after it, ready for the words about it.
 */
internal fun insertSelectionQuote(composer: TextFieldState, quote: String) {
    composer.edit {
        val at = selection.max
        val before = toString().substring(0, at)
        val lead = when {
            before.isEmpty() || before.endsWith("\n\n") -> ""
            before.endsWith("\n") -> "\n"
            else -> "\n\n"
        }
        val block = lead + quote
        replace(at, at, block)
        selection = TextRange(at + block.length)
    }
}
