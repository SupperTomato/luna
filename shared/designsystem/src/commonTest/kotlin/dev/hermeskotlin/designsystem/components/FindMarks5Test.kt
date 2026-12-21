package dev.hermeskotlin.designsystem.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class FindMarks5Test {
    @Test
    fun theWordsAreFoundWhereverTheyAreIgnoringCase() {
        assertEquals(listOf(4..8, 22..26), findMarkRanges("The Apple tree and an apple", "apple"))
    }

    @Test
    fun wordsTogetherWinOverEachWord() {
        val text = "red apple, green apple"
        assertEquals(listOf(0..8), findMarkRanges(text, "red apple"))
        // Not together anywhere: each word of two characters or more, in order, without overlaps.
        assertEquals(listOf(4..8, 11..15, 17..21), findMarkRanges(text, "apple green x"))
    }

    @Test
    fun nothingForBlankWordsOrNoMatch() {
        assertTrue(findMarkRanges("anything", "  ").isEmpty())
        assertTrue(findMarkRanges("anything", "zebra").isEmpty())
        assertTrue(findMarkRanges("", "a").isEmpty())
    }

    @Test
    fun repeatedLettersDontOverlap() {
        assertEquals(listOf(0..1, 2..3), findMarkRanges("aaaaa", "aa"))
    }

    @Test
    fun theMessageFindIsOnGetsTheStrongMark() {
        val soft = Color(0x11000000)
        val strong = Color(0x55000000)
        val text = AnnotatedString("find me, then find me again")
        val marked = text.withFindMarks(FindMarks("find me"), soft, strong)
        assertEquals(listOf(soft, soft), marked.spanStyles.map { it.item.background })
        assertEquals(listOf(0 to 7, 14 to 21), marked.spanStyles.map { it.start to it.end })
        val onIt = text.withFindMarks(FindMarks("find me", strong = true), soft, strong)
        assertEquals(listOf(strong, strong), onIt.spanStyles.map { it.item.background })
        // The soft marks keep the text's own color; the strong one takes the ink asked for.
        assertEquals(listOf(Color.Unspecified, Color.Unspecified), marked.spanStyles.map { it.item.color })
        val ink = Color(0xFF101010)
        assertEquals(listOf(ink, ink), text.withFindMarks(FindMarks("find me", strong = true), soft, strong, ink).spanStyles.map { it.item.color })
        assertSame(text, text.withFindMarks(null, soft, strong))
        assertSame(text, text.withFindMarks(FindMarks("absent"), soft, strong))
    }
}
