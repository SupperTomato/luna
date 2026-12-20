package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ReplyQuote5
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReplyQuote5SendTest {

    private val messages = listOf(
        ChatMessage.User("u1", "Plan the fixture.example trip", rowId = 10),
        ChatMessage.Assistant("a1", "Day one: the harbour walk.", reactionRowId = 11),
        ChatMessage.Assistant("a2", "Still writing", streaming = true),
        ChatMessage.User("u2", "Shorter please"),
    )

    @Test
    fun aStagedQuoteOfAStoredMessageGoesStructured() {
        val prefix = "> Day one: the harbour walk.\n\n"
        val quote = replyQuote5For("a1", prefix, prefix + "Why that first?", messages)!!
        assertEquals("assistant", quote.author)
        assertEquals(11L, quote.rowId)
        assertEquals(prefix, quote.pasted)
        assertEquals("Why that first?", quote.pastedBefore("Why that first?").removePrefix(prefix))
    }

    @Test
    fun itStaysPastedWhenItCantNameItsMessageOrTheRestIsACommand() {
        val prefix = "> Still writing\n\n"
        assertNull(replyQuote5For("a2", prefix, prefix + "ok", messages), "no stored row yet")
        assertNull(replyQuote5For("u2", "> Shorter please\n\n", "> Shorter please\n\nok", messages))
        assertNull(replyQuote5For("a1", "> Day one\n\n", "> Day one\n\n/btw what", messages))
        assertNull(replyQuote5For("a1", "> Day one\n\n", "edited the quote away", messages))
        assertNull(replyQuote5For("gone", "> x\n\n", "> x\n\nhi", messages))
    }

    @Test
    fun theHeaderFindsTheQuotedMessageByRowThenByWords() {
        val all = messages + ChatMessage.User("u3", "Why that first?", replyQuote = ReplyQuote5("assistant", "Day one: the harbour walk.", rowId = 11))
        assertEquals(1, replyQuote5Index(all, all.lastIndex, all.last().let { (it as ChatMessage.User).replyQuote!! }))
        assertEquals(0, replyQuote5Index(all, all.lastIndex, ReplyQuote5("user", "Plan the fixture.example", rowId = 999)))
        assertEquals(-1, replyQuote5Index(all, all.lastIndex, ReplyQuote5("user", "Never said", rowId = 999)))
    }
}
