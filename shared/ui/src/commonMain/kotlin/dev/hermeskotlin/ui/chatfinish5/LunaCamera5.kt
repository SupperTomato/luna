package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SwitchCamera
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.MediaStage
import dev.hermeskotlin.ui.chat.tabular
import dev.hermeskotlin.ui.chat.viewerShade
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

/**
 * Luna's own camera for the composer (chatfinish5): photo and video in one screen, the front or back camera, a
 * record timer with the upload cap, and each shot shown for Use or Retake before it's attached. After Talaria's
 * capture dialog (0t2/hermes-talaria-android ui/transcript/CaptureDialog.kt; MIT). The camera itself is Android's
 * (CameraX, LunaCamera5.android.kt); what's drawn over it lives here, to be tested and drawn anywhere.
 */
enum class LunaCamera5Mode { Photo, Video }

/** A shot waiting for Use or Retake: its picture (a video's first frame) and, for a video, length, size and sound. */
data class LunaCamera5Shot(
    val mode: LunaCamera5Mode,
    val picture: ImageBitmap?,
    val seconds: Long = 0,
    val bytes: Long = 0,
    val withSound: Boolean = true,
) {
    /** Past the gateway's upload limit: Use is off. */
    val tooLarge: Boolean get() = bytes > OutgoingAttachment.MAX_BYTES
}

/** What the screen shows over the camera's picture. */
data class LunaCamera5State(
    val mode: LunaCamera5Mode = LunaCamera5Mode.Photo,
    val front: Boolean = false,
    /** Both cameras are there: Flip shows. */
    val canFlip: Boolean = true,
    val recording: Boolean = false,
    val recordedMs: Long = 0,
    val recordedBytes: Long = 0,
    /** Taking a photo or finishing a video: the shutter waits. */
    val busy: Boolean = false,
    /** The microphone was refused: videos record without sound, and the screen says so. */
    val noMic: Boolean = false,
    val review: LunaCamera5Shot? = null,
)

/** "m:ss" for a recording [ms] long. */
fun lunaCamera5Timer(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val seconds = total % 60
    return "${total / 60}:${if (seconds < 10) "0" else ""}$seconds"
}

/** [bytes] in megabytes with one decimal ("12.3"). */
fun lunaCamera5Megabytes(bytes: Long): String {
    val tenths = (bytes.coerceAtLeast(0) + 50_000) / 100_000
    return "${tenths / 10}.${tenths % 10}"
}

/** Luna's camera is used in place of the phone's camera app: its switch is on, on a phone. */
fun lunaCamera5Wanted(settings: AppSettings?): Boolean = !isDesktop && settings?.lunaCamera5 == true

/**
 * The camera's [preview] from edge to edge and little over it: at the top Close and Flip and, while a video records, how
 * long it is; at the foot Photo or Video as words over the shutter, and how much of the upload cap a video has used. With
 * a shot taken, the shot and Use or Retake. In both themes it is drawn in white on black, as film is ([MediaStage]).
 */
@Composable
fun LunaCamera5View(
    state: LunaCamera5State,
    preview: @Composable () -> Unit,
    onClose: () -> Unit,
    onMode: (LunaCamera5Mode) -> Unit,
    onFlip: () -> Unit,
    onShutter: () -> Unit,
    onUse: () -> Unit,
    onRetake: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(MediaStage.backdrop)) {
        val shot = state.review
        if (shot == null) {
            Box(Modifier.fillMaxSize()) { preview() }
        } else {
            shot.picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
        }
        Box(
            Modifier.fillMaxWidth().viewerShade(MediaStage.backdrop, top = true)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 32.dp),
        ) {
            IconButton(Glyphs.X, stringResource(Res.string.cf5_cam_close), onClose, modifier = Modifier.align(Alignment.CenterStart), tint = MediaStage.ink)
            if (state.recording) {
                Text(
                    lunaCamera5Timer(state.recordedMs),
                    style = Theme[typography][heading].copy(fontFeatureSettings = "tnum, lnum"),
                    color = MediaStage.ink,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (shot == null && state.canFlip && !state.recording) {
                IconButton(
                    Glyphs.SwitchCamera, stringResource(Res.string.cf5_cam_flip), onFlip,
                    modifier = Modifier.align(Alignment.CenterEnd), enabled = !state.busy, tint = MediaStage.ink,
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().viewerShade(MediaStage.backdrop)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(start = PageGutter, end = PageGutter, top = 40.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (shot == null) CaptureControls(state, onMode, onShutter) else ReviewControls(shot, onUse, onRetake)
        }
    }
}

@Composable
private fun CaptureControls(state: LunaCamera5State, onMode: (LunaCamera5Mode) -> Unit, onShutter: () -> Unit) {
    if (state.mode == LunaCamera5Mode.Video) {
        CameraWords(
            stringResource(
                Res.string.cf5_cam_cap,
                lunaCamera5Megabytes(state.recordedBytes),
                lunaCamera5Megabytes(OutgoingAttachment.MAX_BYTES.toLong()),
            ),
        )
        if (state.noMic) CameraWords(stringResource(Res.string.cf5_cam_no_mic))
    }
    // While a video records, the mode stays as it is: the words go until it stops, and leave their place to it.
    if (state.recording) Spacer(Modifier.height(ModeHeight)) else Row(Modifier.selectableGroup()) {
        CameraMode(stringResource(Res.string.cf5_cam_photo), LunaCamera5Mode.Photo, state, onMode)
        CameraMode(stringResource(Res.string.cf5_cam_video), LunaCamera5Mode.Video, state, onMode)
    }
    Shutter(state, onShutter)
}

/** A line about the video, readable over any picture. */
@Composable
private fun CameraWords(words: String, color: Color = MediaStage.inkQuiet) =
    Text(words, style = Theme[typography][bodySmall].tabular(), color = color, textAlign = TextAlign.Center)

/** One of the camera's modes, a word over the shutter; under the picked one stands a small light. */
@Composable
private fun CameraMode(name: String, mode: LunaCamera5Mode, state: LunaCamera5State, onMode: (LunaCamera5Mode) -> Unit) {
    val picked = state.mode == mode
    Box(
        Modifier.heightIn(min = ModeHeight).clip(CircleShape)
            .selectable(picked, enabled = !state.busy, role = Role.Tab, onClick = { onMode(mode) })
            .drawBehind { if (picked) drawCircle(MediaStage.ink, 2.dp.toPx(), Offset(size.width / 2, size.height - 8.dp.toPx())) }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(name, style = lunaRowWords, color = if (picked) MediaStage.ink else MediaStage.inkQuiet, maxLines = 1)
    }
}

private val ModeHeight = 48.dp

/**
 * The shutter, a full moon: white for a photo, with a red dot in it for a video, which is a square while it records. The
 * line round it then fills as the video nears the upload cap.
 */
@Composable
private fun Shutter(state: LunaCamera5State, onClick: () -> Unit) {
    val label = stringResource(
        when {
            state.mode == LunaCamera5Mode.Photo -> Res.string.cf5_cam_take
            state.recording -> Res.string.cf5_cam_stop
            else -> Res.string.cf5_cam_record
        },
    )
    val press = remember { MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    val red = Theme[colors][danger]
    val used = (state.recordedBytes.toFloat() / OutgoingAttachment.MAX_BYTES).coerceIn(0f, 1f)
    Box(
        Modifier.size(80.dp).clip(CircleShape)
            .clickable(press, rememberHoverIndication(MediaStage.ink, CircleShape), enabled = !state.busy, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
            .drawBehind {
                if (state.recording) {
                    val line = 3.dp.toPx()
                    val corner = Offset(line / 2, line / 2)
                    val round = Size(size.width - line, size.height - line)
                    drawArc(MediaStage.rim, 0f, 360f, useCenter = false, topLeft = corner, size = round, style = Stroke(line))
                    drawArc(MediaStage.ink, -90f, 360f * used, useCenter = false, topLeft = corner, size = round, style = Stroke(line, cap = StrokeCap.Round))
                }
                val strength = if (state.busy) 0.5f else 1f
                drawCircle(MediaStage.ink.fade(strength), radius = (if (held) 31.dp else 34.dp).toPx())
                if (state.mode == LunaCamera5Mode.Video) {
                    val half = 12.dp.toPx()
                    drawRoundRect(
                        red.fade(strength),
                        topLeft = Offset(center.x - half, center.y - half),
                        size = Size(half * 2, half * 2),
                        cornerRadius = CornerRadius(if (state.recording) 5.dp.toPx() else half),
                    )
                }
            },
    )
}

@Composable
private fun ReviewControls(shot: LunaCamera5Shot, onUse: () -> Unit, onRetake: () -> Unit) {
    if (shot.mode == LunaCamera5Mode.Video) {
        CameraWords(stringResource(Res.string.moon_media_camera_shot, lunaCamera5Timer(shot.seconds * 1000), lunaCamera5Megabytes(shot.bytes)))
        if (!shot.withSound) CameraWords(stringResource(Res.string.cf5_cam_no_sound))
        if (shot.tooLarge) CameraWords(stringResource(Res.string.cf5_cam_too_large), MediaStage.ink)
    }
    // Equal halves, Use at the end where the thumb is.
    Row(Modifier.padding(top = 12.dp).widthIn(max = 380.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CameraKey(stringResource(Res.string.cf5_cam_retake), lit = false, onRetake, Modifier.weight(1f))
        CameraKey(stringResource(Res.string.cf5_cam_use), lit = true, onUse, Modifier.weight(1f), enabled = !shot.tooLarge)
    }
}

/** A key over the shot, the one to press in white. The app's own keys follow the theme and are dark by day, on black here. */
@Composable
private fun CameraKey(words: String, lit: Boolean, onClick: () -> Unit, modifier: Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    val ground = when {
        lit && enabled -> if (held) MediaStage.inkQuiet else MediaStage.ink
        lit || held -> MediaStage.rim
        else -> Color.Transparent
    }
    Box(
        modifier.heightIn(min = 54.dp).clip(shape).background(ground)
            .clickable(press, rememberHoverIndication(MediaStage.ink, shape), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            words,
            style = lunaRowWords,
            color = when {
                !enabled -> MediaStage.inkQuiet
                lit -> MediaStage.backdrop
                else -> MediaStage.ink
            },
            textAlign = TextAlign.Center,
        )
    }
}
