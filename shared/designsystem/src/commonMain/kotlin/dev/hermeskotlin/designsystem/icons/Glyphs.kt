package dev.hermeskotlin.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import kotlin.concurrent.Volatile

/**
 * Luna's symbols: one family, Phosphor, drawn at 24dp on its 256-unit grid (`Glyphs.Search`, `Glyphs.Bell`). Each is a
 * property of this object in Glyphs01.kt and on, built the first time it is asked for. A symbol that stands on its own
 * (a settings row, a menu place, a tool's mark) is drawn in two tones, by [duotone].
 */
object Glyphs

internal fun glyph(name: String, line: String, mirrored: Boolean = false): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = GRID, viewportHeight = GRID)
        .apply {
            if (mirrored) addGroup(scaleX = -1f, pivotX = GRID / 2, pivotY = GRID / 2)
            addPath(addPathNodes(line), fill = SolidColor(Color.Black))
            if (mirrored) clearGroup()
        }
        .build()

/** The two-tone symbols made so far. Replaced whole, never changed: two threads making one at once only make it twice. */
@Volatile
private var twoTone: Map<String, ImageVector> = emptyMap()

/**
 * This symbol in two tones: its line over its own area at a fifth of the strength, so that one tint gives it depth. The
 * same vector comes back for one that is all line, or that isn't one of [Glyphs].
 */
fun ImageVector.duotone(): ImageVector {
    val shade = glyphShade(name) ?: return this
    twoTone[name]?.let { return it }
    val line = root.firstOrNull { it is VectorPath } as? VectorPath
    // A mirrored one keeps its line in a group: it stays as it is.
    if (line == null || root.any { it is VectorGroup }) return this
    val made = ImageVector.Builder(name = name, defaultWidth = defaultWidth, defaultHeight = defaultHeight, viewportWidth = GRID, viewportHeight = GRID)
        .addPath(addPathNodes(shade), fill = SolidColor(Color.Black), fillAlpha = SHADE)
        .addPath(line.pathData, fill = SolidColor(Color.Black))
        .build()
    twoTone = twoTone + (name to made)
    return made
}

/** How strong a two-tone symbol's area is beside its line. */
private const val SHADE = 0.22f
private const val GRID = 256f
