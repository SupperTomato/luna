package dev.hermeskotlin.ui.bots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ContextMenu
import dev.hermeskotlin.designsystem.components.MenuRow
import dev.hermeskotlin.designsystem.components.MenuSeparator
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetTiles
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.CalendarClock
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.EyeOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.MessageSquarePlus
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.PinOff
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.agents4.rememberBotPauseMenuItem
import dev.hermeskotlin.ui.botscreen.rememberBotScreenMenuItem
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import dev.hermeskotlin.ui.shell.roomyWindow
import org.jetbrains.compose.resources.stringResource

/**
 * What can be done with a bot, held or right-clicked. On a phone its world comes up behind the sheet's horizon, as the
 * Moon does behind the menu's; under it who it is and what it is at, Talk as the one lit key, and the rest by kind. On a
 * desktop it is a menu at the pointer.
 *
 * It stays composed for a bot that is [listed], open or not: whether it is paused and whether it has a screen is asked for
 * ahead, and a pause the app was closed in the middle of is finished from here.
 */
@Composable
internal fun BotMenu(
    now: BotNow,
    open: Boolean,
    listed: Boolean,
    actions: BotActions,
    onStartOver: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Kept once it was opened, while it goes away again.
    var opened by remember { mutableStateOf(false) }
    if (open) opened = true
    val pause = if (listed || opened) rememberBotPauseMenuItem(now.bot) else null
    val screen = if (listed || opened) rememberBotScreenMenuItem(now.bot) else null
    if (!opened) return
    val items = botMenuItems(now, actions, pause, screen, onStartOver, onDelete)
    if (LocalDesktopLayout.current) {
        ContextMenu(open, onDismiss) {
            items.grouped().forEachIndexed { i, group ->
                if (i > 0) MenuSeparator()
                for (item in group) MenuRow(item.label, item.icon, onClick = { onDismiss(); item.run() }, destructive = item.destructive)
            }
        }
        return
    }
    val rising = roomyWindow(640.dp)
    BottomSheet(
        visible = open,
        onDismiss = onDismiss,
        rising = if (rising) ({
            LargeBotFace(now.bot, now.picture, risingSize(now), Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true))
        }) else null,
        risingHeight = FACE_SHOWN,
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            BotSheetContent(now, items, withFace = !rising, onTalk = { onDismiss(); actions.open(now.bot) }, onPick = { onDismiss(); it.run() })
        }
    }
}

/** A bot's sheet apart from the sheet itself: [withFace] where the window is too low for its world to rise over it. */
@Composable
private fun BotSheetContent(now: BotNow, items: BotMenuItems, withFace: Boolean, onTalk: () -> Unit, onPick: (RowMenuItem) -> Unit) {
    val bot = now.bot
    val state = botState(now)
    Row(
        Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 4.dp, bottom = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                bot.label,
                style = Theme[typography][title],
                color = Theme[colors][text],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (now.showHandle) Text("@${bot.name}", style = Theme[typography][code], color = Theme[colors][textTertiary])
            bot.description?.trim()?.takeIf { it.isNotEmpty() }?.let {
                Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (state != null) BotStateLine(now, state)
        }
        if (withFace) BotFace(bot, now.picture, 56.dp)
    }
    Button(
        stringResource(Res.string.moon_people_talk, bot.label),
        onClick = onTalk,
        modifier = Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, bottom = 8.dp),
    )
    SheetTiles {
        // The sheet has said whose it is.
        SheetAction(stringResource(Res.string.app_new_chat), items.newChat.icon, onClick = { onPick(items.newChat) })
        for (item in listOf(items.chats, items.routines, items.edit)) SheetAction(item.label, item.icon, onClick = { onPick(item) })
    }
    val kinds = menuGroups(
        listOf(items.checkAgain, items.recent, items.screen),
        listOf(items.pause, items.startFresh),
        listOf(items.pin, items.hide, items.duplicate),
        listOf(items.delete),
    )
    kinds.forEachIndexed { i, kind ->
        if (i > 0) Box(Modifier.padding(horizontal = 18.dp)) { MenuSeparator() }
        for (item in kind) SheetAction(item.label, item.icon, onClick = { onPick(item) }, destructive = item.destructive)
    }
}

/** What the bot is at, with the small moon that its face wears for it elsewhere, and a dark one at rest. */
@Composable
internal fun BotStateLine(now: BotNow, state: String, modifier: Modifier = Modifier) {
    val (lit, tone) = when (now.mark) {
        FaceMark.Attention -> 1f to PhaseTone.NeedsYou
        FaceMark.Active -> 0.5f to PhaseTone.Working
        null -> 0f to PhaseTone.Quiet
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PhaseMark(lit, tone = tone)
        Text(state, style = Theme[typography][bodySmall], color = now.mark.ink())
    }
}

/** What there is to do with a bot, each by itself, as a sheet and a menu group them differently; null for what this one has no use for. */
private class BotMenuItems(
    val checkAgain: RowMenuItem?,
    val pin: RowMenuItem,
    val hide: RowMenuItem,
    val recent: RowMenuItem?,
    val newChat: RowMenuItem,
    val chats: RowMenuItem,
    val routines: RowMenuItem,
    val pause: RowMenuItem?,
    val screen: RowMenuItem?,
    val startFresh: RowMenuItem?,
    val edit: RowMenuItem,
    val duplicate: RowMenuItem,
    val delete: RowMenuItem?,
) {
    /** For a desktop's menu: where it sits in the list, what there is to open, what it does now, the bot itself. */
    fun grouped(): List<List<RowMenuItem>> = menuGroups(
        listOf(checkAgain),
        listOf(pin, hide),
        listOf(recent, newChat, chats, routines),
        listOf(pause, screen, startFresh),
        listOf(edit, duplicate),
        listOf(delete),
    )
}

@Composable
private fun botMenuItems(
    now: BotNow,
    actions: BotActions,
    pause: RowMenuItem?,
    screen: RowMenuItem?,
    onStartOver: () -> Unit,
    onDelete: () -> Unit,
): BotMenuItems {
    val bot = now.bot
    val pinned = bot.meta.pinned
    val chat = bot.canonicalSession
    // Only a conversation that isn't the Bot Chat is worth opening as "recent".
    val recent = bot.lastSession?.id?.takeIf { it != chat?.id && it != chat?.openId }
    return BotMenuItems(
        checkAgain = RowMenuItem(stringResource(Res.string.common_check_again), Glyphs.RefreshCw) { actions.checkAgain(bot) }.takeIf { now.trouble != null },
        pin = RowMenuItem(stringResource(if (pinned) Res.string.bots_unpin else Res.string.bots_pin), if (pinned) Glyphs.PinOff else Glyphs.Pin) {
            actions.setPinned(bot, !pinned)
        },
        hide = RowMenuItem(stringResource(if (now.hidden) Res.string.bots_unhide else Res.string.bots_hide), if (now.hidden) Glyphs.Eye else Glyphs.EyeOff) {
            actions.setHidden(bot, !now.hidden)
        },
        recent = RowMenuItem(stringResource(Res.string.bots_open_recent), Glyphs.History) { actions.openRecent(bot) }.takeIf { recent != null },
        newChat = RowMenuItem(stringResource(Res.string.bots_new_chat_with, bot.label), Glyphs.MessageSquarePlus) { actions.newChat(bot) },
        chats = RowMenuItem(stringResource(Res.string.port_bot_chats_action), Glyphs.MessagesSquare) { actions.chats(bot) },
        routines = RowMenuItem(stringResource(Res.string.bots_routines), Glyphs.CalendarClock) { actions.routines(bot) },
        pause = pause,
        screen = screen,
        startFresh = RowMenuItem(stringResource(Res.string.bots_start_fresh), Glyphs.RotateCcw, run = onStartOver).takeIf { chat != null },
        edit = RowMenuItem(stringResource(Res.string.bots_edit), Glyphs.Pencil) { actions.edit(bot) },
        duplicate = RowMenuItem(stringResource(Res.string.bots_duplicate), Glyphs.Copy) { actions.duplicate(bot) },
        // The gateway keeps its primary profile.
        delete = RowMenuItem(stringResource(Res.string.bots_delete), Glyphs.Trash2, destructive = true, run = onDelete).takeIf { bot.name != Bot.DEFAULT },
    )
}

/** How large a face rises: a world shows its upper limb, but a picture or a face with eyes is small enough to look over the edge. */
@Composable
private fun risingSize(now: BotNow): Dp = when {
    now.picture != null -> 116.dp
    wearsWorld(now.bot, picture = null) -> 220.dp
    else -> 132.dp
}

/** How much of it stands over the sheet. */
private val FACE_SHOWN = 96.dp
