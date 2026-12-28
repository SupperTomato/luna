package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesignWords
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography

/**
 * A short confirmation that floats over the screen: a small pane on the elevated surface, lifted, with an optional leading
 * [icon] in two tones and one optional action such as "Undo", on a soft key. The caller places it, shows one at a time and takes it away after a few seconds. Screen readers announce it.
 */
@Composable
fun Toast(
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    /** Shows ×, for a toast that stays until it's closed (as it must while a screen reader is on). */
    onDismiss: (() -> Unit)? = null,
    /** What a screen reader announces instead of [message], e.g. with the chat's name. */
    spokenMessage: String = message,
) {
    val on = Theme[colors][textColor]
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val key = RoundedCornerShape(Theme[radii][radiusSmall])
    Row(
        modifier
            .widthIn(max = 480.dp)
            .heightIn(min = 50.dp)
            .glass(shape, panelFill(), floating = true)
            // The action and × are full touch targets, which set the pill's height; the action pill sits 6dp from the end,
            // × at its own edge, and plain text keeps clear of it.
            .padding(start = if (icon != null) 14.dp else 18.dp, end = if (onDismiss != null) 0.dp else if (actionLabel != null) 7.dp else 18.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) UnstyledIcon(icon.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(22.dp))
        Text(
            message,
            style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium),
            color = on,
            // Fills a full-width toast, so the action sits at its end.
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
                .semantics { contentDescription = spokenMessage },
        )
        if (actionLabel != null) {
            // A 36dp key inset in the toast, inside a full-height touch target.
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .defaultMinSize(minHeight = MinTouchTarget)
                    .handCursor()
                    .clickable(interaction, indication = null, role = Role.Button, onClick = onAction),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(key)
                        .background(pressFill(interaction, rest = Theme[colors][surface2]))
                        .indication(interaction, rememberHoverIndication(on, key))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(actionLabel, style = Theme[typography][label].copy(fontWeight = FontWeight.SemiBold), color = on)
                }
            }
        }
        if (onDismiss != null) IconButton(Glyphs.X, contentDescription = LocalDesignWords.current.dismiss, onClick = onDismiss, tint = Theme[colors][textTertiary], iconSize = 16.dp)
    }
}
