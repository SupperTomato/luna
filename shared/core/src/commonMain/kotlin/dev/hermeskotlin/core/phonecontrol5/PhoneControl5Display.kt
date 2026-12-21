package dev.hermeskotlin.core.phonecontrol5

import dev.hermeskotlin.core.phone.PhoneToolException
import dev.hermeskotlin.core.phonecontrol4.*

/**
 * Screen control on a separate screen (round 5, phonecontrol5): the agent's app runs on a virtual display that Luna's
 * service in Shizuku's process creates with the shell's rights, so the agent works without taking over the user's own
 * screen. This file holds what that service may run there and what each Android version allows; the service checks
 * every command with [PhoneControl5Shell.allowed] again, against the one display it created itself.
 */
object PhoneControl5Shell {
    /** The keys the agent may press on the separate screen: Back and Enter. Home, Recents and the shade act on the user's own screen. */
    private val DISPLAY_KEY_CODES = setOf(4, 66)

    /** [argv], one of [PhoneControl4Shell]'s `input` forms, sent to display [display] (`input -d <id> …`). */
    fun onDisplay(display: Int, argv: List<String>): List<String> {
        require(argv.firstOrNull() == "input") { "only input goes to a display" }
        return listOf("input", "-d", display.toString()) + argv.drop(1)
    }

    /** A key on the separate screen; Home, Recents and the shade aren't there, and the agent is told what to do instead. */
    fun key(display: Int, key: ControlKey): List<String> = when (key) {
        ControlKey.Back, ControlKey.Enter -> onDisplay(display, PhoneControl4Shell.key(key))
        else -> throw PhoneToolException(
            "The separate screen has no ${key.wire}: that key would act on the user's own screen. Use open_app to start another app there, or back.",
        )
    }

    /**
     * Starts [component] (`package/Activity`) on display [display], in a task of its own. Shell's rights let it start
     * apps on a display the service owns on every version this mode runs on (INTERNAL_SYSTEM_WINDOW).
     */
    fun launch(display: Int, component: String): List<String> {
        if (!isComponent(component)) throw PhoneToolException("That isn't an app Luna can open.")
        return listOf("am", "start", "--display", display.toString(), "--activity-multiple-task", "-n", component)
    }

    /**
     * Whether the service may run [argv] on the separate screen [display] (the one it created; null when none): only
     * the display forms of the main screen's commands (`input -d <display> …` with the same checks, Back and Enter as
     * keys) and starting an app there.
     */
    fun allowed(argv: List<String>, display: Int?): Boolean {
        if (display == null || display <= 0) return false
        if (argv.size > 10 || argv.any { it.length > MAX_TYPE_CHARS * 2 || '\u0000' in it }) return false
        return when (argv.firstOrNull()) {
            "input" -> {
                if (argv.size < 4 || argv[1] != "-d" || argv[2] != display.toString()) return false
                val rest = listOf("input") + argv.drop(3)
                if (rest.getOrNull(1) == "keyevent") return rest.size == 3 && rest[2].toIntOrNull() in DISPLAY_KEY_CODES
                PhoneControl4Shell.allowed(rest)
            }
            "am" -> argv.size == 7 && argv[1] == "start" && argv[2] == "--display" && argv[3] == display.toString() &&
                argv[4] == "--activity-multiple-task" && argv[5] == "-n" && isComponent(argv[6])
            else -> false
        }
    }

    /** `org.fixture.app/org.fixture.app.Main` or `org.fixture.app/.Main`: a package, a slash, a class; nothing else. */
    fun isComponent(s: String): Boolean {
        if (s.length > 300) return false
        val slash = s.indexOf('/')
        if (slash <= 0 || slash != s.lastIndexOf('/')) return false
        return isPackage(s.substring(0, slash)) && CLASS.matches(s.substring(slash + 1))
    }

    /** An Android package name (`org.fixture.app`). */
    fun isPackage(s: String): Boolean = s.length <= 200 && PACKAGE.matches(s)

    private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    private val CLASS = Regex("\\.?[A-Za-z_][A-Za-z0-9_$]*(\\.[A-Za-z_][A-Za-z0-9_$]*)*")

    /** What `am start` said when it didn't start the app, though it ended well; null when it did. */
    fun launchError(output: String): String? {
        val line = output.lineSequence().map { it.trim() }.firstOrNull { l -> LAUNCH_ERRORS.any { l.contains(it, ignoreCase = true) } }
        return line?.take(240)
    }

    private val LAUNCH_ERRORS = listOf("Error:", "Error type", "Exception", "Permission Denial", "unable to resolve", "does not exist")

    /**
     * The app in front on display [display] and whether its window is marked secure: the display's own
     * `mCurrentFocus` from `dumpsys window displays` ([displays]), its flags from `dumpsys window windows` ([windows]).
     * Null parts when the dumps don't say.
     */
    fun focusedWindowOn(displays: String, windows: String, display: Int): Pair<String?, Boolean?> {
        val focus = focusLineOn(displays, display) ?: return null to null
        return PhoneControl4Shell.focusedWindow(focus + "\n" + windows)
    }

    /** The `mCurrentFocus=Window{…}` line inside display [display]'s block of `dumpsys window displays`. */
    internal fun focusLineOn(displays: String, display: Int): String? {
        var inside = false
        for (raw in displays.lineSequence()) {
            val line = raw.trim()
            val header = DISPLAY_HEADER.find(line)
            if (header != null) {
                inside = header.groupValues[1].toIntOrNull() == display
                continue
            }
            if (inside && line.startsWith("mCurrentFocus=")) {
                return line.takeIf { "Window{" in it }?.let { "mCurrentFocus=" + it.substringAfter("mCurrentFocus=") }
            }
        }
        return null
    }

    // "Display: mDisplayId=5 (organized) …" in `dumpsys window displays`.
    private val DISPLAY_HEADER = Regex("^Display:\\s*mDisplayId=(\\d+)\\b")
}

/**
 * The part of `uiautomator dump --windows` (Android 11+: every window on every display, as
 * `<displays><display id="N"><window …><hierarchy><node …/>`) that shows one display.
 */
object PhoneControl5Xml {
    /** Display [display]'s windows, or null when it has none (nothing is open on it yet). */
    fun displayPart(xml: String, display: Int): String? {
        var from = 0
        while (true) {
            val at = xml.indexOf("<display ", from)
            if (at < 0) return null
            val tagEnd = xml.indexOf('>', at)
            if (tagEnd < 0) return null
            val id = ID.find(xml.substring(at, tagEnd))?.groupValues?.get(1)?.toIntOrNull()
            val end = xml.indexOf("</display>", tagEnd).takeIf { it >= 0 } ?: xml.length
            if (id == display) return xml.substring(at, end)
            from = end
        }
    }

    /** The app in front on that part: the focused window's, else the topmost window's (the dump lists them top first). */
    fun frontApp(part: String): String? {
        val windows = part.split("<window ").drop(1)
        val pick = windows.firstOrNull { FOCUSED.containsMatchIn(it.substringBefore('>')) } ?: windows.firstOrNull() ?: return null
        return PACKAGE_ATTR.find(pick)?.groupValues?.get(1)?.takeIf { it.isNotEmpty() }
    }

    private val ID = Regex("\\bid=\"(\\d+)\"")
    private val FOCUSED = Regex("(?<![-\\w])focused=\"true\"")
    private val PACKAGE_ATTR = Regex("<node [^>]*?\\bpackage=\"([^\"]*)\"")
}

/**
 * Whether this phone's Android can run the separate screen, and why not when it can't. Found from AOSP's sources:
 * uiautomator's `--windows` dump (every display) came in Android 11; the shell may make a trusted display (the only
 * kind whose keyboard can be kept off the user's own screen: an untrusted one always shows it on the main screen) from
 * Android 13 (ADD_TRUSTED_DISPLAY); a display with its own focus, so the agent's taps don't take the focus off the
 * user's app, from Android 14 (VIRTUAL_DISPLAY_FLAG_OWN_FOCUS).
 */
sealed interface PhoneControl5Support {
    data class Yes(val sdk: Int) : PhoneControl5Support

    data class No(val why: Why) : PhoneControl5Support

    enum class Why {
        /** Before Android 11 nothing reads the screen of a second display (uiautomator's `--windows`). */
        NoScreenRead,

        /** Before Android 13 the shell can't make a trusted display, so its keyboard would show on the user's own screen. */
        KeyboardOnYourScreen,

        /** On Android 13 the agent's taps there would take the focus (and the keyboard) off the user's own app. */
        SharedFocus,
    }

    companion object {
        const val MIN_SDK = 34

        fun of(sdk: Int): PhoneControl5Support = when {
            sdk < 30 -> No(Why.NoScreenRead)
            sdk < 33 -> No(Why.KeyboardOnYourScreen)
            sdk < MIN_SDK -> No(Why.SharedFocus)
            else -> Yes(sdk)
        }
    }
}

/** The virtual display's flags (DisplayManager's, some hidden), for Android [sdk]; [trusted] asks for the trusted ones. */
object PhoneControl5Flags {
    const val PUBLIC = 1
    const val SECURE = 1 shl 2
    const val OWN_CONTENT_ONLY = 1 shl 3
    const val AUTO_MIRROR = 1 shl 4
    const val SUPPORTS_TOUCH = 1 shl 6
    const val ROTATES_WITH_CONTENT = 1 shl 7
    const val DESTROY_CONTENT_ON_REMOVAL = 1 shl 8
    const val SHOULD_SHOW_SYSTEM_DECORATIONS = 1 shl 9
    const val TRUSTED = 1 shl 10
    const val ALWAYS_UNLOCKED = 1 shl 12
    const val TOUCH_FEEDBACK_DISABLED = 1 shl 13
    const val OWN_FOCUS = 1 shl 14

    /**
     * Public (so the screen read sees it; private displays are hidden from accessibility), showing only its own
     * content (never a mirror of the user's screen), touchable, and destroying its apps when it goes, so nothing the
     * agent opened lands on the user's screen at Stop. Trusted from Android 13 (its keyboard can then be hidden) with
     * its own focus from 14. Never secure, never always-unlocked (a locked phone locks it too, as every session ends
     * on a lock), never with the system's bars or home screen.
     */
    fun of(sdk: Int): Int {
        var flags = PUBLIC or OWN_CONTENT_ONLY or SUPPORTS_TOUCH or ROTATES_WITH_CONTENT or DESTROY_CONTENT_ON_REMOVAL
        if (sdk >= 33) flags = flags or TRUSTED or TOUCH_FEEDBACK_DISABLED
        if (sdk >= 34) flags = flags or OWN_FOCUS
        return flags
    }

    /** The flags the service never sets, whatever asks. */
    const val NEVER = SECURE or AUTO_MIRROR or SHOULD_SHOW_SYSTEM_DECORATIONS or ALWAYS_UNLOCKED

    /** A size and density the service accepts: portrait, a phone's range. */
    fun size(width: Int, height: Int, dpi: Int): Triple<Int, Int, Int> {
        var w = minOf(width, height).coerceAtLeast(1)
        var h = maxOf(width, height).coerceAtLeast(1)
        var d = dpi.coerceAtLeast(1)
        // At most 2,400 pixels on the long side (the density shrinks with it, so apps lay out the same): enough to
        // read, and the frames stay small.
        if (h > 2_400) {
            w = (w.toLong() * 2_400 / h).toInt()
            d = (d.toLong() * 2_400 / h).toInt()
            h = 2_400
        }
        return Triple(w.coerceIn(320, 2_160), h.coerceIn(480, 2_400), d.coerceIn(120, 640))
    }
}
