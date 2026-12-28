package dev.hermeskotlin.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentSoft
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.skyGlow

/**
 * The light behind the top of a screen. In Luna's own look ([lunaSky], when the scheme has a sky) it is the whole sky
 * ([skyBackground]). Elsewhere it is the one soft accent glow, brightest
 * near the top-left corner and gone by [HALO_REACH] down, however wide the screen. Every screen's ground carries one.
 */
@Composable
fun Modifier.halo(lunaSky: Boolean = true): Modifier {
    if (lunaSky && Theme[colors][skyGlow].alpha > 0f) return skyBackground()
    // Off, every screen's ground is one flat color.
    if (!LocalGlow.current || Theme[colors][background] == Color.Black) return this
    val glow = Theme[colors][accentSoft]
    return drawWithCache {
        val brush = softLight(glow, center = Offset(size.width * 0.15f, 0f), radius = minOf(size.width * 0.8f, HALO_REACH.toPx()))
        onDrawBehind { drawRect(brush) }
    }
}

/**
 * Light that thins out with no edge anywhere: [light] itself up to [from] of the [radius] (under the thing that shines),
 * and from there one smooth curve down to nothing. Every round glow is painted with it: two or three stops joined by
 * straight lines show as a ring on a black page.
 */
fun softLight(light: Color, center: Offset, radius: Float, from: Float = 0f): Brush = Brush.radialGradient(
    *Array(SOFT_STEPS + 1) { step ->
        val along = step / SOFT_STEPS.toFloat()
        val left = 1f - along
        (from + (1f - from) * along) to light.fade(left * left * left)
    },
    center = center,
    radius = radius,
)

private const val SOFT_STEPS = 16

private val HALO_REACH = 300.dp
