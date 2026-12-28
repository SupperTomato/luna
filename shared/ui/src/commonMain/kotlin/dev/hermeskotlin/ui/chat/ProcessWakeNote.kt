package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.BackgroundProcess
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * On a running process Hermes will come back to by itself: started with `notify_on_complete` (it carries on when the
 * process ends) or `watch_patterns` (when its output matches). A quiet chat with one of these will resume on its own,
 * so there's no need to nudge it.
 */
@Composable
internal fun ProcessWakeNote(process: BackgroundProcess) {
    if (!process.wakesHermes) return
    val patterns = process.watchPatterns.filter { it.isNotBlank() }
    val words = when {
        patterns.isNotEmpty() && process.notifyOnComplete ->
            stringResource(Res.string.port2_process_wakes_on_match_or_end, patterns.joinToString(", ") { "“$it”" })
        patterns.isNotEmpty() -> stringResource(Res.string.port2_process_wakes_on_match, patterns.joinToString(", ") { "“$it”" })
        else -> stringResource(Res.string.port2_process_wakes_on_end)
    }
    val style = Theme[typography][caption]
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // Level with the first line, whatever the text size.
        UnstyledIcon(
            Glyphs.AlarmClock, contentDescription = null, tint = Theme[colors][textTertiary],
            modifier = Modifier.padding(top = ((style.lineHeightDp() - GLYPH) / 2).coerceAtLeast(0.dp)).size(GLYPH),
        )
        Text(words, style = style, color = Theme[colors][textSecondary], maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

private val GLYPH = 14.dp
