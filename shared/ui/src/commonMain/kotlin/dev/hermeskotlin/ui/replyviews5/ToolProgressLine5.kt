package dev.hermeskotlin.ui.replyviews5

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.replyviews5.ToolProgress5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The chat's latest `tool.progress` per running call ([dev.hermeskotlin.core.chat.ChatState.toolProgress5]), provided
 * where the chat draws its replies. Read only by a running call's row, so a frame redraws that row alone.
 */
internal val LocalToolProgress5 = compositionLocalOf<Map<String, ToolProgress5>> { emptyMap() }

/**
 * A running call's progress, as its MCP server reports it: a thin bar with the percentage when the server gave a total,
 * and the server's own status line. Updated in place; gone once the call ends.
 */
@Composable
internal fun ToolProgressLine5(tool: ToolActivity, modifier: Modifier = Modifier) {
    if (!tool.running) return
    val progress = LocalToolProgress5.current[tool.id] ?: return
    ToolProgressView5(progress, modifier)
}

@Composable
internal fun ToolProgressView5(progress: ToolProgress5, modifier: Modifier = Modifier) {
    val percent = progress.percent
    val spoken = percent?.let { stringResource(Res.string.rv5_progress, it) }
    Column(modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (percent != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val track = RoundedCornerShape(Theme[radii][radiusFull])
                Box(
                    Modifier.weight(1f).height(3.dp).clip(track).background(Theme[colors][stroke], track)
                        .semantics {
                            progressBarRangeInfo = ProgressBarRangeInfo(percent / 100f, 0f..1f)
                            if (spoken != null) contentDescription = spoken
                        },
                ) {
                    Box(Modifier.fillMaxWidth(percent / 100f).height(3.dp).background(Theme[colors][accent], track))
                }
                Text("$percent%", style = Theme[typography][caption], color = Theme[colors][textSecondary], maxLines = 1)
            }
        }
        progress.message?.let { status ->
            Text(status, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
