package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ApprovalMode
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.readApprovalMode
import dev.hermeskotlin.core.chat.writeApprovalMode
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentGlow
import dev.hermeskotlin.designsystem.accentHigh
import dev.hermeskotlin.designsystem.accentLow
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ActionSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.HorizonBarVeil
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.MenuHeading
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.SheetSection
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.glow
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.navPressTint
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.highlight
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.EllipsisVertical
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.PanelLeft
import dev.hermeskotlin.designsystem.icons.PanelsTopLeft
import dev.hermeskotlin.designsystem.icons.Shield
import dev.hermeskotlin.designsystem.icons.ShieldCheck
import dev.hermeskotlin.designsystem.icons.ShieldOff
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.prompt
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.approvals3.Approvals3ModeOffDialog
import dev.hermeskotlin.ui.chat5.Chat5Lists
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.keysLabel
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import dev.hermeskotlin.ui.sessions.SessionsBadge
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.split.LocalSplitAction
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/*
 * Luna's chat: the pieces the chat screen draws that the design system has no component for.
 */

/**
 * Fades what of [list] scrolls under the chat's head: gone under the head itself, then slowly there again below it, so a
 * line that passes goes dark instead of being cut. The chat's first message stands under the head in full. [inset] is the
 * head's height; 0 draws everything as it is.
 */
internal fun Modifier.lunaChatTopFade(inset: Dp, list: LazyListState): Modifier = if (inset <= 0.dp) this else this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val most = LUNA_FADE_BELOW.toPx()
        val passed = if (list.firstVisibleItemIndex > 0) most else list.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, most)
        val start = inset.toPx()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, 0.5f to Color.Black.copy(alpha = 0.36f), 1f to Color.Black,
                startY = start, endY = start + LUNA_FIRST_BELOW.toPx() + passed,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/** The room between the head and the chat's first message, and how much further down the transcript fades once it moves. */
internal val LUNA_FIRST_BELOW = 12.dp
private val LUNA_FADE_BELOW = 26.dp

/**
 * Whether the head has room for the chat's world in a window [width] wide. Below a common phone's width the keys leave
 * the title about 120 dp, and the line under it says what the world's mark would.
 */
internal fun barShowsMoon(width: Dp): Boolean = width >= 360.dp

/**
 * The way back to the chats: a phone's arrow, a desktop's key for its sidebar. A small moon stands by it while another
 * chat needs the user, copper for one that waits and lit for a reply; a long press, or a right click, goes to that chat.
 */
@Composable
internal fun ChatBackKey(badge: SessionsBadge, onClick: () -> Unit, onNext: (() -> Unit)?) = Tooltip(
    // A desktop's way to the long press is a right click, which the tooltip names.
    when {
        !isDesktop -> badge.description
        onNext != null && !badge.none -> stringResource(Res.string.chat_sessions_tooltip_next, badge.description, keysLabel("Ctrl+B"))
        else -> stringResource(Res.string.chat_sessions_tooltip, badge.description, keysLabel("Ctrl+B"))
    },
) {
    val haptics = LocalHapticFeedback.current
    val spoken = badge.description
    // The arrow points the way the app reads from.
    val turned = !isDesktop && LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier
            .size(MinTouchTarget)
            .handCursor()
            .then(if (isDesktop && onNext != null) Modifier.onSecondaryPress { onNext() } else Modifier)
            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onNext?.let { next ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        next()
                    }
                },
                onClickLabel = stringResource(Res.string.chat_sessions_open),
                onLongClickLabel = if (onNext != null) stringResource(Res.string.chat_sessions_next) else null,
                role = Role.Button,
                interactionSource = null,
                indication = rememberHoverIndication(Theme[colors][textColor]),
            )
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        UnstyledIcon(
            if (isDesktop) Glyphs.PanelLeft else Glyphs.ChevronLeft,
            contentDescription = null,
            tint = Theme[colors][textSecondary],
            modifier = Modifier.size(if (isDesktop) 20.dp else 22.dp).then(if (turned) Modifier.scale(scaleX = -1f, scaleY = 1f) else Modifier),
        )
        if (!badge.none) PhaseMark(
            1f,
            Modifier.align(Alignment.TopEnd).padding(if (isDesktop) 4.dp else 8.dp),
            size = 9.dp,
            tone = if (badge.urgent) PhaseTone.NeedsYou else PhaseTone.Lit,
        )
    }
}

/**
 * What More holds beside a chat's own commands, which would otherwise be keys in its head: how Hermes asks before it runs
 * something ([approval], null until the gateway has said it or with its setting off), the reply threads and a second pane.
 */
internal class ChatHeadMenu(
    val approval: ApprovalMode?,
    /** Opens the choices of [approval]. */
    val onApproval: () -> Unit,
    val onThreads: (() -> Unit)?,
    val unreadThreads: Boolean,
    /** Null too while the window has no room for another pane. */
    val onSplit: (() -> Unit)?,
) {
    val empty: Boolean get() = approval == null && onThreads == null && onSplit == null
}

/** [menu]'s rows in the chat's own menu, each group under its name; [more] are rows that stand with the second. */
@Composable
internal fun ChatHeadRows(menu: ChatHeadMenu?, dismiss: () -> Unit, more: (@Composable () -> Unit)?) {
    val mode = menu?.approval
    if (menu != null && mode != null) SheetSection(stringResource(Res.string.moon_chat_approval)) {
        SheetAction(approvalWords(mode), approvalIcon(mode), onClick = { dismiss(); menu.onApproval() })
    }
    val threads = menu?.onThreads
    val split = menu?.onSplit
    if (threads != null || split != null || more != null) SheetSection(stringResource(Res.string.moon_chat_here)) {
        if (threads != null) SheetAction(threadsWords(menu?.unreadThreads == true), Glyphs.MessagesSquare, onClick = { dismiss(); threads() })
        if (split != null) SheetAction(stringResource(Res.string.port_split_screen), Glyphs.PanelsTopLeft, onClick = { dismiss(); split() })
        more?.invoke()
    }
}

/**
 * More: the chat's own menu ([onOpenMenu]), which lists [ChatHeadMenu]'s rows with its own. A chat without one, not begun
 * or in a split pane, opens those by themselves, hung from the key; with none of them either there is no key. The small
 * moon by it is lit for a reply thread with something new, half lit for work going on behind the chat.
 */
@Composable
internal fun ChatMoreKey(onOpenMenu: ((Rect?) -> Unit)?, onOpenThreadList: (() -> Unit)?, unreadThreads: Boolean) {
    val approvals = rememberChatApprovals()
    val split = LocalSplitAction.current?.takeIf { it.enabled }
    var open by remember { mutableStateOf(false) }
    val head = ChatHeadMenu(approvals?.mode, { open = true }, onOpenThreadList, unreadThreads, split?.onClick)
    if (onOpenMenu != null) {
        // The app draws that menu, over this chat: it finds the head's rows here.
        DisposableEffect(head) {
            Chat5Lists.head.value = head
            onDispose { Chat5Lists.head.compareAndSet(head, null) }
        }
    } else if (head.empty) {
        return
    }
    // A plain holder: only the click reads it. The desktop's menu hangs from the key.
    val key = remember { arrayOfNulls<Rect>(1) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        items = {
            approvals?.let { asks ->
                MenuHeading(stringResource(Res.string.moon_chat_approval))
                for (choice in ApprovalMode.entries) {
                    MenuChoice(approvalWords(choice), approvalIcon(choice), selected = choice == asks.mode, onClick = {
                        open = false
                        asks.pick(choice)
                    })
                }
            }
            if (onOpenMenu == null && (onOpenThreadList != null || split != null)) {
                MenuHeading(stringResource(Res.string.moon_chat_here))
                if (onOpenThreadList != null) MenuAction(threadsWords(unreadThreads), Glyphs.MessagesSquare, onClick = {
                    open = false
                    onOpenThreadList()
                })
                if (split != null) MenuAction(stringResource(Res.string.port_split_screen), Glyphs.PanelsTopLeft, onClick = {
                    open = false
                    split.onClick()
                })
            }
        },
    ) {
        Box {
            BarButton(
                if (isDesktop) Glyphs.Ellipsis else Glyphs.EllipsisVertical,
                stringResource(Res.string.chat_options),
                onClick = { if (onOpenMenu != null) onOpenMenu(key[0]) else open = true },
                modifier = Modifier.onGloballyPositioned { key[0] = it.boundsInWindow() },
            )
            val corner = Modifier.align(Alignment.TopEnd).padding(if (isDesktop) 4.dp else 8.dp)
            if (unreadThreads) ThreadDot(corner) else BackgroundWorkDot(corner)
        }
    }
}

/** The open chat's approval [mode], as the gateway says it, and how to [pick] another. */
private class ChatApprovals(val mode: ApprovalMode, val pick: (ApprovalMode) -> Unit)

/**
 * The open chat's approval mode, null until the gateway has said which it is or with Settings' own switch for it off. It is
 * read straight from Koin, so a chat drawn without it (a preview) has none. Off lets Hermes run commands without asking:
 * it asks first, Manual and Smart are one tap.
 */
@Composable
private fun rememberChatApprovals(): ChatApprovals? {
    if (!LocalAppSettings.current.approvalModeButton) return null
    val host = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ChatHost>() }.getOrNull() } ?: return null
    val session by host.session.collectAsState()
    val chat = session ?: return null
    // Only the id: the chat's state changes with every word of a reply.
    val runtime by remember(chat) { chat.state.map { it.runtimeSessionId }.distinctUntilChanged() }.collectAsState(chat.state.value.runtimeSessionId)
    var mode by remember(chat) { mutableStateOf<ApprovalMode?>(null) }
    // Read again whenever the chat attaches (a reconnect, another profile): the mode is the profile's.
    LaunchedEffect(chat, runtime) {
        if (runtime != null) chat.readApprovalMode()?.let { mode = it }
    }
    var askOff by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Approvals3ModeOffDialog(askOff, onDismiss = { askOff = false }) {
        chat.writeApprovalMode(ApprovalMode.Off)?.let { mode = it }
    }
    val shown = mode ?: return null
    return ChatApprovals(shown) { choice ->
        when (choice) {
            shown -> Unit
            ApprovalMode.Off -> askOff = true
            else -> scope.launch { chat.writeApprovalMode(choice)?.let { mode = it } }
        }
    }
}

@Composable
private fun approvalWords(mode: ApprovalMode): String = stringResource(
    when (mode) {
        ApprovalMode.Manual -> Res.string.port2_approval_mode_manual
        ApprovalMode.Smart -> Res.string.port2_approval_mode_smart
        ApprovalMode.Off -> Res.string.port2_approval_mode_off
    },
)

private fun approvalIcon(mode: ApprovalMode): ImageVector = when (mode) {
    ApprovalMode.Manual -> Glyphs.Shield
    ApprovalMode.Smart -> Glyphs.ShieldCheck
    ApprovalMode.Off -> Glyphs.ShieldOff
}

@Composable
private fun threadsWords(unread: Boolean): String = stringResource(if (unread) Res.string.moon_chat_threads_new else Res.string.chat_reply_threads)

/**
 * What the user asked, in the serif: a headline while it is short, its lines about as long as one another, and a step down
 * at each length where it would fill the screen, so that a long one reads as a passage of the same book. The largest phone
 * text doesn't make it larger than a headline can be.
 */
@Composable
internal fun promptStyle(words: String): TextStyle {
    val (size, line) = promptSize(words, LocalDesktopLayout.current)
    val sized = Theme[typography][prompt].copy(fontSize = size.sp, lineHeight = line.sp)
    return (if (size >= PROMPT_HEADLINE_SIZE) sized.copy(lineBreak = LineBreak.Heading) else sized).atMost(PROMPT_MOST)
}

/** The size and the line of [promptStyle] for [words]. A new line counts for as much as it leaves empty. */
internal fun promptSize(words: String, desktop: Boolean = false): Pair<Int, Int> {
    val length = words.length + words.count { it == '\n' } * PROMPT_LINE_LEFT
    return when {
        length <= PROMPT_HEADLINE -> if (desktop) 29 to 36 else 27 to 33
        length <= PROMPT_PASSAGE -> 22 to 28
        else -> 18 to 26
    }
}

/** Up to about four lines of a phone it is a headline, up to about seven of the next size a passage. */
private const val PROMPT_HEADLINE = 120
private const val PROMPT_PASSAGE = 260
private const val PROMPT_LINE_LEFT = 16
private const val PROMPT_HEADLINE_SIZE = 27
private val PROMPT_MOST = 40.dp

/** How far a key reaches past its glyph at each side: one at the page's end is set out by as much, so its glyph ends where the words do. */
@Composable
internal fun keyOverhang(glyph: Dp = if (LocalDesktopLayout.current) 20.dp else 22.dp): Dp = (MinTouchTarget - glyph) / 2

/** The room beside a [WordKey]'s words: one on the page's margin is set out by as much, so that its words start there. */
internal val WordKeyAir: Dp = BareKeyAir

/** The style with every figure as wide as the next, so times and durations line up and don't shift as they count. */
internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/** How tall one line of the style stands at the user's text size, to set icons and buttons level with it. */
@Composable
internal fun TextStyle.lineHeightDp(): Dp = with(LocalDensity.current) { lineHeight.toDp() }

/** What the composer's one lit key does as things stand. */
internal enum class LitKeyAct { Talk, Send, Stop }

/**
 * What the lit key does: it stops Hermes while it works, sends once there are [words] to send, and talks otherwise. An edit
 * that can only go once the reply ends ([held]) leaves it on Stop. Where no voice chat can start ([canTalk]) it rests as Send.
 */
internal fun litKeyAct(running: Boolean, words: Boolean, held: Boolean, canTalk: Boolean): LitKeyAct = when {
    running && (!words || held) -> LitKeyAct.Stop
    words || !canTalk -> LitKeyAct.Send
    else -> LitKeyAct.Talk
}

/** How large the lit key is: a finger's whole target, a little less under a mouse. */
internal val LitKeySize: Dp
    @Composable get() = if (LocalDesktopLayout.current) 42.dp else 48.dp

/**
 * The one lit key of a composer: a full moon to press, as Talk is on the bar at the foot of the main pages. [icon] says what
 * it does, a solid square for stop where there is none. While it can't act its light is out: a flat, quiet disc. A long
 * press ([onLongClick]), or a right click, is for a second way to do the same; [hint] is what a mouse is told, with the keys
 * that do it. The kit's own moon to press can be neither off nor held, which is why this one is drawn here.
 */
@Composable
internal fun LitKey(
    icon: ImageVector?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hint: String = label,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
) = Tooltip(hint, modifier) {
    val ink = Theme[colors][if (enabled) onAccent else textTertiary]
    val high = Theme[colors][accentHigh]
    val mid = Theme[colors][accent]
    val low = Theme[colors][accentLow]
    val off = Theme[colors][surface3]
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val disc = LitKeySize
    Box(
        Modifier
            .size(disc)
            .then(if (enabled) Modifier.glow(CircleShape, Shadow(radius = 24.dp, color = Theme[colors][accentGlow])) else Modifier)
            .clip(CircleShape)
            .drawWithCache {
                val across = size.minDimension
                val face = Brush.radialGradient(0f to high, 0.55f to mid, 1f to low, center = Offset(across * 0.34f, across * 0.28f), radius = across * 0.86f)
                onDrawBehind {
                    if (enabled) drawRect(face) else drawRect(off)
                    if (enabled && pressed) drawRect(low.fade(0.55f))
                }
            }
            .handCursor(enabled)
            .then(if (isDesktop && enabled && onLongClick != null) Modifier.onSecondaryPress { onLongClick() } else Modifier)
            .combinedClickable(
                interactionSource = interaction,
                // The keyboard's ring in the glyph's colour: the accent wouldn't show on the accent.
                indication = rememberHoverIndication(ink, ring = ink, shape = CircleShape),
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            UnstyledIcon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(disc * 0.45f))
        } else {
            // The set's own square is an outline.
            Box(Modifier.size(disc * 0.3f).background(ink, RoundedCornerShape(4.dp)))
        }
    }
}

/**
 * One of the quiet keys beside the lit one: a [glyph] alone in the middle of its target, in the ink it is handed, with a
 * light round tint while it is held or under a mouse. The kit's icon button has no long press, and takes an icon only, where
 * the microphone shows the level of a voice.
 */
@Composable
internal fun GlyphKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Theme[colors][textSecondary],
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    glyph: @Composable (ink: Color) -> Unit,
) = Tooltip(label, modifier) {
    val ink = if (enabled) tint else tint.fade(0.45f)
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(MinTouchTarget)
            .clip(CircleShape)
            .handCursor(enabled)
            .navPressTint(interaction, ink)
            .combinedClickable(
                interactionSource = interaction,
                indication = rememberHoverIndication(ink, CircleShape),
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { glyph(ink) }
}

/**
 * The ground everything over the composer stands on: the page's own colour, and above it a stretch over which what scrolls
 * behind goes dark, so no line of the conversation runs into the words here or is cut by the horizon under them.
 */
@Composable
internal fun Modifier.lunaDockGround(): Modifier {
    val ground = Theme[colors][groundColor]
    return drawWithCache {
        val above = HorizonBarVeil.toPx()
        val dark = Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.45f to ground.fade(0.66f), 0.92f to ground, startY = -above, endY = 0f)
        onDrawBehind {
            drawRect(dark, topLeft = Offset(0f, -above), size = Size(size.width, above + 1f))
            drawRect(ground)
        }
    }
}

/**
 * The ground of a line over the conversation's top: the page's own colour from the head down to the line's foot, and under
 * that a short stretch over which what scrolls by comes back into sight.
 */
@Composable
internal fun Modifier.lunaTopGround(): Modifier {
    val ground = Theme[colors][groundColor]
    return drawWithCache {
        val above = LUNA_TOP_GAP.toPx()
        val fade = LUNA_FADE_BELOW.toPx()
        val back = Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), startY = size.height, endY = size.height + fade)
        onDrawBehind {
            drawRect(ground, topLeft = Offset(0f, -above), size = Size(size.width, size.height + above))
            drawRect(back, topLeft = Offset(0f, size.height), size = Size(size.width, fade))
        }
    }
}

/** How far the first line over the conversation's top stands under the head. */
internal val LUNA_TOP_GAP = 8.dp

/** The glass's lit top edge (the design's `hl`), drawn inside [shape]'s top, for floating chrome that isn't [glass]. */
@Composable
internal fun Modifier.lunaTopHighlight(@Suppress("UNUSED_PARAMETER") shape: Shape): Modifier {
    val edge = Theme[colors][highlight]
    if (edge.alpha == 0f) return this
    return drawWithContent {
        drawContent()
        val inset = 22.dp.toPx().coerceAtMost(size.width / 4)
        drawLine(edge, Offset(inset, 1.5f), Offset(size.width - inset, 1.5f), strokeWidth = 1.dp.toPx())
    }
}

/**
 * Widens a row by [by] at its start and draws it that far out, so the first icon's glyph (not its touch target) lines up
 * with the text above; the end stays where it was.
 */
internal fun Modifier.lunaBleedStart(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx().coerceAtLeast(0)
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }
    val wider = constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra)
    val placeable = measurable.measure(wider)
    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-extra, 0) }
}

/**
 * Lays a control out [by] shorter above and below than it is and draws it over the gaps there: what's in it keeps the
 * text's rhythm, and it still takes taps over its whole height.
 */
internal fun Modifier.lunaReachOver(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val reach = by.roundToPx().coerceIn(0, placeable.height / 2)
    layout(placeable.width, placeable.height - 2 * reach) { placeable.placeRelative(0, -reach) }
}

/** TalkBack and keyboard activate the prompt directly. A finger still has to hold it. */
@Composable
internal fun Modifier.lunaPromptActions(ink: Color, open: () -> Unit): Modifier {
    val label = stringResource(Res.string.chat_message_actions)
    val haptics = LocalHapticFeedback.current
    val longPress = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        open()
    }
    return clickable(
        interactionSource = null,
        indication = rememberHoverIndication(ink),
        onClickLabel = label,
        onClick = open,
    ).semantics { onLongClick(label) { longPress(); true } }
        // The inner detector consumes taps before clickable, without intercepting controls inside the bubble.
        .pointerInput(longPress) { detectTapGestures(onLongPress = { longPress() }) }
}

/** The actions for a long press on a sent prompt. The desktop keeps its pointer context menu. */
@Composable
internal fun LunaPromptActions(onDismiss: () -> Unit, items: List<RowMenuItem>) {
    ActionSheet(visible = true, onDismiss = onDismiss) {
        Column(if (LocalDesktopLayout.current) Modifier else Modifier.verticalScroll(rememberScrollState())) {
            SheetHeader(stringResource(Res.string.chat_message_actions))
            for (item in items) {
                SheetAction(item.label, item.icon, onClick = { onDismiss(); item.run() })
            }
        }
    }
}

/** Holds the places of two exchanges while a chat opens: the time, the lines of a prompt, those of the reply under it. */
@Composable
internal fun LunaTranscriptSkeleton() {
    Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 14.dp)) {
        for ((asked, answered) in listOf(listOf(1f, 0.58f) to listOf(1f, 0.94f, 0.62f), listOf(0.8f) to listOf(1f, 0.9f, 0.97f, 0.4f))) {
            Skeleton(Modifier.width(38.dp).height(11.dp))
            for (width in asked) Skeleton(Modifier.padding(top = 10.dp).fillMaxWidth(width).height(22.dp))
            Spacer(Modifier.height(8.dp))
            for (width in answered) Skeleton(Modifier.padding(top = 11.dp).fillMaxWidth(width).height(13.dp))
            Spacer(Modifier.height(40.dp))
        }
    }
}
