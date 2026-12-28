package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.typography

/**
 * A filter toggle: a soft 36dp key; selected, it is lit, with dark words on it, so the pick shows on a screen without
 * colour too.
 * [count] follows the label in the accent's text colour, or in [countColor] when one is given (e.g. warning for what
 * needs the user) while unselected.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    countColor: Color = Theme[colors][accentText],
    /** A long press, such as for the chip's options; [onLongClickLabel] says what it does. Null: none. */
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    /** Selected, it is only a step stronger rather than lit, for a chip whose state isn't news (a changed sort). */
    neutral: Boolean = false,
) {
    val shape = ControlKeyShape(Theme[radii][radiusMedium])
    val look = chipLook(selected, neutral, controlColors())
    val interaction = remember { MutableInteractionSource() }
    val press = remember { ControlPress() }
    val desktop = LocalDesktopLayout.current
    // Drawn 36dp tall inside a full-height touch target; on the desktop 28dp, rows of them packed closer.
    Box(
        modifier
            .heightIn(min = if (desktop) 32.dp else MinTouchTarget)
            .handCursor()
            // A mouse has no long press to speak of: the right button opens the chip's options on the desktop.
            .then(
                if (onLongClick == null || !desktop) {
                    Modifier
                } else {
                    Modifier.pointerInput(onLongClick) {
                        awaitEachGesture {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                event.changes.forEach { it.consume() }
                                onLongClick()
                            }
                        }
                    }
                },
            )
            .then(
                if (onLongClick == null) {
                    Modifier.clickable(interaction, indication = null, role = Role.Tab, onClick = onClick)
                } else {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onLongClickLabel = onLongClickLabel,
                        onLongClick = onLongClick,
                        onClick = onClick,
                    )
                },
            )
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = if (desktop) 28.dp else 36.dp)
                .settlesWith(press)
                .clip(shape)
                .keyFace(look.fill, look.fill, shape, look.edge)
                .indication(interaction, rememberControlIndication(press, look.ink, ring = if (look.lit) look.ink else Theme[colors][accent], shape))
                .pressedFace(press, look.ink)
                .padding(horizontal = if (desktop) 11.dp else 14.dp, vertical = if (desktop) 3.dp else 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text,
                style = Theme[typography][label].copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                color = look.ink,
                singleLine = true,
            )
            if (count != null) {
                Text(
                    count.toString(),
                    // Figures of one width: a count that ticks over doesn't nudge the chips after it.
                    style = Theme[typography][label].copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    color = if (selected) look.ink else countColor,
                    singleLine = true,
                )
            }
        }
    }
}

/** What a [Chip] is drawn in: its [fill], the [ink] of its words, its [edge] in a look that has them, and whether it is [lit]. */
@Immutable
internal class ChipLook(val fill: Color, val ink: Color, val edge: Color, val lit: Boolean = false)

/** The look of a chip, [selected] or not, in the colours [c]; [neutral] picks it out by a step instead of the light. */
internal fun chipLook(selected: Boolean, neutral: Boolean, c: ControlColors): ChipLook = when {
    selected && !neutral -> ChipLook(c.accent, c.onAccent, Color.Transparent, lit = true)
    selected -> ChipLook(c.surface3, c.text, c.outline)
    else -> ChipLook(c.surface2, c.text2, c.outline)
}
