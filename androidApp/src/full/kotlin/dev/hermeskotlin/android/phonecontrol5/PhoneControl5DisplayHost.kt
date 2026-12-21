package dev.hermeskotlin.android.phonecontrol5

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.annotation.RequiresApi
import dev.hermeskotlin.core.phonecontrol5.PhoneControl5Flags
import dev.hermeskotlin.core.phonecontrol5.PhoneControl5Support
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max

/**
 * The separate screen inside Luna's service in Shizuku's process (phonecontrol5): one virtual display at a time, made
 * with the shell's rights so the shell may start apps on it and send it input, drawn into an [ImageReader] whose latest
 * frame gives screenshots and the live view. Display flags from [PhoneControl5Flags] only (never secure, never
 * always-unlocked, never mirroring the user's screen); removed with its apps when the session ends or the service goes.
 * The display creation follows scrcpy's NewDisplayCapture (Genymobile/scrcpy, Apache-2.0).
 */
internal class PhoneControl5DisplayHost(private val context: Context?) {
    class Opened(val id: Int, val trusted: Boolean, val keyboardHidden: Boolean, val error: String?)

    @Volatile
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null

    // The latest frame, copied at most every [COPY_MS]; read by binder threads under [frameLock].
    private val frameLock = Any()
    private var frame: Bitmap? = null
    private var tight: ByteArray? = null
    private var pending: Image? = null
    private var scheduled = false
    private var lastCopy = 0L

    /** The display's id while it's there. */
    val id: Int? get() = display?.display?.takeIf { it.isValid }?.displayId

    @Synchronized
    fun open(width: Int, height: Int, dpi: Int): Opened {
        val support = PhoneControl5Support.of(Build.VERSION.SDK_INT) as? PhoneControl5Support.Yes
            ?: return Opened(-1, false, false, "this Android version can't run a separate screen")
        close()
        val base = context ?: return Opened(-1, false, false, "Shizuku gave Luna's service no context")
        val (w, h, d) = PhoneControl5Flags.size(width, height, dpi)
        val frames = HandlerThread("luna-pc5-frames").apply { start() }
        val looper = Handler(frames.looper)
        val images = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        images.setOnImageAvailableListener({ onImage(it) }, looper)
        thread = frames
        handler = looper
        reader = images
        val manager = runCatching { shellDisplayManager(base) }.getOrElse { e ->
            close()
            return Opened(-1, false, false, "Android's display service refused: ${e.message ?: e::class.simpleName}")
        }
        // Trusted, or not at all: only a trusted display's keyboard can be kept off the user's own screen.
        val flags = PhoneControl5Flags.of(support.sdk) and PhoneControl5Flags.NEVER.inv()
        val vd = try {
            manager.createVirtualDisplay(NAME, w, h, d, images.surface, flags)
        } catch (e: Exception) {
            close()
            return Opened(-1, false, false, "Android didn't create the separate screen: ${e.message ?: e::class.simpleName}")
        }
        if (vd == null || vd.display?.isValid != true) {
            runCatching { vd?.release() }
            close()
            return Opened(-1, false, false, "Android didn't create the separate screen")
        }
        display = vd
        val trusted = (vd.display.flags and DISPLAY_FLAG_TRUSTED) != 0
        return Opened(vd.display.displayId, trusted, trusted && hideKeyboard(vd.display.displayId), null)
    }

    @Synchronized
    fun close() {
        // Released first: DESTROY_CONTENT_ON_REMOVAL ends the apps on it, so none moves to the user's screen.
        runCatching { display?.release() }
        display = null
        runCatching { reader?.setOnImageAvailableListener(null, null) }
        runCatching { thread?.quitSafely() }
        thread = null
        handler = null
        synchronized(frameLock) {
            runCatching { pending?.close() }
            pending = null
            frame?.recycle()
            frame = null
            tight = null
        }
        runCatching { reader?.close() }
        reader = null
    }

    /** The latest frame as a JPEG at most [maxEdge] pixels on its long side; empty when there's none yet. */
    fun frameJpeg(maxEdge: Int, quality: Int): ByteArray = synchronized(frameLock) {
        val source = frame ?: return ByteArray(0)
        runCatching {
            val edge = max(source.width, source.height)
            val limit = maxEdge.coerceIn(160, 1_440)
            val scaled = if (edge > limit) {
                val f = limit.toFloat() / edge
                Bitmap.createScaledBitmap(source, (source.width * f).toInt().coerceAtLeast(1), (source.height * f).toInt().coerceAtLeast(1), true)
            } else source
            try {
                for (q in listOf(quality.coerceIn(30, 90), 50, 35).distinct()) {
                    val bytes = ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()
                    if (bytes.size <= MAX_REPLY) return@runCatching bytes
                }
                ByteArray(0)
            } finally {
                if (scaled !== source) scaled.recycle()
            }
        }.getOrDefault(ByteArray(0))
    }

    // On the frames thread: keep only the newest image, and copy it at most every COPY_MS (a static screen sends no
    // more frames, so the last one waiting is copied a moment later rather than dropped).
    private fun onImage(images: ImageReader) {
        val image = runCatching { images.acquireLatestImage() }.getOrNull() ?: return
        synchronized(frameLock) {
            runCatching { pending?.close() }
            pending = image
        }
        val wait = lastCopy + COPY_MS - SystemClock.uptimeMillis()
        if (wait <= 0) {
            copyPending()
        } else if (!scheduled) {
            scheduled = true
            handler?.postDelayed({
                scheduled = false
                copyPending()
            }, wait)
        }
    }

    private fun copyPending() {
        synchronized(frameLock) {
            val image = pending ?: return
            pending = null
            try {
                val plane = image.planes.firstOrNull() ?: return
                val width = image.width
                val height = image.height
                val rowBytes = width * 4
                if (plane.pixelStride != 4 || plane.rowStride < rowBytes) return
                val buffer = plane.buffer.apply { rewind() }
                if (buffer.remaining() < (height - 1) * plane.rowStride + rowBytes) return
                val target = frame?.takeIf { it.width == width && it.height == height && !it.isRecycled }
                    ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { frame?.recycle(); frame = it }
                if (plane.rowStride == rowBytes) {
                    target.copyPixelsFromBuffer(buffer)
                } else {
                    // Rows padded to the stride: copied row by row into a tight buffer first.
                    val bytes = tight?.takeIf { it.size == rowBytes * height } ?: ByteArray(rowBytes * height).also { tight = it }
                    for (row in 0 until height) {
                        buffer.position(row * plane.rowStride)
                        buffer.get(bytes, row * rowBytes, rowBytes)
                    }
                    target.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
                }
            } catch (_: Exception) {
                // A frame that can't be read is skipped; the next one replaces it.
            } finally {
                runCatching { image.close() }
                lastCopy = SystemClock.uptimeMillis()
            }
        }
    }

    /**
     * Keeps the separate screen's keyboard hidden (Android 12+'s display IME policy, which the shell may set): without
     * it a field the agent taps would open the keyboard on the user's own screen. `input text` types without it.
     */
    @SuppressLint("PrivateApi")
    private fun hideKeyboard(id: Int): Boolean = runCatching {
        if (Build.VERSION.SDK_INT < 31) return false
        val windows = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null) ?: return false
        windows.javaClass.getMethod("setDisplayImePolicy", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(windows, id, DISPLAY_IME_POLICY_HIDE)
        true
    }.getOrDefault(false)

    /**
     * A DisplayManager that speaks for the shell's own package: Android checks that the package naming a virtual
     * display's owner belongs to the caller, and Luna's service runs as the shell, not as Luna.
     */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun shellDisplayManager(base: Context): DisplayManager {
        val shell = object : ContextWrapper(base) {
            override fun getPackageName(): String = SHELL_PACKAGE

            override fun getOpPackageName(): String = SHELL_PACKAGE

            override fun getApplicationContext(): Context = this

            @RequiresApi(31)
            override fun getAttributionSource(): AttributionSource =
                AttributionSource.Builder(SHELL_UID).setPackageName(SHELL_PACKAGE).build()
        }
        val make = DisplayManager::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }
        return make.newInstance(shell)
    }

    private companion object {
        const val NAME = "Luna separate screen"
        const val SHELL_PACKAGE = "com.android.shell"
        const val SHELL_UID = 2000

        // Display.FLAG_TRUSTED (hidden): Android made the display trusted.
        const val DISPLAY_FLAG_TRUSTED = 1 shl 7
        const val DISPLAY_IME_POLICY_HIDE = 2
        const val COPY_MS = 100L
        const val MAX_REPLY = 512 * 1024
    }
}
