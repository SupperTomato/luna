package dev.hermeskotlin.ui.approvals3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.approvals3.Approvals3Requests
import dev.hermeskotlin.core.approvals3.EmergencyStopGatewayOps
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.chat.ApprovalChoice
import dev.hermeskotlin.core.chat.AttentionTracker
import dev.hermeskotlin.core.chat.InputAnswers
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.bots.NeedsYou
import dev.hermeskotlin.ui.bots.PeopleFace
import dev.hermeskotlin.ui.home.LunaGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.settings.rememberLunaPress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Under a Needs-you card for an approval: the command, its countdown, and Allow once and Deny right there (Allow once
 * through the same checks as in the chat: the fingerprint and the slider when they're on). The wider permissions stay in
 * the chat. Nothing for anything else, or when the request isn't one this phone can answer.
 */
@Composable
internal fun Approvals3NeedsYouActions(item: NeedsYou) {
    if (item !is NeedsYou.Answer) return
    val attention = remember { approvals3Koin<AttentionTracker>() } ?: return
    val requests = remember { approvals3Koin<Approvals3Requests>() } ?: return
    val byChat by attention.requestsByChat.collectAsState()
    val chat = item.bot.canonicalSession
    val request = listOfNotNull(chat?.openId, chat?.id).firstNotNullOfOrNull(byChat::get) as? InputRequest.Approval ?: return
    val allow = rememberApprovals3Allow()
    val scope = rememberCoroutineScope()
    var sending by remember(request.id) { mutableStateOf(false) }
    var failed by remember(request.id) { mutableStateOf(false) }
    fun answer(choice: ApprovalChoice) = allow(choice) {
        sending = true
        scope.launch {
            failed = !requests.answer(request.id, InputAnswers.approval(choice))
            sending = false
        }
    }
    // The command's words stand under the card's own, so the well round them starts that much further out.
    Column(
        Modifier.fillMaxWidth().padding(start = ROW_WORDS - WELL_AIR, end = LunaGutter, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (request.command.isNotBlank()) {
            // Enough of it to tell which one it is; all of it is in the chat, which the card opens.
            Text(
                request.command,
                style = Theme[typography][code].copy(textDirection = TextDirection.Ltr),
                color = Theme[colors][text],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                    .background(Theme[colors][well])
                    .padding(horizontal = WELL_AIR, vertical = 10.dp),
            )
        }
        Approvals3Countdown(request, Modifier.padding(horizontal = WELL_AIR))
        val deny = stringResource(Res.string.common_deny)
        if (LocalAppSettings.current.approvals3.slideToApprove) {
            Approvals3SlideToApprove(enabled = !sending, onApprove = { answer(ApprovalChoice.Once) })
            AskWord(deny, onClick = { answer(ApprovalChoice.Deny) }, modifier = Modifier.fillMaxWidth(), enabled = !sending, color = Theme[colors][danger])
        } else {
            // Plain words, each as wide as the other: several cards may wait, and a page has one lit key at most.
            AskWords {
                AskWord(stringResource(Res.string.chat_approval_once), onClick = { answer(ApprovalChoice.Once) }, enabled = !sending, color = Theme[colors][accentText])
                AskWord(deny, onClick = { answer(ApprovalChoice.Deny) }, enabled = !sending, color = Theme[colors][danger])
            }
        }
        if (failed) {
            Text(
                stringResource(Res.string.approvals3_board_failed),
                style = Theme[typography][bodySmall],
                color = Theme[colors][eclipse],
                modifier = Modifier.padding(horizontal = WELL_AIR).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/**
 * Above the roster's Needs-you cards: the bots working now, each with Stop, and a quick brief to send a bot a task
 * without opening its chat. [bots] are the roster's shown bots; [running] those with a turn going (by profile name);
 * [needing] those already on a Needs-you card.
 */
@Composable
internal fun Approvals3Board(bots: List<Bot>, running: Set<String>, needing: Set<String>) {
    val ops = remember { approvals3Koin<EmergencyStopGatewayOps>() }
    val api = remember { approvals3Koin<BotsApi>() }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        if (ops != null) {
            for (bot in bots) if (bot.name in running && bot.name !in needing) key(bot.name) { WorkingBot(bot, ops) }
        }
        if (api != null && bots.isNotEmpty()) Approvals3QuickBrief(bots, api)
    }
}

/** A bot at work: a sentence says so, a half moon where the rows under it have their faces says it again, and Stop ends its turn. */
@Composable
private fun WorkingBot(bot: Bot, ops: EmergencyStopGatewayOps) {
    var stopping by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Row(
        // The room for a press on Stop stands outside the row's margin, so the word itself ends on it.
        Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(start = LunaGutter, end = LunaGutter - 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(PeopleFace), contentAlignment = Alignment.Center) { PhaseMark(0.5f, size = 14.dp, tone = PhaseTone.Working) }
        Text(
            stringResource(Res.string.approvals3_board_bot_working, bot.label),
            style = lunaRowWords,
            color = Theme[colors][text],
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = FACE_GAP, end = 8.dp),
        )
        AskWord(
            stringResource(Res.string.approvals3_board_stop),
            onClick = {
                stopping = true
                scope.launch {
                    ops.stopChat(listOfNotNull(bot.canonicalSession?.openId, bot.canonicalSession?.id, bot.lastSession?.openId, bot.lastSession?.id))
                    stopping = false
                }
            },
            enabled = !stopping,
            spoken = stringResource(Res.string.approvals3_board_stop_spoken, bot.label),
        )
    }
}

/** A task for any bot, typed here and sent to its Bot Chat; its answer comes as the bot's usual message. */
@Composable
private fun Approvals3QuickBrief(bots: List<Bot>, api: BotsApi) {
    var open by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var sending by remember { mutableStateOf(false) }
    val typed = remember { TextFieldState() }
    // Held here rather than by the form, so that a brief on its way still goes when the form is closed.
    val scope = rememberCoroutineScope()
    if (!open) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor()
                .clickable(interactionSource = null, indication = rememberLunaPress(), role = Role.Button, onClick = { open = true })
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = LunaGutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(PeopleFace), contentAlignment = Alignment.Center) { TintedIcon(Glyphs.Send, Theme[colors][accentText]) }
            Text(
                stringResource(Res.string.approvals3_brief_open),
                style = lunaRowWords,
                color = Theme[colors][text],
                modifier = Modifier.weight(1f).padding(start = FACE_GAP),
            )
        }
        return
    }
    fun send() {
        val bot = bots.firstOrNull { it.name == target } ?: return
        val task = typed.text.toString().trim()
        sending = true
        scope.launch {
            result = try {
                val chat = bot.canonicalSession?.id ?: api.startBotChat(bot.name)
                api.sendToBot(bot.name, chat, task)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            sending = false
            if (result == true) typed.clearText()
        }
    }
    Surface(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(start = LunaGutter, end = LunaGutter, top = 14.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel(stringResource(Res.string.approvals3_brief_open))
            Row(Modifier.fillMaxWidth().sidewaysScroll(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (bot in bots) Chip(bot.label, selected = target == bot.name, onClick = { target = bot.name })
            }
            TextField(state = typed, placeholder = stringResource(Res.string.approvals3_brief_hint), singleLine = false, maxLines = 4)
            result?.let {
                Text(
                    stringResource(if (it) Res.string.approvals3_brief_sent else Res.string.approvals3_brief_failed),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][if (it) textSecondary else danger],
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            AskAnswers(words = { AskWord(stringResource(Res.string.common_cancel), onClick = { open = false; typed.clearText(); result = null }) }) {
                AskKey(
                    stringResource(Res.string.approvals3_brief_send),
                    onClick = { send() },
                    enabled = target != null && typed.text.isNotBlank() && !sending,
                    loading = sending,
                )
            }
        }
    }
}

/** From a face to the words beside it, and from a row's start to those words: as in the roster's own rows. */
private val FACE_GAP = 14.dp
private val ROW_WORDS = LunaGutter + PeopleFace + FACE_GAP

/** From a well's edge to the command on it. */
private val WELL_AIR = 14.dp
