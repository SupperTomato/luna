package dev.hermeskotlin.android.appearance3

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.atNight
import dev.hermeskotlin.android.widget.tonightsMoon
import dev.hermeskotlin.core.appearance3.Appearance3AgentPulse
import dev.hermeskotlin.core.appearance3.Appearance3Pulse
import dev.hermeskotlin.core.appearance3.Appearance3PulseKind
import dev.hermeskotlin.core.appearance3.Appearance3Ripples
import dev.hermeskotlin.core.appearance3.appearance3Stars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import dev.hermeskotlin.designsystem.R as Pictures

/**
 * The live wallpaper (A-C-I-SOFTWARE-AND-DEVELOPMENT/M.U.S.E's ObservatoryWallpaperService, MIT, reimplemented over our
 * own events): a black sky with still stars and tonight's Moon, cut by the screen's side; a ripple for every action the
 * agent takes, a small satellite round the Moon while a turn runs, and the Moon in eclipse while the agent waits for an
 * answer. All read from the app's open connection ([Appearance3AgentPulse]) — it asks the gateway nothing and polls
 * nothing. With no connection it is a dim, still sky. It draws only while visible: hidden, it stops listening and drawing;
 * idle, it draws one frame and sleeps; it animates at most [FRAME_MS] apart while a ripple spreads or a turn runs, and not
 * at all with the phone's animations off.
 */
class Appearance3WallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = PulseEngine()

    private inner class PulseEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var listening: Job? = null
        private var animating: Job? = null
        private var pulse = Appearance3Pulse()
        private var lastCount = -1L
        private val ripples = Appearance3Ripples()
        private val stars = appearance3Stars(STARS)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val night = atNight()
        private val light = ContextCompat.getColor(night, R.color.widget_lit)
        private var width = 0
        private var height = 0

        /** The Moon as it hangs in this sky, and which of its pictures that is. */
        private var moon: Bitmap? = null
        private var moonOf = 0

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            this.width = width
            this.height = height
            moonOf = 0
            if (isVisible) draw()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            if (visible) listen() else rest()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            rest()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            scope.cancel()
            super.onDestroy()
        }

        private fun listen() {
            draw()
            if (listening != null) return
            val source = GlobalContext.getOrNull()?.getOrNull<Appearance3AgentPulse>() ?: return
            listening = scope.launch {
                source.pulse.collect { next ->
                    val now = System.currentTimeMillis()
                    // A count we've seen before is the same pulse coming back after the wallpaper was hidden.
                    if (lastCount >= 0 && next.count > lastCount && next.last != null && ValueAnimator.areAnimatorsEnabled()) ripples.add(next.last!!, now)
                    lastCount = next.count
                    pulse = next
                    wake()
                }
            }
        }

        private fun rest() {
            listening?.cancel()
            listening = null
            animating?.cancel()
            animating = null
        }

        /** Animates while there's something moving, then draws the still frame and stops. */
        private fun wake() {
            if (animating?.isActive == true) return
            animating = scope.launch {
                while (isActive && isVisible) {
                    val moving = ripples.prune(System.currentTimeMillis()) || (pulse.connected && pulse.busy)
                    draw()
                    if (!moving || !ValueAnimator.areAnimatorsEnabled()) break
                    delay(FRAME_MS)
                }
            }
        }

        private fun draw() {
            if (width == 0 || height == 0) return
            val holder = surfaceHolder
            val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try {
                paint(canvas, System.currentTimeMillis())
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        private fun paint(canvas: Canvas, now: Long) {
            val w = width.toFloat()
            val h = height.toFloat()
            val density = resources.displayMetrics.density
            val dim = if (pulse.connected) 1f else 0.45f
            canvas.drawColor(Color.BLACK)
            paint.style = Paint.Style.FILL
            paint.color = light
            for (s in stars) {
                paint.alpha = (255 * s[3] * dim).toInt()
                canvas.drawCircle(s[0] * w, s[1] * h, s[2] * density, paint)
            }

            // Two thirds of the Moon are in sight, over the lower half, where the phone has its apps.
            val across = (minOf(w, h) * 0.86f).toInt()
            val r = across / 2f
            val x = w - r * 0.36f
            val y = h * 0.25f
            val hung = hungMoon(across)
            // Its dark side hides the stars behind it.
            paint.color = Color.BLACK
            canvas.drawCircle(x, y, r, paint)
            paint.alpha = (255 * dim).toInt()
            if (hung != null) canvas.drawBitmap(hung, x - r, y - r, paint)
            if (pulse.connected && pulse.busy) satellite(canvas, x, y, r, now, density)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f * density
            for (ripple in ripples.ripples) {
                val p = ripples.progress(ripple, now)
                paint.color = ContextCompat.getColor(night, colorOf(ripple.kind))
                paint.alpha = (170 * (1f - p)).toInt()
                canvas.drawCircle(ripple.x * w, ripple.y * h, w * (0.04f + 0.36f * p), paint)
            }
        }

        /** The Moon this sky has now, [across] pixels wide: tonight's, or in eclipse while the agent waits for an answer. */
        private fun hungMoon(across: Int): Bitmap? {
            val waits = pulse.connected && pulse.busy && pulse.last == Appearance3PulseKind.Asking
            val picture = if (waits) Pictures.drawable.moon_eclipse else tonightsMoon()
            if (picture == moonOf) return moon
            moonOf = picture
            // Leaning as every moon in the app does, and made this size once: it is drawn again with every frame.
            moon = BitmapFactory.decodeResource(night.resources, picture)?.let { read ->
                val middle = across / 2f
                createBitmap(across, across).also {
                    Canvas(it).apply {
                        rotate(-24f, middle, middle)
                        drawBitmap(read, null, RectF(0f, 0f, across.toFloat(), across.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    }
                }
            }
            return moon
        }

        /** What shows that a turn runs, as at the Moon in the app: a small light going round it, behind it for half the way. */
        private fun satellite(canvas: Canvas, x: Float, y: Float, r: Float, now: Long, density: Float) {
            val turn = if (ValueAnimator.areAnimatorsEnabled()) 2 * PI * (now % ORBIT_MS) / ORBIT_MS else PI * 3 / 4
            val along = 1.24 * r * cos(turn)
            val over = 0.3 * r * sin(turn)
            if (sin(turn) < 0 && hypot(along, over) < r) return
            val lean = -24 * PI / 180
            paint.color = light
            canvas.drawCircle(
                x + (along * cos(lean) - over * sin(lean)).toFloat(),
                y + (along * sin(lean) + over * cos(lean)).toFloat(),
                3f * density,
                paint,
            )
        }

        private fun colorOf(kind: Appearance3PulseKind): Int = when (kind) {
            Appearance3PulseKind.Started, Appearance3PulseKind.Finished -> R.color.widget_lit
            Appearance3PulseKind.Tool -> R.color.widget_working
            Appearance3PulseKind.Asking -> R.color.proactive_widget_warning
            Appearance3PulseKind.Failed -> R.color.widget_danger
        }
    }

    private companion object {
        const val STARS = 140

        /** About 10 frames a second while something moves; none while still. */
        const val FRAME_MS = 100L

        /** Once round the Moon. */
        const val ORBIT_MS = 14_000L
    }
}
