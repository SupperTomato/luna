package dev.hermeskotlin.ui.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.ConnectLink
import dev.hermeskotlin.core.gateway.ConnectLinkInbox
import dev.hermeskotlin.core.gateway.GatewayStatus
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.InvalidGatewayUrlException
import dev.hermeskotlin.core.gateway.ProbeResult
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.gateway.StageResult
import dev.hermeskotlin.core.gateway.serverOnlyResults
import dev.hermeskotlin.core.gateway.toStageResult
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.CircleHelp
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.ShieldAlert
import dev.hermeskotlin.designsystem.icons.ShieldCheck
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.apiserver.ApiServerConnectSection
import dev.hermeskotlin.ui.apiserver.ApiServerOverlay
import dev.hermeskotlin.ui.backup.BackupPages
import dev.hermeskotlin.ui.backup.BackupViewModel
import dev.hermeskotlin.ui.backup.rememberBackupFilePicker
import dev.hermeskotlin.ui.components.rememberClientCertPicker
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.reach.ReachLocalNetworkPrompt
import dev.hermeskotlin.ui.reach.ReachProbeHelp
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.signin4.Signin4PairFromPhone
import dev.hermeskotlin.ui.signin4.Signin4ProxyLoginFields
import dev.hermeskotlin.ui.signin4.Signin4ProxyLoginRow
import dev.hermeskotlin.ui.signin4.rememberSignin4ProxyLogin
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun ConnectScreen(
    onContinue: (SavedGateway) -> Unit,
    /** Back to the gateway in use, when one is saved (adding another). */
    onCancel: (() -> Unit)? = null,
    /** A backup was restored here: its gateways are saved now, signed out. */
    onBackupRestored: () -> Unit = {},
    viewModel: ConnectViewModel = koinViewModel(),
    backup: BackupViewModel = koinViewModel(),
    firstRun: LunaFirstRun,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accessSaved by viewModel.accessSaved.collectAsStateWithLifecycle()
    val pangolinSaved by viewModel.pangolinSaved.collectAsStateWithLifecycle()
    val certAlias by viewModel.certAlias.collectAsStateWithLifecycle()
    val fromLink by viewModel.fromLink.collectAsStateWithLifecycle()
    val lan by viewModel.lan.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        snapshotFlow { viewModel.url.text.toString() }.drop(1).collect { viewModel.onUrlEdited() }
    }
    // A setup link opened from outside while this screen is up, or that brought the app here (ConnectLink.kt).
    LaunchedEffect(viewModel) {
        ConnectLinkInbox.pending.collect { link ->
            if (link != null) ConnectLinkInbox.take()?.let {
                firstRun.clear()
                viewModel.applyLink(it)
            }
        }
    }

    // No gateway is in use here, so a backup page left open for one closes.
    LaunchedEffect(backup) { backup.bind(null) }
    val importBackup = rememberBackupFilePicker(onPicked = backup::openFile, onError = backup::openFailed)

    // A fresh start (nothing saved, so nothing to go back to) opens on the welcome; a setup link skips it.
    var welcomed by rememberSaveable { mutableStateOf(onCancel != null || firstRun.started) }
    LaunchedEffect(fromLink) { if (fromLink != null) welcomed = true }
    val start = {
        firstRun.start()
        welcomed = true
    }
    // Back on the first run's Connect step goes back to the welcome it came from; without this the system's Back closed
    // the app (seen on a Galaxy S23). Sheets and pages opened above it register later, so their own Back still wins. A
    // setup link from outside has no welcome behind it, a code scanned here has.
    val toWelcome = {
        firstRun.clear()
        welcomed = false
    }
    val cameFromWelcome = onCancel == null && (fromLink == null || firstRun.started)
    PlatformBackHandler(enabled = welcomed && cameFromWelcome, onBack = toWelcome)

    // Whether the code scanned last led nowhere, which is said where it was scanned.
    var misread by rememberSaveable { mutableStateOf(false) }
    val scanned = { text: String ->
        misread = ConnectLink.parse(text) == null
        viewModel.scanned(text)
    }
    val scope = rememberCoroutineScope()
    fun scanFromWelcome(scan: suspend () -> String?) {
        scope.launch {
            val text = scan() ?: return@launch
            start()
            scanned(text)
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (!welcomed) {
            LunaWelcomeView(
                onStart = start,
                onRestore = importBackup,
                onScan = ConnectQrScanners.scanner?.let { scan -> { scanFromWelcome(scan) } },
            )
        } else ConnectView(
            firstRun = onCancel == null && firstRun.started,
            url = viewModel.url,
            state = state,
            access = remember(viewModel, accessSaved) {
                AccessToken(viewModel.accessClientId, viewModel.accessClientSecret, accessSaved, viewModel::forgetAccessToken)
            },
            cert = remember(viewModel, certAlias) {
                ClientCert(certAlias, viewModel::pickClientCert, viewModel::clearClientCert)
            },
            pangolin = remember(viewModel, pangolinSaved) {
                PangolinToken(viewModel.pangolinAccessTokenId, viewModel.pangolinAccessTokenSecret, pangolinSaved, viewModel::forgetPangolinAccessToken)
            },
            onTest = viewModel::testConnection,
            onContinue = {
                // A setup link's own-network address and name come along with its address.
                val link = fromLink?.takeIf { link -> link.url == it.url.value }
                firstRun.continueTo(it.url.value, eligible = onCancel == null && !viewModel.hasSavedGateways())
                onContinue(SavedGateway(it.url.value, provider = PASSWORD_PROVIDER, clientCertAlias = certAlias, localUrl = link?.localUrl, name = link?.name))
            },
            onCancel = onCancel,
            onBack = onCancel ?: toWelcome.takeIf { cameFromWelcome },
            // A fresh install can't open Settings yet, so its Import is here; adding a gateway, Settings has it.
            onImportBackup = importBackup.takeIf { onCancel == null },
            others = { ApiServerConnectSection() },
            setup = {
                // The page names the link by the address it filled, so the other ways don't again.
                ConnectSetupHelpers(null, lan, scanned, viewModel::searchLan, viewModel::pickLan, misread = misread) {
                    // The desktop: signed in from the phone by a QR code (signin4/Signin4PairFromPhone.kt).
                    Signin4PairFromPhone(onContinue)
                }
            },
            link = fromLink,
        )
        BackupPages(backup, pushAvailable = koinInject<PushSetup>().available, onRestored = onBackupRestored)
        // endpoints4: an API server's page, opened from its row above (apiserver/ApiServerHost.kt).
        ApiServerOverlay(reopen = onCancel == null)
    }
}

/** The Cloudflare Access service token fields, and whether one is saved for this address already. */
internal class AccessToken(
    val clientId: TextFieldState,
    val clientSecret: TextFieldState,
    val saved: Boolean,
    val onForget: () -> Unit,
)

/** The client certificate picked for the address typed, shown by its system-store alias. */
internal class ClientCert(
    val alias: String?,
    val onPick: (String) -> Unit,
    val onClear: () -> Unit,
)

/**
 * Where Hermes is: its address, and at the foot the one key that checks it and, once Hermes answers with a sign-in the
 * app can use, goes on to it. What the check ran into is said right under the address with what puts it right, and the
 * key becomes that where it can. Then what else helps: the other ways to connect, what a gateway is and which address to
 * use, and the fields for an address that something guards.
 */
@Composable
internal fun ConnectView(
    url: TextFieldState,
    state: ConnectUiState,
    access: AccessToken,
    cert: ClientCert,
    onTest: () -> Unit,
    onContinue: (ProbeResult.Reachable) -> Unit,
    /** Back to the gateway in use, when this adds another. */
    onCancel: (() -> Unit)?,
    /** Restores settings and gateways from a backup file; null where Settings offers it. */
    onImportBackup: (() -> Unit)? = null,
    /** The other ways to an address: Scan a QR code and Search this network (ConnectSetup.kt). */
    setup: (@Composable () -> Unit)? = null,
    /** Luna's first run, whose first step this is. */
    firstRun: Boolean = false,
    /** The Pangolin access token fields (ConnectPangolin.kt); null leaves its row out. */
    pangolin: PangolinToken? = null,
    /** Other ways to connect, under the help: Hermes's API server (apiserver/ApiServerHost.kt). */
    others: (@Composable () -> Unit)? = null,
    /** The setup link that filled the address, said before the way on: whose gateway it is wants checking first. */
    link: ConnectLink? = null,
    /** Where the page's Back leads; null where there's nothing behind it. */
    onBack: (() -> Unit)? = onCancel,
) {
    val address = url.text.toString()
    val parsed = GatewayUrl.parseOrNull(address)
    // A certificate is picked for a host: typing a path or fixing a typo elsewhere keeps the picker (and an import
    // under way), and a pick that finishes after the host changed isn't applied to the new one.
    val host = parsed?.takeIf { !isDesktop || it.value.startsWith("https://") }?.host
    val port = parsed?.port ?: -1
    val currentTarget by rememberUpdatedState(host to port)
    val picker = key(host, port) {
        rememberClientCertPicker(host, port, onPicked = { alias ->
            if (alias != null && currentTarget == (host to port)) cert.onPick(alias)
        })
    }

    // The address as it was when tested: Enter again on it, unchanged, goes on to sign in.
    var testedAs by remember { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val test = {
        testedAs = url.text.toString()
        // Out of the way of what the check finds.
        keyboard?.hide()
        onTest()
    }
    val proxy = rememberSignin4ProxyLogin(address, onKept = test)
    val found = rememberFound(address, state)
    val step = findStep(state, canPick = picker.available && cert.alias == null, canKeep = proxy?.ready == true)
    val scope = rememberCoroutineScope()

    EntryPage(
        title = stringResource(
            when {
                link != null -> Res.string.moon_entry_link_title
                onCancel != null -> Res.string.connect_add_gateway
                else -> Res.string.moon_entry_find_title
            },
        ),
        detail = when {
            // The link says for itself where the address came from.
            link != null -> null
            onCancel != null -> stringResource(Res.string.connect_add_gateway_detail)
            else -> stringResource(Res.string.moon_entry_find_detail)
        },
        onBack = onBack,
        step = if (firstRun) 1 else null,
        foot = {
            // Where a certificate has to be looked at first, the lit key is the one that trusts it.
            FindKey(step, lit = found !is ProbeResult.Untrusted) {
                when (step) {
                    FindStep.Checking -> Unit
                    FindStep.Check, FindStep.CheckAgain -> test()
                    is FindStep.SignIn -> onContinue(step.at)
                    is FindStep.AllowNetwork -> scope.launch { if (ReachLocalNetworkPrompt.ensure(step.host)) test() }
                    FindStep.PickCertificate -> picker.pick()
                    FindStep.KeepProxyLogin -> proxy?.keep()
                }
            }
        },
        more = {
            setup?.invoke()
            HelpGroup()

            // What stands in front of some gateways, apart from the help most people want. The one the check ran into
            // has its fields under the address instead.
            LunaOnboardingGroup(stringResource(Res.string.obsidian_entry_protected)) {
                if (found !is ProbeResult.AccessBlocked) AccessTokenRow(access, state.accessError, test)
                if (proxy != null && found !is ProbeResult.ProxyLoginRequired) Signin4ProxyLoginRow(proxy)
                if (pangolin != null && found !is ProbeResult.PangolinAccessBlocked) ConnectPangolinRow(pangolin, found, state.pangolinError, test)
                if (picker.available && found !is ProbeResult.ClientCertRequired) ClientCertRow(cert, onPick = picker::pick)
            }

            others?.invoke()

            if (onImportBackup != null) {
                LunaOnboardingGroup(null) {
                    LunaOnboardingRow(
                        Glyphs.Download,
                        LunaOnbTint.plain,
                        stringResource(Res.string.luna_onb_welcome_restore),
                        stringResource(Res.string.moon_entry_restore_detail),
                        onClick = onImportBackup,
                    )
                }
            }
        },
    ) {
        // Whose gateway it is comes before anything that answers there.
        if (link != null) ConnectLinkNote(link)

        // With a keyboard, the page opens ready for the address to be typed.
        val urlFocus = remember { FocusRequester() }
        if (isDesktop) LaunchedEffect(Unit) { urlFocus.requestFocus() }
        Column(Modifier.broughtIntoView(state.result ?: state.urlError), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            EntryAddressField(
                state = url,
                label = stringResource(Res.string.connect_address),
                placeholder = "100.64.0.1:9119",
                error = state.urlError?.let { urlErrorText(it) },
                focusRequester = urlFocus,
                onGo = { if (isDesktop && step is FindStep.SignIn && url.text.toString() == testedAs) onContinue(step.at) else test() },
                modifier = Modifier.padding(horizontal = EntryFieldInset),
            )
            if (found is ProbeResult.Reachable) {
                Reached(found)
            } else if (found != null) {
                Trouble(found, canPick = picker.available) {
                    val form = Modifier.padding(horizontal = EntryFieldInset)
                    when (found) {
                        is ProbeResult.AccessBlocked -> AccessTokenFields(access, state.accessError, test, form, explained = false)
                        is ProbeResult.ProxyLoginRequired -> if (proxy != null) Signin4ProxyLoginFields(proxy, found, form)
                        is ProbeResult.PangolinAccessBlocked -> if (pangolin != null) PangolinTokenFields(pangolin, state.pangolinError, test, form, explained = false)
                        is ProbeResult.ClientCertRequired -> if (cert.alias != null) ClientCertPicked(cert, cert.alias, form)
                        is ProbeResult.Unreachable -> StartCommand()
                        // The certificate to look at and trust, on a card of its own (reach/ReachHooks.kt).
                        is ProbeResult.Untrusted -> ReachProbeHelp(found, onRetest = test)
                        else -> Unit
                    }
                }
            }
        }
    }
}

/**
 * What the last check found, and still finds while the same address is checked again: what went wrong, and the fields
 * being filled in to put it right, keep their places until there's something else to say.
 */
@Composable
private fun rememberFound(address: String, state: ConnectUiState): ProbeResult? {
    val last = remember(address) { arrayOfNulls<ProbeResult>(1) }
    val again = state.testing || state.accessError != null || state.pangolinError != null
    val found = state.result ?: last[0]?.takeIf { again && it !is ProbeResult.Reachable }
    SideEffect { last[0] = found }
    return found
}

/** What the page's key does next: the likeliest way on from where the last check left things. */
internal sealed interface FindStep {
    data object Check : FindStep
    data object Checking : FindStep
    data object CheckAgain : FindStep

    /** Hermes answers [at] the address and has a sign-in the app can use. */
    data class SignIn(val at: ProbeResult.Reachable) : FindStep

    /** Android asks before the app may reach [host] on the local network. */
    data class AllowNetwork(val host: String) : FindStep
    data object PickCertificate : FindStep
    data object KeepProxyLogin : FindStep
}

/**
 * The [FindStep] for [state]. [canPick]: a certificate can be picked here and none is yet. [canKeep]: a proxy's login is
 * typed in, ready to be kept and tried.
 */
internal fun findStep(state: ConnectUiState, canPick: Boolean, canKeep: Boolean): FindStep {
    if (state.testing) return FindStep.Checking
    return when (val result = state.result) {
        null -> FindStep.Check
        is ProbeResult.Reachable -> if (result.status.authRequired && result.canSignIn) FindStep.SignIn(result) else FindStep.CheckAgain
        is ProbeResult.LocalNetworkBlocked -> FindStep.AllowNetwork(result.url.host)
        is ProbeResult.ClientCertRequired -> if (canPick) FindStep.PickCertificate else FindStep.CheckAgain
        is ProbeResult.ProxyLoginRequired -> if (canKeep) FindStep.KeepProxyLogin else FindStep.CheckAgain
        else -> FindStep.CheckAgain
    }
}

/** The key at the page's foot, in the words of its [step]; only a soft one where another key on the page is [lit]. */
@Composable
private fun FindKey(step: FindStep, lit: Boolean, onClick: () -> Unit) {
    Button(
        text = stringResource(
            when (step) {
                FindStep.Check -> Res.string.luna_onb_check
                FindStep.Checking -> Res.string.luna_onb_checking
                FindStep.CheckAgain -> Res.string.luna_onb_check_again
                is FindStep.SignIn -> Res.string.connect_continue
                is FindStep.AllowNetwork -> Res.string.reach_allow_local_network
                FindStep.PickCertificate -> Res.string.connect_pick_cert
                FindStep.KeepProxyLogin -> Res.string.port4_signin4_proxy_save
            },
        ),
        onClick = onClick,
        variant = if (lit) ButtonVariant.Primary else ButtonVariant.Secondary,
        size = ButtonSize.Large,
        enabled = step != FindStep.Checking,
        loading = step == FindStep.Checking,
        accessibleLabel = when (step) {
            FindStep.Checking -> stringResource(Res.string.connect_testing_connection)
            FindStep.Check, FindStep.CheckAgain -> stringResource(Res.string.connect_test_connection)
            else -> null
        },
    )
}

/**
 * Hermes answered: the small world it has from here on, what it says of itself with a check (its world may be a red one),
 * and what stands in the way of signing in or is worth knowing before.
 */
@Composable
private fun Reached(found: ProbeResult.Reachable) {
    val status = found.status
    LunaStack(spacing = 14.dp) {
        Box(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            EntryRow(
                title = status.displayVersion?.let { stringResource(Res.string.connect_reachable_version, it) } ?: stringResource(Res.string.connect_reachable),
                detail = AnnotatedString(saysOfItself(status)),
                trailing = { UnstyledIcon(Glyphs.Check, contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(20.dp)) },
            ) { World(found.url.value, size = LunaMarkColumn) }
        }
        // An older Hermes still connects, but parts of the app won't work on it.
        if (found.unsupportedVersion) EntryNews(stringResource(Res.string.hermes_unsupported_version), tone = PhaseTone.NeedsYou)
        if (!found.canSignIn) {
            EntryNews(stringResource(Res.string.connect_no_sign_in), stringResource(Res.string.connect_no_sign_in_detail), tone = PhaseTone.NeedsYou)
        } else if (!status.authRequired) {
            EntryNews(stringResource(Res.string.connect_auth_off), stringResource(Res.string.connect_auth_off_detail), tone = PhaseTone.NeedsYou)
        }
        if (found.url.isExposed) LunaOnboardingNotice(Glyphs.ShieldAlert, Theme[colors][danger], stringResource(Res.string.connect_exposed))
    }
}

/** What an answering Hermes said, as sentences: whether its agent runs, how it lets one in, and its profiles. */
@Composable
private fun saysOfItself(status: GatewayStatus): String = listOfNotNull(
    stringResource(if (status.gatewayRunning) Res.string.moon_entry_agent_on else Res.string.moon_entry_agent_off),
    when {
        // Said under it, with what to do about it.
        !status.authRequired -> null
        status.supportsPasswordLogin && status.supportsNativeSignIn -> stringResource(Res.string.moon_entry_takes_both)
        status.supportsPasswordLogin -> stringResource(Res.string.moon_entry_takes_password)
        status.supportsNativeSignIn -> stringResource(Res.string.moon_entry_takes_browser)
        status.supportsSessionToken -> stringResource(Res.string.moon_entry_takes_token)
        else -> null
    },
    status.profiles.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.moon_entry_profiles, it.joinToString()) },
).joinToString(" ")

/**
 * What went wrong on the way to Hermes, in plain words with what puts it right: a sentence, and under it the [fields] of
 * whatever stands in front of it, or a command to run. The check's own report is folded behind them. [canPick]: this
 * build of the app can show a server a certificate.
 */
@Composable
private fun Trouble(found: ProbeResult, canPick: Boolean, fields: @Composable () -> Unit) {
    Column {
        LunaStack(spacing = 16.dp) {
            EntryNews(troubleWords(found), troubleFix(found, canPick), tone = PhaseTone.NeedsYou, live = true)
            fields()
        }
        var open by rememberSaveable { mutableStateOf(false) }
        EntryFold(stringResource(Res.string.luna_onb_problem), open, onToggle = { open = !open })
        // Down the stages, with the reason as it came on the first. What to do about it is said above.
        if (open) ConnectionChecklist(found.serverOnlyResults(), running = false, Modifier.padding(horizontal = LunaRowInset), fixes = false)
    }
}

/** What went wrong, as one would say it. */
@Composable
private fun troubleWords(found: ProbeResult): String = when (found) {
    is ProbeResult.Reachable -> stringResource(Res.string.connect_reachable)
    is ProbeResult.Unreachable -> stringResource(Res.string.moon_entry_problem_silent)
    is ProbeResult.NotHermes -> stringResource(Res.string.moon_entry_problem_other)
    is ProbeResult.AccessBlocked -> stringResource(if (found.tokenSent) Res.string.moon_entry_problem_access_refused else Res.string.moon_entry_problem_access)
    // Whose login was turned down, if one was, is said over the fields.
    is ProbeResult.ProxyLoginRequired -> if (found.realm.isNotBlank()) {
        stringResource(Res.string.port4_signin4_proxy_asks_realm, found.realm)
    } else {
        stringResource(Res.string.port4_signin4_proxy_asks)
    }
    is ProbeResult.PangolinAccessBlocked -> stringResource(Res.string.moon_entry_problem_pangolin)
    is ProbeResult.ClientCertRequired -> stringResource(Res.string.moon_entry_problem_certificate)
    is ProbeResult.LocalNetworkBlocked -> stringResource(Res.string.moon_entry_problem_network)
    is ProbeResult.Untrusted -> stringResource(if (found.changed) Res.string.moon_entry_problem_changed else Res.string.moon_entry_problem_untrusted)
}

/** What to do about it, by the kind of address and what answered there; null where the fields under it are all there is to do. */
@Composable
private fun troubleFix(found: ProbeResult, canPick: Boolean): String? = when {
    found is ProbeResult.ProxyLoginRequired -> null
    found is ProbeResult.AccessBlocked && !found.tokenSent -> stringResource(Res.string.moon_entry_fix_access)
    found is ProbeResult.ClientCertRequired && canPick -> stringResource(Res.string.moon_entry_fix_certificate)
    else -> (found.toStageResult() as? StageResult.Failed)?.let { checkNoteText(it.fix) }
}

/** What starts Hermes's dashboard, for an address nothing answers at: often it just isn't running yet. */
@Composable
private fun StartCommand() {
    Column(Modifier.padding(horizontal = LunaRowInset), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EntryHint(stringResource(Res.string.connect_start_dashboard))
        EntryCommand(DASHBOARD_COMMAND)
    }
}

/** What a gateway is and how one starts it, and which address to type for it. */
@Composable
private fun HelpGroup() {
    LunaOnboardingGroup(stringResource(Res.string.luna_onb_help)) {
        var whatOpen by rememberSaveable { mutableStateOf(false) }
        LunaOnboardingRow(Glyphs.CircleHelp, LunaOnbTint.plain, stringResource(Res.string.luna_onb_what_gateway), onClick = { whatOpen = !whatOpen }, expanded = whatOpen)
        if (whatOpen) {
            LunaOnboardingOpened {
                EntryHint(stringResource(Res.string.luna_onb_what_gateway_detail))
                EntryCommand(DASHBOARD_COMMAND)
            }
        }
        var guideOpen by rememberSaveable { mutableStateOf(false) }
        LunaOnboardingRow(Glyphs.Globe, LunaOnbTint.plain, stringResource(Res.string.connect_which_address), onClick = { guideOpen = !guideOpen }, expanded = guideOpen)
        if (guideOpen) LunaOnboardingOpened { AddressGuide() }
    }
}

/** Why the address typed isn't one. */
@Composable
internal fun urlErrorText(error: InvalidGatewayUrlException): String = when (error.problem) {
    InvalidGatewayUrlException.Problem.Required -> stringResource(Res.string.connect_url_required)
    InvalidGatewayUrlException.Problem.Scheme -> stringResource(Res.string.connect_url_scheme, error.detail)
    InvalidGatewayUrlException.Problem.Invalid -> stringResource(Res.string.connect_url_invalid, error.detail)
    InvalidGatewayUrlException.Problem.NoHost -> stringResource(Res.string.connect_url_no_host)
}

/** The bundled username/password provider (`auth_providers` entry). */
private const val PASSWORD_PROVIDER = "basic"

/** "Behind Cloudflare Access?", opened by itself when the token typed is half filled or one is saved for the address. */
@Composable
private fun AccessTokenRow(access: AccessToken, error: AccessTokenProblem?, onTest: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(error, access.saved) { if (error != null || access.saved) open = true }
    LunaOnboardingRow(Glyphs.KeyRound, LunaOnbTint.key, stringResource(Res.string.connect_behind_access), onClick = { open = !open }, expanded = open)
    if (open) AccessTokenFields(access, error, onTest, EntryOpenedForm)
}

@Composable
private fun accessErrorText(problem: AccessTokenProblem): String = when (problem) {
    AccessTokenProblem.HalfFilled -> stringResource(Res.string.connect_access_half_filled)
}

/**
 * A Cloudflare Access service token, sent with every request to this gateway's address. [explained]: with the sentence
 * that says where one comes from, which the page leaves out where it has just said so.
 */
@Composable
private fun AccessTokenFields(
    access: AccessToken,
    error: AccessTokenProblem?,
    onTest: () -> Unit,
    modifier: Modifier = Modifier,
    explained: Boolean = true,
) {
    Column(modifier.broughtIntoView(error), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (explained) EntryHint(stringResource(Res.string.connect_access_hint))
        if (access.saved) {
            EntrySaved(
                stringResource(Res.string.connect_access_saved),
                forget = stringResource(Res.string.connect_forget),
                onForget = access.onForget,
                hint = stringResource(Res.string.connect_access_keep),
            )
        }
        TextField(
            state = access.clientId,
            label = stringResource(Res.string.connect_client_id),
            placeholder = "….access",
            error = error?.let { accessErrorText(it) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
        )
        TextField(
            state = access.clientSecret,
            label = stringResource(Res.string.connect_client_secret),
            password = true,
            supportingText = stringResource(if (isDesktop) Res.string.connect_client_secret_detail_desktop else Res.string.connect_client_secret_detail),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            onKeyboardAction = { onTest() },
        )
    }
}

/** "Need a client certificate?", for whoever knows of it before the check runs into it: the one picked, or the key to pick one. */
@Composable
private fun ClientCertRow(cert: ClientCert, onPick: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    LunaOnboardingRow(Glyphs.ShieldCheck, LunaOnbTint.key, stringResource(Res.string.connect_need_cert), onClick = { open = !open }, expanded = open)
    if (!open) return
    Column(EntryOpenedForm, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        EntryHint(stringResource(Res.string.connect_cert_hint))
        if (cert.alias != null) {
            ClientCertPicked(cert, cert.alias)
        } else {
            Button(
                text = stringResource(Res.string.connect_pick_cert),
                onClick = onPick,
                variant = ButtonVariant.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The certificate picked for the address, by its [alias], and the key to let it go. */
@Composable
private fun ClientCertPicked(cert: ClientCert, alias: String, modifier: Modifier = Modifier) {
    EntrySaved(
        alias,
        forget = stringResource(if (isDesktop) Res.string.client_cert_clear_selection else Res.string.connect_forget),
        onForget = cert.onClear,
        modifier = modifier,
        hint = stringResource(if (isDesktop) Res.string.connect_cert_kept_desktop else Res.string.connect_cert_kept),
    )
}
