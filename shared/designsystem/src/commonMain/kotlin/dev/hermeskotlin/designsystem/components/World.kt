package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.moonDark
import kotlin.math.roundToInt

/**
 * The twelve small worlds that stand for chats, bots, rooms and jobs, each with its own [colour] and ground, told apart
 * at 20dp. [of] gives the same one for the same name every time.
 */
enum class LunaWorld(internal val picture: String, val colour: Color) {
    Ariel("world_ariel", Color(0xFF5FB7B0)),
    Callisto("world_callisto", Color(0xFF55504C)),
    Charon("world_charon", Color(0xFFC98B6B)),
    Dione("world_dione", Color(0xFF4F78D8)),
    Enceladus("world_enceladus", Color(0xFFE4EDF6)),
    Europa("world_europa", Color(0xFFE8D9BC)),
    Ganymede("world_ganymede", Color(0xFF86B973)),
    Iapetus("world_iapetus", Color(0xFFB9A48C)),
    Io("world_io", Color(0xFFF0C437)),
    Oberon("world_oberon", Color(0xFFE2707F)),
    Titan("world_titan", Color(0xFFF4973F)),
    Triton("world_triton", Color(0xFFB79AE0)),
    ;

    companion object {
        /** The world for [seed], such as a bot's name or a chat's id: always the same one, whatever the device. */
        fun of(seed: String): LunaWorld {
            return entries[(mixed(seed) % entries.size.toUInt()).toInt()]
        }

        /** The light [seed]'s world stands in: its own, a warmer or a colder one, so that two names on one world still differ. */
        internal fun lightOf(seed: String): Color? = WorldLights[(mixed(seed) / entries.size.toUInt() % WorldLights.size.toUInt()).toInt()]

        private fun mixed(seed: String): UInt {
            var hash = 0x811C9DC5u
            for (c in seed) hash = (hash xor c.code.toUInt()) * 0x01000193u
            // The low bits alone favour short names that differ in one letter.
            return hash xor (hash shr 15)
        }
    }
}

/** The lights a world can stand in, multiplied over its picture; null leaves it as it is. */
private val WorldLights = listOf(null, Color(0xFFFFD2A0), Color(0xFFB4CCFF))

/** The state a [World] wears at its lower right: a [PhaseMark]'s amount and tone. */
class WorldMark(val lit: Float, val tone: PhaseTone)

/**
 * A [world] as an avatar, [size] across. [mark] hangs a small moon at its lower right, in a gap cut out of the world, so
 * it stands clear on any ground. Decorative unless it has a [contentDescription].
 */
@Composable
fun World(
    world: LunaWorld,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    mark: WorldMark? = null,
    contentDescription: String? = null,
    light: Color? = null,
) {
    val picture = rememberLunaPicture(world.picture, size)
    val ink = mark?.tone?.color() ?: Color.Transparent
    val dark = Theme[colors][moonDark]
    Canvas(
        modifier
            .size(size)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            // The gap round the mark is cut out of the picture, which needs a layer of its own.
            .then(if (mark != null) Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen, clip = false) else Modifier),
    ) {
        drawWorld(world, picture, light)
        if (mark != null) {
            val r = this.size.minDimension * MARK_SIZE / 2
            val at = Offset(this.size.width - r * 0.86f, this.size.height - r * 0.86f)
            drawCircle(Color.Black, radius = r + (this.size.minDimension * MARK_GAP).coerceAtLeast(1.5.dp.toPx()), center = at, blendMode = BlendMode.Clear)
            drawCircle(dark, radius = r, center = at)
            drawPath(Path().apply { phase(mark.lit.coerceIn(0f, 1f), at, r) }, ink)
            drawCircle(ink.copy(alpha = ink.alpha * 0.5f), radius = r, center = at, style = androidx.compose.ui.graphics.drawscope.Stroke(0.75.dp.toPx()))
        }
    }
}

/** The [World] for [seed] ([LunaWorld.of]). */
@Composable
fun World(seed: String, modifier: Modifier = Modifier, size: Dp = 44.dp, mark: WorldMark? = null, contentDescription: String? = null) =
    World(LunaWorld.of(seed), modifier, size, mark, contentDescription, LunaWorld.lightOf(seed))

internal fun DrawScope.drawWorld(world: LunaWorld, picture: ImageBitmap?, light: Color? = null) {
    if (picture != null) {
        drawImage(
            picture, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            colorFilter = light?.let { ColorFilter.tint(it, BlendMode.Modulate) }, filterQuality = FilterQuality.Medium,
        )
        return
    }
    // No picture to be had: a lit ball in the world's colour.
    val r = size.minDimension / 2
    drawCircle(
        Brush.radialGradient(
            0f to lerp(world.colour, Color.White, 0.45f), 0.5f to world.colour, 1f to lerp(world.colour, Color.Black, 0.72f),
            center = Offset(center.x - r * 0.35f, center.y - r * 0.4f), radius = r * 1.7f,
        ),
        radius = r,
    )
}

/** A mark's size, and the gap round it, of the world's. */
private const val MARK_SIZE = 0.36f
private const val MARK_GAP = 0.055f
