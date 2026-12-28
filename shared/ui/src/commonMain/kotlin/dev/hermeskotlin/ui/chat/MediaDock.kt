package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.surfaceElevated
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Maximize2
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.KeepScreenOn
import dev.hermeskotlin.ui.components.PageCardSide
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The audio clip the player holds, over the composer while its row is scrolled out of sight: its name (a tap goes
 * back to it), play and pause, how far it is, and Close, which stops it. At its end it stays, paused, offering to
 * play again as the row does, until closed or another clip starts.
 */
@Composable
internal fun MiniPlayer(player: ChatMediaPlayer, rows: ClipRows, starting: () -> Boolean, onNotice: (String) -> Unit) {
    val state by player.state.collectAsStateWithLifecycle()
    val shows by remember(rows) { derivedStateOf { miniPlayerShows(state, state.key?.let(rows::inView) == true) } }
    val waitForVoice = stringResource(Res.string.portmedia_media_wait_for_voice)
    // Kept through the fold away, so the bar doesn't empty before it leaves.
    var last by remember { mutableStateOf(state) }
    if (shows) last = state
    AnimatedVisibility(visible = shows, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        MiniPlayerBar(
            state = last,
            onToggle = {
                when {
                    last.phase == PlaybackPhase.Playing || last.phase == PlaybackPhase.Loading -> player.pause()
                    !starting() -> onNotice(waitForVoice)
                    else -> player.resume()
                }
            },
            onShow = { last.key?.let(rows::show) },
            onClose = player::stop,
        )
    }
}

/**
 * One row over the composer: play or pause, the clip's name and time over a thin line that fills, and Close. Its keys are
 * quiet, as the lit one down here is the composer's.
 */
@Composable
private fun MiniPlayerBar(state: PlaybackState, onToggle: () -> Unit, onShow: () -> Unit, onClose: () -> Unit) {
    val name = state.media?.name.orEmpty()
    val pause = stringResource(Res.string.portmedia_media_pause_named, name)
    val ink = Theme[colors][textColor]
    Row(
        Modifier
            .padding(horizontal = PageCardSide, vertical = 4.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surfaceElevated], floating = true)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state.phase) {
            // As large as the key it turns into, so a clip starting doesn't change the row's shape.
            PlaybackPhase.Loading -> Box(
                Modifier.size(MinTouchTarget).clip(CircleShape).clickable(role = Role.Button, onClick = onToggle).semantics { contentDescription = pause },
                contentAlignment = Alignment.Center,
            ) { Spinner(Modifier.size(18.dp), color = ink) }
            PlaybackPhase.Playing -> IconButton(Glyphs.Pause, contentDescription = pause, onClick = onToggle, tint = ink)
            PlaybackPhase.Ended -> IconButton(Glyphs.RotateCcw, contentDescription = stringResource(Res.string.portmedia_media_replay_named, name), onClick = onToggle, tint = ink)
            else -> IconButton(Glyphs.Play, contentDescription = stringResource(Res.string.portmedia_media_play_named, name), onClick = onToggle, tint = ink)
        }
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .clickable(onClickLabel = stringResource(Res.string.portmedia_media_show_in_chat), onClick = onShow)
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Row {
                Text(
                    name,
                    style = Theme[typography][label],
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
                Text(
                    playTimeLabel(state.positionMs, state.durationMs),
                    style = Theme[typography][caption],
                    color = Theme[colors][textTertiary],
                    maxLines = 1,
                    modifier = Modifier.padding(start = 10.dp).alignByBaseline(),
                )
            }
            PlayedLine(state, Theme[colors][surface3], Modifier)
        }
        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.portmedia_media_stop_named, name), onClick = onClose)
    }
}

/** How far through a clip is, as a thin line over [track]; the row in the chat has the seek bar. */
@Composable
private fun PlayedLine(state: PlaybackState, track: Color, modifier: Modifier) {
    Box(modifier.fillMaxWidth().height(2.dp).clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxWidth(state.played).fillMaxHeight().clip(CircleShape).background(Theme[colors][accent]))
    }
}

/** How wide the video window stands, as a part of the chat's width, and its bounds. */
private const val POPUP_WIDTH = 0.45f
private val POPUP_MIN_WIDTH = 160.dp
private val POPUP_MAX_WIDTH = 360.dp
private val POPUP_MARGIN = 12.dp

/** How long the window's buttons stay after a tap while the video plays. */
private const val VIDEO_CONTROLS_MS = 3_000L

/** From here up, the window has room for three lines under the button at its centre. */
private val POPUP_TALL = 160.dp

/**
 * Whether the window is too narrow for Close and Full screen side by side, [target] wide each, as a portrait clip's can
 * be above the keyboard: Full screen then takes the bottom corner instead of lying over Close.
 */
internal fun expandBelow(width: Dp, target: Dp): Boolean = width < target * 2

/**
 * The video the player holds, in a small window over the chat that the user can read and type under. It can be
 * dragged anywhere and settles in the nearest corner of the conversation, clear of the top bar, the keyboard and
 * the composer ([bottomInset]); a tap shows play and pause, full screen, and Close. Full screen opens over it and hands the
 * picture back when it closes, the clip playing on throughout.
 */
@Composable
internal fun VideoPopup(player: ChatMediaPlayer, bottomInset: Dp, starting: () -> Boolean, onNotice: (String) -> Unit, rows: ClipRows? = null) {
    val shown = player.video.collectAsStateWithLifecycle().value ?: return
    val inline = shown.mode == VideoMode.Inline
    if (inline && rows == null) return
    val media = shown.media
    val state = player.state.collectAsStateWithLifecycle().value.of(media.key)
    if (shown.mode != VideoMode.Full) KeepScreenOn(state.phase == PlaybackPhase.Playing)
    var corner by rememberSaveable { mutableStateOf(PopupCorner.BottomEnd) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        val density = LocalDensity.current
        val widthDp = (maxWidth * POPUP_WIDTH).coerceIn(POPUP_MIN_WIDTH.coerceAtMost(maxWidth), POPUP_MAX_WIDTH.coerceAtMost(maxWidth))
        val aspect = state.videoAspect?.takeIf { it.isFinite() && it > 0f }
        val area = with(density) { Rect(0f, 0f, constraints.maxWidth.toFloat(), (constraints.maxHeight - bottomInset.toPx()).coerceAtLeast(0f)) }
        val readable = origin?.let { at -> rows?.viewport?.translate(-at)?.intersect(area) } ?: area
        val margin = with(density) { POPUP_MARGIN.toPx() }
        val window = popupVideoSize(with(density) { widthDp.toPx() }, area.size, margin, aspect)
        val popup = Rect(cornerOffset(corner, area, window, margin), window)
        fun rowBounds() = origin?.let { at -> rows?.videoBoundsOf(media.key)?.translate(-at) }
        val rowSize by remember(rows, media.key) { derivedStateOf { rows?.videoBoundsOf(media.key)?.size } }
        val motion = remember(media.key) { Animatable(popup, Rect.VectorConverter) }
        var previous by remember(media.key) { mutableStateOf(shown.mode) }
        var moving by remember(media.key) { mutableStateOf(false) }
        var placed by remember(media.key) { mutableStateOf(false) }
        var dragging by remember(media.key) { mutableStateOf(false) }
        val following = inline && !moving && previous == VideoMode.Inline
        val leavingInline = !inline && !moving && previous == VideoMode.Inline && shown.mode != VideoMode.Full
        // At rest, position is read only during placement, not composition or a snapTo coroutine per scroll frame.
        val target = if (inline) (if (following) null else rowBounds()) else popup
        val scope = rememberCoroutineScope()
        // Only transfers/drag settling animate; a moving inline destination can still retarget a transfer.
        LaunchedEffect(shown.mode, target, rowSize, area, origin, dragging) {
            if (following && placed) return@LaunchedEffect
            val destination = (if (inline) target ?: rowBounds() else target) ?: return@LaunchedEffect
            val transfer = previous != shown.mode && previous != VideoMode.Full && shown.mode != VideoMode.Full
            if (transfer && previous == VideoMode.Inline) rowBounds()?.let { motion.snapTo(it) }
            previous = shown.mode
            if (dragging) { moving = false; return@LaunchedEffect }
            if (shown.mode == VideoMode.Full) moving = false
            val reduced = (currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f) <= 0f
            if (placed && !reduced && (transfer || moving)) {
                moving = true
                // The row may already have scrolled away. Start at its readable edge, not beyond the screen.
                val from = motion.value
                if (!from.overlaps(area) && area.width > 0f && area.height > 0f) {
                    motion.snapTo(Rect(Offset(
                        from.left.coerceIn(area.left - from.width + 1f, area.right - 1f),
                        from.top.coerceIn(area.top - from.height + 1f, area.bottom - 1f),
                    ), from.size))
                }
                motion.animateTo(destination, tween(220, easing = FastOutSlowInEasing))
            } else motion.snapTo(destination)
            moving = false
            placed = true
        }
        val frameSize = if (following || leavingInline) rowSize ?: motion.value.size else motion.value.size
        val inWindow = stringResource(Res.string.portmedia_media_video_in_window, media.name)
        val waitForVoice = stringResource(Res.string.portmedia_media_wait_for_voice)
        val bounds by rememberUpdatedState(area)
        // In its row, the corners of the slot it fills (MediaCard).
        val shape = RoundedCornerShape(Theme[radii][if (inline) radiusLarge else radiusMedium])
        val clipping = if (following) readable else area
        Box(Modifier.fillMaxSize().clip(GenericShape { _, _ -> addRect(clipping) })) {
            Box(
                Modifier
                    .offset {
                        val frame = if (following || leavingInline) rowBounds() ?: motion.value else motion.value
                        IntOffset(frame.left.roundToInt(), frame.top.roundToInt())
                    }
                    .size(with(density) { frameSize.width.toDp() }, with(density) { frameSize.height.toDp() })
                    .graphicsLayer { alpha = if (shown.mode != VideoMode.Full && placed && (if (following) rowBounds() != null else target != null)) 1f else 0f }
                    .shadow(if (following) 0.dp else 12.dp, shape)
                    .clip(shape).background(MediaStage.backdrop)
                    // A shadow can't lift the window off a black chat; a fine edge does.
                    .then(if (inline) Modifier else Modifier.border(1.dp, Theme[colors][strokeStrong], shape))
                    .then(rows?.scrollState?.let { scroll ->
                        Modifier.scrollable(scroll, Orientation.Vertical, reverseDirection = true, enabled = inline || scroll.isScrollInProgress)
                    } ?: Modifier),
            ) {
                // Keep the chat output mounted under fullscreen so it is ready when the dialog closes.
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VideoSurface(player, if (aspect != null) Modifier.aspectRatio(aspect) else Modifier.fillMaxSize(), controls = false)
                }
                if (state.phase == PlaybackPhase.Failed) Text(
                    state.failure?.text() ?: stringResource(Res.string.portmedia_media_video_failed),
                    style = Theme[typography][caption], color = MediaStage.ink, overflow = TextOverflow.Ellipsis,
                    // The window has its button to try again at the centre, so the reason goes under it.
                    maxLines = if (inline || frameSize.height >= with(density) { POPUP_TALL.toPx() }) 3 else 1,
                    modifier = Modifier.align(if (inline) Alignment.Center else Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            val drag = if (inline) Modifier else Modifier.pointerInput(media.key) {
                fun settle() { moving = true; dragging = false }
                detectDragGestures(
                    onDragStart = { dragging = true; player.showVideo(VideoMode.Popup) },
                    onDragEnd = { corner = nearestCorner(motion.value.topLeft, bounds, motion.value.size); settle() },
                    onDragCancel = { settle() },
                    onDrag = { change, amount ->
                        change.consume()
                        val current = motion.value
                        val next = current.topLeft + amount
                        val at = Offset(
                            next.x.coerceIn(bounds.left, (bounds.right - current.width).coerceAtLeast(bounds.left)),
                            next.y.coerceIn(bounds.top, (bounds.bottom - current.height).coerceAtLeast(bounds.top)),
                        )
                        scope.launch { motion.snapTo(Rect(at, current.size)) }
                    },
                )
            }
            if (shown.mode != VideoMode.Full && placed && (if (following) rowSize != null else target != null)) key(media.key, shown.mode) {
                VideoControls(
                    modifier = Modifier
                        .offset {
                            val frame = if (following || leavingInline) rowBounds() ?: motion.value else motion.value
                            IntOffset(frame.left.roundToInt(), frame.top.roundToInt())
                        }
                        .size(with(density) { frameSize.width.toDp() }, with(density) { frameSize.height.toDp() })
                        .clip(shape)
                        .then(drag),
                    pictureInteractionModifier = rows?.scrollState?.let { scroll ->
                        Modifier.scrollable(scroll, Orientation.Vertical, reverseDirection = true, enabled = inline || scroll.isScrollInProgress)
                    } ?: Modifier,
                    description = if (inline) media.name else inWindow,
                    media = media, state = state,
                    onToggle = {
                        when {
                            state.phase == PlaybackPhase.Playing || state.phase == PlaybackPhase.Loading -> player.pause()
                            !starting() -> onNotice(waitForVoice)
                            else -> player.resume()
                        }
                    },
                    onExpand = { player.showVideo(VideoMode.Full) }, onClose = player::closeVideo,
                    inline = inline,
                )
            }
        }
    }
}

@Composable
internal fun VideoControls(
    modifier: Modifier = Modifier,
    description: String,
    media: PlayableMedia,
    state: PlaybackState,
    onToggle: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    inline: Boolean = false,
    pictureInteractionModifier: Modifier = Modifier,
) {
    if (inline) {
        val label = stringResource(
            if (state.phase == PlaybackPhase.Playing || state.phase == PlaybackPhase.Loading)
                Res.string.portmedia_media_pause_named else Res.string.portmedia_media_play_named,
            media.name,
        )
        Box(modifier.then(pictureInteractionModifier)
            .clickable(onClickLabel = label, onClick = onToggle)
            .semantics { contentDescription = description })
        return
    }
    var controls by remember(media.key) { mutableStateOf(true) }
    var interaction by remember(media.key) { mutableIntStateOf(0) }
    var pressed by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val exploring = rememberVideoTouchExploration()
    val accessibility = LocalAccessibilityManager.current
    val timeout = accessibility?.calculateRecommendedTimeoutMillis(VIDEO_CONTROLS_MS, containsIcons = true, containsControls = true) ?: VIDEO_CONTROLS_MS
    fun reveal() { controls = true; interaction++ }
    LaunchedEffect(interaction, state.phase, pressed, focused, exploring, timeout) {
        if (state.phase == PlaybackPhase.Playing && !pressed && !focused && !exploring) {
            delay(timeout)
            controls = false
        }
    }
    val showControls = stringResource(Res.string.portmedia_media_show_controls)
    val visible = controls || state.phase !in setOf(PlaybackPhase.Playing, PlaybackPhase.Loading) || pressed || focused || exploring
    val interactionModifier = Modifier.pointerInput(media.key) {
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    pressed = event.changes.any { it.pressed }
                    if (pressed) reveal()
                }
            }
        } finally { pressed = false }
    }
    Box(modifier.onFocusChanged { focused = it.hasFocus }.focusGroup().then(interactionModifier)) {
        Box(Modifier.fillMaxSize().then(interactionModifier).then(pictureInteractionModifier)
            .clickable(onClickLabel = showControls) { reveal() }
            .semantics { contentDescription = description })
        // Inline buffers in the chat footer; floating video still buffers in the center.
        if (state.phase == PlaybackPhase.Loading) {
            val loading = stringResource(Res.string.portmedia_media_loading)
            Box(Modifier.align(Alignment.Center).size(48.dp).background(MediaStage.scrim, CircleShape), contentAlignment = Alignment.Center) {
                Spinner(Modifier.size(24.dp).semantics { contentDescription = loading }, color = MediaStage.ink)
            }
        }
        AnimatedVisibility(modifier = Modifier.fillMaxSize(), visible = visible, enter = fadeIn(), exit = fadeOut()) {
            // Each button has a dark disc of its own: over a bright frame the veil alone leaves white on pale grey.
            BoxWithConstraints(Modifier.fillMaxSize().background(MediaStage.veil)) {
                val below = expandBelow(maxWidth, MinTouchTarget)
                // The bottom edge is free for it unless Full screen or the reason a clip failed is there.
                if (!below && state.durationMs != null && state.phase != PlaybackPhase.Failed) {
                    PlayedLine(state, MediaStage.rim, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 8.dp))
                }
                IconButton(
                    Glyphs.Maximize2, contentDescription = stringResource(Res.string.portmedia_media_full_screen),
                    onClick = onExpand, tint = MediaStage.ink, containerColor = MediaStage.scrim, iconSize = 18.dp,
                    modifier = Modifier.align(if (below) Alignment.BottomEnd else Alignment.TopEnd).then(interactionModifier),
                )
                IconButton(
                    Glyphs.X, contentDescription = stringResource(Res.string.portmedia_media_close_named, media.name),
                    onClick = onClose, tint = MediaStage.ink, containerColor = MediaStage.scrim, iconSize = 18.dp,
                    modifier = Modifier.align(Alignment.TopStart),
                )
                if (state.phase != PlaybackPhase.Loading) {
                    val words = when (state.phase) {
                        PlaybackPhase.Playing -> Res.string.portmedia_media_pause_named
                        PlaybackPhase.Ended -> Res.string.portmedia_media_replay_named
                        PlaybackPhase.Failed -> Res.string.portmedia_media_retry_named
                        else -> Res.string.portmedia_media_play_named
                    }
                    val description = stringResource(words, media.name)
                    val again = state.phase.startsOver
                    IconButton(
                        if (again) Glyphs.RotateCcw else videoPlayIcon(state.phase == PlaybackPhase.Playing),
                        contentDescription = description,
                        onClick = onToggle,
                        tint = MediaStage.ink,
                        containerColor = MediaStage.scrim,
                        iconSize = if (again) 20.dp else 32.dp,
                        modifier = Modifier.align(Alignment.Center).clip(CircleShape),
                    )
                }
            }
        }
    }
}
