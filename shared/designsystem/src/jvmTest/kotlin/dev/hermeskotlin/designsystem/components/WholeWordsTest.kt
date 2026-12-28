package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A title keeps its words whole: set smaller where one is wider than the page, and in its full size everywhere else. */
@OptIn(ExperimentalTestApi::class)
class WholeWordsTest {
    private val title = TextStyle(fontSize = 44.sp, lineHeight = 50.sp)

    private fun set(words: String, wide: Int, lines: Int = 2, check: (TextLayoutResult) -> Unit) = runComposeUiTest {
        var laid: TextLayoutResult? = null
        setContent {
            BasicText(
                words, Modifier.width(wide.dp), title, onTextLayout = { laid = it }, overflow = TextOverflow.Ellipsis,
                maxLines = lines, autoSize = title.wholeWords(least = 12.sp),
            )
        }
        waitForIdle()
        check(requireNotNull(laid))
    }

    @Test
    fun aLongWordIsSetSmallerInsteadOfBroken() {
        for (words in listOf("Statistiques", "Benachrichtigungen", "Wiederherstellungspunkte verwalten")) set(words, wide = 220) {
            assertFalse(it.breaksAWord(), "$words, ${it.lineCount} lines at ${it.layoutInput.style.fontSize}")
            assertFalse(it.hasVisualOverflow, words)
            assertTrue(it.layoutInput.style.fontSize.value in 12f..<44f, "${it.layoutInput.style.fontSize}")
        }
    }

    @Test
    fun whatFitsKeepsItsSizeAndMayWrapBetweenWords() {
        set("Today", wide = 320) { assertEquals(44f, it.layoutInput.style.fontSize.value) }
        set("Where is your Hermes?", wide = 320) {
            assertEquals(44f, it.layoutInput.style.fontSize.value)
            assertEquals(2, it.lineCount)
        }
    }

    /** Chinese has no spaces to break at, and goes on on the next line wherever the first ends. */
    @Test
    fun chineseMayWrapAnywhere() = set("\u8fd9\u662f\u4e00\u4e2a\u5f88\u957f\u7684\u6807\u9898", wide = 100, lines = 12) {
        assertEquals(44f, it.layoutInput.style.fontSize.value)
        assertTrue(it.lineCount > 1, "${it.lineCount}")
    }
}
