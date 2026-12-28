package dev.hermeskotlin.android

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.FontRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import dev.hermeskotlin.android.assist.PREF_WINDOW_NAME
import dev.hermeskotlin.android.widget.tonightsMoon
import dev.hermeskotlin.designsystem.R as Pictures

/*
 * Luna drawn with plain views, where Compose can't be or would be too late: an alarm over the lock screen, the countdown over
 * a camera, the cover of a mini-app, the keyboard. The same voice as the app's pages: the book serif for what is said, the
 * quiet sans for everything one operates, and one lit key. The colours are widget.xml's.
 */

// ── The ground ──────────────────────────────────────────────────────────────────────────────────────────────────────────

/** This context as it is at night: for what is black by day as well, as the voice pages are. */
internal fun Context.atNight(): Context = inLight(dark = true)

/** This context in the light Luna shows itself in, which can differ from the phone's. */
internal fun Context.inLunasLight(): Context = inLight(lunaIsDark())

private fun Context.inLight(dark: Boolean): Context =
    ContextThemeWrapper(this, if (dark) android.R.style.Theme_DeviceDefault_NoActionBar else android.R.style.Theme_DeviceDefault_Light_NoActionBar).apply {
        applyOverrideConfiguration(Configuration().apply { uiMode = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO })
    }

/** Whether Luna showed itself dark last, as LunaActivity keeps it for the first frame; the phone's own light before that. */
private fun Context.lunaIsDark(): Boolean {
    val phone = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    return getSharedPreferences(PREF_WINDOW_NAME, Context.MODE_PRIVATE).getBoolean("dark", phone)
}

/** Gives this window the ground of Luna's own theme and signs that show on it, so that no other colour flashes before its first frame. */
internal fun ComponentActivity.groundOfLuna() {
    val dark = lunaIsDark()
    window.setBackgroundDrawableResource(if (dark) R.color.window_background_dark else R.color.window_background_light)
    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
}

/** Makes this window black to its edges whatever the phone's day, with its content under the bars. */
internal fun Activity.blackToTheEdges() {
    window.setBackgroundDrawableResource(R.color.window_background_dark)
    window.toTheEdges()
}

/** Lets the content go under the system's bars, whose signs are light. */
internal fun Window.toTheEdges() {
    WindowCompat.setDecorFitsSystemWindows(this, false)
    clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
    @Suppress("DEPRECATION") // From Android 15 on the bars are clear in any case.
    statusBarColor = Color.TRANSPARENT
    @Suppress("DEPRECATION")
    navigationBarColor = Color.TRANSPARENT
    WindowCompat.getInsetsController(this, decorView).apply {
        isAppearanceLightStatusBars = false
        isAppearanceLightNavigationBars = false
    }
}

/** Keeps what is in this view clear of the system's bars and of a camera cutout, on the sides asked for, and of the [keyboard]. */
internal fun View.clearOfBars(top: Boolean = true, bottom: Boolean = true, keyboard: Boolean = false) {
    val own = intArrayOf(paddingLeft, paddingTop, paddingRight, paddingBottom)
    val kinds = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or if (keyboard) WindowInsetsCompat.Type.ime() else 0
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars = insets.getInsets(kinds)
        view.setPadding(own[0] + bars.left, own[1] + if (top) bars.top else 0, own[2] + bars.right, own[3] + if (bottom) bars.bottom else 0)
        insets
    }
}

// ── What stands on it ───────────────────────────────────────────────────────────────────────────────────────────────────

/** [words] in the book serif: what a page says. */
internal fun Context.serif(words: CharSequence, sp: Float): TextView = TextView(this).apply {
    text = words
    typeface = context.font(Pictures.font.newsreader_display)
    letterSpacing = -0.01f
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    setTextColor(ContextCompat.getColor(context, R.color.widget_text))
}

/** [words] in the quiet sans, under or beside what is said. */
internal fun Context.quiet(words: CharSequence, sp: Float = 16f): TextView = TextView(this).apply {
    text = words
    typeface = context.font(Pictures.font.hanken_regular)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    setTextColor(ContextCompat.getColor(context, R.color.widget_text_quiet))
}

/** A key with a word on it: the [lit] one, of which a page has one, or a soft one. */
internal fun Context.key(label: CharSequence, lit: Boolean, onPress: () -> Unit): Button = Button(this).apply {
    text = label
    isAllCaps = false
    typeface = context.font(Pictures.font.hanken_medium)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
    minHeight = dp(56)
    minimumHeight = dp(56)
    // No shadow of the platform's own: a key is told from the page by its light.
    stateListAnimator = null
    light(lit)
    setOnClickListener { onPress() }
}

/** Lights this key, or makes it a soft one. */
internal fun Button.light(lit: Boolean) {
    setBackgroundResource(if (lit) R.drawable.widget_key_lit else R.drawable.widget_key)
    setTextColor(ContextCompat.getColor(context, if (lit) R.color.widget_on_lit else R.color.widget_text))
}

/** Tonight's Moon as it hangs over a page: [across] dp, cut by the page's upper corner, leaning as every moon in the app does. */
internal fun Context.hungMoon(across: Int): ImageView = ImageView(this).apply {
    setImageResource(tonightsMoon())
    rotation = -24f
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    layoutParams = FrameLayout.LayoutParams(dp(across), dp(across), Gravity.TOP or Gravity.END).apply {
        topMargin = -dp(across) * 22 / 100
        marginEnd = -dp(across) * 18 / 100
    }
}

/** What comes up from the foot of a page, with the Moon's own horizon for an edge: [things] under each other, no wider than a hand on a tablet. */
internal fun Context.horizon(vararg things: View): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER_HORIZONTAL
    setBackgroundResource(R.drawable.cover_widget_horizon)
    setPadding(dp(24), dp(40), dp(24), dp(16))
    val across = if (resources.configuration.screenWidthDp > 528) dp(480) else LinearLayout.LayoutParams.MATCH_PARENT
    things.forEachIndexed { i, thing ->
        addView(thing, LinearLayout.LayoutParams(across, LinearLayout.LayoutParams.WRAP_CONTENT).apply { if (i > 0) topMargin = dp(12) })
    }
}

/** One of the app's own fonts, which its own windows can load, or the phone's sans should it not be read. */
internal fun Context.font(@FontRes id: Int): Typeface = runCatching { ResourcesCompat.getFont(this, id) }.getOrNull() ?: Typeface.SANS_SERIF

internal fun View.dp(value: Int): Int = context.dp(value)

internal fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
