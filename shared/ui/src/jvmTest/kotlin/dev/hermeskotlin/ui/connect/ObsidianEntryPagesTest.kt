package dev.hermeskotlin.ui.connect

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.gateway.ConnectLink
import dev.hermeskotlin.core.gateway.GatewayList
import dev.hermeskotlin.core.gateway.GatewayStatus
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.LanGateway
import dev.hermeskotlin.core.gateway.ProbeResult
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.GatewayChoices
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.applyAppLanguage
import dev.hermeskotlin.ui.gateways.GatewaysSheet
import dev.hermeskotlin.ui.signin.SignInError
import dev.hermeskotlin.ui.signin.SignInMethods
import dev.hermeskotlin.ui.signin.SignInUiState
import dev.hermeskotlin.ui.signin.SignInView
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/** The entry pages as drawn: what stays in reach, what comes before what, and that no words are cut on a small screen. */
@OptIn(ExperimentalTestApi::class)
class ObsidianEntryPagesTest {
    private val locale = Locale.getDefault()

    // Connect's certificate picker and a gateway's menu read the app's store on the desktop.
    @BeforeTest
    fun startStore() {
        startKoin { modules(module { single<KeyValueStore> { InMemoryKeyValueStore() } }) }
    }

    @AfterTest
    fun stopStoreAndRestoreLocale() {
        stopKoin()
        applyAppLanguage(null)
        Locale.setDefault(locale)
    }

    private val url = GatewayUrl.parse("http://hermes.example:9119")
    private val reachable = ConnectUiState(
        result = ProbeResult.Reachable(url, GatewayStatus(version = "0.31.2", authRequired = true, gatewayRunning = true, authProviders = listOf("basic"))),
    )
    private val home = SavedGateway("http://hermes.example:9119", name = "Home")

    @Composable
    private fun Connect(state: ConnectUiState = ConnectUiState(), link: ConnectLink? = null) {
        ConnectView(
            url = remember { TextFieldState("hermes.example:9119") },
            state = state,
            access = AccessToken(remember { TextFieldState() }, remember { TextFieldState() }, saved = false, onForget = {}),
            cert = ClientCert(null, onPick = {}, onClear = {}),
            onTest = {},
            onContinue = {},
            onCancel = null,
            onImportBackup = {},
            setup = { Ways() },
            firstRun = true,
            pangolin = PangolinToken(remember { TextFieldState() }, remember { TextFieldState() }, saved = false, onForget = {}),
            link = link,
        )
    }

    /** The ways to an address beside typing it, in an app that can read a code. */
    @Composable
    private fun Ways(lan: LanSearchUi = LanSearchUi.Idle, misread: Boolean = false, onPick: (LanGateway) -> Unit = {}) {
        ConnectSetupHelpers(null, lan, onScanned = {}, onSearch = {}, onPick = onPick, scanner = { null }, misread = misread)
    }

    @Composable
    private fun SignIn(methods: SignInMethods, error: SignInError? = null, host: String = "hermes.example") {
        SignIn(SignInUiState(methods = methods, error = error), host)
    }

    @Composable
    private fun SignIn(
        state: SignInUiState,
        host: String = "hermes.example",
        notice: String? = null,
        token: TextFieldState = remember { TextFieldState() },
        firstRun: Boolean = true,
        onCancelBrowser: () -> Unit = {},
        onChangeGateway: () -> Unit = {},
        onBatterySettings: (() -> Unit)? = null,
        onSignInWithSessionToken: () -> Unit = {},
    ) {
        SignInView(
            host = host,
            notice = notice,
            state = state,
            username = remember { TextFieldState() },
            password = remember { TextFieldState() },
            onSignIn = {},
            onSignInWithBrowser = {},
            onCancelBrowser = onCancelBrowser,
            onChangeGateway = onChangeGateway,
            onBatterySettings = onBatterySettings,
            sessionToken = token,
            onSignInWithSessionToken = onSignInWithSessionToken,
            firstRun = firstRun,
        )
    }

    private fun show(
        size: Size = Size(360f, 780f),
        fontScale: Float = 1f,
        language: String = "en",
        direction: LayoutDirection = LayoutDirection.Ltr,
        content: @Composable () -> Unit,
        test: ComposeUiTest.() -> Unit,
    ) = runSkikoComposeUiTest(size = size, density = Density(1f, fontScale = fontScale)) {
        setContent {
            ProvideAppLanguage(language) {
                CompositionLocalProvider(
                    LocalDesktopLayout provides false,
                    LocalLunaMotion provides false,
                    LocalLayoutDirection provides direction,
                    LocalDensity provides Density(1f, fontScale = fontScale),
                ) {
                    hermesTheme(AccentPalette.Moonlight)(MoonlightNight) { content() }
                }
            }
        }
        waitForIdle()
        test()
    }

    private val SemanticsNodeInteraction.bounds: Rect get() = fetchSemanticsNode().boundsInRoot

    /** Where a node starts down the window, scrolled into view or not. */
    private val SemanticsNodeInteraction.top: Float get() = fetchSemanticsNode().positionInRoot.y

    /** The page's text fields, from the top down. */
    private fun ComposeUiTest.fields(): List<Rect> =
        onAllNodes(hasSetTextAction()).fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.top }

    @Test
    fun theWelcomeKeepsBothItsActionsInView() {
        val windows = listOf(
            Size(412f, 915f) to 1f, Size(360f, 640f) to 1f, Size(320f, 568f) to 1f, Size(340f, 350f) to 1f,
            Size(360f, 780f) to 1.5f, Size(780f, 360f) to 1f, Size(1100f, 760f) to 1f,
        )
        for ((window, scale) in windows) show(window, scale, content = { LunaWelcomeView(onStart = {}, onRestore = {}) }) {
            for (label in listOf("Connect to Hermes", "Restore from a backup")) {
                val at = onNodeWithText(label).assertIsDisplayed().bounds
                assertTrue(at.height >= 44f, "$label is ${at.height} tall at $window, $scale")
                assertTrue(at.left >= 0f && at.right <= window.width && at.bottom <= window.height, "$label is at $at in $window, $scale")
            }
        }
    }

    @Test
    fun aCoverScreenStartsWithoutScrolling() {
        var started = false
        show(Size(340f, 350f), content = { LunaWelcomeView(onStart = { started = true }, onRestore = {}) }) {
            onNodeWithText("Connect to Hermes").assertIsDisplayed().performClick()
            runOnIdle { assertTrue(started) }
        }
    }

    @Test
    fun whereTheAppCanScanTheWelcomeOffersThatBeforeABackup() {
        var scanned = false
        show(content = { LunaWelcomeView(onStart = {}, onRestore = {}, onScan = { scanned = true }) }) {
            onNodeWithText("Restore from a backup").assertDoesNotExist()
            onNodeWithText("Scan a pairing code").assertIsDisplayed().performClick()
            runOnIdle { assertTrue(scanned) }
        }
    }

    @Test
    fun theWelcomeExplainsHermesToSomeoneWhoHasNoneYet() {
        var started = false
        show(content = { LunaWelcomeView(onStart = { started = true }, onRestore = null) }) {
            onNodeWithText("New to Hermes? See how it works").assertIsDisplayed().performClick()
            waitForIdle()
            for (words in listOf("Hermes lives on your computer", "Start its dashboard", "Connect Luna to it")) {
                onNodeWithText(words, useUnmergedTree = true).assertIsDisplayed()
            }
            // The explanation ends on a key of its own, over the page's.
            onAllNodesWithText("Connect to Hermes").onLast().performClick()
            runOnIdle { assertTrue(started) }
        }
    }

    @Test
    fun aQuestionToStartWithIsAskedAsItReads() {
        var asked: String? = null
        show(content = { LunaTryView("Home", onTalk = {}, onChats = {}, onAsk = { asked = it }) }) {
            onNodeWithText("What can you do for me?").performScrollTo().performClick()
            runOnIdle { assertEquals("What can you do for me?", asked) }
        }
    }

    /** The chats take a moment to open, and the page stays until they have. */
    @Test
    fun onlyTheFirstTapOnTheLastPageCounts() {
        val taken = mutableListOf<String>()
        show(content = { LunaTryView("Home", onTalk = { taken += "talk" }, onChats = { taken += "chats" }, onAsk = { taken += it }) }) {
            onNodeWithText("What can you do for me?").performScrollTo().performClick().assert(hasStateDescription("Opening…"))
            onNodeWithText("What do you know about me?").performScrollTo().performClick()
            for (key in listOf("Try Talk", "Go to my chats")) onNodeWithText(key).performClick()
            runOnIdle { assertEquals(listOf("What can you do for me?"), taken) }
        }
    }

    @Test
    fun theKeyIsInReachOnEveryPageOfASmallWindow() {
        val pages = listOf<@Composable () -> Unit>(
            { Connect(reachable) },
            { SignIn(SignInMethods(password = true, browser = true)) },
            { LunaTryView("Home", onTalk = {}, onChats = {}) },
        )
        val keys = listOf("Continue to sign in", "Sign in", "Try Talk")
        val windows = listOf(Size(340f, 350f) to 1f, Size(320f, 568f) to 1f, Size(360f, 640f) to 1.3f, Size(780f, 360f) to 1f)
        for ((window, scale) in windows) for ((page, key) in pages.zip(keys)) show(window, scale, content = page) {
            val at = onNode(hasText(key) and hasClickAction()).assertIsDisplayed().bounds
            assertTrue(at.height >= 44f && at.bottom <= window.height, "$key is at $at in $window, $scale")
        }
    }

    @Test
    fun aFailedCheckSaysWhatToDoUnderTheAddressAndKeepsTheKeyInReach() = show(
        content = { Connect(ConnectUiState(result = ProbeResult.Unreachable(url, "Connection refused"))) },
    ) {
        val field = onNode(hasSetTextAction()).bounds
        val problem = onNodeWithText("Nothing answers at this address").assertIsDisplayed().bounds
        val again = onNodeWithContentDescription("Test connection").assertIsDisplayed().bounds
        assertTrue(field.bottom <= problem.top && problem.bottom <= again.top, "field $field, problem $problem, button $again")
        // What to do needs nothing opened; only the reason as it came is folded.
        onNodeWithText("Check the address and port, and that the server is reachable from this phone.", useUnmergedTree = true).assertIsDisplayed()
        val reason = "Can’t reach http://hermes.example:9119: Connection refused"
        onNodeWithText(reason, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("What Luna found").performScrollTo().performClick()
        onNodeWithText(reason, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whatGuardsTheAddressIsFilledInRightUnderIt() = show(
        size = Size(360f, 1600f),
        content = { Connect(ConnectUiState(result = ProbeResult.AccessBlocked(url, 302, tokenSent = false))) },
    ) {
        val said = onNodeWithText("Cloudflare Access stands in front of this address").assertIsDisplayed().bounds
        val fields = fields()
        assertEquals(3, fields.size, "The address, the client ID and its secret")
        assertTrue(fields[0].bottom <= said.top && said.bottom <= fields[1].top, "$said doesn't stand between the address and the token, $fields")
        assertTrue(fields[2].bottom <= onNodeWithText("Other ways to connect").bounds.top, "The token's fields come after the other ways, $fields")
        // Asked for in one place, not in two; what guards other addresses keeps its row.
        onNodeWithText("Behind Cloudflare Access?").assertDoesNotExist()
        onNodeWithText("Behind Pangolin?").assertExists()
    }

    @Test
    fun aCodeOrASearchThatLedNowhereIsSaidRightUnderIt() = show(content = { Ways(LanSearchUi.Found(emptyList()), misread = true) }) {
        val scan = onNodeWithText("Scan a code from another device").bounds
        val misread = onNodeWithText("That code doesn’t lead to a Hermes").assertIsDisplayed().bounds
        val search = onNodeWithText("Search this network").bounds
        val none = onNodeWithText("No Hermes answered on this network").assertIsDisplayed().bounds
        assertTrue(scan.bottom <= misread.top && misread.bottom <= search.top && search.bottom <= none.top, "scan $scan, $misread, search $search, $none")
    }

    @Test
    fun aServerTheSearchFoundIsPickedByItsAddress() {
        val found = LanGateway("http://192.168.1.20:9119", version = "0.31.2", authRequired = true)
        var picked: LanGateway? = null
        show(content = { Ways(LanSearchUi.Found(listOf(found)), onPick = { picked = it }) }) {
            onNodeWithText("192.168.1.20:9119", substring = true).assertIsDisplayed().performClick()
            runOnIdle { assertEquals(found, picked) }
        }
    }

    @Test
    fun aSetupLinkIsNamedBeforeTheWayOn() = show(
        size = Size(360f, 1100f),
        content = { Connect(reachable, link = ConnectLink(url.value, name = "Home server")) },
    ) {
        onNodeWithText("Is this your Hermes?").assertIsDisplayed()
        val named = onNodeWithText("From a setup link: Home server").bounds
        val onward = onNodeWithText("Continue to sign in").bounds
        assertTrue(named.bottom <= onward.top, "The link is said at $named, after the way on at $onward")
    }

    @Test
    fun whatProtectsAnAddressHasAHeadingOfItsOwn() = show(size = Size(360f, 1600f), content = { Connect() }) {
        val help = onNodeWithText("Help").bounds
        val protection = onNodeWithText("If the address is protected").bounds
        assertTrue(onNodeWithText("Which address do I use?").bounds.top in help.bottom..protection.top)
        for (row in listOf("Behind Cloudflare Access?", "Behind Pangolin?")) {
            assertTrue(onNodeWithText(row).bounds.top >= protection.bottom, "$row is under Help")
        }
    }

    @Test
    fun aWideWindowSetsTheOtherWaysBesideTheAddressAndResizingKeepsWhatIsOpen() {
        var width by mutableStateOf(1100.dp)
        show(Size(1100f, 760f), content = { Box(Modifier.requiredSize(width, 760.dp)) { Connect() } }) {
            val explained = hasText("Hermes runs on a computer you own", substring = true)
            assertTrue(onNodeWithText("Other ways to connect").bounds.left > onNode(hasSetTextAction()).bounds.right)
            onNodeWithText("What’s a gateway?").performScrollTo().performClick()
            onNode(explained).assertExists()

            runOnIdle { width = 400.dp }
            waitForIdle()
            assertTrue(onNodeWithText("Other ways to connect").bounds.top > onNode(hasSetTextAction()).bounds.bottom)
            onNode(explained).assertExists()
        }
    }

    @Test
    fun whatWentWrongIsSaidOnceRightUnderTheFields() = show(
        content = { SignIn(SignInMethods(password = true, browser = true), SignInError.WrongCredentials) },
    ) {
        assertEquals(1, onAllNodesWithText("Wrong username or password.").fetchSemanticsNodes().size)
        val said = onNodeWithText("Wrong username or password.").assertIsDisplayed().bounds
        val password = fields().last()
        val signIn = onNode(hasText("Sign in") and hasClickAction()).assertIsDisplayed().bounds
        assertTrue(password.bottom <= said.top && said.bottom <= signIn.top, "password $password, error $said, sign in $signIn")
        // It isn't about the other way in, which comes after it.
        assertTrue(said.bottom <= onNodeWithText("Sign in with browser").top)
    }

    @Test
    fun whatWentWrongWithAnotherWayIsSaidUnderItsRow() {
        var state by mutableStateOf(SignInUiState(methods = SignInMethods(password = true, tailnet = true)))
        val refused = "This tailnet account isn’t allowed."
        show(content = { SignIn(state) }) {
            onNodeWithText("Sign in with your tailnet identity").performScrollTo().performClick()
            runOnIdle { state = state.copy(error = SignInError.Gateway(refused)) }
            waitForIdle()
            assertEquals(1, onAllNodesWithText(refused).fetchSemanticsNodes().size)
            assertTrue(onNodeWithText("Sign in with your tailnet identity").top < onNodeWithText(refused).assertIsDisplayed().top)
        }
    }

    @Test
    fun aSessionTokenFromASetupLinkLeadsWithNothingToType() {
        val token = TextFieldState()
        val methods = SignInMethods(password = true, sessionToken = true)
        show(content = { SignIn(SignInUiState(methods = methods), token = token) }) {
            onNode(hasText("Sign in") and hasClickAction()).assertIsDisplayed()
            runOnIdle { token.setTextAndPlaceCursorAtEnd("fixture-token") }
            waitForIdle()
            onNodeWithText("Sign in with the token").assertIsDisplayed().assertIsEnabled()
            onNode(hasText("Sign in") and hasClickAction()).assertDoesNotExist()
            onNodeWithText("Use a username and password").assertExists()
        }
    }

    @Test
    fun aSessionTokenOneTypesStaysUnderItsRow() {
        val token = TextFieldState()
        val methods = SignInMethods(password = true, sessionToken = true)
        var signedIn = false
        show(content = { SignIn(SignInUiState(methods = methods), token = token, onSignInWithSessionToken = { signedIn = true }) }) {
            onNodeWithText("Use a session token instead").performScrollTo().performClick()
            runOnIdle { token.setTextAndPlaceCursorAtEnd("fixture-token") }
            waitForIdle()
            onNode(hasText("Sign in") and hasClickAction()).assertIsDisplayed()
            onNodeWithText("Use a username and password").assertDoesNotExist()
            onNodeWithText("Sign in with the token").performScrollTo().assertIsEnabled().performClick()
            runOnIdle { assertTrue(signedIn) }
        }
    }

    @Test
    fun whileTheBrowserHasTheSignInThePageOnlyWaits() {
        var cancelled = false
        val waiting = SignInUiState(signingIn = true, waitingForBrowser = true, methods = SignInMethods(password = true, browser = true))
        show(content = { SignIn(waiting, onCancelBrowser = { cancelled = true }, onBatterySettings = {}) }) {
            onNodeWithText("Waiting for the browser…").assertIsDisplayed()
            onNode(hasSetTextAction()).assertDoesNotExist()
            for (gone in listOf("Sign in", "Sign in with browser", "Battery settings")) onNode(hasText(gone) and hasClickAction()).assertDoesNotExist()
            onNodeWithText("Cancel").assertIsDisplayed().performClick()
            runOnIdle { assertTrue(cancelled) }
        }
    }

    @Test
    fun aBatterySettingThatKeepsTheBrowserFromComingBackIsOneTapAway() {
        var opened = false
        val waiting = SignInUiState(signingIn = true, waitingForBrowser = true, batteryRestricted = true, methods = SignInMethods(browser = true))
        show(content = { SignIn(waiting, onBatterySettings = { opened = true }) }) {
            onNodeWithText("Cancel").assertIsDisplayed()
            onNodeWithText("Battery settings").assertIsDisplayed().performClick()
            runOnIdle { assertTrue(opened) }
        }
    }

    @Test
    fun backInTheFirstRunLeadsToWhereTheGatewayWasFound() {
        var back = 0
        show(content = { SignIn(SignInUiState(), onChangeGateway = { back++ }) }) {
            onNodeWithText("Use a different gateway").assertDoesNotExist()
            onNodeWithContentDescription("Back").assertIsDisplayed().performClick()
            runOnIdle { assertEquals(1, back) }
        }
    }

    @Test
    fun aSignInThatRanOutSaysSoAndStillLeadsToAnotherGateway() {
        var changed = 0
        show(content = { SignIn(SignInUiState(), notice = "Your sign-in ran out.", firstRun = false, onChangeGateway = { changed++ }) }) {
            onNodeWithText("Your sign-in ran out.").assertIsDisplayed()
            onNode(hasText("Sign in") and hasClickAction()).assertIsDisplayed()
            onNodeWithText("Use a different gateway").performScrollTo().performClick()
            runOnIdle { assertEquals(1, changed) }
        }
    }

    @Test
    fun aLongHostIsShownToItsEndWhereThePasswordGoes() {
        val host = "hermes.a-rather-long-machine-name.workshop.fixture.example"
        show(Size(320f, 780f), content = { SignIn(SignInMethods(password = true), host = host) }) {
            onNodeWithContentDescription("Gateway $host").assertIsDisplayed()
            assertEveryWordFits(320f)
        }
    }

    /** In the languages with the longest words, on the narrowest phone and on a usual one with large text. */
    @Test
    fun noWordsAreCutOnANarrowScreenOrWithLargeText() {
        val waiting = SignInUiState(signingIn = true, waitingForBrowser = true, batteryRestricted = true)
        val pages = listOf<@Composable () -> Unit>(
            { LunaWelcomeView(onStart = {}, onRestore = {}) },
            { LunaWelcomeView(onStart = {}, onRestore = {}, onScan = {}) },
            { Connect(reachable) },
            { Connect(ConnectUiState(result = ProbeResult.AccessBlocked(url, 302, tokenSent = false))) },
            { SignIn(SignInMethods(password = true, browser = true, sessionToken = true, tailnet = true)) },
            { SignIn(waiting, onBatterySettings = {}) },
            { LunaTryView("Home", onTalk = {}, onChats = {}) },
        )
        for ((width, scale) in listOf(320f to 1f, 360f to 1.3f)) for (language in listOf("de", "fr", "hu")) for (page in pages) {
            show(Size(width, 720f), fontScale = scale, language = language, content = page) { assertEveryWordFits(width) }
        }
    }

    @Test
    fun aRightToLeftScreenKeepsEverythingInTheWindow() {
        show(direction = LayoutDirection.Rtl, content = { LunaWelcomeView(onStart = {}, onRestore = {}) }) {
            onNodeWithText("Connect to Hermes").assertIsDisplayed()
            assertEveryWordFits(360f)
        }
        show(direction = LayoutDirection.Rtl, content = { Connect(reachable) }) { assertEveryWordFits(360f) }
    }

    @Test
    fun manyGatewaysLeaveAddAGatewayInReachOfAShortWindow() {
        val many = listOf(home) + (1..8).map { SavedGateway("http://workshop-$it.example:9119", name = "Workshop $it") }
        show(Size(640f, 360f), content = { Gateways(many) }) {
            val add = onNodeWithText("Add a gateway").assertIsDisplayed().bounds
            assertTrue(add.height >= 44f && add.bottom <= 360f, "Add a gateway is at $add")
        }
    }

    @Test
    fun theGatewayInUseSaysSoAndItsPageHasTheAddressAtHome() = show(
        content = { Gateways(listOf(home, SavedGateway("https://office.example", name = "Office"))) },
    ) {
        onNodeWithText("In use, primary", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithText("Signed out", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithContentDescription("More for Home").performClick()
        onNodeWithText("Address at home").performClick()
        onNodeWithText("is reached at on its own network", substring = true).assertIsDisplayed()
    }

    @Composable
    private fun Gateways(saved: List<SavedGateway>) {
        GatewaysSheet(
            visible = true,
            choices = GatewayChoices(GatewayList(saved, currentUrl = home.url, primaryUrl = home.url), signedIn = setOf(home.url)),
            activeUrl = home.url,
            onDismiss = {},
            onSwitch = {},
            onAdd = {},
            onSetPrimary = {},
            onRename = { _, _ -> },
            onRemove = {},
            onSetClientCert = { _, _ -> },
            onSetSameMachine = { _, _ -> },
        )
    }

    /** Every text on the page, scrolled to or not: laid out inside [width], none of it ellipsized or cut off below. */
    private fun ComposeUiTest.assertEveryWordFits(width: Float) {
        val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(texts.isNotEmpty(), "No text on the page")
        for (node in texts) {
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val layout = layouts.firstOrNull() ?: continue
            val words = layout.layoutInput.text.text
            // A field with nothing typed in it yet.
            if (words.isEmpty()) continue
            // A pixel of a line's own air, as a field's hint loses to rounding, isn't a cut.
            val cut = layout.multiParagraph.height > layout.size.height + 1f || layout.multiParagraph.didExceedMaxLines
            assertFalse(cut || (0 until layout.lineCount).any { layout.isLineEllipsized(it) }, "Cut short: $words")
            val left = node.positionInRoot.x
            assertTrue(left >= -1f && left + node.size.width <= width + 1f, "Off the screen: $words, from $left, ${node.size.width} wide")
        }
    }
}
