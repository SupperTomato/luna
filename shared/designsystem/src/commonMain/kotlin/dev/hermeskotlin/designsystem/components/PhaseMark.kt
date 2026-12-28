package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.earthshine
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.moonDark
import dev.hermeskotlin.designsystem.success
import dev.hermeskotlin.designsystem.textMuted
import kotlin.math.abs

/**
 * What a [PhaseMark] is about: something new or picked ([Lit], moonlight), a job under way ([Working], earthshine),
 * something that waits for the user ([NeedsYou], the copper of an eclipse), a job that ended well where that is news
 * ([Good]), or nothing in particular ([Quiet]).
 */
enum class PhaseTone { Lit, Working, NeedsYou, Good, Quiet }

/** The colour a [PhaseTone] is drawn in, for the words beside its mark. */
@Composable
fun PhaseTone.color(): Color = when (this) {
    PhaseTone.Lit -> Theme[colors][accent]
    PhaseTone.Working -> Theme[colors][earthshine]
    PhaseTone.NeedsYou -> Theme[colors][eclipse]
    PhaseTone.Good -> Theme[colors][success]
    PhaseTone.Quiet -> Theme[colors][textMuted]
}

/**
 * Luna's one state mark, a small moon: dark for nothing yet or paused, part lit for how far a job has come (or how hard
 * a model thinks), full for unread or done. [lit] runs from 0 to 1. Its [tone] says what it is about; the shape carries
 * the amount, so it reads without colour too. [contentDescription] names it for a screen reader where the row beside it
 * doesn't already say it.
 */
@Composable
fun PhaseMark(
    lit: Float,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
    tone: PhaseTone = PhaseTone.Lit,
    contentDescription: String? = null,
) {
    val ink = tone.color()
    val dark = Theme[colors][moonDark]
    Spacer(
        modifier
            .size(size)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .drawWithCache {
                val r = this.size.minDimension / 2 - PHASE_RING.toPx() / 2
                val face = Path().apply { phase(lit.coerceIn(0f, 1f), Offset(this@drawWithCache.size.width / 2, this@drawWithCache.size.height / 2), r) }
                // An empty moon this large is a choice not taken, or a step not done: its ring is all there is to see of it.
                val ring = if (lit > 0.004f || size < EMPTY_SEEN) PHASE_RING_LIGHT else if (tone == PhaseTone.Quiet) 1f else PHASE_RING_EMPTY
                onDrawBehind { drawPhase(face, lit, ink, dark, r, ring) }
            },
    )
}

/** The dark disc in its fine ring, and [face], its lit part, over it. */
internal fun DrawScope.drawPhase(face: Path, lit: Float, ink: Color, dark: Color, radius: Float, ring: Float = PHASE_RING_LIGHT) {
    drawCircle(dark, radius = radius)
    drawCircle(ink.fade(ring), radius = radius, style = Stroke(PHASE_RING.toPx()))
    if (lit > 0.004f) drawPath(face, ink)
}

/**
 * The lit part of a moon of [radius] at [center], [lit] of its face: lit from the right while it waxes, from the left
 * when [waning]. The line between day and night on it is half an ellipse, as on the real one.
 */
internal fun Path.phase(lit: Float, center: Offset, radius: Float, waning: Boolean = false) {
    val limb = Rect(center, radius)
    if (lit >= 0.996f) {
        addOval(limb)
        return
    }
    if (lit <= 0.004f) return
    val half = abs(1f - 2f * lit) * radius
    val line = Rect(center.x - half, limb.top, center.x + half, limb.bottom)
    val side = if (waning) -1f else 1f
    // Down the lit limb, then back up the terminator: bulging toward the light on a crescent, away from it on a gibbous moon.
    arcTo(limb, -90f, 180f * side, true)
    arcTo(line, 90f, (if (lit < 0.5f) -180f else 180f) * side, false)
    close()
}

private val PHASE_RING = 1.dp
private const val PHASE_RING_LIGHT = 0.42f
private const val PHASE_RING_EMPTY = 0.62f
private val EMPTY_SEEN = 14.dp
