package dev.hermeskotlin.ui.bots

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotTrouble
import dev.hermeskotlin.core.bots.BotsOrder5
import dev.hermeskotlin.core.bots.lastActivity
import dev.hermeskotlin.core.bots.rosterPreview
import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.rooms.DesktopRoom
import dev.hermeskotlin.core.rooms.Room
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ActionSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.EyeOff
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Info
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.UsersRound
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.LocalWindowFit
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.WindowFit
import dev.hermeskotlin.ui.approvals3.Approvals3Board
import dev.hermeskotlin.ui.approvals3.Approvals3NeedsYouActions
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.home.LunaGutter
import dev.hermeskotlin.ui.home.LunaSectionLabel
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.inbox.Words
import dev.hermeskotlin.ui.inbox.text
import dev.hermeskotlin.ui.inbox.wordsThen
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.rooms.RoomAsk
import dev.hermeskotlin.ui.rooms.RoomAskDialogs
import dev.hermeskotlin.ui.rooms.RoomConjunction
import dev.hermeskotlin.ui.rooms.roomMembers
import dev.hermeskotlin.ui.rooms.rowSubtitle
import dev.hermeskotlin.ui.sessions.LocalFooterInset
import dev.hermeskotlin.ui.sessions.MessageBanner
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.sessions.waitingWord
import dev.hermeskotlin.ui.shell.LocalLunaListMode
import dev.hermeskotlin.ui.shell.LunaListMode
import org.jetbrains.compose.resources.stringResource

/** What a bot's actions on the Bots page can ask for. */
interface BotActions {
    fun open(bot: Bot)
    fun setPinned(bot: Bot, pinned: Boolean)
    fun setHidden(bot: Bot, hidden: Boolean)

    /** Archive the bot's chat and begin an empty one. */
    fun startFresh(bot: Bot)

    /** The bot's newest conversation that isn't its Bot Chat (a routine run, a side thread). */
    fun openRecent(bot: Bot)

    /** A throwaway chat with the bot, apart from its permanent one. */
    fun newChat(bot: Bot)

    fun create()
    fun edit(bot: Bot)
    fun duplicate(bot: Bot)

    /** Delete the bot's profile for good; asked about first. */
    fun delete(bot: Bot)

    /** Ask the gateway again whether the bot can work, e.g. after fixing its keys elsewhere. */
    fun checkAgain(bot: Bot)

    /** The bot's scheduled routines. */
    fun routines(bot: Bot)

    /** Every chat the bot has besides its Bot Chat, newest first, to open one. */
    fun chats(bot: Bot) {}
}

/**
 * The Bots page: how many of them work and rest, what needs the user, then Hermes as the Moon with the others' worlds
 * round it ([BotSystem]), the rooms, and the bots at rest as rows. Where that has no room, or says less than a list would
 * (many bots, large text, high contrast, a cover screen), every bot has its row instead. Tapping a bot opens its one
 * permanent chat; holding it offers the rest ([BotMenu]).
 */
@Composable
fun BotsRoster(
    state: BotsUiState,
    avatars: Map<String, ByteArray>,
    /** The stored session open in the chat pane; its bot is highlighted. */
    selectedId: String?,
    /** The open chat has a turn running, so its bot is thinking. */
    selectedRunning: Boolean,
    /** Bots whose chat has a turn running on the gateway (whether or not it is the open chat), by profile name. */
    runningBots: Set<String> = emptySet(),
    nowSeconds: Double,
    actions: BotActions,
    onRetry: () -> Unit,
    onDismissNotice: () -> Unit,
    onDismissRoutine: ((NeedsYou.Routine) -> Unit)? = null,
    /** Drawn above everything else in the list, scrolling with it: the sidebar's page buttons when it has no switch. */
    top: (@Composable () -> Unit)? = null,
    /** Bots that can't work until something is fixed, by profile. */
    troubles: Map<String, BotTrouble> = emptyMap(),
    /** Each bot's routine whose last run went wrong, by profile. */
    failingRoutines: Map<String, CronJob> = emptyMap(),
    /** The bots needing the user, most pressing first. */
    needsYou: List<NeedsYou> = emptyList(),
    /** The gateway's hosted rooms; the section is drawn only when the gateway hosts them. */
    rooms: List<Room> = emptyList(),
    /** Whether this gateway hosts rooms at all (`groups.capabilities`). */
    roomsAvailable: Boolean = false,
    /** The rooms with lines the user hasn't seen, by id. */
    unreadRooms: Set<String> = emptySet(),
    /** Opens a room's conversation. */
    onOpenRoom: (Room) -> Unit = {},
    /** Opens a Desktop room's mirrored copy; it stays read-only here. */
    onOpenDesktopRoom: (DesktopRoom) -> Unit = {},
    /** Starts a new room: name it and pick its bots. */
    onNewRoom: () -> Unit = {},
    onRenameRoom: (Room, String) -> Unit = { _, _ -> },
    onDeleteRoom: (Room) -> Unit = {},
    /** Why a room's rename or delete didn't work. */
    roomsNotice: Words? = null,
    onDismissRoomsNotice: () -> Unit = {},
    /** The open chat's profile: when it's one of a bot's other chats, not its Bot Chat, that bot is marked. */
    openProfile: String? = null,
    /** The open bot's Side chats, drawn under the bots and above the rooms. */
    sideChats: LazyListScope.() -> Unit = {},
    /** At the page's end: the other signed-in gateways' bots and the rooms across gateways (ui/chatlist4). */
    acrossGateways: LazyListScope.() -> Unit = {},
    /** The gateway the roster is of, which keeps its own sort (By activity or Manual, projects5); null: by activity. */
    orderKey: String? = null,
    /** Explicit host-wide read. The ordinary list and + still use the gateway launch profile. */
    onBrowseRooms: (() -> Unit)? = null,
    launchProfile: String? = null,
) {
    val heldUp = remember(needsYou) { needsYou.filterIsInstance<NeedsYou.Answer>().associate { it.bot.name to it.waiting } }
    var roomAsk by remember(orderKey) { mutableStateOf<RoomAsk?>(null) }
    RoomAskDialogs(roomAsk, onDismiss = { roomAsk = null }, onRename = onRenameRoom, onDelete = onDeleteRoom)
    var hiddenOpen by remember { mutableStateOf(false) }
    var startOver by remember { mutableStateOf<Bot?>(null) }
    var deleting by remember { mutableStateOf<Bot?>(null) }
    // Whose actions are open: a bot's, by its profile, or a room's.
    var heldBot by remember { mutableStateOf<String?>(null) }
    var heldRoom by remember(orderKey) { mutableStateOf<Room?>(null) }
    // Two bots that read the same get their @handles, like Desktop's roster.
    val sameName = remember(state.all) { sharedLabels(state.all) }
    // One set of faces, so a bot looks the same by itself, in a room and in what needs the user.
    val faces = remember(state.all, avatars) { BotFaces(state.all, avatars) }
    val desktopRooms = state.desktopRooms
    // By activity, or the manual order with Reorder (BotsOrder5Roster.kt).
    val order5 = rememberBotsOrder5(orderKey)
    val (shownBots, hiddenBots) = botsOrder5Arranged(order5, state.bots, state.hidden)
    var reordering by remember { mutableStateOf(false) }
    if (reordering) PlatformBackHandler(true) { reordering = false }

    fun now(bot: Bot, hidden: Boolean): BotNow {
        val chat = bot.canonicalSession
        val selected = selectedId != null && chat != null && (selectedId == chat.id || selectedId == chat.openId)
        return BotNow(
            bot = bot,
            picture = faces.picture(bot),
            selected = selected,
            outlined = !selected && openProfile == bot.name,
            unread = bot.name in state.unread,
            thinking = (selected && selectedRunning) || bot.name in runningBots,
            working = bot.isWorking(nowSeconds),
            opening = state.opening == bot.name,
            hidden = hidden,
            showHandle = bot.label.lowercase() in sameName,
            trouble = troubles[bot.name],
            failingRoutine = failingRoutines[bot.name],
            waiting = heldUp[bot.name],
        )
    }
    val shown = shownBots.map { now(it, hidden = false) }
    val away = hiddenBots.map { now(it, hidden = true) }
    val nowMillis = (nowSeconds * 1000).toLong()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageWidth = maxWidth
        val settings = LocalAppSettings.current
        val plain = LocalWindowFit.current == WindowFit.Cover || settings.eInk4.enabled || settings.appearance3.highContrast.isNotBlank()
        val hermes = shown.firstOrNull { it.bot.isHermes }
        val others = shown.filter { it !== hermes }
        val system = botsAsSystem(others.size, pageWidth, LocalDensity.current.fontScale, plain)

        fun LazyListScope.botRows(bots: List<BotNow>, prefix: String) {
            // Row keys carry a ':', which no profile name has, so a bot named like a key can't collide.
            items(bots, key = { "$prefix:${it.bot.name}" }) { one ->
                BotRow(one, nowMillis, held = heldBot == one.bot.name, onOpen = { actions.open(one.bot) }, onActions = { heldBot = one.bot.name })
            }
        }

        fun LazyListScope.hiddenRows() {
            if (away.isEmpty()) return
            item(key = "hidden-label") {
                LunaSectionLabel(
                    stringResource(Res.string.bots_hidden_count, away.size),
                    collapsed = !hiddenOpen,
                    onToggle = { hiddenOpen = !hiddenOpen },
                    toggleLabel = stringResource(if (hiddenOpen) Res.string.bots_collapse_hidden else Res.string.bots_show_hidden),
                )
            }
            if (hiddenOpen) botRows(away, "hidden")
        }

        // Working now, with Stop, and a quick brief to any bot (approvals3).
        fun LazyListScope.board() = item(key = "approvals3:board") {
            Approvals3Board(state.all, runningBots, needing = remember(needsYou) { needsYou.mapTo(HashSet()) { it.bot.name } })
        }

        // Hosted rooms when the gateway runs them, and Desktop's own read-only copies beside them.
        fun LazyListScope.roomRows() {
            if (roomsAvailable || onBrowseRooms != null || desktopRooms.isNotEmpty()) {
                item(key = "rooms-label") { PeopleHeader(stringResource(Res.string.rooms_section), count = if (roomsAvailable) rooms.size else 0, top = 12.dp) }
            }
            if (onBrowseRooms != null) item(key = "rooms-browse") {
                BrowseRoomsRow(
                    // Whose rooms are listed under it.
                    profile = if (roomsAvailable) {
                        launchProfile?.let { stringResource(Res.string.bots_profile_named, it) } ?: stringResource(Res.string.rooms85_launch)
                    } else null,
                    onClick = onBrowseRooms,
                )
            }
            if (roomsAvailable) {
                roomsNotice?.let { message ->
                    item(key = "rooms-notice") { MessageBanner(message.text(), onDismiss = onDismissRoomsNotice, modifier = Modifier.padding(vertical = 4.dp)) }
                }
                // With Desktop rooms below, the page does have rooms to show; only say "none" when there are none.
                if (rooms.isEmpty() && desktopRooms.isEmpty()) item(key = "rooms-empty") {
                    PeopleNotice(Glyphs.MessagesSquare, stringResource(Res.string.rooms_none, 2, 6), action = stringResource(Res.string.rooms_new_room), onAction = onNewRoom)
                }
                items(rooms, key = { "room:${it.roomId}" }) { room ->
                    RoomRow(
                        room,
                        nowMillis,
                        faces,
                        unread = room.roomId in unreadRooms,
                        held = heldRoom?.roomId == room.roomId,
                        onOpen = { onOpenRoom(room) },
                        onActions = { heldRoom = room },
                    )
                }
            }
            if (desktopRooms.isNotEmpty()) {
                item(key = "desktop-rooms-label") {
                    // Right under "Rooms" when the gateway has none of its own to list in between.
                    val alone = !roomsAvailable && onBrowseRooms == null
                    PeopleHeader(stringResource(Res.string.rooms_desktop_status), count = desktopRooms.size, top = if (alone) 0.dp else 12.dp)
                }
                items(desktopRooms, key = { "desktop-room:${it.key}" }) { room -> DesktopRoomRow(room, nowMillis, faces, onOpen = { onOpenDesktopRoom(room) }) }
            }
        }

        val list = rememberLazyListState()
        LaunchedEffect(reordering) { if (reordering) list.requestScrollToItem(0) }
        FadingColumn(
            modifier = Modifier.fillMaxSize(),
            state = list,
            // Room to scroll the last rows out from under the floating footer.
            contentPadding = PaddingValues(start = PeopleGutter, end = PeopleGutter, top = 4.dp, bottom = LocalFooterInset.current),
        ) {
            if (top != null) item(key = "top") { top() }
            if (reordering) {
                // One item, so a dragged row moves among the others without the list recycling it.
                item(key = "bots5-reorder") {
                    BotsOrder5Reorder(shownBots, hiddenBots, faces, onDone = { names ->
                        order5.set(BotsOrder5(manual = true, order = names))
                        reordering = false
                    }, onCancel = { reordering = false })
                }
                return@FadingColumn
            }
            val resting = shown.filter { it.mark == null }
            // The order is the rows': its key stands at the head of theirs, or of the page where they have none.
            val sort: (@Composable () -> Unit)? = if (orderKey == null || state.all.size < 2) null else {
                { BotsOrder5Menu(order5, shownBots, hiddenBots, onReorder = { reordering = true }) }
            }
            val restingApart = system && resting.isNotEmpty()
            item(key = "label") {
                BotsHead(if (shown.isEmpty()) "" else remember(shown) { botTally(shown.map { it.mark }) }.words()) {
                    if (!restingApart) sort?.invoke()
                    AddKey(onBot = actions::create, onRoom = onNewRoom.takeIf { roomsAvailable })
                }
            }
            if (needsYou.isNotEmpty()) item(key = "needs") {
                NeedsYouPane(
                    needsYou,
                    faces,
                    // A failing routine is mended on its page; anything else in the bot's chat.
                    onOpen = { if (it is NeedsYou.Routine) actions.routines(it.bot) else actions.open(it.bot) },
                    onDismissRoutine = onDismissRoutine,
                )
            }
            when {
                state.loading && state.all.isEmpty() -> item(key = "loading") { Box(Modifier.reach(PeopleGutter, PeopleGutter)) { ListSkeleton() } }
                state.unsupported -> item(key = "unsupported") {
                    PeopleNotice(Glyphs.Info, stringResource(Res.string.bots_unsupported))
                }
                state.error != null && state.all.isEmpty() -> item(key = "error") {
                    PeopleNotice(
                        Glyphs.CloudOff,
                        wordsThen(Res.string.bots_load_failed, state.error).text(),
                        trouble = true,
                        action = stringResource(Res.string.bots_try_again),
                        onAction = onRetry,
                    )
                }
                state.all.isEmpty() -> item(key = "empty") { PeopleNotice(Glyphs.Bot, stringResource(Res.string.bots_none)) }
                state.bots.isEmpty() -> item(key = "all-hidden") {
                    PeopleNotice(
                        Glyphs.EyeOff,
                        stringResource(Res.string.bots_all_hidden),
                        // The way to them, until they're listed below.
                        action = if (hiddenOpen) null else stringResource(Res.string.bots_show_hidden),
                        onAction = { hiddenOpen = true },
                    )
                }
            }
            if (system) {
                item(key = "system") {
                    BotSystem(
                        orbiters = others.map { one ->
                            Orbiter(one.bot.name, botNearness(busy = one.mark != null, idleSeconds = one.bot.lastActivity()?.let { nowSeconds - it }))
                        },
                        width = pageWidth,
                        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp).reach(PeopleGutter, PeopleGutter),
                        moon = { size ->
                            // Hidden, Hermes is still what the others go round, but there is nothing to open.
                            if (hermes == null) RealMoon(size, Modifier.padding(top = SYSTEM_AIR))
                            else BotWorld(hermes, size, middle = true, held = heldBot == hermes.bot.name, onOpen = { actions.open(hermes.bot) }, onActions = { heldBot = hermes.bot.name })
                        },
                        world = { name, size ->
                            others.firstOrNull { it.bot.name == name }?.let { one ->
                                BotWorld(one, size, middle = false, held = heldBot == name, onOpen = { actions.open(one.bot) }, onActions = { heldBot = name })
                            }
                        },
                    )
                }
                board()
                sideChats()
                roomRows()
                if (resting.isNotEmpty()) item(key = "resting-label") {
                    PeopleHeader(stringResource(Res.string.moon_people_resting_section), top = 12.dp) { sort?.invoke() }
                }
                botRows(resting, "bots")
                hiddenRows()
            } else {
                board()
                botRows(shown, "bots")
                sideChats()
                hiddenRows()
                roomRows()
            }
            acrossGateways()
        }
        VerticalScrollbar(list, Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = 2.dp, bottom = LocalFooterInset.current, end = 1.dp))
        state.notice?.let { message ->
            MessageBanner(message.text(), onDismiss = onDismissNotice, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = LocalFooterInset.current - 8.dp))
        }
    }

    // Beside the list rather than in its rows: a row that goes meanwhile doesn't take its open actions along.
    for (one in shown + away) key(one.bot.name) {
        BotMenu(
            one,
            open = heldBot == one.bot.name,
            listed = !one.hidden || hiddenOpen,
            actions = actions,
            onStartOver = { startOver = one.bot },
            onDelete = { deleting = one.bot },
            onDismiss = { if (heldBot == one.bot.name) heldBot = null },
        )
    }
    RoomActionsSheet(heldRoom, onDismiss = { heldRoom = null }, onRename = { roomAsk = RoomAsk.Rename(it) }, onDelete = { roomAsk = RoomAsk.Delete(it) })
    StartOverDialog(startOver, onDismiss = { startOver = null }, onConfirm = actions::startFresh)
    DeleteBotDialog(deleting, onDismiss = { deleting = null }, onConfirm = actions::delete)
}

/** The page's first line: how the bots are, in [words], and its keys at the end. On a phone it stands under the page's large title. */
@Composable
private fun BotsHead(words: String, keys: @Composable RowScope.() -> Unit) {
    if (LocalLunaListMode.current == LunaListMode.Home) {
        Row(Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(start = LunaGutter), verticalAlignment = Alignment.CenterVertically) {
            Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
            keys()
        }
        return
    }
    Column {
        PeopleHeader(stringResource(Res.string.bots_section), actions = keys)
        if (words.isNotEmpty()) {
            Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(start = LunaGutter, end = LunaGutter, bottom = 6.dp))
        }
    }
}

/** The page's one way to add to it: a bot, or a room too ([onRoom]) where the gateway hosts them; Desktop's are made on Desktop. */
@Composable
private fun AddKey(onBot: () -> Unit, onRoom: (() -> Unit)?) {
    val newBot = stringResource(Res.string.bots_new_bot)
    if (onRoom == null) {
        IconButton(Glyphs.Plus, contentDescription = newBot, onClick = onBot, tint = Theme[colors][accentText])
        return
    }
    var open by remember { mutableStateOf(false) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        items = {
            MenuAction(newBot, Glyphs.Bot, onClick = onBot)
            MenuAction(stringResource(Res.string.rooms_new_room), Glyphs.UsersRound, onClick = onRoom)
        },
    ) {
        IconButton(Glyphs.Plus, contentDescription = stringResource(Res.string.moon_people_add), onClick = { open = true }, tint = Theme[colors][accentText])
    }
}

/**
 * A tap opens it, said as [words]; holding it, or a desktop's right-click, offers what else there is to do with it, said
 * as [actions].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.opens(words: String?, onOpen: () -> Unit, actions: String? = null, onActions: () -> Unit = {}): Modifier {
    val haptics = LocalHapticFeedback.current
    return handCursor()
        .combinedClickable(
            onClick = onOpen,
            onClickLabel = words,
            onLongClick = if (actions == null) null else {
                {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onActions()
                }
            },
            onLongClickLabel = actions,
            interactionSource = null,
            indication = rememberHoverIndication(Theme[colors][text]),
        )
        .then(if (isDesktop && actions != null) Modifier.onSecondaryPress { onActions() } else Modifier)
}

/** The ground of what is open beside the list, or has its actions open; [half] as strong for a bot one of whose other chats is. */
@Composable
private fun Modifier.lit(full: Boolean, half: Boolean = false): Modifier = when {
    full -> background(Theme[colors][surface2])
    half -> background(Theme[colors][surface2].fade(0.5f))
    else -> this
}

/**
 * A bot in the system: its world with its name under it and what it is at. In the [middle] stands Hermes, the Moon
 * whatever look was picked for him; only a picture of his own takes its place.
 */
@Composable
private fun BotWorld(now: BotNow, size: Dp, middle: Boolean, held: Boolean, onOpen: () -> Unit, onActions: () -> Unit) {
    val bot = now.bot
    val state = botState(now)
    Column(
        Modifier
            .peopleRow()
            .lit(now.selected || held, half = now.outlined)
            .opens(stringResource(Res.string.bots_open_chat_of, bot.label), onOpen, stringResource(Res.string.bots_actions_of, bot.label), onActions)
            .semantics { selected = now.selected }
            .widthIn(min = MinTouchTarget)
            .padding(start = 5.dp, end = 5.dp, top = SYSTEM_AIR, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RimmedFace(now, size, ground = rowGround(now.selected || held), unread = now.unread) {
            if (middle && now.picture == null) RealMoon(size) else BotFace(bot, now.picture, size)
        }
        Text(
            bot.label,
            style = Theme[typography][label].copy(fontWeight = if (middle || now.unread) FontWeight.SemiBold else FontWeight.Medium),
            color = Theme[colors][text],
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        when {
            now.opening -> Spinner(Modifier.padding(top = 3.dp).size(14.dp))
            state != null -> Text(
                state,
                style = Theme[typography][caption],
                color = now.mark.ink(),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            now.showHandle -> Text("@${bot.name}", style = Theme[typography][code], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A bot as a row: its face, its name and when it last did something, then what it's at or said last. */
@Composable
private fun BotRow(now: BotNow, nowMillis: Long, held: Boolean, onOpen: () -> Unit, onActions: () -> Unit) {
    val bot = now.bot
    val state = botState(now)
    val preview = remember(bot) { bot.rosterPreview() }
    PeopleRowLayout(
        name = bot.label,
        time = ledgerTime(bot.lastActivity(), nowMillis),
        line = when {
            state != null -> state
            preview?.fromBot != null -> "${preview.fromBot}: ${preview.text}"
            preview != null -> preview.text
            else -> bot.description?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.bots_say_hello)
        },
        fresh = now.unread,
        freshLabel = stringResource(Res.string.bots_unread),
        lineColor = now.mark.ink(rest = Theme[colors][if (now.unread) textSecondary else textTertiary]),
        // Another bot's words, not its own.
        aside = state == null && preview?.fromBot != null,
        handle = if (now.showHandle) "@${bot.name}" else null,
        pinned = bot.meta.pinned,
        busy = now.opening,
        modifier = Modifier
            .fillMaxWidth()
            .peopleRow()
            .lit(now.selected || held, half = now.outlined)
            .opens(stringResource(Res.string.bots_open_chat_of, bot.label), onOpen, stringResource(Res.string.bots_actions_of, bot.label), onActions)
            .semantics { selected = now.selected }
            .alpha(if (now.hidden) 0.6f else 1f),
    ) {
        RimmedFace(now, PeopleFace, ground = rowGround(now.selected || held)) { BotFace(bot, now.picture, PeopleFace) }
    }
}

/**
 * What a bot's and a room's row have in common, so that their names start on one line down the page: the [face], the name
 * with its pin and at the end the [time], then the [line] under it with a dot for news.
 */
@Composable
private fun PeopleRowLayout(
    name: String,
    time: String,
    line: String,
    fresh: Boolean,
    /** What a screen reader hears for the dot; null where [line] says it already. */
    freshLabel: String?,
    modifier: Modifier,
    lineColor: Color = Theme[colors][if (fresh) textSecondary else textTertiary],
    aside: Boolean = false,
    handle: String? = null,
    pinned: Boolean = false,
    busy: Boolean = false,
    face: @Composable () -> Unit,
) {
    Row(modifier.peopleRowPadding(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        face()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Every name starts on one line down the list; the pin follows it, and the time keeps to the end.
                Row(Modifier.weight(1f).alignByBaseline(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        style = Theme[typography][body].copy(fontWeight = if (fresh) FontWeight.SemiBold else FontWeight.Medium),
                        color = Theme[colors][text],
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (pinned) UnstyledIcon(Glyphs.Pin, contentDescription = stringResource(Res.string.bots_pinned), tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
                }
                if (busy) Spinner(Modifier.align(Alignment.CenterVertically).size(14.dp))
                else if (time.isNotEmpty()) Text(time, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, modifier = Modifier.alignByBaseline())
            }
            if (handle != null) Text(handle, style = Theme[typography][code], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    line,
                    style = Theme[typography][bodySmall].copy(fontStyle = if (aside) FontStyle.Italic else FontStyle.Normal),
                    color = lineColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (fresh) UnreadDot(freshLabel)
            }
        }
    }
}

/**
 * What the bots need the user for, together on the page's one pane: each row says who and why and opens the bot's chat, or
 * its routines where one of those went wrong. An approval is answered right here (approvals3).
 */
@Composable
private fun NeedsYouPane(items: List<NeedsYou>, faces: BotFaces, onOpen: (NeedsYou) -> Unit, onDismissRoutine: ((NeedsYou.Routine) -> Unit)?) {
    val line = Theme[colors][stroke]
    Surface(Modifier.padding(bottom = 8.dp).reach(PANE_REACH, PANE_REACH).fillMaxWidth()) {
        Column(Modifier.padding(vertical = 4.dp)) {
            items.forEachIndexed { i, item ->
                key(item.bot.name) {
                    if (i > 0) Box(Modifier.padding(start = NEEDS_WORDS, end = LunaGutter + PANE_REACH).fillMaxWidth().height(1.dp).background(line))
                    NeedsYouRow(
                        item,
                        faces.picture(item.bot),
                        onOpen = { onOpen(item) },
                        onDismiss = if (item is NeedsYou.Routine && item.job.routineFailureOccurrence != null) {
                            onDismissRoutine?.let { dismiss -> { dismiss(item) } }
                        } else null,
                    )
                    // Its words start 49 dp in by themselves; here they stand under the row's.
                    Box(Modifier.padding(start = NEEDS_WORDS - 49.dp)) { Approvals3NeedsYouActions(item) }
                }
            }
        }
    }
}

@Composable
private fun NeedsYouRow(item: NeedsYou, picture: ByteArray?, onOpen: () -> Unit, onDismiss: (() -> Unit)?) {
    val bot = item.bot
    Row(
        Modifier
            .fillMaxWidth()
            .opens(stringResource(if (item is NeedsYou.Routine) Res.string.bots_open_routines_of else Res.string.bots_open_chat_of, bot.label), onOpen)
            .heightIn(min = 70.dp)
            .padding(start = LunaGutter + PANE_REACH, end = if (onDismiss != null) 0.dp else LunaGutter + PANE_REACH, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BotFace(bot, picture, PeopleFace)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                stringResource(Res.string.bots_needs_you, bot.label),
                style = Theme[typography][body].copy(fontWeight = FontWeight.SemiBold),
                color = Theme[colors][text],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // What it waits for is said as every list says it, in the user's language; the reason itself is the core's English.
            val why = if (item is NeedsYou.Answer) stringResource(waitingWord(item.waiting)) else item.reason.text()
            Text(why, style = Theme[typography][bodySmall], color = Theme[colors][eclipse], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (onDismiss != null) {
            IconButton(Glyphs.X, contentDescription = stringResource(Res.string.bots_dismiss_routine_failure), onClick = onDismiss)
        } else if (item !is NeedsYou.Answer || item.waiting != Waiting.Approval) {
            // Does what the row does, so a screen reader hears of it once. An approval has its own keys under the row.
            Box(Modifier.clearAndSetSemantics {}) { Button(stringResource(Res.string.moon_home_review), onClick = onOpen, variant = ButtonVariant.Secondary, size = ButtonSize.Small) }
        }
    }
}

/** The way to the rooms of every profile on the gateway; [profile] says whose are listed here. */
@Composable
private fun BrowseRoomsRow(profile: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().peopleRow().opens(words = null, onClick).peopleRowPadding(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(PeopleFace), contentAlignment = Alignment.Center) { TintedIcon(Glyphs.Globe, Theme[colors][accentText]) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(stringResource(Res.string.rooms85_browse), style = Theme[typography][body].copy(fontWeight = FontWeight.Medium), color = Theme[colors][text])
            if (profile != null) Text(profile, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A hosted room: its members' worlds, its name, who is in it and when it last moved. */
@Composable
private fun RoomRow(room: Room, nowMillis: Long, faces: BotFaces, unread: Boolean, held: Boolean, onOpen: () -> Unit, onActions: () -> Unit) {
    PeopleRowLayout(
        name = room.name,
        time = ledgerTime(room.updatedAt, nowMillis),
        line = room.membersLine(),
        fresh = unread,
        freshLabel = stringResource(Res.string.bots_unread),
        modifier = Modifier
            .fillMaxWidth()
            .peopleRow()
            .lit(held)
            .opens(stringResource(Res.string.rooms_open_named, room.name), onOpen, stringResource(Res.string.bots_actions_of, room.name), onActions),
    ) { RoomConjunction(room.members, faces, PeopleFace) }
}

/**
 * A Desktop room: the mirror's copy, read-only, with no actions of its own, since the room belongs to Desktop and
 * continuing happens there. Its newest line is the second line, and a dot marks one whose newest member line asks for the
 * user (`@user`), Desktop's own needs-you rule.
 */
@Composable
private fun DesktopRoomRow(room: DesktopRoom, nowMillis: Long, faces: BotFaces, onOpen: () -> Unit) {
    val members: List<RoomMember> = remember(room.members) { room.roomMembers() }
    PeopleRowLayout(
        name = room.name,
        // The mirror's times are epoch millis; rows read seconds like every other row.
        time = ledgerTime(room.updatedAt?.div(1000.0), nowMillis),
        line = remember(room, faces) { room.rowSubtitle(faces) }.text(),
        fresh = room.needsYou,
        freshLabel = null,
        modifier = Modifier.fillMaxWidth().peopleRow().opens(stringResource(Res.string.rooms_open_named, room.name), onOpen),
    ) { RoomConjunction(members, faces, PeopleFace) }
}

@Composable
private fun Room.membersLine(): String = if (members.isEmpty()) stringResource(Res.string.rooms_no_members) else members.joinToString(", ") { it.label }

/** What can be done with a hosted room, held or right-clicked; the last one stays drawn while its sheet goes away. */
@Composable
private fun RoomActionsSheet(room: Room?, onDismiss: () -> Unit, onRename: (Room) -> Unit, onDelete: (Room) -> Unit) {
    var last by remember { mutableStateOf(room) }
    if (room != null) last = room
    val held = last ?: return
    ActionSheet(visible = room != null, onDismiss = onDismiss) {
        SheetHeader(held.name, held.membersLine())
        SheetAction(stringResource(Res.string.rooms_rename), Glyphs.Pencil, onClick = { onDismiss(); onRename(held) })
        SheetAction(stringResource(Res.string.rooms_delete_room), Glyphs.Trash2, onClick = { onDismiss(); onDelete(held) }, destructive = true)
    }
}

/** Asks before [bot] is deleted for good; shown while [bot] is set. */
@Composable
internal fun DeleteBotDialog(bot: Bot?, onDismiss: () -> Unit, onConfirm: (Bot) -> Unit) {
    var shown by remember { mutableStateOf(bot) }
    if (bot != null) shown = bot
    val b = shown ?: return
    Dialog(
        visible = bot != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.bots_delete_title, b.label),
        message = stringResource(Res.string.bots_delete_detail, b.name),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.bots_delete), onClick = { onDismiss(); onConfirm(b) }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
}

/** Asks before starting [bot]'s chat over; shown while [bot] is set. */
@Composable
internal fun StartOverDialog(bot: Bot?, onDismiss: () -> Unit, onConfirm: (Bot) -> Unit) {
    var shown by remember { mutableStateOf(bot) }
    if (bot != null) shown = bot
    val b = shown ?: return
    Dialog(
        visible = bot != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.bots_start_fresh_title, b.label),
        message = stringResource(Res.string.bots_start_fresh_detail, b.label),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.bots_start_fresh), onClick = { onDismiss(); onConfirm(b) }, variant = ButtonVariant.Primary, size = ButtonSize.Small)
        },
    )
}

/** How much wider than the rows the pane is, so that its side stands where every page's panes do. */
private val PANE_REACH = 2.dp

/** Where the words of the pane's rows start: after its side and a face. */
private val NEEDS_WORDS = LunaGutter + PANE_REACH + PeopleFace + 14.dp
