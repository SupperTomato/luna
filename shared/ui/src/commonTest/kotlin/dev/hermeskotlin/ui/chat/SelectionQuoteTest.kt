package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Quote selected words of a reply (B4-3): a "> " block and a blank line, at the cursor, capped. */
class SelectionQuoteTest {

    @Test
    fun eachLineIsQuotedAndBlankLinesStayInTheQuote() {
        assertEquals("> First\n>\n> Second\n\n", selectionQuote("  First\r\n\r\nSecond  \n"))
        assertNull(selectionQuote(" \n\t"))
    }

    @Test
    fun aLongSelectionIsCutAtTheCap() {
        val quote = selectionQuote("a".repeat(SELECTION_QUOTE_MAX + 50))!!
        assertEquals("> " + "a".repeat(SELECTION_QUOTE_MAX) + "…\n\n", quote)
        // A pair cut in half would leave a lone surrogate.
        val emoji = selectionQuote("a".repeat(SELECTION_QUOTE_MAX - 1) + "😀")!!
        assertEquals("> " + "a".repeat(SELECTION_QUOTE_MAX - 1) + "…\n\n", emoji)
    }

    @Test
    fun theQuoteGoesAtTheCursorOnLinesOfItsOwn() {
        val composer = TextFieldState("Before after", TextRange(6))
        insertSelectionQuote(composer, "> x\n\n")
        assertEquals("Before\n\n> x\n\n after", composer.text.toString())
        assertEquals(TextRange(13), composer.selection)

        val empty = TextFieldState("")
        insertSelectionQuote(empty, "> x\n\n")
        assertEquals("> x\n\n", empty.text.toString())

        val newline = TextFieldState("Line\n", TextRange(5))
        insertSelectionQuote(newline, "> x\n\n")
        assertEquals("Line\n\n> x\n\n", newline.text.toString())
    }
}
