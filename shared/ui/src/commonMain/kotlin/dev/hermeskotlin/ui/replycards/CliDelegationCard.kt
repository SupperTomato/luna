package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.replycards.CliDelegation
import dev.hermeskotlin.core.uicards4.UiTone
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.LocalReplyMarkdownWords
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.chat.formatDuration
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

/** How much of the prompt shows once the card is open: all of any but one a program wrote. */
private const val PROMPT_LINES = 40

/**
 * A terminal call that ran `claude -p …` or `codex exec …`, as a "delegated to Claude Code / Codex" card in its tool
 * row: the prompt it was given and the CLI's own final answer (its JSON result parsed), folded to a few lines. The raw
 * terminal output stays in the row's details. Not the gateway's background-process cards (live process output).
 */
@Composable
internal fun CliDelegationCard(tool: ToolActivity) {
    if (!CliDelegation.isTerminalTool(tool.name)) return
    val run = remember(tool.input) { runCatching { CliDelegation.classify(tool.input) }.getOrNull() } ?: return
    val outcome = remember(run.cli, tool.output) { if (tool.running) null else runCatching { CliDelegation.outcome(run.cli, tool.output) }.getOrNull() }
    var open by rememberSaveable(tool.id) { mutableStateOf(false) }
    val state = LocalReplyMarkdownWords.current.let { if (open) it.expanded else it.collapsed }
    val name = stringResource(if (run.cli == CliDelegation.Cli.ClaudeCode) Res.string.rcards_cli_claude else Res.string.rcards_cli_codex)
    val facts = listOfNotNull(
        run.model,
        outcome?.turns?.let { stringResource(Res.string.rcards_cli_turns, it) },
        outcome?.seconds?.let { formatDuration(it) },
        outcome?.costUsd?.let { dollars(it) },
    )
    Column(
        Modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button) { open = !open }
            .semantics { stateDescription = state }
            .padding(ReplyCardPadding)
            .foldsGently(),
        verticalArrangement = Arrangement.spacedBy(ReplyCardInnerGap),
    ) {
        CardHead(Glyphs.Bot, stringResource(Res.string.rcards_cli_delegated, name), detail = facts.joinToString(", "), end = { FoldChevron(open) })
        if (run.prompt.isNotEmpty()) {
            Column {
                CardQuiet(stringResource(Res.string.rcards_cli_prompt), color = Theme[colors][textTertiary])
                CardProse(run.prompt, lines = if (open) PROMPT_LINES else 3)
            }
        }
        if (tool.running) CardState(stringResource(Res.string.rcards_cli_running, name), UiTone.Info)
        else if (outcome != null) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (outcome.error || tool.failed) CardState(stringResource(Res.string.rcards_cli_failed), UiTone.Bad)
                        else CardQuiet(stringResource(Res.string.rcards_cli_answer), color = Theme[colors][textTertiary])
                    }
                    CopyButton(outcome.answer)
                }
                if (open) MarkdownText(outcome.answer) else CardProse(outcome.answer, lines = 4)
            }
        }
    }
}

/** What it cost, to the cent. */
internal fun dollars(amount: Double): String {
    val cents = (amount * 100).roundToLong()
    return if (cents == 0L && amount > 0) "<$0.01" else "$" + "${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
}
