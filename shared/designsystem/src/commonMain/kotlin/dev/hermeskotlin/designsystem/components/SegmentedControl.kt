package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.highlight
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.lift
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography

/**
 * Equal-width options in a soft track; the picked one stands on a pane that slides to it, a step brighter with the light
 * along its top (paper on a contact shadow by day), its label in the text colour and semibold, the others in the quieter
 * secondary text. Each option is a full-height touch target, with an optional [optionIcon] before its label.
 */
@Composable
fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    optionLabel: (T) -> String,
    modifier: Modifier = Modifier,
    optionIcon: (T) -> ImageVector? = { null },
    /** A count beside the label, quieter, such as how many each tab holds. */
    optionBadge: (T) -> String? = { null },
    /** Off, the options are dimmed and say so to accessibility services, and a tap does nothing. */
    enabled: Boolean = true,
) {
    val look = segmentLook(controlColors(), enabled)
    val shade = Theme[colors][lift]
    val light = Theme[colors][highlight]
    val most = Theme[radii][radiusMedium]
    val thumbShape = ControlKeyShape(most, inset = THUMB_GAP)
    val badges = LocalDensity.current.fontScale <= 1.3f
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val still = LocalLunaMotion.current == false
    val picked = options.indexOf(selected)
    // Slides to the next pick, and simply appears where nothing was picked before. Read only while drawing.
    val slot = key(picked >= 0, options.size) {
        animateFloatAsState(picked.toFloat(), if (still) snap() else spring(stiffness = SLIDE_STIFFNESS), label = "segment")
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .height(IntrinsicSize.Min)
            // The track is drawn 3dp in from the touch area's top and bottom, and the thumb 3dp inside the track all round.
            .drawBehind {
                val inset = TRACK_INSET.toPx()
                val gap = THUMB_GAP.toPx()
                val track = Size(size.width, size.height - inset * 2)
                val corner = controlCorner(track.height, most.toPx())
                drawFramed(look.track, look.trackEdge, Offset(0f, inset), track, corner)
                if (picked >= 0) {
                    val room = track.width - gap * 2
                    val at = Offset(gap + segmentStart(slot.value, options.size, room, rtl), inset + gap)
                    val thumb = Size(room / options.size, track.height - gap * 2)
                    val inner = (corner - gap).coerceAtLeast(0f)
                    drawRoundRect(shade, topLeft = at + Offset(0f, 1.dp.toPx()), size = thumb, cornerRadius = CornerRadius(inner))
                    drawFramed(look.thumb, look.thumbEdge, at, thumb, inner)
                    drawTopLight(light, at, thumb.width, inset = inner * 0.8f)
                }
            }
            .padding(horizontal = THUMB_GAP)
            // Left and Right step to the next option that way on the desktop, as a radio group's arrows do.
            .then(
                if (LocalDesktopLayout.current && enabled) {
                    Modifier.onPreviewKeyEvent { event ->
                        val step = when {
                            event.type != KeyEventType.KeyDown -> 0
                            event.key == Key.DirectionRight -> segmentStep(towardRight = true, rtl)
                            event.key == Key.DirectionLeft -> segmentStep(towardRight = false, rtl)
                            else -> 0
                        }
                        val next = options.getOrNull(picked + step)
                        (step != 0 && next != null).also { if (it) onSelect(next!!) }
                    }
                } else Modifier,
            )
            .selectableGroup(),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val interaction = remember { MutableInteractionSource() }
            val press = remember { ControlPress() }
            val ink = if (isSelected) look.picked else look.other
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .handCursor(enabled && !isSelected)
                    .selectable(selected = isSelected, enabled = enabled, interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = { onSelect(option) }),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(vertical = TRACK_INSET + THUMB_GAP)
                        .clip(thumbShape)
                        .indication(interaction, rememberControlIndication(press, ink, ring = Theme[colors][accent], thumbShape))
                        .pressedFace(press, ink)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    optionIcon(option)?.let { UnstyledIcon(it, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp)) }
                    Text(
                        optionLabel(option),
                        style = Theme[typography][label].copy(fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
                        color = ink,
                        // Large text wraps to a second line rather than cutting the label off; the track grows.
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    // A large font leaves the label too little room beside it, and the count is extra.
                    optionBadge(option)?.takeIf { badges }?.let {
                        Text(
                            it,
                            style = Theme[typography][caption],
                            color = if (isSelected) Theme[colors][textTertiary] else Theme[colors][textMuted],
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** How far the track lies inside the touch area, above and below. */
private val TRACK_INSET = 3.dp

/** How far the thumb lies inside its track, on every side. */
private val THUMB_GAP = 3.dp

private const val SLIDE_STIFFNESS = 900f

/** How much of an option's ink is left while the control is off. */
private const val OFF_OPTION = 0.5f

/** A rounded body, with a hairline just inside its edge in a look that outlines things. */
private fun DrawScope.drawFramed(fill: Color, edge: Color, topLeft: Offset, size: Size, corner: Float) {
    val hair = 1.dp.toPx()
    drawRoundRect(fill, topLeft = topLeft, size = size, cornerRadius = CornerRadius(corner))
    if (edge.alpha == 0f) return
    drawRoundRect(
        edge,
        topLeft = topLeft + Offset(hair / 2, hair / 2),
        size = Size(size.width - hair, size.height - hair),
        cornerRadius = CornerRadius((corner - hair / 2).coerceAtLeast(0f)),
        style = Stroke(hair),
    )
}

/** Where the thumb of the option at [slot] (a fraction while it slides) starts in [width] shared by [count]; mirrored when [rtl]. */
internal fun segmentStart(slot: Float, count: Int, width: Float, rtl: Boolean): Float =
    width / count * (if (rtl) count - 1 - slot else slot)

/** Which way through the options an arrow key goes: toward the one it points at, so the other way when they run [rtl]. */
internal fun segmentStep(towardRight: Boolean, rtl: Boolean): Int = if (towardRight != rtl) 1 else -1

/** What a [SegmentedControl] is drawn in: its [track], the [thumb], the edge of each if any, and the labels [picked] and [other]. */
@Immutable
internal class SegmentLook(val track: Color, val trackEdge: Color, val thumb: Color, val thumbEdge: Color, val picked: Color, val other: Color)

/** The look of a segmented control, [enabled] or off, in the colours [c]. */
internal fun segmentLook(c: ControlColors, enabled: Boolean): SegmentLook {
    // Laid on a raised step, so the pick is never dimmer than the options beside it.
    val thumb = c.thumb.compositeOver(c.surface3)
    // Its label takes whichever ink reads on it: E Ink's pick is black, in a look whose words are black too.
    val face = thumb.compositeOver(c.surface2.compositeOver(c.surface.compositeOver(c.ground)))
    val ink = controlInk(face, c.text, c.onInverse)
    return SegmentLook(
        track = c.surface2,
        trackEdge = c.outline,
        thumb = thumb,
        thumbEdge = c.outline,
        picked = if (enabled) ink else ink.fade(OFF_OPTION),
        other = if (enabled) c.text2 else c.text2.fade(OFF_OPTION),
    )
}
