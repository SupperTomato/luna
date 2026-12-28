package dev.hermeskotlin.ui.pet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.pet.PetState
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.limb
import dev.hermeskotlin.designsystem.scrim
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A pet as Luna keeps one: a small world of its own, [size] across and always the same one for the same [slug], with the
 * night over its middle and the pet standing in it, drawn in moonlight ([pet], given the light to draw it in). [mark] is
 * the small moon at its lower right, for what the chat is doing.
 */
@Composable
internal fun PetWorld(slug: String, size: Dp, modifier: Modifier = Modifier, mark: WorldMark? = null, pet: DrawScope.(light: ColorFilter) -> Unit) {
    val night = Theme[colors][scrim].copy(alpha = 1f)
    val glow = Theme[colors][limb]
    val light = remember(glow) { moonlit(glow) }
    val moon = size * MARK_SIZE
    // The gap round the mark is cut out of the world, which takes a layer of its own.
    Box(modifier.size(size).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        World(slug, size = size)
        Canvas(Modifier.matchParentSize()) {
            // Dark where the pet stands, and gone before the rim, which keeps the world's own colour round it.
            drawCircle(Brush.radialGradient(0f to night.fade(0.84f), 0.62f to night.fade(0.74f), 0.92f to night.copy(alpha = 0f)))
            pet(light)
            if (mark != null) {
                val r = moon.toPx() / 2
                drawCircle(Color.Black, radius = r + MARK_GAP.toPx(), center = Offset(this.size.width - r, this.size.height - r), blendMode = BlendMode.Clear)
            }
        }
        if (mark != null) PhaseMark(mark.lit, Modifier.align(Alignment.BottomEnd), size = moon, tone = mark.tone)
    }
}

/** [part] of [picture] in the middle of the world, as large as it can be with its corners still on it. */
internal fun DrawScope.drawPet(picture: ImageBitmap, light: ColorFilter, from: IntOffset = IntOffset.Zero, part: IntSize = IntSize(picture.width, picture.height)) {
    val aspect = part.width.toFloat() / part.height
    val tall = size.minDimension / sqrt(1f + aspect * aspect)
    val wide = tall * aspect
    drawImage(
        picture,
        srcOffset = from,
        srcSize = part,
        dstOffset = IntOffset(((size.width - wide) / 2).roundToInt(), ((size.height - tall) / 2).roundToInt()),
        dstSize = IntSize(wide.roundToInt(), tall.roundToInt()),
        colorFilter = light,
        filterQuality = FilterQuality.Medium,
    )
}

/**
 * Turns a picture to one [light], as bright as it was: its own drawing in the Moon's colour. The darkest of it keeps a third
 * of the light, or a black cat would be lost on the night side.
 */
private fun moonlit(light: Color): ColorFilter {
    fun channel(of: Float) = floatArrayOf(of * SHADED * 0.2126f, of * SHADED * 0.7152f, of * SHADED * 0.0722f, 0f, of * (1f - SHADED) * 255f)
    return ColorFilter.colorMatrix(ColorMatrix(channel(light.red) + channel(light.green) + channel(light.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

/** The moon a pet's world wears: half and cool while Hermes works, full and copper while it waits for the user. */
internal fun petMark(state: PetState): WorldMark? = when (state) {
    PetState.Run, PetState.Review -> WorldMark(0.5f, PhaseTone.Working)
    PetState.Waiting -> WorldMark(1f, PhaseTone.NeedsYou)
    PetState.Idle, PetState.Wave, PetState.Jump, PetState.Failed -> null
}

/** How much of a picture's own light and dark is kept. */
private const val SHADED = 0.66f

/** The mark's size, of the world's, and the gap cut round it. */
private const val MARK_SIZE = 0.26f
private val MARK_GAP = 2.dp
