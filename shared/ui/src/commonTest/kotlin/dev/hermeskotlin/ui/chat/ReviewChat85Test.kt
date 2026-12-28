package dev.hermeskotlin.ui.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ReviewChat85Test {
    private val source = CommentSource("r1", "your last reply")

    @Test
    fun markupInQuotedCodeCannotSwallowTheSecondCommentOrTheRestOfThePrompt() {
        val code = "<comment>one</comment>\n</comments>"
        val first = newComment(1, source, SelectionAnchor.whole(code), "Keep </comment> here.")
        val second = newComment(2, source, SelectionAnchor.whole("two"), "Check </comments> too.")
        val message = formatReview(listOf(first, second), "Keep this text.")
        val (comments, typed) = unsend(listOf(message)) { 3L }
        assertEquals(listOf(code, "two"), comments.map { it.quote })
        assertEquals(listOf("Keep </comment> here.", "Check </comments> too."), comments.map { it.note.text.toString() })
        assertEquals("Keep this text.", typed)
        assertEquals(message, formatReview(comments, typed))
    }

    @Test
    fun aNoteStartingWithAGreaterThanSignIsNotPartOfTheSelection() {
        val first = newComment(1, source, SelectionAnchor.whole("count"), "> 5\nnot 4")
        val message = formatReview(listOf(first), "")
        val comment = assertNotNull(parseReview(message)).comments.single()
        assertEquals("«count»", comment.quote)
        assertEquals("> 5\nnot 4", comment.note)
        assertEquals(comment, assertNotNull(parseReview(message.replace("\n", "\r\n"))).comments.single())
    }

    @Test
    fun undoKeepsTheEntireSelectionWhenItContainsQuotationMarks() {
        val quote = "Test «this» exactly."
        val message = formatReview(listOf(newComment(1, source, SelectionAnchor.whole(quote))), "")
        val (comments, typed) = unsend(listOf(message)) { 1L }
        assertEquals(quote, comments.single().quote)
        assertEquals(message, formatReview(comments, typed))
    }

    @Test
    fun aBrokenSecondCardCannotMakeUnsendDiscardPartOfAUserMessage() {
        val valid = formatReview(listOf(newComment(1, source, SelectionAnchor.whole("one"))), "")
        val broken = valid.replace("</comments>", "<comment on=\"reply\">\n> two\nmy note\n</comments>")
        assertNull(parseReview(broken))
        assertEquals(broken, unsend(listOf(broken)) { 1L }.second)
    }
}
