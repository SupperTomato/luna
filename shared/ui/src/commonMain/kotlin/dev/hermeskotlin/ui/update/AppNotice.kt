package dev.hermeskotlin.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.groupNameStyle
import org.jetbrains.compose.resources.stringResource

/**
 * Something the app itself has to say, over the chats or on a page about it: a version to get, a backup to bring over, a
 * word of thanks. A pane with what it is in the serif, what to know about it ([detail], then [more]), and its [keys], the
 * one it is for first. The [world] of a device stands before the words that are about one. [onDismiss] puts the pane away
 * from its corner.
 */
@Composable
internal fun AppNotice(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    world: String? = null,
    onDismiss: (() -> Unit)? = null,
    more: @Composable ColumnScope.() -> Unit = {},
    keys: @Composable () -> Unit,
) {
    // Its keys can all be gone, while a restart is under way: the stack then leaves no room for them.
    LunaStack(
        modifier.fillMaxWidth().glass(RoundedCornerShape(Theme[radii][radiusLarge])).padding(top = 14.dp, bottom = 12.dp),
        spacing = 12.dp,
    ) {
        Row(Modifier.padding(start = LunaRowInset, end = if (onDismiss == null) LunaRowInset else 0.dp)) {
            if (world != null) World(world, size = 42.dp)
            Column(Modifier.weight(1f).padding(start = if (world != null) 14.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = groupNameStyle, color = Theme[colors][textColor])
                if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                more()
            }
            if (onDismiss != null) {
                IconButton(
                    Glyphs.X,
                    contentDescription = stringResource(Res.string.common_not_now),
                    onClick = onDismiss,
                    // The cross is level with the first line; the rest of its target reaches into the pane's own margin.
                    modifier = Modifier.offset(y = 12.dp - MinTouchTarget / 2),
                    tint = Theme[colors][textTertiary],
                    iconSize = 16.dp,
                )
            }
        }
        FlowRow(
            Modifier.padding(horizontal = LunaRowInset),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) { keys() }
    }
}

/** A key of an [AppNotice]: a thumb's height on a phone, a mouse's on a desktop. */
@Composable
internal fun NoticeKey(
    text: String,
    onClick: () -> Unit,
    variant: ButtonVariant = ButtonVariant.Primary,
    loading: Boolean = false,
    accessibleLabel: String? = null,
) {
    Button(
        text,
        onClick = onClick,
        modifier = Modifier.heightIn(min = MinTouchTarget),
        variant = variant,
        size = if (LocalDesktopLayout.current) ButtonSize.Small else ButtonSize.Medium,
        loading = loading,
        accessibleLabel = accessibleLabel,
    )
}

/** How far a job has come, under the words that say it: a thin line, lit for the [percent] that's done. */
@Composable
internal fun DoneLine(percent: Int) {
    val done = percent.coerceIn(0, 100) / 100f
    val lit = Theme[colors][accent]
    val ahead = Theme[colors][strokeStrong]
    Box(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).height(2.dp).drawBehind {
            val y = size.height / 2
            val from = if (layoutDirection == LayoutDirection.Rtl) size.width else 0f
            val to = if (layoutDirection == LayoutDirection.Rtl) size.width * (1f - done) else size.width * done
            drawLine(ahead, Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
            if (done > 0f) drawLine(lit, Offset(from, y), Offset(to, y), size.height, StrokeCap.Round)
        },
    )
}
