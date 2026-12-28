package dev.hermeskotlin.ui.workspace

import androidx.compose.foundation.Indication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.sectionInk
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.settings.groupNameStyle
import dev.hermeskotlin.ui.settings.rememberLunaPress

/** What a row standing on the page shows when it's touched: a wash under a finger, a mouse's hover and the keyboard's ring along [shape]. */
@Composable
internal fun rowPress(shape: Shape): Indication =
    if (LocalDesktopLayout.current) rememberHoverIndication(Theme[colors][text], shape) else rememberLunaPress()

/**
 * A quiet key that takes only its words' room: they stand on the page's line, at its start or its end, where a [Button]'s
 * own sides would set them in from it. What lights up under a finger reaches past them.
 */
@Composable
internal fun WordKey(
    words: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    Button(
        words, onClick, modifier.wordsAlone(ButtonSize.Small.horizontalPadding),
        variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = enabled, loading = loading, leadingIcon = icon,
    )
}

/**
 * The words that throw something away, in the danger's colour, at the end of what they are about. They only open the
 * question that says what will be lost.
 */
@Composable
internal fun DangerWords(words: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    Box(
        modifier
            .wordsAlone(ButtonSize.Small.horizontalPadding)
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .handCursor(enabled)
            .clickable(interactionSource = null, indication = rowPress(shape), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = ButtonSize.Small.horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            words, style = Theme[typography][label].copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),
            color = Theme[colors][if (enabled) danger else textMuted],
        )
    }
}

/** Lays a key out without the [side] it keeps clear on either side of its words. */
private fun Modifier.wordsAlone(side: Dp): Modifier = layout { measurable, constraints ->
    val room = side.roundToPx()
    val key = measurable.measure(constraints.offset(horizontal = room * 2))
    layout((key.width - room * 2).coerceAtLeast(0), key.height) { key.placeRelative(-room, 0) }
}

/**
 * The name of a part of a page in the serif, with how many there are of it ([count]), and at the line's [end] what can be
 * done with all of them; that goes under the name where the two don't fit side by side.
 */
@Composable
internal fun PartName(words: String, modifier: Modifier = Modifier, count: Int? = null, end: (@Composable () -> Unit)? = null) {
    val name = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(words, style = groupNameStyle, color = sectionInk, modifier = Modifier.weight(1f, fill = false).alignByBaseline().semantics { heading() })
            if (count != null) Text("$count", style = Theme[typography][caption], color = Theme[colors][textMuted], singleLine = true, modifier = Modifier.alignByBaseline())
        }
    }
    if (end == null) Box(modifier.fillMaxWidth()) { name() } else Beside(name, end, modifier.fillMaxWidth())
}
