package dev.hermeskotlin.ui.reach

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.reach.ReachCertificateInfo
import dev.hermeskotlin.core.reach.ReachCertificates
import dev.hermeskotlin.core.reach.ReachGatewaySettings
import dev.hermeskotlin.core.reach.ReachHeader
import dev.hermeskotlin.core.reach.ReachHeaderProblem
import dev.hermeskotlin.core.reach.ReachProxy
import dev.hermeskotlin.core.reach.ReachProxyType
import dev.hermeskotlin.core.reach.ReachWakeLog
import dev.hermeskotlin.core.reach.reachHeaderProblem
import dev.hermeskotlin.core.reach.reachOriginKey
import dev.hermeskotlin.core.reach.reachParseMac
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * A gateway's connection options, all off until turned on for it: the certificates trusted for it (the user's own
 * CAs, a pinned certificate), extra headers for a proxy in front of it, a proxy to reach it through, and waking its
 * PC. Secrets (header values, the proxy's password) are kept encrypted with the sign-in and never shown back.
 */
@Composable
internal fun ReachOptionsPage(gatewayAddress: String) {
    val deps = rememberReachDeps()
    val store = deps.store
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val certificates = remember(koin) { koin?.getOrNull<ReachCertificates>() }
    val settingsStore = remember(koin) { koin?.getOrNull<SettingsStore>() }
    val saved = deps.gateways?.list?.collectAsState()?.value?.find(gatewayAddress)
    val all by (store?.all ?: remember { MutableStateFlow(emptyMap<String, ReachGatewaySettings>()) }).collectAsState()
    LaunchedEffect(store) { store?.get(gatewayAddress) }
    val reach = all?.get(gatewayAddress) ?: ReachGatewaySettings()
    val scope = rememberCoroutineScope()
    fun update(transform: (ReachGatewaySettings) -> ReachGatewaySettings) {
        scope.launch { store?.update(gatewayAddress, transform) }
    }

    ReachPageScaffold(stringResource(Res.string.reach_options_title), saved?.label ?: gatewayAddress.substringAfter("://")) {
        CertificateOptions(gatewayAddress, saved?.localUrl, reach, certificates, { update(it) })
        HeaderOptions(reach, { update(it) })
        ProxyOptions(reach, { update(it) })
        WakeOptions(gatewayAddress, reach, deps, { update(it) })
        if (!isDesktop && deps.tailscale.available) {
            val app = LocalAppSettings.current
            ReachSection(stringResource(Res.string.reach_ts_group)) {
                SwitchRow(
                    title = stringResource(Res.string.reach_ts_auto),
                    detail = stringResource(Res.string.reach_ts_auto_detail),
                    checked = app.tailscaleAutoConnect,
                    onCheckedChange = { on -> settingsStore?.update { it.copy(tailscaleAutoConnect = on) } },
                )
            }
        }
    }
}

@Composable
private fun CertificateOptions(
    gateway: String,
    home: String?,
    reach: ReachGatewaySettings,
    certificates: ReachCertificates?,
    update: ((ReachGatewaySettings) -> ReachGatewaySettings) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // The addresses of this gateway that speak https, each with its own certificate.
    val addresses = listOfNotNull(GatewayUrl.parseOrNull(gateway), home?.let(GatewayUrl::parseOrNull))
        .filter { it.value.startsWith("https://") }
    var looked by remember { mutableStateOf<Pair<GatewayUrl, ReachCertificateInfo?>?>(null) }
    var looking by remember { mutableStateOf<GatewayUrl?>(null) }
    ReachSection(
        stringResource(Res.string.reach_cert_group),
        stringResource(if (addresses.isEmpty()) Res.string.reach_cert_plain_http else Res.string.reach_cert_group_detail),
    ) {
        if (!isDesktop) {
            SwitchRow(
                title = stringResource(Res.string.reach_cert_user_cas),
                detail = stringResource(Res.string.reach_cert_user_cas_detail),
                checked = reach.trustUserCas,
                onCheckedChange = { on -> update { it.copy(trustUserCas = on) } },
            )
        }
        for ((origin, pin) in reach.pins) {
            Divider()
            KeptRow(
                stringResource(Res.string.reach_cert_pinned, origin),
                pin,
                // A fingerprint runs left to right in every language.
                keptStyle = Theme[typography][code].copy(textDirection = TextDirection.Ltr),
                onForget = { update { it.copy(pins = it.pins - origin) } },
            )
        }
        if (addresses.isNotEmpty()) {
            Divider()
            ReachRow {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (address in addresses) {
                        ReachKey(
                            stringResource(Res.string.reach_cert_check, address.host),
                            onClick = {
                                looking = address
                                scope.launch {
                                    looked = address to certificates?.look(address)
                                    looking = null
                                }
                            },
                            enabled = looking == null || looking == address,
                            loading = looking == address,
                        )
                    }
                }
                looked?.let { (address, info) ->
                    if (info == null) {
                        Text(stringResource(Res.string.reach_cert_none), style = Theme[typography][bodySmall], color = Theme[colors][danger])
                    } else {
                        ReachCertificateCard(
                            info = info,
                            previous = reach.pins[reachOriginKey(address.host, address.port)],
                            onTrust = {
                                scope.launch {
                                    certificates?.trust(gateway, address, info)
                                    looked = null
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Something kept for the gateway, by its [title], with what is known of it ([kept]) and a word at the row's end that forgets it. */
@Composable
private fun KeptRow(title: String, kept: String, keptStyle: TextStyle, onForget: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][text])
            Text(kept, style = keptStyle, color = Theme[colors][textTertiary])
        }
        // Its words end where the row does; its own room for a press goes beyond.
        AskWord(stringResource(Res.string.reach_forget), onClick = onForget, modifier = Modifier.offset(x = 8.dp), color = Theme[colors][danger])
    }
}

@Composable
private fun HeaderOptions(reach: ReachGatewaySettings, update: ((ReachGatewaySettings) -> ReachGatewaySettings) -> Unit) {
    val name = rememberTextFieldState()
    val value = rememberTextFieldState()
    var problem by remember { mutableStateOf<ReachHeaderProblem?>(null) }
    ReachSection(stringResource(Res.string.reach_headers_group), stringResource(Res.string.reach_headers_detail)) {
        for (header in reach.headers) {
            Divider()
            KeptRow(
                header.name,
                // The value is a secret: never shown back.
                "••••••",
                keptStyle = Theme[typography][bodySmall],
                onForget = { update { it.copy(headers = it.headers.filterNot { h -> h.name == header.name }) } },
            )
        }
        Divider()
        ReachRow {
            TextField(state = name, label = stringResource(Res.string.reach_header_name), placeholder = "X-Api-Key")
            TextField(
                state = value,
                label = stringResource(Res.string.reach_header_value),
                password = true,
                error = problem?.let { headerProblemText(it) },
            )
            ReachKey(
                stringResource(Res.string.reach_header_add),
                onClick = {
                    val n = name.text.toString().trim()
                    val v = value.text.toString()
                    problem = reachHeaderProblem(n, v, reach.headers)
                    if (problem == null) {
                        update { it.copy(headers = it.headers + ReachHeader(n, v)) }
                        name.clearText()
                        value.clearText()
                    }
                },
            )
        }
    }
}

@Composable
private fun headerProblemText(problem: ReachHeaderProblem): String = stringResource(
    when (problem) {
        ReachHeaderProblem.BadName -> Res.string.reach_header_bad_name
        ReachHeaderProblem.Reserved -> Res.string.reach_header_reserved
        ReachHeaderProblem.BadValue -> Res.string.reach_header_bad_value
        ReachHeaderProblem.Duplicate -> Res.string.reach_header_duplicate
    },
)

/** Direct, an HTTP proxy, or SOCKS5: what the proxy row offers. */
private enum class ProxyChoice { Direct, Http, Socks5 }

@Composable
private fun ProxyOptions(reach: ReachGatewaySettings, update: ((ReachGatewaySettings) -> ReachGatewaySettings) -> Unit) {
    val current = reach.proxy
    var choice by remember(current) {
        mutableStateOf(
            when (current?.type) {
                null -> ProxyChoice.Direct
                ReachProxyType.Http -> ProxyChoice.Http
                ReachProxyType.Socks5 -> ProxyChoice.Socks5
            },
        )
    }
    val host = rememberTextFieldState(current?.host.orEmpty())
    val port = rememberTextFieldState(current?.port?.toString().orEmpty())
    val user = rememberTextFieldState(current?.user.orEmpty())
    val password = rememberTextFieldState()
    var invalid by remember { mutableStateOf(false) }
    LaunchedEffect(current) {
        host.setTextAndPlaceCursorAtEnd(current?.host.orEmpty())
        port.setTextAndPlaceCursorAtEnd(current?.port?.toString().orEmpty())
        user.setTextAndPlaceCursorAtEnd(current?.user.orEmpty())
    }
    ReachSection(stringResource(Res.string.reach_proxy_group), stringResource(Res.string.reach_proxy_detail)) {
        ReachRow {
            val labels = mapOf(
                ProxyChoice.Direct to stringResource(Res.string.reach_proxy_direct),
                ProxyChoice.Http to "HTTP",
                ProxyChoice.Socks5 to "SOCKS5",
            )
            SegmentedControl(options = ProxyChoice.entries, selected = choice, onSelect = { choice = it }, optionLabel = { labels.getValue(it) })
            if (choice != ProxyChoice.Direct) {
                TextField(state = host, label = stringResource(Res.string.reach_proxy_host), placeholder = "127.0.0.1")
                TextField(
                    state = port,
                    label = stringResource(Res.string.reach_proxy_port),
                    placeholder = if (choice == ProxyChoice.Socks5) "1080" else "8080",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    error = if (invalid) stringResource(Res.string.reach_proxy_invalid) else null,
                )
                if (choice == ProxyChoice.Http) {
                    TextField(state = user, label = stringResource(Res.string.reach_proxy_user))
                    TextField(
                        state = password,
                        label = stringResource(Res.string.reach_proxy_password),
                        password = true,
                        supportingText = if (current?.password != null) stringResource(Res.string.reach_secret_kept) else null,
                    )
                }
            }
            ReachKey(
                stringResource(Res.string.reach_save),
                onClick = {
                    if (choice == ProxyChoice.Direct) {
                        invalid = false
                        update { it.copy(proxy = null) }
                        return@ReachKey
                    }
                    val h = host.text.toString().trim()
                    val p = port.text.toString().trim().toIntOrNull()
                    invalid = h.isEmpty() || p == null || p !in 1..65535 || h.any { it.isWhitespace() || it == '/' }
                    if (invalid) return@ReachKey
                    val type = if (choice == ProxyChoice.Socks5) ReachProxyType.Socks5 else ReachProxyType.Http
                    val typed = password.text.toString()
                    val proxy = ReachProxy(
                        type = type,
                        host = h,
                        port = p!!,
                        user = user.text.toString().trim().takeIf { type == ReachProxyType.Http && it.isNotEmpty() },
                        // Blank keeps the saved password; it is never shown back to be retyped.
                        password = if (type != ReachProxyType.Http) null else typed.takeIf { it.isNotEmpty() } ?: current?.password,
                    )
                    update { it.copy(proxy = proxy) }
                    password.clearText()
                },
            )
        }
    }
}

@Composable
private fun WakeOptions(gateway: String, reach: ReachGatewaySettings, deps: ReachDeps, update: ((ReachGatewaySettings) -> ReachGatewaySettings) -> Unit) {
    val mac = rememberTextFieldState(reach.wakeMac.orEmpty())
    val broadcast = rememberTextFieldState(reach.wakeBroadcast.orEmpty())
    val helper = rememberTextFieldState(reach.wakeHelperUrl.orEmpty())
    var invalid by remember { mutableStateOf(false) }
    LaunchedEffect(reach.wakeMac, reach.wakeBroadcast, reach.wakeHelperUrl) {
        mac.resetIfIdle(reach.wakeMac.orEmpty())
        broadcast.resetIfIdle(reach.wakeBroadcast.orEmpty())
        helper.resetIfIdle(reach.wakeHelperUrl.orEmpty())
    }
    val scope = rememberCoroutineScope()
    val log by ReachWakeLog.last.collectAsState()
    ReachSection(stringResource(Res.string.reach_wake_group), stringResource(Res.string.reach_wake_detail)) {
        ReachRow {
            TextField(
                state = mac,
                label = stringResource(Res.string.reach_wake_mac),
                placeholder = "aa:bb:cc:dd:ee:ff",
                error = if (invalid) stringResource(Res.string.reach_wake_mac_invalid) else null,
            )
            TextField(state = broadcast, label = stringResource(Res.string.reach_wake_broadcast), placeholder = "255.255.255.255")
            TextField(
                state = helper,
                label = stringResource(Res.string.reach_wake_helper),
                supportingText = stringResource(Res.string.reach_wake_helper_detail),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReachKey(
                    stringResource(Res.string.reach_save),
                    onClick = {
                        val m = mac.text.toString().trim()
                        invalid = m.isNotEmpty() && reachParseMac(m) == null
                        if (invalid) return@ReachKey
                        update {
                            it.copy(
                                wakeMac = m.takeIf { v -> v.isNotEmpty() },
                                wakeBroadcast = broadcast.text.toString().trim().takeIf { v -> v.isNotEmpty() },
                                wakeHelperUrl = helper.text.toString().trim().takeIf { v -> v.isNotEmpty() },
                                autoWake = it.autoWake && m.isNotEmpty(),
                            )
                        }
                    },
                )
                val saved = deps.gateways?.list?.value?.find(gateway)
                if (reach.canWake && saved != null) {
                    ReachKey(stringResource(Res.string.reach_wake_now), onClick = { scope.launch { reachWakeNow(deps, saved, reach) } })
                }
            }
            log[gateway]?.let { Text(reachWakeSaid(it), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
        }
        Divider()
        SwitchRow(
            title = stringResource(Res.string.reach_wake_auto),
            detail = stringResource(Res.string.reach_wake_auto_detail),
            checked = reach.autoWake,
            onCheckedChange = { on -> update { it.copy(autoWake = on) } },
            enabled = reach.canWake,
        )
    }
}

/** Puts [value] in the field unless the user is typing something else there. */
private fun TextFieldState.resetIfIdle(value: String) {
    if (text.isEmpty()) setTextAndPlaceCursorAtEnd(value)
}
