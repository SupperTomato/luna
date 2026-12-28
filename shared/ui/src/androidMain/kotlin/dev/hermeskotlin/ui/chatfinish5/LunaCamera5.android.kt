package dev.hermeskotlin.ui.chatfinish5

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.video.AudioConfig
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.streamedSource
import dev.hermeskotlin.ui.chat.decodeImageBitmap
import dev.hermeskotlin.ui.chat.readAttachments
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.launchPicker
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random

/**
 * Opens Luna's camera ([LunaCamera5View] over CameraX) for a photo or a video; what's used goes to the composer as
 * the phone's camera app's would. CAMERA is asked for when the screen first opens, RECORD_AUDIO only before the
 * first video (refused, videos record without sound, and the screen says so). A phone without a camera, or a camera
 * CameraX can't start, falls back to the phone's camera app ([onFallback]).
 */
class LunaCamera5Launcher internal constructor(private val start: (LunaCamera5Mode) -> Unit) {
    fun open(mode: LunaCamera5Mode) = start(mode)
}

@Composable
fun rememberLunaCamera5(
    context: Context,
    onUse: (OutgoingAttachment) -> Unit,
    onError: (String) -> Unit,
    onFallback: (LunaCamera5Mode) -> Unit,
): LunaCamera5Launcher {
    val scope = rememberCoroutineScope()
    val use by rememberUpdatedState(onUse)
    val failed by rememberUpdatedState(onError)
    val fallback by rememberUpdatedState(onFallback)
    var open by rememberSaveable { mutableStateOf<LunaCamera5Mode?>(null) }
    var asking by rememberSaveable { mutableStateOf<LunaCamera5Mode?>(null) }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val mode = asking ?: return@rememberLauncherForActivityResult
        asking = null
        if (granted) open = mode else scope.launch { failed(getString(Res.string.cf5_cam_no_permission)) }
    }

    fun start(mode: LunaCamera5Mode) {
        if (asking != null || open != null) return
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            fallback(mode)
            return
        }
        if (granted(context, Manifest.permission.CAMERA)) {
            open = mode
        } else {
            asking = mode
            cameraPermission.launchPicker(Manifest.permission.CAMERA) {
                asking = null
                scope.launch { failed(getString(Res.string.cf5_cam_no_permission)) }
            }
        }
    }

    open?.let { mode ->
        Dialog(onDismissRequest = { open = null }, properties = fullScreenDialogProperties()) {
            LunaCamera5Capture(
                context, mode, scope,
                onUse = { attachment ->
                    open = null
                    use(attachment)
                },
                onError = { failed(it) },
                onClose = { open = null },
                onCameraFailed = {
                    open = null
                    scope.launch { failed(getString(Res.string.cf5_cam_failed)) }
                    fallback(mode)
                },
            )
        }
    }
    return remember { LunaCamera5Launcher(::start) }
}

private fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** The capture screen itself: CameraX's preview under [LunaCamera5View], photos and videos into the app's cache. */
@SuppressLint("MissingPermission") // RECORD_AUDIO is checked before sound is asked for.
@Composable
private fun LunaCamera5Capture(
    context: Context,
    firstMode: LunaCamera5Mode,
    scope: CoroutineScope,
    onUse: (OutgoingAttachment) -> Unit,
    onError: (String) -> Unit,
    onClose: () -> Unit,
    onCameraFailed: () -> Unit,
) {
    val owner = LocalLifecycleOwner.current
    val main = remember { ContextCompat.getMainExecutor(context) }
    var state by remember { mutableStateOf(LunaCamera5State(mode = firstMode)) }
    var shotFile by remember { mutableStateOf<File?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    // Asked once per screen: a second video after a refusal records without sound and doesn't ask again.
    var micAsked by remember { mutableStateOf(false) }
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.VIDEO_CAPTURE)
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        }
    }
    val cameraFailed by rememberUpdatedState(onCameraFailed)

    DisposableEffect(owner, controller) {
        val bound = runCatching { controller.bindToLifecycle(owner) }
        if (bound.isFailure) cameraFailed()
        controller.initializationFuture.addListener({
            runCatching { controller.initializationFuture.get() }
                .onSuccess {
                    val both = runCatching {
                        controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) && controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    }.getOrDefault(false)
                    state = state.copy(canFlip = both)
                    if (!both && runCatching { !controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)) {
                        // Only a front camera (some tablets): use it.
                        controller.cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
                        state = state.copy(front = true)
                    }
                }
                .onFailure { cameraFailed() }
        }, main)
        onDispose {
            recording?.stop()
            recording = null
            runCatching { controller.unbind() }
        }
    }
    // Whatever wasn't used goes when the screen does.
    DisposableEffect(Unit) { onDispose { shotFile?.delete() } }

    fun newFile(ext: String): File {
        val dir = File(context.cacheDir, CAPTURE_DIR).apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > DAY_MS }?.forEach { it.delete() }
        return File(dir, "luna-${System.currentTimeMillis()}.$ext")
    }

    fun takePhoto() {
        val file = newFile("jpg")
        state = state.copy(busy = true)
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        runCatching {
            controller.takePicture(options, main, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    scope.launch {
                        val picture = withContext(Dispatchers.IO) { runCatching { decodeImageBitmap(file.readBytes(), REVIEW_EDGE) }.getOrNull() }
                        shotFile = file
                        state = state.copy(busy = false, review = LunaCamera5Shot(LunaCamera5Mode.Photo, picture))
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    file.delete()
                    state = state.copy(busy = false)
                    scope.launch { onError(getString(Res.string.cf5_cam_photo_failed)) }
                }
            })
        }.onFailure {
            file.delete()
            state = state.copy(busy = false)
            scope.launch { onError(getString(Res.string.cf5_cam_photo_failed)) }
        }
    }

    fun startVideo(withSound: Boolean) {
        val file = newFile("mp4")
        val output = FileOutputOptions.Builder(file).setFileSizeLimit(OutgoingAttachment.MAX_BYTES.toLong()).build()
        state = state.copy(noMic = !withSound, recordedMs = 0, recordedBytes = 0)
        recording = runCatching {
            controller.startRecording(output, AudioConfig.create(withSound), main) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> state = state.copy(recording = true)
                    is VideoRecordEvent.Status -> state = state.copy(
                        recordedMs = event.recordingStats.recordedDurationNanos / 1_000_000,
                        recordedBytes = event.recordingStats.numBytesRecorded,
                    )
                    is VideoRecordEvent.Finalize -> {
                        recording = null
                        // The size cap ends a recording too, and keeps what was recorded.
                        val kept = !event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED
                        if (!kept || !file.exists() || file.length() == 0L) {
                            file.delete()
                            state = state.copy(recording = false, busy = false)
                            scope.launch { onError(getString(Res.string.cf5_cam_video_failed)) }
                        } else {
                            state = state.copy(recording = false, busy = true)
                            scope.launch {
                                val shot = withContext(Dispatchers.IO) { describeVideo(file, withSound) }
                                shotFile = file
                                state = state.copy(busy = false, review = shot)
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }.onFailure {
            file.delete()
            scope.launch { onError(getString(Res.string.cf5_cam_video_failed)) }
        }.getOrNull()
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> startVideo(withSound = ok) }

    fun shutter() {
        when {
            state.busy -> Unit
            state.mode == LunaCamera5Mode.Photo -> takePhoto()
            recording != null -> {
                state = state.copy(busy = true)
                recording?.stop()
            }
            granted(context, Manifest.permission.RECORD_AUDIO) -> startVideo(withSound = true)
            !micAsked -> {
                micAsked = true
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
            else -> startVideo(withSound = false)
        }
    }

    LunaCamera5View(
        state = state,
        preview = {
            AndroidView(factory = { viewContext ->
                PreviewView(viewContext).apply {
                    scaleType = PreviewView.ScaleType.FIT_CENTER
                    this.controller = controller
                }
            })
        },
        onClose = onClose,
        onMode = { state = state.copy(mode = it) },
        onFlip = {
            val front = !state.front
            controller.cameraSelector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            state = state.copy(front = front)
        },
        onShutter = { shutter() },
        onUse = {
            val file = shotFile ?: return@LunaCamera5View
            val shot = state.review ?: return@LunaCamera5View
            shotFile = null
            state = state.copy(busy = true)
            scope.launch {
                val read = if (shot.mode == LunaCamera5Mode.Photo) {
                    // The composer's own reading: upright, scaled down, within the limits.
                    val (files, error) = readAttachments(context, listOf(Uri.fromFile(file)))
                    file.delete()
                    error?.let(onError)
                    files.firstOrNull()
                } else {
                    withContext(Dispatchers.IO) { runCatching { videoAttachment(file) }.getOrNull() }
                        ?: null.also {
                            file.delete()
                            onError(getString(Res.string.android_attach_read_failed))
                        }
                }
                if (read != null) onUse(read) else state = state.copy(busy = false, review = null)
            }
        },
        onRetake = {
            shotFile?.delete()
            shotFile = null
            state = state.copy(review = null, recordedMs = 0, recordedBytes = 0)
        },
    )
}

/** A recorded video's first frame, length and size, for its review. */
private fun describeVideo(file: File, withSound: Boolean): LunaCamera5Shot {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val frame = if (Build.VERSION.SDK_INT >= 27) {
            retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, REVIEW_EDGE, REVIEW_EDGE)
        } else retriever.getFrameAtTime(0)
        LunaCamera5Shot(LunaCamera5Mode.Video, frame?.asImageBitmap(), ms / 1000, file.length(), withSound)
    } catch (_: Exception) {
        LunaCamera5Shot(LunaCamera5Mode.Video, null, 0, file.length(), withSound)
    } finally {
        runCatching { retriever.release() }
    }
}

/** [file] as a video attachment: read whole when it fits one socket message (then deleted), else streamed from it. */
private fun videoAttachment(file: File): OutgoingAttachment {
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
    if (file.length() > OutgoingAttachment.MAX_INLINE_BYTES) {
        return OutgoingAttachment(id, file.name, "video/mp4", ByteArray(0), thumbnail, source = streamedSource(file.length()) { file.inputStream() })
    }
    val bytes = file.readBytes()
    file.delete()
    return OutgoingAttachment(id, file.name, "video/mp4", bytes, thumbnail)
}

private const val CAPTURE_DIR = "camera/luna"
private const val DAY_MS = 24L * 60 * 60 * 1000
private const val REVIEW_EDGE = 1600
private const val THUMB_EDGE = 320
