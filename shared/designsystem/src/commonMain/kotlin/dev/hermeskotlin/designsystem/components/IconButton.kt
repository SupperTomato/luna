package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.UnstyledButton
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary

/**
 * An icon-only button for toolbars and rows: a round 48dp touch target ([MinTouchTarget]) with a 42dp press circle
 * and the glyph in the secondary text colour, bare unless it is given a fill.
 * [contentDescription] is required for accessibility.
 */
@Composable
fun IconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Theme[colors][textSecondary],
    /** Fill behind the icon; transparent for toolbar use, the accent for a primary action like Send. */
    containerColor: Color = Color.Transparent,
    iconSize: Dp = 22.dp,
) {
    val size = MinTouchTarget
    val desktop = LocalDesktopLayout.current
    // A desktop's toolbar button is a tighter key with a smaller glyph, as its 36dp size suits; a phone's is round.
    val shape = if (desktop) ControlKeyShape(Theme[radii][radiusMedium]) else PressCircle
    val glyph = if (desktop && iconSize == 22.dp) 20.dp else iconSize
    val filled = containerColor.alpha > 0f
    // Off, a filled one turns neutral with a quiet glyph, as Button does; a bare glyph only fades.
    val fill = if (filled && !enabled) Theme[colors][surface3] else containerColor
    val ink = when {
        enabled -> tint
        filled -> Theme[colors][textTertiary]
        else -> tint.fade(OFF_GLYPH)
    }
    val press = remember { ControlPress() }
    val button = @Composable { outer: Modifier ->
        UnstyledButton(
            onClick = onClick,
            enabled = enabled,
            modifier = outer
                .handCursor(enabled)
                .size(size)
                .settlesWith(press)
                .clip(shape)
                .background(fill)
                .pressedFace(press, ink),
            // On a filled button the focus ring is in the icon's color, which shows on the fill.
            indication = rememberControlIndication(press, ink, ring = if (filled) ink else Theme[colors][accent], shape),
        ) {
            UnstyledIcon(icon, contentDescription = contentDescription, tint = ink, modifier = Modifier.size(glyph))
        }
    }
    // On the desktop the button names itself on hover, as there's no long-press to ask. The caller's modifier
    // goes on the outermost node, so an align or weight still reaches the parent.
    if (LocalDesktopLayout.current) Tooltip(contentDescription, modifier) { button(Modifier) } else button(modifier)
}

/** How much of a bare glyph is left while its button is off. */
private const val OFF_GLYPH = 0.45f

/** A phone icon button's press circle: 42dp inside its 48dp touch target, which stays whole for touch and semantics. */
private val PressCircle = GenericShape { size, _ ->
    val inset = size.minDimension * DISC_INSET
    addOval(Rect(inset, inset, size.width - inset, size.height - inset))
}

/** How far in from the touch target the disc lies, of its size. */
private const val DISC_INSET = 3f / 48f
