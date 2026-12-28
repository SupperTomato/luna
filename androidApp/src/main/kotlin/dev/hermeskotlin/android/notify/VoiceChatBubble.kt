package dev.hermeskotlin.android.notify

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.atNight
import dev.hermeskotlin.android.quiet
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.voice.VoiceCallNotice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The floating voice-chat bubble (Settings › Voice › Floating voice bubble): while a voice chat runs and none of
 * Luna's screens is in sight, a small pill over other apps says how the chat is going (the call notification's own
 * line: Listening…, Thinking…, the tool at work), opens it on a tap and ends it with its Stop. It can be dragged out
 * of the way. It needs "Display over other apps"; without it, there's only the notification, as before. Dark by day as
 * well, as the voice page is, with Stop as its one lit key.
 */
internal class VoiceChatBubble(
    private val context: Context,
    private val notice: StateFlow<VoiceCallNotice?>,
    private val visible: StateFlow<Boolean>,
    private val settings: SettingsStore,
    private val onOpen: () -> Unit,
    private val onStop: () -> Unit,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private var view: LinearLayout? = null
    private var label: TextView? = null
    private var job: Job? = null
    /** Where it was dragged to, kept while the chat lasts. */
    private var x = 0
    private var y = 0

    /** Follows the chat until [close]. */
    fun start() {
        job?.cancel()
        job = CoroutineScope(Dispatchers.Main.immediate).launch {
            combine(notice, visible, settings.settings) { now, inSight, prefs ->
                val wanted = prefs?.voiceChatBubble == true && !inSight && dev.hermeskotlin.ui.overlay.OverlayPermission.granted(context)
                if (wanted) now?.line.orEmpty() else null
            }.distinctUntilChanged().collect { line -> if (line == null) hide() else show(line) }
        }
    }

    fun close() {
        job?.cancel()
        job = null
        hide()
    }

    private fun show(line: String) {
        val shown = view
        if (shown != null) {
            label?.text = line
            return
        }
        val pill = build(line)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            this.x = this@VoiceChatBubble.x.takeIf { it != 0 } ?: dp(12)
            this.y = this@VoiceChatBubble.y.takeIf { it != 0 } ?: dp(160)
        }
        if (runCatching { windows.addView(pill, params) }.isFailure) return
        draggable(pill, params)
        view = pill
    }

    private fun hide() {
        view?.let { runCatching { windows.removeView(it) } }
        view = null
        label = null
    }

    private fun build(line: String): LinearLayout {
        val night = context.atNight()
        val ground = ContextCompat.getColor(night, R.color.widget_chip)
        val words = ContextCompat.getColor(night, R.color.widget_text)
        val lit = ContextCompat.getColor(night, R.color.widget_lit)
        val pill = LinearLayout(night).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, 0, 0)
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(ground)
            }
            elevation = dp(6).toFloat()
            contentDescription = context.getString(R.string.port2_vo_bubble_open)
        }
        val mic = ImageView(night).apply {
            setImageResource(R.drawable.port2_bubble_mic)
            imageTintList = ColorStateList.valueOf(words)
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
        }
        val text = night.quiet(line, sp = 14f).apply {
            setTextColor(words)
            maxLines = 1
            maxWidth = dp(180)
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(10), 0, dp(6), 0)
        }
        // The whole 48dp answers to the finger, the light is smaller.
        val stop = ImageView(night).apply {
            setImageResource(R.drawable.port2_bubble_stop)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(night, R.color.widget_on_lit))
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            background = InsetDrawable(
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(lit)
                },
                dp(7),
            )
            setPadding(dp(16), dp(16), dp(16), dp(16))
            contentDescription = context.getString(R.string.port2_vo_bubble_stop)
            setOnClickListener { onStop() }
        }
        pill.addView(mic)
        pill.addView(text)
        pill.addView(stop)
        label = text
        return pill
    }

    /** Dragged by its body; a tap that doesn't move opens the chat (the overlay plumbing the floating pet shares). */
    private fun draggable(pill: View, params: WindowManager.LayoutParams) {
        dev.hermeskotlin.ui.overlay.OverlayDrag.attach(pill, params, windows, fromRight = true, onTap = onOpen, onMoved = { nx, ny -> x = nx; y = ny })
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
}
