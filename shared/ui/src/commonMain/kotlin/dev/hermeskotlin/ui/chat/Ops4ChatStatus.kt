package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.surfaceElevated
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide

/**
 * Round 4's status items over a chat, in ChatScreen's top column: while a reply runs, its step count
 * (Ops4IterationMeter.kt), and the scheduled jobs the chat made (Ops4ChatJobsChip.kt). No wrapper of its own: each
 * emits a node only when it has something to show, so the column's spacing is untouched otherwise.
 */
@Composable
internal fun Ops4ChatStatus(state: ChatState) {
    Ops4IterationMeter(state)
    Ops4ChatJobsChip(state)
}

/**
 * Either of them: a small [moon] that shows how it stands and the same in a few words. It has a pane of its own only
 * because the transcript scrolls under it. A tap opens the rest, which [label] names for a screen reader.
 */
@Composable
internal fun Ops4StatusLine(
    words: String,
    label: String,
    onClick: () -> Unit,
    ink: Color = Theme[colors][textSecondary],
    moon: @Composable () -> Unit,
) {
    Row(
        Modifier
            .padding(horizontal = PageCardSide)
            .glass(RoundedCornerShape(Theme[radii][radiusMedium]), Theme[colors][surfaceElevated], floating = true)
            .handCursor()
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        moon()
        Text(words, style = Theme[typography][caption], color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
