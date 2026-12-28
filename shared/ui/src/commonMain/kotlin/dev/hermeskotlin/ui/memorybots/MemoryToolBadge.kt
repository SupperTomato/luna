package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.memorybots.MemoryToolOutcome
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

/** Runs `/<name> <arg>` in the open chat; provided by the chat screen, null elsewhere (previews, rooms). */
val LocalMemoryBotsCommand = staticCompositionLocalOf<((String, String) -> Unit)?> { null }

/** What a memory tool call came to, in words and as the small moon before them. */
private class OutcomeLook(val words: String, val ink: Color, val lit: Float, val tone: PhaseTone = PhaseTone.Quiet)

/**
 * Under a memory tool call in a chat: what it came to. Saved (with how full the file is), waiting for the user (with
 * Approve, after a yes, which runs `/memory approve <id>` in this chat), not saved as the memory is full, or refused by a
 * guard. Nothing for other tools.
 */
@Composable
fun MemoryToolOutcomeLine(toolName: String, output: String?) {
    if (toolName != "memory" || output.isNullOrBlank()) return
    val outcome = remember(output) {
        val json = runCatching { HermesJson.parseToJsonElement(output.trim()) as? JsonObject }.getOrNull()
        MemoryToolOutcome.of(toolName, json)
    } ?: return
    val run = LocalMemoryBotsCommand.current
    var asking by remember { mutableStateOf(false) }
    var approved by rememberSaveable(output) { mutableStateOf(false) }
    val quiet = Theme[colors][textTertiary]
    val look = when (outcome) {
        is MemoryToolOutcome.Saved ->
            OutcomeLook(outcome.usage?.let { stringResource(Res.string.moon_people_tool_saved, it) } ?: stringResource(Res.string.mbots_tool_saved), quiet, 1f, PhaseTone.Lit)
        is MemoryToolOutcome.Waiting ->
            if (approved) OutcomeLook(stringResource(Res.string.mbots_tool_approve_sent), quiet, 0.5f, PhaseTone.Working)
            else OutcomeLook(stringResource(Res.string.mbots_tool_waiting), Theme[colors][eclipse], 1f, PhaseTone.NeedsYou)
        is MemoryToolOutcome.Full -> OutcomeLook(stringResource(Res.string.mbots_tool_full), Theme[colors][danger], 0f)
        is MemoryToolOutcome.Blocked -> OutcomeLook(stringResource(Res.string.mbots_tool_blocked, outcome.message.take(120)), quiet, 0f)
    }
    val approvable = outcome is MemoryToolOutcome.Waiting && run != null && !approved
    Row(
        Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = if (approvable) Alignment.CenterVertically else Alignment.Top,
    ) {
        // Without a key beside them the words may take several lines, and the moon keeps to the first.
        PhaseMark(look.lit, Modifier.padding(top = if (approvable) 0.dp else 4.dp), size = 10.dp, tone = look.tone)
        Text(look.words, style = Theme[typography][caption], color = look.ink, modifier = Modifier.weight(1f, fill = false))
        if (approvable) Button(stringResource(Res.string.mbots_pending_approve), onClick = { asking = true }, size = ButtonSize.Small, variant = ButtonVariant.Ghost)
    }
    if (outcome is MemoryToolOutcome.Waiting && run != null) {
        Dialog(
            visible = asking,
            onDismissRequest = { asking = false },
            title = stringResource(Res.string.mbots_pending_approve),
            message = stringResource(Res.string.mbots_tool_approve_detail, outcome.pendingId),
            actions = {
                Button(stringResource(Res.string.common_cancel), onClick = { asking = false }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                Button(stringResource(Res.string.mbots_pending_approve), onClick = {
                    asking = false
                    approved = true
                    run("memory", "approve ${outcome.pendingId}")
                }, size = ButtonSize.Small)
            },
        )
    }
}
