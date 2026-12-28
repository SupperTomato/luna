package dev.hermeskotlin.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The Moon's light as the mark shows it, whatever accent the user picked. */
val LunaMarkLight = Color(0xFFF5EAD3)

/** For callers that light the surface behind the mark, not the mark itself. */
val LunaMarkGlow = LunaMarkLight

/*
 * The mark is a young Moon as one really sees it: a crescent bounded by a circle and half an ellipse, and the rest of the
 * disc drawn as a thin ring. Keep the paths the same as those of the launcher layers and the desktop's pictures
 * (desktopApp/icons/test_icons.py).
 */
internal const val LUNA_RING_PATH =
    "M43.5,24A19.5,19.5 0 1 1 4.5,24A19.5,19.5 0 1 1 43.5,24ZM41.2,24A17.2,17.2 0 1 0 6.8,24A17.2,17.2 0 1 0 41.2,24Z"
internal const val LUNA_CRESCENT_PATH =
    "M14.845,41.217A19.5,19.5 0 0 1 33.155,6.783A5.46,19.5 28 0 0 14.845,41.217Z"

/** Light from the upper left, as on the Moon in the app. */
private fun light(from: Color, to: Color) = Brush.linearGradient(0f to from, 1f to to, start = Offset(8f, 10f), end = Offset(30f, 40f))

private fun mark(name: String, crescent: Brush, ring: Brush) =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 48f, viewportHeight = 48f)
        .addMark(crescent, ring)
        .build()

private fun ImageVector.Builder.addMark(crescent: Brush, ring: Brush) =
    addPath(addPathNodes(LUNA_RING_PATH), fill = ring).addPath(addPathNodes(LUNA_CRESCENT_PATH), fill = crescent)

private val litNight = light(Color(0xFFFFFCF4), Color(0xFFE6D9BD))
private val ringNight = SolidColor(LunaMarkLight.copy(alpha = 0.42f))

/** The unframed mark for dark and light surfaces. Use [LunaCrescentMono] when tinting. */
val LunaCrescentNight: ImageVector by lazy { mark("LunaCrescentNight", litNight, ringNight) }
val LunaCrescentDawn: ImageVector by lazy { mark("LunaCrescentDawn", SolidColor(Color(0xFF1B1C20)), SolidColor(Color(0xFF1B1C20).copy(alpha = 0.40f))) }
val LunaCrescentMono: ImageVector by lazy { mark("LunaCrescentMono", SolidColor(Color.Black), SolidColor(Color.Black)) }

fun lunaCrescent(dark: Boolean): ImageVector = if (dark) LunaCrescentNight else LunaCrescentDawn

/** The mark on its black tile, where a picture of the Moon would be too small to tell. The caller supplies the clip shape. */
val LunaMark: ImageVector by lazy {
    ImageVector.Builder(name = "LunaMark", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 72f, viewportHeight = 72f)
        .addPath(addPathNodes("M0,0h72v72h-72z"), fill = SolidColor(Color.Black))
        .addGroup(translationX = 9.6f, translationY = 9.6f, scaleX = 1.1f, scaleY = 1.1f)
        .addMark(litNight, ringNight)
        .clearGroup()
        .build()
}
