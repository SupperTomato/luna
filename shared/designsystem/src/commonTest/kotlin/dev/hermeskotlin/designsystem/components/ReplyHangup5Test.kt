package dev.hermeskotlin.designsystem.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class ReplyHangup5Test {
    @Test
    fun theGoodbyeMarkerIsNeverShown() {
        assertEquals("Bye, talk soon!", ReplyMarkdown.prepare("Bye, talk soon!\n::hangup").trim())
        assertFalse(ReplyMarkdown.prepare("Au revoir ! ::hangup").contains("::hangup"))
        assertFalse(ReplyMarkdown.prepare("Bye!\n\n::hangup{}").contains("::hangup"))
    }

    @Test
    fun itsStartIsHeldBackWhileTheReplyStreams() {
        for (piece in listOf("Bye!\n::", "Bye!\n::han", "Bye!\n::hangu")) assertEquals("Bye!\n", replyWithoutHangup5(piece), piece)
    }

    @Test
    fun codeAndOtherTextKeepItAsWritten() {
        val code = "Run this:\n```\n::hangup\n```"
        assertEquals(code, replyWithoutHangup5(code))
        assertEquals("a::hangup_later", replyWithoutHangup5("a::hangup_later"))
        assertEquals("See it::here", replyWithoutHangup5("See it::here"))
        val plain = "No markers at all."
        assertSame(plain, replyWithoutHangup5(plain))
    }
}
