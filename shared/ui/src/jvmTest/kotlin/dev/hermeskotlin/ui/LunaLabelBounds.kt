package dev.hermeskotlin.ui

import androidx.compose.ui.text.TextLayoutResult

/**
 * Skia can report the entire offered row width as the paragraph width even for a short,
 * fully visible label. Inspect the laid-out lines, not that box. Allow one physical pixel
 * for Compose's integer sizing, but no lost characters, baselines or ellipsized lines.
 */
internal fun TextLayoutResult.truncatesLunaLabel(): Boolean {
    if (lineCount == 0) return layoutInput.text.isNotEmpty()
    if (didOverflowHeight || getLineEnd(lineCount - 1) < layoutInput.text.length) return true
    return (0 until lineCount).any { line ->
        isLineEllipsized(line) || getLineBottom(line) > size.height + 1f ||
            getLineRight(line) - getLineLeft(line) > size.width + 1f
    }
}
