package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.LocalDesktopLayout

/**
 * An on/off track, 52 by 32 on a phone, with a small moon for its thumb. Off: a quiet track and a thin crescent in its
 * ring. On: the moon is full. It is the lit part in either theme: at night it has the accent's light and gives some to a
 * track that stays dark, so that a page of switches isn't a page of bright bars; by day the track turns as dark as the
 * accent and the moon stands pale on it. It draws only; the row around it owns the click and semantics
 * (`Modifier.toggleable`), so the whole row is one touch target.
 */
@Composable
fun Switch(checked: Boolean, modifier: Modifier = Modifier) {
    // Read only while drawing: a switch turning over recomposes nothing.
    val on = animateFloatAsState(
        if (checked) 1f else 0f,
        if (LocalLunaMotion.current == false) snap() else spring(stiffness = SWITCH_STIFFNESS),
        label = "switch",
    )
    val c = controlColors()
    val trackOff = Theme[colors][switchTrackOff]
    val head = litStep(c.accent, c.accentHigh, Theme[colors][switchThumbOn], 0.85f)
    val thumbOff = Theme[colors][switchThumbOff]
    val other = Theme[colors][switchThumbOn]
    // Whichever of the two is the lighter one is the moon.
    val byDay = other.luminance() > c.accent.luminance()
    val moonTop = if (byDay) other else head
    val moonFoot = if (byDay) lerp(other, c.accent, DAY_SHADE) else c.accent
    val plains = if (byDay) c.accent else other
    // A desktop's switch is drawn to a mouse's scale, as desktop settings draw theirs; a phone's to a thumb's.
    val desktop = LocalDesktopLayout.current
    val face = remember { Path() }
    Box(
        modifier
            .size(width = if (desktop) 38.dp else 52.dp, height = if (desktop) 22.dp else 32.dp)
            .drawBehind {
                val t = on.value.coerceIn(0f, 1f)
                val end = size.height / 2
                val rtl = layoutDirection == LayoutDirection.Rtl
                val at = Offset(switchThumbCentre(t, size.width, end, rtl), end)
                drawRoundRect(trackOff, cornerRadius = CornerRadius(end))
                if (t > 0f && byDay) {
                    drawRoundRect(Brush.verticalGradient(listOf(head, c.accent)), cornerRadius = CornerRadius(end), alpha = t)
                } else if (t > 0f) {
                    drawRoundRect(c.accent, cornerRadius = CornerRadius(end), alpha = TRACK_WARM * t)
                    // The moon's own light on the track, strongest beside it.
                    drawRoundRect(
                        Brush.radialGradient(0f to c.accent, 1f to c.accent.copy(alpha = 0f), center = at, radius = size.width * GLOW_REACH),
                        cornerRadius = CornerRadius(end), alpha = GLOW * t,
                    )
                }
                if (c.outlined) {
                    val hair = 1.dp.toPx()
                    drawRoundRect(
                        c.strokeStrong,
                        topLeft = Offset(hair / 2, hair / 2), size = Size(size.width - hair, size.height - hair),
                        cornerRadius = CornerRadius(end - hair / 2), style = Stroke(hair),
                    )
                }
                val radius = end * (THUMB + (THUMB_FULL - THUMB) * t)
                val ring = end * THUMB_RING
                val top = lerp(thumbOff, moonTop, t)
                val foot = lerp(thumbOff, moonFoot, t)
                drawCircle(foot, radius = radius - ring / 2, center = at, style = Stroke(ring), alpha = RING_LIGHT + (1f - RING_LIGHT) * t)
                face.rewind()
                face.phase(CRESCENT + (1f - CRESCENT) * t, at, radius, waning = rtl)
                drawPath(face, Brush.verticalGradient(listOf(top, foot), startY = at.y - radius, endY = at.y + radius))
                // Its dark plains, soft and faint: what makes the disc the Moon.
                if (t > 0f) for ((x, y, r) in PLAINS) {
                    val spot = at + Offset(x, y) * radius
                    drawCircle(
                        Brush.radialGradient(0f to plains, 0.5f to plains.copy(alpha = 0.8f), 1f to plains.copy(alpha = 0f), center = spot, radius = radius * r),
                        radius = radius * r, center = spot, alpha = PLAIN * t,
                    )
                }
            },
    )
}

/** Where the thumb's centre is as the switch goes from off (0) to on (1): [end] in from the nearer end of a track [width] long. */
internal fun switchThumbCentre(on: Float, width: Float, end: Float, rtl: Boolean): Float {
    val x = end + (width - end * 2) * on
    return if (rtl) width - x else x
}

/** How much of the light is on the whole track once it is on, how much of it falls round the moon, and how far that goes. */
private const val TRACK_WARM = 0.1f
private const val GLOW = 0.34f
private const val GLOW_REACH = 0.62f

/** The moon's size, a little larger when it is full, and its ring's, of half the track's height, and how much of it is lit while the switch is off. */
private const val THUMB = 0.69f
private const val THUMB_FULL = 0.74f
private const val THUMB_RING = 0.08f
private const val CRESCENT = 0.26f

/** How much of its light the ring of a crescent has: the crescent is what is seen, the ring only rounds it off. */
private const val RING_LIGHT = 0.45f

/** How far the pale moon of the day darkens toward its foot. */
private const val DAY_SHADE = 0.12f

/**
 * The Moon's dark plains, as one sees them from the north: Procellarum, Imbrium, Serenity, Tranquillity, Crisium, Fecundity,
 * Nubium. Where each is and how large, of the moon's radius; and how dark they are. The south has none.
 */
private val PLAINS = listOf(
    Triple(-0.5f, 0.02f, 0.38f), Triple(-0.24f, -0.42f, 0.36f), Triple(0.2f, -0.36f, 0.27f), Triple(0.38f, -0.06f, 0.31f),
    Triple(0.7f, -0.28f, 0.14f), Triple(0.6f, 0.18f, 0.2f), Triple(-0.24f, 0.36f, 0.26f),
)
private const val PLAIN = 0.24f

private const val SWITCH_STIFFNESS = 900f
