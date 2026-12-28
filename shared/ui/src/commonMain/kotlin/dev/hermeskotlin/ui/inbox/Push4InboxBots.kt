package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.ui.bots.BotAvatar
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.ChatFilterGroup
import org.jetbrains.compose.resources.stringResource

/** A bot among the Inbox's filters: its profile, how many of its reports there are and how many are unread. */
data class Push4BotChip(val bot: String, val runs: Int, val unread: Int)

/** One per bot with reports here, the bot that reported last first. */
fun push4BotChips(runs: List<InboxRun>, isUnread: (InboxRun) -> Boolean): List<Push4BotChip> =
    runs.groupBy { it.bot }
        .map { (bot, ofBot) -> Push4BotChip(bot, ofBot.size, ofBot.count(isUnread)) to ofBot.maxOf { it.at } }
        .sortedByDescending { it.second }
        .map { it.first }

/** A profile as the Inbox names it: `@work`. */
fun push4BotLabel(bot: String): String = "@$bot"

/**
 * Whose reports show, among the Inbox's options: all bots', or one's, each with how many of its reports are unread. There
 * once reports of more than one bot are here (R4-4-2); picking one narrows the folders, the filters and the list to it.
 */
@Composable
internal fun Push4InboxBotRow(state: InboxUiState, onSelect: (String?) -> Unit) {
    if (!state.manyBots) return
    val selected = state.shownBot
    ChatFilterGroup(stringResource(Res.string.bots_section)) {
        BotKey(stringResource(Res.string.port4_push4_all_bots), state.runs.count(state::isUnread), selected == null) { onSelect(null) }
        for (chip in push4BotChips(state.runs, state::isUnread)) {
            BotKey(push4BotLabel(chip.bot), chip.unread, selected == chip.bot) { onSelect(chip.bot) }
        }
    }
}

/** A bot's key, which says what its number counts. */
@Composable
private fun BotKey(name: String, unread: Int, selected: Boolean, onClick: () -> Unit) {
    val spoken = if (unread > 0) stringResource(Res.string.port4_push4_bot_unread, name, unread) else name
    Chip(name, selected, onClick, Modifier.semantics { contentDescription = spoken }, count = unread.takeIf { it > 0 })
}

/** [bot]'s face as the rest of Luna draws it: its picture or chosen look when the roster has it, else its world. */
@Composable
internal fun Push4BotFace(bot: String, size: Dp, modifier: Modifier = Modifier) {
    val faces = LocalBotFaces.current
    val known = faces.find(bot) ?: Bot(name = bot)
    BotAvatar(known, faces.picture(known), modifier = modifier, size = size)
}

/**
 * The bots whose Inbox couldn't be read on the last look, a line each, and one way to look again at them all; the other
 * bots' reports still list. [inset]: kept off the page's sides itself (false in a list that does).
 */
@Composable
internal fun Push4InboxProfileErrors(errors: Map<String, String>, onRetry: () -> Unit, inset: Boolean = true, modifier: Modifier = Modifier) {
    if (errors.isEmpty()) return
    val lines = errors.entries.sortedBy { it.key }.map { (bot, why) -> stringResource(Res.string.port4_push4_bot_inbox_failed, push4BotLabel(bot), why) }
    LunaFeedNotice(
        lines.joinToString("\n"),
        stringResource(Res.string.chat_retry),
        onAction = onRetry,
        modifier = if (inset) modifier.padding(horizontal = LunaFeedEdge, vertical = 4.dp) else modifier,
    )
}
