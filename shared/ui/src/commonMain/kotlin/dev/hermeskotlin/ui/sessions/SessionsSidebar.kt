package dev.hermeskotlin.ui.sessions

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.DropdownMenuPanelScope
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.SidebarMode
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.inbox.InboxLink
import dev.hermeskotlin.core.inbox.InboxStore
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.plugins.DashboardPlugin
import dev.hermeskotlin.core.profiles.Profile
import dev.hermeskotlin.core.profiles.ProfileRoster
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.projects.ProjectIndex
import dev.hermeskotlin.core.projects.moveTargetsFor
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.core.rooms.DesktopRoom
import dev.hermeskotlin.core.rooms.Room
import dev.hermeskotlin.core.sessions.SessionListFilter
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.canBranchStored
import dev.hermeskotlin.core.sessions.isExternalSource
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.showsSidebarPage
import dev.hermeskotlin.core.settings.sidebarMode
import dev.hermeskotlin.core.threads.ChatThread
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentSoft
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ActionSheet
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.ContextMenu
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.HeadFold
import dev.hermeskotlin.designsystem.components.HorizonBarHeight
import dev.hermeskotlin.designsystem.components.HorizonBarVeil
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalHeadFold
import dev.hermeskotlin.designsystem.components.LocalOpenModals
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.MenuRow
import dev.hermeskotlin.designsystem.components.MenuSeparator
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.TellsTheHead
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.edgeFade
import dev.hermeskotlin.designsystem.components.fadeUnderBar
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.glow
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.navPressTint
import dev.hermeskotlin.designsystem.components.rememberHeadFold
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.icons.AppWindow
import dev.hermeskotlin.designsystem.icons.Archive
import dev.hermeskotlin.designsystem.icons.ArchiveRestore
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowLeftRight
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Bird
import dev.hermeskotlin.designsystem.icons.Blocks
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.CalendarClock
import dev.hermeskotlin.designsystem.icons.ChartColumn
import dev.hermeskotlin.designsystem.icons.ChartPie
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.CircleDot
import dev.hermeskotlin.designsystem.icons.CircleUser
import dev.hermeskotlin.designsystem.icons.CircleUserRound
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.Folder
import dev.hermeskotlin.designsystem.icons.FolderInput
import dev.hermeskotlin.designsystem.icons.FolderPlus
import dev.hermeskotlin.designsystem.icons.Folders
import dev.hermeskotlin.designsystem.icons.GitBranch
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.GripVertical
import dev.hermeskotlin.designsystem.icons.Hash
import dev.hermeskotlin.designsystem.icons.House
import dev.hermeskotlin.designsystem.icons.Inbox
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.LogOut
import dev.hermeskotlin.designsystem.icons.MessageCircle
import dev.hermeskotlin.designsystem.icons.MessageCircleQuestion
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.PencilLine
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.PinOff
import dev.hermeskotlin.designsystem.icons.Puzzle
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.SearchX
import dev.hermeskotlin.designsystem.icons.Settings
import dev.hermeskotlin.designsystem.icons.ShieldAlert
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.icons.Sun
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.sidebar as sidebarColor
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.success
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.designsystem.warningSoft
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.LocalShortcuts
import dev.hermeskotlin.ui.MainPageSlot
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.RowClick
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.ShortcutHandler
import dev.hermeskotlin.ui.SidebarPage
import dev.hermeskotlin.ui.arrowFocus
import dev.hermeskotlin.ui.backup.BackupOfferBanner
import dev.hermeskotlin.ui.bots.BotActions
import dev.hermeskotlin.ui.bots.BotsRoster
import dev.hermeskotlin.ui.bots.BotsUiState
import dev.hermeskotlin.ui.bots.BotsViewModel
import dev.hermeskotlin.ui.bots.NeedsYou
import dev.hermeskotlin.ui.chat.ChatTarget
import dev.hermeskotlin.ui.chat.ProjectFilesPage
import dev.hermeskotlin.ui.chatlist4.awayBotSections
import dev.hermeskotlin.ui.chatlist4.crossRoomSection
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.components.ConnectionLine
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.LocalBarPlace
import dev.hermeskotlin.ui.components.LocalPageEnd
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.gateways.savedLabel
import dev.hermeskotlin.ui.home.LunaAskField
import dev.hermeskotlin.ui.home.LunaAskOffers
import dev.hermeskotlin.ui.home.LunaGutter
import dev.hermeskotlin.ui.home.LunaHomeEmpty
import dev.hermeskotlin.ui.home.LunaHomeEmptyKind
import dev.hermeskotlin.ui.home.LunaHomeFilter
import dev.hermeskotlin.ui.home.LunaListKey
import dev.hermeskotlin.ui.home.LunaListMore
import dev.hermeskotlin.ui.home.LunaListPicks
import dev.hermeskotlin.ui.home.LunaListSide
import dev.hermeskotlin.ui.home.LunaNowCard
import dev.hermeskotlin.ui.home.LunaPick
import dev.hermeskotlin.ui.home.LunaPinnedWorlds
import dev.hermeskotlin.ui.home.LunaProjects
import dev.hermeskotlin.ui.home.LunaSectionLabel
import dev.hermeskotlin.ui.home.LunaWhereabouts
import dev.hermeskotlin.ui.home.lunaNowShown
import dev.hermeskotlin.ui.home.worldSeed
import dev.hermeskotlin.ui.inbox.InboxPage
import dev.hermeskotlin.ui.inbox.ReportChat
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.keysLabel
import dev.hermeskotlin.ui.macKeys
import dev.hermeskotlin.ui.magpie.MagpiePage
import dev.hermeskotlin.ui.neighbourAfterRemoving
import dev.hermeskotlin.ui.plugins.PluginsPage
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.rooms.CreateRoomDialog
import dev.hermeskotlin.ui.rooms.RoomsViewModel
import dev.hermeskotlin.ui.rowClick
import dev.hermeskotlin.ui.shell.LocalLunaListMode
import dev.hermeskotlin.ui.shell.LunaDestination
import dev.hermeskotlin.ui.shell.LunaDockPlace
import dev.hermeskotlin.ui.shell.LunaListMode
import dev.hermeskotlin.ui.shell.comesForward
import dev.hermeskotlin.ui.shell.icon
import dev.hermeskotlin.ui.shell.label
import dev.hermeskotlin.ui.stepChat
import dev.hermeskotlin.ui.update.SupportBanner
import dev.hermeskotlin.ui.update.UpdateBanner
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** A docked sidebar can stay composed after the app leaves the screen. Only poll while both are visible. */
@Composable
internal fun SidebarPollingEffect(visible: Boolean, setVisible: (Boolean) -> Unit) {
    if (!visible) return
    LifecycleStartEffect(setVisible) {
        setVisible(true)
        onStopOrDispose { setVisible(false) }
    }
}

/**
 * The sessions sidebar beside the chat, laid out like ChatGPT's: a title with a search button,
 * Scheduled and Archived as navigation rows, then the conversations as plain titles, with a floating
 * "New chat" pill and the account avatar at the bottom. [selectedId] highlights the open chat;
 * [visible] turning true refetches quietly, since the chat may have changed the list meanwhile.
 */
@Composable
fun SessionsSidebar(
    gateway: SavedGateway,
    profile: String?,
    selectedId: String?,
    visible: Boolean,
    /** The chat open in the chat's place, also while a page covers it; [selectedId] is null then. */
    openSessionId: String? = selectedId,
    /** Opens a chat, with how far it had been read when it has new messages since (null otherwise). */
    onOpenSession: (session: SessionSummary, readUpTo: Double?) -> Unit,
    /** A new chat, in the project the list shows when one is picked (Home among them); null when none is. */
    onNewChat: (project: Project?) -> Unit,
    /** [deleted] is gone; [next] is the chat listed in its place, to open if [deleted] was open (null: none is left). */
    onDeleted: (deleted: SessionSummary, next: SessionSummary?) -> Unit,
    onSessionExpired: () -> Unit,
    onSignOut: () -> Unit,
    onOpenGateways: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchProfile: (String?) -> Unit,
    /** Opens a bot's chat, by the bot and the stored session to resume, with how far it had been read when it has new messages. */
    onOpenBot: (bot: Bot, storedSessionId: String, readUpTo: Double?) -> Unit,
    /** Opens one of a bot's other conversations, in the bot's profile, by id and title. */
    onOpenBotSession: (Bot, String, String) -> Unit,
    /** Starts a throwaway chat in a bot's profile. */
    onNewBotChat: (Bot) -> Unit,
    /** Opens a bot's own page: null makes a new bot. From there [routines] opens what it does by itself, a page of this list. */
    onEditBot: (bot: Bot?, routines: () -> Unit) -> Unit,
    /** A bot was deleted, e.g. to leave its chat if it was open. */
    onBotDeleted: (Bot) -> Unit,
    /** Opens a hosted room from the Rooms section. */
    onOpenRoom: (Room) -> Unit = {},
    /** Opens a Desktop room's read-only copy from the "On Desktop" group. */
    onOpenDesktopRoom: (DesktopRoom) -> Unit = {},
    /** Opens a plugin's page over the app, from the Plugins page. */
    onOpenPlugin: (DashboardPlugin) -> Unit = {},
    /** The open chat has a turn running. */
    selectedRunning: Boolean = false,
    /** A tapped Inbox notification the app passed on: the Inbox opens, at its run; [onInboxLinkTaken] once it has. */
    inboxLink: InboxLink? = null,
    onInboxLinkTaken: (InboxLink) -> Unit = {},
    /** Opens a chat about an Inbox report: the run's own, or a new one in its profile with the report attached. */
    onOpenReportChat: (ReportChat) -> Unit = {},
    /** Where the pages show beside the docked sidebar on a desktop; null keeps them in the sidebar. */
    mainPage: MainPageSlot? = null,
    onRestoreSubscriptionUsage: suspend () -> Unit = {},
    /** Kept up to date with the chats this list shows, for the chat options menu's Delete. */
    shownChats: ShownChats = remember { ShownChats() },
    /** The archive's Undo toast shows above the footer: on the phone's drawer, which the window's would reach past. */
    undoToast: Boolean = false,
    /** The open chat's profile: the Bots list's Side chats follow it to its bot. */
    openProfile: String? = null,
    /** Talk, Home's moon on the dock and the cover screen: a voice chat. */
    onTalk: () -> Unit = {},
    /** Opens a chat (or bot) of another signed-in gateway: the app switches to that gateway and opens it there. */
    onOpenAway: (ChatAway) -> Unit = {},
    /** Opens a room made on this device with bots from several gateways (ui/chatlist4/CrossRoomsUi.kt). */
    onOpenCrossRoom: (String) -> Unit = {},
    /** Asks Hermes what was typed on Home's bar, in a new chat: in the project the list shows, when one is picked. */
    onAsk: (words: String, project: Project?) -> Unit = { _, _ -> },
    viewModel: SessionsViewModel = koinViewModel(),
    bots: BotsViewModel = koinViewModel(),
    rooms: RoomsViewModel = koinViewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val pickedMode by bots.mode.collectAsStateWithLifecycle()
    val botsState by bots.state.collectAsStateWithLifecycle()
    val avatars by bots.avatars.collectAsStateWithLifecycle()
    val troubles by bots.troubles.collectAsStateWithLifecycle()
    val failingRoutines by bots.failingRoutines.collectAsStateWithLifecycle()
    val needsYou by bots.needsYou.collectAsStateWithLifecycle()
    val runningBots by bots.runningBots.collectAsStateWithLifecycle()
    val roomsState by rooms.state.collectAsStateWithLifecycle()
    LaunchedEffect(gateway) {
        bots.bind(gateway.gatewayUrl)
    }
    LaunchedEffect(gateway.gatewayUrl, profile) { rooms.bind(gateway.gatewayUrl, profile) }
    SidebarPollingEffect(visible, viewModel::setVisible)
    SidebarPollingEffect(visible, rooms::setVisible)
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val user by viewModel.user.collectAsStateWithLifecycle()
    val profilesRoster by viewModel.roster.collectAsStateWithLifecycle()
    // A bot's ui_meta title (a name its profile id can't carry) names its profile in the header, menu and sheets.
    val roster = remember(profilesRoster, botsState.all) { profilesRoster?.withBotTitles(botsState.all) }
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val background by viewModel.backgroundRoster.collectAsStateWithLifecycle()
    val attentionFilter by viewModel.attentionFilter.collectAsStateWithLifecycle()
    val drafts by viewModel.draftChats.collectAsStateWithLifecycle()
    val otherGateways by viewModel.otherGateways.collectAsStateWithLifecycle()
    // Another gateway's chats, listed beside this one's (upstream #742): each row keyed with its gateway, and by that
    // key the gateway it is on. Read (REST) while the list shows, without a live socket, so they show no running or
    // waiting mark, and offer no actions here that would go to the wrong gateway.
    val (otherRows, others) = remember(otherGateways) { foreignRows(otherGateways) }
    // Sort and filter (upstream #741, ChatListFilters.kt): the sheet's model and scheduled-runs filters, the Show
    // filter, and an order other than the gateway's own, which makes the list one flat list.
    var filterOpen by remember { mutableStateOf(false) }
    // Catch-up's deck of the chats that wait or have unread replies (chatnav4/ChatNav4CatchUp.kt).
    var catchUpOpen by remember { mutableStateOf(false) }
    val listScope = ChatListScope(state.model, state.hideScheduled)
    val listFiltered = attentionFilter != AttentionFilter.All || listScope.active
    val ordered = state.sort != ChatSort.Recent || !state.pinsFirst
    val keeps: (SessionSummary) -> Boolean = { s -> s.matchesList(listScope) && attentionFilter.keeps(s, statuses[s.id], s.id in drafts) }
    val sideChats = rememberSideChats(gateway.gatewayUrl, openProfile, botsState.all, visible)
    val settingsStore = koinInject<SettingsStore>()
    val settings = settingsStore.settings.collectAsStateWithLifecycle().value
    val pinnedCollapsed = settings?.pinnedCollapsed ?: false
    val threadsCollapsed = settings?.threadsCollapsed ?: false
    val projectsAsDropdown = settings?.projectsAsDropdown ?: false
    // Settings › Chat list › Other gateways' chats (on unless turned off).
    val otherGatewaysOn = settings?.chatList4?.otherGatewaysChats ?: true
    LaunchedEffect(otherGatewaysOn) { viewModel.setOtherGatewaysShown(otherGatewaysOn) }
    // The other gateways' bots in the Bots roster (ui/chatlist4/AwayRoster.kt), read only while the roster shows.
    // Rooms made on this device with bots from several gateways (ui/chatlist4/CrossRoomsUi.kt).
    val crossRooms = dev.hermeskotlin.ui.chatlist4.rememberCrossRooms()
    var newCrossRoomOpen by remember { mutableStateOf(false) }
    val crossRoomScope = rememberCoroutineScope()
    val awayBots = dev.hermeskotlin.ui.chatlist4.rememberAwayBots(
        gateway.gatewayUrl,
        shown = visible && pickedMode == SidebarMode.Bots && (settings?.chatList4?.otherGatewaysBots ?: true),
    )
    // Luna's Home and wide sidebar (ui/shell, ui/home); the old sidebar in previews and tests that draw it alone.
    val listMode = LocalLunaListMode.current
    val luna = listMode != LunaListMode.Classic
    // Without its switch, the sidebar shows the view picked in Settings, whatever was last picked on this gateway.
    // Luna's Bots is a filter chip, always there.
    val modeSwitch = luna || (settings?.sidebarModeSwitch ?: true)
    val mode = if (luna) pickedMode else settings?.sidebarMode(pickedMode) ?: pickedMode
    // The bots' side is read from the gateway only while it shows, so the view model shows it too; not kept as
    // the gateway's pick, which stays for when the switch is back.
    LaunchedEffect(modeSwitch, mode, pickedMode) {
        if (!modeSwitch && pickedMode != mode) bots.setMode(mode, remember = false)
    }
    // The switch back: the side last picked with it, not the one Settings held the sidebar on.
    // With the switch every pick is remembered, so this changes nothing then; it's done whenever the switch shows,
    // not only on a change seen here, which a sidebar drawn afresh with the switch back would miss.
    LaunchedEffect(modeSwitch) {
        if (modeSwitch) bots.showRemembered()
    }
    /** A side picked by the switch, or for search or a page; without the switch the view stays where Settings put it. */
    val pickMode: (SidebarMode) -> Unit = { if (modeSwitch) bots.setMode(it) }
    val pushAvailable = koinInject<PushSetup>().available
    val navPages = remember(settings?.sidebarNav, settings?.sidebarNavHidden, pushAvailable) {
        shownNavPages(settings, isDesktop, pushAvailable)
    }
    var profilesOpen by remember { mutableStateOf(false) }
    // Home's chips narrow the chats to the Unread or Pinned ones; Bots and Archived are the lists they always were.
    var homeNarrow by rememberSaveable { mutableStateOf(LunaHomeFilter.All) }
    // Luna's menu sheet and Edit this menu (ui/shell/LunaMenu.kt); All chats on the cover screen.
    var menuOpen by remember { mutableStateOf(false) }
    var editMenuOpen by remember { mutableStateOf(false) }
    var coverAll by rememberSaveable { mutableStateOf(false) }

    var searchOpen by remember { mutableStateOf(false) }
    var searchFocusAsks by remember { mutableIntStateOf(0) }
    val searchList = remember { ListFocus() }
    var scheduledOpen by remember { mutableStateOf(false) }
    var inboxOpen by remember { mutableStateOf(false) }
    // A tapped Inbox notification, passed on by the app once it opened the drawer: the Inbox, at that run. The
    // page takes the key and opens the run itself.
    var inboxOpenKey by remember { mutableStateOf<String?>(null) }
    // The badge is this gateway's Inbox: the store is bound here too, so it counts before the Inbox is opened.
    val inboxStore = koinInject<InboxStore>()
    val chatHost = koinInject<ChatHost>()
    LaunchedEffect(gateway) { inboxStore.bind(gateway.gatewayUrl.value) }
    val inboxKept = inboxStore.state.collectAsStateWithLifecycle().value
    val inboxUnread = if (inboxStore.bound == gateway.gatewayUrl.value) inboxKept.unread else 0
    var capabilitiesOpen by remember { mutableStateOf(false) }
    var configOpen by remember { mutableStateOf(false) }
    // A desktop reads Hermes's config a little after it starts, so Config opens on it rather than on a wait for the
    // gateway. The page's own view model, shared through this screen's store; opening it then only refreshes.
    if (isDesktop) {
        val config: ConfigViewModel = koinViewModel()
        LaunchedEffect(gateway, profile) {
            delay(CONFIG_PREFETCH_DELAY)
            config.bind(gateway, profile)
        }
    }
    var pluginsOpen by remember { mutableStateOf(false) }
    var insightsOpen by remember { mutableStateOf(false) }
    /** The project whose folder's files are showing, if any. */
    var filesProject by remember { mutableStateOf<Project?>(null) }
    var magpieOpen by remember { mutableStateOf(false) }
    /** Every profile's chats, or the saved messages, in place of the list (chats3/ChatsPages.kt). */
    var chats3Page by remember { mutableStateOf<dev.hermeskotlin.ui.chats3.Chats3Page?>(null) }
    /** The fleet board or the Bot Arena, in place of the list (roomsbots/RoomsBotsPages.kt). */
    var roomsBotsPage by remember { mutableStateOf<dev.hermeskotlin.ui.roomsbots.RoomsBotsPage?>(null) }
    // Hub › Today: the proactive assistant's page (ui/proactive/TodayPage.kt).
    var todayOpen by remember { mutableStateOf(false) }
    val pageInMain = mainPage?.enabled == true
    // Restore only quota when it was on screen; leave the drawer and other Hub pages at their usual defaults.
    var subscriptionUsageOpen by rememberSaveable(stateSaver = Saver(
        save = { it && if (pageInMain) mainPage?.key == "subscription-usage" else visible && !searchOpen },
        restore = { it },
    )) { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (subscriptionUsageOpen && !pageInMain) onRestoreSubscriptionUsage() }
    /** The Hub tab in the bottom dock is showing instead of Chats or Bots. */
    var hubOpen by remember { mutableStateOf(subscriptionUsageOpen) }
    /** The bot whose routines are showing. */
    var routinesOf by remember { mutableStateOf<Bot?>(null) }
    val history = viewModel.binding.collectAsStateWithLifecycle().value?.takeIf { it.gateway == gateway && it.profile == profile }
    val duplicate: (SessionSummary) -> Unit = { if (history != null) viewModel.duplicateChat.duplicate(history, it) }
    var actionTarget by remember(history) { mutableStateOf<SessionSummary?>(null) }
    var renameTarget by remember { mutableStateOf<SessionSummary?>(null) }
    var moveTarget by remember { mutableStateOf<SessionSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<SessionSummary?>(null) }
    var selection by remember { mutableStateOf(SelectionState()) }
    var deleteManyTarget by remember { mutableStateOf<List<SessionSummary>>(emptyList()) }
    // Bulk archive (after asking) and move to a project (chats3).
    var bulkArchive by remember { mutableStateOf<List<SessionSummary>>(emptyList()) }
    var bulkArchiveTo by remember { mutableStateOf(true) }
    var bulkMove by remember { mutableStateOf<List<SessionSummary>>(emptyList()) }
    // The list's source, folder and Done chips, and the chat whose folder is being picked (ChatListLens.kt).
    val chatLens = rememberChatListLens(gateway.url)
    var folderPick by remember { mutableStateOf<String?>(null) }
    val markDoneWord = stringResource(Res.string.port2_folders_mark_done)
    val markNotDoneWord = stringResource(Res.string.port2_folders_mark_not_done)
    val moveFolderWord = stringResource(Res.string.port2_folders_move)
    // Row swipes: Recent and search pin (right) and archive (left); Archived unarchives (right) and deletes
    // (left), which asks first, as the actions sheet's Delete does.
    val pinWord = stringResource(Res.string.sessions_pin)
    val unpinWord = stringResource(Res.string.sessions_unpin)
    val markReadWord = stringResource(Res.string.sessions_mark_read)
    val markUnreadWord = stringResource(Res.string.sessions_mark_unread)
    val archiveWord = stringResource(Res.string.sessions_archive)
    val unarchiveWord = stringResource(Res.string.sessions_unarchive)
    val deleteWord = stringResource(Res.string.sessions_delete)
    val renameWord = stringResource(Res.string.sessions_rename)
    val duplicateWord = stringResource(Res.string.branch85_duplicate)
    val moveProjectWord = stringResource(Res.string.sessions_move_to_project)
    val selectWord = stringResource(Res.string.sessions_select)
    val openInWindowWord = stringResource(Res.string.sessions_open_in_new_window)
    val makeThreadWord = stringResource(Res.string.sessions_make_a_thread)
    val pinSwipe = { s: SessionSummary ->
        if (s.id in others) null
        else if (s.pinned) SwipeAction(unpinWord, Glyphs.PinOff, SwipeKind.Pin) { viewModel.togglePinned(s) }
        else SwipeAction(pinWord, Glyphs.Pin, SwipeKind.Pin) { viewModel.togglePinned(s) }
    }
    val archiveSwipe = { s: SessionSummary ->
        if (s.id in others) null
        else if (s.archived) SwipeAction(unarchiveWord, Glyphs.ArchiveRestore, SwipeKind.Archive) { viewModel.toggleArchived(s) }
        else SwipeAction(archiveWord, Glyphs.Archive, SwipeKind.Archive) { viewModel.toggleArchived(s) }
    }
    val deleteSwipe = { s: SessionSummary -> if (s.id in others) null else SwipeAction(deleteWord, Glyphs.Trash2, SwipeKind.Delete) { deleteTarget = s } }
    var projectActions by remember(gateway.gatewayUrl, profile) { mutableStateOf<Project?>(null) }
    // The button a desktop menu was opened from, for it to hang from; null for a right-click, which opens it at the pointer.
    var projectAnchor by remember { mutableStateOf<Rect?>(null) }
    var accountAnchor by remember { mutableStateOf<Rect?>(null) }
    // Where the desktop's account row is; a plain holder, read only when it's clicked.
    val accountRow = remember { arrayOfNulls<Rect>(1) }
    var renameProject by remember { mutableStateOf<Project?>(null) }
    var deleteProject by remember { mutableStateOf<Project?>(null) }
    var newProject by remember { mutableStateOf<ProjectDraft?>(null) }
    var creatingProject by remember { mutableStateOf(false) }
    var createProjectError by remember { mutableStateOf<Said?>(null) }
    var accountOpen by remember { mutableStateOf(false) }
    var newRoomOpen by remember { mutableStateOf(false) }
    val threads by viewModel.threads.collectAsStateWithLifecycle()
    var threadActions by remember(history) { mutableStateOf<ThreadRow?>(null) }
    var renameThread by remember { mutableStateOf<ChatThread?>(null) }
    var freshThread by remember { mutableStateOf<ChatThread?>(null) }
    var reorderingThreads by remember { mutableStateOf(false) }

    fun closeSearch() {
        searchOpen = false
        viewModel.query.clearText()
    }

    // The pages open beside a docked sidebar on the desktop, where it stays the list: any one opened puts the last away.
    fun closePages() {
        // Both scheduled views can change a bot's routines.
        if (scheduledOpen || routinesOf != null) bots.refreshRoutines()
        scheduledOpen = false
        inboxOpen = false
        routinesOf = null
        capabilitiesOpen = false
        configOpen = false
        pluginsOpen = false
        insightsOpen = false
        filesProject = null
        magpieOpen = false
        subscriptionUsageOpen = false
        chats3Page = null
        roomsBotsPage = null
        todayOpen = false
    }
    LaunchedEffect(inboxLink) {
        val link = inboxLink ?: return@LaunchedEffect
        if (!link.current()) { onInboxLinkTaken(link); return@LaunchedEffect }
        if (pageInMain) closePages()
        inboxOpen = true
        inboxOpenKey = link.key
        onInboxLinkTaken(link)
    }
    val pageOpen = scheduledOpen || inboxOpen || routinesOf != null || capabilitiesOpen || configOpen || pluginsOpen || insightsOpen || magpieOpen || subscriptionUsageOpen || filesProject != null || chats3Page != null || roomsBotsPage != null || todayOpen

    // Luna's menu and the wide sidebar's rows hold Hub's pages: no Hub tab there.
    val showHubTab = navPages.isNotEmpty() && !luna
    LaunchedEffect(showHubTab) { if (!showHubTab) hubOpen = false }
    // The Bots tab cannot show while Hub is open.
    SidebarPollingEffect(visible && !(hubOpen && showHubTab), bots::setVisible)
    val sidebarTab = when {
        hubOpen && showHubTab -> MobileSidebarTab.Hub
        mode == SidebarMode.Bots -> MobileSidebarTab.Bots
        else -> MobileSidebarTab.Chats
    }
    val sidebarTabs = buildList {
        if (modeSwitch || mode == SidebarMode.Chats) add(MobileSidebarTab.Chats)
        if (modeSwitch || mode == SidebarMode.Bots) add(MobileSidebarTab.Bots)
        if (showHubTab) add(MobileSidebarTab.Hub)
    }
    val selectSidebarTab: (MobileSidebarTab) -> Unit = { tab ->
        closePages()
        when (tab) {
            MobileSidebarTab.Chats -> {
                hubOpen = false
                pickMode(SidebarMode.Chats)
            }
            MobileSidebarTab.Bots -> {
                hubOpen = false
                pickMode(SidebarMode.Bots)
            }
            MobileSidebarTab.Hub -> hubOpen = true
        }
    }

    val dockFocus = remember { MobileSidebarTab.entries.associateWith { FocusRequester() } }
    val inputMode = LocalInputModeManager.current
    var returnDockFocus by remember { mutableStateOf<MobileSidebarTab?>(null) }
    fun restoreHubOnBack() {
        if (isDesktop && hubOpen && inputMode.inputMode == InputMode.Keyboard) {
            returnDockFocus = MobileSidebarTab.Hub
        }
    }
    fun backFromPage() {
        restoreHubOnBack()
        closePages()
    }

    // Android Back steps out of Archived and Hub. On desktop, Escape leaves Hub when focus is in the
    // sidebar (handled below), and closes an open page even when its docked sidebar is folded away.
    val filterBacks = !isDesktop && state.filter != SessionListFilter.Recent
    val hubBacks = !isDesktop && hubOpen && showHubTab
    // Home narrowed to some of its chats is a page of its own, under a title that says which; Back shows them all again.
    val home = listMode == LunaListMode.Home
    val narrowedTo: String? = when {
        !home || mode == SidebarMode.Bots || state.filter != SessionListFilter.Recent -> null
        state.project != null -> state.project.label
        homeNarrow != LunaHomeFilter.All -> stringResource(homeNarrow.words)
        attentionFilter != AttentionFilter.All -> stringResource(attentionFilter.label)
        state.model != null || chatLens.lens.active -> stringResource(Res.string.luna_shell_dest_chats)
        else -> null
    }
    fun showAllChats() {
        homeNarrow = LunaHomeFilter.All
        if (attentionFilter != AttentionFilter.All) viewModel.setAttentionFilter(AttentionFilter.All)
        if (state.project != null) viewModel.selectProject(null)
        if (state.model != null) viewModel.setModel(null)
        chatLens.lens = ChatListLens()
    }
    val chipBacks = luna && !isDesktop && (homeNarrow != LunaHomeFilter.All || narrowedTo != null || mode == SidebarMode.Bots)
    PlatformBackHandler(enabled = visible && (selection.active || searchOpen || pageOpen || filterBacks || hubBacks || chipBacks) || pageInMain && pageOpen) {
        when {
            selection.active && visible -> selection = selection.clear()
            searchOpen && visible -> closeSearch()
            pageOpen -> backFromPage()
            filterBacks -> viewModel.setFilter(SessionListFilter.Recent)
            chipBacks -> {
                showAllChats()
                pickMode(SidebarMode.Chats)
            }
            else -> hubOpen = false
        }
    }
    LaunchedEffect(gateway, profile) { viewModel.bind(gateway, profile) }
    var wasVisible by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible && !wasVisible) viewModel.refreshQuietly()
        wasVisible = visible
    }
    // Consume before the callback: the route changes on it, and the view model outlives the screen,
    // so a stale flag must not bounce the next mount after a fresh sign-in.
    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            viewModel.consumeSessionExpired()
            onSessionExpired()
        }
    }
    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(4_000)
            viewModel.dismissMessage()
        }
    }

    val projectIndex = remember(state.projects) { ProjectIndex(state.projects) }
    val lensListed = chatLens.kept(state.listed)
    val sections = remember(threads, lensListed, state.sessions, state.project, projectIndex) {
        threadSections(threads, lensListed, state.sessions, state.project, projectIndex)
    }
    // The thread rows as the section shows them; moving one goes past its neighbour here, not in the whole list.
    // Unread and Pinned narrow the chats; a chat is unread with a reply not yet read.
    val homeKeeps: (SessionSummary) -> Boolean = { s ->
        when (homeNarrow) {
            LunaHomeFilter.Unread -> statuses[s.id]?.newReply == true
            LunaHomeFilter.Pinned -> s.pinned
            else -> true
        }
    }
    val homeNarrowed = luna && homeNarrow != LunaHomeFilter.All
    val shownThreads = sections.threads.filter { keeps(it.session) && (!homeNarrowed || homeKeeps(it.session)) }
    // Sorting moves thread chats into the plain list. They still use thread actions, never bulk chat actions.
    val sortedThreads = if (ordered && !searchOpen && state.filter == SessionListFilter.Recent) {
        shownThreads.associateBy { it.session.id }
    } else emptyMap()
    val openHere: (SessionSummary) -> Unit = {
        val away = others[it.id]
        if (away != null) {
            // Another gateway's chat: the app switches to that gateway and opens the chat there.
            onOpenAway(ChatAway.Chat(away.gateway, away.session))
        } else {
            // The viewport decides when the new messages have actually been read.
            val readUpTo = viewModel.readUpTo(it)
            onOpenSession(it, readUpTo)
        }
        if (searchOpen) closeSearch()
    }
    // Another gateway's chat: the row sheet's actions (pin, archive, rename, delete) would go to the gateway in
    // use, so none is offered here; a tap opens the chat on its own gateway.
    val rowActions: (SessionSummary) -> Unit = { chat ->
        val thread = sortedThreads[chat.id]
        if (thread != null) threadActions = thread else if (chat.id !in others) actionTarget = chat
    }
    // Another gateway's row names where its chat is in a badge ("Box · ops"); this gateway's rows stay unlabelled.
    val originOf: (SessionSummary) -> String? = { s -> others[s.id]?.let { away -> chatOriginBadge(away.gateway.label, away.profile) } }
    // A click with keys held, on the desktop: pin, archive, or the chat in a window of its own.
    val windowInfo = LocalWindowInfo.current
    val shortcutBus = LocalShortcuts.current
    // The chat in a window of its own; where no window can open (a phone), it opens as a plain click does.
    val popOut: (SessionSummary) -> Unit = { s ->
        // Another gateway's chat opens by switching to it, not in a window of this gateway's chat.
        if (s.id in others) openHere(s) else {
            // Opening a window preserves the unread boundary too.
            val readUpTo = viewModel.readUpTo(s)
            val popped = shortcutBus.fire(Shortcut.PopOut(ChatTarget(gateway, s.id, s.displayTitle, profile = profile, readUpTo = readUpTo)))
            if (!popped) openHere(s) else if (s.id == selectedId) onNewChat(null)
        }
    }
    // A chat a window of its own shows comes forward there, so no chat runs in two windows at once.
    val windowed by chatHost.sideChats.collectAsStateWithLifecycle()
    val open: (SessionSummary) -> Unit = { s -> if (isDesktop && s.id in windowed) popOut(s) else openHere(s) }
    // Use the run's owner, not the profile displaying the jobs page, including when raising its window.
    val popOutRun: (ReportChat) -> Unit = { report ->
        val target = ChatTarget(gateway, report.storedSessionId, report.title, profile = report.profile)
        if (!shortcutBus.fire(Shortcut.PopOut(target))) onOpenReportChat(report)
        else if (report.storedSessionId == selectedId && report.profile == profile) onNewChat(null)
    }
    val openRun: (ReportChat) -> Unit = { report ->
        if (isDesktop && report.storedSessionId in windowed) popOutRun(report) else onOpenReportChat(report)
    }
    // Opens a chat of any profile from this port's pages and search (chats3/ChatsPages.kt).
    val chats3Opener = dev.hermeskotlin.ui.chats3.Chats3Opener(roster?.active(profile)?.name ?: profile, openHere = { s -> open(s) }, openInProfile = onOpenBotSession)
    // A chat open here (even under a page) or in a window of its own is being read, so it can't be marked unread.
    val readMarkOf: (SessionSummary) -> Boolean? = { s ->
        statuses[s.id].readMark(open = s.id in chatsBeingRead(openSessionId, if (isDesktop) windowed else emptySet()))
    }
    val click: (SessionSummary) -> Unit = click@{ s ->
        // Another gateway's chat opens on its own gateway, whatever keys are held.
        if (s.id in others) return@click openHere(s)
        if (!isDesktop) return@click open(s)
        val keys = windowInfo.keyboardModifiers
        when (rowClick(shift = keys.isShiftPressed, primary = keys.isCtrlPressed || keys.isMetaPressed, alt = keys.isAltPressed)) {
            RowClick.Open -> open(s)
            RowClick.Pin -> viewModel.togglePinned(s)
            RowClick.Archive -> viewModel.toggleArchived(s)
            RowClick.NewWindow -> popOut(s)
        }
    }
    val recentNow = Clock.System.now().toEpochMilliseconds()
    // Rendering, keyboard navigation and bulk actions must use the same narrowed set.
    val recentChats = sections.others.filter { keeps(it) && (!homeNarrowed || homeKeeps(it)) }
    // Narrowed or ordered otherwise, the list is one plain list: what's waiting doesn't jump to the top.
    val (priority, remaining) = if (!listFiltered && !ordered && !homeNarrowed && !selection.active) {
        splitPriorityWaiting(recentChats, statuses)
    } else {
        emptyList<SessionSummary>() to recentChats
    }
    val (recentPinned, recentUnpinned) = remaining.partition { it.pinned }
    val visibleRecent = if (ordered) {
        // A thread's chat shows under the thread's name, as the Threads section names it.
        sortChats(shownThreads.map { it.session.copy(title = it.thread.name) } + recentChats, state.sort, state.pinsFirst)
    } else {
        priority +
            visibleThreads(shownThreads, threadsCollapsed, selectedId, statuses, drafts).map { it.session } +
            visiblePinned(recentPinned, pinnedCollapsed, selectedId, statuses, drafts, selection.ids) +
            groupByDateBucket(recentUnpinned, recentNow).flatMap { it.second }
    }
    // The sidebar and desktop navigation use the same visible row order.
    val listed = when {
        isDesktop && sidebarTab == MobileSidebarTab.Hub && MobileSidebarTab.Chats !in sidebarTabs -> emptyList()
        isDesktop -> visibleRecent
        else -> shownThreads.map { it.session } + recentChats
    }
    fun openShortcutChat(session: SessionSummary) {
        if (isDesktop && sidebarTab == MobileSidebarTab.Hub && MobileSidebarTab.Chats in sidebarTabs) {
            selectSidebarTab(MobileSidebarTab.Chats)
        }
        open(session)
    }
    SideEffect {
        shownChats.rows = {
            chatsInView(
                recent = visibleRecent,
                others = sections.others,
                filtered = state.sessions,
                results = state.searchResults,
                searchOpen = searchOpen,
                recentFilter = state.filter == SessionListFilter.Recent,
                botsSide = sidebarTab != MobileSidebarTab.Chats,
                visible = visible,
                desktop = isDesktop,
            )
        }
        // A chat in a window of its own never also opens in the main window.
        shownChats.windowed = { if (isDesktop) windowed else emptySet() }
    }
    val modals = LocalOpenModals.current
    ShortcutHandler { shortcut ->
        when (shortcut) {
            // Left to the app too, which shows the sidebar if it's put away.
            Shortcut.SearchChats -> false.also {
                if (selection.active) selection = selection.clear()
                if (mode != SidebarMode.Chats) pickMode(SidebarMode.Chats)
                hubOpen = false
                searchOpen = true
                searchFocusAsks++
            }
            // Not behind a dialog or sheet: the chat it's about would change under it. Taken then, so nothing else steps.
            Shortcut.NextChat, Shortcut.PreviousChat -> modals.any || listed.isNotEmpty().also {
                if (it) openShortcutChat(listed[stepChat(listed.indexOfFirst { s -> s.id == openSessionId }, listed.size, forward = shortcut == Shortcut.NextChat)])
            }
            is Shortcut.OpenChatAt -> modals.any || listed.getOrNull(shortcut.index)?.let(::openShortcutChat) != null
            is Shortcut.OpenListed -> state.sessions.firstOrNull { it.id == shortcut.id }?.let(::openShortcutChat) != null
            // A page from the palette, in place of whatever the sidebar shows. Left to the app too, as search is.
            is Shortcut.Go -> false.also {
                if (searchOpen) closeSearch()
                hubOpen = false
                closePages()
                if (state.filter != SessionListFilter.Recent) viewModel.setFilter(SessionListFilter.Recent)
                homeNarrow = LunaHomeFilter.All
                when (shortcut.page) {
                    SidebarPage.Chats -> pickMode(SidebarMode.Chats)
                    SidebarPage.Bots -> pickMode(SidebarMode.Bots)
                    SidebarPage.Inbox -> inboxOpen = true
                    SidebarPage.Scheduled -> scheduledOpen = true
                    SidebarPage.Archived -> {
                        pickMode(SidebarMode.Chats)
                        viewModel.setFilter(SessionListFilter.Archived)
                    }
                    SidebarPage.Capabilities -> capabilitiesOpen = true
                    SidebarPage.Config -> configOpen = true
                    SidebarPage.Plugins -> pluginsOpen = true
                    SidebarPage.Insights -> insightsOpen = true
                    SidebarPage.SubscriptionUsage -> subscriptionUsageOpen = true
                    SidebarPage.Magpie -> magpieOpen = true
                    SidebarPage.Today -> todayOpen = true
                }
            }
            // Luna's menu and its editor, from the palette; left to the app too, which shows the list.
            Shortcut.LunaMenu -> false.also { if (luna) menuOpen = true }
            Shortcut.LunaEditMenu -> false.also { if (luna) editMenuOpen = true }
            else -> false
        }
    }
    val openAccount = {
        accountOpen = true
        viewModel.refreshProfiles()
    }
    // A right-click on a chat, on the desktop: its actions in a menu at the pointer, as the long-press sheet has them.
    val rowMenu: ((SessionSummary) -> List<RowMenuItem>)? = if (!isDesktop) null else menu@{ s ->
        if (s.id in others) return@menu emptyList()
        listOfNotNull(
            RowMenuItem(openInWindowWord, Glyphs.AppWindow) { popOut(s) }.takeIf { !s.archived },
            RowMenuItem(selectWord, Glyphs.ListChecks) { selection = selection.start(s.id) }.takeUnless { s.id in sortedThreads },
            RowMenuItem(if (s.pinned) unpinWord else pinWord, if (s.pinned) Glyphs.PinOff else Glyphs.Pin) { viewModel.togglePinned(s) }
                .takeIf { canTogglePinned(s) },
            readMarkOf(s)?.let { unread ->
                RowMenuItem(if (unread) markUnreadWord else markReadWord, if (unread) Glyphs.CircleDot else Glyphs.Check) {
                    viewModel.setUnread(s, unread)
                }
            },
            RowMenuItem(renameWord, Glyphs.Pencil, key = Key.F2) { renameTarget = s },
            RowMenuItem(duplicateWord, Glyphs.GitBranch) { duplicate(s) }.takeIf { s.canBranchStored },
        ) + chatFolderMenuItems(chatLens, s.id, markDoneWord, markNotDoneWord, moveFolderWord) { folderPick = it } + listOfNotNull(
            // Only where another project has a folder to move it into.
            RowMenuItem(moveProjectWord, Glyphs.FolderInput) { moveTarget = s }
                .takeIf { canMoveSessionToProject(s, state.projects) },
            RowMenuItem(makeThreadWord, Glyphs.Hash) { viewModel.makeThread(s) }
                .takeIf { !s.archived && threads.none { t -> t.holds(s) } },
            RowMenuItem(if (s.archived) unarchiveWord else archiveWord, if (s.archived) Glyphs.ArchiveRestore else Glyphs.Archive) {
                viewModel.toggleArchived(s)
            },
            RowMenuItem(deleteWord, Glyphs.Trash2, destructive = true, key = Key.Delete) { deleteTarget = s },
        )
    }

    val pageKey = when {
        filesProject != null -> "files:${filesProject?.id}"
        inboxOpen -> "inbox"
        scheduledOpen -> "scheduled"
        routinesOf != null -> "routines:${routinesOf?.name}"
        capabilitiesOpen -> "capabilities"
        configOpen -> "config"
        pluginsOpen -> "plugins"
        insightsOpen -> "insights"
        magpieOpen -> "magpie"
        subscriptionUsageOpen -> "subscription-usage"
        chats3Page != null -> "chats3:${chats3Page?.name}"
        roomsBotsPage != null -> "roomsbots:${roomsBotsPage?.name}"
        todayOpen -> "today"
        else -> null
    }
    // Switching gateway, profile, filter, side, Hub or opening a subpage ends selection so ids from one view never act on another.
    LaunchedEffect(gateway, profile, state.filter, mode, pageKey, hubOpen) {
        if (selection.active) selection = selection.clear()
        if (deleteManyTarget.isNotEmpty()) deleteManyTarget = emptyList()
    }
    // Chats currently selectable in this view; Threads and hidden collapsed Pinned rows stay outside Select all.
    val selectableSessions = when {
        searchOpen && state.searchResults != null -> state.searchResults
        searchOpen && isDesktop -> sections.others
        state.filter == SessionListFilter.Recent -> if (ordered) sortChats(recentChats, state.sort, state.pinsFirst) else {
            val (pinned, rest) = recentChats.partition { it.pinned }
            visiblePinned(pinned, pinnedCollapsed, selectedId, statuses, drafts, selection.ids) + rest
        }
        else -> state.sessions.filter(keeps)
    }
    LaunchedEffect(selectableSessions) {
        if (selection.active) {
            val pruned = selection.retain(selectableSessions.mapTo(HashSet()) { it.id })
            if (pruned != selection) selection = pruned
        }
    }
    val selectedSessions = if (selection.active) selectableSessions.filter { it.id in selection.ids } else emptyList()
    // Another gateway's chats stay out of multi-select: every bulk action goes to this gateway.
    val startSelect: (SessionSummary) -> Unit = { chat ->
        if (chat.id in sortedThreads) rowActions(chat) else if (chat.id !in others) selection = selection.start(chat.id)
    }
    val toggleSelect: (SessionSummary) -> Unit = { if (it.id !in others) selection = selection.toggle(it.id) }
    // Beside the sidebar, a page stays live while the sidebar is folded away.
    val pageVisible = visible || pageInMain
    val pageView: @Composable () -> Unit = {
        val bot = routinesOf
        val files = filesProject
        when {
            files != null -> ProjectFilesPage(gateway.gatewayUrl, profile, files.label, files.path.orEmpty(), onBack = { filesProject = null })
            inboxOpen -> InboxPage(
                gateway = gateway,
                visible = pageVisible,
                onBack = { backFromPage() },
                // What the Inbox needs (Notifications anywhere, a newer plugin) is on Settings › Notifications & inbox.
                onOpenSettings = {
                    dev.hermeskotlin.ui.settings.LunaSettingsLinks.open(dev.hermeskotlin.ui.settings.LunaSettingsPage.Notifications)
                    onOpenSettings()
                },
                openKey = inboxOpenKey,
                onOpenedKey = { inboxOpenKey = null },
                onOpenChat = onOpenReportChat,
            )
            scheduledOpen -> ScheduledPage(
                gateway = gateway,
                visible = pageVisible,
                selectedId = selectedId,
                onBack = { backFromPage() },
                onOpenRun = openRun,
                onSessionExpired = onSessionExpired,
                onPopOutRun = if (isDesktop) popOutRun else null,
            )
            bot != null -> ScheduledPage(
                gateway = gateway,
                visible = pageVisible,
                selectedId = selectedId,
                onBack = { backFromPage() },
                onOpenRun = openRun,
                onSessionExpired = onSessionExpired,
                owner = RoutineOwner(bot.name, bot.label),
            )
            // Luna: Skills & tools is one page over the profile's skills and tools and the Skills Hub (ui/shell).
            capabilitiesOpen && luna -> dev.hermeskotlin.ui.shell.LunaSkillsToolsHost(gateway, profile, onBack = { backFromPage() }, onSessionExpired = onSessionExpired)
            capabilitiesOpen -> CapabilitiesPage(
                gateway = gateway,
                profile = profile,
                onBack = { backFromPage() },
                onSessionExpired = onSessionExpired,
            )
            configOpen -> ConfigPage(
                gateway = gateway,
                profile = profile,
                onBack = { backFromPage() },
                onSessionExpired = onSessionExpired,
                visible = pageVisible,
            )
            pluginsOpen -> PluginsPage(
                gateway = gateway,
                profile = profile,
                onBack = { backFromPage() },
                onSessionExpired = onSessionExpired,
                onOpenPlugin = onOpenPlugin,
            )
            // Luna: Insights & usage is one page with both halves (ui/shell); switching halves reopens it on the other.
            (insightsOpen || subscriptionUsageOpen) && luna -> dev.hermeskotlin.ui.shell.LunaInsightsUsageHost(
                gateway = gateway,
                profile = profile,
                initial = if (subscriptionUsageOpen) dev.hermeskotlin.ui.shell.LunaInsightsTab.Usage else dev.hermeskotlin.ui.shell.LunaInsightsTab.Insights,
                visible = pageVisible,
                onBack = { backFromPage() },
                onSessionExpired = onSessionExpired,
                onOpenChat = { id, title -> onOpenSession(SessionSummary(id, title = title), null) },
                onTab = { tab ->
                    subscriptionUsageOpen = tab == dev.hermeskotlin.ui.shell.LunaInsightsTab.Usage
                    insightsOpen = tab == dev.hermeskotlin.ui.shell.LunaInsightsTab.Insights
                },
            )
            subscriptionUsageOpen -> SubscriptionUsagePage(gateway, profile, visible = pageVisible, onBack = { backFromPage() })
            insightsOpen -> InsightsPage(
                gateway = gateway,
                profile = profile,
                onBack = { backFromPage() },
                onSessionExpired = onSessionExpired,
                onOpenChat = { id, title -> onOpenSession(SessionSummary(id, title = title), null) },
            )
            magpieOpen -> MagpiePage(
                gateway = gateway,
                profile = profile,
                onBack = { backFromPage() },
                onSessionExpired = onSessionExpired,
            )
            chats3Page != null -> dev.hermeskotlin.ui.chats3.Chats3PageView(chats3Page!!, gateway, profile, roster, chats3Opener, statuses, onBack = { backFromPage() })
            roomsBotsPage != null -> dev.hermeskotlin.ui.roomsbots.RoomsBotsPageView(roomsBotsPage!!, gateway, roster, chats3Opener, statuses, onBack = { backFromPage() })
            todayOpen -> dev.hermeskotlin.ui.proactive.ProactiveTodayPage(
                gateway.gatewayUrl, profile, pageVisible, { backFromPage() },
                remember(gateway, profile) { dev.hermeskotlin.ui.proactive.ProactiveOpener(gateway.gatewayUrl, profile, { onOpenSession(it, null) }, onOpenReportChat) },
            )
        }
    }
    LaunchedEffect(returnDockFocus, pageOpen, state.filter, sidebarTab, sidebarTabs, visible, searchOpen, selection.active) {
        val tab = returnDockFocus ?: return@LaunchedEffect
        returnDockFocus = null
        if (!pageOpen && state.filter == SessionListFilter.Recent && tab == sidebarTab &&
            sidebarTabs.size > 1 && tab in sidebarTabs && visible && !searchOpen && !selection.active
        ) {
            runCatching { dockFocus.getValue(tab).requestFocus() }
        }
    }
    val hubEntries = navPages.mapNotNull { page ->
        if (page == SidebarPage.Chats || page == SidebarPage.Bots) return@mapNotNull null
        HubEntry(
            page,
            navIcon(page),
            stringResource(navLabel(page)),
            stringResource(hubSubtitle(page)),
            badge = inboxUnread.takeIf { page == SidebarPage.Inbox } ?: 0,
            selected = pageInMain && (if (page == SidebarPage.SubscriptionUsage) subscriptionUsageOpen else page.name.lowercase() == pageKey),
        ) {
            closePages()
            when (page) {
                SidebarPage.Inbox -> inboxOpen = true
                SidebarPage.Scheduled -> scheduledOpen = true
                SidebarPage.Archived -> viewModel.setFilter(SessionListFilter.Archived)
                SidebarPage.Capabilities -> capabilitiesOpen = true
                SidebarPage.Plugins -> pluginsOpen = true
                SidebarPage.Insights -> insightsOpen = true
                SidebarPage.SubscriptionUsage -> subscriptionUsageOpen = true
                SidebarPage.Magpie -> magpieOpen = true
                SidebarPage.Config -> configOpen = true
                SidebarPage.Today -> todayOpen = true
                SidebarPage.Chats, SidebarPage.Bots -> Unit
            }
        }
    }
    // Luna: the pages the menu sheet and the wide sidebar's rows open (ui/shell/LunaDestinations.kt), and Home's chips.
    val menuDestinations = remember(settings?.lunaMenuOrder, settings?.lunaMenuHidden, settings?.sidebarNavHidden, pushAvailable) {
        dev.hermeskotlin.ui.shell.lunaMenuShown(settings) { it != LunaDestination.Inbox || !isDesktop || pushAvailable }
    }
    fun openDestination(destination: LunaDestination) {
        if (searchOpen) closeSearch()
        if (selection.active) selection = selection.clear()
        hubOpen = false
        closePages()
        when (destination) {
            LunaDestination.Today -> todayOpen = true
            LunaDestination.Chats -> {
                homeNarrow = LunaHomeFilter.All
                if (state.filter != SessionListFilter.Recent) viewModel.setFilter(SessionListFilter.Recent)
                pickMode(SidebarMode.Chats)
            }
            LunaDestination.BotsRooms -> {
                if (state.filter != SessionListFilter.Recent) viewModel.setFilter(SessionListFilter.Recent)
                pickMode(SidebarMode.Bots)
            }
            LunaDestination.Inbox -> inboxOpen = true
            LunaDestination.Scheduled -> scheduledOpen = true
            LunaDestination.SkillsTools -> capabilitiesOpen = true
            LunaDestination.Plugins -> pluginsOpen = true
            LunaDestination.Config -> configOpen = true
            LunaDestination.InsightsUsage -> insightsOpen = true
            LunaDestination.Magpie -> magpieOpen = true
            LunaDestination.Settings -> onOpenSettings()
        }
    }
    val shownDestination = lunaShownDestination(pageKey, mode == SidebarMode.Bots)
    val narrowHome: (LunaHomeFilter) -> Unit = { to ->
        if (selection.active) selection = selection.clear()
        if (searchOpen) closeSearch()
        closePages()
        homeNarrow = to
        if (state.filter != SessionListFilter.Recent) viewModel.setFilter(SessionListFilter.Recent)
        pickMode(SidebarMode.Chats)
    }
    // The sheet's Show filter: on Luna, Unread and Pinned are Home's own, so the two never disagree.
    val showChosen = when {
        luna && homeNarrow == LunaHomeFilter.Unread -> AttentionFilter.Unread
        luna && homeNarrow == LunaHomeFilter.Pinned -> AttentionFilter.Pinned
        else -> attentionFilter
    }
    val chooseShow: (AttentionFilter) -> Unit = { picked ->
        when {
            luna && picked == AttentionFilter.Unread -> {
                viewModel.setAttentionFilter(AttentionFilter.All)
                narrowHome(LunaHomeFilter.Unread)
            }
            luna && picked == AttentionFilter.Pinned -> {
                viewModel.setAttentionFilter(AttentionFilter.All)
                narrowHome(LunaHomeFilter.Pinned)
            }
            else -> {
                if (luna && homeNarrow != LunaHomeFilter.All) homeNarrow = LunaHomeFilter.All
                viewModel.setAttentionFilter(picked)
            }
        }
    }
    val unreadCount = state.listed.count { statuses[it.id]?.newReply == true }
    val runningHere = state.listed.count { AttentionFilter.Running.keeps(statuses[it.id]) }
    val needsHere = state.listed.count { statuses[it.id]?.needsAttention == true }
    // Where Hermes is, how the link stands and what is wrong with it: over Home's greeting, the menu and the sidebar.
    val profileInUse = roster?.active(profile)?.label?.takeIf { (roster?.profiles?.size ?: 0) > 1 }
    val whereabouts = LunaWhereabouts(
        listOfNotNull(gateway.savedLabel(), profileInUse).joinToString(", "),
        connected = when (connection) {
            is ConnectionState.Connected -> true
            is ConnectionState.Failed, is ConnectionState.SessionExpired -> false
            else -> null
        },
        trouble = connection?.takeIf { it is ConnectionState.Failed || it is ConnectionState.SessionExpired || it is ConnectionState.Reconnecting }?.let { stringResource(connectionWord(it)) },
    )
    val tonight = if (dev.hermeskotlin.designsystem.components.LocalLunaSky.current.realMoon) dev.hermeskotlin.designsystem.components.rememberShownMoon() else null
    // Home's card of what goes on at this moment names some chats itself: the list under it leaves those out.
    val homeWhole = home && narrowedTo == null && mode == SidebarMode.Chats && state.filter == SessionListFilter.Recent && !selection.active && !searchOpen
    val nowChats = if (homeWhole) shownThreads.map { it.session.copy(title = it.thread.name) } + recentChats else emptyList()
    val nowWaiting = splitPriorityWaiting(nowChats, statuses).first
    val nowWorking = nowChats.filter { statuses[it.id]?.running == true && statuses[it.id]?.waiting == null }
    val nowIds = remember(nowWaiting, nowWorking) { lunaNowShown(nowWaiting, nowWorking).let { (waits, works) -> (waits + works).mapTo(HashSet()) { it.id } } }
    val startChat = {
        closePages()
        onNewChat(state.project.takeIf { state.filter == SessionListFilter.Recent })
    }
    val ask: (String) -> Unit = { words ->
        val typed = words.trim()
        val project = state.project.takeIf { state.filter == SessionListFilter.Recent }
        closeSearch()
        if (typed.isEmpty()) onNewChat(project) else onAsk(typed, project)
    }
    // Everything about the list is behind one key, at the end of its first heading or in its page's head.
    var filterAnchor by remember { mutableStateOf<Rect?>(null) }
    val showChanged = listFiltered || ordered || showChosen != AttentionFilter.All || state.project != null || chatLens.lens.active
    val listKey: @Composable RowScope.() -> Unit = { LunaListKey(showChanged, onClick = { at -> filterAnchor = at.takeIf { isDesktop }; filterOpen = true }) }
    val lunaProjects = LunaProjects(
        all = state.projects,
        picked = state.project,
        onPick = { filterOpen = false; viewModel.selectProject(it) },
        onNew = if (state.canMakeProjects) ({ filterOpen = false; newProject = ProjectDraft() }) else null,
        onArchived = if (state.canMakeProjects) ({ filterOpen = false; viewModel.projectEditor.open(gateway.gatewayUrl, profile, null) }) else null,
        onOptions = { project, button -> filterOpen = false; projectAnchor = button; projectActions = project },
    )
    val listPicks = buildList {
        // On Home the page's own title says the first of them.
        if (showChosen != AttentionFilter.All && (narrowedTo == null || state.project != null)) add(LunaPick(stringResource(showChosen.label)) { chooseShow(AttentionFilter.All) })
        state.model?.let { add(LunaPick(it) { viewModel.setModel(null) }) }
        if (state.sort != ChatSort.Recent) add(LunaPick(stringResource(state.sort.label)) { viewModel.setSort(ChatSort.Recent) })
    }
    // What the app itself has to say, over the chats (a backup to make, an update).
    val banners: @Composable () -> Unit = {
        BackupOfferBanner(Modifier.padding(bottom = 8.dp))
        SupportBanner(Modifier.padding(bottom = 8.dp))
        UpdateBanner(Modifier.padding(bottom = 8.dp))
        // The summary across bots, when it's on (ui/proactive/OverviewStrip.kt).
        if (sidebarTab == MobileSidebarTab.Chats) dev.hermeskotlin.ui.proactive.ProactiveOverviewStrip(
            gateway.gatewayUrl, profile, state.sessions.filter { statuses[it.id]?.waiting != null }.map { it.displayTitle },
            Modifier.padding(bottom = 8.dp),
        )
    }
    // The bar: on Home, the Inbox, Today and Bots, not over a search, a selection or the keyboard.
    val imeUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val coverHome = listMode == LunaListMode.Home && dev.hermeskotlin.ui.LocalWindowFit.current == dev.hermeskotlin.ui.WindowFit.Cover &&
        !coverAll && pageKey == null && !searchOpen && !selection.active
    PlatformBackHandler(enabled = visible && coverAll && dev.hermeskotlin.ui.LocalWindowFit.current == dev.hermeskotlin.ui.WindowFit.Cover && pageKey == null && !searchOpen) {
        coverAll = false
    }
    val dockShown = listMode == LunaListMode.Home && !selection.active && !searchOpen && !imeUp && !coverHome &&
        (pageKey == null || inboxOpen || todayOpen)
    val dockPlace = when {
        inboxOpen -> LunaDockPlace.Inbox
        todayOpen -> LunaDockPlace.Today
        mode == SidebarMode.Bots -> LunaDockPlace.Bots
        else -> LunaDockPlace.Chats
    }
    if (pageInMain && mainPage != null) {
        val latest by rememberUpdatedState(pageView)
        DisposableEffect(pageKey) {
            val key = pageKey
            // Scheduled and Config lay a list beside what's open in it, so they take a wider page.
            val wide = key == "scheduled" || key == "config" || key?.startsWith("routines:") == true
            if (key != null) mainPage.show(key, { latest() }, close = { closePages() }, wide = wide)
            onDispose { if (key != null) mainPage.clear(key) }
        }
    }

    // On a phone every page here takes the place of the one before it, on the same sky.
    val forward = if (!home) Modifier else Modifier.comesForward(
        when {
            coverHome -> "cover"
            searchOpen -> "ask"
            pageKey != null -> pageKey
            else -> listOf(mode, state.filter, narrowedTo)
        },
    )
    SidebarFrame(
        // Home stands on the sky, with its stars (Settings › Appearance › Sky); the wide sidebar on its own ground.
        overBar = home,
        fold = rememberHeadFold(pageKey ?: listOf(mode, state.filter, narrowedTo), lunaMotionAllowed()).takeIf { home },
        modifier = Modifier.then(if (home) Modifier.skyBackground(stars = true) else Modifier).onPreviewKeyEvent { event ->
            if (isDesktop && sidebarTab == MobileSidebarTab.Hub && !pageOpen && !searchOpen &&
                !selection.active && state.filter == SessionListFilter.Recent &&
                event.type == KeyEventType.KeyDown && event.key == Key.Escape
            ) {
                returnDockFocus = if (mode == SidebarMode.Bots) MobileSidebarTab.Bots else MobileSidebarTab.Chats
                hubOpen = false
                true
            } else {
                false
            }
        },
    ) { footer ->
        if (coverHome) {
            // The flip phone's cover screen: the moon, the last chats and Talk (ui/home/LunaCoverHome.kt).
            dev.hermeskotlin.ui.home.LunaCoverHome(
                chats = (if (homeNarrowed) sections.others.filter(keeps) else visibleRecent).take(2),
                statuses = statuses,
                onOpen = open,
                onTalk = onTalk,
                onAll = { coverAll = true },
                moon = tonight,
            )
        } else if (pageKey != null && !pageInMain && !searchOpen) {
            // The Inbox and Today keep the bar below them on Home.
            CompositionLocalProvider(LocalBarPlace provides dockShown, LocalPageEnd provides if (dockShown) HorizonBarVeil else 0.dp) {
                Box(
                    Modifier.fillMaxSize().then(forward).then(
                        when {
                            !home -> Modifier
                            dockShown -> Modifier.padding(bottom = LocalFooterInset.current)
                            else -> Modifier.navigationBarsPadding()
                        },
                    ),
                ) { pageView() }
            }
        } else Column(Modifier.fillMaxSize().then(forward)) {
            when {
                selection.active -> SelectionHeader(
                    count = selectedSessions.size,
                    allSelected = selection.allSelected(selectableSessions.map { it.id }),
                    canSelectAll = selectableSessions.isNotEmpty(),
                    onCancel = { selection = selection.clear() },
                    onToggleAll = { selection = selection.toggleAll(selectableSessions.map { it.id }) },
                )
                searchOpen && home -> LunaAskField(viewModel.query, searchFocusAsks, onAsk = { ask(viewModel.query.text.toString()) }, onClose = { closeSearch() })
                searchOpen -> SearchHeader(viewModel, focusAsks = searchFocusAsks, list = searchList, onClose = { closeSearch() }, onSubmit = {
                    // Only results for the words in the box now: none while a search is on its way or still to start.
                    // An empty box shows the recent chats, so Enter opens the first of them.
                    val typed = viewModel.query.text.toString().trim()
                    val shown = when {
                        typed.isEmpty() -> sections.others
                        state.searching || state.searchedFor != typed -> null
                        else -> state.searchResults
                    }
                    shown?.firstOrNull()?.let(open)
                })
                !luna && state.filter != SessionListFilter.Recent -> SubpageHeader(
                    title = stringResource(state.filter.label),
                    onBack = {
                        restoreHubOnBack()
                        viewModel.setFilter(SessionListFilter.Recent)
                    },
                    actions = {
                        if (state.sessions.isNotEmpty()) {
                            IconButton(
                                Glyphs.ListChecks,
                                contentDescription = stringResource(Res.string.sessions_select_chats),
                                onClick = { selection = selection.start() },
                                tint = Theme[colors][textSecondary],
                            )
                        }
                    },
                )
                // Luna: the archived chats, a narrowed Home and the bots head themselves, as any page does. The whole Home
                // begins with the Moon and its greeting, which scroll away with the list; the wide sidebar with the pages.
                luna && state.filter != SessionListFilter.Recent -> LunaPageHead(
                    stringResource(state.filter.label), onBack = { viewModel.setFilter(SessionListFilter.Recent) }, large = home,
                    actions = {
                        if (state.sessions.isNotEmpty()) {
                            IconButton(Glyphs.ListChecks, contentDescription = stringResource(Res.string.sessions_select_chats), onClick = { selection = selection.start() }, tint = Theme[colors][textSecondary])
                        }
                        listKey()
                    },
                )
                home && mode == SidebarMode.Bots -> LunaPageHead(stringResource(Res.string.luna_shell_dest_bots_rooms), onBack = null)
                home && narrowedTo != null -> LunaPageHead(
                    narrowedTo, onBack = { showAllChats() },
                    actions = {
                        val project = state.project
                        if (project != null) {
                            IconButton(Glyphs.Ellipsis, contentDescription = stringResource(Res.string.sessions_project_options, project.label), onClick = { lunaProjects.onOptions(project, null) }, tint = Theme[colors][textSecondary])
                        }
                        listKey()
                    },
                )
                home -> Unit
                luna -> Column(Modifier.fillMaxWidth()) {
                    dev.hermeskotlin.ui.shell.LunaNavTop(whereabouts, tonight, onWhere = { accountAnchor = null; openAccount() }, modifier = Modifier.clearOfWindowControls())
                    dev.hermeskotlin.ui.shell.LunaNavRows(
                        menuDestinations, shownDestination.takeIf { pageInMain || pageKey == null }, inboxUnread, { openDestination(it) },
                        rowHeight = if (isDesktop) 36.dp else 48.dp,
                    )
                    dev.hermeskotlin.ui.shell.LunaNavFind(
                        onSearch = { searchOpen = true }, onNewChat = startChat, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                        keys = if (isDesktop) keysLabel("Ctrl+Shift+F") else null, newChatKeys = if (isDesktop) keysLabel("Ctrl+N") else null,
                    )
                }
                else -> MainHeader(
                    gatewayLabel = gateway.savedLabel(),
                    connection = connection,
                    onAccount = {
                        accountAnchor = null
                        openAccount()
                    },
                    onSettings = onOpenSettings,
                    // Search looks through chats; kept reachable from Chats (and when the switch is off on Bots).
                    onSearch = { searchOpen = true }.takeIf {
                        sidebarTab == MobileSidebarTab.Chats || (!modeSwitch && sidebarTab == MobileSidebarTab.Bots)
                    },
                    profiles = roster?.profiles.orEmpty(),
                    activeProfile = roster?.active(profile)?.name,
                    // Profiles made or removed on the host since show up, as the account sheet's do.
                    onOpenMenu = viewModel::refreshProfiles,
                    onFilters = { filterOpen = true }.takeIf { sidebarTab == MobileSidebarTab.Chats },
                    filtersActive = listFiltered || ordered,
                    onProfile = { picked -> onSwitchProfile(profileToStore(picked, roster)) },
                    onOpenGateways = onOpenGateways,
                )
            }
            // On the whole Home they are in the list, under its greeting.
            if (!homeWhole && !selection.active && !searchOpen && state.filter == SessionListFilter.Recent) {
                if (sidebarTab == MobileSidebarTab.Chats || (isDesktop && sidebarTab == MobileSidebarTab.Bots)) {
                    Column(Modifier.padding(horizontal = 12.dp)) { banners() }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                val searchResults = state.searchResults
                when {
                    !searchOpen && state.filter == SessionListFilter.Recent && sidebarTab == MobileSidebarTab.Hub -> {
                        MobileHubView(hubEntries)
                    }
                    !searchOpen && state.filter == SessionListFilter.Recent && sidebarTab == MobileSidebarTab.Bots -> {
                        BotsRoster(
                            orderKey = gateway.gatewayUrl.value,
                            state = botsState,
                            avatars = avatars,
                            selectedId = selectedId,
                            selectedRunning = selectedRunning,
                            runningBots = runningBots,
                            nowSeconds = bots.nowSeconds(),
                            actions = remember(bots, onOpenBot, onOpenBotSession, onNewBotChat, onEditBot, onBotDeleted) {
                                object : BotActions {
                                    override fun open(bot: Bot) = bots.open(bot) { id, readUpTo -> onOpenBot(bot, id, readUpTo) }
                                    override fun setPinned(bot: Bot, pinned: Boolean) = bots.setPinned(bot, pinned)
                                    override fun setHidden(bot: Bot, hidden: Boolean) = bots.setHidden(bot, hidden)
                                    override fun startFresh(bot: Bot) = bots.startFresh(bot) { id -> onOpenBot(bot, id, null) }
                                    override fun openRecent(bot: Bot) {
                                        val recent = bot.lastSession ?: return
                                        onOpenBotSession(bot, recent.id ?: return, recent.title?.takeIf { it.isNotBlank() } ?: bot.label)
                                    }
                                    override fun newChat(bot: Bot) = onNewBotChat(bot)
                                    override fun create() = onEditBot(null) {}
                                    override fun edit(bot: Bot) = onEditBot(bot) { routinesOf = bot }
                                    override fun duplicate(bot: Bot) = bots.duplicate(bot)
                                    override fun delete(bot: Bot) = bots.delete(bot) { onBotDeleted(bot) }
                                    override fun checkAgain(bot: Bot) = bots.checkAgain(bot)
                                    override fun routines(bot: Bot) {
                                        routinesOf = bot
                                    }
                                    override fun chats(bot: Bot) = sideChats.showSheet(bot)
                                }
                            },
                            onRetry = bots::refresh,
                            onDismissNotice = bots::dismissNotice,
                            onDismissRoutine = { bots.dismissRoutineFailure(gateway.gatewayUrl, it) },
                            troubles = troubles,
                            failingRoutines = failingRoutines,
                            needsYou = needsYou,
                            rooms = roomsState.rooms,
                            roomsAvailable = roomsState.available,
                            onBrowseRooms = if (roomsState.canBrowse) rooms.browser::show else null,
                            launchProfile = roster?.takeIf { it.launchKnown }?.launch,
                            unreadRooms = roomsState.unread,
                            onOpenRoom = onOpenRoom,
                            onOpenDesktopRoom = onOpenDesktopRoom,
                            onNewRoom = {
                                rooms.dismissNotice()
                                newRoomOpen = true
                            },
                            onRenameRoom = rooms::renameRoom,
                            onDeleteRoom = rooms::deleteRoom,
                            roomsNotice = roomsState.actionNotice,
                            onDismissRoomsNotice = rooms::dismissActionNotice,
                            openProfile = openProfile,
                            sideChats = sideChatsSection(sideChats, selectedId, statuses, drafts, onOpenBotSession, onNewBotChat),
                            acrossGateways = {
                                awayBotSections(awayBots) { onOpenAway(it) }
                                crossRoomSection(
                                    crossRooms,
                                    canMake = awayBots.isNotEmpty(),
                                    onOpen = { onOpenCrossRoom(it.id) },
                                    onNew = { newCrossRoomOpen = true },
                                    onDelete = { room -> crossRoomScope.launch { dev.hermeskotlin.ui.chatlist4.crossRoomStoreOrNull()?.delete(room.id) } },
                                )
                            },
                        )
                        val hereLabel = gateway.savedLabel()
                        dev.hermeskotlin.ui.rooms.RoomBrowserDialog(rooms.browser, hereLabel, onOpenRoom)
                        dev.hermeskotlin.ui.chatlist4.CreateCrossRoomDialog(
                            visible = newCrossRoomOpen,
                            candidates = remember(botsState.all, awayBots, gateway, hereLabel) {
                                botsState.all.map { dev.hermeskotlin.core.chatlist4.CrossRoomMember(gateway.url, hereLabel, it.name, it.label) } +
                                    awayBots.flatMap { away -> away.bots.map { dev.hermeskotlin.core.chatlist4.CrossRoomMember(away.gateway.url, away.gateway.label, it.name, it.label) } }
                            },
                            onDismiss = { newCrossRoomOpen = false },
                            onCreate = { name, members ->
                                newCrossRoomOpen = false
                                crossRoomScope.launch {
                                    dev.hermeskotlin.ui.chatlist4.crossRoomStoreOrNull()?.create(name, members)?.let { onOpenCrossRoom(it.id) }
                                }
                            },
                        )
                        CreateRoomDialog(
                            visible = newRoomOpen,
                            bots = botsState.all,
                            busy = roomsState.busy,
                            error = roomsState.notice,
                            onDismiss = {
                                newRoomOpen = false
                                rooms.dismissNotice()
                            },
                            onCreate = { name, members ->
                                rooms.createRoom(name, members) { room ->
                                    newRoomOpen = false
                                    onOpenRoom(room)
                                }
                            },
                        )
                    }
                    searchOpen && home -> AskResults(
                        query = viewModel.query, found = searchResults, searching = state.searching, searchedFor = state.searchedFor,
                        extras = { words ->
                            // Saved messages that match, and the device's copy of chats when the gateway had nothing (chats3).
                            dev.hermeskotlin.ui.chats3.Chats3SearchExtras(
                                gateway, profile, words,
                                gatewayFailed = !state.searching && (searchResults.isNullOrEmpty() || connection !is ConnectionState.Connected),
                                opener = chats3Opener,
                            )
                        },
                        offers = { typed ->
                            LunaAskOffers(
                                typed, menuDestinations.filter { it != LunaDestination.Chats },
                                onAsk = ask, onNewChat = { ask("") }, onTalk = { closeSearch(); onTalk() }, onPlace = { openDestination(it) },
                                onSettings = { closeSearch(); shortcutBus.fire(Shortcut.CommandPalette) },
                            )
                        },
                    ) { chats, header ->
                        SessionList(
                            chats, selectedId, click, rowActions, menu = rowMenu, listMode = listMode, swipeRight = pinSwipe, swipeLeft = archiveSwipe,
                            showSnippets = true, statuses = statuses, drafts = drafts, focus = searchList, selectionMode = selection.active, selectedIds = selection.ids,
                            onToggleSelect = toggleSelect, header = header,
                        )
                    }
                    // On a desktop, the recent chats stay in view until a word is typed, so search (opened from
                    // the keyboard as often as not) never shows a blank list. A phone keeps the field alone.
                    searchOpen && searchResults == null && !isDesktop -> Unit
                    searchOpen && searchResults == null -> SessionList(
                        sections.others, selectedId, click, rowActions,
                        menu = rowMenu,
                        listMode = listMode,
                        swipeRight = pinSwipe,
                        swipeLeft = archiveSwipe,
                        statuses = statuses,
                        drafts = drafts,
                        focus = searchList,
                        selectionMode = selection.active,
                        selectedIds = selection.ids,
                        onToggleSelect = toggleSelect,
                    )
                    searchResults != null -> Column(Modifier.fillMaxSize()) {
                    // Saved messages that match, and the device's copy of chats when the gateway had nothing (chats3).
                    dev.hermeskotlin.ui.chats3.Chats3SearchExtras(
                        gateway, profile, state.searchedFor.orEmpty(),
                        gatewayFailed = !state.searching && (searchResults.isEmpty() || connection !is ConnectionState.Connected),
                        opener = chats3Opener,
                    )
                    Box(Modifier.weight(1f).fillMaxWidth()) { when {
                        state.searching && searchResults.isEmpty() -> CenteredSpinner()
                        searchResults.isEmpty() -> EmptyState(
                            Glyphs.SearchX,
                            stringResource(Res.string.sessions_no_matches),
                            stringResource(Res.string.sessions_no_matches_detail),
                        )
                        else -> SessionList(
                            searchResults, selectedId, click, rowActions,
                            menu = rowMenu,
                            listMode = listMode,
                            swipeRight = pinSwipe,
                            swipeLeft = archiveSwipe,
                            showSnippets = true,
                            statuses = statuses,
                            drafts = drafts,
                            focus = searchList,
                            selectionMode = selection.active,
                            selectedIds = selection.ids,
                            onStartSelect = startSelect,
                            onToggleSelect = toggleSelect,
                        )
                    } }
                    }
                    state.filter == SessionListFilter.Recent -> SessionList(
                        sessions = interleaveForeign(
                            recentChats,
                            otherRows.takeIf { !listFiltered && !homeNarrowed && state.project == null && !chatLens.lens.active && !selection.active }.orEmpty(),
                        ).let { if (ordered) sortChats((if (selection.active) emptyList() else shownThreads.map { t -> t.session.copy(title = t.thread.name) }) + it, state.sort, state.pinsFirst) else it },
                        originOf = originOf,
                        selectedId = selectedId,
                        onOpen = click,
                        onActions = rowActions,
                        menu = rowMenu,
                        listMode = listMode,
                        swipeRight = pinSwipe,
                        swipeLeft = archiveSwipe,
                        threads = if (ordered) emptyList() else shownThreads,
                        onOpenThread = { click(it.session) },
                        onThreadActions = { threadActions = it },
                        reorderingThreads = reorderingThreads && !listFiltered && !homeNarrowed && !ordered && !selection.active,
                        onReordered = { ids ->
                            reorderingThreads = false
                            if (ids != shownThreads.map { it.thread.id }) viewModel.reorderThreads(ids)
                        },
                        // A filtered list stays short, so the end is always in sight: paging on would
                        // fetch the whole history. What's running or waiting is recent anyway. A project's
                        // chats come whole.
                        canLoadMore = state.canLoadMore && !listFiltered && !ordered && state.project == null,
                        loadingMore = state.loadingMore,
                        onLoadMore = viewModel::loadMore,
                        statuses = statuses,
                        drafts = drafts,
                        sectioned = !ordered,
                        pinsFirst = state.pinsFirst,
                        mobileGrouped = !ordered,
                        showPriorityWaiting = !listFiltered && !ordered && !homeNarrowed,
                        nowMillis = recentNow,
                        nowIds = nowIds,
                        tools = if (luna && !selection.active && (!home || homeWhole)) listKey else null,
                        behindBar = homeWhole,
                        projectIndex = projectIndex,
                        shownProject = state.project,
                        pinnedCollapsed = pinnedCollapsed,
                        onTogglePinned = { settingsStore.update { it.copy(pinnedCollapsed = !it.pinnedCollapsed) } },
                        threadsCollapsed = threadsCollapsed,
                        onToggleThreads = { settingsStore.update { it.copy(threadsCollapsed = !it.threadsCollapsed) } },
                        selectionMode = selection.active,
                        selectedIds = selection.ids,
                        onStartSelect = startSelect,
                        onToggleSelect = toggleSelect,
                        status = {
                            state.savedCopyAt?.takeIf { state.project == null }?.let { savedAt ->
                                item(key = "saved-copy") {
                                    ListNotice(
                                        stringResource(Res.string.sessions_saved_copy_unreachable, savedCopyText(savedAt)),
                                        action = stringResource(Res.string.sessions_try_again),
                                        onAction = viewModel::refresh,
                                    )
                                }
                            }
                            when {
                                // Stand-in rows rather than a spinner: switching profile keeps the sidebar open, and
                                // the list then fills in where it will be.
                                state.loading -> item(key = "loading") { ListSkeleton() }
                                luna && state.error != null && state.listed.isEmpty() -> item(key = "error") {
                                    LunaHomeEmpty(
                                        LunaHomeEmptyKind.Offline,
                                        detail = state.error,
                                        onAction = viewModel::refresh,
                                    )
                                }
                                state.error != null -> item(key = "error") {
                                    ListNotice(
                                        stringResource(Res.string.sessions_load_failed_detail, state.error.orEmpty()),
                                        action = stringResource(Res.string.sessions_try_again),
                                        onAction = viewModel::refresh,
                                    )
                                }
                                state.project != null && state.projectSessions == null -> item(key = "project-loading") { ListSkeleton() }
                                // Luna's designed empty states: a first run, and a gateway out of reach with nothing saved.
                                luna && state.listed.isEmpty() && state.project == null -> item(key = "empty") {
                                    LunaHomeEmpty(
                                        LunaHomeEmptyKind.FirstRun,
                                        onAction = { onNewChat(null) },
                                    )
                                }
                                state.listed.isEmpty() -> item(key = "empty") {
                                    ListNotice(
                                        stringResource(if (state.project != null) Res.string.sessions_empty_project else Res.string.sessions_empty),
                                    )
                                }
                                homeNarrowed && state.listed.none(homeKeeps) -> item(key = "narrow-empty") {
                                    LunaHomeEmpty(
                                        if (homeNarrow == LunaHomeFilter.Unread) LunaHomeEmptyKind.NoUnread
                                        else LunaHomeEmptyKind.NoPinned,
                                        onAction = { showAllChats() },
                                    )
                                }
                                listFiltered && attentionFilter != AttentionFilter.Running && attentionFilter != AttentionFilter.NeedsAttention && state.listed.none(keeps) -> item(key = "none-match") {
                                    ListNotice(stringResource(Res.string.port4_chatlist4_none_match))
                                }
                                attentionFilter == AttentionFilter.Running && state.listed.none(keeps) -> item(key = "none-running") {
                                    ListNotice(stringResource(Res.string.sessions_none_running))
                                }
                                attentionFilter == AttentionFilter.NeedsAttention && state.listed.none { statuses[it.id]?.needsAttention == true } ->
                                    item(key = "none-waiting") { ListNotice(stringResource(Res.string.sessions_none_waiting)) }
                            }
                        },
                    ) {
                        if (homeWhole) {
                            item(key = "home-hero") {
                                dev.hermeskotlin.ui.home.LunaHomeHero(
                                    whereabouts,
                                    dev.hermeskotlin.ui.home.LunaHomeHello(
                                        greeting = dev.hermeskotlin.ui.home.lunaGreetingFor(dev.hermeskotlin.ui.components.localMoment(recentNow).hour),
                                        moon = tonight,
                                    ),
                                    onWhere = { accountAnchor = null; openAccount() },
                                    modifier = Modifier.padding(bottom = 18.dp),
                                    roomy = dev.hermeskotlin.ui.shell.roomyWindow(),
                                    quiet = connection is ConnectionState.Connected && !state.loading && state.sessions.isNotEmpty(),
                                    now = if (nowWaiting.isEmpty() && nowWorking.isEmpty() && needsHere == 0) null else ({
                                        LunaNowCard(
                                            nowWaiting, nowWorking, statuses, onOpen = click, onActions = rowActions,
                                            // The deck is for what the card doesn't show itself.
                                            catchUp = if (needsHere > nowWaiting.size) needsHere else 0, onCatchUp = { catchUpOpen = true },
                                            onMore = { waiting -> chooseShow(if (waiting) AttentionFilter.NeedsAttention else AttentionFilter.Running) },
                                        )
                                    }),
                                )
                            }
                            item(key = "home-banners") { Column(Modifier.fillMaxWidth()) { banners() } }
                        }
                        if (luna && !selection.active) item(key = "list-picks") {
                            LunaListPicks(listPicks, chatLens, state.listed, lunaProjects.takeIf { !home || narrowedTo == null })
                        }
                        if (!luna && !selection.active && !state.loading && state.error == null) {
                            item(key = "chat-context") {
                                MobileContextRow(
                                    projects = state.projects,
                                    selectedProject = state.project,
                                    onSelectProject = viewModel::selectProject,
                                    onNewProject = if (state.canMakeProjects) ({ newProject = ProjectDraft() }) else null,
                                    onProjectOptions = { project, button -> projectAnchor = button; projectActions = project },
                                    attentionFilter = attentionFilter,
                                    runningCount = runningHere,
                                    needsAttentionCount = needsHere,
                                    onSelectAttention = viewModel::setAttentionFilter,
                                    projectsAsChips = isDesktop && !projectsAsDropdown,
                                )
                            }
                        }
                    }
                    state.loading -> ListSkeleton()
                    state.error != null -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.sessions_load_failed), state.error, error = true) {
                        Button(stringResource(Res.string.sessions_try_again), onClick = viewModel::refresh, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
                    }
                    state.sessions.isEmpty() -> EmptyState(
                        Glyphs.Archive,
                        stringResource(Res.string.sessions_nothing_archived),
                        stringResource(Res.string.sessions_nothing_archived_detail),
                    )
                    else -> SessionList(
                        sessions = state.sessions.filter(keeps).let { if (ordered) sortChats(it, state.sort, state.pinsFirst) else it },
                        selectedId = selectedId,
                        onOpen = open,
                        onActions = rowActions,
                        menu = rowMenu,
                        listMode = listMode,
                        swipeRight = archiveSwipe,
                        swipeLeft = deleteSwipe,
                        canLoadMore = state.canLoadMore,
                        loadingMore = state.loadingMore,
                        onLoadMore = viewModel::loadMore,
                        drafts = drafts,
                        selectionMode = selection.active,
                        selectedIds = selection.ids,
                        onStartSelect = startSelect,
                        onToggleSelect = toggleSelect,
                    )
                }
            }
        }

        SidebarFooterStack(undo = viewModel.takeIf { undoToast }) {
            if (selection.active) {
                val archiveTarget = selectedSessions.any { !it.archived }
                val archivedView = state.filter == SessionListFilter.Archived || !archiveTarget
                val pinTarget = bulkPinTarget(selectedSessions)
                SelectionBottomBar(
                    enabled = selectedSessions.isNotEmpty(),
                    archivedView = archivedView,
                    pinTarget = pinTarget,
                    message = state.message,
                    onDismissMessage = viewModel::dismissMessage,
                    onPin = {
                        viewModel.setPinnedMany(selectedSessions, pinTarget)
                        selection = selection.clear()
                    },
                    // Asks first, saying how many (chats3/Chats3Extras.kt).
                    onArchive = {
                        bulkArchive = selectedSessions
                        bulkArchiveTo = archiveTarget
                    },
                    onDelete = { deleteManyTarget = selectedSessions },
                    modifier = footer,
                    onMove = { bulkMove = selectedSessions }.takeIf { state.projects.any { it.path != null && !it.isNoProject } },
                )
            } else if (listMode == LunaListMode.Home) {
                // The bar: a line to ask or find anything, Talk, and the app's places (ui/shell/LunaMenu.kt).
                Column(footer.fillMaxWidth()) {
                    state.message?.let {
                        MessageBanner(it.text(), onDismiss = viewModel::dismissMessage, modifier = Modifier.then(if (dockShown) Modifier else Modifier.navigationBarsPadding()).padding(bottom = 8.dp))
                    }
                    if (dockShown) {
                        dev.hermeskotlin.ui.shell.LunaHomeDock(
                            place = dockPlace,
                            inboxUnread = inboxUnread,
                            onPlace = { place ->
                                openDestination(
                                    when (place) {
                                        LunaDockPlace.Chats -> LunaDestination.Chats
                                        LunaDockPlace.Inbox -> LunaDestination.Inbox
                                        LunaDockPlace.Today -> LunaDestination.Today
                                        LunaDockPlace.Bots -> LunaDestination.BotsRooms
                                    },
                                )
                            },
                            onAsk = {
                                // Over the chats, wherever it was asked from.
                                closePages()
                                pickMode(SidebarMode.Chats)
                                searchOpen = true
                                searchFocusAsks++
                            },
                            onTalk = onTalk,
                            onMenu = { menuOpen = true },
                        )
                    }
                }
            } else if (!luna && !searchOpen && state.filter == SessionListFilter.Recent && (pageKey == null || pageInMain)) {
                MobileBottomDock(
                    tabs = sidebarTabs,
                    selectedTab = sidebarTab,
                    onSelectTab = selectSidebarTab,
                    botsBadge = needsYou.size,
                    hubBadge = inboxUnread.takeIf { SidebarPage.Inbox in navPages } ?: 0,
                    tabFocus = dockFocus,
                    message = state.message,
                    onDismissMessage = viewModel::dismissMessage,
                    onNewChat = {
                        closePages()
                        hubOpen = false
                        onNewChat(state.project)
                    },
                    modifier = footer,
                )
            } else if (pageKey == null || pageInMain || searchOpen) {
                BottomBar(
                    userLabel = user?.label,
                    connection = connection,
                    message = state.message,
                    onDismissMessage = viewModel::dismissMessage,
                    onNewChat = startChat,
                    onAccount = {
                        accountAnchor = accountRow[0]
                        openAccount()
                    },
                    onAccountBounds = { accountRow[0] = it },
                    onSettings = onOpenSettings.takeIf { luna },
                    modifier = footer,
                )
            }
        }
    }

    dev.hermeskotlin.ui.chatnav4.CatchUpSheet(
        catchUpOpen, rows = state.listed, statuses = statuses,
        onOpen = { openHere(it) }, onSetUnread = viewModel::setUnread, onDismiss = { catchUpOpen = false },
    )
    ChatFiltersSheet(
        visible = filterOpen,
        sessions = state.listed,
        sort = state.sort,
        show = showChosen,
        model = state.model,
        hideScheduled = state.hideScheduled,
        pinsFirst = state.pinsFirst,
        runningCount = runningHere,
        needsAttentionCount = needsHere,
        unreadCount = unreadCount,
        archived = state.filter == SessionListFilter.Archived,
        onArchived = if (!luna) null else ({ archived ->
            closePages()
            showAllChats()
            pickMode(SidebarMode.Chats)
            viewModel.setFilter(if (archived) SessionListFilter.Archived else SessionListFilter.Recent)
            filterOpen = false
        }),
        anchor = filterAnchor,
        more = {
            val activeWork = background?.takeIf {
                it.first == (gateway.gatewayUrl to profile) && it.second.phase != dev.hermeskotlin.core.chat.BackgroundPhase.Disabled
            }
            val workEntry: (@Composable () -> Unit)? = if (activeWork == null) null else ({
                val (target, work) = activeWork
                androidx.compose.runtime.key(target) {
                    val known = remember(state.sessions, state.projectSessions) { state.sessions + state.projectSessions.orEmpty() }
                    BackgroundWorkEntry(work, known, viewModel::refreshBackground) {
                        if (viewModel.listedFor.value == target) onOpenSession(it, viewModel.readUpTo(it))
                    }
                }
            })
            LunaListMore(
                chatLens, state.listed, lunaProjects.takeIf { luna },
                work = workEntry,
                views = {
                    if (needsHere > 0) Chip(stringResource(Res.string.moon_home_catch_up_chip), selected = false, onClick = { filterOpen = false; catchUpOpen = true }, count = needsHere)
                    dev.hermeskotlin.ui.sync5.Sync5DoneTodayEntry(state.listed, statuses) { filterOpen = false; openHere(it) }
                    dev.hermeskotlin.ui.chats3.Chats3ListEntries(gateway, roster) { filterOpen = false; closePages(); chats3Page = it }
                    dev.hermeskotlin.ui.roomsbots.RoomsBotsListEntries(roster) { filterOpen = false; closePages(); roomsBotsPage = it }
                },
            )
        },
        onDismiss = { filterOpen = false },
        onSort = viewModel::setSort,
        onShow = chooseShow,
        onModel = viewModel::setModel,
        onHideScheduled = viewModel::setHideScheduled,
        onPinsFirst = viewModel::setPinsFirst,
        onReset = {
            viewModel.resetListFilters()
            if (luna) showAllChats()
            filterOpen = false
        },
    )
    ChatActionsSheet(
        session = actionTarget,
        onDismiss = { actionTarget = null },
        onSelect = { selection = selection.start(it.id) },
        onTogglePinned = { viewModel.togglePinned(it) },
        onSetUnread = viewModel::setUnread,
        readMark = actionTarget?.let(readMarkOf),
        onDuplicate = duplicate,
        onRename = { renameTarget = it },
        onToggleArchived = { viewModel.toggleArchived(it) },
        onDelete = { deleteTarget = it },
        onMakeThread = viewModel::makeThread.takeIf {
            actionTarget?.let { s -> !s.archived && threads.none { t -> t.holds(s) } } == true
        },
        onMoveToProject = moveToProjectActionFor(actionTarget, state.projects) { moveTarget = it },
        extraActions = { dismiss ->
            ChatFolderActions(chatLens, actionTarget?.id, dismiss) { folderPick = it }
            dev.hermeskotlin.ui.chats3.Chats3DashboardAction(gateway.gatewayUrl, actionTarget?.id, profile, dismiss)
        },
    )
    ChatFolderPickerSheet(chatLens, folderPick, state.sessions.find { it.id == folderPick }?.displayTitle, onDismiss = { folderPick = null })
    MoveToProjectSheet(
        session = moveTarget,
        projects = state.projects,
        onMove = viewModel::moveToProject,
        onDismiss = { moveTarget = null },
    )
    ThreadActionsSheet(
        row = threadActions,
        shown = shownThreads.map { it.thread },
        onDismiss = { threadActions = null },
        onStartFresh = { freshThread = it.thread },
        onRename = { renameThread = it.thread },
        onMove = viewModel::moveThread,
        onReorder = {
            viewModel.setAttentionFilter(AttentionFilter.All)
            homeNarrow = LunaHomeFilter.All
            reorderingThreads = true
        },
        onRemove = { viewModel.removeThread(it.thread) },
        onNewWindow = { row: ThreadRow -> popOut(row.session) }.takeIf { isDesktop },
        onDuplicate = duplicate,
    )
    if (visible && history != null) DuplicateChatResult(viewModel.duplicateChat, history, openHere)
    RenameThreadDialog(renameThread, onDismiss = { renameThread = null }, onRename = viewModel::renameThread)
    StartThreadFreshDialog(freshThread, onDismiss = { freshThread = null }) { thread ->
        viewModel.startFresh(thread) { fresh -> onOpenSession(SessionSummary(fresh.sessionId, title = fresh.title, pinned = true), null) }
    }
    SideChatsDialogs(sideChats, selectedId, statuses, profile, onOpenBotSession) { onDeleted(it, null) }
    RenameDialog(renameTarget, onDismiss = { renameTarget = null }, onRename = { session, title ->
        // The list changes optimistically, but the open chat takes the new title only once the gateway accepts it.
        viewModel.rename(session, title) {
            chatHost.retitled(session.id, title.trim().ifBlank { null })
        }
    })
    ProjectActionsSheet(
        project = projectActions,
        anchor = projectAnchor,
        onDismiss = { projectActions = null },
        onManage = { viewModel.projectEditor.open(gateway.gatewayUrl, profile, it) },
        onRename = { renameProject = it },
        onDelete = { deleteProject = it },
        onSave = { newProject = ProjectDraft(name = it.label, folder = it.path.orEmpty()) },
        onOpenFiles = { filesProject = it },
        canSave = state.canMakeProjects,
        gateway = gateway.gatewayUrl,
        profile = profile,
    )
    ProjectEditorHost(viewModel, gateway.gatewayUrl, profile)
    RenameProjectDialog(renameProject, onDismiss = { renameProject = null }, onRename = viewModel::renameProject)
    DeleteProjectDialog(deleteProject, onDismiss = { deleteProject = null }, onDelete = viewModel::deleteProject)
    NewProjectDialog(
        draft = newProject,
        busy = creatingProject,
        error = createProjectError,
        onDismiss = {
            newProject = null
            createProjectError = null
        },
        onCreate = { name, folder ->
            creatingProject = true
            createProjectError = null
            viewModel.createProject(name, folder.ifEmpty { null }) { error ->
                creatingProject = false
                createProjectError = error
                if (error == null) newProject = null
            }
        },
        listFolders = viewModel::projectFolders,
        makeFolder = viewModel::makeProjectFolder,
    )
    DeleteDialog(
        deleteTarget,
        onDismiss = { deleteTarget = null },
        onDelete = {
            // Before the delete, which takes the row out of the list at once.
            val next = shownChats.after(it)
            viewModel.delete(it)
            onDeleted(it, next)
        },
    )
    DeleteManyDialog(
        deleteManyTarget,
        onDismiss = { deleteManyTarget = emptyList() },
        onDelete = { targets ->
            val ids = targets.mapTo(HashSet()) { it.id }
            val openDeleted = selectedId?.let { id -> targets.firstOrNull { it.isChat(id) } }
            val next = openDeleted?.let { shownChats.afterAll(ids, selectedId) }
            viewModel.deleteMany(targets)
            selection = selection.clear()
            if (openDeleted != null) onDeleted(openDeleted, next)
        },
    )
    dev.hermeskotlin.ui.chats3.Chats3BulkArchiveDialog(bulkArchive, bulkArchiveTo, onDismiss = { bulkArchive = emptyList() }) { targets ->
        viewModel.setArchivedMany(targets, archived = bulkArchiveTo)
        selection = selection.clear()
    }
    dev.hermeskotlin.ui.chats3.Chats3BulkMoveSheet(bulkMove, state.projects, onDismiss = { bulkMove = emptyList() }) { targets, project ->
        targets.forEach { viewModel.moveToProject(it, project) }
        selection = selection.clear()
    }
    // The picked profile, else the one the gateway runs as.
    val activeProfile = roster?.active(profile)
    AccountSheet(
        visible = accountOpen,
        anchor = accountAnchor.takeIf { isDesktop },
        gateway = gateway,
        userLabel = user?.label,
        profileLabel = activeProfile?.label ?: profile,
        connection = connection,
        refreshing = state.refreshing,
        onDismiss = { accountOpen = false },
        onOpenProfiles = { profilesOpen = true },
        onRefresh = viewModel::refresh,
        onRetry = viewModel::retryConnection,
        onSignOut = onSignOut,
        onOpenGateways = onOpenGateways,
        onOpenSettings = onOpenSettings,
    )
    ProfileSheet(
        visible = profilesOpen && roster != null,
        profiles = roster?.profiles.orEmpty(),
        selected = activeProfile?.name,
        onDismiss = { profilesOpen = false },
        onSelect = { picked ->
            profilesOpen = false
            onSwitchProfile(profileToStore(picked, roster))
        },
    )
    if (luna) {
        // Luna's menu sheet and Edit this menu (ui/shell/LunaMenu.kt).
        dev.hermeskotlin.ui.shell.LunaMenuSheet(
            visible = menuOpen,
            tiles = menuDestinations,
            where = whereabouts.label,
            connected = whereabouts.connected,
            inboxUnread = inboxUnread,
            here = shownDestination,
            notes = buildMap {
                if (unreadCount > 0) put(LunaDestination.Chats, dev.hermeskotlin.ui.shell.LunaMenuNote(pluralStringResource(Res.plurals.sessions_unread_count, unreadCount, unreadCount)))
                if (needsYou.isNotEmpty()) put(LunaDestination.BotsRooms, dev.hermeskotlin.ui.shell.LunaMenuNote(pluralStringResource(Res.plurals.moon_home_need_you, needsYou.size, needsYou.size), urgent = true))
                else if (runningBots.isNotEmpty()) put(LunaDestination.BotsRooms, dev.hermeskotlin.ui.shell.LunaMenuNote(pluralStringResource(Res.plurals.moon_home_working, runningBots.size, runningBots.size)))
            },
            onPick = { openDestination(it) },
            onAccount = openAccount,
            onSearch = { shortcutBus.fire(Shortcut.CommandPalette) },
            onEdit = { editMenuOpen = true },
            onDismiss = { menuOpen = false },
        )
        dev.hermeskotlin.ui.shell.LunaMenuEditSheet(
            visible = editMenuOpen,
            settings = settings,
            onUpdate = { change -> settingsStore.update(change) },
            onDismiss = { editMenuOpen = false },
        )
    }
}

/** The launch profile is stored as "none picked", so calls stay exactly as before profiles. */
internal fun profileToStore(picked: Profile, roster: ProfileRoster?): String? = picked.name.takeIf { it != roster?.launch }

/** The profile in use: the stored one, or the launch profile when none is stored; null if the gateway no longer has it. */
internal fun ProfileRoster.active(stored: String?): Profile? = profiles.find { it.name == (stored ?: launch) }

/**
 * The sidebar's main page drawn from [sessions] alone, for previews: the same header, sections and
 * bottom bar as [SessionsSidebar], with nothing to load or act on.
 */
@Composable
internal fun SessionsSidebarSample(
    sessions: List<SessionSummary>,
    selectedId: String?,
    statuses: Map<String, RowStatus> = emptyMap(),
    drafts: Set<String> = emptySet(),
    projects: List<Project> = emptyList(),
    /** The project the list is narrowed to, showing its options button. */
    selectedProject: Project? = null,
    /** The gateway can make projects, so New project shows. */
    canMakeProjects: Boolean = false,
    /** The projects as one button that opens a list, not chips. */
    projectsAsDropdown: Boolean = false,
    /** The Threads section's threads, whose chats are among [sessions]. */
    threads: List<ChatThread> = emptyList(),
    /** The gateway's profiles, the first in use; with more than one the header names it. */
    profiles: List<Profile> = emptyList(),
    /** The header's profile menu drawn open. */
    profileMenuOpen: Boolean = false,
    /** Which bottom-dock tab the sample opens on. */
    initialTab: MobileSidebarTab = MobileSidebarTab.Chats,
    /** Non-null opens the sample in multi-select mode with these chat ids ticked. */
    initialSelection: Set<String>? = null,
    /** Reference clock for chronological date grouping in previews and tests. */
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
) {
    // Folds and switches for real in the gallery, kept only while the preview shows.
    var pinnedCollapsed by remember { mutableStateOf(false) }
    var threadsCollapsed by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(initialTab) }
    var attentionFilter by remember { mutableStateOf(AttentionFilter.All) }
    var selection by remember { mutableStateOf(initialSelection?.let { SelectionState(active = true, ids = it) } ?: SelectionState()) }
    val index = remember(projects) { ProjectIndex(projects) }
    val sections = threadSections(threads, sessions, sessions, selectedProject, index)
    val (samplePinned, sampleRest) = sections.others.filter { attentionFilter.keeps(statuses[it.id]) }.partition { it.pinned }
    val visibleOthers = visiblePinned(samplePinned, pinnedCollapsed, selectedId, statuses, drafts = emptySet(), selectedIds = selection.ids) + sampleRest
    val selectedSessions = if (selection.active) visibleOthers.filter { it.id in selection.ids } else emptyList()
    val sampleHub = listOf(
        HubEntry(SidebarPage.Inbox, Glyphs.Inbox, stringResource(Res.string.sessions_nav_inbox), stringResource(Res.string.sessions_hub_inbox_detail), badge = 2) {},
        HubEntry(SidebarPage.Scheduled, Glyphs.CalendarClock, stringResource(Res.string.sessions_nav_scheduled), stringResource(Res.string.sessions_hub_scheduled_detail)) {},
        HubEntry(SidebarPage.Archived, Glyphs.Archive, stringResource(Res.string.sessions_nav_archived), stringResource(Res.string.sessions_hub_archived_detail)) {},
        HubEntry(SidebarPage.Capabilities, Glyphs.Blocks, stringResource(Res.string.sessions_nav_capabilities), stringResource(Res.string.sessions_hub_capabilities_detail)) {},
        HubEntry(SidebarPage.Plugins, Glyphs.Puzzle, stringResource(Res.string.sessions_nav_plugins), stringResource(Res.string.sessions_hub_plugins_detail)) {},
        HubEntry(SidebarPage.Insights, Glyphs.ChartColumn, stringResource(Res.string.sessions_nav_insights), stringResource(Res.string.sessions_hub_insights_detail)) {},
        HubEntry(SidebarPage.Magpie, Glyphs.Bird, stringResource(Res.string.sessions_nav_magpie), stringResource(Res.string.sessions_hub_magpie_detail)) {},
        HubEntry(SidebarPage.Config, Glyphs.SlidersHorizontal, stringResource(Res.string.sessions_nav_config), stringResource(Res.string.sessions_hub_config_detail)) {},
    )
    SidebarFrame { footer ->
        Column(Modifier.fillMaxSize()) {
            if (selection.active) {
                SelectionHeader(
                    count = selectedSessions.size,
                    allSelected = selection.allSelected(visibleOthers.map { it.id }),
                    canSelectAll = visibleOthers.isNotEmpty(),
                    onCancel = { selection = selection.clear() },
                    onToggleAll = { selection = selection.toggleAll(visibleOthers.map { it.id }) },
                )
            } else {
                MainHeader(
                    gatewayLabel = "homelab",
                    connection = null,
                    onAccount = {},
                    onSettings = {},
                    onSearch = ({}).takeIf { activeTab == MobileSidebarTab.Chats },
                    profiles = profiles,
                    activeProfile = profiles.firstOrNull()?.name,
                    menuInitiallyOpen = profileMenuOpen,
                )
                if (activeTab == MobileSidebarTab.Chats) {
                    SupportBanner(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (activeTab == MobileSidebarTab.Hub) {
                    MobileHubView(sampleHub)
                } else {
                    SessionList(
                        visibleOthers,
                        selectedId,
                        onOpen = {},
                        onActions = { selection = selection.start(it.id) },
                        statuses = statuses,
                        drafts = drafts,
                        sectioned = true,
                        mobileGrouped = true,
                        showPriorityWaiting = attentionFilter == AttentionFilter.All,
                        nowMillis = nowMillis,
                        projectIndex = index,
                        shownProject = selectedProject,
                        threads = sections.threads,
                        pinnedCollapsed = pinnedCollapsed,
                        onTogglePinned = { pinnedCollapsed = !pinnedCollapsed },
                        threadsCollapsed = threadsCollapsed,
                        onToggleThreads = { threadsCollapsed = !threadsCollapsed },
                        selectionMode = selection.active,
                        selectedIds = selection.ids,
                        onStartSelect = { selection = selection.start(it.id) },
                        onToggleSelect = { selection = selection.toggle(it.id) },
                    ) {
                        if (!selection.active) {
                            val runningCount = sessions.count { statuses[it.id]?.running == true }
                            val needsCount = sessions.count { statuses[it.id]?.needsAttention == true }
                            item(key = "chat-context") {
                                MobileContextRow(
                                    projects = projects,
                                    selectedProject = selectedProject,
                                    onSelectProject = {},
                                    onNewProject = if (canMakeProjects) ({}) else null,
                                    onProjectOptions = { _, _ -> },
                                    attentionFilter = attentionFilter,
                                    runningCount = runningCount,
                                    needsAttentionCount = needsCount,
                                    onSelectAttention = { attentionFilter = it },
                                    projectsAsChips = isDesktop && !projectsAsDropdown,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (selection.active) {
            SelectionBottomBar(
                enabled = selectedSessions.isNotEmpty(),
                archivedView = false,
                pinTarget = bulkPinTarget(selectedSessions),
                message = null,
                onDismissMessage = {},
                onPin = { selection = selection.clear() },
                onArchive = { selection = selection.clear() },
                onDelete = { selection = selection.clear() },
                modifier = Modifier.align(Alignment.BottomCenter).then(footer),
            )
        } else {
            MobileBottomDock(
                tabs = listOf(MobileSidebarTab.Chats, MobileSidebarTab.Bots, MobileSidebarTab.Hub),
                selectedTab = activeTab,
                onSelectTab = { activeTab = it },
                botsBadge = 1,
                hubBadge = 2,
                message = null,
                onDismissMessage = {},
                onNewChat = {},
                modifier = Modifier.align(Alignment.BottomCenter).then(footer),
            )
        }
    }
}

/**
 * Luna's Home ([mode] Home) or wide sidebar ([mode] Nav) drawn from [sessions] alone, for previews and snapshots: the
 * same greeting, card, list and bar as [SessionsSidebar] draws there, with nothing to load or act on. [toolsOpen] draws
 * the list's own sheet open; [menuOpen], [editOpen] and [actionsFor] the menu, Edit this menu or a chat's long-press sheet.
 */
@Composable
internal fun LunaHomeSample(
    sessions: List<SessionSummary>,
    statuses: Map<String, RowStatus> = emptyMap(),
    mode: LunaListMode = LunaListMode.Home,
    hour: Int = 20,
    moon: dev.hermeskotlin.designsystem.components.MoonPhase? = dev.hermeskotlin.designsystem.components.MoonPhase.ofAge(10.5),
    chip: LunaHomeFilter = LunaHomeFilter.All,
    selectedId: String? = null,
    selectedPage: LunaDestination? = LunaDestination.Chats,
    inboxUnread: Int = 3,
    empty: LunaHomeEmptyKind? = null,
    menuOpen: Boolean = false,
    editOpen: Boolean = false,
    editSettings: AppSettings = AppSettings(),
    actionsFor: SessionSummary? = null,
    projects: List<Project> = emptyList(),
    toolsOpen: Boolean = false,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
) {
    val home = mode == LunaListMode.Home
    val keeps: (SessionSummary) -> Boolean = { s ->
        when (chip) {
            LunaHomeFilter.Unread -> statuses[s.id]?.newReply == true
            LunaHomeFilter.Pinned -> s.pinned
            else -> true
        }
    }
    val shown = if (empty != null) emptyList() else sessions.filter(keeps)
    val whole = home && chip == LunaHomeFilter.All
    val waiting = if (whole) splitPriorityWaiting(shown, statuses).first else emptyList()
    val working = if (whole) shown.filter { statuses[it.id]?.running == true && statuses[it.id]?.waiting == null } else emptyList()
    val named = lunaNowShown(waiting, working).let { (waits, works) -> (waits + works).mapTo(HashSet()) { it.id } }
    val offline = empty == LunaHomeEmptyKind.Offline
    val whereabouts = LunaWhereabouts("Home server", connected = !offline, trouble = stringResource(Res.string.sessions_connection_not_connected).takeIf { offline })
    val lens = rememberChatListLens("sample")
    var sheetOpen by remember { mutableStateOf(toolsOpen) }
    val listKey: @Composable RowScope.() -> Unit = { LunaListKey(changed = false, onClick = { sheetOpen = true }) }
    CompositionLocalProvider(LocalLunaListMode provides mode) {
        SidebarFrame(Modifier.then(if (home) Modifier.skyBackground(stars = true) else Modifier), overBar = home) { footer ->
            Column(Modifier.fillMaxSize()) {
                if (!home) {
                    dev.hermeskotlin.ui.shell.LunaNavTop(whereabouts, moon, onWhere = {})
                    dev.hermeskotlin.ui.shell.LunaNavRows(dev.hermeskotlin.ui.shell.lunaMenuShown(AppSettings()), selectedPage, inboxUnread, onPick = {}, rowHeight = 36.dp)
                    dev.hermeskotlin.ui.shell.LunaNavFind(
                        onSearch = {}, onNewChat = {}, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                        keys = if (isDesktop) keysLabel("Ctrl+Shift+F") else null, newChatKeys = if (isDesktop) keysLabel("Ctrl+N") else null,
                    )
                } else if (!whole) {
                    LunaPageHead(stringResource(chip.words), onBack = {}, actions = listKey)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    SessionList(
                        sessions = shown,
                        selectedId = selectedId,
                        onOpen = {},
                        onActions = {},
                        statuses = statuses,
                        sectioned = true,
                        mobileGrouped = true,
                        showPriorityWaiting = chip == LunaHomeFilter.All,
                        nowMillis = nowMillis,
                        nowIds = named,
                        // With nothing listed because the gateway is out of reach there is nothing to sort or narrow.
                        tools = listKey.takeIf { empty == null && (whole || !home) },
                        behindBar = whole,
                        listMode = mode,
                        status = {
                            if (empty != null) item(key = "empty") { LunaHomeEmpty(empty, onAction = {}) }
                        },
                    ) {
                        if (whole) item(key = "home-hero") {
                            dev.hermeskotlin.ui.home.LunaHomeHero(
                                whereabouts, dev.hermeskotlin.ui.home.LunaHomeHello(dev.hermeskotlin.ui.home.lunaGreetingFor(hour), moon), onWhere = {},
                                modifier = Modifier.padding(bottom = 18.dp), roomy = dev.hermeskotlin.ui.shell.roomyWindow(), quiet = empty == null && waiting.isEmpty() && working.isEmpty(),
                                now = if (waiting.isEmpty() && working.isEmpty()) null else ({ LunaNowCard(waiting, working, statuses, onOpen = {}, onActions = {}) }),
                            )
                        }
                    }
                }
            }
            if (home) {
                dev.hermeskotlin.ui.shell.LunaHomeDock(
                    place = LunaDockPlace.Chats,
                    inboxUnread = inboxUnread,
                    onPlace = {},
                    onAsk = {},
                    onTalk = {},
                    onMenu = {},
                    modifier = Modifier.align(Alignment.BottomCenter).then(footer),
                )
            } else {
                BottomBar(
                    userLabel = "Alex Morgan", connection = null, message = null, onDismissMessage = {}, onNewChat = {}, onAccount = {}, onSettings = {},
                    modifier = Modifier.align(Alignment.BottomCenter).then(footer),
                )
            }
        }
    }
    ChatFiltersSheet(
        visible = sheetOpen, sessions = sessions, sort = ChatSort.Recent, show = AttentionFilter.All, model = null, hideScheduled = false, pinsFirst = true,
        runningCount = working.size, needsAttentionCount = waiting.size, onDismiss = { sheetOpen = false }, onSort = {}, onShow = {}, onModel = {}, onHideScheduled = {},
        onPinsFirst = {}, onReset = {}, onArchived = {},
        more = {
            LunaListMore(
                lens, sessions, LunaProjects(projects, picked = null, onPick = {}, onNew = {}, onArchived = {}),
                views = { dev.hermeskotlin.ui.roomsbots.RoomsBotsListEntries(null) {} },
            )
        },
    )
    dev.hermeskotlin.ui.shell.LunaMenuSheet(
        visible = menuOpen,
        tiles = dev.hermeskotlin.ui.shell.lunaMenuShown(AppSettings()),
        where = "Home server",
        connected = true,
        inboxUnread = inboxUnread,
        onPick = {}, onAccount = {}, onSearch = {}, onEdit = {}, onDismiss = {},
    )
    dev.hermeskotlin.ui.shell.LunaMenuEditSheet(visible = editOpen, settings = editSettings, onUpdate = {}, onDismiss = {})
    ChatActionsSheet(
        session = actionsFor,
        onDismiss = {},
        onSelect = {},
        onTogglePinned = {},
        onSetUnread = { _, _ -> },
        readMark = true,
        onDuplicate = {},
        onRename = {},
        onToggleArchived = {},
        onDelete = {},
        onMakeThread = {},
    )
}

/** The sidebar's Bots side drawn from [state] alone, for previews: the header, the roster and the bottom dock. */
@Composable
internal fun BotsSidebarSample(
    state: BotsUiState,
    nowSeconds: Double,
    needsYou: List<NeedsYou> = emptyList(),
    rooms: List<Room> = emptyList(),
) {
    SidebarFrame { footer ->
        Column(Modifier.fillMaxSize()) {
            MainHeader(gatewayLabel = "homelab", connection = null, onAccount = {}, onSettings = {}, onSearch = null)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                BotsRoster(
                    state = state,
                    avatars = emptyMap(),
                    selectedId = null,
                    selectedRunning = false,
                    nowSeconds = nowSeconds,
                    actions = PreviewBotActions,
                    onRetry = {},
                    onDismissNotice = {},
                    needsYou = needsYou,
                    rooms = rooms,
                    roomsAvailable = rooms.isNotEmpty(),
                )
            }
        }
        MobileBottomDock(
            tabs = listOf(MobileSidebarTab.Chats, MobileSidebarTab.Bots, MobileSidebarTab.Hub),
            selectedTab = MobileSidebarTab.Bots,
            onSelectTab = {},
            botsBadge = needsYou.size,
            hubBadge = 2,
            message = null,
            onDismissMessage = {},
            onNewChat = {},
            modifier = Modifier.align(Alignment.BottomCenter).then(footer),
        )

    }
}

internal object PreviewBotActions : BotActions {
    override fun open(bot: Bot) = Unit
    override fun setPinned(bot: Bot, pinned: Boolean) = Unit
    override fun setHidden(bot: Bot, hidden: Boolean) = Unit
    override fun startFresh(bot: Bot) = Unit
    override fun openRecent(bot: Bot) = Unit
    override fun newChat(bot: Bot) = Unit
    override fun create() = Unit
    override fun edit(bot: Bot) = Unit
    override fun duplicate(bot: Bot) = Unit
    override fun delete(bot: Bot) = Unit
    override fun checkAgain(bot: Bot) = Unit
    override fun routines(bot: Bot) = Unit
}

private val SessionListFilter.label: StringResource
    get() = when (this) {
        SessionListFilter.Recent -> Res.string.sessions_mode_chats
        SessionListFilter.Archived -> Res.string.sessions_nav_archived
    }

/**
 * The app's name over the gateway in use, its dot showing the connection, and Settings; then the
 * search pill. With more than one profile, the name and gateway open a menu of them; otherwise the account sheet.
 */
@Composable
internal fun MainHeader(
    gatewayLabel: String,
    /** Null in previews, which have no connection to report. */
    connection: ConnectionState?,
    onAccount: () -> Unit,
    onSettings: () -> Unit,
    onSearch: (() -> Unit)?,
    /** Opens the filter and sort sheet; null, the header has no filter button. */
    onFilters: (() -> Unit)? = null,
    /** A filter or another order is set, so the filter button stands out. */
    filtersActive: Boolean = false,
    /** The gateway's profiles; with more than one, the header names the active one and opens them in a menu. */
    profiles: List<Profile> = emptyList(),
    /** The active profile's name, the launch profile's included. */
    activeProfile: String? = null,
    onProfile: (Profile) -> Unit = {},
    onOpenGateways: () -> Unit = {},
    /** The profile menu is opening. */
    onOpenMenu: () -> Unit = {},
    /** For previews: the profile menu drawn open. */
    menuInitiallyOpen: Boolean = false,
) {
    val accountLabel = stringResource(Res.string.sessions_account_and_gateways)
    val connectionText = stringResource(connectionWord(connection))
    val switching = profiles.size > 1
    val active = profiles.firstOrNull { it.name == activeProfile }
    var menuOpen by remember { mutableStateOf(menuInitiallyOpen) }
    Column {
        Row(
            Modifier.fillMaxWidth().clearOfWindowControls().padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isDesktop) 4.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // On the desktop this strip is the window's title bar: only the name and gateway are a button, as wide
            // as they are, and the rest of the strip drags the window (a double-click maximises it). The Box takes
            // what Settings leaves, so a long gateway name can't push Settings off the strip.
            Box(Modifier.weight(1f)) {
                // With profiles to switch between, they come first in a menu here, one tap from the list; the account
                // sheet is the menu's last row. With one, a tap opens the account sheet as before.
                DropdownMenu(
                    expanded = menuOpen,
                    onExpandedChange = { menuOpen = it },
                    alignment = AnchorAlignment.Start,
                    maxHeight = PROJECT_MENU_MAX_HEIGHT,
                    items = {
                        profiles.forEach { profile ->
                            val picked = profile.name == activeProfile
                            // A bot, as the account sheet's Profile row: the account row below is the person.
                            MenuChoice(profile.label, Glyphs.Bot, selected = picked, onClick = { if (!picked) onProfile(profile) })
                        }
                        MenuSeparator()
                        MenuAction(stringResource(Res.string.sessions_switch_gateway), Glyphs.ArrowLeftRight, onClick = onOpenGateways)
                        MenuAction(accountLabel, Glyphs.CircleUserRound, onClick = onAccount)
                    },
                ) {
                Column(
                    Modifier
                        .then(if (isDesktop) Modifier.widthIn(max = 200.dp) else Modifier.fillMaxWidth())
                        .heightIn(min = MinTouchTarget)
                        .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                        .handCursor()
                        .clickable(
                            onClickLabel = if (switching) stringResource(Res.string.sessions_switch_profile) else accountLabel,
                            role = if (switching) Role.DropdownList else Role.Button,
                            interactionSource = null,
                            indication = if (isDesktop) rememberHoverIndication(Theme[colors][text]) else LocalIndication.current,
                            onClick = {
                                when {
                                    !switching -> onAccount()
                                    menuOpen -> menuOpen = false
                                    else -> {
                                        menuOpen = true
                                        onOpenMenu()
                                    }
                                }
                            },
                        )
                        .then(if (isDesktop) Modifier.padding(horizontal = 6.dp) else Modifier)
                        .semantics(mergeDescendants = true) { stateDescription = connectionText },
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "Luna",
                        // The name alone, without the mark beside it, so it carries the header.
                        style = Theme[typography][heading].copy(
                            fontSize = if (isDesktop) 22.sp else 20.sp,
                            lineHeight = if (isDesktop) 27.sp else 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.02).em,
                        ),
                        color = Theme[colors][text],
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).background(connectionDot(connection), CircleShape))
                        Text(
                            gatewayLabel,
                            style = Theme[typography][caption].copy(fontSize = 12.sp),
                            color = Theme[colors][textTertiary],
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        // The profile takes what it needs up to a cap, and the gateway the rest: a long name of
                        // either is cut short and the chevron always shows.
                        if (switching && active != null) {
                            Text(
                                "· ${active.label}",
                                style = Theme[typography][caption].copy(fontSize = 12.sp),
                                color = Theme[colors][textSecondary],
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = PROFILE_NAME_MAX_WIDTH),
                            )
                        }
                        UnstyledIcon(
                            if (menuOpen) Glyphs.ChevronUp else Glyphs.ChevronDown,
                            contentDescription = null,
                            tint = Theme[colors][textTertiary],
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                }
            }
            if (!isDesktop && onSearch != null) {
                IconButton(
                    Glyphs.Search,
                    contentDescription = stringResource(Res.string.sessions_search_chats),
                    onClick = onSearch,
                    tint = Theme[colors][textSecondary],
                )
            }
            if (onFilters != null) {
                IconButton(
                    Glyphs.SlidersHorizontal,
                    contentDescription = stringResource(Res.string.port4_chatlist4_filter_sort),
                    onClick = onFilters,
                    tint = if (filtersActive) Theme[colors][accentText] else Theme[colors][textSecondary],
                )
            }
            val settingsWord = stringResource(Res.string.common_settings)
            IconButton(
                Glyphs.Settings,
                contentDescription = if (isDesktop) "$settingsWord (${keysLabel("Ctrl+,")})" else settingsWord,
                onClick = onSettings,
                tint = Theme[colors][textSecondary],
            )
        }
        // Desktop keeps the full-width search pill with Ctrl+Shift+F; phones put Search as an icon button
        // in the single header row above so conversations start immediately underneath.
        if (isDesktop) {
            if (onSearch != null) SearchPill(onSearch) else Spacer(Modifier.height(searchRowHeight()))
        }
    }
}

@Composable
private fun connectionDot(connection: ConnectionState?): Color = when (connection) {
    null, is ConnectionState.Connected -> Theme[colors][success]
    is ConnectionState.Failed, is ConnectionState.SessionExpired -> Theme[colors][danger]
    else -> Theme[colors][warning]
}

/** The dot's colour in words, for screen readers. */
internal fun connectionWord(connection: ConnectionState?): StringResource = when (connection) {
    null, is ConnectionState.Connected -> Res.string.sessions_connection_connected
    is ConnectionState.Failed -> Res.string.sessions_connection_not_connected
    is ConnectionState.SessionExpired -> Res.string.sessions_connection_signed_out
    is ConnectionState.Reconnecting -> Res.string.sessions_connection_reconnecting
    is ConnectionState.Connecting, ConnectionState.Idle -> Res.string.sessions_connection_connecting
}

/** The most the header's profile name takes, so the gateway's keeps some room beside it. */
private val PROFILE_NAME_MAX_WIDTH = 120.dp

/** How tall the search pill is drawn; the touch target around it can be taller. */
private val SEARCH_PILL_HEIGHT = 40.dp

/**
 * The search row: the touch target, and never less than the pill with 4dp over and under it, as a phone's 48dp
 * gives. The desktop's 36dp target is shorter than the pill, which left what follows (the Chats / Bots switch,
 * the support card) touching it.
 */
@Composable
private fun searchRowHeight() = maxOf(MinTouchTarget, SEARCH_PILL_HEIGHT + 8.dp)

/** A pill that opens search, in a full-height touch target (desktop). */
@Composable
private fun SearchPill(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = CircleShape
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = searchRowHeight())
            .padding(horizontal = 14.dp)
            .handCursor()
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = SEARCH_PILL_HEIGHT)
                .clip(shape)
                .background(Theme[colors][surface2], shape)
                .border(1.dp, Theme[colors][stroke], shape)
                .indication(interaction, rememberHoverIndication(Theme[colors][text]))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(Glyphs.Search, contentDescription = null, tint = Theme[colors][textMuted], modifier = Modifier.size(15.dp))
            Text(stringResource(Res.string.sessions_search_chats), style = Theme[typography][body].copy(fontSize = 14.sp), color = Theme[colors][textMuted], maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            // Its keys, as New chat names Ctrl+N.
            if (isDesktop) Text(keysLabel("Ctrl+Shift+F"), style = Theme[typography][caption], color = Theme[colors][textMuted], maxLines = 1)
        }
    }
}

/** Header shown while picking multiple chats: cancel, how many are picked, and Select all / Clear. */
@Composable
internal fun SelectionHeader(
    count: Int,
    allSelected: Boolean,
    canSelectAll: Boolean,
    onCancel: () -> Unit,
    onToggleAll: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clearOfWindowControls()
            .padding(start = 8.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            Glyphs.X,
            contentDescription = stringResource(Res.string.sessions_cancel_selection),
            onClick = onCancel,
            tint = Theme[colors][textSecondary],
        )
        Text(
            pluralStringResource(Res.plurals.sessions_selected_count, count, count),
            style = Theme[typography][heading],
            color = Theme[colors][text],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (canSelectAll) {
            Button(
                stringResource(if (allSelected) Res.string.sessions_deselect_all else Res.string.sessions_select_all),
                onClick = onToggleAll,
                variant = ButtonVariant.Ghost,
                size = ButtonSize.Small,
            )
        }
    }
}

/** A page's head: its title, Back unless it's a place on the phone's bar, and the page's [actions]. */
@Composable
internal fun SubpageHeader(title: String, onBack: () -> Unit, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) =
    LunaPageHead(title, onBack.takeUnless { LocalBarPlace.current }, subtitle = subtitle, actions = actions)

@Composable
private fun SearchHeader(viewModel: SessionsViewModel, focusAsks: Int, list: ListFocus, onClose: () -> Unit, onSubmit: () -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Each time it's asked for again (the search key, with the search already open) the field takes the focus back.
    LaunchedEffect(focusAsks) { focus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            state = viewModel.query,
            placeholder = stringResource(Res.string.sessions_search_chats),
            leadingIcon = Glyphs.Search,
            clearable = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            // On a desktop Enter opens the top match and Down steps from the field into the list. A phone's Search
            // key only puts the keyboard away, so the results can be looked through first.
            onKeyboardAction = if (isDesktop) KeyboardActionHandler { onSubmit() } else null,
            focusRequester = focus,
            modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
                (isDesktop && event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown).also { down ->
                    if (down && !list.focusFirst()) focusManager.moveFocus(FocusDirection.Down)
                }
            },
        )
        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.sessions_close_search), onClick = onClose, tint = Theme[colors][text])
    }
}

/**
 * The chats as the sidebar lists them, top to bottom, for the chat options menu: deleting the open chat there
 * opens the one listed after it, as a delete from the list does.
 */
class ShownChats {
    internal var rows: () -> List<SessionSummary> = { emptyList() }

    /** The chats in windows of their own, which don't take a deleted chat's place. */
    internal var windowed: () -> Set<String> = { emptySet() }

    /**
     * The chat to open once [deleted] is gone: the one after it, or before it when it was last; null when none is
     * left. A thread's row can carry a later id of its chat than the one that is open, so the lineage counts.
     */
    fun after(deleted: SessionSummary): SessionSummary? {
        val elsewhere = windowed()
        val list = rows().filter { it.isChat(deleted.id) || it.id !in elsewhere }
        return neighbourAfterRemoving(list, list.indexOfFirst { it.isChat(deleted.id) })
    }

    /** The chat to open once all of [deletedIds] are gone, when [openId] is among them. */
    fun afterAll(deletedIds: Set<String>, openId: String?): SessionSummary? {
        if (openId == null) return null
        val elsewhere = windowed()
        val list = rows().filter { it.isChat(openId) || (it.id !in deletedIds && it.id !in elsewhere) }
        return neighbourAfterRemoving(list, list.indexOfFirst { it.isChat(openId) })
    }
}

/**
 * The chats the sidebar's list shows, top to bottom. [recent] is the Recent list as sectioned and folded, [others]
 * its chats outside Threads (what a desktop's search lists before a word is typed), [filtered] what another filter
 * loaded (Archived) and [results] the search's. A search left open in a sidebar that isn't [visible] doesn't
 * count: nobody sees its results. Nor do results left behind on the Bots side ([botsSide]), which shows its roster.
 */
internal fun chatsInView(
    recent: List<SessionSummary>,
    others: List<SessionSummary>,
    filtered: List<SessionSummary>,
    results: List<SessionSummary>?,
    searchOpen: Boolean,
    recentFilter: Boolean,
    botsSide: Boolean,
    visible: Boolean,
    desktop: Boolean,
): List<SessionSummary> {
    val found = results.takeIf { visible }
    return when {
        !searchOpen && recentFilter && botsSide -> recent
        found != null -> found.pinnedFirst()
        searchOpen && visible && desktop -> others.pinnedFirst()
        recentFilter -> recent
        else -> filtered.pinnedFirst()
    }
}

/** Pinned chats first, as [SessionList] shows them. */
private fun List<SessionSummary>.pinnedFirst(): List<SessionSummary> = partition { it.pinned }.let { (pinned, rest) -> pinned + rest }

/** Lets the search field hand the focus to the first chat the list under it shows. */
private class ListFocus {
    var first: (() -> Boolean)? = null

    fun focusFirst(): Boolean = first?.invoke() ?: false
}

/** The pages available in Hub, in the order they are listed within each group. */
internal val NAV_PAGES = listOf(
    SidebarPage.Inbox,
    SidebarPage.Today,
    SidebarPage.Scheduled,
    SidebarPage.Insights,
    SidebarPage.SubscriptionUsage,
    SidebarPage.Magpie,
    SidebarPage.Capabilities,
    SidebarPage.Plugins,
    SidebarPage.Config,
    SidebarPage.Archived,
)

/** The Inbox needs push registration, which only some desktop builds support. */
internal fun navPages(desktop: Boolean, pushAvailable: Boolean = false): List<SidebarPage> =
    NAV_PAGES.filter { it != SidebarPage.Inbox || !desktop || pushAvailable }

/** The page buttons the sidebar shows, in order, as [settings] leave them; all of them before the settings are read. */
internal fun shownNavPages(settings: AppSettings?, desktop: Boolean, pushAvailable: Boolean = false): List<SidebarPage> =
    navPages(desktop, pushAvailable).filter { settings?.showsSidebarPage(it.name) ?: true }

/** A sidebar page's icon, on its button and in Settings › Sidebar pages. */
internal fun navIcon(page: SidebarPage): ImageVector = when (page) {
    SidebarPage.Chats -> Glyphs.MessagesSquare
    SidebarPage.Bots -> Glyphs.Bot
    SidebarPage.Inbox -> Glyphs.Inbox
    SidebarPage.Scheduled -> Glyphs.CalendarClock
    SidebarPage.Insights -> Glyphs.ChartColumn
    SidebarPage.SubscriptionUsage -> Glyphs.ChartPie
    SidebarPage.Magpie -> Glyphs.Bird
    SidebarPage.Capabilities -> Glyphs.Blocks
    SidebarPage.Plugins -> Glyphs.Puzzle
    SidebarPage.Config -> Glyphs.SlidersHorizontal
    SidebarPage.Archived -> Glyphs.Archive
    SidebarPage.Today -> Glyphs.Sun
}

/** A sidebar page's name on its button and in Settings › Sidebar pages. */
internal fun navLabel(page: SidebarPage): StringResource = when (page) {
    SidebarPage.Chats -> Res.string.sessions_mode_chats
    SidebarPage.Bots -> Res.string.sessions_mode_bots
    SidebarPage.Inbox -> Res.string.sessions_nav_inbox
    SidebarPage.Scheduled -> Res.string.sessions_nav_scheduled
    SidebarPage.Insights -> Res.string.sessions_nav_insights
    SidebarPage.SubscriptionUsage -> Res.string.chat_usage_subscription_cached
    SidebarPage.Magpie -> Res.string.sessions_nav_magpie
    SidebarPage.Capabilities -> Res.string.sessions_nav_capabilities
    SidebarPage.Plugins -> Res.string.sessions_nav_plugins
    SidebarPage.Config -> Res.string.sessions_nav_config
    SidebarPage.Archived -> Res.string.sessions_nav_archived
    SidebarPage.Today -> Res.string.proactive_today_title
}

/** The sidebar's [footer], with the archive's Undo toast above it when [undo] is given ([SidebarUndoToast]). */
@Composable
internal fun BoxScope.SidebarFooterStack(undo: SessionsViewModel?, footer: @Composable () -> Unit) {
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
        if (undo != null) {
            // The list's last rows scroll out from under the toast too, not just the footer.
            val toastInset = LocalToastInset.current
            val density = LocalDensity.current
            DisposableEffect(toastInset) { onDispose { toastInset.value = 0.dp } }
            Box(Modifier.onSizeChanged { toastInset.value = with(density) { it.height.toDp() } }) { SidebarUndoToast(undo) }
        }
        footer()
    }
}

/**
 * How much of a sidebar list's end the floating footer covers: room for its last rows to scroll out from under it,
 * and where its scrollbar stops. Measured on the desktop, whose account row is shorter than the 96dp kept for the
 * phone's New chat pill; with that fixed room counted as content, a list that fits showed a scrollbar (#556).
 */
internal val LocalFooterInset = compositionLocalOf { 96.dp }

/** The height of the Undo toast shown above the sidebar's footer ([SidebarFooterStack]), added to [LocalFooterInset]. */
private val LocalToastInset = compositionLocalOf { mutableStateOf(0.dp) }

/**
 * What stands under Home's Ask line: what it can do with the words so far ([offers]), then what they are found in: saved
 * messages and the copies on this device ([extras]), and the chats the gateway [found]. The [list] of those draws the
 * rest over itself, so that it all scrolls as one page.
 */
@Composable
private fun AskResults(
    query: TextFieldState,
    found: List<SessionSummary>?,
    searching: Boolean,
    searchedFor: String?,
    extras: @Composable (words: String) -> Unit,
    offers: @Composable (typed: String) -> Unit,
    list: @Composable (chats: List<SessionSummary>, header: LazyListScope.() -> Unit) -> Unit,
) {
    val typed = query.text.toString()
    val chats = found.orEmpty().takeIf { typed.isNotBlank() }.orEmpty()
    list(chats) {
        item(key = "ask-offers") { offers(typed) }
        if (typed.isBlank()) return@list
        item(key = "ask-extras") { extras(searchedFor.orEmpty()) }
        when {
            chats.isNotEmpty() -> item(key = "ask-chats") { LunaSectionLabel(stringResource(Res.string.luna_shell_dest_chats)) }
            searching || searchedFor != typed.trim() -> item(key = "ask-searching") { ListSpinner() }
            else -> item(key = "ask-none") {
                Text(
                    stringResource(Res.string.moon_home_ask_none), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary],
                    modifier = Modifier.padding(horizontal = LunaGutter, vertical = 14.dp),
                )
            }
        }
    }
}

/** How far a page under the status bar can run on up behind it: the bar's height on a phone's Home, nothing elsewhere. */
private val LocalBehindBar = compositionLocalOf { 0.dp }

/** Takes [up] more room over its top edge, where the page's own ground goes on. */
private fun Modifier.reachesUp(up: Dp): Modifier = if (up <= 0.dp) this else layout { measurable, constraints ->
    val more = up.roundToPx()
    val placed = measurable.measure(constraints.copy(minHeight = constraints.minHeight + more, maxHeight = constraints.maxHeight + more))
    layout(placed.width, placed.height - more) { placed.placeRelative(0, -more) }
}

/**
 * The sidebar's ground, under the system bars' insets; [content] puts the modifier it's given on the footer. With [overBar]
 * the footer is a phone's bar, which runs on under the system's own and keeps clear of it itself. A page's head goes on [fold].
 */
@Composable
internal fun SidebarFrame(modifier: Modifier = Modifier, overBar: Boolean = false, fold: HeadFold? = null, content: @Composable BoxScope.(footer: Modifier) -> Unit) {
    val density = LocalDensity.current
    var measured by remember { mutableStateOf<Dp?>(null) }
    val toast = remember { mutableStateOf(0.dp) }
    // Until it has been laid out, a footer is taken to be as tall as it will be.
    val footer = if (overBar) measured ?: HorizonBarHeight else measured.takeIf { isDesktop } ?: 96.dp
    val sides = if (overBar) WindowInsetsSides.Top + WindowInsetsSides.Start else WindowInsetsSides.Vertical + WindowInsetsSides.Start
    val above = if (overBar) with(density) { WindowInsets.safeDrawing.getTop(this).toDp() } else 0.dp
    CompositionLocalProvider(
        LocalFooterInset provides footer + toast.value,
        LocalToastInset provides toast,
        LocalBehindBar provides above,
        LocalHeadFold provides fold,
    ) {
        Box(
            modifier
                .then(if (fold != null) Modifier.nestedScroll(fold) else Modifier)
                .fillMaxSize()
                .halo()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(sides))
                // The keyboard still pushes the page up: only the system's bar is run under.
                .then(if (overBar) Modifier.imePadding() else Modifier),
        ) {
            content(Modifier.onSizeChanged { measured = with(density) { it.height.toDp() } })
        }
    }
}

/**
 * Footer shown while picking multiple chats: bulk Pin/Unpin (in Recent), Archive/Unarchive, and Delete.
 * Fits cleanly at 360dp wide while keeping 48dp touch targets.
 */
@Composable
private fun SelectionBottomBar(
    enabled: Boolean,
    archivedView: Boolean,
    pinTarget: Boolean,
    message: Said?,
    onDismissMessage: () -> Unit,
    onPin: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    /** Moves the picked chats into a project (chats3); null leaves Move out. */
    onMove: (() -> Unit)? = null,
) {
    // On a phone's Home it stands on the horizon, over the system's bar, where the bar was.
    val home = LocalLunaListMode.current == LunaListMode.Home
    Column(modifier.fillMaxWidth()) {
        if (message != null) MessageBanner(message.text(), onDismiss = onDismissMessage, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        Box(Modifier.fillMaxWidth().horizon(veil = HorizonBarVeil).pointerInput(Unit) { }.then(if (home) Modifier.navigationBarsPadding() else Modifier)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = HorizonRise, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!archivedView) {
                    SelectionActionButton(
                        label = stringResource(if (pinTarget) Res.string.sessions_pin else Res.string.sessions_unpin),
                        icon = if (pinTarget) Glyphs.Pin else Glyphs.PinOff,
                        enabled = enabled,
                        onClick = onPin,
                        modifier = Modifier.weight(1f),
                    )
                }
                SelectionActionButton(
                    label = stringResource(if (archivedView) Res.string.sessions_unarchive else Res.string.sessions_archive),
                    icon = if (archivedView) Glyphs.ArchiveRestore else Glyphs.Archive,
                    enabled = enabled,
                    onClick = onArchive,
                    modifier = Modifier.weight(1f),
                )
                if (onMove != null && !archivedView) {
                    SelectionActionButton(
                        label = stringResource(Res.string.chats3_bulk_move),
                        icon = dev.hermeskotlin.ui.chats3.Chats3MoveIcon,
                        enabled = enabled,
                        onClick = onMove,
                        modifier = Modifier.weight(1f),
                    )
                }
                SelectionActionButton(
                    label = stringResource(Res.string.sessions_delete),
                    icon = Glyphs.Trash2,
                    enabled = enabled,
                    destructive = true,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SelectionActionButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val fg = if (destructive) Theme[colors][danger] else Theme[colors][text]
    Column(
        modifier
            .heightIn(min = 60.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .handCursor(enabled)
            .navPressTint(interaction, fg)
            .clickable(interaction, rememberHoverIndication(fg, shape), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        UnstyledIcon(icon.duotone(), contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Text(
            label,
            style = Theme[typography][dev.hermeskotlin.designsystem.label].copy(fontSize = 12.5.sp, lineHeight = 16.sp),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The wide sidebar's foot: who is signed in, with Settings beside it ([onSettings]), the list going dark above them. A
 * failed row action shows its message just above. In the classic sidebar, on a phone, a "New chat" key and the account.
 */
@Composable
private fun BottomBar(
    userLabel: String?,
    /** Null in previews, which have no connection to report. */
    connection: ConnectionState?,
    message: Said?,
    onDismissMessage: () -> Unit,
    onNewChat: () -> Unit,
    onAccount: () -> Unit,
    modifier: Modifier = Modifier,
    /** Where the desktop's account row is, for its menu to open over it. */
    onAccountBounds: (Rect) -> Unit = {},
    onSettings: (() -> Unit)? = null,
) {
    val ground = Theme[colors][sidebarColor]
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(24.dp).background(Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground))))
        // Opaque under the banner too, so no row shows around it.
        Column(Modifier.fillMaxWidth().background(ground)) {
            if (message != null) MessageBanner(message.text(), onDismiss = onDismissMessage, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            if (isDesktop || onSettings != null) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AccountRow(userLabel, connection, onClick = onAccount, modifier = Modifier.weight(1f).onGloballyPositioned { onAccountBounds(it.boundsInWindow()) })
                    if (onSettings != null) IconButton(
                        LunaDestination.Settings.icon, contentDescription = stringResource(LunaDestination.Settings.label), onClick = onSettings, tint = Theme[colors][textSecondary],
                    )
                }
                return@Column
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NewChatPill(onNewChat, Modifier.weight(1f))
                Avatar(userLabel, connection, onClick = onAccount)
            }
        }
    }
}

/** The accent pill, glowing, that starts a chat. */
@Composable
private fun NewChatPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = CircleShape
    val fill = Theme[colors][accent]
    Box(
        modifier
            .heightIn(min = MinTouchTarget)
            .handCursor()
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (isDesktop) MinTouchTarget else 46.dp)
                .glow(shape, Shadow(radius = 14.dp, color = fill.copy(alpha = 0.4f), offset = DpOffset(0.dp, 4.dp)))
                .clip(shape)
                .background(fill, shape)
                .indication(interaction, rememberHoverIndication(Theme[colors][onAccent]))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(Glyphs.SquarePen, contentDescription = null, tint = Theme[colors][onAccent], modifier = Modifier.size(16.dp))
            Text(
                stringResource(Res.string.sessions_new_chat),
                style = Theme[typography][body].copy(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold),
                color = Theme[colors][onAccent],
                maxLines = 1,
            )
            // The desktop shows its shortcut, as a desktop menu does.
            if (isDesktop) {
                Text(
                    keysLabel("Ctrl+N"),
                    style = Theme[typography][caption],
                    color = Theme[colors][onAccent].copy(alpha = 0.7f),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The user's initials on a 46dp disc, opening the account sheet, with a dot when the connection isn't healthy:
 * the header that also shows it is gone in search and on subpages.
 */
@Composable
private fun Avatar(userLabel: String?, connection: ConnectionState?, onClick: () -> Unit) {
    val accountWord = stringResource(Res.string.sessions_account)
    val connectionText = stringResource(connectionWord(connection))
    val down = connection != null && connection !is ConnectionState.Connected
    AvatarButton(
        // Who's signed in, and the link when it's down, named on hover as the icon buttons beside it are.
        listOfNotNull(userLabel?.takeIf { it.isNotBlank() } ?: accountWord, connectionText.takeIf { down }).joinToString(" · "),
        userLabel,
        connection,
        accountWord,
        connectionText.takeIf { down },
        onClick,
    )
}

@Composable
private fun AvatarButton(
    tooltip: String,
    userLabel: String?,
    connection: ConnectionState?,
    accountWord: String,
    connectionText: String?,
    onClick: () -> Unit,
) = Tooltip(tooltip) {
    val initials = userLabel?.initials()
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(MinTouchTarget)
            .handCursor()
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = accountWord, onClick = onClick)
            .semantics {
                contentDescription = accountWord
                if (connectionText != null) stateDescription = connectionText
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                // As big as the New chat pill beside it.
                .size(if (isDesktop) MinTouchTarget else 46.dp)
                .clip(CircleShape)
                .background(Theme[colors][surface3])
                .indication(interaction, rememberHoverIndication(Theme[colors][text]))
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            if (initials.isNullOrEmpty()) {
                UnstyledIcon(Glyphs.CircleUser, contentDescription = null, tint = Theme[colors][textSecondary], modifier = Modifier.size(22.dp))
            } else {
                Text(initials, style = Theme[typography][label].copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Theme[colors][textSecondary])
            }
        }
        if (connection != null && connection !is ConnectionState.Connected) {
            Box(
                Modifier
                    .size(14.dp)
                    .align(Alignment.TopEnd)
                    .background(Theme[colors][sidebarColor], CircleShape)
                    .padding(2.dp)
                    .background(connectionDot(connection), CircleShape),
            )
        }
    }
}

/**
 * Who is signed in, one row that opens the account's menu, as desktop apps keep the account at the sidebar's foot: their
 * initials, their name, and under it how the link stands when it isn't well.
 */
@Composable
private fun AccountRow(userLabel: String?, connection: ConnectionState?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val accountWord = stringResource(Res.string.sessions_account)
    val name = userLabel?.takeIf { it.isNotBlank() } ?: accountWord
    val connectionText = stringResource(connectionWord(connection))
    val down = connection != null && connection !is ConnectionState.Connected
    Row(
        modifier
            .heightIn(min = if (isDesktop) 44.dp else 52.dp)
            .clip(shape)
            .handCursor()
            .clickable(interaction, indication = rememberHoverIndication(Theme[colors][text], shape), role = Role.Button, onClickLabel = accountWord, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { stateDescription = connectionText },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).background(Theme[colors][surface3], CircleShape), contentAlignment = Alignment.Center) {
            val initials = userLabel?.initials()
            if (initials.isNullOrEmpty()) {
                UnstyledIcon(Glyphs.CircleUser, contentDescription = null, tint = Theme[colors][textSecondary], modifier = Modifier.size(18.dp))
            } else {
                Text(initials, style = Theme[typography][label].copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = Theme[colors][textSecondary])
            }
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = Theme[typography][label], color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (down) Text(connectionText, style = Theme[typography][caption], color = Theme[colors][if (connection is ConnectionState.Failed || connection is ConnectionState.SessionExpired) eclipse else textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun String.initials(): String =
    substringBefore('@').split(' ', '.', '_', '-').filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }

@Composable
private fun SessionList(
    sessions: List<SessionSummary>,
    selectedId: String?,
    onOpen: (SessionSummary) -> Unit,
    onActions: (SessionSummary) -> Unit,
    /** A chat's actions for its right-click menu, on the desktop; null, rows have none. */
    menu: ((SessionSummary) -> List<RowMenuItem>)? = null,
    /** What a right swipe on a chat's row does; null, the row doesn't swipe right. */
    swipeRight: (SessionSummary) -> SwipeAction? = { null },
    /** What a left swipe on a chat's row does; null, the row doesn't swipe left. */
    swipeLeft: (SessionSummary) -> SwipeAction? = { null },
    showSnippets: Boolean = false,
    canLoadMore: Boolean = false,
    loadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    /** What each row says besides its title: waiting on the user, or an unread reply. */
    statuses: Map<String, RowStatus> = emptyMap(),
    /** Sessions with unsent text, marked "Draft". */
    drafts: Set<String> = emptySet(),
    /** Pinned chats under a "PINNED" label, then [status] and the rest. */
    sectioned: Boolean = false,
    /** Phone: groups unpinned chats by calendar bucket (Today, Yesterday, Previous 7 days, Older). */
    mobileGrouped: Boolean = false,
    /** Phone: promotes chats actively blocked on user approval/question to a top "Needs you" section. */
    showPriorityWaiting: Boolean = false,
    /** Reference clock for [mobileGrouped] date buckets. */
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    /** Which project each chat is in, named on pinned rows. */
    projectIndex: ProjectIndex = ProjectIndex.Empty,
    /** The project the list is narrowed to, whose name the rows leave out. */
    shownProject: Project? = null,
    /** The Threads section, above Pinned; [sessions] no longer holds their chats. */
    threads: List<ThreadRow> = emptyList(),
    onOpenThread: (ThreadRow) -> Unit = {},
    onThreadActions: (ThreadRow) -> Unit = {},
    /** The Threads section shows drag handles; [onReordered] gets the order once the user is done. */
    reorderingThreads: Boolean = false,
    onReordered: (List<String>) -> Unit = {},
    /** The Pinned section is folded to the chats [visiblePinned] keeps. */
    pinnedCollapsed: Boolean = false,
    /** Folds or unfolds the Pinned section; null, its label is plain text. */
    onTogglePinned: (() -> Unit)? = null,
    /** The Threads section is folded to the threads [visibleThreads] keeps. */
    threadsCollapsed: Boolean = false,
    /** Folds or unfolds the Threads section; null, its label is plain text. */
    onToggleThreads: (() -> Unit)? = null,
    /** Filters and the loading, error or empty notices, shown above the unpinned chats. */
    /** Given a way to focus the first chat listed, for a field above the list. */
    focus: ListFocus? = null,
    /** Multi-select mode: tapping rows ticks them instead of opening, and swipes pause. */
    selectionMode: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    /** Phone: tapping a row's leading disc starts multi-select with that chat ticked. */
    onStartSelect: ((SessionSummary) -> Unit)? = null,
    onToggleSelect: (SessionSummary) -> Unit = {},
    status: LazyListScope.() -> Unit = {},
    /** Luna's Home (pinned chats as cards) or wide sidebar draws the rows in glass lists; Classic as they were. */
    listMode: LunaListMode = LunaListMode.Classic,
    /** With more than one gateway, where each chat is ("gateway · profile"); null shows no origin. */
    originOf: (SessionSummary) -> String? = { null },
    /** The pinned chats are moved to the top; off, they stay where [sessions] orders them (upstream #741). */
    pinsFirst: Boolean = true,
    /** The chats Home's card of what goes on names itself: the list leaves them out. */
    nowIds: Set<String> = emptySet(),
    /** What stands at the end of the list's first heading: the key to what it shows and its order. */
    tools: (@Composable RowScope.() -> Unit)? = null,
    /** Home's Moon stands at its top: the list runs on up behind the status bar, or the Moon would be cut there. */
    behindBar: Boolean = false,
    header: LazyListScope.() -> Unit = {},
) {
    // Side chats are reached from the chat they came from, not listed (chatnav4/ChatNav4SideChat.kt).
    @Suppress("NAME_SHADOWING")
    val sessions = dev.hermeskotlin.ui.chatnav4.withoutSideChats(sessions)
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, canLoadMore, sessions.size) { if (nearEnd && canLoadMore) onLoadMore() }

    // A desktop's type-ahead: letters typed while a chat has the focus move it to the next chat whose title starts so.
    val positions = remember { HashMap<Any, Int>() }
    val requesters = remember { HashMap<String, FocusRequester>() }
    val typeAhead = remember { TypeAhead() }
    val scope = rememberCoroutineScope()
    val inputMode = LocalInputModeManager.current
    // Brings a chat's row into view and gives it the focus, ringed as keys moved it there.
    val focusRow: (String, Int) -> Unit = { id, above ->
        scope.launch {
            if (listState.layoutInfo.visibleItemsInfo.none { it.key == id }) {
                positions[id]?.let { listState.scrollToItem((it - above).coerceAtLeast(0)) }
                withFrameNanos { }
            }
            requesters[id]?.let { row ->
                inputMode.requestInputMode(InputMode.Keyboard)
                runCatching { row.requestFocus() }
            }
        }
    }
    val jump: (KeyEvent) -> Boolean = jump@{ event ->
        // The character a letter types comes after its key-down; the list keeps it, or the window's typing would
        // take it on to the composer.
        if (event.type == KeyEventType.Unknown) return@jump TypeAhead.isLetter(event)
        // The chats as listed: one in a folded section isn't there to go to.
        val listed = sessions.filter { it.id in positions }.sortedBy { positions[it.id] }
        val target = typeAhead.next(event, listed) ?: return@jump false
        focusRow(target.id, 3)
        true
    }
    if (focus != null) {
        val listed by rememberUpdatedState(sessions)
        DisposableEffect(focus) {
            val first = first@{
                val top = listed.filter { it.id in positions }.minByOrNull { positions.getValue(it.id) } ?: return@first false
                focusRow(top.id, 0)
                true
            }
            focus.first = first
            onDispose { if (focus.first === first) focus.first = null }
        }
    }

    val luna = listMode != LunaListMode.Classic
    // A chat that something new came to glides up to its new place, and the ones it passes make way.
    val glides = luna && lunaMotionAllowed()
    // Folders the user made of chats whose titles start alike (chatnav4/ChatNav4SmartFolders.kt); none, no change.
    val smartFolders = dev.hermeskotlin.ui.chatnav4.rememberSmartFolders()
    // The list under project headings, when that option is on and the list shows every project (projects5).
    val byProject5 = chatList5Prefs().byProject && shownProject == null
    val lunaRows: LazyListScope.() -> Unit = lunaRows@{
        header()
        val compact = listMode == LunaListMode.Nav
        // Home names what goes on in its card and shows the pinned chats as worlds; picking several takes plain rows.
        val worlds = listMode == LunaListMode.Home && !selectionMode
        // The list's key stands at the end of its first heading, whichever that is.
        var key = tools
        fun takeKey() = key.also { key = null }
        val (priorityWaiting, remaining) = if (sectioned && showPriorityWaiting && !selectionMode && !worlds) {
            splitPriorityWaiting(sessions, statuses)
        } else {
            emptyList<SessionSummary>() to sessions
        }
        val (pinned, others) = if (sectioned) remaining.partition { it.pinned } else emptyList<SessionSummary>() to remaining
        val unnested = if (worlds && nowIds.isNotEmpty()) others.filter { it.id !in nowIds } else others
        val lunaRow: @Composable (SessionSummary, Boolean) -> Unit = { session, branch ->
            val focus = remember(session.id) { FocusRequester() }
            DisposableEffect(session.id) {
                requesters[session.id] = focus
                onDispose { if (requesters[session.id] === focus) requesters.remove(session.id) }
            }
            SwipeRow(
                start = if (selectionMode) null else swipeRight(session),
                end = if (selectionMode) null else swipeLeft(session),
                shape = RoundedCornerShape(Theme[radii][radiusMedium]),
            ) { swipeActions ->
                dev.hermeskotlin.ui.home.LunaChatRow(
                    session,
                    status = statuses[session.id],
                    draft = session.id in drafts,
                    selected = !selectionMode && session.id == selectedId,
                    onClick = { if (selectionMode) onToggleSelect(session) else onOpen(session) },
                    onActions = { if (selectionMode) onToggleSelect(session) else onActions(session) },
                    menu = if (selectionMode) null else menu?.let { items -> { items(session) } },
                    selectionMode = selectionMode,
                    checked = session.id in selectedIds,
                    projectLabel = if (sectioned && session.pinned) projectIndex.labelFor(session, shownProject) else null,
                    origin = originOf(session),
                    snippet = showSnippets,
                    compact = compact,
                    indent = if (branch) BRANCH_INDENT else 0.dp,
                    nowMillis = nowMillis,
                    modifier = swipeActions.focusRequester(focus),
                )
            }
        }
        // The rows of [chats], its branches nested under the chats they came from.
        fun LazyListScope.lunaGroup(chats: List<SessionSummary>) {
            val nested = nestBranches(chats)
            val shown = nested.map { it.session }
            val branched = nested.filter { it.nested }.mapTo(HashSet()) { it.session.id }
            items(shown, key = { it.id }, contentType = { SessionRowType }) { s -> Box(glide(glides)) { lunaRow(s, s.id in branched) } }
        }
        if (!sectioned) {
            lunaGroup(pinned + unnested)
            if (loadingMore) item(key = "loading-more") { ListSpinner() }
            return@lunaRows
        }
        if (priorityWaiting.isNotEmpty()) {
            val atEnd = takeKey()
            item(key = "label-needs-you", contentType = SectionLabelType) {
                LunaSectionLabel(stringResource(Res.string.luna_shell_section_needs_you), tint = Theme[colors][eclipse], tools = atEnd)
            }
            lunaGroup(priorityWaiting)
        }
        if (threads.isNotEmpty()) {
            if (reorderingThreads) {
                item(key = "threads-reorder") {
                    ThreadReorder(threads, { projectIndex.labelFor(it.session, shownProject) }, onDone = onReordered)
                }
            } else {
                val atEnd = takeKey()
                item(key = "label-threads", contentType = SectionLabelType) {
                    LunaSectionLabel(
                        stringResource(Res.string.luna_shell_section_threads),
                        tools = atEnd,
                        collapsed = threadsCollapsed.takeIf { onToggleThreads != null },
                        onToggle = onToggleThreads,
                        toggleLabel = stringResource(if (threadsCollapsed) Res.string.sessions_show_threads else Res.string.sessions_hide_threads),
                    )
                }
                val shownThreads = visibleThreads(threads, threadsCollapsed, selectedId, statuses, drafts)
                items(shownThreads, key = { "thread-${it.thread.id}" }, contentType = { SessionRowType }) { t ->
                    dev.hermeskotlin.ui.home.LunaChatRow(
                        t.session.copy(title = t.thread.name),
                        status = statuses[t.session.id],
                        draft = t.session.id in drafts,
                        selected = !selectionMode && (t.session.id == selectedId || t.thread.sessionId == selectedId),
                        onClick = { if (!selectionMode) onOpenThread(t) },
                        onActions = { if (!selectionMode) onThreadActions(t) },
                        thread = true,
                        projectLabel = projectIndex.labelFor(t.session, shownProject),
                        compact = compact,
                        nowMillis = nowMillis,
                        modifier = Modifier
                            .then(if (selectionMode) Modifier.alpha(0.45f) else Modifier)
                            .then(if (isDesktop && !selectionMode) Modifier.onSecondaryPress { onThreadActions(t) } else Modifier),
                    )
                }
            }
        }
        dev.hermeskotlin.ui.chatextras4.forMeListItems(this, sessions, onOpen) // For me, above Pinned (chatextras4)
        if (pinned.isNotEmpty() && worlds) {
            item(key = "pins", contentType = "luna-pins") {
                LunaPinnedWorlds(pinned, statuses, selectedId, onOpen, onActions, Modifier.padding(top = 4.dp, bottom = 10.dp))
            }
        } else if (pinned.isNotEmpty()) {
            val atEnd = takeKey()
            item(key = "label-pinned", contentType = SectionLabelType) {
                LunaSectionLabel(
                    stringResource(Res.string.luna_shell_section_pinned),
                    collapsed = pinnedCollapsed.takeIf { onTogglePinned != null },
                    onToggle = onTogglePinned,
                    toggleLabel = stringResource(if (pinnedCollapsed) Res.string.sessions_show_pinned else Res.string.sessions_hide_pinned),
                    tools = atEnd,
                )
            }
            lunaGroup(visiblePinned(pinned, pinnedCollapsed, selectedId, statuses, drafts, selectedIds))
        }
        val byDay = mobileGrouped && !byProject5
        // With no heading of its own to stand by, the key gets one: there is always a way to change what the list shows.
        if (key != null && (unnested.isEmpty() || !byDay && !byProject5 || smartFolders.folders.isNotEmpty())) {
            val atEnd = takeKey()
            item(key = "label-chats", contentType = SectionLabelType) { LunaSectionLabel(stringResource(Res.string.luna_shell_dest_chats), tools = atEnd) }
        }
        status()
        val rest = dev.hermeskotlin.ui.chatnav4.smartFolderItems(this, smartFolders, unnested, statuses) { s, _, _ -> lunaRow(s, false) }
        if (byProject5 && rest.isNotEmpty()) {
            chatProjectSections5(rest, projectIndex).forEach { section ->
                val atEnd = takeKey()
                item(key = "project5-${section.project?.id ?: "none"}", contentType = SectionLabelType) {
                    LunaSectionLabel(section.project?.label ?: stringResource(Res.string.projects5_list_no_project), tools = atEnd)
                }
                lunaGroup(section.chats)
            }
        } else if (byDay && rest.isNotEmpty()) {
            groupByDateBucket(rest, nowMillis).forEach { (bucket, chats) ->
                val atEnd = takeKey()
                item(key = "bucket-${bucket.name}", contentType = SectionLabelType) { Box(glide(glides)) { LunaSectionLabel(stringResource(bucket.lunaLabel), tools = atEnd) } }
                lunaGroup(chats)
            }
        } else {
            lunaGroup(rest)
        }
        if (loadingMore) item(key = "loading-more") { ListSpinner() }
    }
    val rows: LazyListScope.() -> Unit = rows@{
        if (luna) return@rows lunaRows()
        header()
        val (priorityWaiting, remaining) = if (sectioned && showPriorityWaiting && !selectionMode) {
            splitPriorityWaiting(sessions, statuses)
        } else {
            emptyList<SessionSummary>() to sessions
        }
        // Pinned chats stay on top, marked with a pin.
        val (pinned, unnested) = if (pinsFirst) remaining.partition { it.pinned } else emptyList<SessionSummary>() to remaining
        // A branched chat sits under the chat it was branched from, indented, when that one is listed too.
        val nesting = nestBranches(unnested)
        val rest = nesting.map { it.session }
        val branches = nesting.filter { it.nested }.mapTo(HashSet()) { it.session.id }
        // Grouped by day, a branch is nested only under a parent in its own day's group.
        val grouped = if (sectioned && mobileGrouped && rest.isNotEmpty()) {
            branches.clear()
            groupByDateBucket(unnested, nowMillis).map { (bucket, chats) ->
                val nested = nestBranches(chats)
                nested.filter { it.nested }.mapTo(branches) { it.session.id }
                bucket to nested.map { it.session }
            }
        } else null
        val row: @Composable (SessionSummary) -> Unit = { session ->
            val focus = remember(session.id) { FocusRequester() }
            DisposableEffect(session.id) {
                requesters[session.id] = focus
                onDispose { if (requesters[session.id] === focus) requesters.remove(session.id) }
            }
            SwipeRow(
                start = if (selectionMode) null else swipeRight(session),
                end = if (selectionMode) null else swipeLeft(session),
                shape = RoundedCornerShape(Theme[radii][radiusMedium]),
            ) { swipeActions ->
                SessionRow(
                    session,
                    selected = !selectionMode && session.id == selectedId,
                    showSnippet = showSnippets,
                    status = statuses[session.id],
                    draft = session.id in drafts,
                    // Pinned chats sit apart from their project's others, so their row names it.
                    projectLabel = if (sectioned && session.pinned) projectIndex.labelFor(session, shownProject) else null,
                    origin = originOf(session),
                    selectionMode = selectionMode,
                    checked = session.id in selectedIds,
                    onDiscClick = if (!isDesktop && !selectionMode && onStartSelect != null) ({ onStartSelect(session) }) else null,
                    onClick = { if (selectionMode) onToggleSelect(session) else onOpen(session) },
                    onActions = { if (selectionMode) onToggleSelect(session) else onActions(session) },
                    menu = if (selectionMode) null else menu?.let { items -> { items(session) } },
                    modifier = swipeActions
                        .then(if (session.id in branches) Modifier.padding(start = BRANCH_INDENT) else Modifier)
                        .focusRequester(focus),
                )
            }
        }
        if (sectioned) {
            if (priorityWaiting.isNotEmpty()) {
                item(key = "label-needs-you", contentType = SectionLabelType) {
                    ListLabel(stringResource(Res.string.sessions_filter_needs_you), color = Theme[colors][warning])
                }
                items(priorityWaiting, key = { it.id }, contentType = { SessionRowType }) { waitingChat ->
                    PriorityWaitingCard { row(waitingChat) }
                }
            }
            if (threads.isNotEmpty()) {
                if (reorderingThreads) {
                    // One item, so a dragged row moves among the others without the list recycling it.
                    item(key = "threads-reorder") {
                        ThreadReorder(threads, { projectIndex.labelFor(it.session, shownProject) }, onDone = onReordered)
                    }
                } else {
                    item(key = "label-threads", contentType = SectionLabelType) {
                        if (onToggleThreads != null) {
                            SectionToggle(
                                stringResource(Res.string.sessions_section_threads),
                                threads.size,
                                threadsCollapsed,
                                stringResource(Res.string.sessions_show_threads),
                                stringResource(Res.string.sessions_hide_threads),
                                onToggleThreads,
                            )
                        } else {
                            ListLabel(stringResource(Res.string.sessions_section_threads))
                        }
                    }
                    items(
                        visibleThreads(threads, threadsCollapsed, selectedId, statuses, drafts),
                        key = { "thread-${it.thread.id}" },
                        contentType = { SessionRowType },
                    ) { row ->
                        SessionRow(
                            row.session.copy(title = row.thread.name),
                            selected = !selectionMode && (row.session.id == selectedId || row.thread.sessionId == selectedId),
                            showSnippet = false,
                            status = statuses[row.session.id],
                            draft = row.session.id in drafts,
                            projectLabel = projectIndex.labelFor(row.session, shownProject),
                            thread = true,
                            onClick = { if (!selectionMode) onOpenThread(row) },
                            onActions = { if (!selectionMode) onThreadActions(row) },
                            // On a desktop the thread's actions are a menu at the pointer: a right-click opens it.
                            modifier = Modifier
                                .then(if (selectionMode) Modifier.alpha(0.45f) else Modifier)
                                .then(if (isDesktop && !selectionMode) Modifier.onSecondaryPress { onThreadActions(row) } else Modifier),
                        )
                    }
                }
            }
            dev.hermeskotlin.ui.chatextras4.forMeListItems(this, sessions, onOpen) // For me, above Pinned (chatextras4)
            if (pinned.isNotEmpty()) {
                item(key = "label-pinned", contentType = SectionLabelType) {
                    if (onTogglePinned != null) {
                        SectionToggle(
                            stringResource(Res.string.sessions_section_pinned),
                            pinned.size,
                            pinnedCollapsed,
                            stringResource(Res.string.sessions_show_pinned),
                            stringResource(Res.string.sessions_hide_pinned),
                            onTogglePinned,
                        )
                    } else {
                        ListLabel(stringResource(Res.string.sessions_section_pinned))
                    }
                }
                items(
                    visiblePinned(pinned, pinnedCollapsed, selectedId, statuses, drafts, selectedIds),
                    key = { it.id },
                    contentType = { SessionRowType },
                ) { row(it) }
            }
            // The filter chips (desktop) and loading/error/empty notices.
            status()
            if (grouped != null) {
                grouped.forEach { (bucket, chats) ->
                    item(key = "bucket-${bucket.name}", contentType = SectionLabelType) {
                        ListLabel(stringResource(bucket.label))
                    }
                    items(chats, key = { it.id }, contentType = { SessionRowType }) { row(it) }
                }
            } else {
                items(rest, key = { it.id }, contentType = { SessionRowType }) { row(it) }
            }
            if (loadingMore) item(key = "loading-more") { ListSpinner() }
            return@rows
        }
        items(pinned + rest, key = { it.id }, contentType = { SessionRowType }) { row(it) }
        if (loadingMore) item(key = "loading-more") { ListSpinner() }
    }
    val side = if (luna) LunaListSide else 8.dp
    val up = if (behindBar) LocalBehindBar.current else 0.dp
    TellsTheHead(listState)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().reachesUp(up).then(if (up > 0.dp) Modifier.fadeUnderBar(listState, up) else Modifier.fadeWhereMore(listState, length = edgeFade())).arrowFocus().then(if (isDesktop) Modifier.onKeyEvent(jump) else Modifier),
            // Room to scroll the last rows out from under the floating footer.
            contentPadding = PaddingValues(start = side, end = side, top = up, bottom = LocalFooterInset.current + if (luna) 16.dp else 0.dp),
            content = {
                positions.clear()
                PositionsScope(this, positions).rows()
            },
        )
        VerticalScrollbar(listState, Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = 2.dp, bottom = LocalFooterInset.current, end = 1.dp))
    }
}

/**
 * Notes where each keyed item lands in the list, so a row out of view can be scrolled to by its key. Everything
 * else is the list's own scope.
 */
private class PositionsScope(private val list: LazyListScope, private val positions: MutableMap<Any, Int>) : LazyListScope by list {
    private var next = 0

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        if (key != null) positions[key] = next
        next++
        list.item(key, contentType, content)
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) {
        if (key != null) for (i in 0 until count) positions[key(i)] = next + i
        next += count
        list.items(count, key, contentType, itemContent)
    }
}

/**
 * What a list's type-ahead has typed: letters typed within a second of each other add up to a title's start; the
 * same letter again steps to the next title that starts with it, as a desktop's lists do.
 */
internal class TypeAhead {
    private var typed = ""
    private var at = 0L
    private var last: String? = null

    /** The chat [event] moves to among [sessions], in their order; null when it isn't a letter to look for. */
    fun next(event: KeyEvent, sessions: List<SessionSummary>, now: Long = Clock.System.now().toEpochMilliseconds()): SessionSummary? {
        if (event.type != KeyEventType.KeyDown || !isLetter(event)) return null
        return next(event.utf16CodePoint.toChar(), sessions, now)
    }

    internal fun next(letter: Char, sessions: List<SessionSummary>, now: Long): SessionSummary? {
        typed = if (now - at > TYPE_AHEAD_PAUSE_MS) letter.toString() else typed + letter
        at = now
        val title = { s: SessionSummary -> s.title.orEmpty().trim() }
        // The same letter over and over steps through the chats it starts; anything longer finds its first match.
        val repeat = typed.length > 1 && typed.all { it.equals(typed[0], ignoreCase = true) }
        val prefix = if (repeat) typed.substring(0, 1) else typed
        val matches = sessions.filter { title(it).startsWith(prefix, ignoreCase = true) }
        if (matches.isEmpty()) return null
        val from = if (repeat || typed.length == 1) matches.indexOfFirst { it.id == last } else -1
        return matches[(from + 1) % matches.size].also { last = it.id }
    }

    companion object {
        /** Whether [event] types a character type-ahead looks for: not a control, a bare space or a shortcut. */
        fun isLetter(event: KeyEvent): Boolean {
            if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
            val code = event.utf16CodePoint
            return code > ' '.code && code != 0x7f && code <= 0xffff
        }
    }
}

private const val TYPE_AHEAD_PAUSE_MS = 1_000L

/** How long after the sidebar shows a desktop reads Hermes's config: past the start's own reads. */
private const val CONFIG_PREFETCH_DELAY = 4_000L

// Thread, pinned and other rows are all a SessionRow, so folding a section lets the list reuse their slots.
private const val SessionRowType = "session-row"
private const val SectionLabelType = "section-label"

/**
 * The Threads section while it is being put in order: each row has a handle to drag it up or down, the rows
 * making way as it passes them, and "Done" on the label saves the order.
 */
@Composable
private fun ThreadReorder(rows: List<ThreadRow>, projectLabel: (ThreadRow) -> String?, onDone: (List<String>) -> Unit) {
    val order = remember { mutableStateListOf<String>().apply { addAll(rows.map { it.thread.id }) } }
    // A thread added or removed meanwhile (on another device) joins or leaves the order where it stands.
    LaunchedEffect(rows) {
        val ids = rows.map { it.thread.id }
        order.retainAll(ids)
        ids.filterNot { it in order }.forEach { order.add(it) }
    }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableStateOf(0f) }
    var rowHeight by remember { mutableStateOf(1f) }
    val byId = rows.associateBy { it.thread.id }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = LunaGutter, top = 14.dp, bottom = 4.dp).semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(Res.string.sessions_threads_drag_to_reorder),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                modifier = Modifier.weight(1f),
            )
            Button(stringResource(Res.string.sessions_done), onClick = { onDone(order.toList()) }, variant = ButtonVariant.Tonal, size = ButtonSize.Small)
        }
        order.forEach { id ->
            val row = byId[id] ?: return@forEach
            // Keyed, so a row that swaps places keeps its drag going rather than starting over.
            key(id) {
                val lifted = dragging == id
                val dragLabel = stringResource(Res.string.sessions_drag_thread, row.thread.name)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MinTouchTarget)
                        .onSizeChanged { rowHeight = it.height.toFloat().coerceAtLeast(1f) }
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) offset else 0f }
                        .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                        .then(if (lifted) Modifier.background(Theme[colors][surface2]) else Modifier)
                        .padding(start = LunaGutter, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    World(row.session.worldSeed, size = 28.dp)
                    TitleAndProject(projectLabel(row), Modifier.weight(1f)) {
                        Text(
                            row.thread.name,
                            style = Theme[typography][body],
                            color = Theme[colors][text],
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        Modifier
                            .size(MinTouchTarget)
                            .handCursor()
                            .pointerInput(id) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragging = id
                                        offset = 0f
                                    },
                                    onDragEnd = { dragging = null; offset = 0f },
                                    onDragCancel = { dragging = null; offset = 0f },
                                ) { change, amount ->
                                    change.consume()
                                    offset += amount.y
                                    val at = order.indexOf(id)
                                    // Past half a row, it takes the neighbour's place and the offset starts from there.
                                    if (offset > rowHeight / 2 && at < order.lastIndex) {
                                        order.add(at + 1, order.removeAt(at))
                                        offset -= rowHeight
                                    } else if (offset < -rowHeight / 2 && at > 0) {
                                        order.add(at - 1, order.removeAt(at))
                                        offset += rowHeight
                                    }
                                }
                            }
                            .semantics { contentDescription = dragLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        UnstyledIcon(Glyphs.GripVertical, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/**
 * A thread's verbs, from its row's long press. Move up and Move down go past the next thread in [shown] (the
 * section as it shows now) and are left out at its ends.
 */
@Composable
internal fun ThreadActionsSheet(
    row: ThreadRow?,
    shown: List<ChatThread>,
    onDismiss: () -> Unit,
    onStartFresh: (ThreadRow) -> Unit,
    onRename: (ThreadRow) -> Unit,
    /** Moves the thread past the other one. */
    onMove: (ChatThread, ChatThread) -> Unit,
    onReorder: () -> Unit,
    onRemove: (ThreadRow) -> Unit,
    /** Opens the thread's chat in a window of its own, as a chat's menu does; null where there are no windows. */
    onNewWindow: ((ThreadRow) -> Unit)? = null,
    onDuplicate: ((SessionSummary) -> Unit)? = null,
) {
    // Keep the last row, and the section as it was then, while the sheet animates out: a move that lands
    // meanwhile mustn't add or drop items.
    var kept by remember { mutableStateOf(row to shown) }
    if (row != null) kept = row to shown
    ActionSheet(visible = row != null, onDismiss = onDismiss) {
        val (r, order) = kept
        r ?: return@ActionSheet
        val at = order.indexOfFirst { it.id == r.thread.id }
        val above = order.getOrNull(at - 1)?.takeIf { at >= 0 }
        val below = order.getOrNull(at + 1)?.takeIf { at >= 0 }
        SheetHeader(r.thread.name, stringResource(Res.string.sessions_thread))
        fun act(block: (ThreadRow) -> Unit) = { onDismiss(); block(r) }
        MenuRows {
            onNewWindow?.let { SheetAction(stringResource(Res.string.sessions_open_in_new_window), Glyphs.AppWindow, act(it)) }
            SheetAction(stringResource(Res.string.sessions_start_fresh), Glyphs.RotateCcw, act(onStartFresh))
            if (row != null && r.session.canBranchStored && onDuplicate != null) {
                SheetAction(stringResource(Res.string.branch85_duplicate), Glyphs.GitBranch, act { onDuplicate(it.session) })
            }
            SheetAction(stringResource(Res.string.sessions_rename_thread), Glyphs.Pencil, act(onRename))
            if (above != null || below != null) {
                MenuRule()
                above?.let { other -> SheetAction(stringResource(Res.string.sessions_move_up), Glyphs.ArrowUp, act { onMove(it.thread, other) }) }
                below?.let { other -> SheetAction(stringResource(Res.string.sessions_move_down), Glyphs.ArrowDown, act { onMove(it.thread, other) }) }
                SheetAction(stringResource(Res.string.sessions_reorder), Glyphs.GripVertical, { onDismiss(); onReorder() })
            }
            MenuRule()
            SheetAction(stringResource(Res.string.sessions_remove_thread), Glyphs.X, act(onRemove))
        }
    }
}

/** Names a thread, and its chat the same. A thread always has a name, so Save waits for one. */
@Composable
internal fun RenameThreadDialog(thread: ChatThread?, onDismiss: () -> Unit, onRename: (ChatThread, String) -> Unit) {
    var shown by remember { mutableStateOf(thread) }
    if (thread != null) shown = thread
    val t = shown ?: return
    val name = rememberTextFieldState(t.name)
    // On every open, so a cancelled edit doesn't come back.
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(thread != null, t.id) { if (thread != null) name.resetTo(t.name, inputMode) }
    val blank = name.text.isBlank()
    val submit = {
        if (!blank) {
            onDismiss()
            onRename(t, name.text.toString())
        }
    }
    Dialog(
        visible = thread != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.sessions_rename_thread),
        message = stringResource(Res.string.sessions_rename_thread_detail),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.sessions_save), onClick = submit, size = ButtonSize.Small, enabled = !blank)
        },
    ) {
        TextField(
            state = name,
            placeholder = t.name,
            autofocus = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { submit() },
        )
    }
}

/** Asks before a thread starts fresh: its chat is archived under the thread's name and the time. */
@Composable
internal fun StartThreadFreshDialog(thread: ChatThread?, onDismiss: () -> Unit, onConfirm: (ChatThread) -> Unit) {
    var shown by remember { mutableStateOf(thread) }
    if (thread != null) shown = thread
    val t = shown ?: return
    Dialog(
        visible = thread != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.sessions_start_thread_fresh_title, t.name),
        message = stringResource(Res.string.sessions_start_thread_fresh_detail, t.name),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.sessions_start_fresh), onClick = { onDismiss(); onConfirm(t) }, size = ButtonSize.Small)
        },
    )
}

@Composable
private fun ListLabel(text: String, color: Color = Theme[colors][textTertiary]) {
    Text(
        text.uppercase(),
        style = Theme[typography][eyebrow],
        color = color,
        maxLines = 1,
        modifier = Modifier.padding(start = 10.dp, top = 12.dp, bottom = 6.dp).semantics { heading() },
    )
}

/**
 * A section's "[title] · n" label as a toggle: a chevron points down while the section is open and right
 * while it is folded. [show] and [hide] are the click labels, naming what it holds ("Show pinned chats").
 */
@Composable
private fun SectionToggle(title: String, count: Int, collapsed: Boolean, show: String, hide: String, onToggle: () -> Unit) {
    val state = stringResource(if (collapsed) Res.string.sessions_collapsed else Res.string.sessions_expanded)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .handCursor()
            .clickable(onClickLabel = if (collapsed) show else hide, role = Role.Button, onClick = onToggle)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = state
            }
            .padding(start = 10.dp, end = 10.dp, top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${title.uppercase()} · $count",
            style = Theme[typography][eyebrow],
            color = Theme[colors][textTertiary],
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        UnstyledIcon(
            Glyphs.ChevronDown,
            contentDescription = null,
            tint = Theme[colors][textTertiary],
            modifier = Modifier.size(14.dp).rotate(if (collapsed) -90f else 0f),
        )
    }
}

/**
 * The [pinned] chats the Pinned section lists: all of them while it is open; folded, only the open chat
 * and those with something going on (waiting on the user, running, an unread reply, a draft), so folding
 * never hides what needs a look.
 */
internal fun visiblePinned(
    pinned: List<SessionSummary>,
    collapsed: Boolean,
    selectedId: String?,
    statuses: Map<String, RowStatus>,
    drafts: Set<String>,
    selectedIds: Set<String> = emptySet(),
): List<SessionSummary> =
    if (!collapsed) pinned
    else pinned.filter { it.id == selectedId || it.id in selectedIds || rowTone(statuses[it.id], it.id in drafts) != RowTone.Idle }

/** The [threads] the Threads section lists, folded the way [visiblePinned] folds Pinned. */
internal fun visibleThreads(
    threads: List<ThreadRow>,
    collapsed: Boolean,
    selectedId: String?,
    statuses: Map<String, RowStatus>,
    drafts: Set<String>,
): List<ThreadRow> =
    if (!collapsed) threads
    else threads.filter {
        it.session.id == selectedId || it.thread.sessionId == selectedId ||
            rowTone(statuses[it.session.id], it.session.id in drafts) != RowTone.Idle
    }

/** Whether a row with [status] stays in the list under this filter. */
internal fun AttentionFilter.keeps(status: RowStatus?): Boolean = when (this) {
    AttentionFilter.All -> true
    AttentionFilter.Running -> status?.running == true || status?.background?.any == true
    AttentionFilter.NeedsAttention -> status?.needsAttention == true
    AttentionFilter.Unread -> status?.newReply == true
    // Pinned and Drafts are the chat's own, not its status: see the overload below.
    AttentionFilter.Pinned, AttentionFilter.Drafts -> false
}

/** Whether [session] shows under this filter, given its row's [status] and whether it holds a [draft] (upstream #741). */
internal fun AttentionFilter.keeps(session: SessionSummary, status: RowStatus?, draft: Boolean): Boolean = when (this) {
    AttentionFilter.Pinned -> session.pinned
    AttentionFilter.Drafts -> draft
    else -> keeps(status)
}

/** What a row's disc shows, the most pressing first: waiting on the user, running, an unread reply, a draft. */
internal enum class RowTone { Approval, Question, Running, Background, Reply, Draft, Idle }

internal fun rowTone(status: RowStatus?, draft: Boolean): RowTone = when {
    status?.waiting == Waiting.Approval || status?.waiting == Waiting.Unknown -> RowTone.Approval
    status?.waiting != null -> RowTone.Question
    status?.running == true -> RowTone.Running
    status?.background?.any == true -> RowTone.Background
    status?.newReply == true -> RowTone.Reply
    draft -> RowTone.Draft
    else -> RowTone.Idle
}

/** The row's second line: everything [status] and [draft] say, as words to join, or empty for an idle chat. */
internal fun rowStatusWords(status: RowStatus?, draft: Boolean): List<StringResource> = listOfNotNull(
    status?.waiting?.let(::waitingWord),
    Res.string.sessions_status_running.takeIf { status?.running == true },
    Res.string.sessions_status_background.takeIf { status?.background?.any == true },
    Res.string.sessions_status_new_reply.takeIf { status?.newReply == true },
    Res.string.sessions_status_draft.takeIf { draft },
)

/** What a chat waits on the user for, in a row's words. */
internal fun waitingWord(waiting: Waiting): StringResource = when (waiting) {
    Waiting.Approval -> Res.string.sessions_waiting_approval
    Waiting.Question -> Res.string.sessions_waiting_question
    Waiting.Input -> Res.string.sessions_waiting_input
    Waiting.Unknown -> Res.string.sessions_waiting_unknown
}

/** [rowStatusWords] as the row shows them, or null for an idle chat. */
@Composable
private fun rowStatusLine(status: RowStatus?, draft: Boolean): String? =
    rowStatusWords(status, draft).map { stringResource(it) }.joinToString(" · ").ifEmpty { null }

/**
 * A session row: a status disc, the title over what the chat is doing, and its age in mono. A pinned
 * chat with nothing going on shows a pin instead of the disc. Long-press for actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SessionRow(
    session: SessionSummary,
    selected: Boolean,
    showSnippet: Boolean,
    status: RowStatus? = null,
    draft: Boolean = false,
    /** The project the chat is in, said lightly after the title; null shows none. */
    projectLabel: String? = null,
    /** The row is a thread's: marked as one rather than as pinned. */
    thread: Boolean = false,
    /** Multi-select mode: shows a check circle in place of the status disc. */
    selectionMode: Boolean = false,
    /** Tick state while [selectionMode] is on. */
    checked: Boolean = false,
    /** Phone: tapping the leading status circle starts multi-select with this chat ticked. */
    onDiscClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    onActions: () -> Unit,
    /** The row's right-click menu, on the desktop; null, a right-click does nothing. */
    menu: (() -> List<RowMenuItem>)? = null,
    /** Goes on the row's clickable node, as [SwipeRow]'s screen-reader actions must. */
    modifier: Modifier = Modifier,
    /** Another gateway's chat: its gateway (and profile) in a badge after the title; null for this gateway's. */
    origin: String? = null,
) {
    if (menu == null) return SessionRowContent(session, selected, showSnippet, status, draft, projectLabel, thread, selectionMode, checked, onDiscClick, onClick, onActions, modifier, origin = origin)
    var menuOpen by remember { mutableStateOf(false) }
    SessionRowContent(
        session, selected, showSnippet, status, draft, projectLabel, thread, selectionMode, checked, onDiscClick, onClick, onActions,
        modifier.onSecondaryPress { menuOpen = true }.menuKeys(menu),
        menuOpen = menuOpen,
        origin = origin,
    )
    RowContextMenu(menuOpen, onDismiss = { menuOpen = false }, items = menu)
}

/**
 * A chat's action in its row's right-click menu; [destructive] ones are in the danger color. [key] does it too while
 * the row has the focus (F2, Delete), named at the menu row's end.
 */
internal class RowMenuItem(
    val label: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val key: Key? = null,
    val run: () -> Unit,
)

/** A right-click menu of [items], at the pointer; picking one closes it, then runs it. */
@Composable
internal fun RowContextMenu(visible: Boolean, onDismiss: () -> Unit, items: () -> List<RowMenuItem>) {
    ContextMenu(visible, onDismiss) {
        for (item in items()) {
            MenuRow(item.label, item.icon, onClick = { onDismiss(); item.run() }, destructive = item.destructive, keys = item.key?.let(::keyName))
        }
    }
}

private fun keyName(key: Key): String? = when (key) {
    Key.F2 -> "F2"
    Key.Delete -> if (macKeys) "⌫" else "Del"
    else -> null
}

/** A focused row's [RowMenuItem.key]s, pressed alone. */
internal fun Modifier.menuKeys(menu: () -> List<RowMenuItem>): Modifier = onKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed || event.isShiftPressed) {
        return@onKeyEvent false
    }
    // A Mac deletes with Backspace, which its keyboards label Delete.
    val pressed = if (macKeys && event.key == Key.Backspace) Key.Delete else event.key
    val item = menu().firstOrNull { it.key == pressed } ?: return@onKeyEvent false
    item.run()
    true
}

/**
 * A right-button press, which opens a context menu on the desktop. Keyed on [onPress], so it acts on the row as
 * it is now; one [unless] says no to goes on to what's under it, such as a selection's own menu.
 */
internal fun Modifier.onSecondaryPress(unless: () -> Boolean = { false }, onPress: () -> Unit): Modifier = pointerInput(onPress) {
    awaitEachGesture {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed && !unless()) {
            event.changes.forEach { it.consume() }
            onPress()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionRowContent(
    session: SessionSummary,
    selected: Boolean,
    showSnippet: Boolean,
    status: RowStatus?,
    draft: Boolean,
    projectLabel: String?,
    thread: Boolean,
    selectionMode: Boolean,
    checked: Boolean,
    onDiscClick: (() -> Unit)?,
    onClick: () -> Unit,
    onActions: () -> Unit,
    modifier: Modifier,
    /** Its right-click menu is open: it stays lit as under the pointer, so it's clear which chat the menu is for. */
    menuOpen: Boolean = false,
    origin: String? = null,
) {
    // A desktop row is cut to a mouse's scale, as desktop sidebars list their items; a phone's to a thumb's.
    val shape = RoundedCornerShape(Theme[radii][if (isDesktop) radiusSmall else radiusMedium])
    val tone = rowTone(status, draft)
    val line = rowStatusLine(status, draft)
    val toneColor = Theme[colors][
        when (tone) {
            RowTone.Approval, RowTone.Question -> warning
            RowTone.Running, RowTone.Background, RowTone.Reply -> accentText
            RowTone.Draft -> textTertiary
            RowTone.Idle -> textMuted
        },
    ]
    val selectionStateText = if (selectionMode) {
        stringResource(if (checked) Res.string.sessions_row_selected else Res.string.sessions_row_not_selected)
    } else null
    val hasDiscTap = !selectionMode && !thread && onDiscClick != null
    val mobileDiscTarget = !isDesktop && hasDiscTap
    val done = chatIsDone(session.id)
    Row(
        modifier
            .fillMaxWidth()
            .then(if (selectionMode) Modifier.padding(vertical = 1.5.dp) else Modifier)
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .then(
                when {
                    selectionMode && checked -> Modifier
                        .background(Theme[colors][accentSoft], shape)
                        .border(1.dp, Theme[colors][accent].copy(alpha = 0.35f), shape)
                    selected -> Modifier.background(Theme[colors][surface2], shape)
                    menuOpen -> Modifier.background(Theme[colors][text].copy(alpha = 0.08f), shape)
                    else -> Modifier
                },
            )
            .handCursor()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onActions,
                onLongClickLabel = stringResource(if (selectionMode) Res.string.sessions_select else Res.string.sessions_session_actions),
                interactionSource = null,
                indication = rememberHoverIndication(Theme[colors][text]),
            )
            .then(
                if (selectionStateText != null) Modifier.semantics { stateDescription = selectionStateText }
                else Modifier,
            )
            .padding(
                start = if (mobileDiscTarget) 0.dp else 10.dp,
                end = 10.dp,
                top = if (isDesktop) 5.dp else if (mobileDiscTarget) 2.dp else 8.dp,
                bottom = if (isDesktop) 5.dp else if (mobileDiscTarget) 2.dp else 8.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(if (isDesktop) 10.dp else if (mobileDiscTarget) 2.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val marked = thread || session.pinned
        val mark = if (thread) Glyphs.Hash else Glyphs.Pin
        val markLabel = stringResource(if (thread) Res.string.sessions_thread else Res.string.sessions_section_pinned)
        val pinOnly = marked && tone == RowTone.Idle
        val selectLabel = stringResource(Res.string.sessions_select)
        val selectChatLabel = stringResource(Res.string.sessions_select_chat, session.displayTitle)
        val discModifier = if (hasDiscTap) {
            Modifier
                .then(if (mobileDiscTarget) Modifier.size(MinTouchTarget) else Modifier)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = selectLabel, onClick = onDiscClick)
                .clearAndSetSemantics { contentDescription = selectChatLabel }
        } else {
            Modifier
        }
        Box(discModifier, contentAlignment = Alignment.Center) {
            when {
                selectionMode -> SelectionCheck(checked)
                pinOnly -> Box(Modifier.size(if (isDesktop) DESKTOP_DISC else 28.dp), contentAlignment = Alignment.Center) {
                    UnstyledIcon(mark, contentDescription = if (hasDiscTap) null else markLabel, tint = Theme[colors][textMuted], modifier = Modifier.size(14.dp))
                }
                else -> StatusDisc(tone, toneColor)
            }
        }
        Column(Modifier.weight(1f).chatDoneFaint(done), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TitleAndProject(projectLabel, Modifier.weight(1f, fill = false)) {
                    Text(
                        chatListTitle5(session),
                        style = Theme[typography][body].copy(
                            fontSize = if (isDesktop) 14.sp else 14.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = if (selected || (selectionMode && checked) || tone != RowTone.Idle && tone != RowTone.Draft) FontWeight.Medium else FontWeight.Normal,
                        ),
                        color = Theme[colors][text],
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (marked && (!pinOnly || selectionMode)) {
                    UnstyledIcon(mark, contentDescription = markLabel, tint = Theme[colors][textMuted], modifier = Modifier.size(12.dp))
                }
                if (origin != null) ChatOriginBadge(origin)
                ChatDoneCheck(done)
                dev.hermeskotlin.ui.chats3.Chats3TagChips(session.title)
            }
            // Said in words as well as by the disc.
            line?.let {
                Text(it, style = Theme[typography][caption].copy(fontSize = 12.sp), color = toneColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (showSnippet) {
                val detail = session.snippet?.replace('\n', ' ')?.takeIf { it.isNotBlank() } ?: shortAge(session.activityAt)
                if (detail.isNotEmpty()) {
                    Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (!showSnippet) {
            Text(
                shortAge(session.activityAt),
                style = Theme[typography][code].copy(fontSize = 11.5.sp),
                color = Theme[colors][textMuted],
                maxLines = 1,
                // Level with the title when a status line follows it.
                modifier = if (line != null) Modifier.align(Alignment.Top).padding(top = 2.dp) else Modifier,
            )
        }
    }
}

/**
 * The project a row's chat is in, after its title: small and muted like the row's time, and held to a narrow
 * width so a long project name is cut short before the title is.
 */
@Composable
private fun ProjectTag(label: String) {
    val spoken = stringResource(Res.string.sessions_in_project, label)
    Text(
        "· $label",
        style = Theme[typography][caption].copy(fontSize = 12.sp),
        color = Theme[colors][textMuted],
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        // Read as words in place of the "·" text, not as well as it.
        modifier = Modifier.widthIn(max = PROJECT_TAG_MAX_WIDTH).clearAndSetSemantics { contentDescription = spoken },
    )
}

/**
 * A row's [title] with its project after it. The title has first claim on the room: the project name is cut
 * down to [PROJECT_TAG_MIN_WIDTH] before the title is cut short at all.
 */
@Composable
private fun TitleAndProject(label: String?, modifier: Modifier = Modifier, title: @Composable () -> Unit) {
    if (label == null) {
        Box(modifier) { title() }
        return
    }
    Layout(contents = listOf(title, { ProjectTag(label) }), modifier = modifier) { (titles, tags), constraints ->
        val gap = 6.dp.roundToPx()
        val tag = tags.first()
        val wanted = minOf(tag.maxIntrinsicWidth(Constraints.Infinity), PROJECT_TAG_MAX_WIDTH.roundToPx())
        val kept = minOf(wanted, PROJECT_TAG_MIN_WIDTH.roundToPx())
        val t = titles.first().measure(Constraints(maxWidth = (constraints.maxWidth - gap - kept).coerceAtLeast(0)))
        val p = tag.measure(Constraints(maxWidth = minOf(wanted, (constraints.maxWidth - t.width - gap).coerceAtLeast(0))))
        val height = maxOf(t.height, p.height)
        val width = (t.width + gap + p.width).coerceAtLeast(constraints.minWidth)
        layout(width, height) {
            t.placeRelative(0, (height - t.height) / 2)
            p.placeRelative(t.width + gap, (height - p.height) / 2)
        }
    }
}

/** The most room a row's project name takes beside the title. */
private val PROJECT_TAG_MAX_WIDTH = 112.dp

/** As little of a row's project name as is kept when the title needs the room ("· herm…"). */
private val PROJECT_TAG_MIN_WIDTH = 48.dp

/** Circular tick shown in place of [StatusDisc] while picking multiple chats. */
@Composable
private fun SelectionCheck(checked: Boolean) {
    val size = if (isDesktop) DESKTOP_DISC else 28.dp
    Box(Modifier.size(size).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        val circleSize = if (isDesktop) 18.dp else 22.dp
        if (checked) {
            Box(
                Modifier.size(circleSize).background(Theme[colors][accent], CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                UnstyledIcon(Glyphs.Check, contentDescription = null, tint = Theme[colors][onAccent], modifier = Modifier.size(if (isDesktop) 12.dp else 14.dp))
            }
        } else {
            Box(
                Modifier
                    .size(circleSize)
                    .background(Theme[colors][surface2], CircleShape)
                    .border(1.5.dp, Theme[colors][strokeStrong], CircleShape),
            )
        }
    }
}

/** A 28dp disc tinted for [tone], its icon spinning while a turn runs. The row says the same in words. */
@Composable
private fun StatusDisc(tone: RowTone, color: Color) {
    val fill = when (tone) {
        RowTone.Approval, RowTone.Question -> Theme[colors][warningSoft]
        RowTone.Running, RowTone.Background, RowTone.Reply -> Theme[colors][accentSoft]
        RowTone.Draft, RowTone.Idle -> Theme[colors][surface2]
    }
    Box(Modifier.size(if (isDesktop) DESKTOP_DISC else 28.dp).background(fill, CircleShape).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        when (tone) {
            RowTone.Running -> Spinner(Modifier.size(if (isDesktop) 11.dp else 13.dp), color = color)
            else -> UnstyledIcon(
                when (tone) {
                    RowTone.Approval -> Glyphs.ShieldAlert
                    RowTone.Question -> Glyphs.MessageCircleQuestion
                    RowTone.Background -> Glyphs.SquareTerminal
                    RowTone.Reply -> Glyphs.MessageCircle
                    RowTone.Draft -> Glyphs.PencilLine
                    else -> Glyphs.MessageSquare
                },
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(if (isDesktop) 12.dp else 14.dp),
            )
        }
    }
}

/** A chat row's status disc on the desktop, where rows are packed to a mouse's scale. */
private val DESKTOP_DISC = 22.dp

@Composable
internal fun ListSpinner() {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { Spinner(Modifier.size(20.dp)) }
}

/**
 * The gateway's projects as chips, as Desktop's sidebar groups chats: "All", then each project with its chat
 * count, Home last. A new chat started under a project runs in its folder.
 */
@Composable
internal fun ProjectChips(
    projects: List<Project>,
    selected: Project?,
    onSelect: (Project?) -> Unit,
    /** Null when the gateway can't make projects. */
    onNew: (() -> Unit)? = null,
    onOptions: (Project, Rect?) -> Unit = { _, _ -> },
) {
    Row(Modifier.fillMaxWidth().padding(end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val scroll = rememberScrollState()
        // Where the picked chip sits in the row, so the row can scroll it into sight: its options button
        // stays beside the row, and must never read as belonging to whichever chip happens to show.
        // Keyed on the pick, so "All projects" doesn't scroll back to the chip picked before it.
        var picked by remember(selected?.id) { mutableStateOf<ClosedFloatingPointRange<Float>?>(null) }
        val margin = with(LocalDensity.current) { 8.dp.toPx() }
        LaunchedEffect(selected?.id, picked, scroll.viewportSize) {
            val span = picked ?: return@LaunchedEffect
            val viewport = scroll.viewportSize.takeIf { it > 0 } ?: return@LaunchedEffect
            when {
                span.endInclusive + margin > scroll.value + viewport -> scroll.animateScrollTo((span.endInclusive + margin - viewport).toInt())
                span.start - margin < scroll.value -> scroll.animateScrollTo((span.start - margin).toInt().coerceAtLeast(0))
            }
        }
        Row(
            Modifier.weight(1f).fadeWhereMore(scroll, sideways = true).horizontalScroll(scroll).padding(start = 6.dp, end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (projects.isNotEmpty()) Chip(text = stringResource(Res.string.sessions_all_projects), selected = selected == null, onClick = { onSelect(null) })
            projects.forEach { project ->
                val isPicked = project.id == selected?.id
                Chip(
                    text = project.label,
                    count = project.sessionCount,
                    selected = isPicked,
                    onClick = { onSelect(project) },
                    // On the desktop its options come straight from the chip too, with a right-click.
                    onLongClick = { onOptions(project, null) }.takeIf { isDesktop && project.hasOptions(onNew != null) },
                    onLongClickLabel = stringResource(Res.string.sessions_project_options, project.label),
                    modifier = if (isPicked) {
                        Modifier.onPlaced { picked = it.positionInParent().x.let { x -> x..(x + it.size.width) } }
                    } else {
                        Modifier
                    },
                )
            }
            if (projects.isEmpty() && onNew != null) Chip(text = stringResource(Res.string.sessions_new_project), selected = false, onClick = onNew)
        }
        // Outside the scrolling chips, so they stay in reach.
        ProjectActions(selected, onNew, onOptions, showNew = projects.isNotEmpty())
    }
}

/**
 * The picked project's options (Rename and Delete for one the user made, "Save as project" for a folder the
 * gateway only grouped chats by) and New project, at the end of the projects' row.
 */
@Composable
internal fun ProjectActions(selected: Project?, onNew: (() -> Unit)?, onOptions: (Project, Rect?) -> Unit, showNew: Boolean = true) {
    if (selected != null && selected.hasOptions(onNew != null)) {
        // A plain holder: only the click reads it.
        val bounds = remember { arrayOfNulls<Rect>(1) }
        IconButton(
            Glyphs.Ellipsis,
            contentDescription = stringResource(Res.string.sessions_project_options, selected.label),
            onClick = { onOptions(selected, bounds[0]) },
            modifier = Modifier.onGloballyPositioned { bounds[0] = it.boundsInWindow() },
        )
    }
    if (onNew != null && showNew) IconButton(Glyphs.FolderPlus, contentDescription = stringResource(Res.string.sessions_new_project), onClick = onNew)
}

/** Whether a project has options to show: one the user made, or one with a folder (its Files; saved as a project when [canMake]). */
@Suppress("UNUSED_PARAMETER")
private fun Project.hasOptions(canMake: Boolean): Boolean = !isNoProject && (isUserMade || path != null)

/**
 * Tallest the projects menu gets before it scrolls, so many projects are a menu, not a wall: the 4dp top padding
 * and 8½ rows of 48dp, so the last row shows cut in half and the menu reads as one that goes on.
 */
internal val PROJECT_MENU_MAX_HEIGHT = 412.dp

/** The button naming the picked project, taking the room the actions beside it leave, and its menu of projects. */
@Composable
internal fun RowScope.ProjectMenuButton(projects: List<Project>, selected: Project?, onSelect: (Project?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val shape = CircleShape
    val chooseLabel = stringResource(Res.string.sessions_choose_project)
    val menuState = stringResource(if (open) Res.string.sessions_expanded else Res.string.sessions_collapsed)
    val shown = selected?.label ?: stringResource(Res.string.sessions_all_projects)
    // Takes all the room the buttons beside it leave, with the pill hugging the start: a long name gets that
    // room before it is cut short, and the buttons stay at the end.
    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        DropdownMenu(
            expanded = open,
            onExpandedChange = { open = it },
            alignment = AnchorAlignment.Start,
            maxHeight = PROJECT_MENU_MAX_HEIGHT,
            items = { ProjectChoices(projects, selected, onSelect) },
        ) {
            val interaction = remember { MutableInteractionSource() }
            val content = Theme[colors][textSecondary]
            // A 32dp pill drawn inside a full-height touch target, as a Chip is.
            Box(
                Modifier
                    .heightIn(min = MinTouchTarget)
                    .handCursor()
                    .clickable(interaction, indication = null, role = Role.DropdownList, onClickLabel = chooseLabel) { open = !open }
                    // The name and count are read from the pill's text; the state says whether the menu shows.
                    .semantics { stateDescription = menuState },
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier
                        .heightIn(min = 32.dp)
                        .clip(shape)
                        .background(Theme[colors][surface2], shape)
                        .indication(interaction, rememberHoverIndication(content))
                        .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The same icon the picked project has in the menu.
                    UnstyledIcon(projectIcon(selected), contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
                    Text(
                        shown,
                        style = Theme[typography][label].copy(fontWeight = FontWeight.Medium),
                        color = content,
                        singleLine = true,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    selected?.let {
                        Text(
                            it.sessionCount.toString(),
                            style = Theme[typography][caption],
                            color = Theme[colors][textTertiary],
                            singleLine = true,
                        )
                    }
                    UnstyledIcon(
                        if (open) Glyphs.ChevronUp else Glyphs.ChevronDown,
                        contentDescription = null,
                        tint = Theme[colors][textTertiary],
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/** The projects menu's rows: all projects, then each one with how many chats it has, the [selected] one ticked. */
@Composable
internal fun DropdownMenuPanelScope.ProjectChoices(projects: List<Project>, selected: Project?, onSelect: (Project?) -> Unit) {
    MenuChoice(stringResource(Res.string.sessions_all_projects), projectIcon(null), selected = selected == null, onClick = { onSelect(null) })
    projects.forEach { project ->
        MenuChoice(
            project.label + dev.hermeskotlin.ui.projects5.projects5ShareSuffix(project),
            projectIcon(project),
            selected = project.id == selected?.id,
            onClick = { onSelect(project) },
            count = project.sessionCount,
        )
    }
}

/** A project's icon in the projects menu and on its button: Home a house, all projects a stack, the rest a folder. */
internal fun projectIcon(project: Project?): ImageVector = when {
    project == null -> Glyphs.Folders
    project.isNoProject -> Glyphs.House
    else -> Glyphs.Folder
}

@Composable
internal fun ListNotice(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CopyableOnDesktop { Text(text, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
        if (action != null) Button(action, onClick = onAction, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
    }
}

/**
 * Whether [session] may offer "Move to project": an unarchived local chat (messaging chats never group under projects)
 * with at least one other folder-backed project to move into.
 */
internal fun canMoveSessionToProject(session: SessionSummary, projects: List<Project>): Boolean =
    !session.archived && !isExternalSource(session.source) && projects.moveTargetsFor(session).isNotEmpty()

/** The phone sheet's "Move to project" action for [session], or null when [canMoveSessionToProject] is false. */
internal fun moveToProjectActionFor(
    session: SessionSummary?,
    projects: List<Project>,
    onMove: (SessionSummary) -> Unit,
): ((SessionSummary) -> Unit)? = onMove.takeIf { session != null && canMoveSessionToProject(session, projects) }

@Composable
internal fun RenameDialog(session: SessionSummary?, onDismiss: () -> Unit, onRename: (SessionSummary, String) -> Unit) {
    var shown by remember { mutableStateOf(session) }
    if (session != null) shown = session
    val s = shown ?: return
    val title = rememberTextFieldState(s.title.orEmpty())
    // On every open, so a cancelled edit doesn't come back. A desktop selects the name, as its rename boxes do,
    // so typing replaces it.
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(session != null, s.id) { if (session != null) title.resetTo(s.title.orEmpty(), inputMode) }
    val submit = {
        onDismiss()
        onRename(s, title.text.toString())
    }
    Dialog(
        visible = session != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.sessions_rename_chat),
        message = stringResource(Res.string.sessions_rename_chat_detail),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.sessions_save), onClick = submit, size = ButtonSize.Small)
        },
    ) {
        TextField(
            state = title,
            placeholder = s.displayTitle,
            autofocus = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { submit() },
        )
    }
}

/**
 * Puts [name] back in a rename box. A desktop selects it, as its rename boxes do, so typing replaces it: as from
 * the keyboard, since a selection made in touch mode (a click puts a desktop in it) shows a phone's drag handles.
 * A phone puts the cursor after it, wherever an earlier edit left it.
 */
internal fun TextFieldState.resetTo(name: String, inputMode: InputModeManager) {
    if (isDesktop) inputMode.requestInputMode(InputMode.Keyboard)
    edit {
        replace(0, length, name)
        if (isDesktop) selectAll() else placeCursorAtEnd()
    }
}

@Composable
internal fun DeleteDialog(session: SessionSummary?, onDismiss: () -> Unit, onDelete: (SessionSummary) -> Unit) {
    var shown by remember { mutableStateOf(session) }
    if (session != null) shown = session
    val s = shown ?: return
    Dialog(
        visible = session != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.sessions_delete_chat_title),
        message = stringResource(Res.string.sessions_delete_chat_detail, s.displayTitle),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(
                stringResource(Res.string.sessions_delete),
                onClick = { onDismiss(); onDelete(s) },
                variant = ButtonVariant.Danger,
                size = ButtonSize.Small,
            )
        },
    )
}

@Composable
internal fun DeleteManyDialog(sessions: List<SessionSummary>, onDismiss: () -> Unit, onDelete: (List<SessionSummary>) -> Unit) {
    var shown by remember { mutableStateOf(sessions) }
    if (sessions.isNotEmpty()) shown = sessions
    val count = shown.size
    if (count == 0) return
    Dialog(
        visible = sessions.isNotEmpty(),
        onDismissRequest = onDismiss,
        title = pluralStringResource(Res.plurals.sessions_delete_chats_title, count, count),
        message = pluralStringResource(Res.plurals.sessions_delete_chats_detail, count, count),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(
                stringResource(Res.string.sessions_delete),
                onClick = {
                    if (sessions.isEmpty()) return@Button
                    val targets = sessions
                    onDismiss()
                    onDelete(targets)
                },
                variant = ButtonVariant.Danger,
                size = ButtonSize.Small,
            )
        },
    )
}

@Composable
private fun AccountSheet(
    visible: Boolean,
    gateway: SavedGateway,
    userLabel: String?,
    profileLabel: String?,
    connection: ConnectionState,
    refreshing: Boolean,
    onDismiss: () -> Unit,
    onOpenProfiles: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
    onOpenGateways: () -> Unit,
    onOpenSettings: () -> Unit,
    /** The desktop's account row: the menu opens over it. */
    anchor: Rect? = null,
) {
    ActionSheet(visible = visible, onDismiss = onDismiss, anchor = anchor) {
        SheetHeader(userLabel ?: stringResource(Res.string.sessions_signed_in), gateway.url)
        // In line with the rows: a desktop's menu is narrower than a phone's sheet.
        Box(Modifier.padding(horizontal = if (isDesktop) 12.dp else 20.dp, vertical = if (isDesktop) 6.dp else 8.dp)) {
            ConnectionLine(connection, gateway.gatewayUrl, detailed = true)
        }
        if (profileLabel != null) {
            SheetAction(stringResource(Res.string.sessions_profile_named, profileLabel), Glyphs.Bot, onClick = { onDismiss(); onOpenProfiles() })
        }
        SheetAction(stringResource(Res.string.common_settings), Glyphs.Settings, onClick = { onDismiss(); onOpenSettings() })
        SheetAction(
            stringResource(if (refreshing) Res.string.sessions_refreshing_chats else Res.string.sessions_refresh_chats),
            Glyphs.RefreshCw,
            onClick = { onDismiss(); onRefresh() },
        )
        if (connection is ConnectionState.Reconnecting || connection is ConnectionState.Failed) {
            SheetAction(stringResource(Res.string.sessions_retry_connection), Glyphs.RefreshCw, onClick = onRetry)
        }
        SheetAction(stringResource(Res.string.sessions_sign_out), Glyphs.LogOut, onClick = { onDismiss(); onSignOut() })
        SheetAction(stringResource(Res.string.sessions_switch_gateway), Glyphs.ArrowLeftRight, onClick = { onDismiss(); onOpenGateways() })
    }
}

/**
 * The gateway's profiles, default first, the active one checked. Each is its
 * own agent, so switching changes the chats listed and starts from where that profile left off.
 */
@Composable
internal fun ProfileSheet(
    visible: Boolean,
    profiles: List<Profile>,
    selected: String?,
    onDismiss: () -> Unit,
    onSelect: (Profile) -> Unit,
) {
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        SheetHeader(stringResource(Res.string.sessions_profiles), stringResource(Res.string.sessions_profiles_detail))
        // A long list scrolls under the header; a short one keeps the sheet sized to its content. It opens with the
        // active profile in sight, wherever it is in the list: two frames on, as the desktop's panel is only laid out
        // after the frame it opens on.
        val activeRow = remember { BringIntoViewRequester() }
        LaunchedEffect(visible) {
            if (!visible) return@LaunchedEffect
            withFrameNanos {}
            withFrameNanos {}
            runCatching { activeRow.bringIntoView() }
        }
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            profiles.forEach { profile ->
                val checked = profile.name == selected
                ProfileRow(
                    profile,
                    checked = checked,
                    onClick = { onSelect(profile) },
                    modifier = if (checked) Modifier.bringIntoViewRequester(activeRow) else Modifier,
                )
            }
        }
        if (profiles.size < 2) {
            Text(
                stringResource(Res.string.sessions_profiles_add_hint),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun ProfileRow(profile: Profile, checked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val detail = profile.description?.trim()?.takeIf { it.isNotEmpty() } ?: profile.model?.let(::displayModelName)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .handCursor()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(profile.name, size = 34.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(profile.label, style = Theme[typography][body].copy(fontWeight = FontWeight.Medium), color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(stringResource(Res.string.sessions_profile_default).takeIf { profile.isDefault }, detail).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (checked) UnstyledIcon(Glyphs.Check, contentDescription = stringResource(Res.string.sessions_profile_active), tint = Theme[colors][accentText], modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun CenteredSpinner() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
}

@Composable
internal fun MessageBanner(message: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.padding(horizontal = 16.dp).fillMaxWidth(), elevated = true) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, style = Theme[typography][bodySmall], color = Theme[colors][text], modifier = Modifier.weight(1f))
            IconButton(Glyphs.X, contentDescription = stringResource(Res.string.sessions_dismiss), onClick = onDismiss, tint = Theme[colors][accentText])
        }
    }
}

/** How far a branched chat sits in from the chat it was branched from. */
private val BRANCH_INDENT = 16.dp

/** The page a wide sidebar's rows mark as showing, from the open page's [pageKey]; the chats or the bots without one. */
internal fun lunaShownDestination(pageKey: String?, bots: Boolean): LunaDestination? = when {
    pageKey == "inbox" -> LunaDestination.Inbox
    pageKey == "today" -> LunaDestination.Today
    pageKey == "scheduled" -> LunaDestination.Scheduled
    pageKey == "capabilities" -> LunaDestination.SkillsTools
    pageKey == "plugins" -> LunaDestination.Plugins
    pageKey == "config" -> LunaDestination.Config
    pageKey == "insights" || pageKey == "subscription-usage" -> LunaDestination.InsightsUsage
    pageKey == "magpie" -> LunaDestination.Magpie
    pageKey != null -> null
    bots -> LunaDestination.BotsRooms
    else -> LunaDestination.Chats
}
/** A day group's label in Luna's lists: Today, Yesterday, This week, Earlier. */
private val SessionDateBucket.lunaLabel: StringResource
    get() = when (this) {
        SessionDateBucket.Today -> Res.string.luna_shell_section_today
        SessionDateBucket.Yesterday -> Res.string.luna_shell_section_yesterday
        SessionDateBucket.Previous7Days -> Res.string.luna_shell_section_week
        SessionDateBucket.Older -> Res.string.luna_shell_section_earlier
    }

/** Where a row of the chat list goes when the list's order changes: there, in one easy move. It never fades on the way. */
private fun LazyItemScope.glide(moves: Boolean): Modifier = if (!moves) Modifier else Modifier.animateItem(
    fadeInSpec = null,
    placementSpec = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold),
    fadeOutSpec = null,
)
