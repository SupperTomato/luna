package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.LunaTints
import dev.hermeskotlin.designsystem.icons.duotone

/** The sizes a [TintedIcon] comes in, each with its glyph's size. */
enum class TintedIconSize(val size: Dp, val glyph: Dp) {
    /** Beside a line of small text. */
    Small(24.dp, 20.dp),

    /** Brief items. */
    Medium(28.dp, 23.dp),

    /** Settings rows. */
    Row(30.dp, 26.dp),

    /** Lists with a line of detail, a page's lead row. */
    Large(42.dp, 30.dp),

    /** One that stands alone over its words. */
    Tile(44.dp, 34.dp),
}

/**
 * The symbol of a kind of thing, in two tones and on nothing at all: its line in moonlight over its own area at a fifth
 * of the strength. All the app's symbols are one light, whatever category [tint] (`Theme[colors][tintMint]`) they carry;
 * a [tint] that isn't one of the seven means something (danger, success, what waits for the user) and is kept. For a
 * person, a bot or a thing with a name of its own, [seed] draws its [World] instead.
 */
@Composable
fun TintedIcon(
    icon: ImageVector?,
    tint: Color,
    modifier: Modifier = Modifier,
    size: TintedIconSize = TintedIconSize.Row,
    seed: String? = null,
    contentDescription: String? = null,
) {
    when {
        icon != null -> Box(modifier.size(size.size), contentAlignment = Alignment.Center) {
            val ink = if (tint in LunaTints.values) Theme[colors][accentText] else tint
            UnstyledIcon(icon.duotone(), contentDescription = contentDescription, tint = ink, modifier = Modifier.size(size.glyph))
        }
        seed != null -> World(seed, modifier, size = size.size, contentDescription = contentDescription)
    }
}

/**
 * The soft fill and the ink a [tint] gives something told apart by colour, a chart's label or a kind of value, at night
 * or by day. Worked out in OKLCH, so each keeps its hue: at night a dark fill with a trace of the tint and the ink in the
 * tint itself, a little calmer; by day a paper fill with the tint deepened for the ink. Any other colour works too: a
 * deep accent is lifted until it shows at night, and one with no hue (E Ink's black) is given none. [ink] and [paper]
 * are kept for callers; the mix no longer needs them.
 */
@Suppress("UNUSED_PARAMETER")
fun tintedIconColors(tint: Color, night: Boolean, ink: Color, paper: Color): Pair<Color, Color> {
    val t = LunaOklch.of(tint)
    return if (night) {
        // Yellows go brown when darkened: their fill sits a step lighter.
        val fill = LunaOklch(if (t.isWarmYellow()) 0.32f else 0.30f, minOf(t.c * 0.34f, 0.032f), t.h)
        fill.toColor() to LunaOklch(maxOf(t.l, 0.74f), t.c * 0.8f, t.h).toColor()
    } else {
        val fill = LunaOklch(0.95f, minOf(t.c * 0.3f, 0.03f), t.h)
        fill.toColor() to LunaOklch(minOf(t.l, 0.42f), minOf(t.c, 0.1f), t.h).toColor()
    }
}
