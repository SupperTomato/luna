package dev.hermeskotlin.core.phonecontrol5

import dev.hermeskotlin.core.phone.PhoneToolException
import dev.hermeskotlin.core.phonecontrol4.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhoneControl5LogicTest {

    // ---- Command forms and the allowlist the service checks again ----

    @Test
    fun theMainScreensCommandsGoToTheDisplayAndNothingElseIsAllowed() {
        val tap = PhoneControl5Shell.onDisplay(7, PhoneControl4Shell.tap(10f, 20f))
        assertEquals(listOf("input", "-d", "7", "tap", "10", "20"), tap)
        assertTrue(PhoneControl5Shell.allowed(tap, 7))
        assertTrue(PhoneControl5Shell.allowed(PhoneControl5Shell.onDisplay(7, PhoneControl4Shell.swipe(1f, 2f, 3f, 4f, 300)), 7))
        assertTrue(PhoneControl5Shell.allowed(PhoneControl5Shell.onDisplay(7, PhoneControl4Shell.text("hello there")), 7))
        assertTrue(PhoneControl5Shell.allowed(PhoneControl5Shell.key(7, ControlKey.Back), 7))
        assertTrue(PhoneControl5Shell.allowed(PhoneControl5Shell.key(7, ControlKey.Enter), 7))
        // Only the display the service made; none open, nothing goes.
        assertFalse(PhoneControl5Shell.allowed(tap, 8))
        assertFalse(PhoneControl5Shell.allowed(tap, null))
        assertFalse(PhoneControl5Shell.allowed(PhoneControl5Shell.onDisplay(0, PhoneControl4Shell.tap(1f, 1f)), 0))
        // Home, Recents and the wake key act on the user's own screen: not on the display.
        for (code in listOf("3", "187", "224", "26")) assertFalse(PhoneControl5Shell.allowed(listOf("input", "-d", "7", "keyevent", code), 7), code)
        assertFailsWith<PhoneToolException> { PhoneControl5Shell.key(7, ControlKey.Home) }
        assertFailsWith<PhoneToolException> { PhoneControl5Shell.key(7, ControlKey.Notifications) }
        // Never other input sources, shells or commands.
        assertFalse(PhoneControl5Shell.allowed(listOf("input", "-d", "7", "touchscreen", "tap", "1", "1"), 7))
        assertFalse(PhoneControl5Shell.allowed(listOf("input", "-d", "7", "text", "a;b c"), 7))
        assertFalse(PhoneControl5Shell.allowed(listOf("sh", "-c", "input -d 7 tap 1 1"), 7))
        assertFalse(PhoneControl5Shell.allowed(listOf("cmd", "statusbar", "expand-notifications"), 7))
        assertFalse(PhoneControl5Shell.allowed(listOf("input", "-d", "7", "tap", "1"), 7))
    }

    @Test
    fun onlyAnAppsOwnActivityStartsAndOnlyOnTheDisplay() {
        val start = PhoneControl5Shell.launch(7, "org.fixture.notes/.Main")
        assertEquals(listOf("am", "start", "--display", "7", "--activity-multiple-task", "-n", "org.fixture.notes/.Main"), start)
        assertTrue(PhoneControl5Shell.allowed(start, 7))
        assertFalse(PhoneControl5Shell.allowed(start, 8))
        assertFalse(PhoneControl5Shell.allowed(listOf("am", "start", "--display", "0", "--activity-multiple-task", "-n", "org.fixture.notes/.Main"), 7))
        assertFalse(PhoneControl5Shell.allowed(listOf("am", "start", "--display", "7", "--activity-multiple-task", "-a", "android.intent.action.VIEW"), 7))
        assertFalse(PhoneControl5Shell.allowed(listOf("am", "broadcast", "--display", "7", "--activity-multiple-task", "-n", "org.fixture.notes/.Main"), 7))
        assertFalse(PhoneControl5Shell.allowed(listOf("am", "start", "--display", "7", "--activity-multiple-task", "-n", "org.fixture.notes/.Main --user 0"), 7))
        assertFailsWith<PhoneToolException> { PhoneControl5Shell.launch(7, "org.fixture.notes") }
        assertFailsWith<PhoneToolException> { PhoneControl5Shell.launch(7, "org.fixture.notes/.Main;rm") }
        assertTrue(PhoneControl5Shell.isPackage("org.fixture.notes"))
        assertFalse(PhoneControl5Shell.isPackage("notes"))
        assertFalse(PhoneControl5Shell.isPackage("org.fixture/notes"))
        assertNull(PhoneControl5Shell.launchError("Starting: Intent { cmp=org.fixture.notes/.Main }"))
        assertEquals("Error: Activity class {org.fixture.notes/.Gone} does not exist.", PhoneControl5Shell.launchError("Starting: Intent\nError: Activity class {org.fixture.notes/.Gone} does not exist."))
    }

    // ---- What each Android version can do ----

    @Test
    fun theModeRunsFromAndroid14AndSaysWhyNotBefore() {
        assertEquals(PhoneControl5Support.No(PhoneControl5Support.Why.NoScreenRead), PhoneControl5Support.of(29))
        for (sdk in 30..32) assertEquals(PhoneControl5Support.No(PhoneControl5Support.Why.KeyboardOnYourScreen), PhoneControl5Support.of(sdk))
        assertEquals(PhoneControl5Support.No(PhoneControl5Support.Why.SharedFocus), PhoneControl5Support.of(33))
        for (sdk in 34..37) assertIs<PhoneControl5Support.Yes>(PhoneControl5Support.of(sdk))
    }

    @Test
    fun theDisplayIsNeverSecureMirroredDecoratedOrAlwaysUnlocked() {
        for (sdk in 30..37) {
            val flags = PhoneControl5Flags.of(sdk)
            assertEquals(0, flags and PhoneControl5Flags.NEVER, "sdk $sdk")
            assertTrue(flags and PhoneControl5Flags.PUBLIC != 0)
            assertTrue(flags and PhoneControl5Flags.OWN_CONTENT_ONLY != 0)
            assertTrue(flags and PhoneControl5Flags.DESTROY_CONTENT_ON_REMOVAL != 0)
        }
        assertEquals(0, PhoneControl5Flags.of(32) and PhoneControl5Flags.TRUSTED)
        assertEquals(0, PhoneControl5Flags.of(33) and PhoneControl5Flags.OWN_FOCUS)
        for (sdk in 34..37) {
            assertTrue(PhoneControl5Flags.of(sdk) and PhoneControl5Flags.TRUSTED != 0)
            assertTrue(PhoneControl5Flags.of(sdk) and PhoneControl5Flags.OWN_FOCUS != 0)
        }
    }

    @Test
    fun theSizeStaysPortraitAndBounded() {
        assertEquals(Triple(1080, 2340, 420), PhoneControl5Flags.size(2340, 1080, 420))
        assertEquals(Triple(1200, 2400, 320), PhoneControl5Flags.size(1440, 2880, 384))
        assertEquals(Triple(320, 480, 120), PhoneControl5Flags.size(10, 10, 10))
    }

    // ---- The screen read of one display ----

    private val windowsDump = """
        <?xml version='1.0' encoding='UTF-8' standalone='yes' ?><displays>
        <display id="0"><window index="0" title="Chat" bounds="[0,0][1080,2340]" active="true" focused="true" id="3" layer="1" type="TYPE_APPLICATION">
        <hierarchy rotation="0"><node index="0" text="Private" resource-id="" class="android.widget.TextView" package="org.fixture.chat" content-desc="" bounds="[0,0][1080,200]" /></hierarchy></window></display>
        <display id="7"><window index="0" title="Keyboard" bounds="[0,0][0,0]" active="false" focused="false" id="9" layer="2" type="TYPE_INPUT_METHOD"></window>
        <window index="1" title="Notes" bounds="[0,0][1080,2340]" active="true" focused="true" id="8" layer="1" type="TYPE_APPLICATION">
        <hierarchy rotation="0"><node index="0" text="Shopping list" resource-id="" class="android.widget.TextView" package="org.fixture.notes" content-desc="" bounds="[0,100][1080,300]" />
        <node index="1" text="" resource-id="" class="android.widget.EditText" package="org.fixture.notes" password="true" focused="true" content-desc="" bounds="[0,400][1080,500]" /></hierarchy></window></display>
        </displays>
    """.trimIndent()

    @Test
    fun theDumpIsCutToTheDisplayAndPasswordsStayOut() {
        val part = PhoneControl5Xml.displayPart(windowsDump, 7)!!
        assertFalse("Private" in part)
        assertEquals("org.fixture.notes", PhoneControl5Xml.frontApp(part))
        val nodes = PhoneControl4UiXml.parse(part)
        assertEquals(listOf("Shopping list"), nodes.mapNotNull { it.label })
        assertTrue(PhoneControl4UiXml.passwordFocused(part))
        assertNull(PhoneControl5Xml.displayPart(windowsDump, 5))
        assertEquals("org.fixture.chat", PhoneControl5Xml.frontApp(PhoneControl5Xml.displayPart(windowsDump, 0)!!))
    }

    @Test
    fun theFocusedWindowIsTheDisplaysOwn() {
        val displays = """
            Display: mDisplayId=0 (organized)
              mCurrentFocus=Window{aa11 u0 org.fixture.chat/org.fixture.chat.Main}
            Display: mDisplayId=7
              mCurrentFocus=Window{bb22 u0 org.fixture.vault/org.fixture.vault.Unlock}
        """.trimIndent()
        val windows = """
            Window #0 Window{aa11 u0 org.fixture.chat/org.fixture.chat.Main}:
                mAttrs={(0,0)(fillxfill) ty=BASE_APPLICATION fl=LAYOUT_IN_SCREEN HARDWARE_ACCELERATED}
            Window #1 Window{bb22 u0 org.fixture.vault/org.fixture.vault.Unlock}:
                mAttrs={(0,0)(fillxfill) ty=BASE_APPLICATION
                fl=LAYOUT_IN_SCREEN SECURE HARDWARE_ACCELERATED}
        """.trimIndent()
        assertEquals("org.fixture.vault" to true, PhoneControl5Shell.focusedWindowOn(displays, windows, 7))
        assertEquals("org.fixture.chat" to false, PhoneControl5Shell.focusedWindowOn(displays, windows, 0))
        assertEquals(null to null, PhoneControl5Shell.focusedWindowOn(displays, windows, 3))
    }

    // ---- The separate screen lives only as long as its session ----

    private class FakeOpener : PhoneControl5Opener {
        var opened = 0
        var closed = 0
        override suspend fun openDisplay(): PhoneControl5Opened = PhoneControl5Opened(10 + ++opened, keyboardHidden = true)
        override suspend fun closeDisplay() {
            closed++
        }
    }

    @Test
    fun theScreenOpensOncePerSessionAndClosesWhenItEnds() = runTest {
        var now = 0L
        val sessions = PhoneControl4Sessions { now }
        val screens = PhoneControl5Screens(sessions)
        val opener = FakeOpener()
        // No separate-screen session, no screen.
        assertFailsWith<PhoneToolException> { screens.displayFor(opener) }
        sessions.start("chat-a", ControlWay.Shizuku, 10)
        assertFailsWith<PhoneToolException> { screens.displayFor(opener) }
        assertEquals(0, opener.opened)

        val s = sessions.start("chat-a", ControlWay.SeparateScreen, 10)
        assertEquals(11, screens.displayFor(opener).display)
        assertEquals(11, screens.displayFor(opener).display)
        assertEquals(1, opener.opened)
        assertEquals(11, screens.open.value?.display)
        screens.sessionChanged(sessions.active.value)
        assertEquals(0, opener.closed)

        // Stop (or a lock, the time, the switch) ends the session: the screen goes with its apps.
        sessions.end(ControlEnd.Stopped, s.id)
        screens.sessionChanged(sessions.active.value)
        assertEquals(1, opener.closed)
        assertNull(screens.open.value)

        // A new session gets a new screen; another chat's session closes it.
        sessions.start("chat-a", ControlWay.SeparateScreen, 10)
        assertEquals(12, screens.displayFor(opener).display)
        sessions.start("chat-b", ControlWay.Accessibility, 10)
        screens.sessionChanged(sessions.active.value)
        assertEquals(2, opener.closed)
        assertNull(screens.open.value)
    }

    // ---- open_app through the runner: the same refusals and questions ----

    private class SeparateBackend : ControlBackend {
        override val way = ControlWay.SeparateScreen
        override val replaces = false
        val opened = mutableListOf<String>()
        override suspend fun screen() = ControlScreenState(null, emptyList(), null)
        override suspend fun tap(x: Float, y: Float, long: Boolean) = true
        override suspend fun swipe(x: Float, y: Float, x2: Float, y2: Float, ms: Int) = true
        override suspend fun scroll(direction: ControlDirection, x: Float?, y: Float?, screen: ControlScreenState) = true
        override suspend fun type(text: String) = true
        override suspend fun key(key: ControlKey) = true
        override suspend fun wake() {}
        override suspend fun screenshot(): Pair<String, Float> = "/uploads/s.jpg" to 1f
        override suspend fun openApp(app: String) = true.also { opened += app }
    }

    private class Host(val backend: ControlBackend) : ControlHost {
        val asked = mutableListOf<String>()
        var allowRisk = true
        override fun backend() = backend
        override fun settings() = PhoneControl4Settings(shizuku = true, separateScreen = true, blockedApps = listOf("org.fixture.diary"))
        override val lunaApp = "io.github.fixture.luna.dev"
        override fun locked() = false
        override suspend fun askSession(minutes: Int, way: ControlWay) {
            asked += "session ${way.name}"
        }
        override suspend fun askRisk(risk: ControlRisk, what: String, app: String?) {
            asked += "${risk.name}: $what"
            if (!allowRisk) throw PhoneToolException("The user said no on the phone.")
        }
    }

    private fun open(app: String) = buildJsonObject { put("action", "open_app"); put("app", app) }

    @Test
    fun openAppAsksForTheSessionKeepsRefusedAppsOutAndAsksBeforeSettings() = runTest {
        val sessions = PhoneControl4Sessions { 0L }
        val backend = SeparateBackend()
        val host = Host(backend)
        val runner = PhoneControl4Runner(host, sessions)
        val result = runner.run(open("org.fixture.notes"), "chat-a")
        assertEquals("separate_screen", result["way"]!!.jsonPrimitive.content)
        assertEquals(listOf("session SeparateScreen"), host.asked)
        assertEquals(listOf("org.fixture.notes"), backend.opened)
        for (refused in listOf("io.github.fixture.luna.dev", "com.android.systemui", "org.fixture.diary")) {
            assertFailsWith<PhoneToolException>(refused) { runner.run(open(refused), "chat-a") }
        }
        assertEquals(listOf("org.fixture.notes"), backend.opened)
        runner.run(open("com.android.settings"), "chat-a")
        assertEquals("SystemSettings: open com.android.settings", host.asked.last())
        host.allowRisk = false
        assertFailsWith<PhoneToolException> { runner.run(open("com.android.vending"), "chat-a") }
        assertEquals(listOf("org.fixture.notes", "com.android.settings"), backend.opened)
        // An empty separate screen says how to start.
        val read = runner.run(buildJsonObject { put("action", "read") }, "chat-a")
        assertTrue("open_app" in read["note"]!!.jsonPrimitive.content)
    }

    @Test
    fun openAppIsCheckedAndRefusedOnTheMainScreen() = runTest {
        assertFailsWith<PhoneToolException> { parsePhoneControlArgs(buildJsonObject { put("action", "open_app") }) }
        assertFailsWith<PhoneToolException> { parsePhoneControlArgs(open("not a package")) }
        assertEquals(ControlStep.OpenApp("org.fixture.notes"), parsePhoneControlArgs(open("org.fixture.notes")).steps.single())
        val main = object : ControlBackend by SeparateBackend() {
            override val way = ControlWay.Shizuku
            override suspend fun openApp(app: String): Boolean = throw PhoneToolException("open_app works only on the separate screen.")
        }
        val runner = PhoneControl4Runner(Host(main), PhoneControl4Sessions { 0L })
        assertFailsWith<PhoneToolException> { runner.run(open("org.fixture.notes"), "chat-a") }
    }
}
