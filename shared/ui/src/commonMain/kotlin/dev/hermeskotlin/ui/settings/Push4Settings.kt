package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.push4.PUSH4_DEFAULT_RELAY
import dev.hermeskotlin.core.push4.Push4ApprovalsApi
import dev.hermeskotlin.core.push4.Push4ApprovalsStatus
import dev.hermeskotlin.core.push4.Push4ConnectorSetup
import dev.hermeskotlin.core.push4.Push4ConnectorState
import dev.hermeskotlin.core.push4.Push4PairOutcome
import dev.hermeskotlin.core.push4.Push4ProfilePairing
import dev.hermeskotlin.core.push4.Push4RelayTarget
import dev.hermeskotlin.core.push4.Push4Settings
import dev.hermeskotlin.core.push4.push4RelayCommand
import dev.hermeskotlin.core.push4.push4RelayUrlProblem
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.icons.BellRing
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Whether Settings › Notifications › Push and approvals is open; the settings page draws it over itself. */
internal object Push4Nav {
    var open by mutableStateOf(false)
}

private fun (((AppSettings) -> AppSettings) -> Unit).p4(change: (Push4Settings) -> Push4Settings) =
    this { it.copy(push4 = change(it.push4)) }

/** What the page shows of the gateway: its profiles, the connector's pairing of each, and luna-approvals. */
data class Push4PageState(
    val profiles: List<String> = emptyList(),
    val connector: Push4ConnectorState? = null,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val outcome: Push4PairOutcome? = null,
    val failed: String? = null,
    val approvals: Push4ApprovalsStatus? = null,
    val approvalsChecked: Boolean = false,
    /** This phone's install id on the gateway, for the relay's command. */
    val installId: String? = null,
    /** Where the relay hands pushes on this phone. */
    val target: String? = null,
)

/**
 * The page's work against the gateway: reading the profiles and how each is paired, pairing and unpairing, and
 * telling luna-approvals which approvals this phone takes. Each call is one tap's: nothing runs in the background.
 */
class Push4SettingsModel(
    private val gateway: GatewayUrl?,
    private val roster: suspend () -> List<String>?,
    private val setup: Push4ConnectorSetup?,
    private val approvals: Push4ApprovalsApi?,
    private val relayTarget: Push4RelayTarget?,
) {
    private val _state = MutableStateFlow(Push4PageState())
    val state: StateFlow<Push4PageState> = _state.asStateFlow()

    suspend fun load() {
        val gateway = gateway ?: return
        _state.update { it.copy(loading = true, failed = null) }
        val profiles = guard { roster() }.orEmpty().ifEmpty { listOf("default") }
        val connector = setup?.let { guard { it.state(gateway, profiles) } }
        val status = approvals?.let { guard { it.status(gateway) } }
        _state.update {
            it.copy(
                profiles = profiles, connector = connector, loading = false, approvals = status, approvalsChecked = true,
                installId = connector?.installId, target = relayTarget?.target(),
            )
        }
    }

    /** Makes this phone's install key now if needed, so the relay's command can be shown before pairing. */
    suspend fun prepare() {
        val gateway = gateway ?: return
        val id = setup?.let { guard { it.installId(gateway) } } ?: return
        _state.update { it.copy(installId = id, target = relayTarget?.target()) }
    }

    suspend fun pair(relayUrl: String, replace: Boolean): Push4PairOutcome? {
        val gateway = gateway ?: return null
        val setup = setup ?: return null
        val s = _state.value
        _state.update { it.copy(busy = true, outcome = null, failed = null) }
        val replacing = if (replace) s.connector?.taken?.map { it.profile }.orEmpty().toSet() else emptySet()
        val outcome = guard { setup.pair(gateway, s.profiles, relayUrl, replacing) }
        _state.update { it.copy(busy = false, outcome = outcome, failed = if (outcome == null) "error" else null) }
        load()
        return outcome
    }

    suspend fun unpair(): Push4PairOutcome? {
        val gateway = gateway ?: return null
        val setup = setup ?: return null
        _state.update { it.copy(busy = true, outcome = null, failed = null) }
        val outcome = guard { setup.unpair(gateway, _state.value.profiles) }
        _state.update { it.copy(busy = false, outcome = outcome) }
        load()
        return outcome
    }

    suspend fun consent(scripts: Boolean, cli: Boolean) {
        val gateway = gateway ?: return
        val status = approvals?.let { guard { it.consent(gateway, scripts, cli) } } ?: return
        _state.update { it.copy(approvals = status) }
    }

    private suspend fun <T> guard(call: suspend () -> T): T? = try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

/** Settings › Notifications: the row that opens Push and approvals. */
@Composable
internal fun Push4SettingsEntry(settings: AppSettings) {
    val p = settings.push4
    Divider()
    NavRow(
        title = stringResource(Res.string.port4_push4_title),
        detail = if (p.connectorPush) stringResource(Res.string.port4_push4_entry_paired) else stringResource(Res.string.port4_push4_entry_detail),
        icon = Glyphs.BellRing,
        onClick = { Push4Nav.open = true },
    )
}

/** The page, over the settings page while [Push4Nav.open]. */
@Composable
internal fun Push4SettingsOverlay(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, gateway: GatewayUrl?) {
    if (!Push4Nav.open) return
    PlatformBackHandler(enabled = true) { Push4Nav.open = false }
    val koin = org.koin.mp.KoinPlatform.getKoinOrNull()
    val model = remember(gateway) {
        val connection = koin?.getOrNull<dev.hermeskotlin.core.connection.GatewayConnection>()
        val roster = connection?.let { dev.hermeskotlin.core.push4.Push4InboxRoster(it) }
        Push4SettingsModel(gateway, { roster?.names() }, koin?.getOrNull(), koin?.getOrNull(), koin?.getOrNull())
    }
    val state by model.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(model) { model.load() }
    // [156]: herald-push 0.9 leaves a switched-off profile out on the gateway too; older plugins ignore it (the app's
    // own filter still holds). Only with Notifications anywhere on, and only after the user changed the list here.
    val blocked = gateway?.value?.let { settings.push4.blockedProfiles[it] }.orEmpty()
    val profiles = state.profiles
    val opened = remember(gateway) { blocked }
    LaunchedEffect(blocked, profiles) {
        if (blocked == opened || !settings.pushAnywhere || gateway == null || profiles.isEmpty()) return@LaunchedEffect
        val keys = koin?.getOrNull<dev.hermeskotlin.core.push.PushKeys>() ?: return@LaunchedEffect
        val api = koin.getOrNull<dev.hermeskotlin.core.push.PushApi>() ?: return@LaunchedEffect
        runCatching { api.profiles(keys.deviceId, if (blocked.isEmpty()) null else profiles - blocked.toSet()) }
    }
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    val push5Gap = rememberPush5Gap(settings, gateway)
    Push4SettingsView(
        settings = settings,
        onUpdate = onUpdate,
        state = state,
        gateway = gateway?.value,
        onPair = { url, replace ->
            scope.launch {
                val outcome = model.pair(url, replace)
                if (outcome != null && outcome.paired.isNotEmpty()) onUpdate.p4 { it.copy(connectorPush = true) }
            }
        },
        onUnpair = {
            scope.launch {
                model.unpair()
                onUpdate.p4 { it.copy(connectorPush = false) }
            }
        },
        onPrepare = { scope.launch { model.prepare() } },
        onCopy = { clipboard.setText(AnnotatedString(it)) },
        onConsent = { scripts, cli -> scope.launch { model.consent(scripts, cli) } },
        onBack = { Push4Nav.open = false },
        push5Gap = push5Gap,
    )
}

/**
 * Settings › Notifications › Push and approvals: which bots may reach this phone ([156]), approvals from scripts and
 * terminal sessions (A16, R3-32-8), answering off-network ([178]), the push log ([158]), and last, for whoever runs its
 * relay, the official connector's push (R3-0-10). Everything that shares or acts is off until turned on here. Stateless,
 * for previews.
 */
@Composable
internal fun Push4SettingsView(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    state: Push4PageState,
    gateway: String?,
    onPair: (String, Boolean) -> Unit,
    onUnpair: () -> Unit,
    onPrepare: () -> Unit,
    onCopy: (String) -> Unit,
    onConsent: (Boolean, Boolean) -> Unit,
    onBack: () -> Unit,
    /** The phone's page: the connector's push and answering off-network are Android's only. */
    phone: Boolean = !isDesktop,
    /** push5: what the gateway still lacks for chat replies from notifications (Push5Settings.kt). */
    push5Gap: dev.hermeskotlin.core.push5.Push5GatewayGap = dev.hermeskotlin.core.push5.Push5GatewayGap.Unknown,
) {
    val own = settings.push4
    DevicePage(stringResource(Res.string.port4_push4_title), onBack, state = pushSentence(own, state, gateway)) {
        BotsGroup(own, state, gateway, onUpdate)
        OutsideGroup(own, state, onUpdate, onConsent)
        if (phone) AwayGroup(settings, onUpdate, push5Gap)
        LunaGroup(stringResource(Res.string.port4_push4_section_log)) {
            DeviceSwitch(
                title = stringResource(Res.string.port4_push4_log),
                short = stringResource(Res.string.moon_device_push_log_short),
                full = stringResource(Res.string.port4_push4_log_detail),
                checked = own.pushLog,
                onCheckedChange = { on -> onUpdate.p4 { it.copy(pushLog = on) } },
            )
            Divider()
            DeviceSwitch(
                title = stringResource(Res.string.port4_push4_proposals),
                short = stringResource(Res.string.moon_device_push_proposals_short),
                full = stringResource(Res.string.port4_push4_proposals_detail),
                checked = own.proposalButtons,
                onCheckedChange = { on -> onUpdate.p4 { it.copy(proposalButtons = on) } },
            )
        }
        if (phone) ConnectorGroup(own, state, onPair, onUnpair, onPrepare, onCopy)
    }
}

/** Who may reach this phone, and by which second way, in a sentence each. */
@Composable
private fun pushSentence(own: Push4Settings, state: Push4PageState, gateway: String?): String? {
    val quiet = state.profiles.count { !own.allows(gateway, it) }
    val bots = when {
        state.profiles.isEmpty() -> null
        quiet == 0 -> stringResource(Res.string.moon_device_push_all)
        else -> pluralStringResource(Res.plurals.moon_device_push_quiet, quiet, quiet)
    }
    val connector = if (own.connectorPush) stringResource(Res.string.moon_device_push_paired) else null
    return listOfNotNull(bots, connector).joinToString(" ").ifEmpty { null }
}

/** [156]: a switch per bot; off keeps it from notifying, pushing to or ringing this phone. */
@Composable
private fun BotsGroup(own: Push4Settings, state: Push4PageState, gateway: String?, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (gateway == null) return
    LunaGroup(stringResource(Res.string.port4_push4_section_profiles)) {
        for (profile in state.profiles) {
            Divider()
            DeviceWorldSwitch(
                name = "@$profile",
                detail = null,
                checked = own.allows(gateway, profile),
                onCheckedChange = { on -> onUpdate.p4 { it.withProfile(gateway, profile, on) } },
                seed = profile,
            )
        }
        if (state.profiles.isNotEmpty()) {
            DeviceNote(stringResource(Res.string.moon_device_push_bots_note), stringResource(Res.string.port4_push4_profiles_note))
        } else if (state.loading) {
            DeviceState(Status.Working, stringResource(Res.string.port4_push4_loading))
        }
    }
}

/** A16 and R3-32-8: approvals asked from outside a chat, each kind off until turned on here and on the gateway. */
@Composable
private fun OutsideGroup(own: Push4Settings, state: Push4PageState, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onConsent: (Boolean, Boolean) -> Unit) {
    LunaGroup(stringResource(Res.string.port4_push4_section_outside)) {
        DeviceSwitch(
            title = stringResource(Res.string.port4_push4_scripts),
            short = stringResource(Res.string.moon_device_push_scripts_short),
            full = stringResource(Res.string.port4_push4_scripts_detail),
            checked = own.scriptApprovals,
            onCheckedChange = { on ->
                onUpdate.p4 { it.copy(scriptApprovals = on) }
                onConsent(on, own.cliApprovals)
            },
        )
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.port4_push4_cli),
            short = stringResource(Res.string.moon_device_push_cli_short),
            full = stringResource(Res.string.port4_push4_cli_detail),
            checked = own.cliApprovals,
            onCheckedChange = { on ->
                onUpdate.p4 { it.copy(cliApprovals = on) }
                onConsent(own.scriptApprovals, on)
            },
        )
        if ((own.scriptApprovals || own.cliApprovals) && state.approvalsChecked) {
            val status = state.approvals
            val lacks = when {
                status == null -> Res.string.port4_push4_outside_missing
                own.scriptApprovals && !status.scripts -> Res.string.port4_push4_outside_scripts_off
                own.cliApprovals && !status.cli -> Res.string.port4_push4_outside_cli_off
                else -> null
            }
            DeviceState(if (lacks == null) Status.Ok else Status.Warning, stringResource(lacks ?: Res.string.port4_push4_outside_ready))
        }
        DeviceNote(stringResource(Res.string.moon_device_push_outside_short), stringResource(Res.string.port4_push4_outside_note))
    }
}

/** [178]: answering through the push channel while the gateway can't be reached: an approval, or a bot's message (Push5Settings.kt). */
@Composable
private fun AwayGroup(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, gap: dev.hermeskotlin.core.push5.Push5GatewayGap) {
    val on = settings.push4.offlineAnswers
    LunaGroup(stringResource(Res.string.moon_device_push_away)) {
        DeviceSwitch(
            title = stringResource(Res.string.port4_push4_offline),
            short = stringResource(Res.string.moon_device_push_offline_short),
            full = stringResource(Res.string.port4_push4_offline_detail),
            checked = on,
            onCheckedChange = { checked -> onUpdate.p4 { it.copy(offlineAnswers = checked) } },
            cost = stringResource(Res.string.moon_device_push_sealed),
        )
        if (on && !settings.pushAnywhere) DeviceNeed(stringResource(Res.string.port4_push4_offline_needs_push))
        Push5OfflineRepliesRows(settings, onUpdate, gap)
    }
}

/** The official connector's push: how each bot stands with it, the relay in between, and the keys that pair and unpair. */
@Composable
private fun ConnectorGroup(
    own: Push4Settings,
    state: Push4PageState,
    onPair: (String, Boolean) -> Unit,
    onUnpair: () -> Unit,
    onPrepare: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val connector = state.connector
    val about = stringResource(Res.string.moon_device_push_connector_short)
    LunaGroup(stringResource(Res.string.moon_device_push_connector)) {
        if (connector?.missing == true) {
            DeviceNote(about)
            DeviceState(Status.Neutral, stringResource(Res.string.port4_push4_connector_missing))
        } else {
            DeviceNote(about, stringResource(Res.string.port4_push4_connector_note))
            PairedBots(connector?.profiles.orEmpty())
            val taken = connector?.taken.orEmpty().filter { !it.operatorSet }
            var replace by remember(taken.size) { mutableStateOf(false) }
            if (taken.isNotEmpty()) {
                val names = taken.joinToString(", ") { "@" + it.profile }
                DeviceSwitch(
                    title = stringResource(Res.string.port4_push4_replace),
                    short = stringResource(Res.string.port4_push4_replace_detail),
                    full = stringResource(Res.string.port4_push4_replace_warning, names),
                    checked = replace,
                    onCheckedChange = { replace = it },
                    cost = stringResource(Res.string.moon_device_push_replace_cost, names),
                )
            }
            Divider()
            // The address saved on the gateway arrives after the page does: the field starts over with it.
            key(connector?.relayUrl) {
                val relay = rememberTextFieldState(connector?.relayUrl?.takeIf { it.isNotBlank() } ?: PUSH4_DEFAULT_RELAY)
                val problem = push4RelayUrlProblem(relay.text.toString())
                TextField(
                    relay,
                    Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 14.dp),
                    label = stringResource(Res.string.port4_push4_relay_url),
                    error = problem,
                    supportingText = if (problem == null) stringResource(Res.string.port4_push4_relay_url_hint) else null,
                )
                RelayCommand(state, onPrepare, onCopy)
                DeviceKeys {
                    Button(
                        stringResource(if (connector?.paired == true) Res.string.port4_push4_pair_again else Res.string.port4_push4_pair),
                        onClick = { onPair(relay.text.toString(), replace) },
                        enabled = problem == null && !state.busy && connector != null,
                        loading = state.busy,
                    )
                    if (connector?.paired == true || own.connectorPush) {
                        Button(stringResource(Res.string.port4_push4_unpair), onClick = onUnpair, variant = ButtonVariant.Ghost, enabled = !state.busy)
                    }
                }
            }
            state.outcome?.let { PairOutcome(it, paired = connector?.paired != false) }
        }
    }
}

/** How each bot stands with the connector, a line each. */
@Composable
private fun PairedBots(profiles: List<Push4ProfilePairing>) {
    if (profiles.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in profiles) {
            val (words, status) = when {
                row.ours -> Res.string.port4_push4_profile_paired to Status.Ok
                row.other && row.operatorSet -> Res.string.port4_push4_profile_operator to Status.Warning
                // Only where it stands: the switch under these lines says what pairing would do to it.
                row.other -> Res.string.port4_push4_profile_other to Status.Neutral
                row.error != null -> Res.string.port4_push4_profile_error to Status.Error
                else -> Res.string.port4_push4_profile_unpaired to Status.Neutral
            }
            StatusDot(status, stringResource(words, "@" + row.profile))
        }
    }
}

/** The command that starts the relay on the gateway's computer, or what is still missing to write it. */
@Composable
private fun RelayCommand(state: Push4PageState, onPrepare: () -> Unit, onCopy: (String) -> Unit) {
    val installId = state.installId
    val target = state.target
    if (installId != null && target != null) {
        val command = push4RelayCommand(installId, target)
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.port4_push4_relay_running), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            DeviceCode(command)
            Button(
                stringResource(Res.string.port4_push4_copy_command),
                onClick = { onCopy(command) },
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Small,
                leadingIcon = Glyphs.Copy,
            )
        }
    } else if (target == null && state.approvalsChecked) {
        DeviceNeed(stringResource(Res.string.port4_push4_no_target))
    } else if (installId == null) {
        DeviceKeys { Button(stringResource(Res.string.port4_push4_show_command), onClick = onPrepare, variant = ButtonVariant.Secondary, size = ButtonSize.Small) }
    }
}

/** What the last tap on Pair or Unpair came to. Once nothing is [paired] any more, the line of each bot says so already. */
@Composable
private fun PairOutcome(outcome: Push4PairOutcome, paired: Boolean) {
    val words = when {
        outcome.missing -> stringResource(Res.string.port4_push4_connector_missing)
        outcome.failed.isNotEmpty() -> stringResource(Res.string.port4_push4_outcome_failed, outcome.failed.entries.joinToString("; ") { "@${it.key}: ${it.value}" })
        outcome.skipped.isNotEmpty() -> stringResource(Res.string.port4_push4_outcome_skipped, outcome.skipped.joinToString(", ") { "@$it" })
        paired -> stringResource(Res.string.port4_push4_outcome_done)
        else -> return
    }
    DeviceState(if (outcome.failed.isEmpty() && !outcome.missing) Status.Ok else Status.Warning, words)
}
