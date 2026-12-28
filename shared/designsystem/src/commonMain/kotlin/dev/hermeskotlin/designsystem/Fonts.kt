package dev.hermeskotlin.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/** Hanken Grotesk at 400, 500 and 600: every word that is read or tapped (licence: HANKEN-GROTESK-OFL.txt). */
internal expect val TextFace: FontFamily

/** IBM Plex Mono at 400 and 500, for commands, paths and code (licence: PLEX-MONO-OFL.txt). */
internal expect val CodeFace: FontFamily

/**
 * Newsreader in its display cut, light and upright, with a stronger weight and an italic: what a page or a prompt says
 * first (licence: NEWSREADER-OFL.txt). Never for controls, nor under 17sp, where its hairlines thin out.
 */
internal expect val DisplayFace: FontFamily

/**
 * This style at the phone's own text size, but no larger than [most]: for display words, which are large already and
 * would break inside a word at the largest sizes.
 */
@Composable
fun TextStyle.atMost(most: Dp): TextStyle {
    val cap = with(LocalDensity.current) { most.toSp() }
    if (!fontSize.isSp || fontSize.value <= cap.value) return this
    val part = cap.value / fontSize.value
    return copy(fontSize = cap, lineHeight = if (lineHeight.isSp) (lineHeight.value * part).sp else lineHeight)
}
