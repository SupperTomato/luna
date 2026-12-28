package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Maximize2
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.PictureInPicture2
import dev.hermeskotlin.designsystem.icons.Minimize2
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.Share2
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.Text
import com.composeunstyled.UnstyledButton
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.media.MediaType
import dev.hermeskotlin.core.media.PlaySource
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.KeepScreenOn
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.launch
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** The seek bar's thumb, by its radius. */
private val SEEK_THUMB = 5.dp

/** The line a clip is played along: how thick it is, and the height a finger finds it by. */
private val SEEK_LINE = 3.dp
private val SEEK_ROOM = 28.dp

/** A play key's disc stands this far inside the 48dp that take a touch; it is the disc that stands on the margin. */
private val PLAY_INSET = 4.dp

/** How far the keys beside a clip's name reach over the gaps above and below, so the two lines of a sound read as one thing. */
private val NAME_REACH = 6.dp

/** How long the name and the key over a full-screen video stay after a touch while it plays. */
private const val VIEWER_BAR_MS = 3_000L

/**
 * A clip in a message, on the page itself. A sound is its name and, under it, one line: play, how far it is, the time. A
 * video is its picture, played inline on Android or in a window over the chat (from where it goes full screen), with its
 * name and keys under it like a caption. Save and Share stay on both, fetched the way a file's row fetches them; [save]
 * is null where there's nothing to fetch.
 */
@Composable
internal fun MediaCard(
    media: PlayableMedia,
    save: (suspend () -> ByteArray?)?,
    /** What a failed Save or Share says; null says it couldn't get the clip. */
    failure: String? = null,
) {
    val player = LocalChatMediaPlayer.current
    val sources = LocalMediaSources.current
    val starting = LocalMediaStarting.current
    val rows = LocalClipRows.current
    val state = player.state.collectAsStateWithLifecycle().value.of(media.key)
    val shown = player.video.collectAsStateWithLifecycle().value?.takeIf { it.media.key == media.key }
    val resolve: (suspend () -> PlaySource)? = media.source?.let { source -> sources?.let { find -> suspend { find(source) } } }
    val canPlay = media.bytes != null || resolve != null
    val inlineCard = media.type == MediaType.Video && player.inlineVideo && rows != null
    val started = state.key != null && state.phase != PlaybackPhase.Failed
    val actions = rememberMediaActions()
    val notify = LocalNotice.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val couldntGet = failure ?: stringResource(Res.string.portmedia_media_get_failed, media.name)
    val waitForVoice = stringResource(Res.string.portmedia_media_wait_for_voice)

    fun withBytes(action: suspend (ByteArray) -> Unit) {
        if (busy || save == null) return
        busy = true
        scope.launch {
            try {
                val bytes = save()
                if (bytes == null) notify(couldntGet) else action(bytes)
            } finally {
                busy = false
            }
        }
    }

    fun toggle() {
        when {
            !canPlay -> Unit
            state.phase == PlaybackPhase.Playing || state.phase == PlaybackPhase.Loading -> player.pause()
            !starting() -> notify(waitForVoice)
            // A tap starts inline in an Android chat; an already floating video stays in its window.
            media.type == MediaType.Video -> player.openVideo(media, resolve, shown?.mode ?: if (player.inlineVideo && rows != null) VideoMode.Inline else VideoMode.Popup)
            else -> player.play(media, resolve)
        }
    }

    // The dock stands in for audio and video only once their row has left the readable viewport.
    val message = LocalMessageKey.current
    val row = remember { Any() }
    if (rows != null) DisposableEffect(rows, row) { onDispose { rows.forget(row) } }
    val place = Modifier
        .then(
            if (rows == null) Modifier else Modifier.onGloballyPositioned { coordinates ->
                // Unclipped, so a row half under the composer reads as half seen.
                rows.report(row, media.key, message, Rect(coordinates.positionInWindow(), coordinates.size.toSize()))
            },
        )
        .widthIn(max = MediaRowWidth)
        .fillMaxWidth()
    val trouble = clipTrouble(state, canPlay)
    val troubleInk = Theme[colors][if (canPlay) danger else textTertiary]
    val fileKeys = @Composable {
        if (save != null) {
            ClipFileKeys(
                media.name,
                busy = busy,
                folded = inlineCard,
                onSave = { withBytes { notify(actions.save(it, media.name)) } },
                onShare = { withBytes { actions.share(it, media.name) } },
            )
        }
    }

    if (media.type == MediaType.Audio) {
        // Its waveform and measured length (VoiceOutput3Waves.kt).
        val wave = rememberAudioWave(media, resolve, started = state.key != null)
        val peaks = wave?.peaks
        val length = (state.durationMs ?: wave?.durationMs)?.takeIf { it > 0 }
        Column(place) {
            // As high before a sound is played as after, so playing one doesn't push the chat down.
            Row(
                Modifier.lunaReachOver(NAME_REACH).reach(0.dp, MediaRowLight).heightIn(min = MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f).padding(end = 8.dp)) {
                    ClipName(media.name, Modifier.weight(1f, fill = false).alignByBaseline())
                    if (length != null) {
                        Text(
                            formatPlayTime(length),
                            style = Theme[typography][caption],
                            color = Theme[colors][textTertiary],
                            maxLines = 1,
                            modifier = Modifier.padding(start = 8.dp).alignByBaseline(),
                        )
                    }
                }
                if (started) SpeedButton(state.speed) { player.setSpeed(media.key, nextSpeed(state.speed)) }
                fileKeys()
            }
            Row(Modifier.reach(PLAY_INSET, 0.dp), verticalAlignment = Alignment.CenterVertically) {
                PlayButton(media, state, enabled = canPlay, onClick = { toggle() })
                Box(Modifier.weight(1f).padding(start = 4.dp)) {
                    when {
                        peaks != null && (started || state.key == null) ->
                            AudioWaveBar(peaks, state, wave?.durationMs ?: 0L, onSeek = if (started) ({ player.seekTo(media.key, it) }) else null)
                        started -> SeekBar(state, onSeek = { player.seekTo(media.key, it) })
                        else -> RestingLine()
                    }
                }
                if (started) {
                    Text(
                        formatPlayTime(state.positionMs),
                        style = Theme[typography][caption],
                        color = Theme[colors][textSecondary],
                        maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            if (trouble != null) {
                Text(trouble, style = Theme[typography][bodySmall], color = troubleInk, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp))
            }
        }
        return
    }

    val thumbnail = rememberVideoThumbnail(media)
    // While the clip floats or fills the screen, its window has the controls.
    val controlsHere = shown == null || shown.mode == VideoMode.Inline
    // The playing picture is cut to the same corners (VideoPopup).
    val pictureShape = RoundedCornerShape(Theme[radii][radiusLarge])
    val reportVideo = if (rows == null) Modifier else {
        val report: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = { coordinates ->
            rows.reportVideo(row, media.key, Rect(coordinates.positionInWindow(), coordinates.size.toSize()))
        }
        // Placement feeds the overlay early; global positioning also catches ancestor-layer moves.
        Modifier.onPlaced(report).onGloballyPositioned(report)
    }
    Column(place) {
        // The picture stands on the margin with the words under it, as wide as its own shape lets it be.
        if (shown != null && inlineCard) {
            Box(
                Modifier.heightIn(max = 480.dp)
                    .aspectRatio(state.videoAspect ?: (thumbnail?.let { it.width.toFloat() / it.height } ?: (16f / 9f)))
                    .then(reportVideo).clip(pictureShape).background(MediaStage.backdrop),
                contentAlignment = Alignment.Center,
            ) {
                if (shown.mode == VideoMode.Full) thumbnail?.let {
                    Image(it, media.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                // The place a floating clip left says where it went, rather than looking like a picture that failed.
                if (shown.mode == VideoMode.Popup || shown.mode == VideoMode.Detached) {
                    UnstyledIcon(Glyphs.PictureInPicture2, contentDescription = null, tint = MediaStage.inkQuiet, modifier = Modifier.size(28.dp))
                }
            }
        } else if (thumbnail != null) {
            Box(
                Modifier.heightIn(max = 480.dp).aspectRatio(thumbnail.width.toFloat() / thumbnail.height).then(reportVideo)
                    .clip(pictureShape).clickable(enabled = canPlay, onClick = { toggle() }),
                contentAlignment = Alignment.Center,
            ) {
                Image(bitmap = thumbnail, contentDescription = media.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                if (!inlineCard) PlayButton(media, state, enabled = canPlay, onClick = { toggle() }, overPicture = true)
            }
        }
        val pictured = thumbnail != null || (shown != null && inlineCard)
        val playHere = if (inlineCard) controlsHere else thumbnail == null
        Row(
            Modifier.padding(top = if (pictured) 6.dp else 0.dp).reach(if (playHere || inlineCard) PLAY_INSET else 0.dp, MediaRowLight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (playHere) {
                PlayButton(media, state, enabled = canPlay, onClick = { toggle() }, inlineVideo = inlineCard)
            } else if (inlineCard) {
                Spacer(Modifier.size(48.dp)) // Keep the row steady while the controls are in the window.
            }
            Column(
                Modifier.weight(1f).padding(start = if (playHere || inlineCard) 8.dp else 0.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ClipName(media.name)
                if (inlineCard && started && shown?.mode == VideoMode.Inline) {
                    SeekBar(state, onSeek = { player.seekTo(media.key, it) })
                }
                Text(
                    trouble ?: videoLine(state, shown?.mode),
                    style = Theme[typography][caption],
                    color = if (trouble != null) troubleInk else Theme[colors][textTertiary],
                    // Why a clip failed is worth its lines on a narrow phone.
                    maxLines = if (trouble != null) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (inlineCard && controlsHere) {
                IconButton(Glyphs.Maximize2, contentDescription = stringResource(Res.string.portmedia_media_full_screen), enabled = canPlay, onClick = {
                    when {
                        shown != null -> player.showVideo(VideoMode.Full)
                        starting() -> player.openVideo(media, resolve, VideoMode.Full)
                        else -> notify(waitForVoice)
                    }
                })
            }
            fileKeys()
        }
    }
}

@Composable
internal expect fun rememberVideoThumbnail(media: PlayableMedia): ImageBitmap?

/** A clip's name in one line, cut in the middle so that it still ends in what kind of file it is. */
@Composable
private fun ClipName(name: String, modifier: Modifier = Modifier) = Text(
    name,
    style = lunaRowWords,
    color = Theme[colors][textColor],
    maxLines = 1,
    overflow = TextOverflow.MiddleEllipsis,
    modifier = modifier,
)

/** What can be done with a clip's file: Save and Share, or one menu of both where the row has a video's keys as well ([folded]). */
@Composable
private fun ClipFileKeys(name: String, busy: Boolean, folded: Boolean, onSave: () -> Unit, onShare: () -> Unit) {
    if (busy) {
        // As wide as the keys it stands in for, so the name doesn't move while the file is fetched.
        Box(Modifier.size(if (folded) MinTouchTarget else MinTouchTarget * 2, MinTouchTarget), contentAlignment = Alignment.Center) {
            Spinner(Modifier.size(18.dp))
        }
    } else if (folded) {
        var menuOpen by remember { mutableStateOf(false) }
        DropdownMenu(expanded = menuOpen, onExpandedChange = { menuOpen = it }, above = true, items = {
            MenuAction(stringResource(Res.string.common_download), Glyphs.Download) {
                menuOpen = false
                onSave()
            }
            MenuAction(stringResource(Res.string.chat_share), Glyphs.Share2) {
                menuOpen = false
                onShare()
            }
        }) {
            IconButton(Glyphs.Ellipsis, contentDescription = stringResource(Res.string.portmedia_media_actions, name), onClick = { menuOpen = true })
        }
    } else {
        IconButton(Glyphs.Download, contentDescription = stringResource(Res.string.chat_save_named, name), onClick = onSave)
        IconButton(Glyphs.Share2, contentDescription = stringResource(Res.string.chat_share_named, name), onClick = onShare)
    }
}

/** Why a clip doesn't play, if it doesn't: there is no way to fetch it here, or the player gave up on it. */
@Composable
private fun clipTrouble(state: PlaybackState, canPlay: Boolean): String? = when {
    !canPlay -> stringResource(Res.string.moon_media_cant_play_here)
    state.phase == PlaybackPhase.Failed -> state.failure?.text() ?: stringResource(Res.string.portmedia_media_cant_play)
    else -> null
}

/** What the row says under a video's name: what it is and, once it has been started, the time and where it plays. */
@Composable
private fun videoLine(state: PlaybackState, mode: VideoMode?): String {
    val time = playTimeLabel(state.positionMs, state.durationMs)
    return when {
        state.key == null -> stringResource(Res.string.portmedia_kind_video)
        state.phase == PlaybackPhase.Loading && state.durationMs == null -> stringResource(Res.string.portmedia_media_loading)
        mode == VideoMode.Inline -> time
        else -> stringResource(if (mode == VideoMode.Full) Res.string.portmedia_media_full_screen else Res.string.portmedia_media_in_a_window) + ", " + time
    }
}

/** A clip that ended or failed starts over, so its button shows the turning arrow instead of Play. */
internal val PlaybackPhase.startsOver: Boolean get() = this == PlaybackPhase.Ended || this == PlaybackPhase.Failed

/** How far through the clip is, from 0 to 1; 0 until it says how long it is. */
internal val PlaybackState.played: Float
    get() = durationMs?.takeIf { it > 0 }?.let { (positionMs.toFloat() / it).coerceIn(0f, 1f) } ?: 0f

/**
 * A clip's play key. Only the clip the player holds has it lit, so of all that a chat shows one is; [overPicture] it is
 * white on a dark disc, to read over a bright frame as well as a dark one.
 */
@Composable
private fun PlayButton(
    media: PlayableMedia,
    state: PlaybackState,
    enabled: Boolean,
    onClick: () -> Unit,
    inlineVideo: Boolean = false,
    overPicture: Boolean = false,
) {
    val playing = state.phase == PlaybackPhase.Playing
    val loading = state.phase == PlaybackPhase.Loading
    val lit = state.key != null && state.phase != PlaybackPhase.Failed
    val tint = when {
        overPicture -> MediaStage.ink
        !enabled -> Theme[colors][textMuted]
        lit -> Theme[colors][onAccent]
        else -> Theme[colors][textColor]
    }
    val ground = when {
        overPicture -> MediaStage.scrim
        !enabled -> Theme[colors][surface2]
        lit -> Theme[colors][accent]
        else -> Theme[colors][surface3]
    }
    val icon = when {
        state.phase.startsOver -> Glyphs.RotateCcw
        overPicture -> videoPlayIcon(playing)
        playing -> Glyphs.Pause
        else -> Glyphs.Play
    }
    val description = stringResource(
        when {
            loading && inlineVideo -> Res.string.portmedia_media_loading
            playing || loading -> Res.string.portmedia_media_pause_named
            inlineVideo && state.phase == PlaybackPhase.Ended -> Res.string.portmedia_media_replay_named
            state.phase == PlaybackPhase.Failed -> Res.string.portmedia_media_retry_named
            else -> Res.string.portmedia_media_play_named
        },
        media.name,
    )
    UnstyledButton(
        onClick = onClick,
        enabled = enabled && !(inlineVideo && loading),
        modifier = (if (overPicture) Modifier.size(56.dp) else Modifier.size(48.dp).padding(PLAY_INSET)).clip(CircleShape).background(ground),
        indication = rememberHoverIndication(tint, CircleShape),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (loading) {
                Spinner(Modifier.size(18.dp).semantics { contentDescription = description }, color = tint)
            } else {
                UnstyledIcon(
                    icon, contentDescription = description,
                    tint = tint,
                    // The video's own Play glyph has wide margins inside it; the others fill their size.
                    modifier = Modifier.size(if (overPicture && !state.phase.startsOver) 32.dp else 18.dp),
                )
            }
        }
    }
}

/**
 * How far along a seek bar [width] wide a touch at [x] is, from 0 at the start edge (the right one when [rtl]) to 1. The
 * thumb keeps its radius, [inset], inside both ends, so it meets the touch instead of hanging over the line's end.
 */
internal fun seekFraction(x: Float, width: Float, inset: Float, rtl: Boolean): Float {
    val track = width - 2 * inset
    if (track <= 0f) return 0f
    val fromLeft = ((x - inset) / track).coerceIn(0f, 1f)
    return if (rtl) 1f - fromLeft else fromLeft
}

/** The line of a sound that isn't being played: there is nothing on it to move yet. */
@Composable
private fun RestingLine() {
    val track = Theme[colors][surface3]
    Canvas(Modifier.fillMaxWidth().height(SEEK_ROOM)) {
        val height = SEEK_LINE.toPx()
        drawRoundRect(track, Offset(0f, (size.height - height) / 2), Size(size.width, height), CornerRadius(height / 2))
    }
}

/**
 * How far through the clip, dragged or tapped to move; read by a screen reader as a slider. As tall as the waveform
 * that takes its place once the clip is decoded, and only a track until the clip says how long it is.
 */
@Composable
private fun SeekBar(state: PlaybackState, onSeek: (Long) -> Unit) {
    val duration = state.durationMs
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: state.played
    val track = Theme[colors][surface3]
    val fill = Theme[colors][accent]
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val seek by rememberUpdatedState(onSeek)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(SEEK_ROOM)
            .semantics {
                stateDescription = playTimeLabel(state.positionMs, duration)
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                if (duration != null) {
                    setProgress { target ->
                        seekPosition(target, duration)?.let(onSeek)
                        true
                    }
                }
            }
            .pointerInput(duration, rtl) {
                detectTapGestures { offset -> seekPosition(seekFraction(offset.x, size.width.toFloat(), SEEK_THUMB.toPx(), rtl), duration)?.let(seek) }
            }
            .pointerInput(duration, rtl) {
                fun at(x: Float) = seekFraction(x, size.width.toFloat(), SEEK_THUMB.toPx(), rtl)
                detectHorizontalDragGestures(
                    onDragStart = { dragging = at(it.x) },
                    onDragEnd = {
                        dragging?.let { seekPosition(it, duration)?.let(seek) }
                        dragging = null
                    },
                    onDragCancel = { dragging = null },
                    onHorizontalDrag = { change, _ -> dragging = at(change.position.x) },
                )
            },
    ) {
        val height = SEEK_LINE.toPx()
        val top = (size.height - height) / 2
        val round = CornerRadius(height / 2)
        drawRoundRect(track, Offset(0f, top), Size(size.width, height), round)
        if (duration == null) return@Canvas
        val inset = SEEK_THUMB.toPx()
        val reached = inset + (size.width - 2 * inset).coerceAtLeast(0f) * fraction
        val thumb = if (rtl) size.width - reached else reached
        drawRoundRect(fill, Offset(if (rtl) thumb else 0f, top), Size(reached, height), round)
        // It swells under the finger, which covers it.
        drawCircle(fill, radius = if (dragging == null) inset else inset + 2.dp.toPx(), center = Offset(thumb, size.height / 2))
    }
}

/** Steps through the speeds: a word as quiet as the keys beside it, in full ink at any speed but the usual one. */
@Composable
private fun SpeedButton(speed: Float, onClick: () -> Unit) {
    val described = stringResource(Res.string.portmedia_media_speed, speedLabel(speed))
    val ink = Theme[colors][if (speed != PLAYBACK_SPEEDS.first()) textColor else textSecondary]
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    UnstyledButton(
        onClick = onClick,
        // Wider than its height when a large font needs it, never cut.
        modifier = Modifier.height(MinTouchTarget).widthIn(min = MinTouchTarget).clip(shape),
        indication = rememberHoverIndication(ink, shape),
    ) {
        Box(
            Modifier.fillMaxHeight().widthIn(min = MinTouchTarget).padding(horizontal = 4.dp).semantics { contentDescription = described },
            contentAlignment = Alignment.Center,
        ) {
            Text(speedLabel(speed), style = Theme[typography][label].tabular(), color = ink, maxLines = 1)
        }
    }
}

/**
 * The video the player shows full screen, over whatever is open. Its state lives in the player, so a turn of the
 * phone or a fold rebuilds the screen around the same playback. Back or Exit returns to the Android row;
 * viewport tracking detaches it if offscreen. Desktop returns to its window; Close ends playback. Its name and those
 * keys lie over the top of the film, the player's own controls over its foot; while it plays they go, and a touch
 * brings them back.
 */
@Composable
internal fun VideoViewer() {
    val player = LocalChatMediaPlayer.current
    val media = player.video.collectAsStateWithLifecycle().value?.takeIf { it.mode == VideoMode.Full }?.media ?: return
    val state = player.state.collectAsStateWithLifecycle().value.of(media.key)
    KeepScreenOn(state.phase == PlaybackPhase.Playing)
    val exit = { player.showVideo(if (player.inlineVideo) VideoMode.Inline else VideoMode.Popup) }
    val chrome = remember(media.key) { ViewerChrome() }
    val exploring = rememberVideoTouchExploration()
    // A film that stands still, or a finger that reads the screen, keeps the way out in sight.
    val stays = state.phase != PlaybackPhase.Playing || exploring
    AutoHideViewerChrome(chrome, controlsHovered = false, enabled = !stays, after = VIEWER_BAR_MS)
    Dialog(onDismissRequest = exit, properties = fullScreenDialogProperties()) {
        Box(
            Modifier.fillMaxSize().background(MediaStage.backdrop).pointerInput(chrome) {
                // Seen on their way to the player, which takes every touch for its own controls.
                awaitPointerEventScope {
                    while (true) {
                        chrome.pointerDown = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                        if (chrome.pointerDown) chrome.show()
                    }
                }
            },
        ) {
            key(media.key) { VideoSurface(player, Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) }
            if (state.phase == PlaybackPhase.Failed) {
                Text(
                    state.failure?.text() ?: stringResource(Res.string.portmedia_media_video_failed),
                    style = Theme[typography][bodySmall],
                    color = MediaStage.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp).widthIn(max = 420.dp),
                )
            } else if (state.phase == PlaybackPhase.Loading && state.durationMs == null) {
                Spinner(Modifier.align(Alignment.Center).size(32.dp), color = MediaStage.ink)
            }
            ViewerControls(stays || chrome.visible, Modifier.align(Alignment.TopCenter)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .viewerShade(MediaStage.backdrop, top = true)
                        // Not the bottom inset: it would stretch the shade down over the picture.
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .onFocusChanged { chrome.toolbarFocused = it.hasFocus }.focusGroup()
                        .padding(start = if (player.inlineVideo) PageGutter else 6.dp, end = 10.dp, top = 6.dp, bottom = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!player.inlineVideo) IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_close), onClick = player::closeVideo, tint = MediaStage.ink)
                    Text(
                        media.name,
                        style = Theme[typography][section],
                        color = MediaStage.ink,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f).padding(start = if (player.inlineVideo) 0.dp else 4.dp, end = 8.dp),
                    )
                    if (player.inlineVideo) {
                        IconButton(Glyphs.Minimize2, contentDescription = stringResource(Res.string.portmedia_media_exit_full_screen), onClick = exit, tint = MediaStage.ink)
                    } else {
                        IconButton(Glyphs.PictureInPicture2, contentDescription = stringResource(Res.string.portmedia_media_play_in_window), onClick = exit, tint = MediaStage.ink)
                    }
                }
            }
        }
    }
}
