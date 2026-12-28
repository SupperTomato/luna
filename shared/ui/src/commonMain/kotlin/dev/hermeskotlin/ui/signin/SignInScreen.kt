package dev.hermeskotlin.ui.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatLinks
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.DraftStart
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.Lock
import dev.hermeskotlin.designsystem.icons.Server
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.connect.EntryFieldInset
import dev.hermeskotlin.ui.connect.EntryNews
import dev.hermeskotlin.ui.connect.EntryOpenedForm
import dev.hermeskotlin.ui.connect.EntryPage
import dev.hermeskotlin.ui.connect.EntryProblem
import dev.hermeskotlin.ui.connect.EntryUnderRow
import dev.hermeskotlin.ui.connect.LunaOnbTint
import dev.hermeskotlin.ui.connect.LunaOnboardingGroup
import dev.hermeskotlin.ui.connect.LunaOnboardingRow
import dev.hermeskotlin.ui.connect.LunaTryView
import dev.hermeskotlin.ui.connect.broughtIntoView
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.signin4.Signin4TailnetMissing
import dev.hermeskotlin.ui.signin4.Signin4TailnetRow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SignInScreen(
    gateway: SavedGateway,
    notice: String?,
    onSignedIn: () -> Unit,
    onChangeGateway: () -> Unit,
    viewModel: SignInViewModel = koinViewModel(),
    firstRun: Boolean = false,
    /** Signed in on the [firstRun], before its last page; [onSignedIn] comes when that one is left. */
    onFirstSignIn: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val openBatterySettings = rememberBatterySettingsOpener()

    // One view model serves every gateway's sign-in screen, so it starts over when the gateway changes. A
    // browser sign-in still running goes on across a rotation, and only ever signs its own gateway in.
    LaunchedEffect(gateway.url) { viewModel.load(gateway) }

    // Luna's first run ends on a page of its own once signed in: a first question for Hermes, or a first Talk. Every
    // other sign-in goes straight on.
    var trying by rememberSaveable(gateway.url, firstRun) { mutableStateOf(false) }
    LaunchedEffect(state.signedInUrl) {
        if (state.signedInUrl == gateway.url) {
            viewModel.consumeSignedIn()
            if (firstRun) {
                onFirstSignIn()
                trying = true
            } else onSignedIn()
        }
    }
    if (trying) {
        val koin = getKoin()
        // What one picks waits for the chats to open and starts there (AppViewModel's pending links).
        fun begin(start: (ChatLinks) -> Unit) {
            koin.getOrNull<ChatLinks>()?.let(start)
            onSignedIn()
        }
        LunaTryView(
            gateway.label,
            onTalk = { begin { it.startFreshVoiceChat() } },
            onChats = onSignedIn,
            onAsk = { question -> begin { it.newChat(ComposeDraft(text = question, start = DraftStart.Send)) } },
        )
        return
    }

    SignInView(
        firstRun = firstRun,
        host = gateway.gatewayUrl.host,
        notice = notice,
        state = state,
        username = viewModel.username,
        password = viewModel.password,
        onSignIn = { viewModel.signIn(gateway) },
        onSignInWithBrowser = { viewModel.signInWithBrowser(gateway) { uriHandler.openUri(it) } },
        onCancelBrowser = viewModel::cancelBrowser,
        onChangeGateway = onChangeGateway,
        onBatterySettings = openBatterySettings,
        sessionToken = viewModel.sessionToken,
        onSignInWithSessionToken = { viewModel.signInWithSessionToken(gateway) },
        onSignInWithTailnet = { viewModel.signInWithTailnet(gateway) },
        name = gateway.name?.trim()?.takeIf { it.isNotEmpty() },
        seed = gateway.url,
    )
}

/**
 * Who signs in to a gateway: whose gateway it is, what the likeliest way in asks for ([signInPlan]) and that way's key,
 * lit, at the foot; then the other ways as rows. A sign-in that ran out comes back to the same page, which says so
 * ([notice]) and still has the username. While the browser has the sign-in, the page waits for it and nothing else.
 */
@Composable
internal fun SignInView(
    host: String,
    notice: String?,
    state: SignInUiState,
    username: TextFieldState,
    password: TextFieldState,
    onSignIn: () -> Unit,
    onSignInWithBrowser: () -> Unit,
    onCancelBrowser: () -> Unit,
    onChangeGateway: () -> Unit,
    onBatterySettings: (() -> Unit)? = null,
    /** The session token field, for a gateway that takes one; null leaves the way out. */
    sessionToken: TextFieldState? = null,
    onSignInWithSessionToken: () -> Unit = {},
    /** Luna's first run, whose second step this is: Back goes to the first, where the gateway was found. */
    firstRun: Boolean = false,
    /** Signs in by tailnet identity, for a gateway that lists it (signin4/Signin4TailnetSignIn.kt). */
    onSignInWithTailnet: () -> Unit = {},
    /** What the user calls the gateway, where they named it. */
    name: String? = null,
    /** What the gateway's small world is drawn from: its address, as wherever else it shows. */
    seed: String = host,
) {
    var open by rememberSaveable(host) { mutableStateOf(false) }
    val tokenGiven = rememberTokenGiven(host, sessionToken, hidden = !open)
    val plan = signInPlan(state.methods, takesToken = sessionToken != null, tokenGiven = tokenGiven)

    // The way tried last, for what went wrong to be said where it was tried.
    var tried by rememberSaveable(host) { mutableStateOf<SignInWay?>(null) }
    val problem = state.error?.let { signInErrorText(it) }
    val problemAt = tried?.takeIf { it in plan.others } ?: plan.lead
    fun enter(way: SignInWay) {
        tried = way
        when (way) {
            SignInWay.Password -> onSignIn()
            SignInWay.Browser -> onSignInWithBrowser()
            SignInWay.SessionToken -> onSignInWithSessionToken()
            SignInWay.Tailnet -> onSignInWithTailnet()
        }
    }

    // An empty username or password is said on the page; there's nothing to say about a token but that it's missing.
    fun ready(way: SignInWay) = way != SignInWay.SessionToken || sessionToken?.text?.isNotBlank() == true

    // What a way asks for, the same whether the page leads with it or its row opened it.
    val fields: @Composable (SignInWay, String?) -> Unit = { way, onField ->
        val go: () -> Unit = { if (ready(way)) enter(way) }
        when (way) {
            SignInWay.Password -> PasswordFields(username, password, enabled = !state.signingIn, onField, go)
            SignInWay.SessionToken -> if (sessionToken != null) SessionTokenField(sessionToken, enabled = !state.signingIn, onField, go)
            SignInWay.Browser, SignInWay.Tailnet -> Unit
        }
    }

    val waiting = state.waitingForBrowser
    // Android drops the browser's way back while battery usage is Restricted: say so, and where to change it.
    val batterySettings = onBatterySettings?.takeIf { state.batteryRestricted }
    EntryPage(
        title = stringResource(if (waiting) Res.string.signin_waiting_browser else Res.string.moon_entry_signin_title),
        detail = plan.lead?.takeUnless { waiting }?.let { stringResource(wayHelp(it, tokenGiven)) },
        onBack = when {
            !firstRun -> null
            waiting -> onCancelBrowser
            else -> { { if (!state.signingIn) onChangeGateway() } }
        },
        step = if (firstRun) 2 else null,
        foot = if (waiting) {
            {
                if (batterySettings != null) Button(stringResource(Res.string.signin_battery_settings), onClick = batterySettings, size = ButtonSize.Large)
                Button(stringResource(Res.string.common_cancel), onClick = onCancelBrowser, variant = ButtonVariant.Secondary, size = ButtonSize.Large)
            }
        } else {
            plan.lead?.let { way ->
                {
                    // Whichever way was taken, this key shows that it's under way: it's always in view.
                    Button(
                        text = stringResource(if (state.signingIn) Res.string.signin_signing_in else wayKey(way)),
                        onClick = { enter(way) },
                        size = ButtonSize.Large,
                        enabled = ready(way),
                        loading = state.signingIn,
                    )
                }
            }
        },
        more = {
            if (!waiting) {
                val tailnetMissing = state.methods.tailnetMissing && !state.methods.tailnet
                if (plan.others.isNotEmpty() || tailnetMissing) {
                    LunaOnboardingGroup(stringResource(Res.string.moon_entry_other_ways)) {
                        for (way in plan.others) key(way) {
                            OtherWay(
                                way = way,
                                problem = problem.takeIf { problemAt == way },
                                enabled = !state.signingIn,
                                ready = ready(way),
                                open = open,
                                onOpen = { open = !open },
                                onEnter = { enter(way) },
                                fields = { fields(way, null) },
                            )
                        }
                        if (tailnetMissing) Signin4TailnetMissing()
                    }
                }
                // In the first run, Back at the top is the way to it.
                if (!firstRun) {
                    LunaOnboardingGroup(null) {
                        LunaOnboardingRow(
                            Glyphs.Server,
                            LunaOnbTint.plain,
                            stringResource(Res.string.signin_different_gateway),
                            onClick = onChangeGateway,
                            enabled = !state.signingIn,
                        )
                    }
                }
            }
        },
    ) {
        if (notice != null && !waiting) EntryNews(notice, tone = PhaseTone.NeedsYou)
        val said = problem.takeIf { problemAt == plan.lead }
        Column(Modifier.broughtIntoView(if (waiting) true else said), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            GatewayLine(name, host, seed)
            val lead = plan.lead
            if (waiting) {
                EntryNews(stringResource(Res.string.signin_finish_in_browser), lit = 0.5f, tone = PhaseTone.Working, live = true)
                if (batterySettings != null) EntryNews(stringResource(Res.string.signin_battery_restricted), tone = PhaseTone.NeedsYou)
            } else if (lead != null && (lead.asks || said != null)) {
                Column(Modifier.padding(horizontal = EntryFieldInset), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    fields(lead, said.takeIf { plan.errorOnField })
                    if (said != null && !plan.errorOnField) EntryProblem(said)
                }
            }
        }
    }
}

/** A sentence of help for the way in the page leads with. [tokenGiven]: a setup link has filled in the session token. */
private fun wayHelp(lead: SignInWay, tokenGiven: Boolean): StringResource = when (lead) {
    SignInWay.Password -> Res.string.moon_entry_signin_password
    SignInWay.Browser -> Res.string.moon_entry_signin_browser
    SignInWay.SessionToken -> if (tokenGiven) Res.string.moon_entry_signin_token_given else Res.string.moon_entry_signin_token
    SignInWay.Tailnet -> Res.string.port4_signin4_tailnet_detail
}

/** What the key of a way in says. */
private fun wayKey(way: SignInWay): StringResource = when (way) {
    SignInWay.Password -> Res.string.signin_title
    SignInWay.Browser -> Res.string.signin_with_browser
    SignInWay.SessionToken -> Res.string.port2_connect_token_sign_in
    SignInWay.Tailnet -> Res.string.port4_signin4_tailnet_button
}

/**
 * A way in beside the one the page leads with: a row that signs in at a tap, or one that opens its [fields] with a key
 * of their own under them. What went wrong with it is said right there.
 */
@Composable
private fun OtherWay(
    way: SignInWay,
    problem: String?,
    enabled: Boolean,
    /** What it asks for is filled in far enough to be tried. */
    ready: Boolean,
    open: Boolean,
    onOpen: () -> Unit,
    onEnter: () -> Unit,
    fields: @Composable () -> Unit,
) {
    // What went wrong in the browser is there as the page comes back from waiting for it.
    Column(Modifier.broughtIntoView(problem, atOnce = true)) {
        when (way) {
            SignInWay.Browser -> LunaOnboardingRow(
                Glyphs.Globe,
                LunaOnbTint.connect,
                stringResource(wayKey(way)),
                stringResource(wayHelp(way, tokenGiven = false)),
                onClick = onEnter,
                enabled = enabled,
            )
            SignInWay.Tailnet -> Signin4TailnetRow(enabled, onEnter)
            SignInWay.Password -> LunaOnboardingRow(
                Glyphs.Lock,
                LunaOnbTint.key,
                stringResource(Res.string.moon_entry_use_password),
                onClick = onOpen,
                expanded = open,
                enabled = enabled,
            )
            SignInWay.SessionToken -> LunaOnboardingRow(
                Glyphs.KeyRound,
                LunaOnbTint.key,
                stringResource(Res.string.port2_connect_token_use),
                onClick = onOpen,
                expanded = open,
                enabled = enabled,
            )
        }
        if (!way.asks) {
            if (problem != null) EntryProblem(problem, EntryUnderRow)
        } else if (open) {
            Column(EntryOpenedForm, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                fields()
                if (problem != null) EntryProblem(problem)
                Button(
                    text = stringResource(wayKey(way)),
                    onClick = onEnter,
                    variant = ButtonVariant.Secondary,
                    enabled = enabled && ready,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** The dashboard's username and password, one under the other. What went wrong is said [onField] where nothing else could have failed. */
@Composable
private fun PasswordFields(username: TextFieldState, password: TextFieldState, enabled: Boolean, onField: String?, onGo: () -> Unit) {
    // With a keyboard, they open ready for the username to be typed.
    val usernameFocus = remember { FocusRequester() }
    if (isDesktop) LaunchedEffect(Unit) { usernameFocus.requestFocus() }
    TextField(
        state = username,
        focusRequester = usernameFocus,
        label = stringResource(Res.string.signin_username),
        enabled = enabled,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
    )
    TextField(
        state = password,
        label = stringResource(Res.string.signin_password),
        password = true,
        enabled = enabled,
        error = onField,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        onKeyboardAction = { onGo() },
    )
}

/**
 * The gateway being signed in to: the small world it has everywhere, what the user calls it, and its host in code type.
 * Plain words, since there's nothing to press. A long host wraps rather than losing its end, which is the part that says
 * whose it is, and this is where the password goes. The page can open without a fresh check (a sign-in that ran out), so
 * it doesn't claim the gateway answered.
 */
@Composable
private fun GatewayLine(name: String?, host: String, seed: String) {
    val spoken = listOfNotNull(stringResource(Res.string.signin_gateway_chip, host), name).joinToString()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = LunaRowInset).semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(seed, size = LunaMarkColumn)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (name != null) Text(name, style = lunaRowWords, color = Theme[colors][textColor])
            Text(host, style = Theme[typography][code], color = Theme[colors][if (name != null) textTertiary else textColor])
        }
    }
}

/** Why the sign-in didn't work, in the app's language; the gateway's and the network's own words as they came. */
@Composable
internal fun signInErrorText(error: SignInError): String = when (error) {
    SignInError.MissingFields -> stringResource(Res.string.signin_error_missing)
    SignInError.WrongCredentials -> stringResource(Res.string.signin_error_wrong)
    SignInError.Rejected -> stringResource(Res.string.signin_error_rejected)
    SignInError.RateLimited -> stringResource(Res.string.signin_error_rate_limited)
    is SignInError.Unreachable -> stringResource(Res.string.signin_error_unreachable, error.message)
    is SignInError.Gateway -> error.message
}
