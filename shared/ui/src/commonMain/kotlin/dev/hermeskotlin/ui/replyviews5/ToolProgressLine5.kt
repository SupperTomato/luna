package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.replyviews5.ToolProgress5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.replycards.CardCaption
import dev.hermeskotlin.ui.replycards.CardQuiet
import dev.hermeskotlin.ui.replycards.CardRowsWidth
import dev.hermeskotlin.ui.replycards.CardShareLine
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The chat's latest `tool.progress` per running call ([dev.hermeskotlin.core.chat.ChatState.toolProgress5]), provided
 * where the chat draws its replies. Read only by a running call's row, so a frame redraws that row alone.
 */
internal val LocalToolProgress5 = compositionLocalOf<Map<String, ToolProgress5>> { emptyMap() }

/**
 * A running call's progress, as its MCP server reports it: the server's own status line, and over a thin line the part
 * that is done when the server gave a total. Updated in place; gone once the call ends.
 */
@Composable
internal fun ToolProgressLine5(tool: ToolActivity, modifier: Modifier = Modifier) {
    if (!tool.running) return
    val progress = LocalToolProgress5.current[tool.id] ?: return
    ToolProgressView5(progress, modifier)
}

/** The words on the line, the figure at its end, and the line itself in the light of what is under way. */
@Composable
internal fun ToolProgressView5(progress: ToolProgress5, modifier: Modifier = Modifier) {
    val percent = progress.percent
    val spoken = percent?.let { stringResource(Res.string.rv5_progress, it) }
    Column(modifier.widthIn(max = CardRowsWidth).fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CardQuiet(progress.message.orEmpty(), Modifier.weight(1f).alignByBaseline(), lines = 1)
            if (percent != null) CardCaption("$percent%", Modifier.alignByBaseline(), color = Theme[colors][textSecondary], lines = 1)
        }
        if (percent != null) {
            CardShareLine(
                percent / 100f,
                Modifier.semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(percent / 100f, 0f..1f)
                    if (spoken != null) contentDescription = spoken
                },
                color = Theme[colors][earthshine],
            )
        }
    }
}
