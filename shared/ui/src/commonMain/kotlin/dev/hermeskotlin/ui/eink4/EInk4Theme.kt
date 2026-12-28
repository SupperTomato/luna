package dev.hermeskotlin.ui.eink4

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.EInk4Palette
import dev.hermeskotlin.designsystem.components.LocalGlow
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.components.LocalLunaSky
import dev.hermeskotlin.designsystem.components.LunaSky

/** The E Ink look is on: what brings colours of its own, as a world's picture does, is drawn in greys ([eInk4Grey]). */
val LocalEInk4 = staticCompositionLocalOf { false }

/**
 * What the E Ink look changes beyond its colours (those come through the appearance theme): Luna's decorative motion
 * stops (stars, the moon's ring, shimmers), the glow and the sky's washes go, pictures lose their tints ([LocalEInk4]),
 * and layout sizes are drawn a little smaller while text keeps its size ([EInk4Palette.SPACING]). [density] is the
 * window's own; the text size setting still applies. Nothing when the look is off, so the app is exactly as it was.
 */
fun eInk4Locals(settings: AppSettings, density: Density): Array<ProvidedValue<*>> {
    if (!settings.eInk4.enabled) return emptyArray()
    return arrayOf(
        LocalEInk4 provides true,
        LocalLunaMotion provides false,
        LocalGlow provides false,
        LocalLunaSky provides LunaSky(stars = false, glow = false, realMoon = settings.lunaRealMoon),
        LocalDensity provides eInk4Density(density, settings.textSize.scale),
    )
}

/** [density] with layout sizes at [EInk4Palette.SPACING] and text at [textScale] of the window's own size. */
fun eInk4Density(density: Density, textScale: Float): Density =
    Density(density.density * EInk4Palette.SPACING, density.fontScale * textScale / EInk4Palette.SPACING)

/**
 * Draws what this is on in greys while the E Ink look is on, and as it is otherwise: worlds and state moons keep their
 * light and shade, which such a screen shows, and lose the tints it can only dither.
 */
@Composable
internal fun Modifier.eInk4Grey(): Modifier {
    if (!LocalEInk4.current) return this
    val grey = remember { Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) } }
    return drawWithContent {
        // A list that reaches past the page's margin is drawn past this node's own sides.
        val past = PAST_SIDES.toPx()
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(-past, 0f, size.width + past, size.height), grey)
            drawContent()
            canvas.restore()
        }
    }
}

private val PAST_SIDES = 32.dp
