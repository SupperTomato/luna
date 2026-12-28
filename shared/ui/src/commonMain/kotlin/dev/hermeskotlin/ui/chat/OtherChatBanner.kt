package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.PanelLeft
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.keysLabel
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.OtherChatEvent
import dev.hermeskotlin.ui.sessions.SessionsBadge
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.settings.lunaMirrored
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/**
 * The way from a chat to the others: Back on a phone, the sidebar's key on a desktop. It wears a small full moon when
 * another chat has a reply, a copper one when one waits on an approval or an answer. A long press goes to the next chat
 * that needs the user.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SessionsButton(badge: SessionsBadge, onClick: () -> Unit, onNext: (() -> Unit)?) = Tooltip(
    // A desktop's way to the long press is a right-click, which the tooltip names.
    when {
        !isDesktop -> badge.description
        onNext != null && !badge.none -> stringResource(Res.string.chat_sessions_tooltip_next, badge.description, keysLabel("Ctrl+B"))
        else -> stringResource(Res.string.chat_sessions_tooltip, badge.description, keysLabel("Ctrl+B"))
    },
) {
    val haptics = LocalHapticFeedback.current
    val spoken = badge.description
    val shape = if (isDesktop) RoundedCornerShape(Theme[radii][radiusMedium]) else CircleShape
    Box(
        Modifier
            .size(MinTouchTarget)
            .handCursor()
            .then(if (isDesktop && onNext != null) Modifier.onSecondaryPress { onNext() } else Modifier)
            .clip(shape)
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
                indication = rememberHoverIndication(Theme[colors][textColor], shape),
            )
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        UnstyledIcon(
            if (isDesktop) Glyphs.PanelLeft else Glyphs.ChevronLeft,
            contentDescription = null,
            tint = Theme[colors][textSecondary],
            modifier = if (isDesktop) Modifier.size(20.dp) else Modifier.size(22.dp).lunaMirrored(),
        )
        if (!badge.none) {
            // In a gap of the page's own ground, so it stands clear of the glyph.
            Box(Modifier.padding(start = 20.dp, bottom = 20.dp).background(Theme[colors][background], CircleShape).padding(2.dp)) {
                PhaseMark(1f, size = 8.dp, tone = if (badge.urgent) PhaseTone.NeedsYou else PhaseTone.Lit)
            }
        }
    }
}

/**
 * What comes down over the chat when another one replied or waits on the user: that chat's own world with a small moon on
 * it (copper where it waits), what happened, and in the serif how the reply or the question begins. It stands on the page's
 * ground, on the page's margin. A tap anywhere on it opens the chat; next stays on a long press of Sessions. It goes after
 * [BANNER_MILLIS] (or as long as the accessibility settings ask; with a screen reader on, until it's closed), and a
 * sideways swipe takes it away. The view model holds the event, so a rotation doesn't show it twice or start its time
 * over.
 */
@Composable
internal fun OtherChatBanner(
    event: OtherChatEvent,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accessibility = LocalAccessibilityManager.current
    // A preview is there to be read, so it stays a little longer.
    val base = if (event.preview != null) PREVIEW_BANNER_MILLIS else BANNER_MILLIS
    val timeout = remember(accessibility, base) {
        accessibility?.calculateRecommendedTimeoutMillis(base, containsIcons = true, containsText = true, containsControls = true)
            ?: base
    }
    // Under the pointer it stays, being read; once the pointer leaves it has a moment more at least.
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var wasHovered by remember(event.chatId, event.atMillis) { mutableStateOf(false) }
    if (hovered) wasHovered = true
    LaunchedEffect(event.chatId, event.atMillis, timeout, hovered) {
        if (timeout == Long.MAX_VALUE || hovered) return@LaunchedEffect
        val left = timeout - (Clock.System.now().toEpochMilliseconds() - event.atMillis)
        delay(left.coerceAtLeast(if (wasHovered) AFTER_HOVER_MILLIS else 0))
        onDismiss()
    }
    var offset by remember(event.chatId, event.atMillis) { mutableFloatStateOf(0f) }
    // The swipe's handler outlives recompositions (the preview filling in), so it calls the latest dismiss.
    val dismiss by rememberUpdatedState(onDismiss)
    val dismissAt = with(LocalDensity.current) { 96.dp.toPx() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .widthIn(max = READING_WIDTH)
            .fillMaxWidth()
            .hoverable(hover)
            .graphicsLayer {
                translationX = offset
                alpha = 1f - (abs(offset) / (dismissAt * 2)).coerceIn(0f, 0.8f)
            }
            .pointerInput(event.chatId, event.atMillis) {
                detectHorizontalDragGestures(
                    onDragEnd = { if (abs(offset) > dismissAt) dismiss() else offset = 0f },
                    onDragCancel = { offset = 0f },
                ) { _, delta -> offset += delta }
            }
            .dockGround()
            // The cross's glyph, inside a larger target, ends on the page's margin.
            .padding(start = PageCardSide, end = PageGutter - (MinTouchTarget - CROSS) / 2, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .clip(shape)
                .handCursor()
                .clickable(null, rememberHoverIndication(Theme[colors][textColor], shape), onClickLabel = stringResource(Res.string.chat_open), role = Role.Button, onClick = onOpen)
                // Said once as it comes; a newer event that takes its place is said in turn.
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = PageGutter - PageCardSide, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            World(event.chatId, size = 36.dp, mark = WorldMark(1f, if (event.waiting) PhaseTone.NeedsYou else PhaseTone.Lit))
            Column(Modifier.weight(1f)) {
                Text(
                    event.message,
                    style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium),
                    color = Theme[colors][textColor],
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                event.preview?.let { preview ->
                    Text(
                        preview,
                        style = Theme[typography][section],
                        color = Theme[colors][textSecondary],
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_dismiss), onClick = onDismiss, tint = Theme[colors][textTertiary], iconSize = CROSS)
    }
}

private val CROSS = 18.dp

private const val BANNER_MILLIS = 5_000L

/** With a preview to read. */
private const val PREVIEW_BANNER_MILLIS = 7_000L

/** How long a toast the pointer held stays once it leaves, though its own time ran out. */
internal const val AFTER_HOVER_MILLIS = 2_000L
