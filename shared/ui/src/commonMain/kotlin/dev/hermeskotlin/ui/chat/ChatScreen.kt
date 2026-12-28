package dev.hermeskotlin.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog as WindowDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.Text
import com.composeunstyled.UnstyledButton
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.MentionQuery
import dev.hermeskotlin.core.bots.botLook
import dev.hermeskotlin.core.bots.handle
import dev.hermeskotlin.core.bots.mentionQuery
import dev.hermeskotlin.core.bots.mentionable
import dev.hermeskotlin.core.chat.Attachment
import dev.hermeskotlin.core.chat.BotReplyThreads
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.ConversationTimeline
import dev.hermeskotlin.core.chat.GatewayNotice
import dev.hermeskotlin.core.chat.GeneratedImage
import dev.hermeskotlin.core.chat.MESSAGE_AGENT_TOOL
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.PathRefKind
import dev.hermeskotlin.core.chat.PathRefQuery
import dev.hermeskotlin.core.chat.PluginResult
import dev.hermeskotlin.core.chat.PluginResultRef
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.core.chat.ReplyReaction
import dev.hermeskotlin.core.chat.SendCheck
import dev.hermeskotlin.core.chat.SendOutcome
import dev.hermeskotlin.core.chat.SubagentStatus
import dev.hermeskotlin.core.chat.SubagentTranscriptRead
import dev.hermeskotlin.core.chat.TodoList
import dev.hermeskotlin.core.chat.TodoStatus
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.TranscriptEvent
import dev.hermeskotlin.core.chat.TranscriptRows
import dev.hermeskotlin.core.chat.TurnOutcome
import dev.hermeskotlin.core.chat.asMedia
import dev.hermeskotlin.core.chat.canEdit
import dev.hermeskotlin.core.chat.canEditQueued
import dev.hermeskotlin.core.chat.canSteerQueued
import dev.hermeskotlin.core.chat.completion
import dev.hermeskotlin.core.chat.discardedAfter
import dev.hermeskotlin.core.chat.extractReplyMedia
import dev.hermeskotlin.core.chat.hasReplyThreadRow
import dev.hermeskotlin.core.chat.hasRunningReplyThread
import dev.hermeskotlin.core.chat.interleaved
import dev.hermeskotlin.core.chat.linkFileUris
import dev.hermeskotlin.core.chat.pathRefQuery
import dev.hermeskotlin.core.chat.regenerateTarget
import dev.hermeskotlin.core.chat.replyBlocks
import dev.hermeskotlin.core.chat.replyTextOrNull
import dev.hermeskotlin.core.chat.replyThreadCount
import dev.hermeskotlin.core.chat.replyThreadMessages
import dev.hermeskotlin.core.chat.replyThreadRoot
import dev.hermeskotlin.core.chat.replyThreadRowId
import dev.hermeskotlin.core.chat.runningReplyThread
import dev.hermeskotlin.core.chat.screenViews
import dev.hermeskotlin.core.chat.subagentRows
import dev.hermeskotlin.core.chat.thoughtSeconds
import dev.hermeskotlin.core.chat.toolInProgress
import dev.hermeskotlin.core.chat.unservableEchoes
import dev.hermeskotlin.core.composer3.Composer3Mode
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.core.media.LinkPreview
import dev.hermeskotlin.core.models.ReasoningEffort
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.network.GatewayFailure
import dev.hermeskotlin.core.pet.PetSprite
import dev.hermeskotlin.core.phone.AgentScreens
import dev.hermeskotlin.core.phone.desktopAgentScreenChat
import dev.hermeskotlin.core.phone.gatewayAgentScreenChat
import dev.hermeskotlin.core.projects.PathEntry
import dev.hermeskotlin.core.projects.ProjectsApi
import dev.hermeskotlin.core.settings.RunningSend
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.slash.SlashCommand
import dev.hermeskotlin.core.slash.SlashKind
import dev.hermeskotlin.core.slash.SlashSuggestion
import dev.hermeskotlin.core.voice.readAloudText
import dev.hermeskotlin.core.voice.speakableText
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.LunaMark
import dev.hermeskotlin.designsystem.LunaMarkGlow
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.HorizonBarVeil
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalFileLinks
import dev.hermeskotlin.designsystem.components.LocalTextHighlights
import dev.hermeskotlin.designsystem.components.LunarLimb
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.MenuHeading
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.commitComposingOnEnter
import dev.hermeskotlin.designsystem.components.findMarked
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.glow
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.highlightColor
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.navPressTint
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.components.withHighlights
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.earthshine
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Brain
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.CircleUser
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.File
import dev.hermeskotlin.designsystem.icons.FileDiff
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Folder
import dev.hermeskotlin.designsystem.icons.GitBranch
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.House
import dev.hermeskotlin.designsystem.icons.Image
import dev.hermeskotlin.designsystem.icons.ListTodo
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.MessageSquareReply
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.Paperclip
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Server
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.Users
import dev.hermeskotlin.designsystem.icons.Volume2
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.pageTitle
import dev.hermeskotlin.designsystem.prompt
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.surfaceElevated
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.DialogStatusBarAppearance
import dev.hermeskotlin.ui.KeepScreenOn
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.LocalFocusHeld
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.ReleaseFocusWhenKeyboardPutAway
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.ShortcutHandler
import dev.hermeskotlin.ui.bots.BotAvatar
import dev.hermeskotlin.ui.bots.DecodedBotAvatar
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.failureWords
import dev.hermeskotlin.ui.components.fullMessageTime
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.savedCopyLabel
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.composer3.Composer3Chat
import dev.hermeskotlin.ui.composer3.composer3ModeIcon
import dev.hermeskotlin.ui.composer3.mode
import dev.hermeskotlin.ui.enterSends
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.gateways.savedLabel
import dev.hermeskotlin.ui.hasSpeechPlayback
import dev.hermeskotlin.ui.hasVoice
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.inbox.Words as SaidWords
import dev.hermeskotlin.ui.inbox.text as wordsText
import dev.hermeskotlin.ui.inbox.words
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.journey.JourneySheet
import dev.hermeskotlin.ui.keysLabel
import dev.hermeskotlin.ui.pet.PetSheet
import dev.hermeskotlin.ui.pet.PetView
import dev.hermeskotlin.ui.pet.rememberPetState
import dev.hermeskotlin.ui.rememberChangingConfigurations
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.OtherChat
import dev.hermeskotlin.ui.sessions.OtherChatEvent
import dev.hermeskotlin.ui.sessions.PROJECT_MENU_MAX_HEIGHT
import dev.hermeskotlin.ui.sessions.RowContextMenu
import dev.hermeskotlin.ui.sessions.RowMenuItem
import dev.hermeskotlin.ui.sessions.SessionsBadge
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.sessions.projectIcon
import dev.hermeskotlin.ui.shell.roomyWindow
import dev.hermeskotlin.ui.stepChat
import dev.hermeskotlin.ui.tableTopLift
import dev.hermeskotlin.ui.voice.DictationClipsStrip
import dev.hermeskotlin.ui.voice.DictationState
import dev.hermeskotlin.ui.voice.ReadAloudState
import dev.hermeskotlin.ui.voice.SpokenVolumeNotice
import dev.hermeskotlin.ui.voice.TidyChip
import dev.hermeskotlin.ui.voice.UnfoldVoiceOnCallTap
import dev.hermeskotlin.ui.voice.VoiceButtonBinding
import dev.hermeskotlin.ui.voice.VoiceChatState
import dev.hermeskotlin.ui.voice.VoiceDraftPanel
import dev.hermeskotlin.ui.voice.VoicePanel
import dev.hermeskotlin.ui.voice.VoicePhase
import dev.hermeskotlin.ui.voice.VoiceScreen
import dev.hermeskotlin.ui.voice.briefError
import dev.hermeskotlin.ui.voice.rememberMicrophonePermission
import dev.hermeskotlin.ui.voice.voiceKeepsScreenOn
import dev.hermeskotlin.ui.windowControlsHeight
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ChatScreen(
    target: ChatTarget,
    onOpenSidebar: () -> Unit,
    onNewChat: () -> Unit,
    /** The open chat's options, given the button's bounds in the window; null until it exists on the gateway. */
    onOpenMenu: ((Rect?) -> Unit)?,
    /** Opens another stored chat by id and title (`/resume`, `/branch`). */
    onOpenChat: (String, String?) -> Unit,
    /** Switches profile (`/profile`); null is the gateway's launch profile. */
    onSwitchProfile: (String?) -> Unit,
    viewModel: ChatViewModel = koinViewModel(),
    /** The desktop's keys reach the chat; off while something covers it. */
    keysEnabled: Boolean = true,
    /** The chat is in front: no page, room or phone drawer over it, so its own Back (Find's) may take Back. */
    inFront: Boolean = true,
    /** Something is drawn over the chat without stopping it (a phone's Home, Settings): it is off screen (ChatCover5.kt). */
    covered: Boolean = false,
    /** What the Sessions button says about the other chats. */
    sessionsBadge: SessionsBadge = SessionsBadge(),
    /** Something that just happened in another chat, for the banner; null shows none. */
    otherChatBanner: OtherChatEvent? = null,
    onOpenOtherChat: (OtherChatEvent) -> Unit = {},
    onDismissOtherChat: (OtherChatEvent) -> Unit = {},
    /** Goes to the next chat needing the user; false when none does. Null offers no Next. */
    onNextChat: (() -> Boolean)? = null,
    /** The projects, profiles and gateways an empty new chat can start in instead, from its greeting. */
    greetingPlaces: GreetingPlaces? = null,
    /** A left swipe may open another chat now (the chat is in front, no menu over it). */
    swipeEnabled: Boolean = false,
    /** The next chat with something new, for a left swipe; null when the app doesn't follow other chats. */
    peekNextChat: (() -> OtherChat?)? = null,
    /** Opens the chat a left swipe went to. */
    onOpenNextChat: (OtherChat) -> Unit = {},
    /** Opens Find in chat: from the chat's options, or a chat-list search's result. */
    findRequest: FindRequest? = null,
    /** [findRequest] has opened the bar, so it can be let go. */
    onFindTaken: (FindRequest) -> Unit = {},
) {
    LaunchedEffect(target) { viewModel.open(target) }
    val transcript = viewModel.transcript.collectAsStateWithLifecycle().value
    val state = transcript.state
    val gatewayScreenOwner by viewModel.gatewayScreenOwner.collectAsStateWithLifecycle()
    // The same chat reopened with a new position (a notification for it) keeps the last one until the new one is read.
    val readPosition = viewModel.readPosition.collectAsStateWithLifecycle().value
        ?.takeIf { it.target.copy(readUpTo = null) == target.copy(readUpTo = null) }
    val ownsTranscript = transcript.owner?.copy(readUpTo = null) == target.copy(readUpTo = null)
    val cardChat = transcript.session?.takeIf { ownsTranscript }
    val ownerVersion by viewModel.chatOwnerVersion.collectAsStateWithLifecycle()
    val timeline = cardChat?.takeIf { it === gatewayScreenOwner && it.ownerVersion == ownerVersion }?.timeline
    val timelineOpen = timeline?.let { key(it) { it.state.collectAsStateWithLifecycle().value != null } } == true
    // Keep this small lifecycle signal observable through stop/start, when transcript collection is paused.
    val screenShown = viewModel.screenShown.collectAsState().value
    val picker = viewModel.picker.collectAsStateWithLifecycle().value
    val connection = viewModel.connectionState.collectAsStateWithLifecycle().value
    val connected = connection is ConnectionState.Connected
    // Why the last attempt failed, said again while the next one is under way rather than flicking to "Reconnecting…".
    var lastFailure by remember(target.gateway.url) { mutableStateOf<GatewayFailure?>(null) }
    when (connection) {
        is ConnectionState.Reconnecting -> lastFailure = connection.failure
        is ConnectionState.Connecting -> Unit
        else -> lastFailure = null
    }
    val attachments = viewModel.attachments.collectAsStateWithLifecycle().value
    val attachmentError = viewModel.attachmentError.collectAsStateWithLifecycle().value?.text()
    var modelsOpen by remember { mutableStateOf(false) }
    var attachOpen by remember { mutableStateOf(false) }
    // The composer's buttons that didn't fit beside its field on a narrow phone; the + sheet lists them.
    val foldedTools = remember { ComposerFoldedTools() }
    var petsOpen by remember { mutableStateOf(false) }
    var journeyOpen by remember { mutableStateOf(false) }
    var usageOpen by remember { mutableStateOf(false) }
    // Not keyed by the chat: the requests collector below holds this one state, and the sheet follows the chat.
    var processesOpen by rememberSaveable { mutableStateOf(false) }
    var checkpointsOpen by remember { mutableStateOf(false) }
    var controlOpen by remember { mutableStateOf(false) }
    var focusComposer by remember { mutableIntStateOf(0) }
    // Cleared (here or on another client) while open, there is nothing left to show.
    val hasControl = state.control != null
    LaunchedEffect(hasControl) { if (!hasControl) controlOpen = false }
    val conversationKey = Triple(target.gateway.gatewayUrl, target.profile, target.storedSessionId)
    // These sheets show private data for one owner. A chat switch must not carry an open editor or context with it.
    LaunchedEffect(conversationKey, target.nonce) {
        journeyOpen = false
        usageOpen = false
    }
    var replyThread by rememberSaveable(conversationKey.toString()) { mutableStateOf<Long?>(null) }
    var threadList by rememberSaveable(conversationKey.toString()) { mutableStateOf(false) }
    val closeThreads = {
        replyThread = null
        threadList = false
    }
    val threadDrafts = rememberSaveable(
        conversationKey,
        saver = listSaver(
            save = { drafts -> drafts.entries.flatMap { listOf(it.key, it.value.text.toString()) } },
            restore = { saved ->
                mutableStateMapOf<Long, TextFieldState>().apply {
                    saved.chunked(2).forEach { (id, text) -> put(id as Long, TextFieldState(text as String)) }
                }
            },
        ),
    ) { mutableStateMapOf<Long, TextFieldState>() }
    LaunchedEffect(target, ownsTranscript, connected, screenShown) {
        if (ownsTranscript && connected && screenShown && target.bot != null) {
            viewModel.refreshReplyThreads(target, retry = true)
            while (true) {
                delay(10_000)
                viewModel.refreshReplyThreads(target)
            }
        }
    }
    var viewing by remember(conversationKey, target.nonce) { mutableStateOf<ViewerImage?>(null) }
    // A tapped .html file running in the viewer (HtmlAttachment.kt): only its path survives a rotation, and another
    // chat never inherits a running page.
    var htmlPath by key(conversationKey, target.nonce) { rememberSaveable { mutableStateOf<String?>(null) } }
    var previewing by remember(conversationKey, target.nonce) { mutableStateOf<GatewayFile?>(null) }
    // On a wide desktop window a file opens in a rail beside the chat, as Hermes Desktop's right panel, which
    // Ctrl+J puts away and brings back; a picture still opens in the picture viewer.
    var railShown by remember { mutableStateOf(true) }
    LaunchedEffect(previewing) { if (previewing != null) railShown = true }
    // The chat's own width, not the window's: with the sidebar folded away there's room for the rail sooner.
    var paneWidth by remember { mutableStateOf(0.dp) }
    val wide = paneWidth >= RAIL_MIN_PANE
    val docked = previewing?.let { isDesktop && wide && it.kind != GatewayFileKind.Image && replyThread == null } == true
    val railFile = previewing.takeIf { docked && railShown }
    // Over a sheet or a viewer, typing and shortcuts are the dialog's, not the chat's behind it.
    val processesShown = processesOpen && ownsTranscript
    val comparisons = viewModel.liveComparisons
    val compareModels: ((String) -> Unit)? = remember(cardChat, gatewayScreenOwner, ownerVersion, connection, state.savedCopyAt) {
        cardChat?.takeIf { it === gatewayScreenOwner && it.ownerVersion == ownerVersion && state.savedCopyAt == null &&
            connection is ConnectionState.Connected && it.gateway == connection.gateway }?.let { chat ->
            { words: String -> comparisons.open(chat, words) }
        }
    }
    val comparison = comparisons.panel?.takeIf { compareModels != null && it.chat === cardChat && it.link === connection && it.active() }
    val dialogOpen = comparison != null || timelineOpen || modelsOpen || attachOpen || petsOpen || journeyOpen || usageOpen || processesShown ||
        checkpointsOpen || controlOpen || viewing != null || htmlPath != null || (previewing != null && !docked)
    val canThread = ownsTranscript && target.bot != null && state.replyThreads != null
    val threadRoot = replyThread.takeIf { canThread }
    LaunchedEffect(target, threadRoot, connected) {
        if (threadRoot != null && connected && state.olderMessages) viewModel.loadThreadRoot(target, threadRoot)
    }
    val latest = state.messages.lastOrNull { it is ChatMessage.User || it is ChatMessage.Assistant }
    val latestThread = latest?.replyThreadRoot(state.replyThreads)
    val editing = viewModel.editing.collectAsStateWithLifecycle().value
    val readAloud = viewModel.voice.reading.collectAsStateWithLifecycle().value
    val voiceChat = viewModel.voice.chat.collectAsStateWithLifecycle().value
    val dictation = viewModel.voice.dictation.collectAsStateWithLifecycle().value
    var notice by remember { mutableStateOf<String?>(null) }
    val threadPane: (@Composable () -> Unit)? = if (threadList && canThread && threadRoot == null) {
        { BotThreadList(state, onOpen = { replyThread = it }, onClose = closeThreads, onOlder = viewModel::loadOlder) }
    } else threadRoot?.let { root ->
        val unread = state.replyThreads?.unreadAnswer(root)?.takeIf { answer ->
            state.messages.any { it is ChatMessage.Assistant && it.hasReplyThreadRow(answer, state.replyThreads) }
        }
        val readChat = root == latestThread && readPosition != null && !state.running
        val draft = threadDrafts.getOrPut(root) { TextFieldState() }
        val content: @Composable () -> Unit = {
            CompositionLocalProvider(
                LocalMediaLoader provides viewModel::loadMedia,
                LocalWidgetFiles provides transcript.widgetFiles,
                LocalLinkPreviewLoader provides viewModel::loadLinkPreview,
                LocalOpenImage provides { viewing = it },
                LocalNotice provides { notice = it },
            ) {
                BotReplyThreadPane(
                    state, root, draft, connected, viewModel, onClose = closeThreads,
                    onBack = if (threadList) ({ replyThread = null }) else null,
                    onSend = { text, steerKey, result -> viewModel.sendReplyInThread(target, root, text, steerKey, result) },
                    onRetrySync = { viewModel.refreshReplyThreads(target, retry = true) },
                    editing = editing, readAloud = readAloud,
                    canReadAloud = hasSpeechPlayback && voiceChat.phase == VoicePhase.Off && !dictation.active,
                    onReadLatest = if ((readChat || unread != null) && !timelineOpen && screenShown && connected && state.historyRead) {
                        {
                            if (readChat) viewModel.readLatest(target, state)
                            if (unread != null) viewModel.markThreadRead(target, root, unread)
                        }
                    } else null,
                    loadSubagentTranscript = { id, cursor ->
                        if (ownsTranscript) viewModel.loadSubagentTranscript(target, id, cursor) else null
                    },
                    openFile = { file -> previewing = file },
                    fileDetail = { file, close ->
                        FileViewer(file, close, load = { viewModel.previewFile(it, target) },
                            download = { viewModel.downloadFile(it, target) }, docked = true)
                    },
                )
            }
        }
        content
    }
    // Esc in the rail is the viewer's own: back a file, then closed.
    ShortcutHandler(enabled = keysEnabled && docked) { shortcut ->
        (shortcut == Shortcut.ToggleRail).also { if (it) railShown = !railShown }
    }
    val unconfirmedThread = stringResource(Res.string.chat_reply_thread_link_unconfirmed)
    LaunchedEffect(ownsTranscript, state.unconfirmedThreadNoticeKey, threadPane != null) {
        if (ownsTranscript && state.unconfirmedThreadNoticeKey != null && threadPane == null) notice = unconfirmedThread
    }
    // The notices below are set from callbacks, outside composition, so their words are read here first.
    val voiceNeedsMic = stringResource(Res.string.chat_notice_voice_mic)
    val dictationNeedsMic = stringResource(Res.string.chat_notice_dictation_mic)
    val noDesktopVoice = stringResource(Res.string.chat_notice_no_desktop_voice)
    val noDesktopDictation = stringResource(Res.string.chat_notice_no_desktop_dictation)
    val voiceNeedsDecoder = stringResource(Res.string.chat_notice_voice_needs_ffmpeg)
    val nothingWaiting = stringResource(Res.string.chat_notice_nothing_waiting)
    val noticeScope = rememberCoroutineScope()
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2_500)
            notice = null
        }
    }
    // Cancel unfinished file reads before their results can land in another chat's composer.
    val attachmentPicker = key(conversationKey, target.nonce) {
        // A video also brings three of its frames as pictures (files/FilesVideoFrames.kt).
        rememberAttachmentPicker(onPicked = dev.hermeskotlin.ui.files.rememberFilesVideoFrames(viewModel::addAttachments), onError = viewModel::showAttachmentError)
    }
    dev.hermeskotlin.ui.entry3.Entry3WidgetAttachEffect(attachmentPicker, target.storedSessionId == null, target.nonce)
    // Voice mode's camera: the photo goes with the next thing said, not just to the composer.
    val voicePhotoPicker = key(conversationKey, target.nonce) {
        rememberAttachmentPicker(onPicked = viewModel::addVoicePhotos, onError = viewModel::showAttachmentError)
    }
    val microphone = rememberMicrophonePermission()
    val handoff by viewModel.callHandoff.collectAsStateWithLifecycle()
    handoff?.let { transfer ->
        if (cardChat != null && transfer.session === cardChat && cardChat === gatewayScreenOwner && cardChat.ownerVersion == ownerVersion &&
            transfer.sessionId == state.storedSessionId && screenShown && !covered
        ) key(transfer) { dev.hermeskotlin.ui.voice.LiveHandoffPanel(transfer, voiceChat, microphone, connected) }
    }
    val startVoiceChat = { ringback: Boolean ->
        microphone.withMicrophone(onDenied = { notice = voiceNeedsMic }) {
            viewModel.startVoiceChat(ringback)
        }
    }
    // The earphones' and the car's buttons start this chat's voice, talk, send or end it (VoiceButton).
    VoiceButtonBinding(viewModel.voice) { if (hasSpeechPlayback) startVoiceChat(false) }
    // A missed agent call's Call back opened this chat: a voice call in it (approvals3).
    dev.hermeskotlin.ui.approvals3.Approvals3CallBacks.Effect(target.storedSessionId) { if (hasSpeechPlayback) startVoiceChat(false) }
    val toggleDictation = {
        microphone.withMicrophone(onDenied = { notice = dictationNeedsMic }) {
            viewModel.toggleDictation()
        }
    }
    // Turning the phone rebuilds the screen without leaving it: the voice the chat owns plays on through it.
    val changingConfigurations = rememberChangingConfigurations()
    // Dictation stops when the app leaves the screen; a voice chat goes on like a call (VoiceController.onBackground).
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (!changingConfigurations()) viewModel.voice.onBackground()
        viewModel.onScreen(false)
        // Preserve the actual reading position and remember a turn still running while away.
        viewModel.markLooked()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.voice.onForeground()
        viewModel.onScreen(true)
        // The way back in sight is the only moment a chat that missed live events asks again: a socket that
        // never reported a drop leaves the connection Connected, so no attach catches up on its own.
        viewModel.resync()
    }
    // Drawn over without a stop (a phone's Home, Settings) is off screen too (ChatCover5.kt).
    SideEffect { viewModel.onCovered(covered) }
    // A room replacing the chat takes it off screen without a stop; a reply read aloud stops with it, but not
    // with a turn of the phone.
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.onScreen(false)
            if (!changingConfigurations()) viewModel.stopReading()
        }
    }
    // The chat's audio and video: one clip at a time, app-wide. It pauses when Luna goes out of sight and lets go
    // when the chat is left or another one opens; a turn of the phone or a fold keeps it playing.
    val mediaPlayer = rememberChatMediaPlayer()
    val playing = remember(target) { target.copy(readUpTo = null, draft = null) }
    LaunchedEffect(mediaPlayer, viewModel, playing) { mediaPlayer.bindChat(viewModel to playing) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (!changingConfigurations()) mediaPlayer.pause() }
    DisposableEffect(mediaPlayer) { onDispose { if (!changingConfigurations()) mediaPlayer.stop() } }
    // Luna's own voice has the speaker: a voice chat, dictation or a reply read aloud pauses the clip.
    val voiceBusy = viewModel.voice.chat.collectAsStateWithLifecycle().value.phase != VoicePhase.Off ||
        viewModel.voice.dictation.collectAsStateWithLifecycle().value.active ||
        viewModel.voice.reading.collectAsStateWithLifecycle().value.key != null
    LaunchedEffect(voiceBusy) { if (voiceBusy) mediaPlayer.pause() }
    val hideKeyboard = rememberHideKeyboard()
    val overChat by rememberUpdatedState(dialogOpen)
    LaunchedEffect(viewModel) {
        viewModel.requests.collect { request ->
            when (request) {
                ChatRequest.NewChat -> onNewChat()
                ChatRequest.PickModel -> modelsOpen = true
                ChatRequest.BrowseSessions -> onOpenSidebar()
                is ChatRequest.OpenChat -> onOpenChat(request.storedSessionId, request.title)
                is ChatRequest.SwitchProfile -> onSwitchProfile(request.profile)
                ChatRequest.OpenPets -> petsOpen = true
                ChatRequest.OpenJourney -> journeyOpen = true
                ChatRequest.OpenUsage -> usageOpen = true
                ChatRequest.OpenProcesses -> processesOpen = true
                ChatRequest.OpenCheckpoints -> checkpointsOpen = true
                // The goal may have been cleared since the menu offered it; an empty sheet would stay up.
                ChatRequest.OpenControl -> controlOpen = viewModel.state.value.control != null
                // `/voice` and the like where the desktop has no native audio (macOS): say so, as a silent no-op reads as broken.
                // A voice chat answers aloud, so it also needs spoken replies; a call and dictation don't.
                ChatRequest.StartVoice -> when {
                    hasSpeechPlayback -> startVoiceChat(false)
                    hasVoice -> notice = voiceNeedsDecoder
                    else -> notice = noDesktopVoice
                }
                ChatRequest.StartCall -> if (hasVoice) startVoiceChat(true) else notice = noDesktopVoice
                ChatRequest.StartDictation -> if (hasVoice) toggleDictation() else notice = noDesktopDictation
                ChatRequest.FocusComposer -> focusComposer++
                ChatRequest.HideKeyboard -> if (!overChat) hideKeyboard()
            }
        }
    }

    // The `@word` at the cursor, read in a derived state so typing only redraws the chat when the list changes.
    val faces = LocalBotFaces.current
    val mention by remember(viewModel) {
        derivedStateOf { viewModel.composer.let { mentionQuery(it.text.toString(), it.selection.end) } }
    }
    val mentions = remember(mention, faces, target.bot) {
        mention?.let { faces.bots.mentionable(it.query, self = target.bot?.name) }.orEmpty()
    }
    // Only an explicit `@file:` or `@folder:` asks the gateway for a folder. On a phone, a bare `@` stays for bots.
    val pathRef by remember(viewModel) {
        derivedStateOf { viewModel.composer.let { pathRefQuery(it.text.toString(), it.selection.end) } }
    }
    val projectsApi = koinInject<ProjectsApi>()
    val detailWidthStore = if (isDesktop) koinInject<SettingsStore>() else null
    var pathEntries by remember { mutableStateOf(emptyList<PathEntry>()) }
    // A closing quote on another line must not turn intervening prompt text into a folder lookup.
    val folderTyped = pathRef?.folder?.takeUnless { '\n' in it || '\r' in it }
    LaunchedEffect(folderTyped, connected, target.profile) {
        pathEntries = emptyList()
        if (folderTyped == null || !connected) return@LaunchedEffect
        delay(PATH_COMPLETION_DELAY_MS)
        // Any failure (an error, a timeout, the socket closing) just offers nothing.
        pathEntries = try {
            projectsApi.completePath(target.profile, folderTyped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    val refs = refChoices(mention.takeIf { isDesktop }, pathRef, pathEntries)
    val density = LocalDensity.current
    val modelPillBounds = remember { mutableStateOf<Rect?>(null) }
    // On a phone, Back leaves an edit as Esc does on the desktop, before the chat list behind the chat takes it.
    PlatformBackHandler(enabled = !isDesktop && editing != null) { viewModel.cancelEdit() }
    val imagePaste = if (ownsTranscript && connected && keysEnabled && !dialogOpen && editing == null &&
        attachments.size < OutgoingAttachment.MAX_COUNT
    ) attachmentPicker.imagePasteModifier { read -> viewModel.pasteImages(target, read) } else Modifier
    // One per chat, so a streamed reply doesn't redraw every card; a tap is checked against the transcript last drawn.
    val drawnState by rememberUpdatedState(state)
    // Dismissals survive a stop. Observations and media belong only to the visible attachment.
    val dismissed = remember(cardChat, target.nonce) { mutableStateSetOf<PluginResultRef>() }
    val link = connection as? ConnectionState.Connected
    val results = if (screenShown && cardChat != null && cardChat === gatewayScreenOwner &&
        cardChat.ownerVersion == ownerVersion && link?.gateway == cardChat.gateway && state.attachment is Attachment.Attached
    ) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        key(cardChat, target.nonce, link.client, state.attachment, state.storedSessionId, state.historyRead, lifecycle) {
            val scope = rememberCoroutineScope()
            remember {
                ResultSession(cardChat, scope, lifecycle, dismissed) {
                    viewModel.screenShown.value && viewModel.gatewayScreenOwner.value === cardChat &&
                        viewModel.transcript.value.session === cardChat && viewModel.chatOwnerVersion.value == cardChat.ownerVersion
                }
            }
        }
    } else null
    val onCardAnswer = remember(viewModel, cardChat) {
        cardChat?.let { chat ->
            { text: String, onResult: (SendOutcome) -> Unit -> viewModel.sendCardAnswer(chat, drawnState, text, onResult) }
        }
    }
    // Retry or compare a reply on another model (ReplyModelActions.kt).
    val replyModelActions = rememberReplyModelActions(transcript.session)
    // The chat for its replies' PDF, picture, canvas and picture-edit tools (ui/files).
    val filesChat = dev.hermeskotlin.ui.files.rememberFilesChat(viewModel, state.title ?: target.title)
    // Saved prompts, modes, scheduling, forward, reactions, the outline (composer3/Composer3Chat.kt).
    val composer3 = dev.hermeskotlin.ui.composer3.rememberComposer3Chat(
        target.gateway.gatewayUrl, target.profile, target.bot?.name, viewModel, state.storedSessionId,
        state.title ?: target.title, state.messages, connected, onOpenChat, onNewChat,
    )
    // For me, the reply's Add to For me (chatextras4/ChatExtras4Chat.kt).
    val chatextras4 = dev.hermeskotlin.ui.chatextras4.rememberChatExtras4Chat(target.gateway.gatewayUrl.value, target.profile, state.storedSessionId, viewModel, connected)
    // Settings › Swipe left in a chat: on a phone, a left swipe opens the next chat with something new, or a new one.
    ChatSwipeLeftHost(
        enabled = swipeEnabled && !dialogOpen,
        peekNext = peekNextChat,
        onOpenNext = onOpenNextChat,
        onNewChat = onNewChat.takeIf { target.storedSessionId != null || state.messages.isNotEmpty() },
        resetKey = target,
    ) {
    Box(Modifier.fillMaxSize().onSizeChanged { paneWidth = with(density) { it.width.toDp() } }) {
    CompositionLocalProvider(
        LocalComposerFoldedTools provides foldedTools,
        dev.hermeskotlin.ui.composer3.LocalComposer3Chat provides composer3,
        dev.hermeskotlin.ui.chatextras4.LocalChatExtras4Chat provides chatextras4,
        // This chat's own display settings over the app's (Chat display…).
        *dev.hermeskotlin.ui.composer3.composer3DisplayLocals(composer3),
        // Slash commands in replies, tappable (chatextras4/CommandViews.kt).
        *dev.hermeskotlin.ui.chatextras4.chatextras4ReplyLocals(chatextras4),
        LocalReplyModelActions provides replyModelActions,
        LocalLiveComparison provides compareModels,
        // Saving and pinning messages (chats3/MessageMarks.kt).
        dev.hermeskotlin.ui.chats3.LocalChats3MessageMarks provides dev.hermeskotlin.ui.chats3.rememberChats3MessageMarks(
            target.gateway.gatewayUrl.value, target.profile, state.storedSessionId, state.title ?: target.title,
        ),
        LocalModelPillBounds provides modelPillBounds.takeIf { isDesktop },
        LocalAgentScreens provides rememberAgentScreenContext(),
        LocalResultSession provides results,
        LocalToolOutputReader provides rememberToolOutputReader(
            viewModel, cardChat?.takeIf { screenShown && it === gatewayScreenOwner && it.ownerVersion == ownerVersion },
            state.storedSessionId, link,
        ),
        dev.hermeskotlin.ui.replycards.LocalOpenUiChat provides dev.hermeskotlin.ui.replycards.rememberOpenUiChat(target.gateway.gatewayUrl, target.profile, state.storedSessionId),
        // The chat a "where we left off" recap is about (ui/proactive/RecapCard.kt).
        dev.hermeskotlin.ui.proactive.LocalProactiveChat provides dev.hermeskotlin.ui.proactive.ProactiveChatRef(target.gateway.gatewayUrl, target.profile, target.bot?.label, state.storedSessionId),
        // Approving a staged memory write from its tool row (memorybots/MemoryToolBadge.kt).
        dev.hermeskotlin.ui.memorybots.LocalMemoryBotsCommand provides remember(viewModel) { viewModel::runGatewayCommand },
        // The chat for its replies' PDF, picture, canvas and picture-edit tools (ui/files).
        dev.hermeskotlin.ui.files.LocalFilesChat provides filesChat,
    ) {
    val previewPane = rememberAgentPreviewPane(state.preview, target.gateway.gatewayUrl.host, onOpenFile = { previewing = it })
    ChatView(
        // A bot's chat is titled "Bot Chat" on the gateway; the bot's name says more.
        // A stored chat opened without its title (a branch, until its resume names it) isn't a new one.
        title = target.bot?.label ?: state.title?.takeIf { it.isNotBlank() } ?: target.title
            ?: stringResource(if (target.storedSessionId != null) Res.string.app_untitled_session else Res.string.chat_new_chat),
        titleFace = LocalBotFaces.current.let { faces ->
            faces.find(target.bot?.name)?.let { bot -> { BotAvatar(bot, faces.picture(bot), size = 30.dp) } }
        },
        state = if (readPosition == null || !ownsTranscript) state.copy(historyLoaded = false) else state,
        conversationKey = conversationKey,
        // A new chat is told from the last new chat by its nonce, which the transcript's key leaves out.
        chatKey = Triple(target.gateway.gatewayUrl, target.profile, target.storedSessionId ?: target.nonce),
        agentScreenChat = state.storedSessionId?.let {
            desktopAgentScreenChat(target.gateway.gatewayUrl.value, target.profile, it)
        },
        gatewayScreenChat = state.storedSessionId?.takeIf { ownsTranscript && screenShown && connected }?.let {
            gatewayAgentScreenChat(target.gateway.gatewayUrl.value, target.profile, it)
        },
        gatewayScreenOwner = gatewayScreenOwner,
        timeline = timeline,
        savedViewport = { viewModel.viewportFor(conversationKey, target) },
        onSaveViewport = viewModel::saveViewport,
        picker = picker,
        connected = connected,
        connectionLabel = connectionLabel(connection),
        linkStatus = linkStatus(connection, target.gateway.gatewayUrl.host, lastFailure)?.wordsText(),
        onRetryConnection = viewModel::retryConnection,
        attachments = attachments,
        attachmentError = attachmentError,
        comments = viewModel.comments.collectAsStateWithLifecycle().value,
        voiceChat = voiceChat,
        onHandoff = if (cardChat != null && state.storedSessionId != null) viewModel::openHandoff else null,
        voiceCamera = voicePhotoPicker.takeIf { !isDesktop && connected }?.let { it::takePhoto },
        voicePhotos = viewModel.voicePhotoCount.collectAsStateWithLifecycle().value,
        dictation = dictation,
        readAloud = readAloud,
        suggestions = viewModel.suggestions.collectAsStateWithLifecycle().value,
        // Hermes's own next-prompt suggestion first, then the Next Prompt plugin's (chatextras4/PromptSuggestion4.kt).
        suggestedReply = dev.hermeskotlin.ui.chatextras4.PromptSuggestion4.shown(
            state, viewModel.nextPrompt.suggestion.collectAsStateWithLifecycle().value, LocalAppSettings.current.suggestedReplies,
        ),
        mentions = mentions,
        onMention = { bot ->
            val typed = mention ?: return@ChatView
            viewModel.composer.edit { replace(typed.start, typed.end, "@${bot.handle} ") }
        },
        refs = refs,
        onRef = { ref ->
            viewModel.composer.edit {
                replace(ref.start, ref.end, ref.insert)
                placeCursorBeforeCharAt(ref.start + ref.insert.length)
            }
        },
        sprite = viewModel.pets.sprite.collectAsStateWithLifecycle().value,
        // Re-rolled per conversation, kept while a new chat gets its stored id or moves to another project.
        placeholder = stringResource(remember(target.copy(cwd = null, draft = null)) { (if (target.storedSessionId == null) NEW_CHAT_PROMPTS else FOLLOW_UP_PROMPTS).random() }),
        notice = notice,
        actions = viewModel,
        onOpenSubagentTranscript = {
            if (docked) previewing = null
            closeThreads()
        },
        loadSubagentTranscript = { id, cursor ->
            if (ownsTranscript) viewModel.loadSubagentTranscript(target, id, cursor) else null
        },
        onCardAnswer = onCardAnswer,
        widgetFiles = transcript.widgetFiles,
        editing = editing,
        // Only for the chat it was taken for, not one the screen moved on to (a branch, a fresh start).
        readUpTo = readPosition?.readUpTo?.takeIf { state.storedSessionId == target.storedSessionId },
        onReadLatest = if (latestThread == null && readPosition != null && ownsTranscript && screenShown && connected && state.historyRead && !state.running) {
            { viewModel.readLatest(target, state) }
        } else null,
        onOpenSidebar = onOpenSidebar,
        // Already on an untouched new chat: nothing to start over from.
        onNewChat = onNewChat.takeIf { target.storedSessionId != null || state.messages.isNotEmpty() },
        onOpenMenu = onOpenMenu,
        onOpenModels = { modelsOpen = true },
        // A desktop has no camera, and its file dialog picks photos as well: + goes straight to it.
        onAttach = { if (isDesktop) attachmentPicker.pickFiles() else attachOpen = true },
        onDictate = toggleDictation,
        onVoiceChat = { startVoiceChat(false) },
        onOpenPets = { petsOpen = true },
        onOpenControl = viewModel::openControl,
        onViewImage = { viewing = it },
        onOpenHtml = if (isDesktop || !ownsTranscript) null else { path -> htmlPath = path },
        // The same file again, after Ctrl+J put the rail away, still has to bring it back.
        onOpenFile = { previewing = it; railShown = true },
        onNotice = { notice = it },
        wallpaper = rememberChatWallpaper().takeUnless { LocalAppSettings.current.readingMode },
        place = target.gateway.savedLabel(),
        profile = target.profile,
        // Only while nothing has been sent: a stored chat stays where it began.
        places = greetingPlaces?.takeIf { target.storedSessionId == null && state.storedSessionId == null && target.bot == null },
        cwd = target.cwd,
        sessionsBadge = sessionsBadge,
        otherChatBanner = otherChatBanner,
        onOpenOtherChat = onOpenOtherChat,
        onDismissOtherChat = onDismissOtherChat,
        onNextChat = onNextChat?.let { next -> { if (!next()) notice = nothingWaiting } },
        onOpenUsage = { usageOpen = true },
        focusComposer = focusComposer,
        findRequest = findRequest,
        onFindTaken = onFindTaken,
                inFront = inFront,
        keysEnabled = keysEnabled && !dialogOpen && (isDesktop || threadPane == null),
        onCloseReplyThread = if (threadPane != null) ({ if (threadList && threadRoot != null) replyThread = null else closeThreads() }) else null,
        onOpenThreadList = if (canThread) ({
            if (docked) previewing = null
            replyThread = null
            threadList = true
        }) else null,
        onOpenReplyThread = if (canThread) {
            { id ->
                if (docked) previewing = null
                threadList = false
                replyThread = state.replyThreads?.rootOf(id) ?: id
            }
        } else null,
        attachmentPicker = attachmentPicker.takeIf { isDesktop },
        imagePaste = imagePaste,
        onOpenToolDetails = {
            if (docked) previewing = null
            closeThreads()
        },
        onDetailRailWidthChange = { width -> detailWidthStore?.update { it.copy(detailRailWidth = width) } },
        threadOverlay = threadPane?.takeUnless { isDesktop },
        rail = threadPane?.takeIf { isDesktop } ?: railFile?.let { file ->
            {
                FileViewer(file, onDismiss = { previewing = null }, load = { viewModel.previewFile(it, target) },
                    download = { viewModel.downloadFile(it, target) }, docked = true, saver = rememberChatFileSaver(target))
            }
        },
        previewPane = previewPane,
    )
    }
    }
    }

    AttachSheet(visible = attachOpen, onDismiss = { attachOpen = false }, picker = attachmentPicker,
        more = comparisonTools(compareModels) { viewModel.composer.text.toString() } + foldedTools.tools)
    if (comparison != null) LiveComparisonDialog(comparison, comparisons::close)
    PetSheet(
        visible = petsOpen,
        controller = viewModel.pets,
        onDismiss = { petsOpen = false },
        onAdopted = { name ->
            viewModel.showPet()
            petsOpen = false
            noticeScope.launch { notice = getString(Res.string.chat_notice_adopted, name) }
        },
    )
    JourneySheet(visible = journeyOpen, controller = viewModel.journey, onLoad = viewModel::loadJourney, onDismiss = { journeyOpen = false })
    UsageSheet(
        visible = usageOpen,
        controller = viewModel.usage,
        live = state.usage,
        onLoad = viewModel::loadUsage,
        onDismiss = { usageOpen = false },
        promptCacheWarmUntil = state.promptCacheWarmUntil,
    )
    ProcessesSheet(
        visible = processesShown,
        controller = viewModel.processes,
        onStart = viewModel::watchProcesses,
        onKill = viewModel::killProcess,
        onDismiss = { processesOpen = false },
    )
    CheckpointsSheet(
        visible = checkpointsOpen,
        controller = viewModel.checkpoints,
        onLoad = viewModel::loadCheckpoints,
        onDiff = viewModel::checkpointDiff,
        onRestore = viewModel::restoreCheckpoint,
        running = state.running,
        onDismiss = { checkpointsOpen = false },
    )
    SessionControlSheet(
        visible = controlOpen,
        control = state.control,
        controller = viewModel.control,
        onAction = viewModel::runControl,
        onDismiss = { controlOpen = false },
    )
    // A linked picture opens in the picture viewer, like one the reply delivered. A file docked in the rail has it.
    GatewayFileViewer(
        file = previewing.takeIf { !docked },
        onDismiss = { previewing = null },
        load = { viewModel.previewFile(it, target) },
        download = { viewModel.downloadFile(it, target) },
        saver = rememberChatFileSaver(target),
    )
    ChatHtmlFileDialog(
        htmlPath.takeIf { ownsTranscript },
        onDismiss = { htmlPath = null },
        preview = { viewModel.previewFile(it, target) },
        download = { file, preview -> viewModel.htmlDownload(file, target, preview) },
    )
    viewing?.let { image ->
        CompositionLocalProvider(dev.hermeskotlin.ui.files.LocalFilesChat provides filesChat) {
            ChatImageViewer(viewModel, image, onDismiss = { viewing = null })
        }
    }
    CompositionLocalProvider(LocalChatMediaPlayer provides mediaPlayer) { VideoViewer() }
    ReplyModelActionsDialogs(replyModelActions, state, picker, onRefresh = { viewModel.loadModels(withPrices = true) })
    // The gateway's recommended model as a Recommended row in the quick picker, for an empty chat (RecommendedModel.kt).
    ProvideRecommendedModel(target.gateway.gatewayUrl, target.profile, emptyChat = state.messages.isEmpty()) {
    ModelSheet(
        visible = modelsOpen,
        onDismiss = { modelsOpen = false },
        state = state,
        picker = picker,
        onRefresh = { viewModel.loadModels(withPrices = true) },
        onSelectModel = {
            viewModel.selectModel(it)
            modelsOpen = false
        },
        onSelectEffort = { viewModel.setReasoningEffort(it.wire) },
        onFast = viewModel::setFast,
        // On the desktop it opens over the pill that opened it, as a desktop app's picker drops from its button.
        // Read in the sheet, so the pill moving doesn't recompose the whole chat.
        quickPicker = true,
        anchor = { modelPillBounds.value.takeIf { isDesktop } },
        // A Bot Chat's model is its bot's (selectModel sets it there), so say what a pick changes.
        note = target.bot?.let { stringResource(Res.string.chat_model_bot_note, it.label) },
        routing86 = viewModel.routing86.takeIf { target.bot == null },
    )
    }
    ModelConfirmDialog(
        pending = picker.confirm,
        onConfirm = { viewModel.selectModel(it, confirmed = true) },
        onDismiss = viewModel::dismissConfirm,
    )
    dev.hermeskotlin.ui.composer3.Composer3Sheets(composer3)
    dev.hermeskotlin.ui.chatextras4.ChatExtras4Sheets(chatextras4)
}

/**
 * The chat as it looks: top bar, conversation, and the dock with the composer or the agent's question.
 * Stateless, so previews can draw it from sample data; [ChatScreen] feeds it the live chat.
 */
@Composable
internal fun ChatView(
    title: String,
    /** Drawn beside the title, e.g. the face of the bot whose chat this is. */
    titleFace: (@Composable () -> Unit)? = null,
    state: ChatState,
    onOpenReplyThread: ((Long) -> Unit)? = null,
    onCloseReplyThread: (() -> Unit)? = null,
    onOpenThreadList: (() -> Unit)? = null,
    /** Isolates the transcript's scroll state across gateways, profiles and chats. */
    conversationKey: Any? = null,
    /** Which chat this is, a new one apart from the last: what Find in chat closes on. */
    chatKey: Any? = conversationKey,
    agentScreenChat: String? = state.storedSessionId,
    gatewayScreenChat: String? = null,
    gatewayScreenOwner: ChatSession? = null,
    timeline: ConversationTimeline? = null,
    /** Where the reader was in this chat's list when it last left the screen, read as the list comes back. */
    savedViewport: () -> TranscriptViewport? = { null },
    onSaveViewport: ((TranscriptViewport) -> Unit)? = null,
    picker: ModelPickerState,
    connected: Boolean,
    /** Which way the link is down, shown under the title while not [connected]. */
    connectionLabel: String = stringResource(Res.string.chat_link_none),
    /** Shown in the chat while the link is being made again, so a reply that stopped streaming says why. */
    linkStatus: String? = null,
    /** Tries the gateway again now, from the offline banner. */
    onRetryConnection: () -> Unit = {},
    attachments: List<OutgoingAttachment>,
    attachmentError: String?,
    /** Comments on parts of the chat, waiting for the next send. */
    comments: List<PendingComment> = emptyList(),
    voiceChat: VoiceChatState,
    /** Voice mode's camera: a photo for the next thing said; null where there's none. */
    voiceCamera: (() -> Unit)? = null,
    onHandoff: (() -> Unit)? = null,
    /** Photos waiting for the next thing said in voice mode. */
    voicePhotos: Int = 0,
    dictation: DictationState,
    /** The reply being read aloud, and why the last one couldn't be. */
    readAloud: ReadAloudState = ReadAloudState(),
    suggestions: List<SlashSuggestion>,
    /** The message the gateway's Next Prompt plugin expects next, shown over an empty composer. */
    suggestedReply: SuggestedReply? = null,
    /** Bots matching the `@word` being typed, to pick one to mention. */
    mentions: List<Bot> = emptyList(),
    onMention: (Bot) -> Unit = {},
    /** `@file:` and `@folder:` references matching what's typed (the desktop's). */
    refs: List<RefChoice> = emptyList(),
    onRef: (RefChoice) -> Unit = {},
    sprite: PetSprite?,
    placeholder: String,
    notice: String?,
    actions: ChatActions,
    onCardAnswer: ((String, (SendOutcome) -> Unit) -> Unit)? = null,
    widgetFiles: WidgetFiles? = null,
    /** The prompt being edited in the composer, whose send replaces it. */
    editing: String? = null,
    /** How far this chat had been read when it was opened (epoch seconds); later messages are marked new. */
    readUpTo: Double? = null,
    onReadLatest: (() -> Unit)? = null,
    onOpenSidebar: () -> Unit,
    onNewChat: (() -> Unit)?,
    onOpenMenu: ((Rect?) -> Unit)?,
    onOpenModels: () -> Unit,
    onAttach: () -> Unit,
    onDictate: () -> Unit,
    onVoiceChat: () -> Unit,
    onOpenPets: () -> Unit,
    /** Opens the goal and loops sheet from the strip above the composer. */
    onOpenControl: () -> Unit = {},
    onViewImage: (ViewerImage) -> Unit,
    /** A tapped link to a file on the gateway. */
    onOpenFile: (GatewayFile) -> Unit = {},
    /** A tapped delivered .html file, to run as a page; null where that isn't offered (the desktop). */
    onOpenHtml: ((String) -> Unit)? = null,
    onNotice: (String) -> Unit,
    /** The chat background from Settings, drawn behind the conversation (and frosted under the composer). */
    wallpaper: ImageBitmap? = null,
    /** The gateway's name, said where Hermes runs: under the title and on the empty chat. */
    place: String? = null,
    /** The profile the chat runs in; null is the launch profile, shown as "default". */
    profile: String? = null,
    /** On an empty new chat, where else it can start: picked on its greeting. */
    places: GreetingPlaces? = null,
    /** The folder a new chat starts in, named on its greeting; null: no project. */
    cwd: String? = null,
    sessionsBadge: SessionsBadge = SessionsBadge(),
    otherChatBanner: OtherChatEvent? = null,
    onOpenOtherChat: (OtherChatEvent) -> Unit = {},
    onDismissOtherChat: (OtherChatEvent) -> Unit = {},
    onNextChat: (() -> Unit)? = null,
    /** Opens the usage sheet, from the context bar. */
    onOpenUsage: () -> Unit = {},
    /** Goes up each time the composer should take the keyboard (a chat opened to type in). */
    focusComposer: Int = 0,
    /** Opens Find in chat from outside the chat (its options menu, a chat-list search). */
    findRequest: FindRequest? = null,
    /** [findRequest] has opened the bar: whoever holds it lets it go. */
    onFindTaken: (FindRequest) -> Unit = {},
    /** The desktop's keys reach the chat; off while something covers it. */
    keysEnabled: Boolean = true,
    /** The chat is in front: no page, room or phone drawer over it, so its own Back (Find's) may take Back. */
    inFront: Boolean = true,
    /** Takes files dropped on the chat and pasted into it (the desktop's). */
    attachmentPicker: AttachmentPicker? = null,
    imagePaste: Modifier = Modifier,
    /** A panel at the right, beside the conversation: the desktop's file rail. */
    rail: (@Composable () -> Unit)? = null,
    threadOverlay: (@Composable () -> Unit)? = null,
    onOpenSubagentTranscript: () -> Unit = {},
    loadSubagentTranscript: suspend (String, String?) -> SubagentTranscriptRead? = { _, _ -> null },
    onOpenToolDetails: () -> Unit = {},
    onDetailRailWidthChange: (Int?) -> Unit = {},
    /** The page the agent opened beside the chat (`preview.open`), above the conversation; null when there is none. */
    previewPane: (@Composable ColumnScope.() -> Unit)? = null,
) {
    ShortcutHandler(enabled = isDesktop && keysEnabled && onCloseReplyThread != null) { shortcut ->
        (shortcut == Shortcut.Escape).also { if (it) onCloseReplyThread?.invoke() }
    }
    val composerFocus = remember { FocusRequester() }
    var focusComment by remember { mutableStateOf<Long?>(null) }
    val composerShown = !state.needsAnswer && voiceChat.phase == VoicePhase.Off
    val commentHost = remember(comments, actions, composerShown) {
        if (!composerShown) return@remember null
        object : CommentHost {
            override fun canAskAside() = actions.canAskAside()

            override fun onSelection(action: SelectionAction, source: CommentSource, anchor: SelectionAnchor) {
                when (action) {
                    SelectionAction.Comment -> focusComment = actions.addComment(source, anchor)
                    SelectionAction.Explain -> actions.explain(source, anchor)
                    SelectionAction.AskAside -> {
                        actions.askAside(source, anchor)
                        composerFocus.requestFocus()
                    }
                }
            }
            override fun highlights(messageKey: String) =
                comments.filter { it.source.messageKey == messageKey }.flatMap { it.highlights }
            override fun canQuote() = true
            override fun quote(text: String) = actions.quoteSelection(text)
        }
    }
    val closeThread by rememberUpdatedState(onCloseReplyThread)
    val threadComments = remember(commentHost) {
        commentHost?.let { host ->
            object : CommentHost by host {
                override fun onSelection(action: SelectionAction, source: CommentSource, anchor: SelectionAnchor) {
                    host.onSelection(action, source, anchor)
                    closeThread?.invoke()
                }
            }
        }
    }
    val screenProviders = arrayOf(
        LocalAgentScreenChat provides agentScreenChat,
        // The chat's folder, where a reply's Run on the gateway's computer opens its shell (terminal/HostRun5.kt).
        dev.hermeskotlin.ui.terminal.LocalHostRun5Folder provides state.workingFolder,
        LocalScreenViews provides LocalAgentScreens.current.let { screens ->
            // Worked out again when a tool call changes, not on every token of a reply.
            val calls = ScreenViews.calls(state.messages)
            // What a card's openness goes by: where the user spoke (or the chat was compacted), and how much followed.
            val movedOn = state.messages.mapNotNull { message -> message.key.takeIf { ScreenViews.movesOn(message) } }
            val count = state.messages.size
            remember(calls, movedOn, count, screens, agentScreenChat) {
                val views = if (isDesktop) {
                    screenViews(calls, canShowRunning = { screens.desktopCall(agentScreenChat, it.id) != null })
                } else {
                    screenViews(calls, took = { screens.took(agentScreenChat, it) })
                }
                ScreenViews.of(state.messages, views)
            }
        },
        LocalAgentScreenSend provides onCardAnswer,
    )
    if (threadOverlay != null) {
        CompositionLocalProvider(*screenProviders, LocalCommentHost provides threadComments, content = threadOverlay)
    }
    var selectedDelegationReply by rememberSaveable(conversationKey) { mutableStateOf<String?>(null) }
    var selectedSubagentKey by rememberSaveable(conversationKey) { mutableStateOf<String?>(null) }
    fun closeSubagents() {
        selectedDelegationReply = null
        selectedSubagentKey = null
    }
    val subagents = rememberSubagentToolOwners(state)
    val inspected = remember(state.messages, subagents, selectedDelegationReply, selectedSubagentKey) {
        val reply = selectedDelegationReply ?: return@remember null
        val selected = selectedSubagentKey ?: return@remember null
        selectedDelegationRow(state.messages, subagents, reply, selected)
    }
    val mediaCache = remember(actions) { actions.asMediaCache() }
    val mediaLoader = remember<suspend (String) -> ByteArray?>(actions) { { source -> actions.loadMedia(source) } }
    val cachedMedia = remember<(String) -> ByteArray?>(actions) { { source -> actions.cachedMedia(source) } }
    val subagentInspector: (@Composable () -> Unit)? = inspected?.let { row ->
        {
            key(conversationKey, selectedDelegationReply, selectedSubagentKey) {
                CompositionLocalProvider(
                    LocalCommentHost provides commentHost,
                    LocalMediaCache provides mediaCache,
                    LocalMediaLoader provides mediaLoader,
                    LocalCachedMedia provides cachedMedia,
                    LocalOpenImage provides onViewImage,
                    LocalFileLinks provides { link -> GatewayFile.fromLink(link)?.let(onOpenFile) },
                ) {
                    SubagentInspector(
                        selected = row,
                        runtimeId = state.runtimeSessionId.takeIf { connected },
                        load = loadSubagentTranscript,
                        onStop = actions::stopSubagent,
                        onSteer = actions::steerSubagent,
                        onTail = actions::tailSubagent,
                        onDismiss = { closeSubagents() },
                        desktop = isDesktop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
    val density = LocalDensity.current
    var chatPaneWidth by remember { mutableStateOf(0.dp) }
    var toolSelection by rememberSaveable(conversationKey) { mutableStateOf<Pair<String, String>?>(null) }
    val selectedTool = toolSelection
    val toolReplyKey = selectedTool?.first
    val showToolActivity = LocalAppSettings.current.showToolActivity
    val inspectedTools = remember(toolReplyKey, state.messages, showToolActivity) {
        toolReplyKey?.takeIf { showToolActivity }?.let { replyKey ->
            state.messages.filterIsInstance<ChatMessage.Assistant>().firstOrNull { it.key == replyKey }
                ?.tools?.filter { it.name != MESSAGE_AGENT_TOOL }?.takeIf { it.isNotEmpty() }
        }
    }
    LaunchedEffect(rail != null, inspectedTools != null) {
        if (rail != null || inspectedTools == null) toolSelection = null
    }
    var transcriptPreview by remember(conversationKey) { mutableStateOf<TranscriptPreview?>(null) }
    val preview = transcriptPreview
    val previewInRail = isDesktop && rail == null && preview != null
    val showToolDetails = inspectedTools != null && rail == null && subagentInspector == null && preview == null
    val inspectorInRail = isDesktop && rail == null && subagentInspector != null
    val desktopRail = if (inspectorInRail) subagentInspector else rail
    val desktopDetailsOpen = isDesktop && (showToolDetails || desktopRail != null || previewInRail)
    val savedRailWidth = LocalAppSettings.current.detailRailWidth
    var preferredRailWidth by remember(savedRailWidth) { mutableStateOf(savedRailWidth?.dp) }
    var draggedRailWidth by remember(desktopDetailsOpen) { mutableStateOf<Dp?>(null) }
    val railLimits = detailRailWidths(chatPaneWidth)
    val defaultRailWidth = if (rail != null) RAIL_WIDTH else (chatPaneWidth * 0.44f).coerceIn(200.dp, 520.dp)
    val railWidth = if (desktopDetailsOpen) {
        (draggedRailWidth ?: preferredRailWidth ?: defaultRailWidth).coerceIn(railLimits)
    } else 0.dp
    val fullTranscriptOpen = !isDesktop && (subagentInspector != null || preview != null)
    if (!isDesktop && preview != null) key(preview) {
        TranscriptPreviewViewer(preview, docked = false, onOpenFile = onOpenFile) { transcriptPreview = null }
    }
    if (!isDesktop && subagentInspector != null) {
        WindowDialog(onDismissRequest = { closeSubagents() }, properties = fullScreenDialogProperties()) {
            val backgroundColor = Theme[colors][background]
            DialogStatusBarAppearance(lightBackground = backgroundColor.luminance() > 0.5f)
            Box(Modifier.fillMaxSize().background(backgroundColor).windowInsetsPadding(WindowInsets.safeDrawing)) {
                subagentInspector?.invoke()
            }
        }
    }
    val canAttach = attachmentPicker != null && connected && attachments.size < OutgoingAttachment.MAX_COUNT
    var dropping by remember { mutableStateOf(false) }
    // A chat that stops taking files mid-drag takes its drop target away, which then says nothing more.
    LaunchedEffect(canAttach) { if (!canAttach) dropping = false }
    // A chat not begun is a page of its own: a question under the stars, and the Moon behind the composer.
    val fresh = state.historyLoaded && state.messages.isEmpty() && state.historyError == null
    Box(
        Modifier
            .fillMaxSize()
            .then(if (isDesktop) Modifier.onSizeChanged { chatPaneWidth = with(density) { it.width.toDp() } } else Modifier)
            .background(Theme[colors][background])
            .then(if (wallpaper != null) Modifier else if (fresh) Modifier.skyBackground(stars = true) else Modifier.halo())
            .then(if (canAttach) Modifier.fileDrop(onHover = { dropping = it }) { attachmentPicker?.attachFiles(it) } else Modifier),
        contentAlignment = Alignment.TopCenter,
    ) {
        // A voice chat fills the screen until folded to the panel over the chat; each new one opens full.
        var voiceFolded by rememberSaveable { mutableStateOf(false) }
        var voiceCaptions by rememberSaveable { mutableStateOf(true) }
        var typeAfterVoice by remember { mutableStateOf(false) }
        val voiceOn = voiceChat.phase != VoicePhase.Off
        val voiceFull = voiceOn && !voiceFolded
        LaunchedEffect(voiceOn) { if (!voiceOn) voiceFolded = false }
        // A tap on the voice chat's ongoing notification brings its screen back.
        UnfoldVoiceOnCallTap(voiceOn) { voiceFolded = false }
        // A reply read aloud plays to its end with the phone put down, and stops if it leaves the chat
        // (regenerated, or a reload that keys it anew), so its Stop is never gone while it plays. Paused for a minute,
        // it may wait for good, so the screen goes dark as usual; a moment of other audio (a chime, a navigation
        // prompt) pauses it too, and goes on by itself, so that doesn't turn the screen off.
        val pausedForGood by produceState(false, readAloud.paused) {
            value = false
            if (readAloud.paused) {
                delay(60_000)
                value = true
            }
        }
        KeepScreenOn(readAloud.key != null && !pausedForGood || voiceKeepsScreenOn(voiceChat, dictation, LocalAppSettings.current))
        // A chat whose transcript hasn't loaded yet hasn't lost it.
        LaunchedEffect(readAloud.key, state.messages, state.historyLoaded) {
            val key = readAloud.key ?: return@LaunchedEffect
            if (state.historyLoaded && state.messages.none { it.key == key }) actions.stopReading()
        }
        // The rail takes the right of the screen; the conversation centres in what's left. They share one ground: the
        // air between their margins parts them, and the divider shows itself to the pointer and the keyboard.
        if (desktopRail != null || showToolDetails || previewInRail) {
            Box(Modifier.align(Alignment.TopEnd).width(railWidth).fillMaxHeight().background(Theme[colors][background])) {
                if (desktopRail != null) {
                    if (onCloseReplyThread != null) {
                        CompositionLocalProvider(*screenProviders, LocalCommentHost provides threadComments, content = desktopRail)
                    } else desktopRail()
                }
                else if (previewInRail && preview != null) key(preview) {
                    TranscriptPreviewViewer(preview, docked = true, onOpenFile = onOpenFile) { transcriptPreview = null }
                }
                else if (inspectedTools != null && selectedTool != null) key(toolReplyKey) {
                    CompositionLocalProvider(LocalCommentHost provides commentHost) {
                        ToolDetailsViewer(inspectedTools, selectedTool.first, selectedTool.second, docked = isDesktop) {
                            toolSelection = null
                        }
                    }
                }
                if (desktopDetailsOpen && railWidth > 0.dp) {
                    DetailRailDivider(
                        railWidth, railLimits, onDragWidth = { draggedRailWidth = it },
                        onSaveWidth = { width ->
                            preferredRailWidth = width
                            onDetailRailWidthChange(width?.value?.roundToInt())
                        },
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                }
            }
        }
        Column(
            Modifier
                .padding(end = railWidth)
                // The chat takes the window's whole width, so the head's keys stand at its edges and the scrollbar and the
                // wheel work at its side; the reading column inside keeps to READING_WIDTH.
                .fillMaxSize()
                // The insets pad the chat only, so the voice screen can reach under the status bar.
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .imePadding()
                // Under the voice screen the chat is out of reach, TalkBack included.
                .then(if (voiceFull) Modifier.clearAndSetSemantics {} else Modifier),
        ) {
            // The head floats over the transcript, which fades out under it. Over a wallpaper, or with a page open above the
            // chat, it has a row of its own.
            val overlayHeader = wallpaper == null && previewPane == null
            var headerHeight by remember { mutableIntStateOf(0) }
            val headerInset = if (overlayHeader) with(LocalDensity.current) { headerHeight.toDp() } else 0.dp
            val barStatus = if (!isDesktop && linkStatus != null) null else chatStatus(state, connected, connectionLabel, place)
            val barModel = ModelSelection.of(state, picker.catalog).model?.let(::displayModelName)
            // Its question is the page's title until a chat has a name or words of its own.
            val named = state.messages.isNotEmpty() || title != stringResource(Res.string.chat_new_chat)
            val header: @Composable () -> Unit = {
                TopBar(
                    title = if (named) title else "",
                    titleFace = titleFace,
                    status = barStatus?.takeIf { named || it.tone != StatusTone.Ok },
                    onOpenSidebar = onOpenSidebar,
                    onNewChat = onNewChat,
                    onOpenThreadList = onOpenThreadList,
                    unreadThreads = onOpenThreadList != null && remember(state.messages, state.replyThreads) {
                        state.messages.any { row ->
                            row.replyThreadRoot(state.replyThreads)?.let { state.replyThreads?.unreadAnswer(it) } != null
                        }
                    },
                    onOpenMenu = onOpenMenu,
                    sessionsBadge = sessionsBadge,
                    onNextChat = onNextChat,
                    world = state.storedSessionId.takeIf { named },
                    mark = when {
                        state.needsAnswer -> WorldMark(1f, PhaseTone.NeedsYou)
                        state.running -> WorldMark(0.5f, PhaseTone.Working)
                        else -> null
                    },
                    model = barModel.takeIf { named },
                    onTitleClick = onOpenModels,
                )
                ChatContextBar(state, onOpenUsage)
            }
            // What the frame round the chat has to say or to switch stands under its head; a new chat's page lists it last.
            val frameTop: @Composable () -> Unit = { if (!fresh) dev.hermeskotlin.ui.chats3.LocalChatFrameTop.current?.invoke() }
            if (!overlayHeader) {
                header()
                frameTop()
            }
            // The composer floats over the conversation, which scrolls on beneath it; its height pads the list.
            var dockHeight by remember { mutableIntStateOf(0) }
            val controlsInsetPx = remember { { dockHeight } }
            var paneWidth by remember { mutableIntStateOf(0) }
            // Reading back up the chat folds the composer to one line; nearing the end opens it again.
            val composerFold = remember { ComposerFold() }
            // Ctrl+F: the matches for what's typed, from the newest back, each brought on screen and marked. Closed
            // on another chat, which it would otherwise load whole and search for the last one's words.
            var findOpen by remember(chatKey) { mutableStateOf(false) }
            val focusHeld = LocalFocusHeld.current
            // Closing the find bar hands the keyboard back to the composer rather than to nothing.
            var findClosed by remember { mutableStateOf(0) }
            LaunchedEffect(findClosed) {
                if (findClosed > 0 && isDesktop) runCatching { composerFocus.requestFocus() }
            }
            // Each chat's own: another chat's bar doesn't open on the last one's words.
            val findQuery = remember(chatKey) { TextFieldState() }
            // A search result's words, while the bar still holds them: those match where every word is, as the list's
            // search found them. Words typed over them are found as typed.
            var resultWords by remember(chatKey) { mutableStateOf<String?>(null) }
            val findFocus = remember { FocusRequester() }
            val findText = findQuery.text.toString()
            val findEveryWord = resultWords != null && findText.trim() == resultWords
            // What the list shows; find and its scrolling count the same rows.
            val showReasoning = LocalAppSettings.current.showReasoning
            val showTools = LocalAppSettings.current.showToolActivity
            val showUsage = LocalAppSettings.current.showUsage
            val showRoutines = LocalAppSettings.current.showRoutines
            val gatewayCards = LocalAgentScreens.current.gatewayCards.filter {
                gatewayScreenOwner != null && it.owner === gatewayScreenOwner && it.call.chat == gatewayScreenChat && it.isCurrent()
            }
            val runningThreadReplyKey = remember(state.messages, state.running, findOpen, onOpenReplyThread != null) {
                if (onOpenReplyThread != null && !findOpen) state.runningReplyThread()?.first else null
            }
            val listed = remember(state.messages, state.replyThreads, showReasoning, showTools, showUsage, gatewayCards, showRoutines, findOpen, onOpenReplyThread != null, runningThreadReplyKey) {
                val shown = if (onOpenReplyThread != null && !findOpen) {
                    state.replyThreadMessages(root = null, runningTimelineKey = runningThreadReplyKey)
                } else state.messages
                val anchors = gatewayCards.mapNotNull { it.anchor?.replyKey(shown) }
                shown.withoutBlankReplies(showReasoning, showTools, anchors, showUsage).withVisibleRoutines(showRoutines)
            }
            val visit = timeline?.let { key(it) { it.state.collectAsStateWithLifecycle().value } }
            if (timeline != null && visit != null) {
                LaunchedEffect(timeline) { findOpen = false }
                TimelineDialog(timeline, visit, listed, composerFold)
            }
            // The matched messages by key, so older history loading above them keeps the one shown; worked out only
            // while the bar is open, not on every streamed word.
            val settled = listed.takeIf { findOpen && !state.running }
            val matches = remember(listed.size, listed.lastOrNull()?.key, settled, findText, findOpen, findEveryWord) {
                if (findOpen) findMatches(listed, findText, findEveryWord).map { listed[it].key } else emptyList()
            }
            var foundKey by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(findText, findOpen) { foundKey = matches.lastOrNull() }
            // Matches that come in later (older pages loading, a search result's chat still opening) give the bar one
            // to show; the one shown stays while it's still a match.
            LaunchedEffect(matches) { if (foundKey !in matches) foundKey = matches.lastOrNull() }
            // Find looks through the whole conversation, not only the newest pages loaded so far, once there are words to
            // look for (two characters at least). Asked again as the chat comes up (its history read, a saved copy replaced, the link back), so a
            // search result's chat, opened with the bar, is searched whole too. Never while the link is down: that would
            // put an error over the chat.
            val findLoads = visit == null && findOpen && connected && findLoadsWholeChat(findText)
            LaunchedEffect(findLoads, chatKey, state.storedSessionId, state.olderMessages, state.savedCopyAt == null) {
                if (findLoads) actions.loadWholeChat()
            }
            // The load is the open bar's: closing it, emptying it, another chat or leaving the chat stops it.
            DisposableEffect(findLoads, chatKey) {
                onDispose { if (findLoads) actions.stopWholeChat() }
            }
            // The chat's options and a search result open the bar from outside; a result's words go in it, for its chat
            // once that one is open. The keyboard stays down for a result, so the match it shows isn't covered.
            var findTaken by remember { mutableStateOf<FindRequest?>(null) }
            var findFocusOnOpen by remember { mutableStateOf(true) }
            LaunchedEffect(findRequest, state.storedSessionId) {
                if (!takesFindRequest(findRequest, findTaken, state.storedSessionId)) return@LaunchedEffect
                val request = findRequest ?: return@LaunchedEffect
                findTaken = request
                // Taken: the screen holding it lets it go, so a chat view built again later (back from a room or a page)
                // isn't opened by it a second time.
                onFindTaken(request)
                request.query?.let { findQuery.setTextAndPlaceCursorAtEnd(it) }
                request.query?.let { resultWords = it.trim() }
                findFocusOnOpen = request.query == null
                // Already open (from a search result, without the keyboard): the menu's Find gives it the keyboard.
                if (findOpen && request.query == null) runCatching { findFocus.requestFocus() }
                findOpen = true
            }
            val (activeFoundKey, match) = resolveFoundMatch(matches, foundKey)
            val found = activeFoundKey.takeIf { findOpen && match >= 0 }
            LaunchedEffect(found) {
                val index = listed.indexOfFirst { it.key == found }
                if (index >= 0) {
                    composerFold.onNavigate()
                    composerFold.list?.animateScrollToItem(index)
                }
            }
            val closeFind: () -> Unit = {
                findOpen = false
                findFocusOnOpen = true
                resultWords = null
                findClosed++
            }
            // On a phone, Back closes the bar before the chat list behind the chat takes it (#560), as an edit's does;
            // not under the drawer, whose search and pages take Back there.
            PlatformBackHandler(enabled = !isDesktop && findOpen && inFront, onBack = closeFind)
            val findBar: @Composable ColumnScope.() -> Unit = { if (findOpen) {
                FindBar(
                    query = findQuery,
                    current = match,
                    total = matches.size,
                    focus = findFocus,
                    onStep = { older ->
                        if (matches.isNotEmpty()) foundKey = matches[stepChat(match, matches.size, forward = !older)]
                    },
                    onClose = closeFind,
                    modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = READING_WIDTH).padding(horizontal = PageCardSide, vertical = 6.dp),
                    focusOnOpen = findFocusOnOpen,
                )
            } }
            if (!overlayHeader) findBar()
            // The list keeps the open composer's height below the last message, so folding it doesn't move the end
            // and undo the fold. Only the floating controls and the readable viewport follow the actual height.
            var composerShrink by remember { mutableIntStateOf(0) }
            val openDockHeight by remember { derivedStateOf { dockHeight + composerShrink } }
            val hazeState = rememberHazeState()
            val controlHaze = if (isDesktop) null else rememberHazeState()
            // Comments wait in the composer, so the selection menus offer them only while it shows.
            // Type on the voice screen ends the call; the composer takes the keyboard once it's back.
            // Once the call is over the wish is spent either way: a question waiting in the composer's place
            // mustn't hand the keyboard over minutes later when it's answered.
            LaunchedEffect(composerShown, typeAfterVoice, voiceOn) {
                if (!typeAfterVoice || voiceOn) return@LaunchedEffect
                typeAfterVoice = false
                if (composerShown) composerFocus.requestFocus()
            }
            // Asked for once: a question waiting in the composer's place doesn't take the keyboard when it's answered.
            LaunchedEffect(focusComposer) {
                // Not laid out yet (the chat still coming up), the field just isn't focused: nothing to type over.
                if (focusComposer > 0 && composerShown) runCatching { composerFocus.requestFocus() }
            }
            val shortcutScope = rememberCoroutineScope()
            // The desktop's keys for the chat; a voice chat over it has the screen.
            ShortcutHandler(enabled = keysEnabled && !fullTranscriptOpen && !voiceFull && !(showToolDetails && !isDesktop)) { shortcut ->
                when (shortcut) {
                    Shortcut.FocusComposer -> composerShown.also { if (it) composerFocus.requestFocus() }
                    Shortcut.FindInChat -> true.also {
                        findFocusOnOpen = true
                        // Again while it's open, the query is selected to type over, as a browser's Ctrl+F does.
                        if (findOpen) {
                            findFocus.requestFocus()
                            findQuery.edit { selection = TextRange(0, length) }
                        } else {
                            findOpen = true
                        }
                    }
                    Shortcut.ModelPicker -> true.also { onOpenModels() }
                    Shortcut.PageUp, Shortcut.PageDown -> {
                        val list = composerFold.list ?: return@ShortcutHandler false
                        composerFold.onNavigate()
                        val page = list.layoutInfo.viewportSize.height * PAGE_SCROLL
                        shortcutScope.launch { list.animateScrollBy(if (shortcut == Shortcut.PageUp) -page else page) }
                        true
                    }
                    // Text in the composer keeps Ctrl+Home / Ctrl+End for its caret; an empty one leaves them to the chat.
                    // Any other field with the focus (search, Find) keeps them too.
                    Shortcut.ScrollTop, Shortcut.ScrollBottom -> {
                        val list = composerFold.list ?: return@ShortcutHandler false
                        if (actions.composer.text.isNotEmpty()) return@ShortcutHandler false
                        if (focusHeld.value && !composerFold.typing) return@ShortcutHandler false
                        composerFold.onNavigate()
                        shortcutScope.launch { if (shortcut == Shortcut.ScrollTop) list.scrollToItem(0) else list.animateToEnd() }
                        true
                    }
                    // Esc stops the reply, as its Stop does; with none running it leaves an edit.
                    Shortcut.Escape -> when {
                        onCloseReplyThread != null -> false
                        findOpen -> true.also { closeFind() }
                        state.running && connected -> true.also { actions.interrupt() }
                        editing != null -> true.also { actions.cancelEdit() }
                        else -> false
                    }
                    // The quick entry's prompt goes out on its own: what's being typed here, and its files, stay.
                    is Shortcut.Prompt -> connected.also { if (it) actions.sendPrompt(shortcut.text) }
                    // A paste with nothing focused: files and pictures attach, text goes in the composer.
                    Shortcut.Paste -> composerShown.also {
                        if (it && !(canAttach && attachmentPicker?.pasteAttachments() == true)) {
                            val text = attachmentPicker?.clipboardText() ?: return@ShortcutHandler false
                            composerFocus.requestFocus()
                            actions.composer.edit {
                                append(text)
                                placeCursorAtEnd()
                            }
                        }
                    }
                    // Typing with nothing focused writes in the composer.
                    is Shortcut.Type -> composerShown.also {
                        if (it) {
                            composerFocus.requestFocus()
                            actions.composer.edit {
                                append(shortcut.text)
                                placeCursorAtEnd()
                            }
                        }
                    }
                    else -> false
                }
            }
            // A new loader each time the link comes back, so cards that failed offline try again; good ones come from the cache.
            val linkPreviewLoader = remember<suspend (String) -> LinkPreview?>(actions, connected) { { url -> actions.loadLinkPreview(url) } }
            // Where the chat's audio rows are, so the bar over the composer shows only while the one playing is away.
            val clipRows = remember { ClipRows() }
            val videoThumbnails = remember(conversationKey, actions) { VideoThumbnailCache() }
            val mediaPlayer = rememberChatMediaPlayer()
            val shownVideo by mediaPlayer.video.collectAsStateWithLifecycle()
            val videoPlayback = mediaPlayer.state.collectAsStateWithLifecycle()
            LaunchedEffect(mediaPlayer, clipRows) {
                snapshotFlow {
                    shownVideo?.let { shown -> clipRows.nextVideoMode(shown, videoPlayback.value)?.let { shown to it } }
                }.collect { change ->
                    val (observed, mode) = change ?: return@collect
                    if (mediaPlayer.video.value == observed && clipRows.nextVideoMode(observed, mediaPlayer.state.value) == mode) mediaPlayer.showVideo(mode)
                }
            }
            val videoOverlay: @Composable () -> Unit = {
                if (shownVideo != null) {
                    VideoPopup(mediaPlayer, bottomInset = with(density) { controlsInsetPx().toDp() }, starting = actions::mediaStarting, onNotice = onNotice, rows = clipRows)
                }
            }
            previewPane?.invoke(this)
            val keyboard = WindowInsets.ime.exclude(WindowInsets.navigationBars)
            var galleryPaneHeight by remember { mutableIntStateOf(0) }
            // Where the Moon comes up behind a chat not begun: under its words, once they and the page are measured; until
            // then the window's height tells whether there will be room for it. A conversation reads none of these, so its
            // own measuring doesn't compose the chat again.
            var wordsHeight by remember { mutableIntStateOf(0) }
            val moonMeasured = fresh && galleryPaneHeight > 0 && wordsHeight > 0
            val moonTop = if (moonMeasured) {
                val words = wordsHeight + if (overlayHeader) headerHeight else 0
                newChatMoonTop(galleryPaneHeight, words, least = with(density) { MOON_LEAST.roundToPx() })
            } else null
            val roomForMoon = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } >= 700.dp
            // On true black it is the Moon's own surface, which runs on behind the composer in place of the composer's horizon.
            val onSurface = Theme[colors][background] == Color.Black
            val onMoon = fresh && wallpaper == null && onSurface && (if (moonMeasured) moonTop != null else roomForMoon)
            // Keep pane and dock measurements in their own composition scope, not in ChatView's transcript scan.
            val transcriptPane: @Composable () -> Unit = {
                Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
                    if (wallpaper != null) {
                        // Under the transcript in the blur around the jump button and the reconnect banner too.
                        ChatWallpaper(
                            wallpaper,
                            LocalAppSettings.current.wallpaperStrength,
                            Modifier.fillMaxSize().then(if (controlHaze != null) Modifier.hazeSource(controlHaze, zIndex = -1f) else Modifier),
                        )
                    }
                    if (state.historyLoaded && state.messages.isNotEmpty()) {
                        val listInset = with(density) { openDockHeight.toDp() }
                        val viewport = with(density) { galleryPaneHeight.toDp() } - listInset
                        val longSectionsInDetails = LocalAppSettings.current.longSectionsInDetails
                        CompositionLocalProvider(
                            LocalGalleryViewport provides viewport,
                            // Running calls' progress, beside the messages (replyviews5/ToolProgressLine5.kt).
                            dev.hermeskotlin.ui.replyviews5.LocalToolProgress5 provides state.toolProgress5,
                            LocalMediaCache provides mediaCache,
                            LocalMediaLoader provides mediaLoader,
                            LocalCachedMedia provides cachedMedia,
                            LocalMediaSources provides actions.mediaSource,
                            LocalMediaThumbnailSources provides actions.mediaThumbnailSource,
                            LocalVideoThumbnails provides videoThumbnails,
                            LocalChatMediaPlayer provides mediaPlayer,
                            LocalClipRows provides clipRows,
                            LocalMediaStarting provides actions::mediaStarting,
                            LocalWidgetFiles provides widgetFiles,
                            LocalLinkPreviewLoader provides linkPreviewLoader,
                            LocalOpenImage provides onViewImage,
                            LocalOpenHtml provides onOpenHtml,
                            LocalFileLinks provides { link -> GatewayFile.fromLink(link)?.let(onOpenFile) },
                            LocalNotice provides onNotice,
                            LocalSubagents provides SubagentContext(
                                subagents,
                                onStop = (actions::stopSubagent).takeIf { connected && state.runtimeSessionId != null },
                            ) { reply, selected ->
                                toolSelection = null
                                transcriptPreview = null
                                onOpenSubagentTranscript()
                                selectedDelegationReply = reply
                                selectedSubagentKey = selected
                            },
                            *screenProviders,
                            // This chat's own text size over the app's (composer4/Composer4TextSize.kt).
                            *dev.hermeskotlin.ui.composer4.composer4TextSizeLocals(),
                            dev.hermeskotlin.ui.replycards.LocalReplyCardsHost provides dev.hermeskotlin.ui.replycards.rememberReplyCardsHost(actions, state, connected),
                            LocalCommentHost provides commentHost,
                            LocalCompareMessage provides rememberMessageComparison(chatKey, state.storedSessionId, listed),
                            LocalOpenToolDetails provides { replyKey, toolId ->
                                closeSubagents()
                                transcriptPreview = null
                                onOpenToolDetails()
                                toolSelection = replyKey to toolId
                            },
                            // Off in Settings: long sections open in place instead, with a floating Close.
                            LocalOpenTranscriptPreview provides { selected: TranscriptPreview ->
                                closeSubagents()
                                toolSelection = null
                                onOpenToolDetails()
                                transcriptPreview = selected
                            }.takeIf { longSectionsInDetails },
                        ) {
                            key(conversationKey) { PhoneDataLinkGuard(state.messages) {
                                val commandDraft by remember(actions.composer) {
                                    derivedStateOf { SlashCommand.looksLikeCommand(actions.composer.text.trim().toString()) }
                                }
                                Messages(
                                    listed,
                                    transcript = state.messages,
                                    conversationKey = conversationKey,
                                    savedViewport = savedViewport,
                                    onSaveViewport = onSaveViewport,
                                    olderMessages = state.olderMessages,
                                    loadingOlder = state.loadingOlder || visit != null,
                                    savedCopy = state.savedCopyAt != null,
                                    bottomInset = listInset,
                                    topInset = headerInset,
                                    controlsInsetPx = controlsInsetPx,
                                    controlHaze = controlHaze,
                                    fold = composerFold,
                                    clipRows = clipRows,
                                    actions = actions,
                                    connected = connected,
                                    // A saved copy may lack what changed since; edits wait for the gateway's transcript.
                                    canReact = connected && state.replyReactionsSupported,
                                    canChange = state.canChangeChat(connected && state.savedCopyAt == null),
                                    editing = editing,
                                    canReply = composerShown && editing == null && !(attachments.isEmpty() && commandDraft),
                                    replaceable = state.replaceableAdmissions - state.replacingAdmissions,
                                    readUpTo = readUpTo,
                                    onReadLatest = onReadLatest.takeIf { visit == null },
                                    reading = readAloud.key,
                                    readingPaused = readAloud.paused,
                                    // The voice chat and dictation have the speaker and the microphone.
                                    canReadAloud = hasSpeechPlayback && !voiceOn && !dictation.active,
                                    found = found,
                                    findWords = findText.takeIf { findOpen },
                                    gatewayCards = gatewayCards,
                                    onOpenReplyThread = onOpenReplyThread,
                                    replyThreads = state.replyThreads,
                                    runningThreadReplyKey = runningThreadReplyKey,
                                    replyThreadCount = state::replyThreadCount,
                                )
                            } }
                        }
                    } else Box(
                        Modifier.align(Alignment.TopCenter).widthIn(max = READING_WIDTH).fillMaxSize()
                            .padding(top = headerInset, bottom = with(density) { dockHeight.toDp() }),
                    ) {
                        when {
                            !state.historyLoaded -> LunaTranscriptSkeleton()
                            state.historyError != null ->
                                EmptyState(Glyphs.CloudOff, stringResource(Res.string.chat_history_failed), state.historyError.orEmpty(), error = true) {
                                    Button(stringResource(Res.string.chat_try_again), onClick = actions::retry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
                                }
                            else -> Greeting(
                                onAttach = onAttach,
                                onDictate = onDictate,
                                onVoiceChat = onVoiceChat,
                                connected = connected,
                                dictation = dictation,
                                canAttach = attachments.size < OutgoingAttachment.MAX_COUNT,
                                place = place,
                                profile = profile,
                                places = places,
                                cwd = cwd,
                                onHeight = { wordsHeight = it },
                            )
                        }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged {
                paneWidth = it.width
                // Sample both in the same layout pass, including when returning with the keyboard open.
                galleryPaneHeight = it.height + keyboard.getBottom(density)
            }) {
                NewChatMoon(moonTop.takeIf { wallpaper == null }, onSurface, pageHeight = { galleryPaneHeight }, dockHeight = controlsInsetPx)
                transcriptPane()
                // The bar over the conversation's top, in front of what scrolls under it.
                if (overlayHeader) {
                    Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { headerHeight = it.height }) {
                        header()
                        frameTop()
                        findBar()
                    }
                }
                var lastLinkStatus by remember { mutableStateOf("") }
                if (linkStatus != null) lastLinkStatus = linkStatus
                // Without a wallpaper the dock stands on the page's own ground, and its panels frost that rather than the
                // conversation behind it. Over one, the setting gives it such a ground.
                val opaqueComposer = if (wallpaper == null) !onMoon else LocalAppSettings.current.opaqueComposer && composerShown
                // A line over the conversation's top keeps to the words' measure. What scrolls by is dark behind it, but for a
                // wallpaper, over which it brings a ground of its own.
                val overTop = Modifier.widthIn(max = READING_WIDTH).then(if (wallpaper == null) Modifier.lunaTopGround() else Modifier)
                val reconnectBanner: @Composable () -> Unit = {
                    androidx.compose.animation.AnimatedVisibility(visible = linkStatus != null, enter = fadeIn(), exit = fadeOut()) {
                        OfflineBanner(place, lastLinkStatus, onRetryConnection, if (isDesktop) overTop else Modifier)
                    }
                }
                // Over the top of the conversation: other chats, the desktop link status and older pages.
                Column(
                    Modifier.align(Alignment.TopCenter).padding(top = LUNA_TOP_GAP + headerInset),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Another chat replied or waits on the user. Kept while it slides away, so its text doesn't go first.
                    var lastBanner by remember { mutableStateOf(otherChatBanner) }
                    if (otherChatBanner != null) lastBanner = otherChatBanner
                    AnimatedVisibility(
                        visible = otherChatBanner != null,
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
                    ) {
                        lastBanner?.let { event ->
                            OtherChatBanner(
                                event,
                                onOpen = { onOpenOtherChat(event) },
                                onDismiss = { onDismissOtherChat(event) },
                            )
                        }
                    }
                    // Its bot started using its browser or the computer's screen (ScreenUseCapsule.kt).
                    ScreenUseCapsule(state, profile, onStop = actions::interrupt)
                    // The bot handed its browser over for a sign-in and waits for Done (BrowserHandoffCard.kt).
                    BrowserHandoffCard(state)
                    // The jobs this chat scheduled and the running reply's step count (Ops4ChatStatus.kt).
                    Ops4ChatStatus(state)
                    // A draft from another device for this chat, offered beside what's typed; the stash (sync5/Sync5ChatHints.kt).
                    dev.hermeskotlin.ui.sync5.Sync5ChatHints(actions.composer, state.storedSessionId, profile, attachments.size, state.title)
                    if (isDesktop) reconnectBanner()
                    // A chat read from the device's copy says so, and how old it is, once the gateway is known to be away;
                    // while it's only being asked, the copy is replaced without a word.
                    var lastSavedAt by remember { mutableStateOf(0L) }
                    state.savedCopyAt?.let { lastSavedAt = it }
                    val showSaved = state.savedCopyAt != null && state.messages.isNotEmpty() && (state.historyError != null || !connected)
                    AnimatedVisibility(visible = showSaved, enter = fadeIn(), exit = fadeOut()) {
                        // Offline, the reconnect banner offers the retry; connected, the transcript itself failed to load.
                        SavedCopyLine(lastSavedAt, onRetry = if (connected) actions::retry else null, overTop)
                    }
                    AnimatedVisibility(visible = state.loadingOlder, enter = fadeIn(), exit = fadeOut()) {
                        UnderWayLine(stringResource(Res.string.chat_loading_older), overTop)
                    }
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = DOCK_WIDTH)
                        .fillMaxWidth()
                        .onSizeChanged { dockHeight = it.height }
                        // The Moon's surface goes dark by itself where the composer stands.
                        .then(if (wallpaper == null && !onMoon) Modifier.lunaDockGround() else Modifier)
                        // Half closed in table-top, the composer lies below the hinge and the chat above it.
                        .tableTopLift(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Dock(
                        hazeState = hazeState,
                        opaqueComposer = opaqueComposer,
                        onMoon = onMoon,
                        reconnectBanner = reconnectBanner.takeUnless { isDesktop },
                        reconnectingInBanner = !isDesktop && linkStatus != null,
                        actions = actions,
                        placeholder = placeholder,
                        state = state,
                        picker = picker,
                        connected = connected,
                        attachments = attachments,
                        attachmentError = attachmentError,
                        voiceChat = voiceChat,
                        dictation = dictation,
                        readAloud = readAloud,
                        suggestions = suggestions,
                        suggestedReply = suggestedReply,
                        mentions = mentions,
                        onMention = onMention,
                        refs = refs,
                        onRef = onRef,
                        notice = notice,
                        editing = editing != null,
                        editingQueued = editing != null && state.messages.any { it.key == editing && it is ChatMessage.User && it.queued },
                        comments = comments,
                        focusComment = focusComment,
                        onCommentFocused = { focusComment = null },
                        composerFocus = composerFocus,
                        composerFold = composerFold,
                        onComposerShrink = { composerShrink = it },
                        composerShown = composerShown,
                        onOpenModels = onOpenModels,
                        onAttach = onAttach,
                        onDictate = onDictate,
                        onVoiceChat = onVoiceChat,
                        onOpenControl = onOpenControl,
                        voiceFull = voiceFull,
                        onExpandVoice = { voiceFolded = false },
                        imagePaste = imagePaste,
                        onPasteFiles = { canAttach && keysEnabled && attachmentPicker?.pasteAttachments() == true },
                        miniPlayer = { MiniPlayer(mediaPlayer, clipRows, actions::mediaStarting, onNotice) },
                    )
                }
                // The pet sits on the composer's top edge, over the conversation rather than in the dock's height.
                if (sprite != null && LocalAppSettings.current.showPet && !state.needsAnswer) {
                    PetView(
                        sprite = sprite,
                        state = rememberPetState(state),
                        onClick = onOpenPets,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(
                            // At the composer's end, which keeps to the reading width in a wide window.
                            end = 28.dp + with(LocalDensity.current) { ((paneWidth.toDp() - READING_WIDTH) / 2).coerceAtLeast(0.dp) },
                        ).offset {
                            // That near its end the horizon has fallen some way already.
                            IntOffset(0, -(controlsInsetPx() - 10.dp.roundToPx()).coerceAtLeast(0))
                        },
                    )
                }
                // A video plays in a window over all of it, clear of the composer, while the chat goes on beneath.
                videoOverlay()
            }
        }
        AnimatedVisibility(visible = voiceFull, enter = fadeIn(), exit = fadeOut()) {
            val replyText = (state.messages.lastOrNull { it is ChatMessage.Assistant && it.text.isNotBlank() } as? ChatMessage.Assistant)?.text
            // Keyed on the text, so a streaming reply elsewhere in the list doesn't redo it every delta.
            val lastReply = remember(replyText) { replyText?.let(::speakableText)?.takeIf { it.isNotBlank() } }
            VoiceScreen(
                // Not while it fades out after the call ends, or a Back then would fold the next call.
                active = voiceFull,
                chatTitle = title,
                state = voiceChat,
                lastReply = lastReply,
                captions = voiceCaptions,
                onToggleCaptions = { voiceCaptions = !voiceCaptions },
                onMinimize = { voiceFolded = true },
                onSkip = actions::skipSpeech,
                onMute = actions::toggleVoiceMute,
                onEnd = actions::stopVoiceChat,
                onType = {
                    typeAfterVoice = true
                    actions.stopVoiceChat()
                },
                onSendNow = actions::sendVoiceNow,
                onRepeat = actions::repeatVoice,
                onCamera = voiceCamera,
                onHandoff = onHandoff,
                photos = voicePhotos,
                visuals = dev.hermeskotlin.ui.voice.rememberLiveCallVisuals(state.messages, voiceChat.calls3.startedAt),
                onWake = dev.hermeskotlin.ui.voice.LiveCallWakes::tap,
                onInputMode = actions::switchVoiceInputMode,
            )
        }
        // Files dragged over the chat: it says where they go before they're let go, as a desktop app does.
        AnimatedVisibility(visible = dropping && canAttach, enter = fadeIn(), exit = fadeOut()) { DropOverlay() }
    }
}

/** Over the chat while files are dragged onto it: the page goes dark but for the word that they'll be attached, and how many can be. */
@Composable
private fun DropOverlay() {
    Box(Modifier.fillMaxSize().background(Theme[colors][background].fade(0.92f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(horizontal = PageGutter),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(Res.string.chat_drop_title), style = Theme[typography][pageTitle], color = Theme[colors][textColor])
            Text(
                stringResource(Res.string.chat_drop_limits, OutgoingAttachment.MAX_COUNT, OutgoingAttachment.MAX_BYTES / 1_000_000),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
            )
        }
    }
}

/** Covers the panels and composer, padding and gaps included, with the page colour when [hazeState] is given. */
@Composable
private fun ComposerBackdrop(hazeState: HazeState?, content: @Composable ColumnScope.() -> Unit) {
    Box {
        if (hazeState != null) {
            Box(
                Modifier.matchParentSize().hazeSource(hazeState)
                    .background(Theme[colors][background].copy(alpha = 1f)),
            )
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
internal fun ColumnScope.RunningTaskCard(state: ChatState, connected: Boolean, actions: ChatActions) {
    // One place says what's happening: the current action, with the status text and plan folded beneath.
    AnimatedVisibility(
        visible = state.running,
        enter = expandVertically(tween(440), Alignment.Bottom) + fadeIn(tween(300)),
        exit = shrinkVertically(tween(350), Alignment.Bottom) + fadeOut(tween(220)),
    ) {
        ProgressPanel(
            step = currentStep(state),
            status = state.status,
            tool = state.runningTool(),
            todos = state.livePlan(),
            turnKey = runningTurnKey(state),
            turnStartedAtMillis = state.turnStartedAtMillis,
            onStop = actions::interrupt,
            // Not once it's over: the card fades out with the turn already ended.
            canStop = connected && state.running,
        )
    }
}

/**
 * What stands at the chat's foot: what is in the way, the task under way, and the composer or the agent's question. All of
 * it keeps to the words' measure but the composer, whose horizon reaches a little past them at each side.
 */
@Composable
private fun ColumnScope.Dock(
    hazeState: HazeState,
    opaqueComposer: Boolean,
    /** The Moon's surface lies under it, which the composer then draws no edge of its own on. */
    onMoon: Boolean,
    reconnectBanner: (@Composable () -> Unit)?,
    reconnectingInBanner: Boolean,
    actions: ChatActions,
    placeholder: String,
    state: ChatState,
    picker: ModelPickerState,
    connected: Boolean,
    attachments: List<OutgoingAttachment>,
    attachmentError: String?,
    voiceChat: VoiceChatState,
    dictation: DictationState,
    readAloud: ReadAloudState,
    suggestions: List<SlashSuggestion>,
    suggestedReply: SuggestedReply?,
    mentions: List<Bot>,
    onMention: (Bot) -> Unit,
    refs: List<RefChoice>,
    onRef: (RefChoice) -> Unit,
    notice: String?,
    editing: Boolean,
    /** The prompt being edited is still queued: its edit changes it where it waits, and can go mid-turn. */
    editingQueued: Boolean,
    comments: List<PendingComment>,
    focusComment: Long?,
    onCommentFocused: () -> Unit,
    composerFocus: FocusRequester,
    composerFold: ComposerFold,
    onComposerShrink: (Int) -> Unit,
    composerShown: Boolean,
    onOpenModels: () -> Unit,
    onAttach: () -> Unit,
    onDictate: () -> Unit,
    onVoiceChat: () -> Unit,
    /** Opens the goal and loops sheet from the strip above the composer. */
    onOpenControl: () -> Unit,
    /** The voice chat is open over the whole screen. */
    voiceFull: Boolean,
    onExpandVoice: () -> Unit,
    imagePaste: Modifier,
    /** A paste in the composer: true when it attached files, a picture or a long text (the desktop's). */
    onPasteFiles: () -> Boolean = { false },
    /** The audio clip playing, while its row is out of sight; right over the composer. */
    miniPlayer: @Composable () -> Unit = {},
) {
    val measure = Modifier.widthIn(max = READING_WIDTH)
    Column(measure) {
        (state.attachment as? Attachment.Failed)?.let {
            val label = attachmentProblemLabel(it.message)
            Banner(if (label != null) stringResource(label) else it.message, actionLabel = stringResource(Res.string.chat_retry), onAction = actions::retry)
        }
        state.error?.let { Banner(dev.hermeskotlin.ui.sessions.spendMessage(it), actionLabel = null, onAction = actions::dismissError) }
        state.notices.forEach { notice -> key(notice.key) { NoticeBanner(notice, actions::dismissNotice) } }
        // Turned away, not failed: the prompt is back in the composer, ready to go again. Once the composer is
        // emptied there's nothing to send, so the line can only be closed.
        state.refused?.let { refused ->
            val canResend = actions.composer.text.isNotBlank()
            Banner(
                "${refused.title}. ${refused.detail}",
                actionLabel = stringResource(Res.string.chat_send_again).takeIf { canResend },
                onAction = { if (canResend) actions.send(null) else actions.dismissError() },
                ink = Theme[colors][textColor],
            )
        }
        // Pull a chat open on another device to this one (chatextras4/PullHereViews.kt).
        dev.hermeskotlin.ui.chatextras4.ChatExtras4PullOffer(state, actions)
        // Replies sent to this chat from a notification while the gateway was out of reach (push5/Push5ReplyNotes.kt).
        dev.hermeskotlin.ui.push5.Push5ReplyNotes(state.storedSessionId)
        attachmentError?.let { Banner(it, actionLabel = null, onAction = actions::dismissAttachmentError) }
        voiceChat.error?.let { Banner(briefError(it), actionLabel = null, onAction = actions::dismissVoiceChatError) }
        // After a live call: its length, about what it cost and why it ended (LiveCallViews.kt).
        voiceChat.calls3.summary?.takeIf { voiceChat.phase == VoicePhase.Off }?.let { dev.hermeskotlin.ui.voice.LiveCallSummaryCard(it, actions::dismissVoiceChatError) }
        // "Ring me when it's done" under it (approvals3).
        voiceChat.calls3.summary?.takeIf { voiceChat.phase == VoicePhase.Off }?.let { dev.hermeskotlin.ui.approvals3.Approvals3RingMe(it) }
        dictation.error?.let { Banner(briefError(it), actionLabel = null, onAction = actions::dismissDictationError) }
        readAloud.error?.let { Banner(briefError(it), actionLabel = null, onAction = actions::dismissReadAloudError) }
        // A reply read aloud with the volume all but off says so; the voice chat's panel says it itself.
        if (voiceChat.phase == VoicePhase.Off) SpokenVolumeNotice()
        // Kept through the fade-out, so its words don't go before it does.
        var lastNotice by remember { mutableStateOf("") }
        if (notice != null) lastNotice = notice
        AnimatedVisibility(visible = notice != null) { NoticeLine(lastNotice) }
    }
    // Escape puts a desktop's open list away, as a menu's does, until the typing changes; the chat's own Escape
    // (stopping a task) waits for the next press.
    var dismissedAt by remember(composerShown) { mutableStateOf<String?>(null) }
    val typedNow = actions.composer.text.toString()
    val listsAway = dismissedAt != null && dismissedAt == typedNow
    if (dismissedAt != null && !listsAway) dismissedAt = null
    val slashShown = suggestions.isNotEmpty() && connected && !listsAway
    // The suggestion Up and Down have marked on the desktop, reset as the list changes with the typing. The `/`
    // list starts with none, so Enter still sends what's typed; the `@` lists start on the first, which Enter takes.
    val markedState = remember(composerShown, suggestions, mentions, refs) { mutableIntStateOf(-1) }
    var marked by markedState
    // The pointer marks the row it's on, on the desktop. One lambda per list, so a row's pointer handler, which
    // keeps the one it started with, writes the mark the list shows.
    val onMark: ((Int) -> Unit)? = if (isDesktop) remember(markedState) { { i: Int -> markedState.intValue = i } } else null
    if (composerShown) {
        // In the room the panels and the composer leave: on a short screen with the keyboard up it scrolls in less
        // height, rather than pressing the composer together.
        Column(measure.weight(1f, fill = false)) {
            AnimatedVisibility(visible = slashShown, enter = fadeIn(), exit = fadeOut()) {
                // Kept through the fade-out, so the list doesn't empty before it leaves.
                var shown by remember { mutableStateOf(suggestions) }
                if (suggestions.isNotEmpty()) shown = suggestions
                SlashSuggestions(shown, marked = marked, onPick = actions::pickSuggestion, onMark = onMark)
            }
        }
    }
    // On a solid backing the frosted panels show that behind them, never the conversation.
    val opaqueHaze = rememberHazeState().takeIf { opaqueComposer }
    val panelHaze = opaqueHaze ?: hazeState
    // One solid backing from the reconnect banner down to the composer, so no transcript shows between the panels.
    ComposerBackdrop(opaqueHaze) {
        Column(measure) {
            reconnectBanner?.invoke()
            // What fixes a link that's down: the local network, Tailscale, waking the PC, a certificate (reach/ReachHooks.kt).
            dev.hermeskotlin.ui.reach.ReachChatHelp()
            RunningTaskCard(state, connected, actions)
            if (!state.running) TodoPanel(state.todos.takeUnless { state.planDismissed }, state.todosLive, panelHaze, actions::dismissPlan)
            // The chat's automation sits here whether or not a turn runs: the goal works on its own between turns.
            SessionControlStrip(state.control.takeUnless { state.controlDismissed }, panelHaze, onOpenControl, actions::dismissControl)
            dev.hermeskotlin.ui.proactive.ProactiveRecapCard(state.messages.size)
            // Stalls, restarts, reclaims, warnings, process output, terminal reads, usage limits (GatewayEvents3Chat.kt).
            GevChatBanners(onStop = actions::interrupt, connected = connected)
            miniPlayer()
        }
        if (state.inputRequests.isNotEmpty()) {
            // The task's Stop is on the live task card above.
            Column(measure) {
                InputRequestPanel(
                    state.inputRequests, connected, onAnswer = actions::answer, onStop = null,
                    onEdit = { command -> actions.composer.setTextAndPlaceCursorAtEnd(command) },
                )
            }
        } else if (!state.connectionRequest?.installs.isNullOrEmpty()) {
            // Measure the composer first when a tall, read-only card shares a short screen.
            Box(measure.weight(1f, fill = false)) {
                key(actions, state.runtimeSessionId) {
                    ConnectionPanel(requireNotNull(state.connectionRequest), connected && state.runtimeSessionId != null, actions::answerConnection)
                }
            }
        } else {
            state.expiredApprovals.firstOrNull()?.let { card ->
                Box(measure.weight(1f, fill = false).verticalScrollWithBar()) {
                    ExpiredApprovalBanner(
                        card, connected && state.runtimeSessionId != null,
                        onDismiss = actions::dismissExpiredApproval, onConfirm = actions::saveApprovalRule,
                    )
                }
            }
        }
        if (!state.needsAnswer && voiceChat.phase != VoicePhase.Off) {
            // Full screen, the voice screen has these; the panel would only animate unseen beneath it.
            if (!voiceFull) {
                Column(measure) {
                    VoicePanel(
                        hazeState = panelHaze,
                        state = voiceChat,
                        onSkip = actions::skipSpeech,
                        onMute = actions::toggleVoiceMute,
                        onEnd = actions::stopVoiceChat,
                        onExpand = onExpandVoice,
                        onSendNow = actions::sendVoiceNow,
                        onRepeat = actions::repeatVoice,
                    )
                }
            }
        } else if (composerShown) {
            // In the room the rest leaves, like the `/` list. A card above that takes that room keeps all of it: a second
            // share would halve the card's even while there's nothing to list.
            val cardAbove = state.expiredApprovals.isNotEmpty() || !state.connectionRequest?.installs.isNullOrEmpty()
            Column(if (cardAbove) measure else measure.weight(1f, fill = false)) {
                AnimatedVisibility(visible = mentions.isNotEmpty() && suggestions.isEmpty() && !listsAway, enter = fadeIn(), exit = fadeOut()) {
                    var shown by remember { mutableStateOf(mentions) }
                    if (mentions.isNotEmpty()) shown = mentions
                    MentionSuggestions(
                        remember(shown) { shown.map { MentionChoice(it.label, it.handle, it) } },
                        onPick = { choice -> choice.bot?.let(onMention) },
                        marked = if (isDesktop) marked.coerceAtLeast(0) else -1,
                        onMark = onMark,
                    )
                }
                // `@file:` and `@folder:` references: the kinds while `@` is typed, then the gateway's files and folders.
                AnimatedVisibility(visible = refs.isNotEmpty() && suggestions.isEmpty() && !listsAway, enter = fadeIn(), exit = fadeOut()) {
                    var shown by remember { mutableStateOf(refs) }
                    if (refs.isNotEmpty()) shown = refs
                    val fileLabel = stringResource(Res.string.chat_ref_file)
                    val folderLabel = stringResource(Res.string.chat_ref_folder)
                    MentionSuggestions(
                        remember(shown, fileLabel, folderLabel) {
                            shown.map { ref ->
                                val label = when (ref.kind) {
                                    PathRefKind.File -> fileLabel
                                    PathRefKind.Folder -> folderLabel
                                    null -> ref.label
                                }
                                MentionChoice(label, ref.shown, null, ref.icon)
                            }
                        },
                        onPick = { choice -> shown.firstOrNull { it.shown == choice.handle }?.let(onRef) },
                        // While bots are listed too, the keys walk theirs: only one list shows a mark.
                        marked = if (isDesktop && mentions.isEmpty()) marked.coerceAtLeast(0) else -1,
                        onMark = onMark.takeIf { mentions.isEmpty() },
                    )
                }
            }
            Column(measure) {
                // Over an empty composer only: once the user types, their own words are the next message.
                val replyShown = suggestedReply != null && connected && !state.running && !editing && actions.composer.text.isEmpty()
                AnimatedVisibility(visible = replyShown, enter = fadeIn(), exit = fadeOut()) {
                    // Kept through the fade-out, so the line doesn't empty before it leaves.
                    var shown by remember { mutableStateOf(suggestedReply) }
                    if (suggestedReply != null) shown = suggestedReply
                    shown?.let { reply ->
                        SuggestedReplyChip(
                            reply.text,
                            onUse = { actions.useSuggestedReply(reply) },
                            onDismiss = actions::dismissSuggestedReply,
                        )
                    }
                }
                // Prompts written offline, waiting for the link (OutboxBanner.kt).
                OutboxBanner(actions as? ChatViewModel)
                if (!editing && connected && actions is ChatViewModel) RoutePreview86(actions, state, attachments.isNotEmpty(), onOpenModels)
                // A turn this chat runs in another Hermes process (ElsewhereTurnBanner.kt).
                ElsewhereTurnBanner()
                if (editing) {
                    Banner(
                        stringResource(if (editingQueued) Res.string.chat_editing_queued_banner else Res.string.chat_editing_banner),
                        actionLabel = stringResource(Res.string.common_cancel),
                        onAction = actions::cancelEdit,
                        ink = Theme[colors][textSecondary],
                    )
                }
                // The reply being read aloud: pause, 5 s back and on, speed, seek, the line read (VoiceOutput3Chat.kt).
                VoiceOutput3ChatStrip(actions, readAloud, state)
            }
            Composer(
                // A queued prompt's edit cuts nothing, so it isn't held for the turn's end as a rewind is.
                editing = editing && !editingQueued,
                editingQueued = editingQueued,
                plain = onMoon,
                reconnectingInBanner = reconnectingInBanner,
                actions = actions,
                placeholder = placeholder,
                state = state,
                picker = picker,
                connected = connected,
                attachments = attachments,
                dictation = dictation,
                comments = comments,
                focusComment = focusComment,
                onCommentFocused = onCommentFocused,
                focus = composerFocus,
                fold = composerFold,
                onShrink = onComposerShrink,
                onOpenModels = onOpenModels,
                onAttach = onAttach,
                onDictate = onDictate,
                onVoiceChat = onVoiceChat,
                imagePaste = imagePaste,
                onKey = { event ->
                    // A bot named so far comes before "A file" / "A folder", which any short @ word offers too.
                    val listed = when {
                        listsAway -> 0
                        slashShown -> suggestions.size
                        suggestions.isNotEmpty() -> 0
                        mentions.isNotEmpty() -> mentions.size
                        else -> refs.size
                    }
                    val step = suggestionStep(event)
                    val at = if (slashShown) marked else marked.coerceAtLeast(0)
                    when {
                        isPasteKey(event) -> !editing && onPasteFiles()
                        isDesktop && listed > 0 && event.key == Key.Escape && event.type == KeyEventType.KeyDown ->
                            true.also { dismissedAt = actions.composer.text.toString() }
                        listed > 0 && step != null -> true.also { marked = moveHighlight(marked, step, listed) }
                        !isPickKey(event) || listed == 0 -> false
                        // Enter takes a `/` suggestion only once one is marked; Tab takes the first too.
                        slashShown -> (marked in suggestions.indices || event.key == Key.Tab).also {
                            if (it) actions.pickSuggestion(suggestions[at.coerceIn(suggestions.indices)])
                        }
                        mentions.isNotEmpty() -> true.also { onMention(mentions[at.coerceIn(mentions.indices)]) }
                        else -> true.also { onRef(refs[at.coerceIn(refs.indices)]) }
                    }
                },
            )
        }
    }
}

@Composable
private fun ComposerNotice.text(): String = when (this) {
    is ComposerNotice.Said -> text
    ComposerNotice.PromptNotSent -> stringResource(Res.string.chat_notice_prompt_not_sent)
    ComposerNotice.CallNotStarted -> stringResource(Res.string.chat_notice_call_not_started)
    ComposerNotice.QueuedEditOvertaken -> stringResource(Res.string.chat_notice_queued_edit_overtaken)
    ComposerNotice.ImagePasteTimedOut -> stringResource(Res.string.android_attach_photo_failed)
    is ComposerNotice.TooManyAttachments -> stringResource(Res.string.chat_notice_too_many_files, max)
    is ComposerNotice.FileTooLarge -> stringResource(Res.string.chat_notice_file_too_large, name, megabytes)
}

/** How things stand, which is the colour a status line is said in. */
internal enum class StatusTone { Ok, Busy, Waiting, Trouble, Neutral }

/** The quiet line under a title. */
internal data class BarStatus(val text: String, val tone: StatusTone)

/** [BarStatus] before it's put into words: chosen in plain code, so a test can check the choice. */
internal data class ChatStatusPick(val text: Words, val tone: StatusTone)

/** The status line for a chat: the link first, then a question waiting, the agent at work, else where it runs. */
@Composable
internal fun chatStatus(state: ChatState, connected: Boolean, connectionLabel: String, place: String?): BarStatus =
    chatStatusPick(state, connected, connectionLabel, place).let { BarStatus(it.text.text(), it.tone) }

private val ChatState.needsAnswer: Boolean
    get() = inputRequests.isNotEmpty() || connectionRequest?.let { request ->
        request.sending == null && request.installs.any { it.actionable }
    } == true

/** [chatStatus]'s choice. */
internal fun chatStatusPick(state: ChatState, connected: Boolean, connectionLabel: String, place: String?): ChatStatusPick = when {
    !connected -> ChatStatusPick(Words.Said(connectionLabel), StatusTone.Trouble)
    state.attachment is Attachment.Attaching -> ChatStatusPick(Words.Of(Res.string.chat_screen_opening), StatusTone.Busy)
    state.needsAnswer -> ChatStatusPick(Words.Of(Res.string.moon_chat_waiting), StatusTone.Waiting)
    state.running -> {
        // Once every step is done the agent is wrapping up, not on a step.
        val plan = state.livePlan()
        val step = planStep(plan)
        // Only the delegation running now: a subagent whose end never arrived mustn't haunt later turns.
        val working = currentStep(state).team.count { it == SubagentStatus.Running }
        ChatStatusPick(
            when {
                plan != null && step != null -> Words.Of(Res.string.moon_chat_working_step, listOf(step, plan.total))
                working > 0 -> Words.Count(Res.plurals.moon_chat_working_subagents, working)
                else -> Words.Of(Res.string.chat_status_working)
            },
            StatusTone.Busy,
        )
    }
    else -> ChatStatusPick(wherePlace(place), StatusTone.Ok)
}

/** Where Hermes runs: "On Home server", or its own name, which needs no translation, where the gateway has none. */
private fun wherePlace(place: String?): Words = if (place != null) Words.Of(Res.string.moon_chat_place, listOf(place)) else Words.Said("Hermes")

/**
 * The line under a new chat's question, in the pieces a comma joins: where it will run, as which [profile] when it isn't
 * the usual one, and in which [project], or in none. Null [project] leaves that out, where there are no projects to be in.
 */
internal fun greetingPlace(place: String?, profile: String?, project: Words?): List<Words> = listOfNotNull(
    wherePlace(place),
    profile?.let { Words.Of(Res.string.moon_chat_profile, listOf(it)) },
    project,
)

/**
 * The chat's head: back to the chats, the chat's own world wearing its state, the title over one quiet line, and at the end
 * New chat and More, which holds all the rest. Nothing stands behind any of it. What scrolls under it fades into the
 * ground. A chat not begun has its question for a title: with none here, the head is its keys alone.
 */
@Composable
internal fun TopBar(
    title: String,
    titleFace: (@Composable () -> Unit)?,
    status: BarStatus?,
    onOpenSidebar: () -> Unit,
    onNewChat: (() -> Unit)?,
    onOpenMenu: ((Rect?) -> Unit)?,
    /** In place of New chat and More, e.g. a room's own keys. */
    trailing: (@Composable () -> Unit)? = null,
    /** What the way back says about the other chats. */
    sessionsBadge: SessionsBadge = SessionsBadge(),
    /** A long press on the way back: the next chat needing the user. */
    onNextChat: (() -> Unit)? = null,
    /** The name the chat's world is told by (its id), where there's no [titleFace]; null draws none. */
    world: String? = null,
    /** The state that world wears. */
    mark: WorldMark? = null,
    /** The model answering: the quiet line while nothing goes on that it should say instead. */
    model: String? = null,
    /** A tap on the title: the model picker, where the chat has one. */
    onTitleClick: (() -> Unit)? = null,
    onOpenThreadList: (() -> Unit)? = null,
    unreadThreads: Boolean = false,
) {
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    Row(
        // The outer glyphs, not the targets round them, stand on the page's margin.
        Modifier.fillMaxWidth().clearOfWindowControls().heightIn(min = if (isDesktop) 60.dp else 56.dp)
            .padding(start = if (isDesktop) 16.dp else 4.dp, end = if (isDesktop) 16.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatBackKey(sessionsBadge, onClick = onOpenSidebar, onNext = onNextChat)
        val changeModel = stringResource(Res.string.chat_change_model)
        val line = barSubtitle(status, model)
        // With neither a title nor a line there is nothing here to tap.
        val titleTap = if (onTitleClick == null || title.isBlank() && line == null) Modifier else Modifier
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(onClickLabel = changeModel, role = Role.Button, onClick = onTitleClick)
        Row(
            Modifier.weight(1f).heightIn(min = MinTouchTarget).then(titleTap).padding(start = if (isDesktop) 8.dp else 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            when {
                titleFace != null -> titleFace()
                world != null && barShowsMoon(windowWidth) -> World(world, size = 30.dp, mark = mark)
            }
            Column(Modifier.weight(1f, fill = false)) {
                if (title.isNotBlank()) Text(
                    title,
                    style = Theme[typography][label].copy(
                        fontSize = if (isDesktop) 15.sp else 16.5.sp,
                        lineHeight = if (isDesktop) 19.sp else 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Theme[colors][textColor],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (line != null) StatusLine(line)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(if (isDesktop) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            if (trailing != null) {
                trailing()
            } else {
                if (onNewChat != null) BarButton(Glyphs.SquarePen, stringResource(Res.string.chat_new_chat), onClick = onNewChat, keys = "Ctrl+N")
                ChatMoreKey(onOpenMenu, onOpenThreadList, unreadThreads)
            }
        }
    }
}

/**
 * The line under the title: what goes on, or the model while nothing does. Where the model isn't known, a phone says where
 * Hermes runs.
 */
internal fun barSubtitle(status: BarStatus?, model: String?): BarStatus? {
    val shown = status?.takeIf { it.text.isNotBlank() }
    return when {
        shown != null && shown.tone != StatusTone.Ok -> shown
        model != null -> BarStatus(model, StatusTone.Neutral)
        else -> shown?.takeUnless { isDesktop }
    }
}

/** One quiet line under a title. Its colour tells work (earthshine), a wait for the user (an eclipse's copper) and trouble. */
@Composable
internal fun StatusLine(status: BarStatus) {
    Text(
        status.text,
        style = Theme[typography][caption].copy(fontSize = 13.5.sp, lineHeight = 17.sp),
        color = Theme[colors][when (status.tone) {
            StatusTone.Busy -> earthshine
            StatusTone.Waiting -> eclipse
            StatusTone.Trouble -> danger
            StatusTone.Ok, StatusTone.Neutral -> textTertiary
        }],
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** One of a head's keys: the bare glyph in the middle of its target, named in a tooltip under a mouse. */
@Composable
internal fun BarButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = Theme[colors][textSecondary],
    /** The keys that do the same, named in the tooltip ("Ctrl+N"). */
    keys: String? = null,
    modifier: Modifier = Modifier,
) {
    val button = @Composable {
        UnstyledButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier
                .size(MinTouchTarget)
                .handCursor(enabled)
                .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                .alpha(if (enabled) 1f else 0.35f),
            indication = rememberHoverIndication(Theme[colors][textColor]),
        ) {
            UnstyledIcon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(if (isDesktop) 20.dp else 22.dp))
        }
    }
    // With a mouse, the icon's name shows on a rest over it.
    if (isDesktop) Tooltip(if (keys != null) "$contentDescription (${keysLabel(keys)})" else contentDescription) { button() } else button()
}

/**
 * A chat not begun: the question in the serif, where it will run, and the ways to begin other than typing. It scrolls where
 * the window is too short for it. [onHeight] says how tall its words are, so that the Moon comes up under them.
 */
@Composable
private fun Greeting(
    onAttach: () -> Unit,
    onDictate: () -> Unit,
    onVoiceChat: () -> Unit,
    connected: Boolean,
    dictation: DictationState,
    canAttach: Boolean,
    place: String?,
    profile: String?,
    /** Where the new chat can start instead, picked on it; null while it can't move (it has begun, or is a bot's). */
    places: GreetingPlaces?,
    /** The folder the new chat starts in; null: no project. */
    cwd: String?,
    onHeight: (Int) -> Unit,
) {
    val roomy = roomyWindow()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScrollWithBar()
            // As tall as its words, not as the page it scrolls in: that is what the Moon keeps clear of.
            .wrapContentHeight(Alignment.Top)
            .onSizeChanged { onHeight(it.height) }
            .padding(top = if (roomy) 26.dp else 6.dp, bottom = 24.dp),
    ) {
        Text(
            stringResource(Res.string.moon_chat_question),
            // A cover screen keeps room for the ways to begin.
            style = (if (roomy) Theme[typography][display].atMost(60.dp) else Theme[typography][title]).copy(lineBreak = LineBreak.Heading),
            color = Theme[colors][textColor],
            modifier = Modifier.padding(horizontal = PageGutter).semantics { heading() },
        )
        PlaceKey(places, cwd, place, profile)
        Column(Modifier.padding(top = if (roomy) 16.dp else 4.dp, bottom = 14.dp)) {
            BeginRow(Glyphs.Paperclip, stringResource(Res.string.chat_add_files), onClick = onAttach, enabled = canAttach)
            // Tracks the composer's mic: while recording the same tap finishes it.
            if (showMic(dictation)) {
                BeginRow(
                    if (dictation.recording) Glyphs.Square else Glyphs.Mic,
                    stringResource(dictateLabel(dictation)),
                    onClick = onDictate,
                    enabled = connected && !dictation.transcribing,
                )
            }
            if (hasSpeechPlayback) BeginRow(Glyphs.AudioLines, stringResource(Res.string.moon_chat_talk), onClick = onVoiceChat, enabled = connected)
        }
        dev.hermeskotlin.ui.chats3.LocalChatFrameTop.current?.invoke()
    }
}

/**
 * Where the new chat will run, in one quiet line under the question: the gateway, the profile when it isn't the usual one,
 * the project. Where there is another of any of them to go to, the line opens them all, each kind under its name; picking a
 * profile or a gateway starts a new chat there.
 */
@Composable
private fun PlaceKey(places: GreetingPlaces?, cwd: String?, place: String?, profile: String?) {
    // A chat already set to start in a folder names it even while the projects are still loading (or couldn't be), so a
    // send never goes somewhere the screen didn't say.
    val inProjects = places != null && (places.hasProjects || cwd != null)
    val homeName = stringResource(Res.string.chat_greeting_home)
    val project = when {
        places == null || !inProjects -> null
        cwd == null -> Words.Of(Res.string.moon_chat_no_project)
        else -> Words.Of(Res.string.moon_chat_in_project, listOf(greetingProjectLabel(places.projects, cwd, homeName)))
    }
    val words = greetingPlace(place, profile, project).map { it.text() }.joinToString(", ")
    val style = Theme[typography][bodySmall]
    val ink = Theme[colors][textSecondary]
    if (places == null || !(inProjects || places.hasPlaces)) {
        Text(words, style = style, color = ink, modifier = Modifier.padding(horizontal = PageGutter, vertical = 10.dp))
        return
    }
    var open by remember { mutableStateOf(false) }
    val choose = stringResource(if (inProjects) Res.string.chat_greeting_choose_project else Res.string.chat_greeting_choose_place)
    val menuState = stringResource(if (open) Res.string.sessions_expanded else Res.string.sessions_collapsed)
    // The padding stands round the menu, which would hang from the page's side with it inside.
    Box(Modifier.padding(horizontal = PageGutter - PLACE_AIR)) {
        DropdownMenu(
            expanded = open,
            onExpandedChange = { open = it },
            alignment = AnchorAlignment.Start,
            maxHeight = PROJECT_MENU_MAX_HEIGHT,
            items = {
                if (inProjects) {
                    val home = places.projects.firstOrNull { it.isNoProject }
                    MenuHeading(stringResource(Res.string.gwa3_area_projects))
                    MenuChoice(home?.label ?: homeName, Glyphs.House, selected = cwd == null, onClick = { places.onProject(null) }, count = home?.sessionCount)
                    places.projects.forEach { choice ->
                        val folder = choice.path?.takeIf { !choice.isNoProject } ?: return@forEach
                        MenuChoice(
                            choice.label,
                            projectIcon(choice),
                            selected = cwd != null && samePath(folder, cwd),
                            onClick = { places.onProject(folder) },
                            count = choice.sessionCount,
                        )
                    }
                }
                if (places.profiles.size > 1) {
                    MenuHeading(stringResource(Res.string.sessions_profiles))
                    places.profiles.forEach { choice ->
                        val picked = choice.name == places.profile
                        MenuChoice(choice.label, Glyphs.CircleUser, selected = picked, onClick = { if (!picked) places.onProfile(choice) })
                    }
                }
                if (places.gateways.size > 1) {
                    MenuHeading(stringResource(Res.string.gateways_title))
                    places.gateways.forEach { choice ->
                        val picked = choice.url == places.gateway
                        MenuChoice(choice.label, Glyphs.Server, selected = picked, onClick = { if (!picked) places.onGateway(choice) })
                    }
                }
            },
        ) {
            Row(
                Modifier
                    // It reads as a line under the question, and a finger still has all of its height.
                    .lunaReachOver((MinTouchTarget - 40.dp).coerceAtLeast(0.dp) / 2)
                    .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                    .handCursor()
                    .clickable(
                        interactionSource = null,
                        indication = rememberHoverIndication(Theme[colors][textColor]),
                        role = Role.DropdownList,
                        onClickLabel = choose,
                    ) { open = !open }
                    .semantics { stateDescription = menuState }
                    .heightIn(min = MinTouchTarget)
                    .padding(horizontal = PLACE_AIR, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(words, style = style, color = ink, modifier = Modifier.weight(1f, fill = false))
                UnstyledIcon(if (open) Glyphs.ChevronUp else Glyphs.ChevronDown, contentDescription = null, tint = ink, modifier = Modifier.size(13.dp))
            }
        }
    }
}

/** The room beside [PlaceKey]'s words that lights with them under a mouse. */
private val PLACE_AIR = 8.dp

/** One of the ways to begin a chat other than typing: a mark and its words on the page itself. */
@Composable
private fun BeginRow(icon: ImageVector, words: String, onClick: () -> Unit, enabled: Boolean) {
    val ink = Theme[colors][textSecondary]
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .padding(horizontal = PageCardSide)
            .then(if (LocalDesktopLayout.current) Modifier else Modifier.fillMaxWidth())
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor(enabled)
            .navPressTint(interaction, ink)
            .clickable(
                interactionSource = interaction,
                indication = rememberHoverIndication(Theme[colors][textColor]),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = PageGutter - PageCardSide, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(icon, ink, size = TintedIconSize.Medium)
        Text(words, style = Theme[typography][body].copy(fontSize = 16.5.sp), color = ink)
    }
}

/**
 * The Moon behind a chat not begun, coming up under its words from [top] on; null while there is no room for it. On true
 * black it is the Moon's own [surface], as one flies low over it, which goes dark where the composer stands. That picture
 * has a black sky, so by day, and on a grey night, the round Moon rises behind the composer instead. It is measured by the
 * page's height without the keyboard, and stays where it is when that comes up.
 */
@Composable
private fun NewChatMoon(top: Int?, surface: Boolean, pageHeight: () -> Int, dockHeight: () -> Int) {
    // Kept while it fades out, so that it doesn't leap first.
    var last by remember { mutableIntStateOf(0) }
    if (top != null) last = top
    AnimatedVisibility(top != null, Modifier.fillMaxSize(), enter = fadeIn(tween(600)), exit = fadeOut(tween(300))) {
        val from = with(LocalDensity.current) { last.toDp() }
        if (surface) {
            val ground = Theme[colors][background]
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    val foot = size.height - dockHeight()
                    val start = foot - 146.dp.toPx()
                    val dark = Brush.verticalGradient(
                        0f to ground.copy(alpha = 0f), 0.67f to ground.fade(0.87f), 1f to ground,
                        startY = start, endY = foot + 30.dp.toPx(),
                    )
                    drawRect(dark, topLeft = Offset(0f, start), size = Size(size.width, (size.height - start).coerceAtLeast(0f)))
                },
            ) {
                LunarLimb(
                    Modifier
                        .fillMaxWidth()
                        .offset(y = from)
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .height(with(LocalDensity.current) { (pageHeight() - last).coerceAtLeast(0).toDp() }),
                    // A little left of its middle, where the light falls on it.
                    alignment = BiasAlignment(-0.46f, -1f),
                )
            }
        } else {
            RealMoon(
                NEW_CHAT_MOON,
                Modifier.fillMaxWidth().offset(y = from + 24.dp).wrapContentSize(Alignment.TopCenter, unbounded = true),
                phase = RISING_MOON,
            )
        }
    }
}

/** How far down a new chat's page the Moon comes up, and the least of it worth showing. */
private const val MOON_FROM = 0.515f
private val MOON_LEAST = 260.dp

/** The round Moon: wider than a phone, so that it fills the page's foot from side to side, and near full, as on the menu. */
private val NEW_CHAT_MOON = 520.dp
private val RISING_MOON = MoonPhase.ofAge(11.4)

/**
 * Where the Moon comes up on a new chat's page [height] tall: a little below its middle, or right under its [words] where
 * they reach further. Null where less than [least] of it would show.
 */
internal fun newChatMoonTop(height: Int, words: Int, least: Int): Int? =
    maxOf((height * MOON_FROM).roundToInt(), words).takeIf { height - it >= least }

/** How wide the conversation and what is said over the composer are at most: lines longer than this get hard to read. */
internal val READING_WIDTH = 728.dp

/** How wide the composer's horizon is in a wide window: the words' measure, and the curve's fall beyond it at each side. */
internal val DOCK_WIDTH = READING_WIDTH + 32.dp

/** The pointer moving onto a list's row [index] marks it, so the keys and the pointer share one highlight. */
private fun Modifier.marksOnHover(index: Int, onMark: ((Int) -> Unit)?): Modifier =
    if (onMark == null) this else pointerInput(index, onMark) {
        awaitPointerEventScope {
            while (true) if (awaitPointerEvent().type == PointerEventType.Enter) onMark(index)
        }
    }

/** The app's mark: the summit at dawn in a rounded square, as on the launcher, with its glow under it unless it's small. */
@Composable
internal fun AppMark(size: Dp, glow: Boolean = true) {
    val shape = RoundedCornerShape(size * 0.29f)
    val frame = Modifier
        .size(size)
        .then(if (glow) Modifier.glow(shape, bubbleGlow(LunaMarkGlow)) else Modifier)
        .clip(shape)
    // The user's own picture stands in for the summit when one is chosen (Settings › Appearance).
    if (!dev.hermeskotlin.ui.ChosenAppMark(frame)) Image(LunaMark, contentDescription = null, modifier = frame)
}

/** What a new chat's row to dictate says for [state]. */
internal fun dictateLabel(state: DictationState): StringResource = when {
    state.transcribing -> Res.string.chat_transcribing
    state.recording -> Res.string.chat_finish_dictating
    else -> Res.string.chat_dictate
}

/** Hermes Desktop's composer lines (`composer.newSessionPlaceholders` / `followUpPlaceholders`). */
private val NEW_CHAT_PROMPTS = listOf(
    Res.string.chat_prompt_new_1,
    Res.string.chat_prompt_new_2,
    Res.string.chat_prompt_new_3,
    Res.string.chat_prompt_new_4,
    Res.string.chat_prompt_new_5,
    Res.string.chat_prompt_new_6,
    Res.string.chat_prompt_new_7,
)

private val FOLLOW_UP_PROMPTS = listOf(
    Res.string.chat_prompt_follow_1,
    Res.string.chat_prompt_follow_2,
    Res.string.chat_prompt_follow_3,
    Res.string.chat_prompt_follow_4,
    Res.string.chat_prompt_follow_5,
    Res.string.chat_prompt_follow_6,
    Res.string.chat_prompt_follow_7,
)

/** Where the list opens: the end, following, or where a reader scrolled away from it last stood, by message. */
internal data class ListPlace(val index: Int, val offset: Int, val pinned: Boolean)

internal fun openingPlace(messages: List<ChatMessage>, saved: TranscriptViewport?): ListPlace {
    val at = saved?.takeIf { !it.pinned }?.firstKey?.let { key -> messages.indexOfFirst { it.key == key } } ?: -1
    // A message no longer loaded (the chat started over from its newest page) leaves nothing to come back to.
    return if (at >= 0) ListPlace(at, saved!!.firstOffset.coerceAtLeast(0), pinned = false)
    else ListPlace(messages.lastIndex.coerceAtLeast(0), LIST_END, pinned = true)
}

internal fun List<ChatMessage>.lastReplyKey(): String? = lastOrNull {
    it is ChatMessage.Assistant && (it.text.isNotBlank() || it.commentary.isNotEmpty())
}?.key

/**
 * Whether row [index] of [messages] is a prompt that opens an exchange, which stands clear of what's above it so the
 * chat reads as questions with their answers rather than as one even column. Prompts sent one after another stay
 * together. The first row counts as one, so it doesn't move when an older page loads above it.
 */
internal fun opensExchange(messages: List<ChatMessage>, index: Int): Boolean {
    val prompt = messages.getOrNull(index) as? ChatMessage.User ?: return false
    return !prompt.hidden && messages.getOrNull(index - 1) !is ChatMessage.User
}

/** The room over a prompt that [opensExchange], on top of the gap between any two rows: together, a line of the prompt. */
private val EXCHANGE_GAP = 14.dp

@Composable
private fun TranscriptViewportHost(
    collapse: TranscriptCollapseState,
    clipRows: ClipRows,
    controlsInsetPx: () -> Int,
    content: @Composable () -> Unit,
) {
    // Folding can move the dock without moving the list. Observe both inputs to the readable bounds.
    var bounds by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(collapse, clipRows, controlsInsetPx) {
        snapshotFlow {
            bounds?.let { Rect(it.left, it.top, it.right, (it.bottom - controlsInsetPx()).coerceAtLeast(it.top)) }
        }.filterNotNull().collect { viewport ->
            collapse.viewport = viewport
            clipRows.viewport = viewport
        }
    }
    TranscriptCollapseHost(
        modifier = Modifier.onGloballyPositioned { bounds = Rect(it.positionInWindow(), it.size.toSize()) },
        bottomInset = with(LocalDensity.current) { controlsInsetPx().toDp() },
        state = collapse,
        content = content,
    )
}

@Composable
internal fun Messages(
    messages: List<ChatMessage>,
    transcript: List<ChatMessage>,
    conversationKey: Any?,
    savedViewport: () -> TranscriptViewport?,
    onSaveViewport: ((TranscriptViewport) -> Unit)?,
    /** The conversation goes back further than [messages]; nearing the top loads the page before. */
    olderMessages: Boolean,
    loadingOlder: Boolean,
    /** Replaced by current history when the gateway answers; its unread position is provisional. */
    savedCopy: Boolean,
    bottomInset: Dp,
    /** How tall the bar floating over the list's top stands: the list starts below it and fades out under it. */
    topInset: Dp = 0.dp,
    /** The live dock height in pixels, read by the controls rather than the message list. */
    controlsInsetPx: () -> Int,
    controlHaze: HazeState?,
    /** Folds the composer by how near the reader is to the end. */
    fold: ComposerFold,
    /** The chat's audio rows: told where the list can be read, and asked to bring one back. */
    clipRows: ClipRows,
    actions: ChatActions,
    connected: Boolean,
    canChange: Boolean,
    canReact: Boolean,
    editing: String?,
    canReply: Boolean,
    /** The queued admissions the gateway offers to replace ([ChatState.replaceableAdmissions]). */
    replaceable: Set<String> = emptySet(),
    /** How far the chat had been read when it was opened (epoch seconds); later messages are marked new. */
    readUpTo: Double? = null,
    onReadLatest: (() -> Unit)? = null,
    /** A thread link can arrive after its answer is already on screen. */
    unreadAnswer: Long? = null,
    /** The reply being read aloud, by its key. */
    reading: String? = null,
    /** The reply being read is held where it is. */
    readingPaused: Boolean = false,
    /** Replies offer Read aloud. */
    canReadAloud: Boolean = true,
    /** The message Find in chat is on, by its key, which stands on a ground of its own. */
    found: String? = null,
    /** The words Find in chat looks for, marked in every message while it is open (projects5 B5-5). */
    findWords: String? = null,
    gatewayCards: List<AgentScreens.GatewayCard> = emptyList(),
    onOpenReplyThread: ((Long) -> Unit)? = null,
    replyThreads: BotReplyThreads? = null,
    runningThreadReplyKey: String? = null,
    replyThreadCount: (Long) -> Int = { 0 },
    showLiveTools: Boolean = true,
) {
    var confirm by remember { mutableStateOf<Pair<MessageChange, String>?>(null) }
    val lastPrompt = (transcript.lastOrNull { it is ChatMessage.User } as? ChatMessage.User)?.takeUnless { it.hidden }?.key
    val lastReply = remember(transcript) { transcript.lastReplyKey() }
    val faces = LocalBotFaces.current
    val partners = remember(messages, faces) { messages.map { exchangePartner(it, faces) } }
    // The rewind rules read only the messages; a queued edit, the admissions the gateway can replace too.
    val chat = remember(transcript, replaceable) { ChatState(messages = transcript, replaceableAdmissions = replaceable) }
    ConfirmChange(confirm, canChange, lastPrompt, chat, actions, onDismiss = { confirm = null })
    // Edit and branch only show while the chat can change; each asks before it does anything.
    fun ask(change: MessageChange, key: String): (() -> Unit)? = if (canChange) ({ confirm = change to key }) else null
    // A rewind asks only when it throws away more than the exchange it redoes.
    fun rewind(change: MessageChange, promptKey: String, key: String, run: () -> Unit): (() -> Unit)? = when {
        !canChange -> null
        chat.discardedAfter(promptKey) > 0 -> ({ confirm = change to key })
        else -> run
    }
    // Laid out top-down and opened at the end. A list holds its place by the top of what's on screen, so a reply
    // growing below the lines being read leaves them where they are; following the bottom is done here instead.
    // Back on screen after the list was taken down (the screen rebuilt on waking, or a spinner in its place), it
    // comes back to where the reader was, and doesn't open again at the end or the "New messages" line.
    // Not when the message the reader was on is gone: the list opens afresh then, "New messages" line and all.
    val saved = remember { savedViewport()?.takeIf { it.pinned || !openingPlace(messages, it).pinned } }
    val opening = remember { openingPlace(messages, saved) }
    // Not saved with the screen: the view model has where the reader was, by message, which outlasts rows loaded
    // or replaced meanwhile where an index would not.
    val listState = remember { LazyListState(opening.index, opening.offset) }
    val collapse = remember { TranscriptCollapseState() }
    // What the opening had worked out holds for the same read position (and the same saved copy or not) only.
    fun restored(sameCopy: Boolean) = saved?.takeIf { it.readUpTo == readUpTo && (!sameCopy || it.savedCopy == savedCopy) }
    val scope = rememberCoroutineScope()
    val newest = messages.lastOrNull()
    val awayFromBottom by remember { derivedStateOf { listState.layoutInfo.hiddenBelow() > 600 } }
    // Following while the reader sits right at the end; where they drag to decides whether it carries on.
    var pinned by remember { mutableStateOf(opening.pinned) }
    val previews = remember { saved?.previews ?: mutableMapOf() }
    val showPreviews = LocalAppSettings.current.showLinkPreviews
    LaunchedEffect(messages, showPreviews) {
        if (!showPreviews) previews.clear()
        else if (previews.isNotEmpty()) previews.keys.retainAll(messages.mapTo(HashSet()) { it.key })
    }
    var readerNavigated by remember(readUpTo) { mutableStateOf(restored(sameCopy = false)?.readerNavigated ?: false) }
    dev.hermeskotlin.ui.composer3.Composer3ListHook(listState) { pinned = false; readerNavigated = true; collapse.navigated() }
    // Once the user sends from here, what follows is their own conversation, not news to mark or jump to.
    var unreadSettled by remember(readUpTo) { mutableStateOf(restored(sameCopy = false)?.unreadSettled ?: false) }
    // The opening jump is done; only then may reaching the end mark the chat read. A saved copy giving way to
    // current history looks for the unread line again, so it waits for that too.
    var positioned by remember(readUpTo, savedCopy) {
        mutableStateOf(restored(sameCopy = true)?.positioned ?: (readUpTo == null || unreadSettled))
    }
    val oldest = messages.firstOrNull()?.key
    var previousOldest by remember { mutableStateOf(oldest) }
    SideEffect {
        // A short newest page can fit in the viewport. Adding rows above it changes the bottom-aligned
        // layout before the follow effect can react, so carry the bottom anchor into the new layout.
        if (oldest.isOlderThan(previousOldest) && pinned && !listState.isScrollInProgress) {
            listState.requestScrollToItem(messages.lastIndex, LIST_END)
        }
        previousOldest = oldest
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo }.collect { info ->
            when (followStep(pinned, info.hiddenBelow(), listState.isScrollInProgress)) {
                FollowStep.Unpin -> pinned = false
                FollowStep.Pin -> pinned = true
                FollowStep.ScrollToEnd -> try {
                    listState.scrollToItem(info.totalItemsCount - 1, LIST_END)
                } catch (_: IllegalArgumentException) {
                    // Read while a dialog was measuring (the phone's reply-thread page): scroll on the next frame.
                    androidx.compose.runtime.withFrameNanos { }
                    listState.scrollToItem(info.totalItemsCount - 1, LIST_END)
                }
                FollowStep.None -> Unit
            }
        }
    }
    var timelineAnchor by remember { mutableStateOf<String?>(null) }
    val currentMessages by rememberUpdatedState(messages)
    // The composer folds by how near the end the list stands; scrolling back up lets go of one opened by a tap.
    DisposableEffect(listState, fold, readUpTo) {
        fold.list = listState
        fold.onNavigate = { timelineAnchor = null; readerNavigated = true; collapse.navigated() }
        fold.timelineJump = { key ->
            val index = if (key == null) currentMessages.lastIndex else currentMessages.indexOfFirst { it.key == key }
            if (index >= 0) {
                fold.onNavigate()
                pinned = key == null
                timelineAnchor = key
                listState.requestScrollToItem(index, if (pinned) LIST_END else 0)
            }
        }
        onDispose {
            fold.timelineJump = {}
            fold.list = null
            fold.onNavigate = {}
            fold.heldOpen = false
        }
    }
    DisposableEffect(listState, clipRows) {
        clipRows.scrollState = listState
        onDispose {
            if (clipRows.scrollState === listState) {
                clipRows.scrollState = null
                clipRows.viewport = null
            }
        }
    }
    LaunchedEffect(listState, clipRows) {
        try {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.key.toString() }.toSet() }
                .collect { clipRows.visibleMessages = it.takeIf { keys -> keys.isNotEmpty() } }
        } finally {
            clipRows.visibleMessages = null
        }
    }
    LaunchedEffect(fold) { snapshotFlow { pinned }.collect { fold.following = it } }
    // Nearing the top loads the page before. It goes in above, keyed, so the list keeps what's on screen in place.
    val nearTop by remember { derivedStateOf { listState.firstVisibleItemIndex <= OLDER_PAGE_LEAD } }
    // Landing on the first loaded mark isn't a request to backfill. Resume normal paging on reader input.
    LaunchedEffect(nearTop, olderMessages, loadingOlder, messages.size, timelineAnchor) {
        if (nearTop && olderMessages && !loadingOlder && timelineAnchor == null) actions.loadOlder()
    }
    val readBackTravel = with(LocalDensity.current) { READ_BACK_TRAVEL.toPx() }
    val readBack = remember(readBackTravel, fold) { ReadBackDetector(readBackTravel) { fold.heldOpen = false } }
    // A prompt just sent here is always shown, wherever the reader was. One sent elsewhere, or a stored one coming
    // in with history, only pulls a reader who hasn't moved.
    // The newest message when the list came back where the reader was: it isn't news, so it pulls no one.
    val newestWhenRestored = remember { newest?.key.takeIf { !opening.pinned } }
    LaunchedEffect(newest?.key) {
        // A fast submit can acknowledge the local prompt before the screen ever draws it pending.
        val sentHere = newest is ChatMessage.User && (newest.pending || newest.key.startsWith("local-"))
        if (sentHere) {
            unreadSettled = true
            positioned = true
        }
        if (newest is ChatMessage.User && (sentHere || (!readerNavigated && newest.key != newestWhenRestored))) {
            pinned = true
            listState.scrollToItem(messages.lastIndex, LIST_END)
        }
    }
    // How much reply the bottom holds; more of it arriving while the reader is away from the end is new to them.
    val tail = messages.replyMark()
    var replySeen by remember { mutableStateOf(ReplySeen(oldest, tail)) }
    var previousReplyMessages by remember { mutableStateOf(messages) }
    LaunchedEffect(awayFromBottom, messages) {
        val arrivedWithPage = oldest.isOlderThan(replySeen.oldest) &&
            messages.replyArrivedWithPage(previousReplyMessages, replySeen.mark)
        val onlyDismissedCards = messages.onlyDismissedSideCardsFrom(previousReplyMessages)
        replySeen = replySeen.next(awayFromBottom, oldest, tail, arrivedWithPage, onlyDismissedCards)
        previousReplyMessages = messages
    }
    val newBelow = awayFromBottom && replySeen.new
    // Where the messages that came since the chat was last read begin. It stays put for the rest of this visit,
    // so reading on doesn't move or remove it under the reader; the next visit starts from the new last look.
    // Older pages load first while every loaded message is still new.
    // A saved copy may omit older unread messages or contain rows the gateway no longer serves.
    // Discover the boundary again against current history, without pulling a reader who has taken over.
    var unreadFrom by remember(readUpTo, savedCopy) { mutableStateOf(restored(sameCopy = true)?.unreadFrom) }
    var unreadPagesLoaded by remember(readUpTo, savedCopy) { mutableStateOf(restored(sameCopy = true)?.unreadPagesLoaded ?: 0) }
    // The oldest message when a page was last asked for: a reply streaming in reruns this before the page loads.
    var unreadPageAskedAt by remember(readUpTo, savedCopy) { mutableStateOf<String?>(null) }
    // Kept as the list leaves the screen. Read through the latest composition: the values above are replaced, not
    // changed, when the read position or the saved copy changes.
    val viewport by rememberUpdatedState {
        TranscriptViewport(
            conversationKey = conversationKey,
            firstKey = messages.getOrNull(listState.firstVisibleItemIndex)?.key,
            firstOffset = listState.firstVisibleItemScrollOffset,
            pinned = pinned,
            readUpTo = readUpTo,
            savedCopy = savedCopy,
            readerNavigated = readerNavigated,
            unreadSettled = unreadSettled,
            positioned = positioned,
            unreadFrom = unreadFrom,
            unreadPagesLoaded = unreadPagesLoaded,
            previews = previews,
        )
    }
    val saveViewport by rememberUpdatedState(onSaveViewport)
    DisposableEffect(listState) { onDispose { saveViewport?.invoke(viewport()) } }
    LaunchedEffect(readUpTo, messages, olderMessages, loadingOlder, savedCopy) {
        if (readUpTo == null || unreadFrom != null || unreadSettled) return@LaunchedEffect
        if (messages.any { it is ChatMessage.User && it.pending }) {
            unreadSettled = true
            positioned = true
            return@LaunchedEffect
        }
        if (loadingOlder) return@LaunchedEffect
        val key = when (val step = unreadLineStep(messages, readUpTo, olderMessages, unreadPagesLoaded)) {
            UnreadLineStep.LoadOlder -> {
                val oldest = messages.firstOrNull()?.key
                if (oldest != unreadPageAskedAt) {
                    unreadPageAskedAt = oldest
                    unreadPagesLoaded++
                    actions.loadOlder()
                }
                return@LaunchedEffect
            }
            UnreadLineStep.None -> {
                if (!savedCopy) unreadSettled = true
                if (!readerNavigated && messages.isNotEmpty()) {
                    pinned = true
                    listState.scrollToItem(messages.lastIndex, LIST_END)
                }
                positioned = true
                return@LaunchedEffect
            }
            is UnreadLineStep.Above -> step.key
        }
        unreadFrom = key
        val index = messages.indexOfFirst { it.key == key }
        if (index >= 0 && !readerNavigated) {
            // Opened at the line instead of the end, so reading starts where it was left.
            pinned = false
            listState.scrollToItem(index)
        }
        positioned = true
    }
    val readLatest by rememberUpdatedState(onReadLatest)
    val renderedEnd by rememberUpdatedState(messages.size to newest?.key)
    // Asked again whenever the messages change, not just the tail: a page loaded above, or a row redrawn, can turn
    // down an ask made while the rendered list and the chat's differed for a frame.
    LaunchedEffect(listState, positioned, onReadLatest != null, messages, unreadAnswer) {
        if (!positioned || onReadLatest == null) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()
            val (count, lastKey) = renderedEnd
            lastVisible != null && lastVisible.key == lastKey &&
                layout.totalItemsCount == count && !listState.canScrollForward
        }.collect { atEnd -> if (atEnd) readLatest?.invoke() }
    }
    val cardsByMessage = remember(messages, gatewayCards) {
        gatewayCards.mapNotNull { card -> card.anchor?.replyKey(messages)?.let { it to card } }
            .groupBy({ it.first }, { it.second })
    }
    // The bar over the composer asked to go back to its clip: to the message, then the row to the middle. Collected
    // rather than keyed on the request, so clearing it doesn't cancel the scroll it started.
    LaunchedEffect(clipRows, listState) {
        snapshotFlow { clipRows.goTo }.filterNotNull().collectLatest { clip ->
            clipRows.goTo = null
            val index = currentMessages.indexOfFirst { it.key == clipRows.messageOf(clip) }
            if (index < 0) return@collectLatest
            pinned = false
            listState.animateScrollToItem(index)
            val row = clipRows.boundsOf(clip) ?: return@collectLatest
            val viewport = clipRows.viewport ?: return@collectLatest
            listState.animateScrollBy(row.center.y - viewport.center.y)
        }
    }
    val unservable = remember(messages) { unservableEchoes(messages) }
    val unreadLine = remember(messages, unreadFrom, readUpTo) { unreadLineKey(messages, unreadFrom, readUpTo) }
    // Deep in a long opened reasoning or activity section, a Close above the composer folds it and goes back to its top.
    TranscriptViewportHost(collapse, clipRows, controlsInsetPx) {
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(readUpTo) {
        awaitPointerEventScope {
            var down: Offset? = null
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull() ?: continue
                // The wheel, or a drag on the list, seen before children consume it. A tap on a link or an icon
                // doesn't move the list, so it leaves the jump to the unread line alone.
                when (event.type) {
                    PointerEventType.Scroll -> { timelineAnchor = null; readerNavigated = true; collapse.navigated() }
                    PointerEventType.Press -> down = change.position
                    PointerEventType.Release -> if (event.changes.none { it.pressed }) down = null
                    PointerEventType.Move -> if (change.pressed && down?.let { (change.position - it).getDistance() > viewConfiguration.touchSlop } == true) {
                        timelineAnchor = null
                        readerNavigated = true
                        collapse.navigated()
                    }
                }
            }
        }
    }) {
        // The list spans the pane, so the wheel and the scrollbar work at its edges; what's read keeps to the
        // reading width in the middle, on one margin.
        val side = PageGutter + ((maxWidth - READING_WIDTH) / 2).coerceAtLeast(0.dp)
        val inlineBudget = transcriptInlineBudget(maxHeight - bottomInset)
        val contentWidth = maxWidth.coerceAtMost(READING_WIDTH)
        fun anchor(index: Int, growth: Int = 0) {
            if (listState.isScrollInProgress) return
            if (pinned) {
                listState.requestScrollToItem(messages.lastIndex, LIST_END)
            } else {
                val next = messages.getOrNull(index + 1)
                val below = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == next?.key }
                if (below != null) {
                    listState.requestScrollToItem(index + 1, -below.offset)
                } else if (growth > 0 && listState.layoutInfo.visibleItemsInfo.any { it.index == index }) {
                    // A visible reply can gain a preview below the fold without a following prompt to hold.
                    listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset + growth)
                }
            }
        }
        // History replaces the live row under a different key. Fold from its last visible height
        // only when the same tool activity is still on screen, never on a fresh history load.
        val settled = (messages.lastOrNull() as? ChatMessage.Assistant)?.takeIf { it.silentBackground }
        val fold = if (settled == null) Modifier else key(settled.key) {
            val start = remember {
                val live = previousReplyMessages.lastOrNull() as? ChatMessage.Assistant
                if (live == null || live.silentBackground || live.tools.lastOrNull()?.id != settled.tools.lastOrNull()?.id) null
                else listState.layoutInfo.visibleItemsInfo.lastOrNull { it.key == live.key }?.size
            }
            val progress = if (start == null) null else revealProgress { anchor(messages.lastIndex) }
            if (start == null || progress == null) Modifier else Modifier.layout { measurable, constraints ->
                val child = measurable.measure(constraints)
                layout(child.width, lerp(maxOf(start, child.height), child.height, progress.value)) {
                    child.placeRelative(0, 0)
                }
            }
        }
        // Open a new live row at the foot, or a finished reply inserted between visible messages.
        // Paging, scrolling back and restoring the conversation must not replay an entrance.
        var openingReplies by remember { mutableStateOf(emptySet<String>()) }
        val inserted = remember(messages.size) {
            if (messages.size != previousReplyMessages.size + 1) null else {
                val last = messages.lastOrNull() as? ChatMessage.Assistant
                if (pinned && last?.streaming == true && last.text.isBlank() &&
                    messages.getOrNull(messages.lastIndex - 1)?.key == previousReplyMessages.lastOrNull()?.key
                ) return@remember last.key
                val visible = listState.layoutInfo.visibleItemsInfo
                val next = visible.firstOrNull { messages.getOrNull(it.index)?.key != it.key }
                val index = next?.index ?: -1
                val row = messages.getOrNull(index) as? ChatMessage.Assistant
                row?.key?.takeIf {
                    !row.streaming && row.text.isNotBlank() && index > visible.first().index &&
                        messages.getOrNull(index + 1)?.key == next?.key &&
                        previousReplyMessages.none { it.key == row.key }
                }
            }
        }
        // A new turn or another insertion must not cut an opening short.
        val opening = if (inserted == null) openingReplies else openingReplies + inserted
        val reveals = mutableMapOf<String, State<Float>>()
        for (id in opening) key(id) {
            val progress = revealProgress {
                // Anchor below the last opening even when the newer insertion came first in the list.
                listState.layoutInfo.visibleItemsInfo.lastOrNull { it.key in opening }?.let { anchor(it.index) }
            }
            if (progress != null) reveals[id] = progress
        }
        SideEffect {
            // The previous frame may have requested the following prompt at its old index.
            if (inserted in reveals && inserted !in openingReplies && openingReplies.isNotEmpty()) {
                anchor(messages.indexOfLast { it.key in reveals })
            }
            openingReplies = reveals.keys
        }
        val gap = 16.dp
        // A short chat is read from the top of its page, unless there is more of it to load: then it stands at the end,
        // where the older messages coming in over it don't move it.
        val fromTop = LocalAppSettings.current.readingMode || !(olderMessages || loadingOlder)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().nestedScroll(readBack).lunaChatTopFade(topInset, listState)
                .then(if (controlHaze != null) Modifier.hazeSource(controlHaze) else Modifier)
                // Two fingers to the next recent chat, or a pinch for all of them, when turned on (chatnav4).
                .then(with(dev.hermeskotlin.ui.chatnav4.ChatNav4Gestures) { Modifier.recents() }),
            // The last words stand clear of the stretch over the composer where what scrolls by goes dark.
            contentPadding = PaddingValues(start = side, end = side, top = LUNA_FIRST_BELOW + topInset, bottom = HorizonBarVeil + bottomInset),
            verticalArrangement = Arrangement.spacedBy(if (reveals.isEmpty()) gap else 0.dp, if (fromTop) Alignment.Top else Alignment.Bottom),
        ) {
            // By kind, so a row scrolled off is reused for one of its own sort rather than rebuilt (a reply for a reply).
            itemsIndexed(messages, key = { _, it -> it.key }, contentType = { _, it -> it::class }) { index, message ->
                // Rows of one exchange with another bot are tied together by a line in that bot's colour.
                val partner = partners.getOrNull(index)
                // The "New messages" line breaks the tie: it never runs through it.
                val divided = message.key == unreadLine
                val linkedAbove = partner != null && !divided && partners.getOrNull(index - 1) == partner
                val linkedBelow = partner != null && partners.getOrNull(index + 1) == partner &&
                    messages.getOrNull(index + 1)?.key != unreadLine
                val rail = partner?.let { name -> faces.find(name)?.let { Color(0xFF000000 or botLook(it).color.toLong()) } }
                val threadRow = message.replyThreadRowId(replyThreads)?.takeIf { onOpenReplyThread != null }
                val threadCount = threadRow?.let(replyThreadCount) ?: 0
                val openThread: (() -> Unit)? = threadRow?.let { row -> { onOpenReplyThread?.invoke(row) } }
                // During insertion the gap opens with the row. Keep the list's normal spacing
                // for scrolling, so a large wheel movement keeps the same item boundaries.
                val entrance = replyReveal(0, reveals[message.key], outer = true)
                val spaced = if (reveals.isNotEmpty() && index < messages.lastIndex) entrance.padding(bottom = gap) else entrance
                // Over everything the row starts with, so a day's heading or a quote stays by its prompt.
                val row = if (opensExchange(messages, index)) spaced.padding(top = EXCHANGE_GAP) else spaced
                Column(if (message === settled) row.then(fold) else row) {
                CompositionLocalProvider(
                    LocalMessageKey provides message.key,
                    dev.hermeskotlin.designsystem.components.LocalFindMarks provides findWords?.let { dev.hermeskotlin.designsystem.components.FindMarks(it, strong = message.key == found) },
                ) {
                    // The line marking where the new messages start sits on top of the first of them.
                    // Today / Yesterday / a date above each day's first message, in a chat of several days (DaySeparator5.kt).
                    DaySeparator5(messages, index)
                    if (divided) UnreadDivider(Modifier.padding(bottom = 16.dp))
                    // A voice call's turns are framed by a thin line before and after (LiveCallViews.kt).
                    dev.hermeskotlin.ui.voice.LiveCallMarker(messages, index, above = true)
                    // A prompt sent with a structured quote shows it above (ReplyQuote5Header.kt).
                    ReplyQuote5Header(message, messages, index)
                    // Its ground reaches past the message on every side, so marking it doesn't move a line of it.
                    val foundColor = Theme[colors][surface2]
                    val foundCorner = Theme[radii][radiusMedium]
                    val marked = message.key == (found ?: timelineAnchor)
                    val foundGround = if (marked) {
                        Modifier.drawBehind {
                            val out = PROMPT_AIR.toPx()
                            val over = 8.dp.toPx()
                            drawRoundRect(
                                foundColor,
                                topLeft = Offset(-out, -over),
                                size = Size(size.width + 2 * out, size.height + 2 * over),
                                cornerRadius = CornerRadius(foundCorner.toPx()),
                            )
                        }
                    } else {
                        Modifier
                    }
                    Box(
                        // Marked after a jump to it; on a phone a swipe right quotes it (composer3).
                        foundGround.then(dev.hermeskotlin.ui.composer3.composer3RowModifier(message, canReply)).drawBehind {
                            if (rail != null && (linkedAbove || linkedBelow)) {
                                // In the list's side margin, clear of the words.
                                val x = -PROMPT_AIR.toPx()
                                val gap = 20.dp.toPx()
                                drawLine(
                                    rail.fade(0.55f),
                                    start = Offset(x, if (linkedAbove) -gap else 6.dp.toPx()),
                                    end = Offset(x, if (linkedBelow) size.height + gap else size.height - 6.dp.toPx()),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                )
                            }
                        },
                    ) {
                    when (message) {
                        // A live call kept in the chat folds to one row that opens on its words (LiveCallViews.kt).
                        is ChatMessage.User -> if (dev.hermeskotlin.core.voice.isLiveCallRecord(message.text)) dev.hermeskotlin.ui.voice.LiveCallRecordRow(message.text) else UserBubble(
                            message,
                            actions,
                            connected,
                            // Any prompt with a stored row is edited in place; the last one without can still go through /undo.
                            // Not while the prompt is still on its way or its delivery is in doubt.
                            // A queued one is edited where it waits, on a gateway that offers that.
                            editLabel = stringResource(
                                if (chat.canEdit(message.key) || chat.canEditQueued(message.key)) Res.string.chat_edit else Res.string.chat_edit_last_prompt,
                            ),
                            onEdit = if (chat.canEditQueued(message.key)) {
                                { actions.startQueuedEdit(message.key) }.takeIf { connected }
                            } else if (chat.canEdit(message.key)) {
                                rewind(MessageChange.Edit, message.key, message.key) { actions.startEdit(message.key) }
                            } else {
                                ask(MessageChange.EditLastPrompt, message.key)
                                    .takeIf { message.key == lastPrompt && !message.pending && message.check == null }
                            }.takeIf { editing != message.key },
                            onBranch = ask(MessageChange.Branch, message.key).takeIf { !message.pending && message.check == null },
                            onSteerNow = { actions.steerQueued(message.key) }.takeIf { connected && chat.canSteerQueued(message.key) },
                            editing = editing == message.key,
                            unfold = marked,
                            onOpenReplyThread = openThread,
                            threadCount = threadCount,
                        )
                        is ChatMessage.Assistant -> if (runningThreadReplyKey == message.key) {
                            if (LocalAppSettings.current.showToolActivity) {
                                LiveSteps(message.tools.filter { it.name != MESSAGE_AGENT_TOOL }, message.key)
                            }
                        } else CompositionLocalProvider(LocalTranscriptInlineBudget provides inlineBudget, LocalTranscriptContentWidth provides contentWidth) {
                            val reply = @Composable {
                                AssistantReply(
                                    message,
                                    onOpenReplyThread = openThread,
                                    threadCount = threadCount,
                                    onBranch = ask(MessageChange.Branch, message.key),
                                    onRegenerate = chat.regenerateTarget(message.key)?.let { prompt ->
                                        rewind(MessageChange.Regenerate, prompt.key, message.key) { actions.regenerate(message.key) }
                                    },
                                    last = message.key == lastReply,
                                    galleryAtEnd = index == messages.lastIndex,
                                    previews = previews,
                                    following = { pinned },
                                    onPreviewFrame = { anchor(index, it) },
                                    onRevealFrame = { anchor(index) },
                                    unservable = unservable,
                                    reading = message.key == reading,
                                    readingPaused = readingPaused,
                                    onReadAloud = if (canReadAloud) ({ text -> actions.readAloud(message.key, text) }) else null,
                                    onStopReading = actions::stopReading,
                                    onReact = if (canReact) {
                                        { reaction -> actions.reactToReply(message.key, reaction) }
                                    } else null,
                                    onReply = if (canReply) ({ text -> actions.replyTo(message.key, text) }) else null,
                                    onPauseReading = actions::pauseReading,
                                    onResumeReading = actions::resumeReading,
                                    showLiveTools = showLiveTools,
                                )
                            }
                            // An answer to another bot's message folds under it; never while it's still being written.
                            val to = message.repliedTo
                            if (to != null && !message.streaming) RepliedToFold(to, message.text, reply) else reply()
                        }
                        is ChatMessage.Event -> CompositionLocalProvider(LocalTranscriptInlineBudget provides inlineBudget, LocalTranscriptContentWidth provides contentWidth) {
                            TranscriptEventRow(message.event)
                        }
                        is ChatMessage.Command -> CommandOutput(message) { actions.dismissSideCard(message) }
                        // Hermes's self-improvement review has a row of its own (ReviewSummaryRow.kt).
                        is ChatMessage.Notice -> ReviewSummaryRow(message.text) ?: NoticeLine(message)
                    }
                    }
                    // A prompt sent with a quote links back to the message quoted (composer3).
                    dev.hermeskotlin.ui.composer3.Composer3QuoteJump(message, messages, index)
                    // The thinking the automatic effort picked for this prompt (AutoEffort5Turns.kt).
                    AutoEffort5Chip(message)
                    for (card in cardsByMessage[message.key].orEmpty()) {
                        key(card.cardId) {
                            Box(Modifier.padding(top = 12.dp)) { GatewayAgentScreenCard(card) }
                        }
                    }
                    dev.hermeskotlin.ui.voice.LiveCallMarker(messages, index, above = false)
                }
                }
            }
        }
        // Clear of the composer floating over the chat's end. Any press on it moves the list, even a click on its track.
        VerticalScrollbar(
            listState,
            Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = windowControlsHeight() + topInset + 4.dp, bottom = bottomInset + 4.dp, end = 2.dp)
                .pointerInput(readUpTo) {
                    awaitPointerEventScope {
                        while (true) {
                            if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) { readerNavigated = true; collapse.navigated() }
                        }
                    }
                },
        )
        // The chat's pinned messages, over the top of the transcript (chats3/MessageMarks.kt).
        dev.hermeskotlin.ui.chats3.Chats3PinnedStrip(
            messages, listState, Modifier.align(Alignment.TopCenter).padding(top = windowControlsHeight() + topInset),
            onJump = { pinned = false; readerNavigated = true; collapse.navigated() },
        )
        // After a jump to a quote or a heading: back to where the reader was (composer3).
        dev.hermeskotlin.ui.composer3.Composer3ReturnPill(Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 16.dp))
        // Getting around the chat (chatnav4): the recents switcher's cards, the sticky prompt, the timeline rail.
        dev.hermeskotlin.ui.chatnav4.ChatNav4TranscriptLayer(
            messages, listState, top = windowControlsHeight() + topInset, bottom = bottomInset,
            wideRail = LocalAppSettings.current.promptNavigatorRail && maxWidth >= READING_WIDTH + 64.dp,
            onJump = { pinned = false; readerNavigated = true; collapse.navigated() },
        )
        // Where there's room beside the reading column: a tick per prompt to jump to (PromptNavigatorRail.kt).
        if (LocalAppSettings.current.promptNavigatorRail && maxWidth >= READING_WIDTH + 64.dp) {
            PromptNavigatorRail(
                messages, listState,
                Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(top = windowControlsHeight() + topInset + 12.dp, bottom = bottomInset + 12.dp, end = 16.dp),
                onJump = { pinned = false; readerNavigated = true; collapse.navigated() },
                onLoadOlder = actions::loadOlder.takeIf { olderMessages && !loadingOlder },
            )
        }
        val reduceMotion = !isDesktop && scope.coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        AnimatedVisibility(
            // The floating Close takes the same spot while it shows.
            visible = awayFromBottom && collapse.active == null,
            enter = if (reduceMotion) EnterTransition.None else fadeIn() + scaleIn(),
            exit = if (reduceMotion) ExitTransition.None else fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.BottomCenter).offset {
                val rim = if (controlHaze != null) TranscriptControlRim.roundToPx() else 0
                IntOffset(0, -(controlsInsetPx() + 12.dp.roundToPx() - rim).coerceAtLeast(0))
            },
        ) {
            val shape = CircleShape
            // Named on a pointer's rest over it.
            val size = MinTouchTarget
            val jumpLabel = stringResource(Res.string.chat_jump_latest)
            TranscriptControlBackdrop(shape, controlHaze) {
                Tooltip(if (isDesktop && !newBelow) jumpLabel else "") { UnstyledButton(
                    onClick = {
                        readerNavigated = true
                        if (reduceMotion) {
                            val last = messages.lastIndex
                            if (last >= 0) {
                                listState.requestScrollToItem(last, LIST_END)
                                pinned = true
                            }
                        } else {
                            scope.launch {
                                listState.animateToEnd()
                                pinned = true
                            }
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = size)
                        .handCursor()
                        .widthIn(min = size)
                        .glass(shape, Theme[colors][surfaceElevated], floating = true)
                        .then(if (reduceMotion) Modifier else Modifier.animateContentSize()),
                    indication = rememberHoverIndication(Theme[colors][textColor], shape),
                ) {
                    // Says "New reply" when something arrived below, with the lit moon of what is new, not only by the arrow.
                    Row(
                        Modifier.padding(horizontal = if (newBelow) 16.dp else (size - JUMP_GLYPH) / 2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (newBelow) {
                            PhaseMark(1f, size = 11.dp)
                            Text(stringResource(Res.string.chat_new_reply), style = Theme[typography][label], color = Theme[colors][textColor])
                        }
                        UnstyledIcon(
                            Glyphs.ArrowDown,
                            contentDescription = if (newBelow) null else jumpLabel,
                            tint = Theme[colors][if (newBelow) textSecondary else textColor],
                            modifier = Modifier.size(JUMP_GLYPH),
                        )
                    }
                } }
            }
        }
    }
    }
}

/** The arrow of the key that goes to the chat's end. */
private val JUMP_GLYPH = 20.dp

/** How far the reader scrolls back up through the chat before a composer opened by a tap folds again. */
private val READ_BACK_TRAVEL = 48.dp

/** Over how much of the chat's end the composer goes from folded to open. */
private val FOLD_RANGE = 160.dp

/** How much of the conversation's height Page Up and Page Down scroll, keeping a few lines for context. */
private const val PAGE_SCROLL = 0.85f

/**
 * The keys a narrow phone's composer has no room for in its row (a voice chat beside a draft, Hermes's browser): the
 * + sheet lists them instead. [Composer] writes them, [AttachSheet] reads them.
 */
@Stable
internal class ComposerFoldedTools {
    var tools: List<ComposerTool> by mutableStateOf(emptyList())
}

/** A composer's key folded into the + sheet ([ComposerFoldedTools]). */
internal class ComposerTool(val label: String, val icon: ImageVector, val onClick: () -> Unit)

internal val LocalComposerFoldedTools = staticCompositionLocalOf<ComposerFoldedTools?> { null }

/**
 * Below this width a phone's composer folds those keys into the + sheet. The four that always stand in its row leave the
 * model's name about 130 of a 360 dp phone's width, and one more would cut it short.
 */
private val FOLD_COMPOSER_TOOLS_BELOW = 420.dp

/**
 * How far the composer is open. Scroll-linked: fully open with the end of the chat in view, folding over the
 * [FOLD_RANGE] above it and folded beyond; a tap on the folded line holds it open until the reader scrolls back up.
 */
@Stable
internal class ComposerFold {
    /** The conversation while it's on screen; none (an empty chat) leaves the composer open. */
    var list: LazyListState? by mutableStateOf(null)

    /** Explicit navigation takes precedence over a delayed initial unread jump. */
    var onNavigate: () -> Unit = {}

    /** A loaded prompt by list key; null returns to the current end, not the end when the timeline opened. */
    var timelineJump: (String?) -> Unit = {}

    /** The list is following the end; a reply growing there never folds the composer between two frames. */
    var following: Boolean by mutableStateOf(true)

    var heldOpen: Boolean by mutableStateOf(false)

    /** The composer's text box has the keyboard; read when a key decides whether it's the composer's or the chat's. */
    var typing: Boolean = false

    /** 1 with the end in view, down to 0 once it lies [range] px or more below. */
    fun nearEnd(range: Float): Float {
        val list = list ?: return 1f
        if (following) return 1f
        return foldFor(list.layoutInfo.hiddenBelow(), range)
    }
}

/** How open the composer stands with the chat's end [hiddenBelow] px out of view: 1 at the end, 0 past [range]. */
internal fun foldFor(hiddenBelow: Int, range: Float): Float =
    if (hiddenBelow == Int.MAX_VALUE) 0f else (1f - hiddenBelow / range).coerceIn(0f, 1f)

/**
 * Tells when the reader scrolls back up through the chat: [travel] px of the list actually moving towards older
 * messages, by a drag or the fling after it, calls [onReadBack]. Any move towards the end starts the count over,
 * and the list's own following never counts, as it doesn't pass through nested scrolling.
 */
internal class ReadBackDetector(private val travel: Float, private val onReadBack: () -> Unit) : NestedScrollConnection {
    private var moved = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // A positive delta pulls the content down, bringing older messages into view.
        moved = if (consumed.y > 0f) moved + consumed.y else 0f
        if (moved >= travel) {
            moved = 0f
            onReadBack()
        }
        return Offset.Zero
    }
}

/** A scroll offset past any message: the list stops it at the end of the last one. */
private const val LIST_END = 1_000_000

/** How many messages from the top the page before starts loading, so it's usually in before the reader gets there. */
private const val OLDER_PAGE_LEAD = 3

/** How far the end of the conversation lies below the visible area, in pixels (0 when it's in view). */
private fun LazyListLayoutInfo.hiddenBelow(): Int {
    val last = visibleItemsInfo.lastOrNull() ?: return 0
    if (last.index < totalItemsCount - 1) return Int.MAX_VALUE
    return (last.offset + last.size - (viewportEndOffset - afterContentPadding)).coerceAtLeast(0)
}

internal enum class FollowStep { None, Pin, Unpin, ScrollToEnd }

/**
 * What to do after the list was laid out again. While the reader scrolls, ending up at the end pins the list
 * and leaving it unpins; otherwise a pinned list whose end moved out of view (a reply grew, the composer
 * grew) is scrolled back to it.
 */
internal fun followStep(pinned: Boolean, hiddenBelow: Int, readerScrolling: Boolean): FollowStep = when {
    readerScrolling -> when {
        hiddenBelow <= 1 && !pinned -> FollowStep.Pin
        hiddenBelow > 1 && pinned -> FollowStep.Unpin
        else -> FollowStep.None
    }
    pinned && hiddenBelow > 0 -> FollowStep.ScrollToEnd
    else -> FollowStep.None
}

/** Glides to the end of the conversation, then settles exactly there in case the reply grew on the way. */
private suspend fun LazyListState.animateToEnd() {
    val last = layoutInfo.totalItemsCount - 1
    if (last < 0) return
    if (layoutInfo.visibleItemsInfo.none { it.index == last }) animateScrollToItem(last)
    layoutInfo.hiddenBelow().takeIf { it in 1..<Int.MAX_VALUE }?.let { animateScrollBy(it.toFloat()) }
    scrollToItem(last, LIST_END)
}

/**
 * How much there is to read at the chat's end, for the "New reply" pill: the latest prompt's length and the reply
 * text written since it (all of it when no prompt is loaded). Thinking, tools, notices and other events add
 * nothing, and keys aren't compared, so the live reply giving way to its stored row(s) isn't news.
 */
internal fun List<ChatMessage>.replyMark(): Pair<Int, Int> {
    val prompt = indexOfLast { it is ChatMessage.User }
    return (getOrNull(prompt)?.replyLength() ?: 0) to subList(prompt + 1, size).sumOf { it.replyLength() }
}

/**
 * The text a reader would scroll down for: a prompt, a reply's text and commentary, a command's output, or a turn having failed
 * or ended with a warning. A reply's blank space isn't counted: the stream and the stored rows space its steps
 * differently. A failure counts the same whatever it says, as the stored row may word it differently.
 */
private fun ChatMessage.replyLength(): Int = when (this) {
    is ChatMessage.User -> text.length
    is ChatMessage.Assistant -> text.count { !it.isWhitespace() } +
        commentary.sumOf { update -> update.count { !it.isWhitespace() } } +
        (if (error != null || outcome == TurnOutcome.Error) 1 else 0) + (if (warning != null) 1 else 0)
    is ChatMessage.Command -> output.length
    is ChatMessage.Event -> if (event is TranscriptEvent.FailedTurn) 1 else 0
    is ChatMessage.Notice -> 0
}

internal fun List<ChatMessage>.replyArrivedWithPage(previous: List<ChatMessage>, mark: Pair<Int, Int>): Boolean {
    val oldest = previous.firstOrNull()?.key ?: return false
    val start = indexOfFirst { it.key == oldest }
    // The page can bring the prompt for a partly loaded turn. Compare only the portion we already had.
    if (start >= 0) return subList(start, size).replyMark() != mark

    // If history folded the first assistant bubble into an older row, compare the transcript after that bubble.
    val row = oldest.storedRowId() ?: return false
    val boundary = indexOfLast { message -> message.key.storedRowId()?.let { it <= row } == true }
    return boundary >= 0 && subList(boundary + 1, size).replyMark() != previous.subList(1, previous.size).replyMark()
}

/**
 * True when this list differs from [previous] only because one or more finished command cards were dismissed,
 * with no new prompt, reply or command text arriving in the same update.
 */
internal fun List<ChatMessage>.onlyDismissedSideCardsFrom(previous: List<ChatMessage>): Boolean {
    // A streaming update usually changes only the last row. A dismissal alone always shrinks the list.
    if (size >= previous.size) return false
    val keptKeys = mapTo(HashSet()) { it.key }
    val withoutDismissed = previous.filterNot { it is ChatMessage.Command && it.canDismiss && it.key !in keptKeys }
    return withoutDismissed.size == size &&
        withoutDismissed.zip(this).all { (before, after) -> before.key == after.key } &&
        withoutDismissed.replyMark() == replyMark()
}

/**
 * The [replyMark] and oldest loaded row as they last were, and whether reply text has come ([new]) since the reader
 * left the end. It stays new until they are back there, even if a later turn brings the mark back to what it was.
 */
internal data class ReplySeen(val oldest: String?, val mark: Pair<Int, Int>, val new: Boolean = false) {
    /**
     * An earlier stored row becoming the oldest is an older page loading above, which isn't news by itself. Then
     * [arrivedWithPage] tells whether reply text came in the same update, from the part that was already loaded
     * (see [replyArrivedWithPage]). [mark] is kept but not compared: the page can bring the prompt of a turn that was
     * only partly loaded, which changes the mark without any new reply.
     */
    fun next(
        away: Boolean,
        oldest: String?,
        mark: Pair<Int, Int>,
        arrivedWithPage: Boolean = false,
        onlyDismissedCards: Boolean = false,
    ): ReplySeen {
        val arrived = when {
            onlyDismissedCards -> false
            oldest.isOlderThan(this.oldest) -> arrivedWithPage
            else -> mark != this.mark
        }
        return ReplySeen(oldest, mark, new = away && (new || arrived))
    }
}

private fun String?.isOlderThan(previous: String?): Boolean {
    val before = previous.storedRowId() ?: return false
    val now = storedRowId() ?: return false
    return now < before
}

/** The stored row a message's key (`row-<id>`, as `historyToMessages` gives it) was made from, if any. */
private fun String?.storedRowId(): Long? = this?.takeIf { it.startsWith("row-") }?.removePrefix("row-")?.substringBefore('-')?.toLongOrNull()

/** Tells apart the ways the link can be down: none, being re-made, or needing a new sign-in. */
@Composable
internal fun connectionLabel(state: ConnectionState): String = stringResource(connectionLabelKey(state))

/** [connectionLabel]'s choice. */
internal fun connectionLabelKey(state: ConnectionState): StringResource = when (state) {
    is ConnectionState.Connecting, is ConnectionState.Reconnecting -> Res.string.chat_link_connecting_again
    ConnectionState.SessionExpired -> Res.string.chat_link_signed_out
    is ConnectionState.Failed, ConnectionState.Idle, is ConnectionState.Connected -> Res.string.chat_link_none
}

/**
 * What the chat says while the link is being made again: why it failed, naming [host] ([failureWords]), else
 * reconnecting. A retry under way says why the one before it failed ([lastFailure]). Null when it's up, or down for
 * good (the title says so then).
 */
internal fun linkStatus(state: ConnectionState, host: String, lastFailure: GatewayFailure? = null): SaidWords? = when (state) {
    is ConnectionState.Reconnecting -> failureWords(state.failure, host) ?: words(Res.string.chat_link_reconnecting)
    is ConnectionState.Connecting -> if (state.attempt > 1) lastFailure?.let { failureWords(it, host) } ?: words(Res.string.chat_link_reconnecting) else null
    is ConnectionState.Connected, ConnectionState.Idle, ConnectionState.SessionExpired, is ConnectionState.Failed -> null
}

/** What is said over the chat while the gateway can't be reached: where, what's being done about it, and Retry now. */
@Composable
internal fun OfflineBanner(place: String?, status: String, onRetry: () -> Unit, modifier: Modifier = Modifier) =
    BannerLine(modifier, act = stringResource(Res.string.chat_retry_now), onAct = onRetry) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            // Announced once as it appears: the line under it changes with every attempt, and isn't.
            Text(
                stringResource(Res.string.chat_offline_title, offlineTitle(place)),
                style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium),
                color = Theme[colors][textColor],
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            val line = stringResource(Res.string.chat_offline_draft_kept, status)
            CopyableOnDesktop { Text(line, style = Theme[typography][caption], color = Theme[colors][textSecondary]) }
        }
    }

/** Who the offline banner says can't be reached: the place, else Hermes. */
internal fun offlineTitle(place: String?): String = place?.takeIf { it.isNotBlank() } ?: "Hermes"

/**
 * Says that the chat shown is the copy saved on this device at [savedAt] (epoch ms), its age kept current. With [onRetry],
 * the gateway answered but its transcript didn't load, and one can try again.
 */
@Composable
private fun SavedCopyLine(savedAt: Long, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val now by produceState(Clock.System.now().toEpochMilliseconds()) {
        while (true) {
            delay(30_000)
            value = Clock.System.now().toEpochMilliseconds()
        }
    }
    val copy = savedCopyLabel(savedAt, now)
    BannerLine(modifier, act = stringResource(Res.string.chat_try_again).takeIf { onRetry != null }, onAct = onRetry) {
        Text(
            if (onRetry != null) stringResource(Res.string.moon_chat_saved_copy_stale, copy) else copy,
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
        )
    }
}

/** Something the conversation waits for, like its earlier messages. */
@Composable
internal fun UnderWayLine(text: String, modifier: Modifier = Modifier) = BannerLine(modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Spinner(Modifier.size(12.dp))
        Text(text, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
}

/**
 * What the user asked: when, and under it the words in the serif, on the page's margin and over its whole measure, so that
 * they read as the heading of the reply that follows. Nothing is drawn round them. What went out with them stands under
 * them, and so does what to do when they may not have arrived.
 */
@Composable
internal fun UserBubble(
    message: ChatMessage.User,
    actions: ChatActions,
    connected: Boolean,
    editLabel: String,
    onEdit: (() -> Unit)?,
    onBranch: (() -> Unit)?,
    /** It's in the composer being edited. */
    editing: Boolean,
    /** Queued behind the running turn: hand it to that turn now (SteerQueuedAction.kt). */
    onSteerNow: (() -> Unit)? = null,
    /** Find in chat shows this prompt: a long one opens in full, its top brought into view as for any tall message. */
    unfold: Boolean = false,
    onOpenReplyThread: (() -> Unit)? = null,
    threadCount: Int = 0,
) {
    if (message.hidden) {
        message.check?.let {
            UnsettledActions(it, message.key, actions, connected, allowEdit = false, reaction = ReplyReaction.fromPrompt(message.text))
        }
        return
    }
    // Recalled memory a provider put in the prompt shows folded under it, not in it (replycards/MemoryCards.kt).
    val memoryLift = dev.hermeskotlin.ui.replycards.rememberMemoryLift(message)
    @Suppress("NAME_SHADOWING")
    val message = (if (memoryLift != null) message.copy(text = memoryLift.text) else message)
        // A linked chat's note to Hermes about this computer isn't shown in the prompt read back (desktop4).
        .let { m -> dev.hermeskotlin.ui.desktop4.localComputer4Shown(m.text)?.let { m.copy(text = it) } ?: m }
    // A long prompt (a reading pasted in, say) shows its first lines, with Show all to open it.
    var unfolded by rememberSaveable(message.key) { mutableStateOf(false) }
    // More hard lines than the fold shows is long from the first frame, so the row doesn't grow under the list a frame
    // later; only a prompt that wraps past the fold is known once laid out.
    var long by remember(message.text) { mutableStateOf(message.text.count { it == '\n' } >= PROMPT_FOLD_LINES) }
    LaunchedEffect(unfold) { if (unfold) unfolded = true }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var contextMenuOpen by remember { mutableStateOf(false) }
    val selection = remember { SelectionProbe() }
    // A prompt in doubt always has one: its Edit is there.
    val hasMenu = onOpenReplyThread != null || message.text.isNotBlank() || onEdit != null || onBranch != null || message.check == SendCheck.Unknown
    val review = remember(message.text) { parseReview(message.text) }
    val commentHost = LocalCommentHost.current
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Column(Modifier.fillMaxWidth().then(if (isDesktop) Modifier.hoverable(hover) else Modifier)) {
        PromptLine(message, editing) {
            if (isDesktop && !message.pending && message.check == null && hasMenu) {
                // A desktop shows a prompt's tools beside its time under the pointer, as a reply's: they only fade, and
                // stand out of the line's height, so nothing moves as the pointer passes. One with the keyboard in it stays.
                var keysInside by remember { mutableStateOf(false) }
                val alpha by animateFloatAsState(if (hovered || keysInside) 1f else 0f, label = "prompt actions")
                Row(
                    Modifier.height(20.dp).alpha(alpha).onFocusChanged { keysInside = it.hasFocus },
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (message.text.isNotBlank()) CopyButton(message.text, Modifier.requiredSize(30.dp))
                    onEdit?.let { ReplyAction(Glyphs.Pencil, editLabel, it, Modifier.requiredSize(30.dp)) }
                    onBranch?.let { ReplyAction(Glyphs.GitBranch, stringResource(Res.string.chat_branch_here), it, Modifier.requiredSize(30.dp)) }
                }
            }
        }
        // A long press opens the prompt's actions; on a phone the text itself isn't selectable, Copy is in there.
        Box(Modifier.fillMaxWidth()) {
            // The menu is built when it opens, outside composition: its words are read here.
            val copyLabel = stringResource(Res.string.chat_copy)
            val commentLabel = stringResource(Res.string.chat_select_comment)
            val plainEditLabel = stringResource(Res.string.chat_edit)
            val branchLabel = stringResource(Res.string.chat_branch_here)
            val steerNow = steerQueuedMenuItem(onSteerNow)
            val compare = compareMessageItem(message)
            val liveCompare = liveComparisonItem(message)
            val chats3Marks = dev.hermeskotlin.ui.chats3.chats3MessageItems(message).takeIf { !message.pending }.orEmpty()
            val composer3Items = dev.hermeskotlin.ui.composer3.composer3MessageItems(message)
            val threadLabel = if (threadCount > 0) stringResource(Res.string.chat_view_thread_button, threadCount)
                else stringResource(Res.string.chat_reply_in_thread)
            val menuItems = {
                chats3Marks + composer3Items + listOfNotNull(
                    onOpenReplyThread?.let { RowMenuItem(threadLabel, Glyphs.MessageSquare, run = it) },
                    RowMenuItem(copyLabel, Glyphs.Copy) { scope.launch { clipboard.setClipEntry(plainTextClipEntry(message.text)) } }
                        .takeIf { message.text.isNotBlank() },
                    compare, liveCompare,
                    // From here the comment is on all of the prompt; a desktop selection's menu comments on part of it.
                    RowMenuItem(commentLabel, Glyphs.MessageSquare) {
                        commentHost?.onSelection(
                            SelectionAction.Comment,
                            CommentSource(message.key, "my message that starts “${openingWords(message.text)}”"),
                            SelectionAnchor.whole(message.text),
                        )
                    }.takeIf { commentHost != null && review == null && message.text.isNotBlank() && !message.pending },
                    onEdit?.let { RowMenuItem(editLabel, Glyphs.Pencil, run = it) },
                    // A prompt in doubt has only Check and Resend under it; taking it back to edit is here.
                    RowMenuItem(plainEditLabel, Glyphs.Pencil) { actions.editMessage(message.key) }
                        .takeIf { onEdit == null && message.check == SendCheck.Unknown },
                    onBranch?.let { RowMenuItem(branchLabel, Glyphs.GitBranch, run = it) },
                    steerNow,
                )
            }
            // A right-click's menu opens at the pointer, as a desktop's context menus do.
            RowContextMenu(contextMenuOpen, onDismiss = { contextMenuOpen = false }, items = menuItems)
            if (menuOpen) LunaPromptActions(onDismiss = { menuOpen = false }, items = menuItems())
            // One still on its way, or whose delivery is in doubt, is a step quieter than what was said and heard.
            val ink = Theme[colors][if (message.pending || message.check != null) textSecondary else textColor]
            Column(
                Modifier
                    // The pointer's light, and the ground of the one being edited, reach past the words on both sides.
                    .reach(PROMPT_AIR, PROMPT_AIR)
                    .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                    .then(if (editing) Modifier.background(Theme[colors][surface2]) else Modifier)
                    .then(
                        // A desktop's way to the same actions: a right-click, which leaves a drag to select
                        // the text as it does in a reply. A phone keeps its long-press.
                        // With part of it selected, the right-click is the selection's: Copy copies that part.
                        if (hasMenu && isDesktop) {
                            Modifier.onSecondaryPress(unless = { selection.hasSelection }) { contextMenuOpen = true }
                        } else if (hasMenu) {
                            Modifier.lunaPromptActions(ink) { menuOpen = true }
                        } else Modifier,
                    )
                    .padding(horizontal = PROMPT_AIR, vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    review != null -> SentReviewContent(review, ink)
                    message.text.isEmpty() -> Unit
                    // A mouse selects part of a prompt to copy, as it does a reply; a phone's long press is the menu's.
                    // Its selection offers Comment, Explain and Ask aside too, as a reply's does.
                    isDesktop -> {
                        val source = remember(message.key, message.text) {
                            CommentSource(message.key, "my message that starts “${openingWords(message.text)}”")
                        }
                        CommentableSelection(source.takeIf { !message.pending }, selection) {
                            PromptWords(message.text, ink, folded = !unfolded, onLong = { long = it })
                        }
                    }
                    else -> PromptWords(message.text, ink, folded = !unfolded, onLong = { long = it })
                }
                if (long && review == null) {
                    WordKey(
                        stringResource(if (unfolded) Res.string.chat_show_less else Res.string.chat_show_all),
                        onClick = { unfolded = !unfolded },
                        modifier = Modifier.offset(x = -WordKeyAir).lunaReachOver(10.dp),
                    )
                }
                if (message.attachments.isNotEmpty()) SentAttachments(message.attachments, message.key)
            }
        }
        dev.hermeskotlin.ui.replycards.MemoryContextNotice(memoryLift, message.key)
        message.check?.let { UnsettledActions(it, message.key, actions, connected) }
    }
}

/**
 * The line over a prompt: when it was sent, or what holds it up, then how Hermes reacted to it, and a desktop's [tools].
 * It keeps its place while the prompt is on its way, so the words under it don't move when the time comes.
 */
@Composable
private fun PromptLine(message: ChatMessage.User, editing: Boolean, tools: @Composable () -> Unit) {
    val style = Theme[typography][caption]
    val quiet = Theme[colors][textTertiary]
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = if (LocalAppSettings.current.showTimestamps) style.lineHeightDp() else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (!message.pending) MessageTimeLabel(message.timestamp)
        if (!message.pending && message.check == null) message.agentReaction?.let { AgentReactionBadge(it) }
        // A large file over a slow link takes minutes; how far it has gone shows it isn't stuck.
        message.upload?.let {
            Text(stringResource(Res.string.chat_uploading, it.name, it.percent), style = style, color = quiet, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        if (message.queued) Text(stringResource(Res.string.moon_chat_queued), style = style, color = quiet)
        if (editing) Text(stringResource(Res.string.chat_editing_in_composer), style = style, color = Theme[colors][accentText])
        tools()
    }
}

/**
 * A prompt's [words] in the serif, with what Find looks for and what a waiting comment is about marked in them; as Markdown
 * where Settings has my messages drawn so. [folded], they stop after [PROMPT_FOLD_LINES] lines; [onLong] hears whether there
 * are more than that (a turn of the phone can change it).
 */
@Composable
private fun PromptWords(words: String, ink: Color, folded: Boolean, onLong: (Boolean) -> Unit) {
    val style = promptStyle(words)
    if (markdown3PromptsOn(words)) {
        val fold = with(LocalDensity.current) { (style.lineHeight.toPx() * PROMPT_FOLD_LINES).roundToInt() }
        Box(
            Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
                val whole = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
                onLong(whole.height > fold)
                layout(whole.width, if (folded) minOf(whole.height, fold) else whole.height) { whole.place(0, 0) }
            },
        ) { MarkdownText(words, textStyle = style.copy(color = ink), linkTint = ink) }
        return
    }
    Text(
        findMarked(words).withHighlights(LocalTextHighlights.current, highlightColor()),
        style = style,
        color = ink,
        maxLines = if (folded) PROMPT_FOLD_LINES else Int.MAX_VALUE,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { onLong(if (folded) it.hasVisualOverflow else it.lineCount > PROMPT_FOLD_LINES) },
        modifier = Modifier.fillMaxWidth().semantics { heading() },
    )
}

/** How far a prompt's own ground reaches past its words: to where the page's panes start. */
private val PROMPT_AIR = PageGutter - PageCardSide

/** A prompt's bubble: round all over but the corner by the sender, which tucks in. */
@Composable
internal fun userBubbleShape(): RoundedCornerShape {
    val round = Theme[radii][radiusLarge]
    return RoundedCornerShape(topStart = round, topEnd = round, bottomEnd = Theme[radii][radiusXSmall], bottomStart = round)
}

/** How many lines of a long prompt show before its Show all: about a third of a phone's screen, so its reply is in sight. */
internal const val PROMPT_FOLD_LINES = 8

/** The design's glow: a soft shadow in the color of what casts it, a little below it. */
internal fun bubbleGlow(color: Color) = Shadow(radius = 18.dp, color = color.copy(alpha = 0.4f), offset = DpOffset(0.dp, 6.dp))

/**
 * What stands under a prompt whose delivery is in doubt: a copper moon while it waits for the user to look, a half one
 * while the transcript is read, and in the danger colour that Hermes didn't get it.
 */
@Composable
private fun DeliveryState(check: SendCheck) {
    val ink = Theme[colors][when (check) {
        SendCheck.Checking -> earthshine
        SendCheck.Unknown, SendCheck.UnconfirmedThread -> eclipse
        SendCheck.NotReceived -> danger
    }]
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        when (check) {
            SendCheck.Checking -> PhaseMark(0.5f, tone = PhaseTone.Working)
            SendCheck.Unknown, SendCheck.UnconfirmedThread -> PhaseMark(1f, tone = PhaseTone.NeedsYou)
            SendCheck.NotReceived -> UnstyledIcon(Glyphs.CircleAlert, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        }
        Text(stringResource(deliveryLabel(check)), style = Theme[typography][bodySmall], color = ink)
    }
}

/** What's said under a prompt whose delivery is in doubt. */
internal fun deliveryLabel(check: SendCheck): StringResource = when (check) {
    SendCheck.Checking -> Res.string.chat_delivery_checking
    SendCheck.Unknown, SendCheck.UnconfirmedThread -> Res.string.chat_delivery_unknown
    SendCheck.NotReceived -> Res.string.chat_delivery_not_received
}

/**
 * What to do with a prompt that lost its reply: when it may have arrived, check the transcript again or resend it;
 * when it didn't, resend it or take it back to edit. Nothing is resent on its own; when it may have arrived,
 * Resend first warns it could run twice.
 */
@Composable
private fun UnsettledActions(
    check: SendCheck,
    key: String,
    actions: ChatActions,
    connected: Boolean,
    allowEdit: Boolean = true,
    reaction: ReplyReaction? = null,
) {
    var confirmResend by remember(key) { mutableStateOf(false) }
    FlowRow(
        Modifier.heightIn(min = MinTouchTarget),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        reaction?.let { Text(it.label(), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
        DeliveryState(check)
        if (check != SendCheck.Checking) FlowRow(Modifier.offset(x = -WordKeyAir)) {
            when (check) {
                SendCheck.Unknown -> {
                    WordKey(stringResource(Res.string.common_check), onClick = { actions.checkDelivery(key) }, spoken = stringResource(Res.string.chat_check_delivery))
                    WordKey(stringResource(Res.string.chat_resend), onClick = { confirmResend = true }, enabled = connected)
                }
                SendCheck.UnconfirmedThread -> WordKey(stringResource(Res.string.chat_dismiss), onClick = { actions.dismissUnconfirmedSend(key) })
                SendCheck.NotReceived -> {
                    WordKey(stringResource(Res.string.chat_resend), onClick = { actions.resend(key) }, enabled = connected)
                    if (allowEdit) WordKey(stringResource(Res.string.chat_edit), onClick = { actions.editMessage(key) })
                }
                SendCheck.Checking -> Unit
            }
            if (!allowEdit) WordKey(stringResource(Res.string.common_remove), onClick = { actions.dismissReactionFollowUp(key) })
        }
    }
    Dialog(
        visible = confirmResend,
        onDismissRequest = { confirmResend = false },
        title = stringResource(Res.string.chat_resend_title),
        message = stringResource(if (isDesktop) Res.string.chat_resend_message_click else Res.string.chat_resend_message_tap),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { confirmResend = false }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.chat_resend), onClick = { confirmResend = false; actions.resend(key) })
        },
    )
}

/**
 * The message actions that change the conversation, so they ask first. A regenerate or an edit asks only when it
 * throws away later messages; their key is the reply or the prompt.
 */
private enum class MessageChange { EditLastPrompt, Branch, Regenerate, Edit }

/**
 * Says what a change does before doing it: whether a task starts, and what an edit or a regenerate throws away.
 * Closes itself if the chat stops [allowing][canChange] it while open, or another prompt becomes the last one to edit.
 */
@Composable
private fun ConfirmChange(
    pending: Pair<MessageChange, String>?,
    canChange: Boolean,
    lastPrompt: String?,
    chat: ChatState,
    actions: ChatActions,
    onDismiss: () -> Unit,
) {
    val stale = pending != null &&
        (!canChange || (pending.first == MessageChange.EditLastPrompt && pending.second != lastPrompt))
    LaunchedEffect(stale) { if (stale) onDismiss() }
    // Keeps its words while it fades out, after [pending] has already gone.
    var shown by remember { mutableStateOf(pending) }
    if (pending != null) shown = pending
    // Counted from the prompt a regenerate sends again; kept while the dialog fades out.
    val promptKey = shown?.let { (change, key) -> if (change == MessageChange.Regenerate) chat.regenerateTarget(key)?.key else key }
    var discarded by remember { mutableIntStateOf(0) }
    if (pending != null && promptKey != null) discarded = chat.discardedAfter(promptKey)
    Dialog(
        visible = pending != null,
        onDismissRequest = onDismiss,
        title = stringResource(
            when (shown?.first) {
                MessageChange.Branch -> Res.string.chat_change_branch_title
                MessageChange.Regenerate -> Res.string.chat_change_regenerate_title
                MessageChange.Edit -> Res.string.chat_change_edit_title
                else -> Res.string.chat_change_last_title
            },
        ),
        message = when (shown?.first) {
            MessageChange.Branch -> stringResource(Res.string.chat_change_branch_message)
            MessageChange.Regenerate -> pluralStringResource(Res.plurals.chat_change_regenerate_message, discarded, discarded)
            MessageChange.Edit -> pluralStringResource(Res.plurals.chat_change_edit_message, discarded, discarded)
            else -> stringResource(Res.string.chat_change_last_message)
        },
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(
                stringResource(
                    when (shown?.first) {
                        MessageChange.Branch -> Res.string.chat_branch
                        MessageChange.Regenerate -> Res.string.chat_regenerate
                        else -> Res.string.chat_edit
                    },
                ),
                onClick = {
                    onDismiss()
                    when (pending?.first) {
                        MessageChange.Branch -> actions.branchFrom(pending.second)
                        MessageChange.EditLastPrompt -> actions.editLastPrompt(pending.second)
                        MessageChange.Regenerate -> actions.regenerate(pending.second)
                        MessageChange.Edit -> actions.startEdit(pending.second)
                        null -> {}
                    }
                },
            )
        },
    )
}

private val ReplyGap = 12.dp

private class ReplyGrowth(
    val row: Modifier = Modifier,
    val paragraph: Modifier = Modifier,
    val followingMedia: Modifier = Modifier,
)

/** Only a completed reply gaining text should move. Streaming, restored and recycled rows open normally. */
@Composable
private fun lateParagraph(text: String, streaming: Boolean, onFrame: () -> Unit): ReplyGrowth {
    if (streaming) return ReplyGrowth()
    var previous by remember { mutableStateOf(text) }
    var textHeight by remember { mutableIntStateOf(0) }
    var emptyHeight by remember { mutableIntStateOf(0) }
    val start = remember(text) {
        if (text.length > previous.length && text.startsWith(previous)) {
            if (previous.isBlank()) 0.takeIf { emptyHeight > 0 } else textHeight.takeIf { it > 0 }
        } else null
    }
    SideEffect { previous = text }
    if (text.isBlank()) return ReplyGrowth(row = Modifier.onSizeChanged { emptyHeight = it.height })

    // Open the text itself so the existing picture and actions stay visible. A first caption
    // also adds spacing and reply controls, so bring those in on the same clock.
    val progress = if (start == null) null else key(text) { revealProgress { onFrame() } }
    val measured = Modifier.onSizeChanged { textHeight = it.height }
    if (progress == null || start == null) return ReplyGrowth(paragraph = measured)
    val paragraph = measured.then(replyReveal(start, progress))
    if (start > 0) return ReplyGrowth(paragraph = paragraph)

    // The paragraph already reports its animated height. Only interpolate the remaining growth.
    val row = replyReveal(emptyHeight, progress) { textHeight }
    val followingMedia = Modifier.offset {
        IntOffset(0, -lerp(ReplyGap.roundToPx(), 0, progress.value))
    }
    return ReplyGrowth(row, paragraph, followingMedia)
}

@Composable
internal fun revealProgress(onFrame: (Float) -> Unit): State<Float>? {
    val progress = remember { Animatable(0f) }
    val anchor by rememberUpdatedState(onFrame)
    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(440)) { anchor(value) }
    }
    val finished by remember { derivedStateOf { progress.value == 1f } }
    return if (finished) null else progress.asState()
}

internal fun replyReveal(
    start: Int,
    progress: State<Float>?,
    outer: Boolean = false,
    fromBottom: Boolean = false,
    revealed: () -> Int = { 0 },
): Modifier {
    if (progress == null) return Modifier
    // The exchange rail and search outline extend into the side margins.
    val clip = if (!outer) Modifier.clipToBounds() else Modifier.drawWithContent {
        val margin = 16.dp.toPx()
        clipRect(left = -margin, right = size.width + margin) { this@drawWithContent.drawContent() }
    }
    return clip.layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        val visible = lerp((start + revealed()).coerceAtMost(child.height), child.height, progress.value)
        layout(child.width, visible) {
            child.placeRelativeWithLayer(0, if (fromBottom) visible - child.height else 0) {
                if (start == 0) alpha = progress.value
            }
        }
    }
}

private val ToolActivity.eligiblePluginResult: PluginResultRef?
    get() = if (completed && risk == null && !failed && !earlier) pluginResult else null

/**
 * Tracks a reply's media cache scope so unrelated tool completions during streaming do not trigger
 * repeated re-downloads, while same-turn re-deliveries and turn completion after tools still pick
 * up overwritten gateway images. Once settled, the scope is deterministic for remount cache hits.
 */
internal class ReplyMediaScopeTracker(private val messageKey: String) {
    private var liveTools = -1
    private var liveMentions = 0

    fun scopeFor(streaming: Boolean, hasGatewayImage: Boolean, mentions: Int, completedTools: Int): String {
        val revision = if (!hasGatewayImage) {
            0
        } else if (streaming) {
            if (liveTools < 0) {
                liveTools = completedTools
                liveMentions = mentions
            } else if (mentions > liveMentions) {
                liveMentions = mentions
                if (completedTools > liveTools) liveTools = completedTools
            }
            liveTools
        } else {
            completedTools
        }
        return if (revision == 0) messageKey else "$messageKey#$revision"
    }
}

private fun gatewayMediaDeliveryCount(text: String, media: List<ReplyMedia>): Int {
    val sources = media.filter { it.isImage && it.onGateway && !it.generated }
    if (sources.isEmpty()) return 0
    return sources.sumOf { item ->
        countSubstring(text, "MEDIA:${item.source}") + countMarkdownSource(text, item.source)
    }
}

private fun countMarkdownSource(text: String, source: String): Int {
    if (source.isEmpty()) return 0
    var count = 0
    var index = text.indexOf(source)
    while (index >= 0) {
        var before = index - 1
        if (before >= 0 && text[before] == '<') before--
        while (before >= 0 && (text[before] == ' ' || text[before] == '\t')) before--
        val after = index + source.length
        val endOk = after < text.length &&
            (text[after] == ')' || text[after] == '>' || text[after] == ' ' || text[after] == '\t')
        if (before >= 1 && text[before] == '(' && text[before - 1] == ']' && endOk) count++
        index = text.indexOf(source, after)
    }
    return count
}

private fun countSubstring(text: String, needle: String): Int {
    if (needle.isEmpty()) return 0
    var count = 0
    var index = text.indexOf(needle)
    while (index >= 0) {
        count++
        index = text.indexOf(needle, index + needle.length)
    }
    return count
}

@Composable
private fun PluginResultView(session: ResultSession, tool: ToolActivity, ref: PluginResultRef) {
    if (ref in session.dismissed) return
    val row = remember { Any() }
    DisposableEffect(session, ref) {
        session.attach(ref, tool, row)
        onDispose { session.detach(ref, row) }
    }
    val entry = session.visible[ref] ?: return
    if (entry.rows.isNotEmpty() && entry.rows.first() !== row) return
    val snapshot = entry.snapshot ?: return
    if (snapshot.text.isBlank() && snapshot.media.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(snapshot.owner, style = Theme[typography][caption], color = Theme[colors][textTertiary], modifier = Modifier.weight(1f))
            IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_dismiss), onClick = { session.dismissed.add(ref) })
        }
        // Literal text cannot open a widget or ask the gateway for a file.
        if (snapshot.text.isNotBlank()) Text(snapshot.text, style = Theme[typography][bodySmall])
        if (snapshot.media.isNotEmpty()) ReplyMediaList(
            snapshot.media,
            imageState = entry.gallery,
            mediaScope = "${ref.tool}:${ref.id}:${snapshot.revision}",
        )
        if (snapshot.form != null) {
            val action = remember(session, PluginFormBindingKey(snapshot), entry) {
                session.forms?.result(ref, snapshot) {
                    entry.snapshot === snapshot && session.visible[ref] === entry && ref !in session.dismissed && entry.rows.isNotEmpty()
                }
            }
            if (action != null) PluginControls(action)
        }
    }
}

@Composable
internal fun AssistantReply(
    message: ChatMessage.Assistant,
    onBranch: (() -> Unit)?,
    /** Drops this reply and what follows and sends its prompt again; null when it can't. */
    onRegenerate: (() -> Unit)?,
    /** The newest reply, which comments call "your last reply". */
    last: Boolean,
    /** The chat's generated pictures' paths that can't be loaded, taken out wherever they're repeated. */
    unservable: List<GeneratedImage> = emptyList(),
    /** This reply is being read aloud: Stop shows in place of Read aloud. */
    reading: Boolean = false,
    /** This reply's reading is held where it is: Resume shows in place of Pause. */
    readingPaused: Boolean = false,
    /** Reads the reply's text, as shown, aloud; null when it can't be now. */
    onReadAloud: ((String) -> Unit)? = null,
    onStopReading: () -> Unit = {},
    /** Sets or clears the user's reaction on this stored reply; null when it can't be now. */
    onReact: ((ReplyReaction) -> Unit)? = null,
    /** Quotes this reply in the composer, to answer it; null when it can't be now. */
    onReply: ((String) -> Unit)? = null,
    onPauseReading: () -> Unit = {},
    onResumeReading: () -> Unit = {},
    onOpenReplyThread: (() -> Unit)? = null,
    threadCount: Int = 0,
    showLiveTools: Boolean = true,
    galleryAtEnd: Boolean = last,
    previews: MutableMap<String, ReplyPreviews>? = null,
    following: () -> Boolean = { last },
    onPreviewFrame: (Int) -> Unit = {},
    onRevealFrame: () -> Unit = {},
) {
    val settings = LocalAppSettings.current
    val showReasoning = settings.showReasoning && message.reasoning.isNotBlank()
    // Messages to other bots get their own line below, so they aren't listed again among the tools.
    val listedTools = message.tools.filter { it.name != MESSAGE_AGENT_TOOL }
    val showTools = settings.showToolActivity && listedTools.isNotEmpty() && (!message.streaming || showLiveTools)
    val routine = message.silentRoutine?.event as? TranscriptEvent.Routine
    // Pictures and files the reply delivered show as themselves, not as Markdown a renderer can't load.
    // Pictures image_generate made show where it ran, as on Desktop: the model may never name them.
    val generated = remember(message.tools) { message.tools.mapNotNull { it.generatedImage }.distinctBy { it.source } }
    val shownText = if (message.streaming && TranscriptRows.mayBeSilence(message.text)) "" else message.text
    // Phone actions the agent proposed show as tiles under the reply, not as text (PhoneActionTilesRow.kt).
    val tilesOn = settings.phoneTools3.actionTiles
    val visibleText = remember(shownText, tilesOn) { phoneTilesText(shownText, tilesOn) }
    // GenUI boards show as cards under the reply, not as their ::blocks tags (GenUiBoard.kt).
    val genUi = rememberGenUiReplyBoards(visibleText)
    val (text, media) = remember(genUi.text, generated, unservable) { extractReplyMedia(genUi.text, generated + unservable) }
    val generatedMedia = remember(generated) { generated.map { it.asMedia() } }
    val gallery = remember(generatedMedia, media) { replyGalleryImages(generatedMedia + media) }
    val imageState = remember(message.key) { ReplyImageGalleryState() }
    val scopeTracker = remember(message.key) { ReplyMediaScopeTracker(message.key) }
    val completedTools = message.tools.count { it.completed }
    val hasGatewayImage = remember(media) { media.any { it.isImage && it.onGateway && !it.generated } }
    val mediaMentions = remember(visibleText, hasGatewayImage, media) {
        if (hasGatewayImage) gatewayMediaDeliveryCount(visibleText, media) else 0
    }
    val mediaScope = scopeTracker.scopeFor(message.streaming, hasGatewayImage, mediaMentions, completedTools)
    val reveal = imageState.reveal(gallery.isNotEmpty(), galleryAtEnd, onRevealFrame)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    // A desktop's right-click on a reply offers what its icons do, as a prompt's does; with part of it selected,
    // the right-click is the selection's.
    val selection = remember { SelectionProbe() }
    var contextMenuOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val actionable = !message.streaming && (text.isNotBlank() || genUi.boards.isNotEmpty())
    val copyText = remember(message.commentary, text) { message.transcriptText(text) }
    val copyable = !message.streaming && copyText.isNotBlank()
    val canMenu = isDesktop && copyable
    // Copy also offers the reply's pictures, by the gallery's sources, so a picture repeated is offered once.
    val copyImages = if (message.streaming) emptyList() else gallery
    val showCopy = copyable || copyImages.isNotEmpty()
    // A reply of only code or files has nothing to say, in either menu.
    val speakable = remember(text, actionable) { actionable && readAloudText(text).isNotEmpty() }
    // Said by the menu and the icons alike; read here, as the menu is built outside composition.
    val copyLabel = stringResource(Res.string.chat_copy)
    val regenerateLabel = stringResource(Res.string.chat_regenerate)
    val branchLabel = stringResource(Res.string.chat_branch_here)
    val stopReadingLabel = stringResource(Res.string.chat_stop_reading)
    val pauseReadingLabel = stringResource(Res.string.chat_pause_reading)
    val resumeReadingLabel = stringResource(Res.string.chat_resume_reading)
    val readAloudLabel = stringResource(Res.string.chat_read_aloud)
    val replyLabel = stringResource(Res.string.chat_reply)
    val replyCommentLabel = stringResource(Res.string.chat_select_comment)
    val replyCommentHost = LocalCommentHost.current
    val threadAction = onOpenReplyThread?.let {
        val label = if (threadCount > 0) stringResource(Res.string.chat_view_reply_thread, threadCount)
            else stringResource(Res.string.chat_reply_in_thread)
        RowMenuItem(label, Glyphs.MessageSquare, run = it)
    }
    if (canMenu) {
        RowContextMenu(contextMenuOpen, onDismiss = { contextMenuOpen = false }) {
            listOfNotNull(
                threadAction,
                onReply?.takeIf { actionable }?.let { reply -> RowMenuItem(replyLabel, Glyphs.MessageSquareReply) { reply(text) } },
                RowMenuItem(copyLabel, Glyphs.Copy) { scope.launch { clipboard.setClipEntry(plainTextClipEntry(copyText)) } },
                onRegenerate?.takeIf { actionable }?.let { RowMenuItem(regenerateLabel, Glyphs.RefreshCw, run = it) },
                onBranch?.takeIf { actionable }?.let { RowMenuItem(branchLabel, Glyphs.GitBranch, run = it) },
                if (reading) RowMenuItem(if (readingPaused) resumeReadingLabel else pauseReadingLabel, if (readingPaused) Glyphs.Play else Glyphs.Pause, run = if (readingPaused) onResumeReading else onPauseReading)
                else null,
                if (reading) RowMenuItem(stopReadingLabel, Glyphs.Square, run = onStopReading)
                else onReadAloud?.takeIf { speakable }?.let { read -> RowMenuItem(readAloudLabel, Glyphs.Volume2) { read(text) } },
            )
        }
    }
    val growth = lateParagraph(text, message.streaming, onRevealFrame)
    // From an empty reply, so the first tool opens as gently as subsequent steps.
    val liveSteps = remember(message.key) { message.streaming }
    val easeTools = message.silentBackground || (liveSteps && text.isBlank() && !showReasoning && generated.isEmpty())
    Column(
        Modifier.fillMaxWidth()
            .then(if (easeTools) Modifier.animateContentSize(tween(320)) else Modifier)
            .then(growth.row)
            .then(if (isDesktop) Modifier.hoverable(hover) else Modifier)
            .then(if (canMenu) Modifier.onSecondaryPress(unless = { selection.hasSelection }) { contextMenuOpen = true } else Modifier),
        verticalArrangement = Arrangement.spacedBy(ReplyGap),
    ) {
        // Under way with nothing to read yet: a half moon where the first line will stand. What is being done is said in
        // the chat's head and over the composer.
        if (message.streaming && !message.silentBackground && text.isBlank() && !showReasoning && !showTools &&
            message.commentary.isEmpty() && generatedMedia.isEmpty()
        ) {
            Box(Modifier.height(26.dp), contentAlignment = Alignment.Center) { PhaseMark(0.5f, tone = PhaseTone.Working) }
        }
        // Named the way the agent will know it: the newest reply, or an older one by its first words.
        val source = remember(message.key, text, last) {
            CommentSource(
                messageKey = message.key,
                label = if (last) LAST_REPLY else "your earlier reply that starts “${openingWords(text)}”",
                markdown = text,
            )
        }
        // The reply in the order the model worked in, when it said or thought something between its calls; a reply
        // that only ran calls and then answered reads the same either way, and keeps the usual shape.
        val ordered = remember(message.toolAnchors, message.text, message.reasoning, message.tools) { message.replyBlocks() }
            ?.takeIf { routine == null && !message.silentBackground && text.isNotBlank() && it.interleaved() }
        if (ordered != null) {
            ReplyOrderBlocks(
                ordered, message, showReasoning = settings.showReasoning, showTools = settings.showToolActivity,
                media = generated + unservable, source = source, selection = selection,
                lastParagraph = if (isDesktop) growth.paragraph.pointerHoverIcon(PointerIcon.Text) else growth.paragraph,
            )
        }
        // What's happening now is said once, above the composer; the reply keeps only what it's made of.
        if (ordered == null && showReasoning && (!showTools || routine == null)) Reasoning(message.reasoning, message.streaming, message.key, seconds = message.thoughtSeconds(),
            onOpen = LocalOpenThreadReasoning.current?.let { open -> { open(message.key) } })
        message.commentary.forEach { update ->
            MarkdownText(remember(update) { linkFileUris(update) })
        }
        // While the turn runs its finished steps are listed as they land; once it ends they fold into the timeline.
        if (ordered == null && showTools) {
            if (message.streaming && !LocalAppSettings.current.readingMode) LiveSteps(listedTools, message.key)
            else Tools(
                listedTools, message.key, silent = message.silentBackground, routine = routine,
                reasoning = message.reasoning.takeIf { routine != null && showReasoning },
            )
        }
        // "4 commands · 6.1 s · 1 failed", opening the run's command transcript (CommandTranscript.kt).
        if (showTools && !message.streaming) CommandRunMarker(message)
        LocalResultSession.current?.let { session ->
            message.tools.forEach { tool ->
                tool.eligiblePluginResult?.let { ref ->
                    key(session, tool.id, ref) { PluginResultView(session, tool, ref) }
                }
            }
        }
        if (generatedMedia.isNotEmpty()) ReplyMediaList(
            generatedMedia, gallery, imageState = imageState,
            messageKey = message.key, mediaScope = mediaScope, reveal = reveal,
        )
        // Shown whatever the tool-activity setting: the work happens out of sight, in other agents.
        DelegationActivity(message.tools.filter { it.name == "delegate_task" }, message.key)
        // Messages to other bots, said whatever the tool-activity setting: they're part of the conversation.
        message.tools.filter { it.name == MESSAGE_AGENT_TOOL }.forEach { MessagedLine(it) }
        if (ordered == null && text.isNotBlank()) {
            // Not while it streams: the text and its blocks are still changing under the selection.
            CommentableSelection(source.takeUnless { message.streaming }, selection) {
                // Streamed text flows in at the user's pace, when they chose one (Markdown3Reveal.kt).
                Markdown3Revealed(text, message.streaming, message.key) { shown, revealing ->
                    // A bare file name the turn read or changed links to it (replyviews5/FileMentions5.kt).
                    val mentions = dev.hermeskotlin.ui.replyviews5.rememberFileMentionPaths5(message)
                    MarkdownText(
                        remember(shown, mentions) { dev.hermeskotlin.ui.replyviews5.linkFileMentions5(linkFileUris(shown), mentions) },
                        modifier = if (isDesktop) growth.paragraph.pointerHoverIcon(PointerIcon.Text) else growth.paragraph,
                        streaming = message.streaming || revealing,
                    )
                }
            }
        }
        if (!message.streaming) PhoneActionTilesRow(message.text, tilesOn)
        // How sure it sounds, its sources, memory and tools, when the user asked for them (Markdown3ReplyChips.kt).
        Markdown3ReplyChips(message, text)
        // The pages its web searches found, as chips (replyviews5/ReplySourcesRow5.kt).
        dev.hermeskotlin.ui.replyviews5.ReplySourcesRow5(message)
        // Reply choices, files changed, video cards (replycards/ReplyCardsUnderReply.kt).
        dev.hermeskotlin.ui.replycards.ReplyCardsUnderReply(message, text, last)
        // Screens the agent drew, under what it said and whatever the tool-activity setting: they're for the user to answer.
        val screens = LocalScreenViews.current
        message.tools.forEach { call ->
            screens.byCall[call.id]?.let { view ->
                key(call.id) { AgentScreenCard(view, open = call.id in screens.open, askedEarlier = call.id in screens.earlier) }
            }
        }
        if (settings.showLinkPreviews && !message.streaming) {
            LinkPreviewCards(text, message.key, previews, following, onPreviewFrame)
        }
        if (media.isNotEmpty()) ReplyMediaList(
            media, gallery, showGallery = generatedMedia.isEmpty(), imageState = imageState,
            messageKey = message.key, mediaScope = mediaScope, reveal = reveal, modifier = growth.followingMedia,
        )
        GenUiReplyBoardCards(genUi, message.key, message.streaming)
        when (message.outcome) {
            // Its icon stands on the first line, as the warning's does: an error can run to several.
            TurnOutcome.Error -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                UnstyledIcon(Glyphs.CircleAlert, contentDescription = null, tint = Theme[colors][danger], modifier = Modifier.padding(top = 2.dp).size(16.dp))
                val error = message.error?.let { dev.hermeskotlin.ui.sessions.spendMessage(it) } ?: stringResource(Res.string.chat_turn_failed)
                CopyableOnDesktop { Text(error, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
            }
            TurnOutcome.Interrupted -> Text(stringResource(Res.string.chat_stopped), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            else -> Unit
        }
        message.warning?.let { warningText ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                UnstyledIcon(Glyphs.TriangleAlert, contentDescription = null, tint = Theme[colors][warning], modifier = Modifier.padding(top = 2.dp).size(16.dp))
                CopyableOnDesktop { Text(warningText, style = Theme[typography][bodySmall], color = Theme[colors][warning]) }
            }
        }
        // Another model's answer to the same question, when one was asked for (ReplyModelActions.kt).
        ReplyComparisonCard(message)
        // A turn cut short (length limit, out of steps): Continue (chatextras4/CutShortCard.kt).
        dev.hermeskotlin.ui.chatextras4.ChatExtras4CutShort(message, last)
        val actions = if (actionable) listOfNotNull(
            onReply?.let { reply -> RowMenuItem(replyLabel, Glyphs.MessageSquareReply) { reply(text) } },
            compareMessageItem(message).takeIf { text.isNotBlank() },
            // The selection toolbar's Comment can sit in Android's overflow behind other apps' actions; from here the
            // comment is on all of the reply (upstream #749). Only where a comment can be started.
            replyCommentHost?.takeIf { text.isNotBlank() }?.let { host ->
                RowMenuItem(replyCommentLabel, Glyphs.MessageSquare) { host.onSelection(SelectionAction.Comment, source, SelectionAnchor.whole(text)) }
            },
            onBranch?.let { RowMenuItem(branchLabel, Glyphs.GitBranch, run = it) },
            onRegenerate?.let { RowMenuItem(regenerateLabel, Glyphs.RefreshCw, run = it) },
            onReadAloud?.takeIf { !reading && speakable }?.let { read -> RowMenuItem(readAloudLabel, Glyphs.Volume2) { read(text) } },
        ) + spoken4ListeningItems(message, text, speakable) + replyModelItems(message) + dev.hermeskotlin.ui.chats3.chats3MessageItems(message) + dev.hermeskotlin.ui.proactive.miniAppReplyItems(text) +
            dev.hermeskotlin.ui.files.filesReplyItems(message, text, mediaScope) + dev.hermeskotlin.ui.chatextras4.chatextras4ReplyItems(message, text) +
            dev.hermeskotlin.ui.replycards.replyFormatItems(message, text) +
            // Links (N) and Code blocks (N) of this reply (chat5/ChatLists5Sheet.kt).
            dev.hermeskotlin.ui.chat5.chat5ReplyListItems(message, text) +
            dev.hermeskotlin.ui.composer3.composer3MessageItems(message) + dev.hermeskotlin.ui.chatnav4.sideChatReplyItems(text) else emptyList()
        val react = onReact.takeIf { !message.streaming && message.reactionRowId != null }
        val reaction = message.userReaction.takeUnless { message.streaming }
        val hasMore = actions.isNotEmpty() || react != null
        if (showCopy || threadAction != null || react != null || reaction != null || reading || (hasMore && genUi.boards.isNotEmpty())) {
            var keysInside by remember { mutableStateOf(false) }
            var moreOpen by remember { mutableStateOf(false) }
            LaunchedEffect(hasMore) { if (!hasMore) moreOpen = false }
            val shown = !isDesktop || last || hovered || keysInside || (moreOpen && hasMore) || reading
            // A desktop shows the row on the newest reply and under the pointer; older replies read without it. It only
            // fades, so nothing moves as the pointer passes and Tab still reaches it (one with the keyboard in it stays
            // shown); faded out, it isn't read out either. The chosen reaction stays shown on every reply.
            val alpha by animateFloatAsState(if (shown) 1f else 0f, label = "reply actions")
            // Faded out, it takes no taps either: a touchscreen never hovers to show it first.
            val hidden = if (shown) Modifier else Modifier.clearAndSetSemantics {}.ignoringPresses()
            val moreLabel = stringResource(Res.string.chat_reply_more)
            val desktop = LocalDesktopLayout.current
            val target = if (desktop) 32.dp else MinTouchTarget
            val glyph = if (desktop) 18.dp else 20.dp
            val overhang = (target - glyph) / 2
            val keySize = Modifier.size(target)
            // Quiet keys from the page's margin, where the first glyph's edge stands, and what the reply took at the far
            // end or, where a phone has no room for both, under them. Only the newest reply has the keys for hearing it
            // and for having it written again; More holds them on every one.
            Beside(
                start = {
                    Row(
                        Modifier.offset(x = -overhang).onFocusChanged { keysInside = it.hasFocus }.focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(if (desktop) 4.dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showCopy) Box(hidden.alpha(alpha)) {
                            ReplyCopyButton(copyText, copyImages, imageState, copyLabel, glyph, keySize, mediaScope)
                        }
                        if (threadAction != null) {
                            if (threadCount > 0) ThreadKey(threadAction, threadCount, target, glyph)
                            else Box(hidden.alpha(alpha)) { ReplyAction(threadAction.icon, threadAction.label, threadAction.run, keySize, glyph) }
                        }
                        if (reading) {
                            if (readingPaused) ReplyAction(Glyphs.Play, resumeReadingLabel, onResumeReading, keySize, glyph)
                            else ReplyAction(Glyphs.Pause, pauseReadingLabel, onPauseReading, keySize, glyph)
                            ReplyAction(Glyphs.Square, stopReadingLabel, onStopReading, keySize, glyph)
                        } else if (last && actionable) {
                            if (speakable) onReadAloud?.let { read -> ReplyAction(Glyphs.Volume2, readAloudLabel, { read(text) }, keySize, glyph) }
                            onRegenerate?.let { ReplyAction(Glyphs.RefreshCw, regenerateLabel, it, keySize, glyph) }
                        }
                        if (hasMore) Box(hidden.alpha(alpha)) {
                            ReplyMoreMenu(
                                actions, moreLabel, false, moreOpen, { moreOpen = it },
                                onReact = react, selectedReaction = reaction,
                            )
                        }
                        if (reaction != null) ReplyReactionBadge(reaction, glyph, Modifier.padding(horizontal = 6.dp))
                    }
                },
                // That another model than the one picked wrote it is worth knowing without looking for it.
                end = { ReplyFacts(message, if (message.answeredByFallback) Modifier else hidden.alpha(alpha)) },
                // The glyphs stand 14 dp under the words, whatever room the keys keep round them.
                modifier = Modifier.fillMaxWidth().trimTop(ReplyGap + overhang - 14.dp),
                gap = 10.dp,
                onBaseline = false,
            )
        } else ReplyFacts(message)
    }
}

/** The way into a reply's thread, with how many replies are in it. */
@Composable
private fun ThreadKey(action: RowMenuItem, count: Int, height: Dp, glyph: Dp) {
    Row(
        Modifier
            .height(height)
            .handCursor()
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = action.run)
            .semantics { contentDescription = action.label }
            .padding(horizontal = (height - glyph) / 2),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(action.icon, contentDescription = null, tint = Theme[colors][textSecondary], modifier = Modifier.size(glyph))
        Text(count.toString(), style = Theme[typography][caption], color = Theme[colors][textSecondary])
    }
}

/** Swallows presses before the children see them, so a faded-out control can't be tapped unseen. */
private fun Modifier.ignoringPresses(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { if (it.pressed || it.previousPressed) it.consume() }
        }
    }
}

/**
 * Who's speaking above a reply where one may ask: the chat's bot (or Hermes, as its own world), and when it finished. The
 * name is in the text's own colour; the time stays quiet after it, and a long name gives way to it.
 */
@Composable
internal fun ReplyHeader(epochSeconds: Double?) {
    val speaker = LocalReplySpeaker.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (speaker != null) DecodedBotAvatar(speaker.face, LocalReplySpeakerPicture.current, size = 20.dp) else World("Hermes", size = 20.dp)
        Text(
            speaker?.name ?: "Hermes",
            modifier = Modifier.weight(1f, fill = false),
            style = Theme[typography][label],
            color = Theme[colors][textColor],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        MessageTimeLabel(epochSeconds)
    }
}

/** One of the quiet keys of a message, [modifier] giving its size. */
@Composable
private fun ReplyAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier, glyph: Dp = 16.dp) {
    IconButton(icon, contentDescription = contentDescription, onClick = onClick, modifier = modifier, tint = Theme[colors][textTertiary], iconSize = glyph)
}

/** When a prompt was sent or a reply finished, in small type; nothing when the setting is off or there's no time. */
@Composable
internal fun MessageTimeLabel(epochSeconds: Double?, modifier: Modifier = Modifier) {
    if (!LocalAppSettings.current.showTimestamps || epochSeconds == null) return
    val use24Hour = uses24HourClock()
    val label = remember(epochSeconds, use24Hour) { messageTime(epochSeconds, use24Hour) }
    if (label.isEmpty()) return
    val style = Theme[typography][caption].tabular()
    if (isDesktop) {
        // The short label ("Mon 14:05") in full while the pointer rests on it, as desktop chat apps show it.
        val full = remember(epochSeconds, use24Hour) { fullMessageTime(epochSeconds, use24Hour) }
        Tooltip(full, modifier) { Text(label, style = style, color = Theme[colors][textTertiary]) }
    } else {
        Text(label, style = style, color = Theme[colors][textTertiary], modifier = modifier)
    }
}

/** A session notice between the messages: a quiet line on their margin, by its colour and size not one of them. */
@Composable
private fun NoticeLine(message: ChatMessage.Notice) {
    CopyableOnDesktop { Text(message.text, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
}

/**
 * "New messages", above the first message that came since the chat was last read: a heading in the serif as a day's is
 * (DaySeparator5.kt), with the lit moon new things have everywhere, so the eye stops there.
 */
@Composable
private fun UnreadDivider(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhaseMark(1f)
        Text(stringResource(Res.string.chat_new_messages), style = Theme[typography][section], color = Theme[colors][textColor])
    }
}

/**
 * Hide generated follow-ups unless their delivery needs attention, and omit finished replies whose only
 * content is reasoning when the reasoning setting is off.
 */
internal fun List<ChatMessage>.withoutBlankReplies(
    showReasoning: Boolean,
    showTools: Boolean = true,
    cardAnchors: List<String> = emptyList(),
    showUsage: Boolean = true,
): List<ChatMessage> =
    filterIndexed { index, it ->
        if (it is ChatMessage.User) return@filterIndexed !it.hidden || it.check != null
        if (showTools && it is ChatMessage.Event && it.event is TranscriptEvent.Routine) {
            val next = getOrNull(index + 1) as? ChatMessage.Assistant
            if (next?.silentRoutine == it && next.tools.any { tool -> tool.name != MESSAGE_AGENT_TOOL }) {
                return@filterIndexed false
            }
        }
        // With tools hidden the progress panel is enough until there is something to read.
        if (!showTools && it is ChatMessage.Assistant && it.key !in cardAnchors && it.commentary.isEmpty() &&
            (!showUsage || it.usage == null) && it.reactionRowId == null && it.userReaction == null &&
            (it.streaming || it.silentBackground || (it.outcome == TurnOutcome.Complete && it.tools.isNotEmpty())) &&
            (it.text.isBlank() || (it.streaming && TranscriptRows.mayBeSilence(it.text))) &&
            it.error == null && it.warning == null && (!showReasoning || it.reasoning.isBlank()) && it.tools.none { tool ->
                tool.agentScreen != null || tool.generatedImage != null || tool.eligiblePluginResult != null ||
                    tool.name == MESSAGE_AGENT_TOOL || tool.name == "delegate_task"
            }) return@filterIndexed false
        !(!showReasoning && it is ChatMessage.Assistant && !it.streaming && it.text.isBlank() && it.commentary.isEmpty() && it.tools.isEmpty() && it.error == null &&
            it.warning == null && it.outcome != TurnOutcome.Error && it.outcome != TurnOutcome.Interrupted)
    }

/**
 * The first message newer than [readUpTo] (epoch seconds) that the person would call new: a reply, a prompt
 * from elsewhere, or another bot's row. A reply counts once it has words to read (not a silence or only tool steps);
 * one without a time (still streaming) counts as new.
 * Null when every message is older, or when nothing in [messages] is new.
 */
internal fun firstUnreadKey(messages: List<ChatMessage>, readUpTo: Double): String? =
    messages.firstOrNull { it.isNewerThan(readUpTo) }?.key

/**
 * The message the "New messages" line sits on: the one placed for this visit ([unreadFrom]), or the first new message
 * now once that one is gone or no longer new. A running turn's saved step folds into the live reply that repeats it,
 * and splits off the answer before it when its prompt doesn't show, which leaves that answer's key and time.
 */
internal fun unreadLineKey(messages: List<ChatMessage>, unreadFrom: String?, readUpTo: Double?): String? {
    if (unreadFrom == null || readUpTo == null) return unreadFrom
    if (messages.firstOrNull { it.key == unreadFrom }?.isNewerThan(readUpTo) == true) return unreadFrom
    return firstUnreadKey(messages, readUpTo)
}

/** What to do next about the "New messages" line, given what is loaded so far. */
internal sealed interface UnreadLineStep {
    /** Every loaded message is new and there's more history: fetch an older page first. */
    data object LoadOlder : UnreadLineStep

    /** No line: nothing is new, or the first new message is beyond the pages worth fetching. */
    data object None : UnreadLineStep

    /** The line goes above the message [key]. */
    data class Above(val key: String) : UnreadLineStep
}

/**
 * Where the line goes once [pagesLoaded] older pages have been fetched. Past [UNREAD_PAGE_LIMIT] pages with
 * everything still new, the first new message is further back still, so a line above the oldest loaded one
 * would be in the wrong place (loading more would show new messages above it). Then there's no line at all
 * and the chat opens at the bottom, as it did before the line existed.
 */
internal fun unreadLineStep(messages: List<ChatMessage>, readUpTo: Double, olderMessages: Boolean, pagesLoaded: Int): UnreadLineStep {
    if (needsOlderForUnread(messages, readUpTo, olderMessages)) {
        return if (pagesLoaded < UNREAD_PAGE_LIMIT) UnreadLineStep.LoadOlder else UnreadLineStep.None
    }
    return firstUnreadKey(messages, readUpTo)?.let(UnreadLineStep::Above) ?: UnreadLineStep.None
}

/**
 * Whether the line can't be placed yet: every loaded message is new and the conversation goes back further,
 * so the first new message may be on an older page.
 */
internal fun needsOlderForUnread(messages: List<ChatMessage>, readUpTo: Double, olderMessages: Boolean): Boolean =
    olderMessages && messages.firstNotNullOfOrNull { it.sentAt }?.let { it > readUpTo } != false

/**
 * When a prompt, a reply or another bot's message happened (epoch seconds); null for other rows and for a
 * reply still streaming.
 */
internal val ChatMessage.sentAt: Double?
    get() = when (this) {
        is ChatMessage.User -> timestamp
        is ChatMessage.Assistant -> timestamp
        is ChatMessage.Event -> timestamp.takeIf { event is TranscriptEvent.FromBot }
        else -> null
    }

private fun ChatMessage.isNewerThan(readUpTo: Double): Boolean = when (this) {
    is ChatMessage.User -> (timestamp ?: return false) > readUpTo + UNREAD_SLACK_SECONDS
    // Anchor the line before the first streamed word and keep it for finished replies with public text.
    is ChatMessage.Assistant -> (streaming || text.replyTextOrNull() != null || commentary.isNotEmpty()) &&
        (timestamp ?: Double.MAX_VALUE) > readUpTo + UNREAD_SLACK_SECONDS
    // Another bot writing in is news even when this bot stays silent. The machinery's own rows (deliveries,
    // routines, failures) aren't: the line goes above something the person would want to read.
    is ChatMessage.Event -> event is TranscriptEvent.FromBot && (timestamp ?: return false) > readUpTo + UNREAD_SLACK_SECONDS
    else -> false
}

/** Same slack as the sidebar's unread dot: the gateway and the phone round times differently. */
private const val UNREAD_SLACK_SECONDS = 1.0

/** How many older pages are fetched at most to find where the new messages start. */
internal const val UNREAD_PAGE_LIMIT = 5

/**
 * A slash command and what it printed, which only this device keeps: the command as it was typed, on the page's margin, and
 * under it the output on a recessed ground whose words stand on that margin too.
 */
@Composable
private fun CommandOutput(message: ChatMessage.Command, onDismiss: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        // As tall as its key from the start, so nothing moves as the small moon gives way to the cross.
        Row(
            Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                message.command,
                style = Theme[typography][code].copy(fontWeight = FontWeight.Medium),
                color = Theme[colors][textSecondary],
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            when {
                message.running -> Spinner(Modifier.size(12.dp))
                message.canDismiss -> IconButton(
                    Glyphs.X,
                    contentDescription = stringResource(Res.string.chat_dismiss),
                    onClick = onDismiss,
                    modifier = Modifier.offset(x = keyOverhang(DISMISS_GLYPH)),
                    iconSize = DISMISS_GLYPH,
                )
            }
        }
        if (message.output.isNotEmpty()) {
            val source = remember(message.key, message.command) {
                CommentSource(message.key, "the output of `${message.command}`", code = true)
            }
            val air = PageGutter - PageCardSide
            Box(
                Modifier
                    .reach(air, air)
                    .background(Theme[colors][well], RoundedCornerShape(Theme[radii][radiusMedium]))
                    .padding(horizontal = air, vertical = 12.dp),
            ) {
                CommentableSelection(source.takeUnless { message.running }) {
                    Text(
                        AnnotatedString(message.output).withHighlights(LocalTextHighlights.current, highlightColor()),
                        style = Theme[typography][code],
                        color = if (message.failed) Theme[colors][danger] else Theme[colors][textColor],
                    )
                }
            }
        }
    }
}

/**
 * The `/` list over a composer: commands, skills and argument choices, best match first. It is on a solid pane, which
 * needs nothing of [hazeState].
 */
@Composable
internal fun SlashSuggestions(
    suggestions: List<SlashSuggestion>,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    marked: Int,
    onPick: (SlashSuggestion) -> Unit,
    onMark: ((Int) -> Unit)? = null,
) {
    val historyWord = stringResource(Res.string.gwadmin_prompt_history_group)
    val mostUsedWord = stringResource(Res.string.composer3_slash_most_used)
    val list = rememberLazyListState()
    // The marked row kept in sight as Up and Down move past the list's edge; a group's heading counts as an item.
    LaunchedEffect(marked, suggestions) {
        if (marked !in suggestions.indices) return@LaunchedEffect
        if (marked == 0) return@LaunchedEffect list.scrollToItem(0)
        val headings = (0..marked).count { i -> suggestions[i].group.let { it != null && it != suggestions.getOrNull(i - 1)?.group } }
        val item = marked + headings
        val view = list.layoutInfo
        val row = view.visibleItemsInfo.firstOrNull { it.index == item }
        when {
            row == null || row.offset < view.viewportStartOffset -> list.scrollToItem(item)
            row.offset + row.size > view.viewportEndOffset -> list.scrollBy((row.offset + row.size - view.viewportEndOffset).toFloat())
        }
    }
    ScrollbarBox(list, Modifier.padding(start = PageCardSide, end = PageCardSide, top = 6.dp)) { LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = SUGGESTIONS_TALLEST).suggestionPane(),
        state = list,
        contentPadding = PaddingValues(vertical = 6.dp),
    ) {
        suggestions.forEachIndexed { index, row ->
            val group = row.group
            if (group != null && group != suggestions.getOrNull(index - 1)?.group) {
                item(key = "group-$index-$group") {
                    Text(
                        if (group == PROMPT_HISTORY_GROUP) historyWord else if (group == dev.hermeskotlin.ui.composer3.COMPOSER3_MOST_USED_GROUP) mostUsedWord else group,
                        style = Theme[typography][label],
                        color = Theme[colors][textTertiary],
                        modifier = Modifier
                            .padding(start = SUGGESTION_WORDS, end = SUGGESTION_WORDS, top = if (index == 0) 8.dp else 16.dp, bottom = 4.dp)
                            .semantics { heading() },
                    )
                }
            }
            item(key = "row-$index-${row.text}") {
                val frame = Modifier.suggestionRow(index, index == marked, onMark) { onPick(row) }
                val name = @Composable {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            row.label,
                            style = Theme[typography][code].copy(fontWeight = FontWeight.SemiBold),
                            color = Theme[colors][textColor],
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        // The whole list has skills under a heading; among what a search finds or is used most, each says so.
                        if (row.kind == SlashKind.Skill && (group == null || group == dev.hermeskotlin.ui.composer3.COMPOSER3_MOST_USED_GROUP)) {
                            Text(stringResource(Res.string.mbots_kind_skill), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1)
                        }
                    }
                }
                val about = @Composable { modifier: Modifier ->
                    if (row.description.isNotBlank()) {
                        Text(
                            row.description,
                            style = Theme[typography][bodySmall],
                            color = Theme[colors][textSecondary],
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = modifier,
                        )
                    }
                }
                // On a phone what a command does goes under its name: beside it only a few of the words would fit.
                if (isDesktop) {
                    Row(frame, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        name()
                        about(Modifier.weight(1f))
                    }
                } else {
                    Column(frame, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
                        name()
                        about(Modifier)
                    }
                }
            }
        }
    } }
}

/** The pane of the lists over the composer: solid, lifted off the conversation it covers. */
@Composable
private fun Modifier.suggestionPane(): Modifier =
    glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surfaceElevated], floating = true)

/** The lists over the composer scroll beyond this, so that they leave the end of the conversation in sight. */
private val SUGGESTIONS_TALLEST = 280.dp

/** How far the words of those lists stand in from their pane's edge, which puts them on the page's margin. */
private val SUGGESTION_WORDS = PageGutter - PageCardSide

/** How far their rows stand in from it, so the light of a marked one follows the pane's corners. */
private val SUGGESTION_INSET = 4.dp

/** A row of the lists over the composer, as tall as a touch target. */
@Composable
private fun Modifier.suggestionRow(
    index: Int,
    marked: Boolean,
    onMark: ((Int) -> Unit)?,
    onClickLabel: String? = null,
    onPick: () -> Unit,
): Modifier {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    return fillMaxWidth()
        .padding(horizontal = SUGGESTION_INSET)
        .then(if (marked) Modifier.background(Theme[colors][surface3], shape) else Modifier)
        .clip(shape)
        .marksOnHover(index, onMark)
        .handCursor()
        .clickable(
            interactionSource = null,
            // The pointer already marks the row it's on, where there are marks.
            indication = if (onMark != null) null else rememberHoverIndication(Theme[colors][textColor], shape),
            onClickLabel = onClickLabel,
            onClick = onPick,
        )
        .heightIn(min = MinTouchTarget)
        .padding(horizontal = SUGGESTION_WORDS - SUGGESTION_INSET, vertical = 6.dp)
}

/**
 * The message the user would likely send next, over the composer and in the serif of what they say: a tap puts [text] in
 * the composer to look over and send, the cross puts it away.
 */
@Composable
internal fun SuggestedReplyChip(text: String, onUse: () -> Unit, onDismiss: () -> Unit) {
    Row(
        Modifier.bannerGround().fillMaxWidth().padding(end = WordKeyAir - keyOverhang(DISMISS_GLYPH)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor()
                .clickable(
                    interactionSource = null,
                    indication = rememberHoverIndication(Theme[colors][textColor], RoundedCornerShape(Theme[radii][radiusMedium])),
                    onClickLabel = stringResource(Res.string.chat_suggestion_use),
                    role = Role.Button,
                    onClick = onUse,
                )
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = WordKeyAir, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(Res.string.chat_suggestion), style = Theme[typography][caption], color = Theme[colors][textTertiary])
            Text(
                text,
                style = Theme[typography][prompt].copy(fontSize = 18.sp, lineHeight = 26.sp),
                color = Theme[colors][textColor],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(Glyphs.X, stringResource(Res.string.chat_suggestion_dismiss), onDismiss, iconSize = DISMISS_GLYPH)
    }
}

/**
 * One row of the `@` list: who, the handle a pick inserts, and the bot whose face it shows; with none, [icon]
 * (everyone's, by default).
 */
internal data class MentionChoice(val label: String, val handle: String, val bot: Bot?, val icon: ImageVector? = null)

/** An `@file:` or `@folder:` reference to put in the composer: [insert] in place of the text from [start] to [end]. */
internal data class RefChoice(
    val label: String,
    val shown: String,
    val icon: ImageVector,
    val start: Int,
    val end: Int,
    val insert: String,
    /** Set on a reference kind (A file, A folder), which the list names in the app's language instead of [label]. */
    val kind: PathRefKind? = null,
)

/**
 * The `@` list's file references for what's being typed, on the desktop: the reference kinds while a bare `@`
 * word could still be one, then [entries] of the folder an `@file:` or `@folder:` path is in.
 */
internal fun refChoices(mention: MentionQuery?, ref: PathRefQuery?, entries: List<PathEntry>): List<RefChoice> {
    if (ref != null) {
        val name = ref.path.substringAfterLast('/')
        return entries
            .filter { (it.dir || ref.kind == PathRefKind.File) && it.name.startsWith(name, ignoreCase = true) }
            .take(MAX_REF_CHOICES)
            .map { entry ->
                val insert = ref.completion(entry.name, entry.dir)
                RefChoice(entry.name, insert.trim().removePrefix("@"), if (entry.dir) Glyphs.Folder else Glyphs.File, ref.start, ref.end, insert)
            }
    }
    if (mention == null) return emptyList()
    return PathRefKind.entries
        .filter { it.prefix.removePrefix("@").startsWith(mention.query, ignoreCase = true) }
        .map { kind ->
            RefChoice(kind.prefix, kind.prefix.removePrefix("@"), if (kind == PathRefKind.File) Glyphs.File else Glyphs.Folder, mention.start, mention.end, kind.prefix, kind)
        }
}

private const val MAX_REF_CHOICES = 8

/** How wide the desktop's file rail is. */
private val RAIL_WIDTH = 420.dp

/** The narrowest chat that docks a file in the rail: room for the rail and a conversation beside it. */
private val RAIL_MIN_PANE = 880.dp

/** How long typing in a path rests before the gateway is asked for the folder's entries. */
private const val PATH_COMPLETION_DELAY_MS = 150L

/**
 * The `@` list over a composer: who to mention, with faces, names and handles, or which file. It is on the `/` list's solid
 * pane, which needs nothing of [hazeState].
 */
@Composable
internal fun MentionSuggestions(
    choices: List<MentionChoice>,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    marked: Int = -1,
    onPick: (MentionChoice) -> Unit,
    /** The desktop's pointer marking the row it's on, so it and the keys share one highlight. */
    onMark: ((Int) -> Unit)? = null,
) {
    val faces = LocalBotFaces.current
    val markedRow = remember { BringIntoViewRequester() }
    LaunchedEffect(marked, choices) { if (marked in choices.indices) runCatching { markedRow.bringIntoView() } }
    Column(
        Modifier
            .padding(start = PageCardSide, end = PageCardSide, top = 6.dp)
            .fillMaxWidth()
            .suggestionPane()
            .heightIn(max = SUGGESTIONS_TALLEST)
            .verticalScrollWithBar()
            .padding(vertical = 6.dp),
    ) {
        choices.forEachIndexed { index, choice ->
            Row(
                // The one Enter takes, marked on the desktop, and kept in sight as Up and Down move it.
                (if (index == marked) Modifier.bringIntoViewRequester(markedRow) else Modifier)
                    .suggestionRow(index, index == marked, onMark, stringResource(Res.string.chat_mention, choice.label)) { onPick(choice) },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (choice.bot != null) {
                    BotAvatar(choice.bot, faces.picture(choice.bot), size = 28.dp)
                } else {
                    TintedIcon(choice.icon ?: Glyphs.Users, Theme[colors][textSecondary], size = TintedIconSize.Medium)
                }
                Text(
                    choice.label,
                    style = Theme[typography][body].copy(fontWeight = FontWeight.Medium),
                    color = Theme[colors][textColor],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "@${choice.handle}",
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textTertiary],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * A tappable one-line header that opens to show more, as the reply's reasoning does. Its icon stands on the text's own
 * edge and the line keeps the text's rhythm, while a thumb gets a full target: it reaches over the gaps around it.
 */
@Composable
internal fun Disclosure(
    icon: @Composable () -> Unit,
    label: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    opensPreview: Boolean = false,
    content: (@Composable () -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val reach = (MinTouchTarget - DISCLOSURE_LINE) / 2
        val shape = RoundedCornerShape(Theme[radii][radiusSmall])
        Row(
            Modifier
                .lunaBleedStart(8.dp)
                .lunaReachOver(reach)
                .clip(shape)
                .handCursor()
                .clickable(interactionSource = null, indication = rememberHoverIndication(Theme[colors][textColor], shape), onClick = onToggle)
                .padding(horizontal = 8.dp, vertical = reach)
                .heightIn(min = DISCLOSURE_LINE),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Text(
                label,
                modifier = Modifier.weight(1f, fill = false),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            UnstyledIcon(
                when {
                    opensPreview -> Glyphs.FileText
                    expanded -> Glyphs.ChevronDown
                    else -> Glyphs.ChevronRight
                },
                contentDescription = stringResource(when {
                    opensPreview -> Res.string.chat_show_details
                    expanded -> Res.string.chat_collapse
                    else -> Res.string.chat_expand
                }),
                tint = Theme[colors][textTertiary],
                modifier = Modifier.size(14.dp),
            )
        }
        if (expanded && content != null) Box(Modifier.fillMaxWidth()) { content() }
    }
}

/** How tall a [Disclosure]'s line stands in the transcript, its target aside. */
private val DISCLOSURE_LINE = 28.dp

/** The reply's reasoning, folded; live progress is the dock's to show. Opened, it stays open when the activity is made again. */
@Composable
internal fun Reasoning(text: String, streaming: Boolean, messageKey: String? = null, seconds: Double? = null, onOpen: (() -> Unit)? = null) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val icon: @Composable () -> Unit = {
        UnstyledIcon(Glyphs.Brain, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(16.dp))
    }
    // "Thought for 12s" once a watched block is done (ToolRunText.kt).
    val label = thoughtLabel(seconds, streaming) ?: stringResource(Res.string.chat_usage_reasoning)
    val body: @Composable () -> Unit = {
        ReasoningBody(text, streaming)
    }
    // In a reply thread the reasoning opens on the thread's own details page (PR #678).
    if (onOpen != null) {
        Disclosure(icon = icon, label = label, expanded = false, onToggle = onOpen) {}
        return
    }
    if (LocalOpenTranscriptPreview.current != null && LocalTranscriptInlineBudget.current > 0.dp) {
        // Beside a details view a long section opens there; inline (the phone) it keeps the floating Close.
        val budget = LocalTranscriptInlineBudget.current
        val width = LocalTranscriptContentWidth.current
        val density = LocalDensity.current
        val style = Theme[typography][bodySmall]
        val overBudget = remember(text, budget, width, style, density) {
            obviouslyExceedsInlineBudget(text, budget, width, style.lineHeight, style.fontSize, density)
        }
        AdaptiveTranscriptDisclosure(icon = icon, label = label, disclosureKey = messageKey,
            obviouslyOverBudget = overBudget, content = body)
        return
    }
    // Long and opened, it offers a floating Close once the reader is deep in it.
    TranscriptCollapseSection(expanded, stringResource(Res.string.chat_close_reasoning), onClose = { expanded = false }) {
        Disclosure(icon = icon, label = label, expanded = expanded, onToggle = { expanded = !expanded }) {
            body()
        }
    }
}

/** The reasoning's text, as the folded section and a reply thread's details page show it. */
@Composable
internal fun ReasoningBody(text: String, streaming: Boolean) {
    PlatformCommentableSelection(onAction = null) {
        MarkdownText(text.trim(), streaming = streaming, textStyle = Theme[typography][bodySmall].copy(color = Theme[colors][textSecondary]))
    }
}

/** A tool's kind, as a small icon. */
internal fun toolIcon(name: String): ImageVector = when {
    name == "terminal" || name == "process" || name == "execute_code" -> Glyphs.SquareTerminal
    name == "patch" || name == "write_file" -> Glyphs.FileDiff
    name == "read_file" || name == "search_files" -> Glyphs.FileText
    name.startsWith("web_") || name.startsWith("browser_") -> Glyphs.Globe
    name == "image_generate" || name == "vision_analyze" -> Glyphs.Image
    name == "memory" || name == "session_search" -> Glyphs.Brain
    name == "todo" -> Glyphs.ListTodo
    name == "delegate_task" -> Glyphs.Users
    else -> Glyphs.Wrench
}

/** The tool the running turn is in the middle of, if any. Its reply isn't always last: a queued prompt sits after it. */
private fun ChatState.runningTool(): ToolActivity? =
    (messages.lastOrNull { it is ChatMessage.Assistant && it.streaming } as? ChatMessage.Assistant)?.tools?.lastOrNull { it.running }

/** This turn's plan; one left over from an earlier turn isn't what's happening now. */
private fun ChatState.livePlan(): TodoList? = todos?.takeIf { todosLive }

/**
 * The one line that says what the agent is doing now, most specific first: waiting on the user, a tool
 * at work, the plan's step in hand, the gateway's status text, else thinking.
 */
@Composable
internal fun currentAction(state: ChatState): String = currentStep(state).let { step ->
    val title = step.teamProgress?.let { "${step.title.text()} · ${it.text()}" } ?: step.title.text()
    step.detail?.let { stringResource(Res.string.chat_detail_line, title, it) } ?: title
}

/**
 * What the agent is doing now, in words, and what it's doing it to (a path, a command) when a tool says.
 * [team] is how each subagent of the running delegation stands, in task order.
 */
internal data class LiveStep(val title: Words, val detail: String? = null, val team: List<SubagentStatus> = emptyList()) {
    /** "1 of 3 done", while subagents work; "finished" once any of those ended without succeeding. */
    val teamProgress: Words? get() = team.takeIf { it.isNotEmpty() }?.let { all ->
        val ended = all.filterNot { it.live }
        val res = if (ended.all { it == SubagentStatus.Done }) Res.string.chat_team_done else Res.string.chat_team_finished
        Words.Of(res, listOf(ended.size, all.size))
    }
}

/** [currentAction] in its two parts, for the live task card. */
internal fun currentStep(state: ChatState): LiveStep {
    if (state.needsAnswer) return LiveStep(Words.Of(Res.string.chat_screen_waiting))
    // A mixture-of-agents call says how far its models are (GatewayEvents3Chat.kt).
    gevMoaStep(state)?.let { return it }
    state.runningTool()?.let { tool ->
        if (tool.name == "delegate_task") {
            // The same rows the delegation's cards show, tasks not started yet included.
            val team = subagentRows(tool, state.subagents).map { it.status }
            if (team.isNotEmpty()) return LiveStep(tool.name.toolVerb(), team = team)
        }
        return LiveStep(tool.name.toolVerb(), tool.firstDetailLine())
    }
    state.livePlan()?.items?.firstOrNull { it.status == TodoStatus.InProgress }?.let { return LiveStep(Words.Said(it.content)) }
    state.status?.takeIf { it.isNotBlank() }?.let { status ->
        // A turn woken by another bot's reply arriving says so, not the runner's command line.
        return LiveStep(if (BOT_DELIVERY_STATUS.containsMatchIn(status)) Words.Of(Res.string.chat_step_reading_bot_reply) else Words.Said(status))
    }
    return LiveStep(state.thinkingFrame?.let { Words.Said(it) } ?: Words.Of(Res.string.chat_thinking))
}

/** What the tool is working on, in one line: its description, else what it was given when that's plain (a command, a query) rather than JSON. */
private fun ToolActivity.firstDetailLine(): String? =
    (detail?.takeIf { it.isNotBlank() } ?: input?.takeUnless { it.trimStart().let { s -> s.startsWith("{") || s.startsWith("[") } })
        ?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }

/** The step of a live plan in hand, counted from 1; null once nothing is left to do. */
internal fun planStep(plan: TodoList?): Int? = plan?.takeIf { it.total > 0 && it.active }?.let { minOf(it.done + 1, it.total) }

/**
 * The running turn, by its streaming reply's key, for timing it from when it opened here. A prompt's own
 * time won't do: a queued one is stamped when it was queued, and a turn started elsewhere may have none.
 */
internal fun runningTurnKey(state: ChatState): String? =
    if (!state.running) null else state.messages.lastOrNull { it is ChatMessage.Assistant && it.streaming }?.key

/** A finished step in a running reply, said in the past: "Ran" and the command, "Read" and the file. */
internal fun toolDone(tool: ToolActivity): LiveStep {
    val name = tool.name.replace('_', ' ')
    // The verb alone goes before the detail; without one, the verb says which tool did it.
    val (verb, verbWith) = when (tool.name) {
        "terminal", "shell", "bash", "execute_code" -> Res.string.chat_done_ran to Res.string.chat_done_ran_with
        "read_file", "file_read", "web_extract", "browser", "fetch" -> Res.string.chat_done_read to Res.string.chat_done_read_with
        "write_file", "patch", "edit_file" -> Res.string.chat_done_edited to Res.string.chat_done_edited_with
        "web_search", "search", "search_files", "session_search" -> Res.string.chat_done_searched to Res.string.chat_done_searched_with
        "delegate_task" -> Res.string.chat_done_delegated to Res.string.chat_done_delegated_with
        MESSAGE_AGENT_TOOL -> Res.string.chat_done_messaged to Res.string.chat_done_messaged_with
        else -> return LiveStep(Words.Of(Res.string.chat_done_used, listOf(name)), tool.firstDetailLine())
    }
    return tool.firstDetailLine()?.let { LiveStep(Words.Of(verb), it) } ?: LiveStep(Words.Of(verbWith, listOf(name)))
}

/** The status of a turn started by a bot-to-bot delivery finishing (tools/bot_mode_dm.py's runner). */
private val BOT_DELIVERY_STATUS = Regex("""Background Process Finished:.*(?:bot_mode_dm\.py|--run-delivery)""", RegexOption.IGNORE_CASE)

/** What a tool at work is doing, as core's [toolInProgress] says it, in the app's language. */
private fun String.toolVerb(): Words = when (this) {
    "terminal", "shell", "bash" -> Words.Of(Res.string.chat_step_running_command)
    "read_file", "file_read" -> Words.Of(Res.string.chat_step_reading_file)
    "write_file", "patch", "edit_file" -> Words.Of(Res.string.chat_step_editing_file)
    "web_search", "search" -> Words.Of(Res.string.chat_step_searching_web)
    "web_extract", "browser", "fetch" -> Words.Of(Res.string.chat_step_reading_page)
    "delegate_task" -> Words.Of(Res.string.chat_step_delegating)
    MESSAGE_AGENT_TOOL -> Words.Of(Res.string.chat_step_messaging_bot)
    else -> Words.Of(Res.string.chat_step_using, listOf(replace('_', ' ')))
}

/** A passing message, like where a file was saved. */
@Composable
private fun NoticeLine(text: String) = BannerLine { Text(text, style = Theme[typography][bodySmall], color = Theme[colors][textColor]) }

/** A gateway notice, its level told by its ink; the key at its end hides it. A timed one goes by itself (ChatSession). */
@Composable
private fun NoticeBanner(notice: GatewayNotice, onDismiss: (String) -> Unit) = Banner(
    notice.text,
    actionLabel = null,
    onAction = { onDismiss(notice.key) },
    ink = Theme[colors][when (notice.level) {
        GatewayNotice.Level.Error -> danger
        GatewayNotice.Level.Warning -> warning
        GatewayNotice.Level.Info, GatewayNotice.Level.Success -> textColor
    }],
)

/**
 * What is in the way of the chat, in the danger colour unless it is only a state ([ink]), with the one thing to do about
 * it ([actionLabel]); without one it can be put away.
 */
@Composable
private fun Banner(message: String, actionLabel: String?, onAction: () -> Unit, ink: Color = Theme[colors][danger]) =
    BannerLine(act = actionLabel, onAct = onAction) {
        CopyableOnDesktop { Text(message, style = Theme[typography][bodySmall], color = ink) }
    }

/**
 * A line said over the composer or the conversation's top, on the page's margin with nothing round it. [onAct] is the one
 * thing to do about it: named by [act] it stands at the line's end, or under the words where too little would be left of
 * the line for them, and without a name it is the key that puts the line away. Null leaves the words alone.
 */
@Composable
internal fun BannerLine(modifier: Modifier = Modifier, act: String? = null, onAct: (() -> Unit)? = null, words: @Composable ColumnScope.() -> Unit) {
    val line = modifier.bannerGround().heightIn(min = MinTouchTarget)
    if (act != null && onAct != null) {
        Beside(
            start = { Column(Modifier.padding(start = WordKeyAir, top = 8.dp, bottom = 8.dp).sharesLine(BANNER_WORDS), content = words) },
            end = { WordKey(act, onAct) },
            modifier = line,
            gap = 0.dp,
            onBaseline = false,
        )
    } else Row(
        line.fillMaxWidth().padding(start = WordKeyAir, end = if (onAct == null) WordKeyAir else WordKeyAir - keyOverhang(DISMISS_GLYPH)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp), content = words)
        if (onAct != null) IconButton(Glyphs.X, stringResource(Res.string.chat_dismiss), onAct, iconSize = DISMISS_GLYPH)
    }
}

/**
 * The ground of a line over the composer: the page's own colour, so that it only shows over a wallpaper. It stands as far
 * from the page's side as lets a [WordKey] at its end finish on the margin.
 */
@Composable
private fun Modifier.bannerGround(): Modifier =
    padding(horizontal = PageGutter - WordKeyAir).background(Theme[colors][background], RoundedCornerShape(Theme[radii][radiusMedium]))

/**
 * Asks for no more than [most] when nobody has said how wide it may be, so that words which can break share their line with
 * a key ([Beside]) instead of claiming it for themselves. Given a width, they take what they need of it.
 */
private fun Modifier.sharesLine(most: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val width = if (constraints.hasBoundedWidth) placeable.width else minOf(placeable.width, most.roundToPx())
    layout(width, placeable.height) { placeable.placeRelative(0, 0) }
}

/** What a line's words are left at least before its key goes under them: half a dozen words to the line. */
private val BANNER_WORDS = 180.dp

/** The cross that puts a line away, smaller than the keys that do something. */
private val DISMISS_GLYPH = 18.dp

/**
 * The composer's editable field: UnstyledTextField and its TextInput, except that the text gets the field's
 * full width. TextInput's Box measured the text at its own width and put it at the start, so a Hebrew line in
 * an English UI sat on the left, and a Hebrew paragraph above an English one lined up with it. The body
 * style already resolves direction per paragraph; at full width each paragraph also goes to its own side.
 * Split out of [Composer] so a host test can measure it.
 */
@Composable
internal fun ComposerTextInput(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    maxHeightInLines: Int = 8,
    onTextLayout: (Density.(getResult: () -> TextLayoutResult?) -> Unit)? = null,
    onSend: (() -> Unit)? = null,
    textStyle: TextStyle = Theme[typography][body],
    placeholder: @Composable () -> Unit,
) {
    BasicTextField(
        state = state,
        textStyle = textStyle.copy(color = Theme[colors][textColor]),
        cursorBrush = SolidColor(Theme[colors][accent]),
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = maxHeightInLines),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        // A line break after `1. item` or `- item` starts the next item.
        inputTransformation = ContinueLists,
        // Markdown styled as it's typed, when Markdown in my messages is on; the text itself is untouched (Markdown3Prompts.kt).
        outputTransformation = dev.hermeskotlin.ui.chatextras4.chatextras4ComposerStyle(markdown3ComposerStyle()),
        onTextLayout = onTextLayout,
        modifier = modifier.commitComposingOnEnter(state, ContinueLists).sendOnHardwareCtrlEnter(state, onSend).semantics(mergeDescendants = true) {},
        decorator = { innerTextField ->
            Box(Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Text, overrideDescendants = true).clipToBounds()) {
                if (state.text.isEmpty()) {
                    Box(Modifier.matchParentSize(), contentAlignment = Alignment.TopStart) { placeholder() }
                }
                // The text measures at the width it's given as a minimum; without this it shrinks to its widest line.
                Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { innerTextField() }
            }
        },
    )
}

/**
 * The composer: the Moon's own edge come up from the foot of the screen, on it the field with nothing round it, and under
 * that one row of keys: add, options, what answers, the microphone and the one lit key. That key talks, sends once there is
 * something to send, and stops Hermes while it works. What goes with the message stands over the field. Reading back up the
 * chat folds it all to one line ([FoldedComposer]).
 */
@Composable
private fun Composer(
    reconnectingInBanner: Boolean,
    actions: ChatActions,
    placeholder: String,
    state: ChatState,
    picker: ModelPickerState,
    connected: Boolean,
    attachments: List<OutgoingAttachment>,
    dictation: DictationState,
    comments: List<PendingComment>,
    focusComment: Long?,
    onCommentFocused: () -> Unit,
    focus: FocusRequester,
    /** How near the end the reader is, which folds the composer to one line away from it. */
    fold: ComposerFold,
    /** How many px shorter than open the composer stands right now. */
    onShrink: (Int) -> Unit,
    onOpenModels: () -> Unit,
    onAttach: () -> Unit,
    onDictate: () -> Unit,
    onVoiceChat: () -> Unit,
    /** A prompt is being edited: it can't go out mid-turn, as the gateway won't cut the chat while a task runs. */
    editing: Boolean,
    /** A queued prompt is being edited: Send changes it where it waits, so it goes mid-turn, with no Queue or Steer. */
    editingQueued: Boolean = false,
    /** The page has a ground of its own here, the Moon's surface under a new chat: no edge is drawn over it. */
    plain: Boolean = false,
    imagePaste: Modifier,
    /** The desktop's keys in the field before its own: a paste that attaches, a suggestion picked. */
    onKey: (KeyEvent) -> Boolean = { false },
) {
    // Attachments or comments alone are sendable: the gateway gets Desktop's image prompt or the file references.
    val hasText = actions.composer.text.isNotBlank() || attachments.isNotEmpty() || comments.isNotEmpty()
    val composer3Chat = dev.hermeskotlin.ui.composer3.LocalComposer3Chat.current
    val browserDock = dev.hermeskotlin.ui.browser4.LocalBrowserDock.current
    val foldedTools = LocalComposerFoldedTools.current
    val density = LocalDensity.current
    // The composer's own width, less than the window's beside another pane; the window's until it has been laid out.
    val windowWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    var ownWidth by remember { mutableStateOf<Dp?>(null) }
    val narrow = (ownWidth ?: windowWidth) < FOLD_COMPOSER_TOOLS_BELOW
    // On a narrow phone the keys its row has no room for go into the + sheet (ComposerFoldedTools).
    val foldTools = foldedTools != null && !isDesktop && narrow
    // Once something is written the lit key sends it, and a voice chat starts from a key of its own.
    val voiceBesideDraft = hasText && hasSpeechPlayback && !state.running
    val canTalk = connected && !dictation.active
    val voiceFolds = foldTools && voiceBesideDraft && canTalk
    val startVoice by rememberUpdatedState(onVoiceChat)
    val voiceLabel = stringResource(Res.string.chat_start_voice)
    val browserLabel = stringResource(if (browserDock?.open == true) Res.string.browser4_close else Res.string.browser4_open)
    DisposableEffect(foldedTools, foldTools, browserDock, browserLabel, voiceFolds, voiceLabel) {
        foldedTools?.tools = listOfNotNull(
            browserDock?.takeIf { foldTools }?.let { dock -> ComposerTool(browserLabel, Glyphs.Globe) { dock.toggle() } },
            if (voiceFolds) ComposerTool(voiceLabel, Glyphs.AudioLines) { startVoice() } else null,
        )
        onDispose { foldedTools?.tools = emptyList() }
    }
    // With no room for another file the + still opens its sheet for the keys that folded into it.
    val canAdd = attachments.size < OutgoingAttachment.MAX_COUNT || foldTools && (browserDock != null || voiceFolds)
    val runningSend by actions.runningSend.collectAsStateWithLifecycle()
    var focused by remember { mutableStateOf(false) }
    // Up and Down through this chat's earlier prompts, from the desktop's keyboard.
    val recall = remember(state.storedSessionId) { PromptRecall() }
    // A long draft offers Expand: the full-screen editor (composer4/Composer4DraftEditor.kt).
    val draft4 = dev.hermeskotlin.ui.composer4.rememberComposer4Draft()
    ReleaseFocusWhenKeyboardPutAway(focused)
    // How open the composer stands, 1 open to 0 folded to a line. It tracks the scroll as it goes, and springs
    // across when a tap, the keyboard or a draft holds it open or lets go.
    val open = remember { Animatable(1f) }
    // Something being written keeps it open: worked out here, where the text is read anyway, not in ChatView,
    // which would then recompose on every keystroke.
    val busyNow by rememberUpdatedState(hasText || dictation.active)
    val range = with(density) { FOLD_RANGE.toPx() }
    LaunchedEffect(fold, range) {
        snapshotFlow {
            val nearEnd = fold.nearEnd(range)
            // A desktop keeps it open: the window has the room, and its chat apps don't fold the box being typed in.
            nearEnd to if (isDesktop || fold.heldOpen || focused || busyNow) 1f else nearEnd
        }.collectLatest { (nearEnd, target) ->
            // At the end it's open anyway; scrolling up from there folds it again.
            if (nearEnd >= 1f) fold.heldOpen = false
            if (abs(target - open.value) > 0.2f) open.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow)) else open.snapTo(target)
        }
    }
    // The open height while folded, so the dock can report how much it gave back.
    val openHeight = remember { IntArray(1) }
    DisposableEffect(Unit) { onDispose { onShrink(0) } }
    val room = composerRoom()
    val style = fieldStyle()
    val hint = when {
        !connected && !reconnectingInBanner -> stringResource(Res.string.chat_composer_reconnecting)
        comments.isNotEmpty() -> stringResource(Res.string.chat_composer_anything_else)
        // Mid-task a message joins the running task, by Queue or Steer.
        state.running -> stringResource(Res.string.chat_composer_add_to_task)
        else -> dev.hermeskotlin.ui.composer3.composer3Placeholder() ?: placeholder
    }
    // A tap on a picture draws on it before it goes (files/FilesMarkup.kt).
    val markup = dev.hermeskotlin.ui.files.rememberFilesMarkup(actions)
    // ...after a look full size first: zoom, swipe, Mark up or Remove (chatfinish5/DraftViewer5.kt).
    val draftViewer = dev.hermeskotlin.ui.chatfinish5.rememberChatFinish5DraftViewer(attachments, actions::removeAttachment, markup)
    Box(
        Modifier
            .fillMaxWidth()
            .onSizeChanged { ownWidth = with(density) { it.width.toDp() } }
            .then(if (plain) Modifier else Modifier.horizon())
            // A tap between two keys stays here, rather than opening what scrolls behind them.
            .pointerInput(Unit) { }
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Layout(
            contents = listOf(
                {
                    Column(Modifier.padding(top = HorizonRise + 4.dp)) {
                        // What goes with the message stands over the field, the first of it on the page's margin; more of it
                        // runs out at the page's end, where it scrolls in.
                        val strip = Modifier.padding(start = PageGutter - TRAY_EDGE)
                        if (attachments.isNotEmpty()) Box(strip) {
                            ComposerTray(attachments, onRemove = actions::removeAttachment, onOpen = draftViewer, compact = true)
                        }
                        if (comments.isNotEmpty()) Box(strip) {
                            CommentTray(comments, focusComment = focusComment, onFocused = onCommentFocused, onRemove = actions::removeComment)
                        }
                        // The rest are panes, or hold their words as far in as a pane does.
                        Column(Modifier.padding(horizontal = PageCardSide)) {
                            VoiceDraftPanel(actions.voiceDraft, onWriteDown = actions::sendVoiceDraft)
                            DictationClipsStrip(actions.dictationClips)
                            // A voice memo recording, and memos in the tray to play back (Dictation3MemoViews.kt).
                            Dictation3MemoPanel(actions)
                            Dictation3OneWayChip(actions)
                            TidyChip(actions.tidy, actions.composer, onTidy = actions::tidyDictation)
                            // A pasted link offered as @url:, a long paste as paste.txt (files/FilesComposerPaste.kt).
                            dev.hermeskotlin.ui.files.FilesComposerPaste(actions)
                            // The mode, pinned prompts, the offer to schedule or watch (composer3/Composer3ComposerViews.kt).
                            dev.hermeskotlin.ui.composer3.Composer3AboveField(actions, emptyChat = state.messages.isEmpty())
                            // Bold, lists, code and the like, when Markdown in my messages is on (Markdown3Prompts.kt).
                            Markdown3FormatBar(actions.composer, shown = isDesktop || actions.composer.text.isNotEmpty())
                        }
                        // The same test send() makes: with attachments, slash text goes out as a prompt, not a command.
                        val command = attachments.isEmpty() && SlashCommand.parse(actions.composer.text.toString().trim()) != null
                        // Written mid-task, a message joins the task the setting's way, or one picked for it. An edit, a command
                        // and what waits for a reply thread's turn have no such choice.
                        val joins = state.running && hasText && !editing && !editingQueued && !command && !state.hasRunningReplyThread()
                        var waysOpen by remember(joins) { mutableStateOf(false) }
                        // A steer can't carry files; send() queues those instead, so say that, and in the menu why.
                        val way = sendModeFor(running = true, picked = null, setting = runningSend, withAttachments = attachments.isNotEmpty())!!
                        val whyNot = if (way != runningSend) "${stringResource(runningSend.label)}: ${stringResource(Res.string.chat_send_no_files)}" else null
                        // In the height the keys leave it: a long draft scrolls in less, over a keyboard, rather than push them out.
                        Row(Modifier.weight(1f, fill = false).fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            ComposerTextInput(
                                state = actions.composer,
                                modifier = Modifier.weight(1f)
                                    .padding(start = PageGutter, end = if (draft4.long) 0.dp else PageGutter, top = room.top)
                                    .focusRequester(focus)
                                    .onFocusChanged { fold.typing = it.hasFocus }
                                    .then(imagePaste)
                                    .then(
                                        if (!enterSends) {
                                            Modifier
                                        } else {
                                            Modifier.onPreviewKeyEvent { event ->
                                                onKey(event) ||
                                                    onComposerKey(composerKey(event) ?: return@onPreviewKeyEvent false, actions, state, recall, connected, editing, attachments, comments)
                                            }
                                        },
                                    ),
                                maxHeightInLines = if (isDesktop) 14 else 8,
                                onTextLayout = draft4.onTextLayout,
                                onSend = {
                                    onComposerKey(ComposerKey.Send, actions, state, recall, connected, editing, attachments, comments)
                                },
                                textStyle = style,
                                placeholder = {
                                    Text(hint, style = style, color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                            )
                            // Level with the first line, its glyph ending where the words of a shorter draft would.
                            if (draft4.long) {
                                Box(Modifier.padding(top = (room.top + (style.lineHeightDp() - MinTouchTarget) / 2).coerceAtLeast(0.dp), end = PageGutter - keyOverhang(18.dp))) {
                                    dev.hermeskotlin.ui.composer4.Composer4ExpandButton(draft4)
                                }
                            }
                        }
                        // Mid-turn, say what becomes of the message.
                        if (state.running && editing) {
                            FieldNote(stringResource(Res.string.chat_composer_edit_waits))
                        } else if (state.running && hasText && command) {
                            FieldNote(stringResource(Res.string.chat_commands_run_now))
                        }
                        ComposerRow(top = room.between, foot = room.foot) {
                            AddKey(onClick = onAttach, enabled = canAdd)
                            // Saved prompts, the mode, Schedule this and Watch (composer3).
                            if (composer3Chat != null) OptionsKey(composer3Chat)
                            // Hermes's browser beside the chat, where the gateway has a bot's screen (browser4/BrowserDock.kt).
                            if (browserDock != null && !foldTools) dev.hermeskotlin.ui.browser4.Browser4Globe()
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (joins) {
                                    RunningSendWords(way, onClick = { waysOpen = true }, enabled = connected)
                                } else {
                                    ModelWords(state, picker, onClick = onOpenModels)
                                }
                            }
                            if (voiceBesideDraft && !narrow) ComposerButton(Glyphs.AudioLines, voiceLabel, onClick = onVoiceChat, enabled = canTalk)
                            if (showMic(dictation)) {
                                if (actions.micGestures?.collectAsStateWithLifecycle()?.value == true) {
                                    // Hold to talk, tap and tap, double-tap for a voice chat (Settings › Voice › Mic gestures).
                                    MicGestureButton(
                                        dictation,
                                        enabled = connected,
                                        onToggle = onDictate,
                                        onFinish = actions::finishDictation,
                                        onVoiceChat = onVoiceChat.takeIf { hasSpeechPlayback && !state.running && connected },
                                        // Held, it slides back to throw the dictation away or up to lock it (Dictation3Slide.kt).
                                        onCancel = actions.dictation3?.let { d3 -> d3::cancelDictation },
                                    )
                                } else {
                                    // A long press records a voice message in parts instead (VoiceDraftPanel).
                                    DictationButton(dictation, onClick = onDictate, enabled = connected, onLongClick = actions.voiceDraft?.let { { actions.openVoiceDraft() } })
                                }
                            }
                            LitPlace {
                                val act = litKeyAct(state.running, words = hasText, held = editing, canTalk = hasSpeechPlayback && !editing && !editingQueued)
                                when {
                                    joins -> RunningSendKey(
                                        way,
                                        others = otherSends(way, attachments = attachments.isNotEmpty()),
                                        enabled = connected,
                                        open = waysOpen,
                                        onOpenChange = { waysOpen = it },
                                        onSend = actions::send,
                                        note = whyNot,
                                    )
                                    act == LitKeyAct.Stop -> StopHermesKey(onClick = actions::interrupt, enabled = connected)
                                    // Held, it records a voice memo instead (Dictation3MemoViews.kt).
                                    else -> Dictation3SendButton(actions, connected && !state.running && !editing) {
                                        if (act == LitKeyAct.Talk) {
                                            LitKey(Glyphs.AudioLines, voiceLabel, onClick = onVoiceChat, enabled = canTalk)
                                        } else {
                                            SendButton(SendIcon.Send, onClick = { actions.send() }, enabled = connected && hasText)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                {
                    FoldedComposer(
                        room = room,
                        placeholder = hint,
                        running = state.running,
                        connected = connected,
                        dictation = dictation,
                        canAdd = canAdd,
                        onOpen = {
                            // Tapping the line means writing: open, and the field (laid out all along) takes focus.
                            fold.heldOpen = true
                            focus.requestFocus()
                        },
                        onAttach = onAttach,
                        onDictate = onDictate,
                        onVoiceChat = onVoiceChat,
                        onStop = actions::interrupt,
                    )
                },
            ),
            modifier = Modifier
                .widthIn(max = READING_WIDTH)
                .fillMaxWidth()
                .onSizeChanged { onShrink((openHeight[0] - it.height).coerceAtLeast(0)) }
                // On its way to one line the field is cut at the horizon, not drawn over the conversation.
                .graphicsLayer { clip = open.value > 0f && open.value < 1f }
                .onFocusChanged { focused = it.hasFocus },
        ) { (openMeasurables, lineMeasurables), constraints ->
            val loose = constraints.copy(minHeight = 0)
            val full = openMeasurables.first().measure(loose)
            val line = lineMeasurables.first().measure(loose)
            openHeight[0] = full.height
            val progress = open.value
            val height = (line.height + (full.height - line.height) * progress).roundToInt()
            // Both sit on the bottom edge, so + stays put while the field folds away above it. One fades out before
            // the other fades in, so their buttons never show on top of each other.
            layout(constraints.maxWidth, height) {
                full.placeWithLayer(0, height - full.height) { alpha = ((progress - 0.5f) / 0.5f).coerceIn(0f, 1f) }
                // On top, taking the taps, until the composer is half open.
                if (progress < 0.5f) line.placeWithLayer(0, height - line.height) { alpha = (1f - progress / 0.4f).coerceIn(0f, 1f) }
            }
        }
        dev.hermeskotlin.ui.composer4.Composer4DraftEditor(draft4, actions.composer, canSend = connected && hasText && !(state.running && editing)) {
            onComposerKey(ComposerKey.Send, actions, state, recall, connected, editing, attachments, comments)
        }
    }
}

/**
 * Runs a [ComposerKey]; false leaves the key to the field (Up and Down with nothing to bring back move the cursor).
 * Enter never starts a line on the desktop, even when there's nothing it may send.
 */
private fun onComposerKey(
    key: ComposerKey,
    actions: ChatActions,
    state: ChatState,
    recall: PromptRecall,
    connected: Boolean,
    editing: Boolean,
    attachments: List<OutgoingAttachment>,
    comments: List<PendingComment>,
): Boolean {
    val text = actions.composer.text.toString()
    val prompts = { state.messages.filterIsInstance<ChatMessage.User>().filterNot { it.hidden }.map { it.text }.filter { it.isNotBlank() } }
    when (key) {
        ComposerKey.Send, ComposerKey.Queue -> {
            val sendable = text.isNotBlank() || attachments.isNotEmpty() || comments.isNotEmpty()
            // An edit goes once the reply finishes, as the disabled Send says.
            if (!sendable || !connected || (state.running && editing)) return true
            val command = attachments.isEmpty() && SlashCommand.parse(text.trim()) != null
            actions.send(if (key == ComposerKey.Queue && state.running && !command) RunningSend.Queue else null)
            recall.reset()
        }
        ComposerKey.Older -> actions.composer.setTextAndPlaceCursorAtEnd(recall.older(text, prompts()) ?: return false)
        ComposerKey.Newer -> actions.composer.setTextAndPlaceCursorAtEnd(recall.newer(text, prompts()) ?: return false)
    }
    return true
}

/**
 * The composer folded to one line while reading back: add, the words of the empty field, which a tap opens to write in, the
 * microphone and the lit key. Every key stands where the open composer has it, so nothing moves sideways as one fades into
 * the other.
 */
@Composable
private fun FoldedComposer(
    room: ComposerRoom,
    placeholder: String,
    running: Boolean,
    connected: Boolean,
    dictation: DictationState,
    canAdd: Boolean,
    onOpen: () -> Unit,
    onAttach: () -> Unit,
    onDictate: () -> Unit,
    onVoiceChat: () -> Unit,
    onStop: () -> Unit,
) = ComposerRow(top = HorizonRise + room.line, foot = room.foot) {
    val writeLabel = stringResource(Res.string.chat_write_message)
    AddKey(onClick = onAttach, enabled = canAdd)
    UnstyledButton(
        onClick = onOpen,
        modifier = Modifier.weight(1f).heightIn(min = MinTouchTarget).handCursor().semantics { contentDescription = writeLabel },
        indication = null,
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = ROW_WORDS_AIR), contentAlignment = Alignment.CenterStart) {
            Text(placeholder, style = fieldStyle(), color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (showMic(dictation)) DictationButton(dictation, onClick = onDictate, enabled = connected)
    LitPlace {
        when {
            running -> StopHermesKey(onClick = onStop, enabled = connected)
            hasSpeechPlayback -> LitKey(Glyphs.AudioLines, stringResource(Res.string.chat_start_voice), onClick = onVoiceChat, enabled = connected && !dictation.active)
            // Folded there is nothing to send: only the key's place is kept.
            else -> Spacer(Modifier.size(LitKeySize))
        }
    }
}

/** The mic shows with the Dictation setting on, and while a dictation still runs, so it can be finished. */
@Composable
private fun showMic(dictation: DictationState): Boolean = hasVoice && LocalAppSettings.current.dictation || dictation.active

/**
 * The air a composer keeps on its horizon: [top] over the field, [between] it and the keys, [foot] under them, and [line]
 * over the row it folds to.
 */
internal class ComposerRoom(val top: Dp, val between: Dp, val foot: Dp, val line: Dp)

@Composable
internal fun composerRoom(): ComposerRoom {
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    return when {
        LocalDesktopLayout.current -> ComposerRoom(top = 10.dp, between = 12.dp, foot = 16.dp, line = 6.dp)
        // A cover screen, or a phone on its side with the keyboard up: what is being written needs the height more.
        height < LOW_WINDOW -> ComposerRoom(top = 0.dp, between = 6.dp, foot = 2.dp, line = (-4).dp)
        else -> ComposerRoom(top = 15.dp, between = 16.dp, foot = 6.dp, line = 6.dp)
    }
}

private val LOW_WINDOW = 480.dp

/** What the attachments and comments over the field keep free at each end of their own strips. */
private val TRAY_EDGE = 4.dp

/** What is written, and what the empty field says: a step larger than body under a thumb, as the line on the main pages' bar is. */
@Composable
internal fun fieldStyle(): TextStyle = Theme[typography][body].let { if (LocalDesktopLayout.current) it else it.copy(fontSize = 17.sp, lineHeight = 25.sp) }

/** The keys at the foot of a composer: the first one's glyph on the page's margin, the lit key's edge at the other. */
@Composable
internal fun ComposerRow(top: Dp, foot: Dp, keys: @Composable RowScope.() -> Unit) {
    val desktop = LocalDesktopLayout.current
    Row(
        Modifier.fillMaxWidth().padding(start = if (desktop) 16.dp else 10.dp, end = if (desktop) PageGutter else 20.dp, top = top, bottom = foot),
        horizontalArrangement = Arrangement.spacedBy(if (desktop) 4.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = keys,
    )
}

/** Holds the lit key a little further from its neighbours than they stand from each other. */
@Composable
internal fun LitPlace(content: @Composable () -> Unit) = Box(Modifier.padding(start = if (LocalDesktopLayout.current) 8.dp else 10.dp)) { content() }

/** A quiet line under the field: what becomes of what is written, when it doesn't simply go. */
@Composable
private fun FieldNote(words: String) = Text(
    words,
    style = Theme[typography][caption],
    color = Theme[colors][textTertiary],
    modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 6.dp),
)

/** The composer's +. */
@Composable
private fun AddKey(onClick: () -> Unit, enabled: Boolean) =
    ComposerButton(Glyphs.Plus, stringResource(Res.string.chat_add_files), onClick, enabled, glyph = if (LocalDesktopLayout.current) 21.dp else 24.dp)

/** Prompts and modes. A mode other than the usual one shows itself here, lit. */
@Composable
private fun OptionsKey(chat: Composer3Chat) {
    val mode = chat.mode()
    val usual = mode == Composer3Mode.Agent
    val size = if (LocalDesktopLayout.current) 20.dp else 22.dp
    GlyphKey(
        stringResource(Res.string.composer3_tools),
        onClick = { chat.toolsOpen = true },
        tint = Theme[colors][if (usual) textSecondary else accentText],
    ) { ink ->
        // The set's faders lie on their side.
        if (usual) UnstyledIcon(Glyphs.SlidersHorizontal, contentDescription = null, tint = ink, modifier = Modifier.size(size).rotate(90f))
        else UnstyledIcon(composer3ModeIcon(mode), contentDescription = null, tint = ink, modifier = Modifier.size(size))
    }
}

/** The room beside the words in the middle of a composer's row, inside what their tap lights. */
internal val ROW_WORDS_AIR = 6.dp

/**
 * The words in the middle of a composer's row: what holds for the message, and a tap to change it. [spoken] says both. A
 * [caret] tells of a menu.
 */
@Composable
private fun RowWords(words: String, spoken: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, caret: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val ink = Theme[colors][textSecondary]
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        modifier
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .handCursor(enabled)
            .navPressTint(interaction, ink)
            .clickable(interaction, rememberHoverIndication(ink, shape), enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken }
            .padding(horizontal = ROW_WORDS_AIR),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            words,
            style = Theme[typography][bodySmall],
            color = if (enabled) ink else ink.fade(0.45f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics {},
        )
        if (caret) UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(14.dp))
    }
}

/** What answers here and how hard it thinks, in words ("Opus 5.5, medium"). A tap opens the model picker. */
@Composable
private fun ModelWords(state: ChatState, picker: ModelPickerState, onClick: () -> Unit) {
    val selection = ModelSelection.of(state, picker.catalog)
    val model = selection.model ?: return
    val bounds = LocalModelPillBounds.current
    // Gone (no model, a question in the composer's place), the picker opens centred rather than over where it was.
    if (bounds != null) DisposableEffect(bounds) { onDispose { bounds.value = null } }
    val effort = state.effort(selection.option)?.let { level ->
        // Within a line it goes on in small letters, and "off" alone would read as the model's own state.
        if (level == ReasoningEffort.Off) stringResource(Res.string.moon_chat_no_reasoning) else effortLabel(level).replaceFirstChar { it.lowercase() }
    }
    val fast = if (state.fastShown(selection.option)) stringResource(Res.string.chat_model_fast_spoken) else null
    val words = listOfNotNull(displayModelName(model), effort, fast).joinToString(", ")
    val change = stringResource(Res.string.chat_change_model)
    Tooltip("$change (${keysLabel("Ctrl+Shift+M")})") {
        RowWords(
            words,
            spoken = stringResource(Res.string.chat_model_pill_spoken, words, change),
            onClick = onClick,
            modifier = if (bounds != null) Modifier.onGloballyPositioned { bounds.value = it.boundsInWindow() } else Modifier,
        )
    }
}

/**
 * The ways a message written mid-task can go beside [mode]. Only what can be done is offered: a steer and a redirect carry
 * no files ([attachments]), and a reply thread ([inThread]) knows Steer and Queue alone.
 */
internal fun otherSends(mode: RunningSend, attachments: Boolean, inThread: Boolean = false): List<RunningSend> = RunningSend.entries.filter { way ->
    way != mode &&
        !(attachments && (way == RunningSend.Steer || way == RunningSend.Redirect)) &&
        (!inThread || way == RunningSend.Steer || way == RunningSend.Queue)
}

/** Mid-task, with something to send, the row says how it goes ([mode]) in the model's place. A tap offers the other ways. */
@Composable
internal fun RunningSendWords(mode: RunningSend, onClick: () -> Unit, enabled: Boolean) {
    val words = stringResource(mode.label)
    RowWords(
        words,
        spoken = stringResource(Res.string.chat_model_pill_spoken, words, stringResource(Res.string.chat_send_other_ways)),
        onClick = onClick,
        enabled = enabled,
        caret = true,
    )
}

/**
 * The lit key mid-task, with something to send: it sends the message [mode]'s way. Held, or under a right click, it offers the
 * [others] in a menu, as the words beside it do ([RunningSendWords]), and picking one sends the message that way. [note] says
 * there what can't be done with this message.
 */
@Composable
internal fun RunningSendKey(
    mode: RunningSend,
    others: List<RunningSend>,
    enabled: Boolean,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onSend: (RunningSend) -> Unit,
    note: String? = null,
) {
    val otherWays = stringResource(Res.string.chat_send_other_ways)
    DropdownMenu(
        expanded = open,
        onExpandedChange = onOpenChange,
        // The composer stands at the foot of the screen: the choices open upward, over the chat.
        above = true,
        items = {
            MenuHeading(otherWays)
            for (way in others) {
                MenuAction(stringResource(way.label), way.icon, onClick = {
                    onOpenChange(false)
                    onSend(way)
                })
            }
            if (note != null) {
                Text(
                    note,
                    style = Theme[typography][caption],
                    color = Theme[colors][textTertiary],
                    modifier = Modifier.padding(horizontal = if (LocalDesktopLayout.current) 13.dp else 17.dp, vertical = 8.dp),
                )
            }
        },
    ) {
        LitKey(
            Glyphs.ArrowUp,
            "${stringResource(mode.label)}: ${stringResource(mode.summary)}",
            onClick = { onSend(mode) },
            enabled = enabled,
            onClickLabel = stringResource(Res.string.chat_send),
            onLongClickLabel = otherWays,
            onLongClick = { onOpenChange(true) },
        )
    }
}

/** The lit key while Hermes works. The task card over the composer stops the task by its name, so this one names Hermes. */
@Composable
internal fun StopHermesKey(onClick: () -> Unit, enabled: Boolean) =
    LitKey(null, stringResource(Res.string.moon_chat_stop), onClick, enabled = enabled, hint = stringResource(Res.string.chat_stop_task_tooltip))

/** A panel's shadow: soft and wide, a little below it, so it floats over the page. */
internal val DockShadow = Shadow(radius = 24.dp, color = Color.Black.copy(alpha = 0.18f), offset = DpOffset(0.dp, 8.dp))

/** One of the quiet keys of a composer, the chat's or another's: its glyph and nothing round it. */
@Composable
internal fun ComposerButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean,
    glyph: Dp = if (LocalDesktopLayout.current) 20.dp else 22.dp,
) = GlyphKey(contentDescription, onClick = onClick, enabled = enabled) { ink ->
    UnstyledIcon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(glyph))
}

internal enum class SendIcon { Send, Stop }

/** The lit key of a composer that only sends, or stops what runs. A mouse is told the key that does it, too. */
@Composable
internal fun SendButton(icon: SendIcon, onClick: () -> Unit, enabled: Boolean) = when (icon) {
    SendIcon.Send -> LitKey(Glyphs.ArrowUp, stringResource(Res.string.chat_send), onClick, enabled = enabled, hint = stringResource(Res.string.chat_send_tooltip))
    SendIcon.Stop -> LitKey(null, stringResource(Res.string.chat_stop_task), onClick, enabled = enabled, hint = stringResource(Res.string.chat_stop_task_tooltip))
}

/** The composer's microphone: tap to dictate, tap again to finish; the ring follows your voice. */
@Composable
internal fun DictationButton(state: DictationState, onClick: () -> Unit, enabled: Boolean, onLongClick: (() -> Unit)? = null) {
    if (state.transcribing) {
        // The words are being written down: there is nothing to press.
        Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
        return
    }
    val recording = state.recording
    val size = if (LocalDesktopLayout.current) 21.dp else 23.dp
    GlyphKey(
        stringResource(if (recording) Res.string.chat_finish_dictating else Res.string.chat_dictate),
        onClick = onClick,
        enabled = enabled,
        tint = Theme[colors][if (recording) earthshine else textSecondary],
        onLongClickLabel = stringResource(Res.string.listen_draft_record),
        // Not mid-dictation: a long press there would leave two microphones open.
        onLongClick = onLongClick?.takeIf { !recording },
    ) { ink ->
        if (recording) {
            Box(Modifier.size(34.dp).border(2.dp, ink.fade(0.25f + 0.75f * state.level), CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(12.dp).background(ink, RoundedCornerShape(3.dp)))
            }
        } else {
            UnstyledIcon(Glyphs.Mic, contentDescription = null, tint = ink, modifier = Modifier.size(size))
        }
    }
}

internal class ResultSession(
    private val chat: ChatSession,
    private val scope: CoroutineScope,
    private val lifecycle: Lifecycle,
    val dismissed: MutableSet<PluginResultRef>,
    current: () -> Boolean,
) {
    val forms = chat.pluginForms { scope.isActive && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && current() }

    inner class Entry(tool: ToolActivity) {
        val rows = mutableStateListOf<Any>()
        val gallery = ReplyImageGalleryState()
        var snapshot by mutableStateOf<PluginResult?>(null, referentialEqualityPolicy())
        val observation = scope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    chat.pluginResults(tool).collect { snapshot = it }
                } finally {
                    // Retained media must never retain a form bound to a stopped observer.
                    if (snapshot?.form != null) snapshot = null
                }
            }
        }
    }

    val visible = mutableStateMapOf<PluginResultRef, Entry>()

    fun attach(ref: PluginResultRef, tool: ToolActivity, row: Any) {
        visible.getOrPut(ref) { Entry(tool) }.rows.add(row)
    }

    fun detach(ref: PluginResultRef, row: Any) {
        val entry = visible[ref] ?: return
        entry.rows.remove(row)
        if (entry.rows.isNotEmpty()) return
        // A history replacement can dispose the live row before attaching its successor.
        scope.launch {
            yield()
            if (entry.rows.isEmpty() && visible[ref] === entry) {
                visible.remove(ref)
                entry.observation.cancel()
            }
        }
    }
}

internal val LocalResultSession = staticCompositionLocalOf<ResultSession?> { null }

/** Where the composer names the model, in the window: the desktop's model picker opens over it. */
private val LocalModelPillBounds = staticCompositionLocalOf<MutableState<Rect?>?> { null }

/**
 * Lays the element out [top] shorter and draws it up by as much: the empty room over a key's glyph stops pushing it away
 * from what it stands under, while it still takes taps over its whole height.
 */
private fun Modifier.trimTop(top: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val dy = top.roundToPx()
    layout(placeable.width, trimmedHeight(placeable.height, dy)) { placeable.placeRelative(0, -dy) }
}

/** What [trimTop] leaves of a [height], never below nothing, which no layout can be. */
internal fun trimmedHeight(height: Int, top: Int): Int = (height - top).coerceAtLeast(0)

/** Localize bare attach refusals; a descriptive gateway message should still reach the reader. */
internal fun attachmentProblemLabel(message: String): StringResource? = when (message) {
    "not_found" -> Res.string.attach85_missing
    "permission_denied" -> Res.string.attach85_denied
    "profile_mismatch" -> Res.string.attach85_profile
    else -> null
}
