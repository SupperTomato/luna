package dev.hermeskotlin.designsystem

import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composeunstyled.theme.ColorScheme
import com.composeunstyled.theme.buildThemeV2

// Body text sits a hair tighter than the default, as the design's -0.003em does.
// Content: every string takes its base direction from its own first strong character, so Arabic reads
// right to left — ordered and start-aligned — while English sentences are untouched.
private val baseText = TextStyle(fontFamily = TextFace, letterSpacing = (-0.003).em, textDirection = TextDirection.Content)

/** Dark with true black backgrounds, for OLED screens. */
val PureBlack = ColorScheme("pure_black")

/**
 * The app theme in moonlight, the accent Luna comes with. Light/dark follow the system unless a [ColorScheme] is passed:
 * `HermesTheme(ColorScheme.Dark) { ... }`, [PureBlack], or Luna's [MoonlightNight] and [MoonlightDawn].
 * [hermesTheme] gives it in another accent. The colors are in ThemeColors.kt, MoonlightColors.kt and DarkStyles.kt.
 */
val HermesTheme = buildHermesTheme(AccentPalette.Moonlight)

private val accentThemes = AccentPalette.all.associateWith { if (it == AccentPalette.Moonlight) HermesTheme else buildHermesTheme(it) }

/** Themes built for a custom or system accent, by its name (the colour's hex), built once each. */
private val customAccentThemes = mutableMapOf<String, com.composeunstyled.theme.ThemeComposableV2>()

/** The app theme with the [accent] picked in Settings: a preset's, or one built for a custom colour. */
fun hermesTheme(accent: AccentPalette) = accentThemes[accent]
    ?: customAccentThemes.getOrPut(accent.name) { buildHermesTheme(accent) }

internal fun buildHermesTheme(palette: AccentPalette, look: HermesLook = HermesLook.Default) = buildThemeV2 {
    name = "HermesTheme" + palette.name.takeIf { palette != AccentPalette.Moonlight }.orEmpty() + look.key.takeIf { it.isNotEmpty() }?.let { "-$it" }.orEmpty()
    // The user's typeface, when there is one (HermesLook.kt); code keeps Plex Mono.
    val lookText = look.font?.let { baseText.copy(fontFamily = it) } ?: baseText
    colorSchemeTransitionSpec = tween(180)

    properties[radii] = mapOf(
        radiusXSmall to 7.dp,
        radiusSmall to 12.dp,
        radiusMedium to 18.dp,
        radiusLarge to 26.dp,
        radiusXLarge to 30.dp,
        radiusSheet to 32.dp,
        radiusFull to 999.dp,
    )

    // Newsreader, light and close-set, for what a page or a prompt says first; Hanken Grotesk for the rest; Plex Mono for
    // code. A typeface the user picked replaces both of the first two, at a weight it surely has.
    val titles = lookText.copy(fontFamily = look.font ?: DisplayFace, fontWeight = FontWeight.Normal)
    properties[typography] = mapOf(
        display to titles.copy(fontSize = 43.sp, lineHeight = 46.sp, letterSpacing = (-0.024).em),
        pageTitle to titles.copy(fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.024).em),
        title to titles.copy(fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.021).em),
        prompt to titles.copy(fontSize = 27.sp, lineHeight = 33.sp, letterSpacing = (-0.02).em),
        heading to titles.copy(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.016).em),
        section to titles.copy(fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.014).em),
        wordmark to titles.copy(fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.035).em),
        body to lookText.copy(fontSize = 16.sp, lineHeight = 24.sp),
        bodySmall to lookText.copy(fontSize = 14.5.sp, lineHeight = 20.sp),
        label to lookText.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
        // Times and counts stand in columns, so their figures are all one width.
        caption to lookText.copy(fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
        code to TextStyle(fontFamily = CodeFace, fontSize = 13.5.sp, lineHeight = 20.sp, textDirection = TextDirection.Ltr),
        eyebrow to lookText.copy(fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    )

    // Selection keeps a stronger tint than accent soft, which is too faint behind selected text.
    colorScheme(ColorScheme.Light) {
        val light = lookColors(withLunaExtras(lightColors(palette.light), dark = false), look.light)
        properties[colors] = light
        defaultContentColor = light.getValue(text)
        defaultIndication = rememberHoverIndication(light.getValue(text), light.getValue(accent))
        defaultTextSelectionColors = TextSelectionColors(light.getValue(accent), light.getValue(accent).copy(alpha = 0.25f))
    }

    colorScheme(ColorScheme.Dark) {
        val dark = lookColors(withLunaExtras(darkColors(palette.dark), dark = true), look.dark)
        properties[colors] = dark
        defaultContentColor = dark.getValue(text)
        defaultIndication = rememberHoverIndication(dark.getValue(text), dark.getValue(accent))
        defaultTextSelectionColors = TextSelectionColors(dark.getValue(accentText), dark.getValue(accentText).copy(alpha = 0.35f))
    }

    // Moonlight, Ayu, Gruvbox, Olympus and the other dark styles (DarkStyles.kt).
    darkStyleSchemes(palette, look.dark)

    // Luna's light side.
    colorScheme(MoonlightDawn) {
        val dawn = lookColors(moonlightDawnColors(palette.dawn), look.light)
        properties[colors] = dawn
        defaultContentColor = dawn.getValue(text)
        defaultIndication = rememberHoverIndication(dawn.getValue(text), dawn.getValue(accent))
        defaultTextSelectionColors = TextSelectionColors(dawn.getValue(accentLow), dawn.getValue(accent).copy(alpha = 0.3f))
    }

    colorScheme(PureBlack) {
        val black = lookColors(withLunaExtras(pureBlackColors(palette.black), dark = true), look.dark)
        properties[colors] = black
        defaultContentColor = black.getValue(text)
        defaultIndication = rememberHoverIndication(black.getValue(text), black.getValue(accent))
        defaultTextSelectionColors = TextSelectionColors(black.getValue(accentText), black.getValue(accentText).copy(alpha = 0.35f))
    }

    defaultTextStyle = lookText.copy(fontSize = 16.sp, lineHeight = 24.sp)
}
