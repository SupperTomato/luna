package dev.hermeskotlin.ui.chat

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.em
import dev.hermeskotlin.core.sessions.SessionTotals
import kotlin.test.Test
import kotlin.test.assertEquals

class UsageSheetTest {
    @Test
    fun theSentenceSaysWhatWentInAndOutAndTheRestOnlyWhereTheModelUsedAny() {
        assertEquals(listOf(1_000L, 200L), tokenFacts(SessionTotals(inputTokens = 1_000, outputTokens = 200)).map { it.second })
        assertEquals(
            listOf(1_000L, 200L, 512L),
            tokenFacts(SessionTotals(inputTokens = 1_000, outputTokens = 200, reasoningTokens = 0, cacheReadTokens = 512, cacheWriteTokens = null)).map { it.second },
        )
        val all = SessionTotals(inputTokens = 1, outputTokens = 2, reasoningTokens = 3, cacheReadTokens = 4, cacheWriteTokens = 5)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), tokenFacts(all).map { it.second })
        assertEquals(5, tokenFacts(all).map { it.first }.distinct().size, "each of them has words of its own")
    }

    @Test
    fun aRowFromBeforeTheCountersSaysThatNothingWasCounted() {
        assertEquals(listOf(0L, 0L), tokenFacts(SessionTotals()).map { it.second })
    }

    @Test
    fun centsStandBackOnlyBehindWholeDollars() {
        val back = SpanStyle(fontSize = 0.5.em)
        val dollars = costFigure(114.68, back)
        assertEquals("$114.68", dollars.text)
        assertEquals(listOf(AnnotatedString.Range(back, 4, 7)), dollars.spanStyles)
        for ((amount, words) in listOf(0.86 to "$0.86", 0.004 to "<$0.01", 0.0 to "$0.00")) {
            val figure = costFigure(amount, back)
            assertEquals(words, figure.text)
            assertEquals(emptyList(), figure.spanStyles)
        }
    }
}
