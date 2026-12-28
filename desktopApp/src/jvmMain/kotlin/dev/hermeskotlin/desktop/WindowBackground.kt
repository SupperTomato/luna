package dev.hermeskotlin.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.awt.Window
import javax.swing.RootPaneContainer

/**
 * Skia clears each frame to the window's own background, which the system's look and feel makes light grey. Where
 * the picture hasn't caught up with the window (the first frame, a window grown by a drag, one moved to another
 * screen) that grey shows as white strips on a dark theme. Giving the window the app's color makes the gap match
 * what's drawn there. The window's own panes are set too, since a look and feel may paint over a window's color.
 */
internal fun paintWindowBackground(window: Window, color: Color) {
    val paint = java.awt.Color(color.toArgb(), false)
    window.background = paint
    (window as? RootPaneContainer)?.let {
        it.rootPane.background = paint
        it.contentPane.background = paint
        it.layeredPane.background = paint
    }
}

/**
 * Keeps [window] painted in the theme's [color] ([paintWindowBackground]), again whenever the theme changes it. Set as
 * the content is composed rather than in a coroutine after it, so a window's first frame has it already.
 */
@Composable
internal fun KeepWindowGround(window: Window, color: Color) {
    DisposableEffect(window, color) {
        paintWindowBackground(window, color)
        onDispose {}
    }
}
