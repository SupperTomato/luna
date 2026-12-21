package dev.hermeskotlin.ui.chatfinish5

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MicOff
import com.composables.icons.lucide.SwitchCamera
import com.composables.icons.lucide.Video
import com.composables.icons.lucide.X
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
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
 * The screen over the camera's [preview]: Close and Flip at the top, Photo or Video, the shutter, and while recording
 * the timer and how much of the upload cap it has used; with a shot taken, the shot and Use or Retake.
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
    // A camera's picture is shown on black, as the photo viewer does, in either theme.
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val shot = state.review
        if (shot == null) {
            Box(Modifier.fillMaxSize()) { preview() }
        } else {
            shot.picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Lucide.X, stringResource(Res.string.cf5_cam_close), onClose, modifier = OverPicture, tint = Color.White)
                Spacer(Modifier.weight(1f))
                if (state.recording) LunaCamera5Pill(lunaCamera5Timer(state.recordedMs), dot = Theme[colors][danger])
                Spacer(Modifier.weight(1f))
                if (shot == null && state.canFlip && !state.recording) {
                    IconButton(Lucide.SwitchCamera, stringResource(Res.string.cf5_cam_flip), onFlip, modifier = OverPicture, enabled = !state.busy, tint = Color.White)
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            if (shot == null) {
                CaptureControls(state, onMode, onShutter)
            } else {
                ReviewControls(shot, onUse, onRetake)
            }
        }
    }
}

@Composable
private fun CaptureControls(state: LunaCamera5State, onMode: (LunaCamera5Mode) -> Unit, onShutter: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (state.mode == LunaCamera5Mode.Video) {
            val used = stringResource(
                Res.string.cf5_cam_cap,
                lunaCamera5Megabytes(state.recordedBytes),
                lunaCamera5Megabytes(OutgoingAttachment.MAX_BYTES.toLong()),
            )
            LunaCamera5Pill(used)
            if (state.noMic) LunaCamera5Pill(stringResource(Res.string.cf5_cam_no_mic), Lucide.MicOff)
        }
        val labels = mapOf(
            LunaCamera5Mode.Photo to stringResource(Res.string.cf5_cam_photo),
            LunaCamera5Mode.Video to stringResource(Res.string.cf5_cam_video),
        )
        // While a video records, the mode stays as it is: the switch goes away until it stops.
        if (!state.recording) SegmentedControl(
            options = LunaCamera5Mode.entries,
            selected = state.mode,
            onSelect = onMode,
            optionLabel = { labels.getValue(it) },
            optionIcon = { if (it == LunaCamera5Mode.Photo) Lucide.Camera else Lucide.Video },
            enabled = !state.busy,
            modifier = Modifier.widthIn(max = 280.dp),
        )
        Shutter(state, onShutter)
    }
}

/** The round shutter: white for a photo, red for a video, a square while recording. */
@Composable
private fun Shutter(state: LunaCamera5State, onClick: () -> Unit) {
    val label = stringResource(
        when {
            state.mode == LunaCamera5Mode.Photo -> Res.string.cf5_cam_take
            state.recording -> Res.string.cf5_cam_stop
            else -> Res.string.cf5_cam_record
        },
    )
    val enabled = !state.busy
    Box(
        Modifier.size(76.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val fill = when {
            state.mode == LunaCamera5Mode.Photo -> Color.White
            else -> Theme[colors][danger]
        }
        val inner = if (state.recording) Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)) else Modifier.size(60.dp).clip(CircleShape)
        Box(inner.background(if (enabled) fill else fill.copy(alpha = 0.5f)))
    }
}

@Composable
private fun ReviewControls(shot: LunaCamera5Shot, onUse: () -> Unit, onRetake: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (shot.mode == LunaCamera5Mode.Video) {
            val stats = stringResource(Res.string.cf5_cam_review_video, lunaCamera5Timer(shot.seconds * 1000), lunaCamera5Megabytes(shot.bytes))
            if (shot.withSound) LunaCamera5Pill(stats) else LunaCamera5Pill(stats + " · " + stringResource(Res.string.cf5_cam_no_sound), Lucide.MicOff)
            if (shot.tooLarge) LunaCamera5Pill(stringResource(Res.string.cf5_cam_too_large))
        }
        // Equal halves, Use on the right where the thumb is.
        Row(Modifier.widthIn(max = 340.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(stringResource(Res.string.cf5_cam_retake), onClick = onRetake, modifier = Modifier.weight(1f), variant = ButtonVariant.Secondary, size = ButtonSize.Large)
            Button(stringResource(Res.string.cf5_cam_use), onClick = onUse, modifier = Modifier.weight(1f), enabled = !shot.tooLarge, size = ButtonSize.Large)
        }
    }
}

/** A short line on a dark pill, readable over any picture. */
@Composable
private fun LunaCamera5Pill(words: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, dot: Color? = null) {
    Row(
        Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        if (icon != null) UnstyledIcon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        Text(words, style = Theme[typography][if (icon == null) bodySmall else caption], color = Color.White, textAlign = TextAlign.Center)
    }
}

/** A control over the camera's picture: a dark disc behind it, so it reads over any picture. */
private val OverPicture = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
