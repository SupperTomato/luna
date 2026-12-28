package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Eraser
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.StickyNote
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phonetools4.AgentBoard
import dev.hermeskotlin.core.phonetools4.AgentBoardStore
import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/*
 * Round 4, phonetools4 on the Phone tools page: the agent's board [R4-1-18] and the anti-theft tools [R4-1-27]
 * (AntiTheftSettings.kt). PhoneTools3Settings.kt calls these with one line each (title, detail, icon, the rows on a
 * tool's page).
 */

internal fun phoneTools4TitleRes(tool: PhoneTool): StringResource? = when (tool) {
    PhoneTool.Board -> Res.string.ptl4_tool_board
    in dev.hermeskotlin.core.phonetools4.THEFT_TOOLS -> theftTitle(tool)
    else -> null
}

internal fun phoneTools4DetailRes(tool: PhoneTool): StringResource? = when (tool) {
    PhoneTool.Board -> Res.string.ptl4_tool_board_detail
    in dev.hermeskotlin.core.phonetools4.THEFT_TOOLS -> theftDetail(tool)
    else -> null
}

internal fun phoneTools4Icon(tool: PhoneTool): ImageVector? = when (tool) {
    PhoneTool.Board -> Glyphs.StickyNote
    in dev.hermeskotlin.core.phonetools4.THEFT_TOOLS -> theftIcon(tool)
    else -> null
}

/** On a phonetools4 tool's page, once it's on. */
@Composable
internal fun PhoneTools4ToolRows(tool: PhoneTool, settings: AppSettings, onSettings: ((AppSettings) -> AppSettings) -> Unit) {
    when (tool) {
        PhoneTool.Board -> BoardRows()
        // The anti-theft tools: the way to Settings › Phone › Anti-theft (AntiTheftSettings.kt).
        else -> AntiTheftToolRows(tool)
    }
}

/** What's on the board now, how to place its widget, and Clear. Nothing without the phone's board (desktop, previews). */
@Composable
private fun BoardRows() {
    val store = remember { runCatching { org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<AgentBoardStore>() }.getOrNull() }
    val board by (store?.value ?: remember { MutableStateFlow(AgentBoard()) }).collectAsState()
    BoardRowsView(board, onClear = store?.let { s -> { s.clear() } })
}

/** Stateless, for previews and snapshots: [onClear] null draws no Clear. */
@Composable
internal fun BoardRowsView(board: AgentBoard, onClear: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (onClear != null) {
            val said = if (board.isEmpty) stringResource(Res.string.ptl4_board_empty_row) else stringResource(Res.string.ptl4_board_lines, board.lines.size)
            Text(said, style = lunaRowWords, color = Theme[colors][text])
        }
        LunaCaption(stringResource(Res.string.ptl4_board_widget_note))
    }
    if (onClear != null && !board.isEmpty) {
        Divider()
        ActionRow(stringResource(Res.string.ptl4_board_clear), Glyphs.Eraser) { onClear() }
    }
}
