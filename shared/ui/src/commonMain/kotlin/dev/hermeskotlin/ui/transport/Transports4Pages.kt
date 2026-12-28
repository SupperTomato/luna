package dev.hermeskotlin.ui.transport

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Activity
import dev.hermeskotlin.designsystem.icons.ClipboardPaste
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Fingerprint
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.designsystem.icons.LogOut
import dev.hermeskotlin.designsystem.icons.Network
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Route
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.reach.ReachGatewaySettings
import dev.hermeskotlin.core.reach.ReachStore
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.transport.RelayRefusal
import dev.hermeskotlin.core.transport.SshKeyException
import dev.hermeskotlin.core.transport.SshKeyProblem
import dev.hermeskotlin.core.transport.TailnetPeer
import dev.hermeskotlin.core.transport.TailnetPhase
import dev.hermeskotlin.core.transport.TailnetPing
import dev.hermeskotlin.core.transport.TransportCheck
import dev.hermeskotlin.core.transport.TransportChoice
import dev.hermeskotlin.core.transport.TransportKind
import dev.hermeskotlin.core.transport.TransportRelay
import dev.hermeskotlin.core.transport.TransportSsh
import dev.hermeskotlin.core.transport.TransportUse
import dev.hermeskotlin.core.transport.Transports4Api
import dev.hermeskotlin.core.transport.transportIsTailnetHost
import dev.hermeskotlin.core.transport.transportParseTarget
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.bedside.bedsideTime
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.NavRow
import dev.hermeskotlin.ui.settings.Section
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The pages of ways in, drawn over the app ([Transports4Overlay]). */
sealed interface TransportPage {
    /** How [gateway] (its saved address) is reached: straight, over SSH, or through the relay. */
    data class Gateway(val gateway: String) : TransportPage

    /** This phone's built-in tailnet node. */
    data object Tailnet : TransportPage

    /** A shell on [gateway]'s SSH host. */
    data class Terminal(val gateway: String) : TransportPage
}

object TransportPages {
    private val _open = MutableStateFlow<TransportPage?>(null)
    val open: StateFlow<TransportPage?> = _open.asStateFlow()

    fun show(page: TransportPage) {
        _open.value = page
    }

    fun close() {
        _open.value = null
    }
}

/** What the pages need from the app; all null in tests that draw screens without it. */
internal class Transports4Deps(
    val api: Transports4Api?,
    val store: ReachStore?,
    val gateways: GatewayRepository?,
    val settings: SettingsStore?,
)

@Composable
internal fun rememberTransports4Deps(): Transports4Deps = remember {
    val koin = runCatching { KoinPlatform.getKoinOrNull() }.getOrNull()
    Transports4Deps(
        api = runCatching { koin?.getOrNull<Transports4Api>() }.getOrNull(),
        store = runCatching { koin?.getOrNull<ReachStore>() }.getOrNull(),
        gateways = runCatching { koin?.getOrNull<GatewayRepository>() }.getOrNull(),
        settings = runCatching { koin?.getOrNull<SettingsStore>() }.getOrNull(),
    )
}

/** Drawn once over the app (reach/ReachOverlay.kt): whichever page of ways in is open. */
@Composable
fun Transports4Overlay() {
    val page by TransportPages.open.collectAsState()
    AnimatedVisibility(page != null, enter = fadeIn(), exit = fadeOut()) {
        val shown = page ?: return@AnimatedVisibility
        PlatformBackHandler(enabled = true) { TransportPages.close() }
        when (shown) {
            is TransportPage.Gateway -> TransportGatewayPage(shown.gateway)
            TransportPage.Tailnet -> TailnetNodePage()
            is TransportPage.Terminal -> SshTerminalPage(shown.gateway)
        }
    }
}

/** How the gateway saved at [address] is set to be reached; null where this build knows no way but the straight one. */
@Composable
internal fun savedTransport(address: String): TransportChoice? {
    val deps = rememberTransports4Deps()
    if (deps.api == null) return null
    val all by (deps.store?.all ?: remember { MutableStateFlow(emptyMap<String, ReachGatewaySettings>()) }).collectAsState()
    LaunchedEffect(deps.store, address) { deps.store?.get(address) }
    return all?.get(address)?.transport ?: TransportChoice()
}

/** Settings, under the gateway's connection: its ways in, its SSH terminal, and the phone's tailnet node. */
@Composable
fun Transports4SettingsSection(gateway: SavedGateway?) {
    val deps = rememberTransports4Deps()
    val api = deps.api ?: return
    val all by (deps.store?.all ?: remember { MutableStateFlow(emptyMap<String, ReachGatewaySettings>()) }).collectAsState()
    val choice = gateway?.let { all?.get(it.url)?.transport } ?: TransportChoice()
    val tailnet = api.tailnet
    val node by tailnet.status.collectAsState()
    val tailnetShown = !isDesktop && tailnet.available
    if (gateway == null && !tailnetShown) return
    Section(stringResource(Res.string.t4_section)) {
        if (gateway != null) {
            NavRow(
                stringResource(Res.string.t4_gateway_title),
                wayWords(gateway.url, choice),
                Glyphs.Route,
                onClick = { TransportPages.show(TransportPage.Gateway(gateway.url)) },
            )
            if (choice.ssh?.hostKey != null) {
                Divider()
                NavRow(
                    stringResource(Res.string.t4_terminal_title),
                    stringResource(Res.string.t4_terminal_row_detail, choice.ssh!!.host),
                    Glyphs.SquareTerminal,
                    onClick = { TransportPages.show(TransportPage.Terminal(gateway.url)) },
                )
            }
        }
        if (tailnetShown) {
            if (gateway != null) Divider()
            NavRow(
                stringResource(Res.string.t4_tailnet_title),
                stringResource(tailnetPhaseText(node.phase)),
                Glyphs.Network,
                onClick = { TransportPages.show(TransportPage.Tailnet) },
            )
        }
    }
}

/** How one gateway is reached. Direct until the user picks SSH or the relay and finishes setting it up. */
@Composable
internal fun TransportGatewayPage(address: String) {
    val deps = rememberTransports4Deps()
    val saved = deps.gateways?.list?.collectAsState()?.value?.find(address)
    val scope = rememberCoroutineScope()
    fun update(transform: (TransportChoice) -> TransportChoice) {
        scope.launch { deps.store?.update(address) { it.copy(transport = transform(it.transport)) } }
    }
    TransportGatewayView(
        label = saved?.label ?: address.substringAfter("://"),
        address = address,
        choice = savedTransport(address) ?: TransportChoice(),
        api = deps.api,
        update = { update(it) },
    )
}

/**
 * The gateway page's content, from its data, so it can be drawn alone: the way in use as a line of moons and how the last
 * connection went, the ways to pick from, then what the picked one needs.
 */
@Composable
internal fun TransportGatewayView(
    label: String,
    address: String,
    choice: TransportChoice,
    api: Transports4Api?,
    update: ((TransportChoice) -> TransportChoice) -> Unit,
    /** The last look at the SSH host's key, for snapshots; the page starts with none. */
    lastCheck: T4HostCheck? = null,
) {
    val status = api?.status?.collectAsState()?.value?.get(address)
    T4Page(stringResource(Res.string.t4_gateway_title), label) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            WayLine(address, label, choice, Modifier.padding(horizontal = PageGutter), failed = status?.ok == false)
            if (status != null) {
                T4Note(
                    if (status.ok) stringResource(Res.string.t4_status_ok) else stringResource(Res.string.t4_status_failed, status.problem.orEmpty()),
                    wrong = !status.ok,
                )
            }
        }
        T4Part(stringResource(Res.string.t4_how_group)) {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                TransportKind.entries.forEach { kind ->
                    val (title, detail) = when (kind) {
                        TransportKind.Direct -> Res.string.t4_kind_direct_on to Res.string.t4_how_direct
                        TransportKind.Ssh -> Res.string.t4_kind_ssh_on to Res.string.t4_how_ssh
                        TransportKind.Relay -> Res.string.t4_kind_relay_on to Res.string.t4_how_relay
                    }
                    T4Way(stringResource(title), stringResource(detail), picked = choice.kind == kind) { update { it.copy(kind = kind) } }
                }
            }
            if (choice.kind != TransportKind.Direct) {
                if (!choice.routed) T4Note(stringResource(Res.string.t4_not_ready))
                Box(Modifier.padding(horizontal = PageCardSide)) {
                    SwitchRow(
                        stringResource(Res.string.t4_use_fallback),
                        stringResource(Res.string.t4_use_fallback_detail),
                        checked = choice.use == TransportUse.WhenDirectFails,
                        onCheckedChange = { on -> update { it.copy(use = if (on) TransportUse.WhenDirectFails else TransportUse.Always) } },
                    )
                }
            }
            T4Note(stringResource(Res.string.t4_how_note))
        }
        if (choice.kind == TransportKind.Ssh || choice.ssh != null) {
            SshHostPart(address, choice, api, update, lastCheck)
            SshKeyPart(api)
        }
        if (choice.kind == TransportKind.Relay || choice.relay != null) {
            RelayPart(address, choice, api, update)
        }
    }
}

/** What the last look at an SSH host's key found. */
internal enum class T4HostOutcome { Trusted, NotTrusted, Changed, Unreachable }

/** The last look at an SSH host's key: when, what it showed ([seen], null when it couldn't be reached), and so what. */
internal class T4HostCheck(val atMillis: Long, val seen: String?, val outcome: T4HostOutcome)

internal fun t4HostOutcome(trusted: String?, seen: String?): T4HostOutcome = when {
    seen == null -> T4HostOutcome.Unreachable
    trusted == null -> T4HostOutcome.NotTrusted
    sameKeyLine(trusted, seen) -> T4HostOutcome.Trusted
    else -> T4HostOutcome.Changed
}

private fun t4Now(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

/** The SSH host: where it is, the key it is known by, and what can be done with it, the outcome of each in its own row. */
@Composable
private fun SshHostPart(
    address: String,
    choice: TransportChoice,
    api: Transports4Api?,
    update: ((TransportChoice) -> TransportChoice) -> Unit,
    initialCheck: T4HostCheck?,
) {
    val ssh = choice.ssh
    val host = rememberTextFieldState(ssh?.host.orEmpty())
    val port = rememberTextFieldState(ssh?.port?.toString() ?: "22")
    val user = rememberTextFieldState(ssh?.user.orEmpty())
    val target = rememberTextFieldState(ssh?.target.orEmpty())
    var invalid by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var check by remember(ssh?.host, ssh?.port) { mutableStateOf(initialCheck) }
    var result by remember(ssh) { mutableStateOf<TransportCheck?>(null) }
    var askRemove by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(ssh?.host, ssh?.port, ssh?.user, ssh?.target) {
        if (ssh != null) {
            host.setTextAndPlaceCursorAtEnd(ssh.host)
            port.setTextAndPlaceCursorAtEnd(ssh.port.toString())
            user.setTextAndPlaceCursorAtEnd(ssh.user)
            target.setTextAndPlaceCursorAtEnd(ssh.target.orEmpty())
        }
    }
    val h = host.text.toString().trim()
    val u = user.text.toString().trim()
    val t = target.text.toString().trim()
    val portText = port.text.toString().trim()
    val edited = ssh == null || h != ssh.host || portText != ssh.port.toString() || u != ssh.user || t != ssh.target.orEmpty()
    T4Part(stringResource(Res.string.t4_ssh_group), stringResource(Res.string.t4_ssh_detail)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = T4FieldSide), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            T4Field(host, stringResource(Res.string.t4_ssh_host), Modifier.weight(1f), placeholder = "ssh.example.net")
            T4Field(port, stringResource(Res.string.t4_ssh_port), Modifier.width(96.dp), placeholder = "22", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        T4Field(user, stringResource(Res.string.t4_ssh_user))
        T4Field(
            target,
            stringResource(Res.string.t4_ssh_target),
            placeholder = "127.0.0.1:9119",
            helper = stringResource(Res.string.t4_ssh_target_detail),
            error = if (invalid) stringResource(Res.string.t4_ssh_invalid) else null,
        )
        Button(
            stringResource(Res.string.t4_save),
            onClick = {
                val p = portText.toIntOrNull()
                invalid = h.isEmpty() || h.any { it.isWhitespace() || it == '/' } || p == null || p !in 1..65535 || u.isEmpty() ||
                    (t.isNotEmpty() && transportParseTarget(t) == null)
                if (invalid) return@Button
                update {
                    val old = it.ssh
                    // Another host or port is another machine: its key must be trusted again.
                    val keep = old?.hostKey?.takeIf { old.host.equals(h, ignoreCase = true) && old.port == p }
                    it.copy(ssh = TransportSsh(h, p!!, u, t.ifEmpty { null }, keep))
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = T4FieldSide),
            // Lit while there is something to save: after that the page's one lit key is for the host's key.
            variant = if (edited) ButtonVariant.Primary else ButtonVariant.Secondary,
        )
        if (ssh == null || api == null) return@T4Part
        val trusted = ssh.hostKey
        if (trusted != null) T4Fingerprint(stringResource(Res.string.t4_ssh_trusted_label), api.sshFingerprint(trusted))
        // The host's key is the check that matters: the trusted one, then looking at what the host shows now.
        val looked = check
        val at = looked?.let { bedsideTime(it.atMillis).clock }.orEmpty()
        T4Act(
            stringResource(Res.string.t4_ssh_look),
            Glyphs.Fingerprint,
            line = when (looked?.outcome) {
                null -> if (trusted == null) stringResource(Res.string.t4_check_key_unknown) else null
                T4HostOutcome.Trusted -> stringResource(Res.string.t4_last_check_trusted, at)
                T4HostOutcome.NotTrusted -> stringResource(Res.string.t4_last_check_unknown, at)
                T4HostOutcome.Changed -> stringResource(Res.string.t4_last_check_changed, at)
                T4HostOutcome.Unreachable -> stringResource(Res.string.t4_last_check_unreachable, at)
            },
            wrong = looked?.outcome == T4HostOutcome.Changed || looked?.outcome == T4HostOutcome.Unreachable,
            busy = looking,
        ) {
            looking = true
            scope.launch {
                val seen = api.lookAtSshHostKey(ssh)
                check = T4HostCheck(t4Now(), seen, t4HostOutcome(ssh.hostKey, seen))
                looking = false
            }
        }
        val seen = looked?.seen
        if (looked != null && seen != null && looked.outcome != T4HostOutcome.Trusted) {
            val changed = looked.outcome == T4HostOutcome.Changed
            if (changed) T4Note(stringResource(Res.string.t4_ssh_changed_warning), wrong = true)
            T4Fingerprint(stringResource(Res.string.t4_ssh_seen_label), api.sshFingerprint(seen))
            T4Note(stringResource(Res.string.t4_ssh_seen_compare))
            Button(
                stringResource(Res.string.t4_ssh_trust),
                onClick = {
                    update { it.copy(ssh = it.ssh?.copy(hostKey = seen)) }
                    check = T4HostCheck(t4Now(), seen, T4HostOutcome.Trusted)
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = T4FieldSide),
                // A changed key is trusted only deliberately: never the page's loudest button.
                variant = if (changed || edited) ButtonVariant.Secondary else ButtonVariant.Primary,
            )
        }
        Column(Modifier.fillMaxWidth()) {
            if (trusted != null) {
                val found = result
                T4Act(
                    stringResource(Res.string.t4_test),
                    Glyphs.Activity,
                    // A changed key is told of over it already, with what to do.
                    line = found?.takeUnless { it is TransportCheck.HostKeyChanged && looked?.outcome == T4HostOutcome.Changed }?.let { checkWords(it) },
                    wrong = found != TransportCheck.Ok,
                    busy = testing,
                ) {
                    testing = true
                    scope.launch {
                        val gatewayTarget = ssh.target?.let(::transportParseTarget) ?: gatewayHostPort(address)
                        val r = if (gatewayTarget != null) api.checkSshTunnel(ssh, gatewayTarget) else api.checkSsh(ssh)
                        result = r
                        when (r) {
                            is TransportCheck.HostKeyChanged -> check = T4HostCheck(t4Now(), r.seen, T4HostOutcome.Changed)
                            is TransportCheck.HostKeyUnknown -> check = T4HostCheck(t4Now(), r.seen, T4HostOutcome.NotTrusted)
                            else -> Unit
                        }
                        testing = false
                    }
                }
                T4Act(
                    stringResource(Res.string.t4_terminal_open),
                    Glyphs.SquareTerminal,
                    line = stringResource(Res.string.t4_terminal_row_detail, ssh.host),
                ) { TransportPages.show(TransportPage.Terminal(address)) }
            }
            T4Remove(
                stringResource(Res.string.t4_ssh_remove),
                stringResource(Res.string.t4_ssh_remove_title),
                stringResource(Res.string.t4_ssh_remove_detail),
                visible = askRemove,
                onAsk = { askRemove = true },
                onDismiss = { askRemove = false },
            ) { update { it.copy(kind = if (it.kind == TransportKind.Ssh) TransportKind.Direct else it.kind, ssh = null) } }
        }
    }
}

/** This device's SSH key: made here or pasted, its fingerprint shown and its public line copied to the host. */
@Composable
private fun SshKeyPart(api: Transports4Api?) {
    api ?: return
    val public by api.sshPublicKey.collectAsState()
    LaunchedEffect(api) { api.loadSshKey() }
    val pasted = rememberTextFieldState()
    val passphrase = rememberTextFieldState()
    var importing by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<SshKeyProblem?>(null) }
    var busy by remember { mutableStateOf(false) }
    var askRemove by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    T4Part(stringResource(Res.string.t4_key_group), stringResource(Res.string.t4_key_detail)) {
        val key = public
        if (key != null) T4Fingerprint(stringResource(Res.string.t4_key_fingerprint_label), api.sshFingerprint(key))
        Column(Modifier.fillMaxWidth()) {
            if (key != null) {
                T4Act(stringResource(Res.string.t4_key_copy), Glyphs.Copy) { scope.launch { clipboard.setClipEntry(plainTextClipEntry(key)) } }
            } else {
                T4Act(stringResource(Res.string.t4_key_make), Glyphs.KeyRound, line = stringResource(Res.string.t4_key_none), busy = busy && !importing) {
                    busy = true
                    scope.launch {
                        runCatching { api.generateSshKey() }
                        busy = false
                    }
                }
            }
            T4Act(stringResource(Res.string.t4_key_import), Glyphs.ClipboardPaste) { importing = !importing }
        }
        if (importing) {
            T4Field(
                pasted,
                stringResource(Res.string.t4_key_paste),
                singleLine = false,
                maxLines = 6,
                error = problem?.let { stringResource(keyProblemText(it)) },
            )
            T4Field(passphrase, stringResource(Res.string.t4_key_passphrase), password = true)
            Button(
                stringResource(Res.string.t4_key_import_go),
                onClick = {
                    busy = true
                    scope.launch {
                        problem = try {
                            api.importSshKey(pasted.text.toString(), passphrase.text.toString().ifEmpty { null })
                            pasted.clearText()
                            importing = false
                            null
                        } catch (e: SshKeyException) {
                            e.reason
                        }
                        passphrase.clearText()
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = T4FieldSide),
                variant = ButtonVariant.Secondary,
                loading = busy,
            )
        }
        if (key != null) {
            T4Remove(
                stringResource(Res.string.t4_key_remove),
                stringResource(Res.string.t4_key_remove_title),
                stringResource(Res.string.t4_key_remove_detail),
                visible = askRemove,
                onAsk = { askRemove = true },
                onDismiss = { askRemove = false },
            ) { scope.launch { api.forgetSshKey() } }
        }
    }
}

private fun keyProblemText(problem: SshKeyProblem) = when (problem) {
    SshKeyProblem.NotAKey -> Res.string.t4_key_bad
    SshKeyProblem.Passphrase -> Res.string.t4_key_bad_passphrase
    SshKeyProblem.Unsupported -> Res.string.t4_key_unsupported
}

/** Pairing with a gateway host through the relay: its link, both keys' fingerprints to compare, and the check. */
@Composable
private fun RelayPart(
    address: String,
    choice: TransportChoice,
    api: Transports4Api?,
    update: ((TransportChoice) -> TransportChoice) -> Unit,
) {
    api ?: return
    val relay = choice.relay
    val link = rememberTextFieldState()
    var bad by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<TransportRelay?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<TransportCheck?>(null) }
    var mine by remember { mutableStateOf<String?>(null) }
    var askRemove by remember { mutableStateOf(false) }
    var pairing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(api) { mine = runCatching { api.relayDeviceFingerprint() }.getOrNull() }
    T4Part(stringResource(Res.string.t4_relay_group), stringResource(Res.string.t4_relay_detail)) {
        if (relay != null) {
            Text(
                stringResource(Res.string.t4_relay_paired_with, relay.name ?: relay.room, relay.relay.substringAfter("://")),
                style = Theme[typography][body], color = Theme[colors][text], modifier = Modifier.padding(horizontal = PageGutter),
            )
            if (relay.token != null) T4Note(stringResource(Res.string.t4_relay_not_paired_yet))
            T4Fingerprint(stringResource(Res.string.t4_relay_host_key_label), api.relayFingerprint(relay.hostKey))
        }
        mine?.let { T4Fingerprint(stringResource(Res.string.t4_relay_device_key_label), it) }
        // Once paired, the link field waits behind "Pair again" so the page doesn't ask for what's already done.
        val paired = relay != null && relay.token == null
        val read = pending
        if (relay != null) {
            Column(Modifier.fillMaxWidth()) {
                T4Act(
                    stringResource(Res.string.t4_test),
                    Glyphs.Activity,
                    // While a link waits to be paired, what came of trying it stands under its own key.
                    line = result?.takeIf { read == null }?.let { checkWords(it) },
                    wrong = result != TransportCheck.Ok,
                    busy = busy,
                ) {
                    busy = true
                    scope.launch {
                        result = api.checkRelay(address, relay)
                        busy = false
                    }
                }
                if (paired) T4Act(stringResource(Res.string.t4_relay_pair_again), Glyphs.Link) { pairing = !pairing }
            }
        }
        if (!paired || pairing) {
            T4Field(
                link,
                stringResource(Res.string.t4_relay_link),
                placeholder = "luna-relay://pair?…",
                helper = stringResource(Res.string.t4_relay_link_detail),
                error = if (bad) stringResource(Res.string.t4_relay_link_bad) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            Button(
                stringResource(Res.string.t4_relay_read),
                onClick = {
                    pending = api.parseRelayLink(link.text.toString())
                    bad = pending == null
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = T4FieldSide),
                variant = if (read == null) ButtonVariant.Primary else ButtonVariant.Secondary,
            )
        }
        if (read != null) {
            T4Fingerprint(stringResource(Res.string.t4_relay_compare_label), api.relayFingerprint(read.hostKey))
            Button(
                stringResource(Res.string.t4_relay_pair),
                onClick = {
                    busy = true
                    scope.launch {
                        // Saved first (not routed while the code is unspent); the check spends the code.
                        update { it.copy(relay = read) }
                        result = api.checkRelay(address, read)
                        if (result == TransportCheck.Ok) {
                            pending = null
                            pairing = false
                            link.clearText()
                        }
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = T4FieldSide),
                loading = busy,
            )
            result?.let { T4Note(checkWords(it), wrong = it != TransportCheck.Ok) }
        }
        if (relay != null) {
            T4Remove(
                stringResource(Res.string.t4_relay_remove),
                stringResource(Res.string.t4_relay_remove_title),
                stringResource(Res.string.t4_relay_remove_detail),
                visible = askRemove,
                onAsk = { askRemove = true },
                onDismiss = { askRemove = false },
            ) { update { it.copy(kind = if (it.kind == TransportKind.Relay) TransportKind.Direct else it.kind, relay = null) } }
        }
    }
}

/** What a check found, in plain words. */
@Composable
private fun checkWords(check: TransportCheck): String = when (check) {
    TransportCheck.Ok -> stringResource(Res.string.t4_check_ok)
    is TransportCheck.HostKeyUnknown -> stringResource(Res.string.t4_check_key_unknown)
    is TransportCheck.HostKeyChanged -> stringResource(Res.string.t4_ssh_changed_warning)
    is TransportCheck.KeyRefused -> stringResource(if (check.noKey) Res.string.t4_check_no_key else Res.string.t4_check_key_refused)
    is TransportCheck.RelayRefused -> stringResource(
        when (check.reason) {
            RelayRefusal.HostOffline -> Res.string.t4_check_host_offline
            RelayRefusal.NotPaired -> Res.string.t4_check_not_paired
            RelayRefusal.WrongHost -> Res.string.t4_check_wrong_host
            RelayRefusal.Unreachable -> Res.string.t4_check_relay_unreachable
        },
    )
    is TransportCheck.Failed -> stringResource(Res.string.t4_check_failed, check.message)
}

private fun sameKeyLine(a: String, b: String): Boolean =
    a.trim().split(' ').take(2) == b.trim().split(' ').take(2)

/** The gateway's host and port from its saved address, as the SSH host would reach it by default. */
private fun gatewayHostPort(address: String): Pair<String, Int>? {
    val url = GatewayUrl.parseOrNull(address) ?: return null
    return runCatching { url.host to url.port }.getOrNull()
}

/**
 * The built-in tailnet node: its switch and what that does, how it stands and what can be done with it, its name, the other
 * devices on the tailnet, and removing it from the phone.
 */
@Composable
internal fun TailnetNodePage(deps: Transports4Deps = rememberTransports4Deps()) {
    val api = deps.api
    val node = api?.tailnet
    val app = LocalAppSettings.current
    val on = app.transports4.tailnetNode
    val status = node?.status?.collectAsState()?.value
    val name = rememberTextFieldState(app.transports4.tailnetName)
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var ping by remember { mutableStateOf<TailnetPing?>(null) }
    var askRemove by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val gatewayHost = deps.gateways?.list?.collectAsState()?.value?.primary?.url
        ?.let { GatewayUrl.parseOrNull(it)?.host }?.takeIf(::transportIsTailnetHost)
    LaunchedEffect(on) { if (on) node?.refresh() }
    T4Page(stringResource(Res.string.t4_tailnet_title)) {
        // The switch first, so a small screen (the cover) shows it without scrolling; what it does right under it.
        Column(Modifier.fillMaxWidth().padding(horizontal = PageCardSide)) {
            SwitchRow(
                stringResource(Res.string.t4_tailnet_switch),
                stringResource(Res.string.t4_tailnet_switch_detail),
                checked = on,
                onCheckedChange = { v -> deps.settings?.update { it.copy(transports4 = it.transports4.copy(tailnetNode = v)) } },
            )
        }
        if (on && status != null && node != null) {
            T4Part(stringResource(Res.string.t4_tailnet_state)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusDot(
                        when (status.phase) {
                            TailnetPhase.Running -> Status.Ok
                            TailnetPhase.Starting -> Status.Working
                            TailnetPhase.NeedsLogin, TailnetPhase.NeedsApproval -> Status.Warning
                            TailnetPhase.Error -> Status.Error
                            TailnetPhase.Unavailable, TailnetPhase.Off, TailnetPhase.Stopped -> Status.Neutral
                        },
                        stringResource(tailnetPhaseText(status.phase)),
                    )
                    val facts = listOfNotNull(
                        status.name?.let { stringResource(Res.string.t4_tailnet_as, it, status.ip.orEmpty()) },
                        status.tailnet?.let { stringResource(Res.string.t4_tailnet_on, it) },
                    ) + status.health.take(3)
                    facts.forEach { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(start = StatusWordsStart)) }
                    status.error?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = Modifier.padding(start = StatusWordsStart)) }
                }
                if (status.phase == TailnetPhase.NeedsLogin) {
                    val signIn = status.authUrl
                    Button(
                        stringResource(if (signIn != null) Res.string.t4_tailnet_open_login else Res.string.t4_tailnet_sign_in),
                        onClick = { if (signIn != null) runCatching { uri.openUri(signIn) } else scope.launch { node.signIn() } },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = T4FieldSide),
                    )
                }
                Column(Modifier.fillMaxWidth()) {
                    if (status.phase == TailnetPhase.Running) {
                        if (gatewayHost != null) {
                            T4Act(
                                stringResource(Res.string.t4_tailnet_ping),
                                Glyphs.Activity,
                                line = ping?.let { p ->
                                    if (p.ok) stringResource(Res.string.t4_tailnet_ping_ok, ((p.millis ?: 0.0) + 0.5).toInt(), p.path.orEmpty())
                                    else stringResource(Res.string.t4_check_failed, p.error.orEmpty())
                                },
                                wrong = ping?.ok == false,
                                busy = busy,
                            ) {
                                busy = true
                                scope.launch {
                                    ping = node.ping(gatewayHost)
                                    busy = false
                                }
                            }
                        }
                        T4Act(stringResource(Res.string.t4_tailnet_sign_out), Glyphs.LogOut) { scope.launch { node.signOut() } }
                    }
                    T4Act(stringResource(Res.string.t4_tailnet_refresh), Glyphs.RefreshCw) { scope.launch { node.refresh() } }
                }
            }
        }
        T4Part(stringResource(Res.string.t4_tailnet_what), stringResource(Res.string.t4_tailnet_what_detail)) {
            T4Field(
                name,
                stringResource(Res.string.t4_tailnet_name),
                placeholder = "luna-phone",
                helper = stringResource(Res.string.t4_tailnet_name_detail),
            )
            Button(
                stringResource(Res.string.t4_save),
                onClick = { deps.settings?.update { it.copy(transports4 = it.transports4.copy(tailnetName = name.text.toString().trim())) } },
                modifier = Modifier.fillMaxWidth().padding(horizontal = T4FieldSide),
                variant = ButtonVariant.Secondary,
            )
        }
        if (on && status != null && status.peers.isNotEmpty()) {
            T4Part(stringResource(Res.string.t4_tailnet_devices)) {
                Column(Modifier.fillMaxWidth()) { status.peers.take(12).forEach { TailnetDevice(it) } }
            }
        }
        T4Part(stringResource(Res.string.t4_tailnet_remove_group), stringResource(Res.string.t4_tailnet_remove_detail)) {
            T4Remove(
                stringResource(Res.string.t4_tailnet_remove),
                stringResource(Res.string.t4_tailnet_remove_title),
                stringResource(Res.string.t4_tailnet_remove_detail),
                visible = askRemove,
                onAsk = { askRemove = true },
                onDismiss = { askRemove = false },
            ) {
                scope.launch {
                    deps.settings?.update { it.copy(transports4 = it.transports4.copy(tailnetNode = false)) }
                    node?.forget()
                }
            }
        }
    }
}

/** Another device on the tailnet: its world, its name, and its address, whether it is there and how it is reached in words. */
@Composable
private fun TailnetDevice(peer: TailnetPeer) {
    val name = peer.name.ifBlank { peer.dns }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        World(name, size = 32.dp, mark = if (peer.online) null else WorldMark(0f, PhaseTone.Quiet))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = lunaRowWords, color = Theme[colors][text])
            Text(
                listOfNotNull(
                    peer.ip,
                    stringResource(if (peer.online) Res.string.t4_tailnet_online else Res.string.t4_tailnet_offline),
                    peer.direct?.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.t4_tailnet_direct) }
                        ?: peer.relay?.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.t4_tailnet_relayed, it) },
                ).joinToString(", "),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
            )
        }
    }
}

internal fun tailnetPhaseText(phase: TailnetPhase) = when (phase) {
    TailnetPhase.Unavailable -> Res.string.t4_tailnet_unavailable
    TailnetPhase.Off -> Res.string.t4_tailnet_off
    TailnetPhase.Starting -> Res.string.t4_tailnet_starting
    TailnetPhase.NeedsLogin -> Res.string.t4_tailnet_needs_login
    TailnetPhase.NeedsApproval -> Res.string.t4_tailnet_needs_approval
    TailnetPhase.Running -> Res.string.t4_tailnet_running
    TailnetPhase.Stopped -> Res.string.t4_tailnet_stopped
    TailnetPhase.Error -> Res.string.t4_tailnet_error
}

/**
 * Under the tailnet help (reach/ReachHelp.kt): Luna's own node as the other way, when this phone's build has it and
 * it's off. Nothing otherwise.
 */
@Composable
fun Transports4TailnetHint() {
    if (isDesktop) return
    val api = rememberTransports4Deps().api ?: return
    if (!api.tailnet.available || LocalAppSettings.current.transports4.tailnetNode) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(Res.string.t4_tailnet_hint), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        Button(
            stringResource(Res.string.t4_tailnet_hint_button),
            onClick = { TransportPages.show(TransportPage.Tailnet) },
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Small,
        )
    }
}
