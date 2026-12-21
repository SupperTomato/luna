package dev.hermeskotlin.ui.replyviews5

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.chat.ToolActivity

/**
 * What a tool call's timeline row shows under its title, beside the title itself (chat/ToolTimeline.kt calls this):
 * a running call's live progress, and the pictures it is looking at or made.
 */
@Composable
internal fun ToolRowExtras5(tool: ToolActivity) {
    ToolProgressLine5(tool)
    ToolImageStrip5(tool)
}
