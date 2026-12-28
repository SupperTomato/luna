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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography

/**
 * A suggested next step under a reply ("Add to calendar"): a soft 38dp key in the text colour with its symbol in two
 * tones, in a full-height touch target.
 */
@Composable
fun SuggestionChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val interaction = remember { MutableInteractionSource() }
    val ink = Theme[colors][textColor]
    val shape = ControlKeyShape(Theme[radii][radiusMedium])
    Box(
        modifier
            .heightIn(min = MinTouchTarget)
            .handCursor()
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 38.dp)
                .clip(shape)
                .background(pressFill(interaction, rest = Theme[colors][surface2]))
                .indication(interaction, rememberHoverIndication(ink, shape))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) UnstyledIcon(icon.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(19.dp))
            Text(text, style = Theme[typography][label].copy(fontSize = 14.5.sp, lineHeight = 20.sp), color = ink, singleLine = true)
        }
    }
}

/**
 * A small 24dp marker ("Gateway", "Paid", "Android") in the secondary text colour on a soft ground; [gold] for the one
 * that is news ("Current", "Live"), with a lit moon before it unless it has an [icon] of its own. Not clickable.
 */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier, gold: Boolean = false, icon: ImageVector? = null) {
    val ink = Theme[colors][if (gold) accentText else textSecondary]
    Row(
        modifier
            .heightIn(min = 24.dp)
            .background(Theme[colors][surface2], RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) UnstyledIcon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
        else if (gold) PhaseMark(1f, size = 7.dp)
        Text(text, style = Theme[typography][label].copy(fontSize = 13.sp, lineHeight = 16.sp), color = ink, singleLine = true)
    }
}

/**
 * How many things wait: in the copper of what needs the user, unless [tone] says it is only news. 18dp tall, at least
 * round, its figures in whichever ink reads on it.
 */
@Composable
fun Badge(count: Int, modifier: Modifier = Modifier, tone: PhaseTone = PhaseTone.NeedsYou) {
    val fill = tone.color()
    Box(
        modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .background(fill, CircleShape)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            style = Theme[typography][label].copy(fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            color = controlInk(fill, BadgeInk, Color.White),
            singleLine = true,
        )
    }
}

/** The dark of an eclipse, for the figures on its copper. */
private val BadgeInk = Color(0xFF1D0C05)
