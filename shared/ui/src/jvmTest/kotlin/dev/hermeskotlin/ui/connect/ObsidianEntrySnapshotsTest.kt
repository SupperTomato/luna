package dev.hermeskotlin.ui.connect

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.gateway.ConnectLink
import dev.hermeskotlin.core.gateway.GatewayList
import dev.hermeskotlin.core.gateway.GatewayStatus
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.LanGateway
import dev.hermeskotlin.core.gateway.ProbeResult
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.PureBlack
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.ui.GatewayChoices
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.applyAppLanguage
import dev.hermeskotlin.ui.gateways.GatewaysSheetList
import dev.hermeskotlin.ui.luna.LunaOnboardingSnapshotsTest
import dev.hermeskotlin.ui.signin.SignInError
import dev.hermeskotlin.ui.signin.SignInMethods
import dev.hermeskotlin.ui.signin.SignInUiState
import dev.hermeskotlin.ui.signin.SignInView
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * The entry pages drawn to `shared/ui/build/magpie-snapshots/obsidian-entry-*.png` where [LunaOnboardingSnapshotsTest]'s
 * phone doesn't show them: on true black, on small, short and wide windows, with large text and right to left. Invented
 * data only.
 */
class ObsidianEntrySnapshotsTest {
    private val locale = Locale.getDefault()
    private val snapshots = LunaOnboardingSnapshotsTest()

    // Connect's certificate picker reads the app's store on the desktop.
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

    private fun draw(
        name: String,
        scheme: ColorScheme = MoonlightNight,
        width: Int = 360,
        height: Int = 780,
        fontScale: Float = 1f,
        language: String = "en",
        direction: LayoutDirection = LayoutDirection.Ltr,
        content: @Composable () -> Unit,
    ) {
        snapshots.snapshot("obsidian-entry-$name", scheme, width, height, fontScale) {
            ProvideAppLanguage(language) { CompositionLocalProvider(LocalLayoutDirection provides direction) { content() } }
        }
    }

    private val url = GatewayUrl.parse("http://hermes.example:9119")
    private val unreachable = ConnectUiState(result = ProbeResult.Unreachable(url, "Connection refused"))
    private val found = ConnectUiState(
        result = ProbeResult.Reachable(
            url,
            GatewayStatus(version = "0.31.2", authRequired = true, gatewayRunning = true, authProviders = listOf("basic"), profiles = listOf("default", "work")),
        ),
    )

    @Composable
    private fun Welcome() = LunaWelcomeView(onStart = {}, onRestore = {})

    @Composable
    private fun Connect(state: ConnectUiState = ConnectUiState(), adding: Boolean = false, link: ConnectLink? = null, lan: LanSearchUi = LanSearchUi.Idle) {
        ConnectView(
            url = TextFieldState(if (state.result == null) "" else "hermes.example:9119"),
            state = state,
            access = AccessToken(TextFieldState(), TextFieldState(), saved = adding, onForget = {}),
            cert = ClientCert(null, onPick = {}, onClear = {}),
            onTest = {},
            onContinue = {},
            onCancel = if (adding) ({}) else null,
            onImportBackup = if (adding) null else ({}),
            setup = { ConnectSetupHelpers(null, lan, onScanned = {}, onSearch = {}, onPick = {}, scanner = { null }) },
            firstRun = !adding,
            pangolin = PangolinToken(TextFieldState(), TextFieldState(), saved = false, onForget = {}),
            link = link,
        )
    }

    /** [waiting]: the browser has the sign-in, on a phone whose battery setting keeps it from handing it back. */
    @Composable
    private fun SignIn(methods: SignInMethods, error: SignInError? = null, notice: String? = null, firstRun: Boolean = true, waiting: Boolean = false) {
        SignInView(
            host = "hermes.example",
            notice = notice,
            state = SignInUiState(signingIn = waiting, waitingForBrowser = waiting, batteryRestricted = waiting, methods = methods, error = error),
            username = TextFieldState("ada"),
            password = TextFieldState("hunter22"),
            onSignIn = {},
            onSignInWithBrowser = {},
            onCancelBrowser = {},
            onChangeGateway = {},
            onBatterySettings = {},
            sessionToken = TextFieldState(),
            firstRun = firstRun,
        )
    }

    private val everyWay = SignInMethods(password = true, browser = true, sessionToken = true, tailnet = true)

    @Test
    fun onTrueBlack() {
        draw("black-welcome", PureBlack) { Welcome() }
        draw("black-connect", PureBlack, height = 1300) { Connect() }
        draw("black-problem", PureBlack, height = 1500) { Connect(unreachable) }
        draw("black-signin", PureBlack) { SignIn(everyWay, SignInError.WrongCredentials) }
        draw("black-try", PureBlack) { LunaTryView("Home", onTalk = {}, onChats = {}) }
        draw("black-gateways", PureBlack) { Gateways() }
    }

    @Test
    fun whatAFoundGatewayAndASetupLinkSay() {
        for ((mode, scheme) in listOf("night" to MoonlightNight, "dawn" to MoonlightDawn)) {
            draw("found-$mode", scheme, height = 1700) {
                Connect(found, adding = true, link = ConnectLink(url.value, name = "Home server"), lan = LanSearchUi.Found(listOf(LanGateway(url.value, version = "0.31.2", authRequired = true))))
            }
            draw("signin-ways-$mode", scheme) { SignIn(everyWay, SignInError.WrongCredentials) }
            draw("signin-ended-$mode", scheme) {
                SignIn(SignInMethods(password = false, browser = true, tailnet = true), notice = "Your session ended. Sign in again to go on.", firstRun = false)
            }
        }
    }

    @Test
    fun whatStandsInTheWayAndWhatIsWaitedFor() {
        for ((mode, scheme) in listOf("night" to MoonlightNight, "dawn" to MoonlightDawn)) {
            draw("scan-welcome-$mode", scheme) { LunaWelcomeView(onStart = {}, onRestore = {}, onScan = {}) }
            draw("guarded-$mode", scheme, height = 1700) { Connect(ConnectUiState(result = ProbeResult.AccessBlocked(url, 302, tokenSent = false))) }
            draw("certificate-$mode", scheme, height = 1500) { Connect(ConnectUiState(result = ProbeResult.ClientCertRequired(url, "No required SSL certificate was sent"))) }
            draw("waiting-$mode", scheme) { SignIn(SignInMethods(password = true, browser = true), waiting = true) }
        }
    }

    @Test
    fun onSmallAndShortWindows() {
        for ((name, width, height) in listOf(Triple("small", 320, 568), Triple("cover", 340, 350), Triple("side", 780, 360))) {
            draw("$name-welcome", width = width, height = height) { Welcome() }
            draw("$name-signin", width = width, height = height) { SignIn(SignInMethods(password = true, browser = true)) }
            draw("$name-try", width = width, height = height) { LunaTryView("Home", onTalk = {}, onChats = {}) }
        }
    }

    @Test
    fun onAWideWindow() {
        for ((mode, scheme) in listOf("night" to MoonlightNight, "dawn" to MoonlightDawn)) {
            draw("wide-welcome-$mode", scheme, width = 1100, height = 760) { Welcome() }
            draw("wide-connect-$mode", scheme, width = 1100, height = 760) { Connect(found) }
            draw("wide-signin-$mode", scheme, width = 1100, height = 760) { SignIn(SignInMethods(password = true, browser = true)) }
        }
    }

    @Test
    fun withLargeTextAndRightToLeft() {
        draw("large-text-welcome", fontScale = 1.5f, language = "de") { Welcome() }
        draw("large-text-connect", height = 1700, fontScale = 1.5f, language = "de") { Connect(unreachable) }
        draw("rtl-welcome", direction = LayoutDirection.Rtl) { Welcome() }
        draw("rtl-connect", height = 1500, direction = LayoutDirection.Rtl) { Connect(unreachable) }
    }

    @Composable
    private fun Gateways() {
        val home = SavedGateway("http://hermes.example:9119", name = "Home")
        val saved = listOf(home, SavedGateway("https://office.example", name = "Office"), SavedGateway("http://workshop.example:9119"))
        val choices = GatewayChoices(GatewayList(saved, currentUrl = home.url, primaryUrl = home.url), signedIn = setOf(home.url, "https://office.example"))
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Surface(Modifier.padding(8.dp).fillMaxWidth(), elevated = true) {
                Column(Modifier.padding(vertical = 16.dp)) {
                    SheetHeader("Gateways", "Each gateway is its own Hermes, with its own profiles and chats.")
                    GatewaysSheetList(
                        choices, activeUrl = home.url, connectedAt = home.url,
                        onSwitch = {}, onSetPrimary = {}, onRename = {}, onRemove = {}, onClientCert = {}, onSameMachine = {}, onLocalUrl = {},
                    )
                    SheetAction("Add a gateway", Glyphs.Plus, onClick = {})
                }
            }
        }
    }
}
