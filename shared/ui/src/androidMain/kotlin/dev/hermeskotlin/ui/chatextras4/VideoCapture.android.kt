package dev.hermeskotlin.ui.chatextras4

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.streamedSource
import dev.hermeskotlin.ui.chat.rememberSystemCameraCapture
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random

/**
 * The composer's Record video (chatextras4): the system camera's video capture (no CameraX), capped at the gateway's
 * upload limit, then Luna's own review with Use, Retake or Discard before anything is attached. CAMERA is asked for on
 * first use only (Luna's manifest declares it, so the system won't open the camera without it); the camera app records
 * the sound itself, so RECORD_AUDIO isn't needed here. The recording lives in the app's cache: deleted on Discard,
 * Retake or once read, and only a recording past one socket message stays until its prompt is sent.
 */
class ChatExtras4VideoCapture internal constructor(private val start: () -> Unit) {
    fun record() = start()
}

@Composable
fun rememberChatExtras4VideoCapture(
    context: Context,
    onUse: (OutgoingAttachment) -> Unit,
    onError: (String) -> Unit,
): ChatExtras4VideoCapture {
    val scope = rememberCoroutineScope()
    val use by rememberUpdatedState(onUse)
    val failed by rememberUpdatedState(onError)
    var reviewPath by rememberSaveable { mutableStateOf<String?>(null) }
    val capture = rememberSystemCameraCapture(
        context, CaptureLimited,
        denied = Res.string.cx4_video_no_permission, failure = Res.string.cf5_cam_video_failed,
        newFile = {
            val dir = File(context.cacheDir, VIDEO_DIR).apply { mkdirs() }
            // A recording left from an earlier day (a prompt never sent) goes now.
            dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > DAY_MS }?.forEach { it.delete() }
            File.createTempFile("video-", ".mp4", dir)
        },
        onError = onError,
    ) { file -> reviewPath = file.absolutePath }

    fun start() {
        if (reviewPath == null) capture()
    }

    // Rebuild the preview off the main thread; Android may have cleared the cache in the meantime.
    val review = reviewPath?.let { path ->
        produceState<VideoCapture?>(null, path) {
            val file = File(path)
            value = withContext(Dispatchers.IO) { if (file.length() > 0L) describe(file) else null }
            if (value == null) {
                failed(getString(Res.string.android_attach_read_failed))
                reviewPath = null
            }
        }.value
    }

    fun finishReview(): File? {
        val file = reviewPath?.let(::File)
        reviewPath = null
        return file
    }

    VideoReviewDialog(
        capture = review,
        onUse = {
            val file = finishReview() ?: return@VideoReviewDialog
            scope.launch {
                val read = withContext(Dispatchers.IO) { runCatching { attachment(file) } }
                read.onSuccess(use).onFailure {
                    file.delete()
                    failed(getString(Res.string.android_attach_read_failed))
                }
            }
        },
        onRetake = {
            val file = finishReview() ?: return@VideoReviewDialog
            file.delete()
            start()
        },
        onDiscard = { finishReview()?.delete() },
    )
    return remember { ChatExtras4VideoCapture(::start) }
}

/** The system's video capture, told the most it may write. */
private object CaptureLimited : ActivityResultContracts.CaptureVideo() {
    override fun createIntent(context: Context, input: Uri): Intent =
        super.createIntent(context, input).putExtra(MediaStore.EXTRA_SIZE_LIMIT, OutgoingAttachment.MAX_BYTES.toLong())
}

/** First frame, length and size of [file]. */
private fun describe(file: File): VideoCapture {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val frame = if (Build.VERSION.SDK_INT >= 27) {
            retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, FRAME_EDGE, FRAME_EDGE)
        } else retriever.getFrameAtTime(0)
        VideoCapture(frame?.asImageBitmap(), ms / 1000, file.length())
    } catch (_: Exception) {
        VideoCapture(null, 0, file.length())
    } finally {
        runCatching { retriever.release() }
    }
}

/** [file] as an attachment: read whole when it fits one socket message (then deleted), else streamed from it. */
private fun attachment(file: File): OutgoingAttachment {
    val id = "att-${Random.nextLong().toULong().toString(16)}"
    val thumbnail = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(0)?.let { frame ->
                val scale = THUMB_EDGE.toFloat() / maxOf(frame.width, frame.height).coerceAtLeast(1)
                val small = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true) else frame
                ByteArrayOutputStream().also { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
            }
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()
    val name = file.name
    if (file.length() > OutgoingAttachment.MAX_INLINE_BYTES) {
        return OutgoingAttachment(id, name, "video/mp4", ByteArray(0), thumbnail, source = streamedSource(file.length()) { file.inputStream() })
    }
    val bytes = file.readBytes()
    file.delete()
    return OutgoingAttachment(id, name, "video/mp4", bytes, thumbnail)
}

private const val VIDEO_DIR = "camera/video"
private const val DAY_MS = 24L * 60 * 60 * 1000
private const val FRAME_EDGE = 720
private const val THUMB_EDGE = 320
