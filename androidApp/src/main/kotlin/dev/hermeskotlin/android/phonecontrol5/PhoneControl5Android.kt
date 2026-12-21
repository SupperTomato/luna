package dev.hermeskotlin.android.phonecontrol5

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.graphics.BitmapFactory
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import dev.hermeskotlin.android.phone.PhoneToolUploads
import dev.hermeskotlin.android.phonecontrol4.PhoneControl4Shizuku
import dev.hermeskotlin.android.phonecontrol4.PhoneControl4Ways
import dev.hermeskotlin.android.phonecontrol4.phoneControl4Upload
import dev.hermeskotlin.core.phone.PhoneToolException
import dev.hermeskotlin.core.phonecontrol4.*
import dev.hermeskotlin.core.phonecontrol5.*
import dev.hermeskotlin.core.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import org.koin.dsl.module

/**
 * The separate screen through Luna's service in Shizuku's process (the `full` build's PhoneControl4ShizukuLink has it;
 * `foss` has no Shizuku at all). Each call goes to the one display the service made; the service checks that again.
 */
interface PhoneControl5ShizukuDisplay {
    /** Makes the separate screen, [width]×[height] at [dpi] (the phone's own size). */
    suspend fun openDisplay(width: Int, height: Int, dpi: Int): PhoneControl5Opened

    /** Removes it, with its apps; never starts the service just for that. */
    suspend fun closeDisplay()

    /** The screen read of [display] (`uiautomator dump --windows`, that display's part); null when nothing is open on it. */
    suspend fun dumpDisplay(display: Int): String?

    /** The app in front on [display] (0: the user's own screen) and whether its window is secure, each null when unknown. */
    suspend fun windowOn(display: Int): Pair<String?, Boolean?>

    /** The separate screen's latest frame as a JPEG, at most [maxEdge] pixels on its long side; empty when none yet. */
    suspend fun frame(maxEdge: Int, quality: Int): ByteArray

    /** Whether the service is bound and alive now (the live view never starts it). */
    val alive: Boolean
}

internal val phoneControl5Module = module {
    single { PhoneControl5Screens(get()) }
    single<PhoneControl5Device> { AndroidPhoneControl5Device(get(), get()) }
}

/**
 * Starts the separate screen's watchers (startPhoneControl4 calls this with one line): a separate screen lives only as
 * long as its session, and turning the mode or Shizuku off ends a session that uses it.
 */
fun startPhoneControl5(app: Application, koin: Koin) {
    koin.loadModules(listOf(phoneControl5Module))
    val settings = koin.get<SettingsStore>()
    val scope = koin.get<CoroutineScope>()
    val sessions = koin.get<PhoneControl4Sessions>()
    val screens = koin.get<PhoneControl5Screens>()
    scope.launch(Dispatchers.Default) {
        sessions.active.collect { screens.sessionChanged(it) }
    }
    scope.launch(Dispatchers.Default) {
        settings.settings.filterNotNull().map { it.phoneControl4.shizuku && it.phoneControl4.separateScreen }.distinctUntilChanged().collect { on ->
            if (!on) sessions.active.value?.takeIf { it.way == ControlWay.SeparateScreen }?.let { sessions.end(ControlEnd.SwitchedOff, it.id) }
        }
    }
}

/** Whether the separate screen is the way to use now: its switch and Shizuku's are on, and this Android runs it. */
internal fun phoneControl5Wanted(own: PhoneControl4Settings): Boolean =
    own.shizuku && own.separateScreen && PhoneControl5Support.of(Build.VERSION.SDK_INT) is PhoneControl5Support.Yes

/**
 * The backend for the separate screen, or null when it isn't the way (PhoneControl4Tool.backend calls this first). While
 * the mode is on but Shizuku isn't ready it says why and never falls back to the user's own screen: they chose to keep
 * that screen to themselves.
 */
internal fun phoneControl5Backend(context: Context, own: PhoneControl4Settings, uploads: PhoneToolUploads?): ControlBackend? {
    if (!phoneControl5Wanted(own)) return null
    val koin = GlobalContext.get()
    val link = koin.get<PhoneControl4Ways>().shizuku ?: return null
    val display = link as? PhoneControl5ShizukuDisplay ?: return null
    val state = link.state()
    if (state != ShizukuState.Ready) throw PhoneToolException(phoneControl5NotReady(state))
    return SeparateScreenControl(context, link, display, koin.get(), uploads)
}

internal fun phoneControl5NotReady(state: ShizukuState): String = "The separate screen needs Shizuku, and " + when (state) {
    ShizukuState.NotInstalled -> "it isn't installed on the phone."
    ShizukuState.NotRunning -> "it isn't running: the user starts it in the Shizuku app."
    ShizukuState.TooOld -> "this Shizuku is too old: Luna needs version 11 or later."
    ShizukuState.NeedsPermission -> "Luna isn't allowed in it yet: the user allows it from Settings › Phone › Screen control."
    else -> "it isn't ready."
} + " Luna doesn't move to the user's own screen instead."

/**
 * Through Shizuku on the separate screen: the same steps as on the phone's own screen, as `input -d <display>` commands,
 * the screen read from that display's windows, screenshots from its own frames. Home, Recents and the shade aren't
 * there; open_app starts an app on it.
 */
internal class SeparateScreenControl(
    private val context: Context,
    private val link: PhoneControl4Shizuku,
    private val display: PhoneControl5ShizukuDisplay,
    private val screens: PhoneControl5Screens,
    private val uploads: PhoneToolUploads?,
) : ControlBackend {
    override val way = ControlWay.SeparateScreen

    // `input text` types at the cursor.
    override val replaces = false

    private val opener = object : PhoneControl5Opener {
        override suspend fun openDisplay(): PhoneControl5Opened {
            val (w, h, dpi) = phoneControl5PhoneSize(context)
            val opened = display.openDisplay(w, h, dpi)
            // Without its keyboard hidden, a field the agent taps there would open the keyboard on the user's screen.
            if (!opened.keyboardHidden) {
                runCatching { display.closeDisplay() }
                throw PhoneToolException("Android didn't let Luna keep the separate screen's keyboard off the user's own screen, so it closed it again.")
            }
            return opened
        }

        override suspend fun closeDisplay() = display.closeDisplay()
    }

    private suspend fun id(): Int {
        // Luna's Shizuku service gone (Shizuku restarted) took its display along: a new one is made.
        if (!display.alive) screens.forget()
        return screens.displayFor(opener).display
    }

    override suspend fun screen(): ControlScreenState {
        val id = id()
        val xml = display.dumpDisplay(id) ?: return ControlScreenState(null, emptyList(), null, false)
        val nodes = PhoneControl4UiXml.parse(xml)
        val (app, secure) = display.windowOn(id)
        val front = app ?: PhoneControl5Xml.frontApp(xml) ?: nodes.firstOrNull { it.app != null }?.app
        return ControlScreenState(front, nodes, secure, PhoneControl4UiXml.passwordFocused(xml))
    }

    private suspend fun run(argv: List<String>): Boolean {
        val error = link.exec(argv) ?: return true
        throw PhoneToolException("Shizuku couldn't do it on the separate screen: ${error.take(200)}")
    }

    override suspend fun tap(x: Float, y: Float, long: Boolean) =
        run(PhoneControl5Shell.onDisplay(id(), if (long) PhoneControl4Shell.longPress(x, y) else PhoneControl4Shell.tap(x, y)))

    override suspend fun swipe(x: Float, y: Float, x2: Float, y2: Float, ms: Int) = run(PhoneControl5Shell.onDisplay(id(), PhoneControl4Shell.swipe(x, y, x2, y2, ms)))

    override suspend fun scroll(direction: ControlDirection, x: Float?, y: Float?, screen: ControlScreenState): Boolean {
        val lists = screen.nodes.filter { it.scrollable && !it.bounds.empty }
        val list = if (x != null && y != null) lists.filter { it.bounds.contains(x, y) }.minByOrNull { it.bounds.area } else lists.maxByOrNull { it.bounds.area }
        val (w, h, _) = phoneControl5PhoneSize(context)
        return run(PhoneControl5Shell.onDisplay(id(), PhoneControl4Shell.scroll(direction, list?.bounds, w, h)))
    }

    override suspend fun type(text: String) = run(PhoneControl5Shell.onDisplay(id(), PhoneControl4Shell.text(text)))

    override suspend fun key(key: ControlKey) = run(PhoneControl5Shell.key(id(), key))

    // The phone's own screen, so the user sees the session's notification; never past the lock screen.
    override suspend fun wake() {
        run(PhoneControl4Shell.wake())
    }

    override suspend fun screenshot(): Pair<String, Float> {
        id()
        val jpeg = display.frame(MAX_SHOT, 70)
        if (jpeg.isEmpty()) throw PhoneToolException("The separate screen hasn't drawn anything yet; open an app there first, or try again in a moment.")
        val bitmap = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) }
            ?: throw PhoneToolException("The separate screen's picture couldn't be read.")
        return phoneControl4Upload(context, uploads, bitmap)
    }

    override suspend fun openApp(app: String): Boolean {
        val id = id()
        val component = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getLaunchIntentForPackage(app)?.component?.flattenToString() }.getOrNull()
        } ?: throw PhoneToolException("$app isn't installed, or has nothing to open.")
        // Never the app in front of the user: starting it here could pull it off their own screen.
        if (display.windowOn(0).first == app) {
            throw PhoneToolException("$app is open on the user's own screen right now; Luna leaves it there. Ask them to switch away from it first.")
        }
        run(PhoneControl5Shell.launch(id, component))
        repeat(PLACEMENT_TRIES) {
            delay(PLACEMENT_MS)
            if (display.windowOn(id).first == app) return true
        }
        if (display.windowOn(0).first == app) {
            throw PhoneToolException("$app opened on the user's own screen instead (it already ran there). Stop and tell the user.")
        }
        throw PhoneToolException("$app didn't show on the separate screen yet. Read the screen to see what's there.")
    }

    private companion object {
        const val MAX_SHOT = 1080
        const val PLACEMENT_TRIES = 5
        const val PLACEMENT_MS = 400L
    }
}

/** The phone's own screen size and density, portrait, which the separate screen copies so apps lay out the same. */
internal fun phoneControl5PhoneSize(context: Context): Triple<Int, Int, Int> {
    val metrics = DisplayMetrics()
    val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    if (display != null) {
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
    } else {
        metrics.setTo(context.resources.displayMetrics)
    }
    val w = minOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(320)
    val h = maxOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(480)
    return Triple(w, h, metrics.densityDpi.coerceAtLeast(120))
}

/** The settings page's view of the separate screen. */
internal class AndroidPhoneControl5Device(private val context: Context, override val screens: PhoneControl5Screens) : PhoneControl5Device {
    override fun support(): PhoneControl5Support = PhoneControl5Support.of(Build.VERSION.SDK_INT)

    override fun watch() {
        val intent = phoneControl5WatchIntent(context) ?: return
        runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** The live view's PendingIntent for a session on the separate screen (its notification's Watch); null otherwise. */
internal fun phoneControl5WatchPending(context: Context, session: ControlSession): PendingIntent? {
    if (session.way != ControlWay.SeparateScreen) return null
    val intent = phoneControl5WatchIntent(context) ?: return null
    return PendingIntent.getActivity(context, WATCH_REQUEST, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

private const val WATCH_REQUEST = 4_205
