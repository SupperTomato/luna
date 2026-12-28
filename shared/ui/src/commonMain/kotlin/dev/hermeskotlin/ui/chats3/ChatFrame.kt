package dev.hermeskotlin.ui.chats3

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chats3.ChatNotificationVeil
import dev.hermeskotlin.core.chats3.ChatTab
import dev.hermeskotlin.core.chats3.OpenChatTabs
import dev.hermeskotlin.core.chats3.PrivateProfilesGuard
import dev.hermeskotlin.core.chats3.ScreenLockSignal
import dev.hermeskotlin.core.chats3.TemporaryChats
import dev.hermeskotlin.core.chats3.TemporaryLeave
import dev.hermeskotlin.core.chats3.freshAfterPause
import dev.hermeskotlin.core.chats3.lastActivityAt
import dev.hermeskotlin.core.chats3.titleWithoutTags
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.LocalWindowControls
import dev.hermeskotlin.ui.chat.ChatTarget
import dev.hermeskotlin.ui.chatnav4.LocalChatNav4Host
import dev.hermeskotlin.ui.chatnav4.overTranscript
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.home.worldMark
import dev.hermeskotlin.ui.home.worldSeed
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowStatus
import dev.hermeskotlin.ui.sessions.chatListTitle5
import dev.hermeskotlin.ui.sessions.rowStatusWords
import dev.hermeskotlin.ui.windowControlsHeight
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

private inline fun <reified T : Any> koinOrNull(): T? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<T>() }.getOrNull()

/** How the frame opens another chat, starts a new one, or goes back to one. */
class Chats3Navigation(
    /** Opens [tab]'s chat, in its own profile. */
    val openTab: (ChatTab) -> Unit,
    val newChat: () -> Unit,
)

/**
 * Around the open chat: the tabs of chats opened lately (Settings › Chats), the chats as worlds down its side where
 * there's room, the temporary-chat switch on a new chat and the note on a temporary one, and the notes this port shows
 * (a fresh chat after a pause, a temporary chat that stayed).
 */
@Composable
fun Chats3ChatFrame(
    target: ChatTarget,
    chatState: ChatState,
    openSessionId: String?,
    chatsProfile: String?,
    railChats: List<SessionSummary>,
    railStatuses: Map<String, RowStatus>,
    navigation: Chats3Navigation,
    content: @Composable () -> Unit,
) {
    val settings = LocalAppSettings.current.chats3
    val gateway = target.gateway.gatewayUrl.value
    val tabsStore = remember { koinOrNull<OpenChatTabs>() }
    val temps = remember { koinOrNull<TemporaryChats>() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(tabsStore, temps) {
        tabsStore?.load()
        temps?.load()
    }
    LaunchedEffect(chatsProfile) { ChatNotificationVeil.appProfile = chatsProfile }

    // The open chat becomes (or stays) a tab once it's stored.
    val title = target.bot?.label ?: chatState.title?.takeIf { it.isNotBlank() } ?: target.title
    LaunchedEffect(settings.chatTabs, gateway, target.profile, openSessionId, title) {
        val id = openSessionId ?: return@LaunchedEffect
        if (settings.chatTabs) tabsStore?.opened(ChatTab(gateway, target.profile, id, title))
    }

    // Temporary chats: the armed new chat adopts its stored id; leaving one deletes it.
    val armed by (temps?.armed ?: MutableStateFlow(null)).collectAsState()
    val tempChats by (temps?.chats ?: MutableStateFlow(emptyList())).collectAsState()
    var keptNote by remember { mutableStateOf(false) }
    LaunchedEffect(armed, openSessionId, target.nonce) {
        val id = openSessionId ?: return@LaunchedEffect
        if (target.storedSessionId == null && armed == target.nonce) temps?.adopt(target.nonce, gateway, target.profile, id)
    }
    var lastOpen by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(gateway, openSessionId) {
        val before = lastOpen
        lastOpen = openSessionId?.let { gateway to it }
        if (before != null && before.second != openSessionId) {
            val outcome = temps?.leave(target.gateway.gatewayUrl.takeIf { it.value == before.first } ?: return@LaunchedEffect, before.second)
            if (outcome == TemporaryLeave.KeptAfterFailure) keptNote = true
            tabsStore?.takeIf { outcome == TemporaryLeave.Deleted }?.forget(before.first, before.second)
        }
    }
    // Ones a closed app left behind go the next time this gateway opens.
    LaunchedEffect(gateway) { temps?.sweep(target.gateway.gatewayUrl, except = openSessionId) }
    val temporary = openSessionId?.let { id -> tempChats.any { it.gateway == gateway && it.sessionId == id } } == true ||
        (target.storedSessionId == null && armed == target.nonce)

    // A fresh chat after a pause: checked when the app comes back, once the open chat's history says when it was last used.
    var checkPause by remember { mutableIntStateOf(1) }
    var pausedFrom by remember { mutableStateOf<ChatTab?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { checkPause++ }
    val latestState by rememberUpdatedState(chatState)
    val latestTarget by rememberUpdatedState(target)
    LaunchedEffect(checkPause, settings.freshAfterPauseMinutes) {
        val minutes = settings.freshAfterPauseMinutes
        if (minutes <= 0) return@LaunchedEffect
        val opened = latestTarget
        if (opened.storedSessionId == null) return@LaunchedEffect
        // The history comes in after the chat opens; give it a little while, then decide on what's there.
        withTimeoutOrNull(PAUSE_WAIT_MS) {
            while (!latestState.historyLoaded) delay(200)
        }
        if (latestTarget != opened) return@LaunchedEffect
        val state = latestState
        if (freshAfterPause(minutes, lastActivityAt(state), Clock.System.now().toEpochMilliseconds(), running = state.running)) {
            pausedFrom = ChatTab(gateway, opened.profile, opened.storedSessionId, title)
            navigation.newChat()
        }
    }
    LaunchedEffect(pausedFrom) {
        if (pausedFrom != null) {
            delay(PAUSE_NOTE_MS)
            pausedFrom = null
        }
    }

    // A private profile's open chat is let go when the phone locks: a new, empty chat takes its place.
    val guard = remember { koinOrNull<PrivateProfilesGuard>() }
    LaunchedEffect(guard) {
        if (guard == null) return@LaunchedEffect
        ScreenLockSignal.locks.collect {
            val open = latestTarget
            if (guard.isPrivate(open.profile ?: chatsProfile) && (open.storedSessionId != null || latestState.hasConversation)) navigation.newChat()
        }
    }

    val tabs by (tabsStore?.tabs ?: MutableStateFlow(emptyList())).collectAsState()
    // The temporary-chat switch and the notes go under the chat's own title bar, which draws them (ChatScreen, through
    // LocalChatFrameTop): drawn above the chat they sat over its bar, where a phone's status bar covers them (seen on
    // an emulator).
    val frameTop: @Composable () -> Unit = {
        if (target.storedSessionId == null && openSessionId == null && temps != null && !chatState.hasConversation && target.bot == null) {
            TemporaryToggle(on = armed == target.nonce, onChange = { temps.arm(target.nonce, it) })
        } else if (temporary) {
            Note(stringResource(Res.string.chats3_temporary_banner))
        }
        // Incognito: a temporary chat the agent's memory is also kept out of (memorybots/IncognitoChatRow.kt).
        dev.hermeskotlin.ui.memorybots.IncognitoChatRow(
            target.gateway.gatewayUrl, target.profile, target.nonce,
            newChat = target.storedSessionId == null && !chatState.hasConversation && target.bot == null,
            temporaryArmed = armed == target.nonce, openSessionId = openSessionId,
        )
        if (keptNote) Note(stringResource(Res.string.chats3_temporary_kept), onClose = { keptNote = false })
        pausedFrom?.let { from ->
            Note(stringResource(Res.string.chats3_fresh_after_pause), action = stringResource(Res.string.chats3_fresh_back)) {
                pausedFrom = null
                navigation.openTab(from)
            }
        }
    }
    val here = tabs.filter { it.gateway == gateway }
    val strip = settings.chatTabs && here.isNotEmpty()
    val chatNav = LocalChatNav4Host.current
    // A chat that was compressed goes on under another id; the list knows the one it began with, which picks its world.
    val worlds = remember(strip, here, openSessionId) {
        if (strip) chatNav?.listed()?.first.orEmpty().associate { it.id to it.worldSeed } else emptyMap()
    }
    Column(Modifier.fillMaxSize()) {
        if (strip) {
            ChatTabsStrip(
                here, worlds, openSessionId,
                onOpen = navigation.openTab,
                onClose = { tab -> scope.launch { tabsStore?.close(tab) } },
                onMove = { tab, index ->
                    // The store has other gateways' tabs between these.
                    val to = tabs.indexOf(here[index.coerceIn(here.indices)])
                    scope.launch { tabsStore?.move(tab, to) }
                },
                onNew = navigation.newChat,
            )
        }
        CompositionLocalProvider(LocalChatFrameTop provides frameTop) {
            // What stands over and beside the chat keeps clear of the system's bars for it.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(if (strip) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)) else Modifier)) {
                val rail = settings.sessionRail && maxWidth >= RAIL_FROM
                Row(Modifier.fillMaxSize()) {
                    if (rail) {
                        SessionRail(
                            railChats, railStatuses, openSessionId, atWindowTop = !strip,
                            onOpen = { chat -> navigation.openTab(ChatTab(gateway, chatsProfile, chat.id, chat.displayTitle)) },
                            onNew = navigation.newChat,
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().then(if (rail) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier)) { content() }
                }
            }
        }
    }
    Chats3BriefHost()
    dev.hermeskotlin.ui.projects5.Projects5PinsHost()
    dev.hermeskotlin.ui.projects5.Projects5ShareHost()
}

private const val PAUSE_WAIT_MS = 8_000L
private const val PAUSE_NOTE_MS = 8_000L
private val RAIL_FROM = 640.dp

/**
 * What [Chats3ChatFrame] puts under the open chat's title bar: the temporary-chat switch and its notes. The chat draws
 * it under its bar (chat/ChatScreen.kt); a chat open beside the main one (a desktop's split panes) gets none.
 */
val LocalChatFrameTop = compositionLocalOf<(@Composable () -> Unit)?> { null }

/** Whether the chat about to begin is gone once it's left: a quiet line with its switch, and what that means while it's on. */
@Composable
private fun TemporaryToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .handCursor()
            .toggleable(on, null, rememberHoverIndication(Theme[colors][text]), role = Role.Switch, onValueChange = onChange)
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = PageGutter, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.chats3_temporary_toggle), style = Theme[typography][label], color = Theme[colors][if (on) text else textSecondary])
            if (on) Text(stringResource(Res.string.chats3_temporary_explained), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        Switch(on)
    }
}

/** A line under the chat's bar that tells something about the chat, on the chat's own ground: with a way back, or a key to put it away. */
@Composable
private fun Note(words: String, action: String? = null, onClose: (() -> Unit)? = null, onAction: () -> Unit = {}) {
    val keyed = action != null || onClose != null
    Row(
        // A key's own room is part of the margin, so what is seen of it ends where the words of the page do.
        Modifier.fillMaxWidth().overTranscript().padding(start = PageGutter, end = if (keyed) PageGutter - NOTE_KEY_SIDE else PageGutter, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
        if (action != null) Button(action, onClick = onAction, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
        if (onClose != null) IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chats3_close), onClick = onClose, iconSize = 16.dp)
    }
}

/** The room a small key has beside its words, and a glyph in its target. */
private val NOTE_KEY_SIDE = 16.dp

/** The chats opened lately, each its world and its name on one line over the chat, and a new one after them. */
@Composable
private fun ChatTabsStrip(
    tabs: List<ChatTab>,
    /** What picks each chat's world, by its id; one that isn't listed has its own id's. */
    worlds: Map<String, String>,
    openSessionId: String?,
    onOpen: (ChatTab) -> Unit,
    onClose: (ChatTab) -> Unit,
    onMove: (ChatTab, Int) -> Unit,
    onNew: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Theme[colors][groundColor])
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .clearOfWindowControls()
            .sidewaysScroll()
            .padding(horizontal = PageGutter - TAB_SIDE),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, tab ->
            key(tab.profile, tab.sessionId) {
                ChatTabWords(
                    tab, index, world = worlds[tab.sessionId] ?: tab.sessionId, open = tab.sessionId == openSessionId,
                    onOpen = { onOpen(tab) }, onClose = { onClose(tab) }, onMove = { onMove(tab, it) },
                )
            }
        }
        IconButton(Glyphs.Plus, contentDescription = stringResource(Res.string.chats3_new_tab), onClick = onNew, iconSize = 18.dp)
    }
}

/**
 * One tab. The open chat's stands on a soft pane, with the key that takes it off the line (the chat stays on the gateway);
 * another shows its key under the pointer or with the keyboard on it, and a screen reader has it on every one. Held and then
 * drawn along, a tab follows the finger to its new place.
 */
@Composable
private fun ChatTabWords(tab: ChatTab, index: Int, world: String, open: Boolean, onOpen: () -> Unit, onClose: () -> Unit, onMove: (index: Int) -> Unit) {
    val desktop = LocalDesktopLayout.current
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val move by rememberUpdatedState(onMove)
    val press = remember { MutableInteractionSource() }
    val pointed by press.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val ink = Theme[colors][text]
    val closing = stringResource(Res.string.chats3_close_tab)
    val keyed = open || desktop && (pointed || focused)
    Box(
        Modifier
            .zIndex(if (drag != 0f) 1f else 0f)
            .graphicsLayer { translationX = drag }
            .onFocusChanged { focused = it.hasFocus }
            .handCursor()
            .pointerInput(tab, index, forward) {
                detectDragGesturesAfterLongPress(
                    onDragEnd = {
                        val steps = (drag * forward / size.width).roundToInt()
                        if (steps != 0) move(index + steps)
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                ) { change, amount ->
                    change.consume()
                    drag += amount.x
                }
            }
            .selectable(open, press, null, role = Role.Tab, onClick = onOpen)
            .semantics { if (!keyed) customActions = listOf(CustomAccessibilityAction(closing) { onClose(); true }) },
    ) {
        // Drawn lower than the target is tall.
        Box(
            Modifier.matchParentSize().padding(vertical = if (desktop) 2.dp else 6.dp).clip(shape)
                .background(if (open) Theme[colors][surface2] else Color.Transparent)
                .indication(press, rememberHoverIndication(ink, shape)),
        )
        Row(
            Modifier.widthIn(max = 260.dp).heightIn(min = MinTouchTarget).padding(start = TAB_SIDE, end = if (open || desktop) 0.dp else TAB_SIDE),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            World(world, size = 18.dp)
            Text(
                tab.title?.takeIf { it.isNotBlank() }?.let(::titleWithoutTags) ?: stringResource(Res.string.chats3_saved_untitled),
                style = Theme[typography][label],
                color = if (open) ink else Theme[colors][textSecondary],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
            )
            // Its room is kept where the pointer brings it, so the names stand still.
            if (open || desktop) Box(Modifier.width(MinTouchTarget)) { if (keyed) IconButton(Glyphs.X, contentDescription = closing, onClick = onClose, iconSize = 14.dp) }
        }
    }
}

/** How far a tab's pane reaches past its world: the world of the first stands on the page's margin. */
private val TAB_SIDE = 10.dp

/**
 * The chats as worlds down the side of the open one, for one tap switching: pinned chats first, then the newest, each with
 * its name under it, as Home has the pinned ones.
 */
@Composable
private fun SessionRail(
    chats: List<SessionSummary>,
    statuses: Map<String, RowStatus>,
    openSessionId: String?,
    /** Nothing stands over it, so a window's buttons may. */
    atWindowTop: Boolean,
    onOpen: (SessionSummary) -> Unit,
    onNew: () -> Unit,
) {
    val shown = remember(chats) { (chats.filter { it.pinned } + chats.filterNot { it.pinned }).filterNot { it.archived }.take(RAIL_CHATS) }
    Column(
        Modifier
            .background(Theme[colors][groundColor])
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
            // A Mac's buttons stand over the window's first corner.
            .padding(top = if (atWindowTop && LocalWindowControls.current.start > 0) windowControlsHeight() else 0.dp)
            .width(RAIL_WIDTH)
            .fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconButton(Glyphs.Plus, contentDescription = stringResource(Res.string.chats3_new_tab), onClick = onNew)
        if (shown.isEmpty()) {
            Text(stringResource(Res.string.chats3_rail_empty), style = Theme[typography][caption], color = Theme[colors][textTertiary], textAlign = TextAlign.Center, modifier = Modifier.padding(4.dp))
        }
        FadingColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(shown, key = { it.id }) { chat -> RailChat(chat, statuses[chat.id], open = chat.id == openSessionId) { onOpen(chat) } }
        }
    }
}

/** A chat on the rail: its world, a lit dot on it for a reply not yet read, a small moon where it is busy or waits. */
@Composable
private fun RailChat(chat: SessionSummary, status: RowStatus?, open: Boolean, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val fresh = status?.newReply == true
    val state = rowStatusWords(status, draft = false).map { stringResource(it) }.joinToString(", ")
    Column(
        Modifier
            .width(RAIL_CHAT)
            .clip(shape)
            .background(if (open) Theme[colors][surface2] else Color.Transparent)
            .handCursor()
            .selectable(open, null, rememberHoverIndication(Theme[colors][text], shape), role = Role.Tab, onClick = onOpen)
            .semantics { if (state.isNotEmpty()) stateDescription = state }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            World(chat.worldSeed, size = 40.dp, mark = worldMark(status))
            if (fresh) PhaseMark(1f, Modifier.align(Alignment.TopEnd), size = 10.dp)
        }
        Text(
            titleWithoutTags(chatListTitle5(chat)),
            style = Theme[typography][caption],
            color = Theme[colors][if (open || fresh) text else textSecondary],
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

private const val RAIL_CHATS = 40
private val RAIL_WIDTH = 92.dp
private val RAIL_CHAT = 80.dp
