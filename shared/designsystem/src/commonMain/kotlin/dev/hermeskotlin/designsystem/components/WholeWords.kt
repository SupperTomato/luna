package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Sets a title in its own [most] size where it fits, and smaller, down to [least], where it would be cut short or a word of
 * it would break over two lines. [TextAutoSize.StepBased] does only the first: to it a broken word is one that fits, so a
 * long one, as German and French have them, was split wherever the line ended.
 */
class WholeWords(private val least: TextUnit, private val most: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        fun fits(size: Float): Boolean = !performLayout(constraints, text, size.sp).falls()
        if (fits(most.value)) return most
        // Between a size that doesn't fit and the one it can't go under, half a step at a time.
        var under = minOf(least.value, most.value)
        var over = most.value
        while (over - under > STEP) {
            val between = (under + over) / 2
            if (fits(between)) under = between else over = between
        }
        return under.sp
    }

    override fun equals(other: Any?): Boolean = other is WholeWords && other.least == least && other.most == most

    override fun hashCode(): Int = 31 * least.hashCode() + most.hashCode()
}

/** A title in [this] style that keeps its words whole, set no smaller than [least]. */
fun TextStyle.wholeWords(least: TextUnit = 18.sp): WholeWords = WholeWords(minOf(least.value, fontSize.value).sp, fontSize)

/** Whether something of the text is missing, or a word of it goes on on the next line. */
private fun TextLayoutResult.falls(): Boolean =
    hasVisualOverflow || (0 until lineCount).any { isLineEllipsized(it) } || breaksAWord()

internal fun TextLayoutResult.breaksAWord(): Boolean {
    val words = layoutInput.text.text
    return (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        end in 1 until words.length && words[end - 1].holdsOn() && words[end].holdsOn()
    }
}

/** A letter or figure of a script that puts spaces between its words. Chinese and Japanese may go on anywhere. */
private fun Char.holdsOn(): Boolean = isLetterOrDigit() && code < CJK

private const val CJK = 0x2E80
private const val STEP = 0.5f
