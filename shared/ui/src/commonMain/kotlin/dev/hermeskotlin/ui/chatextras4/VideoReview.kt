package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.danger as dangerColor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Video
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.chat.AttachmentPicker
import dev.hermeskotlin.ui.chat.WordKey
import dev.hermeskotlin.ui.composer3.ComposerSheetError
import dev.hermeskotlin.ui.composer3.ComposerSheetForm
import dev.hermeskotlin.ui.composer3.ComposerSheetKey
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** A video just recorded, waiting for Use or Retake. */
data class VideoCapture(val frame: ImageBitmap?, val seconds: Long, val bytes: Long) {
    /** Past the gateway's upload limit ([OutgoingAttachment.MAX_BYTES]): it can't be used. */
    val tooLarge: Boolean get() = bytes > OutgoingAttachment.MAX_BYTES
}

/** The + sheet's Record video row, where the picker can record (Android). */
@Composable
fun ChatExtras4AttachVideo(picker: AttachmentPicker, pick: (() -> Unit) -> Unit) {
    if (!picker.canRecordVideo) return
    SheetAction(stringResource(Res.string.cx4_video_record), Glyphs.Video, onClick = { pick(picker::recordVideo) })
}

/** The review, on a sheet of its own. Closing it discards the video, as Discard does. */
@Composable
fun VideoReviewDialog(capture: VideoCapture?, onUse: () -> Unit, onRetake: () -> Unit, onDiscard: () -> Unit) {
    // Kept while the sheet slides away, so it doesn't empty as it goes. Until something is recorded there is no sheet.
    var shown by remember { mutableStateOf(capture) }
    if (capture != null) shown = capture
    val last = shown ?: return
    BottomSheet(visible = capture != null, onDismiss = onDiscard) { VideoReview(last, onUse, onRetake, onDiscard) }
}

/** What stands on that sheet: the video's length and size, its first frame, and Use. One too large to send offers Retake in its place. */
@Composable
internal fun ColumnScope.VideoReview(capture: VideoCapture, onUse: () -> Unit, onRetake: () -> Unit, onDiscard: () -> Unit) {
    val mb = ((capture.bytes + 99_999) / 100_000) / 10.0
    ComposerSheetForm(
        stringResource(Res.string.cx4_video_review_title),
        stringResource(Res.string.moon_composer_video_facts, formatSeconds(capture.seconds), mb.toString()),
        foot = {
            if (!capture.tooLarge) ComposerSheetKey(stringResource(Res.string.cx4_video_use), onUse)
            Box(Modifier.padding(top = if (capture.tooLarge) 0.dp else 10.dp)) {
                ComposerSheetKey(stringResource(Res.string.cx4_video_retake), onRetake, variant = if (capture.tooLarge) ButtonVariant.Primary else ButtonVariant.Secondary)
            }
            WordKey(stringResource(Res.string.cx4_video_discard), onDiscard, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), tint = Theme[colors][dangerColor])
        },
    ) { VideoReviewBody(capture) }
}

@Composable
internal fun VideoReviewBody(capture: VideoCapture) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 320.dp).clip(RoundedCornerShape(Theme[radii][radiusMedium])).background(Theme[colors][well]),
        contentAlignment = Alignment.Center,
    ) {
        if (capture.frame != null) {
            Image(capture.frame, contentDescription = stringResource(Res.string.cx4_video_frame), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
        } else {
            UnstyledIcon(Glyphs.Video.duotone(), contentDescription = null, tint = Theme[colors][textMuted], modifier = Modifier.size(34.dp))
        }
    }
    if (capture.tooLarge) {
        ComposerSheetError(stringResource(Res.string.cx4_video_too_large, (OutgoingAttachment.MAX_BYTES / 1_000_000).toString()))
    }
}

/** 75 as "1:15". */
internal fun formatSeconds(seconds: Long): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
