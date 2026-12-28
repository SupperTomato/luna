package dev.hermeskotlin.designsystem

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

// The same .ttf files as the Android resources, on the desktop classpath (see the build file).

internal actual val TextFace = FontFamily(
    Font("hanken_regular.ttf", FontWeight.Normal),
    Font("hanken_medium.ttf", FontWeight.Medium),
    Font("hanken_semibold.ttf", FontWeight.SemiBold),
)

internal actual val CodeFace = FontFamily(
    Font("plex_mono_regular.ttf", FontWeight.Normal),
    Font("plex_mono_medium.ttf", FontWeight.Medium),
)

internal actual val DisplayFace = FontFamily(
    Font("newsreader_display.ttf", FontWeight.Normal),
    Font("newsreader_display_strong.ttf", FontWeight.SemiBold),
    Font("newsreader_italic.ttf", FontWeight.Normal, FontStyle.Italic),
)
