package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.rooms.RoomTurn
import dev.hermeskotlin.core.rooms.RoomUsage
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.panelFill
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.earthshine
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.FaceMark
import dev.hermeskotlin.ui.bots.MarkedFace
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.chat.usd
import dev.hermeskotlin.ui.inbox.text
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * What `/status` found: where each member stands, its model and what its turns in this room have used. [lead] is the
 * member who takes a message that names nobody, by id, when the room has one. Shown while there are [rows].
 */
@Composable
internal fun RoomStatusSheet(rows: List<RoomMemberStatus>?, faces: BotFaces, lead: String?, onClose: () -> Unit) {
    // Kept while the sheet slides away, so that it doesn't empty first.
    var shown by remember { mutableStateOf(rows.orEmpty()) }
    if (rows != null) shown = rows
    LunaChatSheet(visible = rows != null, onDismiss = onClose) {
        LunaSheetTitle(stringResource(Res.string.rooms_status_title))
        Column(
            Modifier.weight(1f, fill = false).verticalScrollWithBar().padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            shown.forEach { row -> MemberStatus(row, faces, leads = lead != null && row.member.memberId == lead) }
        }
    }
}

@Composable
private fun MemberStatus(row: RoomMemberStatus, faces: BotFaces, leads: Boolean) {
    val bot = remember(row.member, faces) { faces.roomBot(row.member.profile ?: row.member.memberId) }
    val mark = when {
        row.waitingOnYou > 0 -> FaceMark.Attention
        row.turn == RoomTurn.Replying -> FaceMark.Active
        else -> null
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        MarkedFace(mark, ground = panelFill()) { RoomMemberFace(bot, faces, 40.dp) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.member.label,
                    modifier = Modifier.weight(1f, fill = false),
                    style = Theme[typography][body].copy(fontWeight = FontWeight.Medium),
                    color = Theme[colors][text],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (leads) Quiet(stringResource(Res.string.roomsbots_lead))
            }
            if (row.waitingOnYou > 0) Quiet(stringResource(Res.string.rooms_status_waiting_on_you), Theme[colors][eclipse])
            when (val turn = row.turn) {
                RoomTurn.Replying -> Quiet(stringResource(Res.string.rooms_status_replying), Theme[colors][earthshine])
                is RoomTurn.Queued -> Quiet(stringResource(Res.string.rooms_status_queued, turn.ahead), Theme[colors][textSecondary])
                RoomTurn.Idle -> Quiet(stringResource(Res.string.rooms_status_idle), Theme[colors][textSecondary])
            }
            // The model its newest turn ran, else the one its bot is set to.
            (row.usage?.model ?: bot.model)?.takeIf { it.isNotBlank() }?.let { Quiet(it) }
            val usage = row.usage
            when {
                row.usageLoading -> Quiet(stringResource(Res.string.rooms_status_reading))
                row.usageError != null -> Quiet(row.usageError.text())
                usage == null -> Quiet(stringResource(Res.string.rooms_status_no_turns))
                else -> {
                    Quiet(usedWords(usage))
                    row.contextEstimate?.let { Quiet(stringResource(Res.string.rooms_status_context, compactCount(it))) }
                }
            }
            row.lastTurn?.takeIf { it.failed }?.let { last ->
                Quiet(
                    stringResource(Res.string.rooms_status_last_failed, last.error ?: stringResource(Res.string.rooms_note_unknown_error)),
                    Theme[colors][danger],
                )
            }
        }
    }
}

/** The tokens and, where the gateway has a price for the model, the money a member's turns have used. */
@Composable
private fun usedWords(usage: RoomUsage): String {
    val tokens = stringResource(
        Res.string.moon_people_tokens,
        compactCount(usage.inputTokens),
        compactCount(usage.outputTokens),
        compactCount(usage.cacheReadTokens),
    )
    val cost = usage.costUsd?.let { amount ->
        if (usage.costIsEstimate) stringResource(Res.string.rooms_status_cost_estimate, usd(amount)) else usd(amount)
    }
    return listOfNotNull(tokens, cost).joinToString(", ")
}

@Composable
private fun Quiet(words: String, ink: Color = Theme[colors][textTertiary]) {
    Text(words, style = Theme[typography][bodySmall], color = ink)
}
