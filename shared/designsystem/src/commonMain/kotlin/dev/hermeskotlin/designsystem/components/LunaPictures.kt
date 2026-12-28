package dev.hermeskotlin.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize

/**
 * One of the pictures Luna ships with (res/drawable-nodpi, also on the desktop's classpath): the Moon in its phases by
 * night and by day, an eclipse, the lunar limb and the twelve worlds. Decoded once and kept while something shows it.
 * Null where it can't be read (a test without native graphics): what asks for one draws a plain disc instead.
 *
 * The Moon's pictures are lit from NASA's public Lunar Reconnaissance Orbiter colour and elevation maps (Scientific
 * Visualization Studio, "CGI Moon Kit"); the worlds are Luna's own.
 */
@Composable
internal expect fun rememberLunaPicture(name: String): ImageBitmap?

/** [rememberLunaPicture] made [size] across once, so that a small moon or world in a list is sharp and quick to draw. */
@Composable
internal fun rememberLunaPicture(name: String, size: Dp): ImageBitmap? {
    val whole = rememberLunaPicture(name) ?: return null
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(1)
    return remember(whole, px) { whole.shrunkTo(px) }
}

/** This square picture at [px] across, halved as often as it takes first: one long step down would skip pixels. */
internal fun ImageBitmap.shrunkTo(px: Int): ImageBitmap {
    var from = this
    while (from.width > px) from = from.drawnAt(maxOf(px, (from.width + 1) / 2))
    return from
}

private fun ImageBitmap.drawnAt(px: Int): ImageBitmap {
    val out = ImageBitmap(px, px)
    Canvas(out).drawImageRect(this, dstSize = IntSize(px, px), paint = Paint().apply { filterQuality = FilterQuality.Low })
    return out
}
