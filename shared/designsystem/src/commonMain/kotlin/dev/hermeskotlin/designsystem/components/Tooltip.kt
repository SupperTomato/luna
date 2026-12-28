package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.typography

/**
 * [text] in a small label by [content] while the mouse rests on it, as desktop apps name their icon buttons.
 * Where nothing hovers (a phone), [content] alone. [modifier] is the wrapper's, the node its parent lays out.
 */
@Composable
expect fun Tooltip(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit)

/** The label a [Tooltip] shows: opaque, as it lands on whatever is by the button; a long one wraps. */
@Composable
internal fun TooltipLabel(text: String) {
    val shape = RoundedCornerShape(Theme[radii][radiusXSmall])
    Text(
        text,
        style = Theme[typography][caption],
        color = Theme[colors][textColor],
        modifier = Modifier
            .widthIn(max = 320.dp)
            .glass(shape, panelFill(), floating = true)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
