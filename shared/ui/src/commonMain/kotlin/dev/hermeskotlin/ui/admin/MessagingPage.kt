package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.MessagingAdminApi
import dev.hermeskotlin.core.admin.MessagingPlatform
import dev.hermeskotlin.core.admin.PairedUser
import dev.hermeskotlin.core.admin.Pairing
import dev.hermeskotlin.core.admin.PairingRequest
import dev.hermeskotlin.core.admin.TelegramSetup
import dev.hermeskotlin.core.admin.TelegramSetupStatus
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.Send
import dev.hermeskotlin.designsystem.icons.UserX
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** A Telegram bot being made: the setup service's link, then the bot once it exists. */
data class TelegramFlow(val setup: TelegramSetup, val status: TelegramSetupStatus? = null) {
    val ready: Boolean get() = status?.status == "ready"
}

data class MessagingUiState(
    val platforms: List<MessagingPlatform>? = null,
    val pairing: Pairing? = null,
    val loadError: AdminNotice? = null,
    val loading: Boolean = false,
    val telegram: TelegramFlow? = null,
)

/** Messaging platforms, their keys (written only), tests, a Telegram bot made from the phone, and who may talk to the bots. */
class MessagingViewModel(private val api: MessagingAdminApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(MessagingUiState())
    val state: StateFlow<MessagingUiState> = _state.asStateFlow()
    private var poller: Job? = null

    override fun reset() {
        poller?.cancel()
        _state.value = MessagingUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.platforms(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { platforms ->
            _state.update { it.copy(platforms = platforms, loading = false) }
            val url = gateway ?: return@load
            val p = profile
            viewModelScope.launch {
                (api.pairing(url, p) as? ApiResult.Success)?.value?.let { pairing -> if (gateway == url) _state.update { it.copy(pairing = pairing) } }
            }
        }
    }

    fun setEnabled(platform: MessagingPlatform, on: Boolean) = act("enable:${platform.id}", { url, p -> api.updatePlatform(url, p, platform.id, enabled = on) }) {
        notify(AdminNotice(res = if (on) Res.string.gwadmin_platform_on else Res.string.gwadmin_platform_off, args = listOf(platform.name)))
        refresh()
    }

    fun saveKeys(platform: MessagingPlatform, values: Map<String, String>) =
        act("keys:${platform.id}", { url, p -> api.updatePlatform(url, p, platform.id, env = values.filterValues { it.isNotBlank() }) }) {
            notify(AdminNotice(res = Res.string.gwadmin_platform_saved, args = listOf(platform.name)))
            refresh()
        }

    fun test(platform: MessagingPlatform) = act("test:${platform.id}", { url, p -> api.testPlatform(url, p, platform.id) }) { result ->
        notify(AdminNotice(raw = result.message, error = !result.ok))
    }

    fun approve(platform: String, requestId: String? = null, code: String? = null) =
        act("approve", { url, p -> api.approve(url, p, platform, requestId, code) }) {
            notify(AdminNotice(res = Res.string.gwadmin_pairing_approved))
            refresh()
        }

    fun revoke(platform: String, userId: String) = act("revoke:$userId", { url, p -> api.revoke(url, p, platform, userId) }) {
        notify(AdminNotice(res = Res.string.gwadmin_pairing_revoked))
        refresh()
    }

    fun clearPending() = act("clear", { url, p -> api.clearPending(url, p) }) {
        notify(AdminNotice(res = Res.string.gwadmin_pairing_cleared))
        refresh()
    }

    fun startTelegram(botName: String?) = act("telegram", { url, _ -> api.startTelegram(url, botName) }) { setup ->
        _state.update { it.copy(telegram = TelegramFlow(setup)) }
        pollTelegram()
    }

    fun applyTelegram(allowedIds: List<String>) {
        val flow = _state.value.telegram ?: return
        act("telegram-apply", { url, p -> api.applyTelegram(url, p, flow.setup.pairingId, allowedIds) }) {
            _state.update { it.copy(telegram = null) }
            notify(AdminNotice(res = Res.string.gwadmin_telegram_done, args = listOf(flow.status?.botUsername.orEmpty())))
            refresh()
        }
    }

    fun cancelTelegram() {
        val flow = _state.value.telegram ?: return
        poller?.cancel()
        _state.update { it.copy(telegram = null) }
        val url = gateway ?: return
        viewModelScope.launch { api.cancelTelegram(url, flow.setup.pairingId) }
    }

    private fun pollTelegram() {
        val url = gateway ?: return
        poller?.cancel()
        poller = viewModelScope.launch {
            repeat(MAX_POLLS) {
                delay(POLL_MS)
                val flow = _state.value.telegram ?: return@launch
                when (val read = api.telegramStatus(url, flow.setup.pairingId)) {
                    is ApiResult.Success -> {
                        if (gateway != url) return@launch
                        _state.update { it.copy(telegram = flow.copy(status = read.value)) }
                        if (read.value.status == "ready") return@launch
                    }
                    is ApiResult.Unavailable -> Unit
                    else -> {
                        _state.update { it.copy(telegram = null) }
                        failure(read)?.let(::notify)
                        return@launch
                    }
                }
            }
            cancelTelegram()
            notify(AdminNotice(res = Res.string.gwadmin_oauth_timed_out, error = true))
        }
    }

    companion object {
        private const val POLL_MS = 3_000L
        private const val MAX_POLLS = 200
    }
}

/**
 * Messaging: who waits to be let in comes first, then the platforms, each with how it stands and a page of its own, and
 * the people who may write to Hermes, each with a sheet.
 */
@Composable
internal fun MessagingPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: MessagingViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val forms = rememberAdminForm()
    val save = stringResource(Res.string.app_save)
    val keyKeep = stringResource(Res.string.gwadmin_memory_secret_keep)
    val keysDetail = stringResource(Res.string.gwadmin_platform_keys_detail)
    val telegramTitle = stringResource(Res.string.gwadmin_telegram_new)
    val telegramDetail = stringResource(Res.string.gwadmin_telegram_new_detail)
    val botName = stringResource(Res.string.gwadmin_telegram_bot_name)
    val start = stringResource(Res.string.gwadmin_telegram_start)
    // Keys are only ever written: a set one shows the gateway's masked preview, and a field left blank keeps it.
    fun editKeys(platform: MessagingPlatform) = forms.open(
        AdminForm(
            title = platform.name,
            message = keysDetail,
            fields = platform.envVars.map { key ->
                AdminField(key.key, key.key, password = true, required = key.required && !key.isSet, supporting = listOfNotNull(key.description, key.redactedValue?.let { "$it. $keyKeep" }.takeIf { key.isSet }).joinToString(" "))
            },
            confirm = save,
        ) { v -> model.saveKeys(platform, v) },
    )
    var open by rememberSaveable(gateway, profile) { mutableStateOf<String?>(null) }
    AdminEntryOver(
        state.platforms?.firstOrNull { it.id == open }, onClose = { open = null },
        entry = { platform -> PlatformPage(platform, notice, state.loading, busy, confirm, model, onBack = { open = null }, onKeys = { editKeys(platform) }) },
    ) {
        AdminScaffold(stringResource(Res.string.gwadmin_messaging), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
            val platforms = state.platforms
            val error = state.loadError
            if (platforms == null) {
                if (error != null) AdminLoadError(error, model::refresh) else AdminRowsLoading()
                return@AdminScaffold
            }
            AdminNews(notice)
            state.telegram?.let { flow -> TelegramWaiting(flow, telegramTitle, busy, forms, model) }
            // Told apart by whether they have their keys, not by whether they're on: a row stays put when its switch is turned.
            val (ready, missing) = platforms.partition { it.configured }
            LunaGroup(stringResource(Res.string.gwadmin_platforms), flat = true) {
                for (platform in ready) PlatformRow(platform, onClick = { open = platform.id })
                if (state.telegram == null) {
                    AdminRow(telegramTitle, telegramDetail, icon = Glyphs.Send, wide = true, enabled = busy == null, onClick = {
                        forms.open(AdminForm(telegramTitle, telegramDetail, listOf(AdminField("name", botName, placeholder = "Hermes", required = false)), start) { v -> model.startTelegram(v["name"]) })
                    })
                }
            }
            WhoMayWrite(state.pairing, busy, confirm, forms, model)
            if (missing.isNotEmpty()) {
                LunaGroup(stringResource(Res.string.obsidian_workspace_not_ready), flat = true) {
                    for (platform in missing) PlatformRow(platform, onClick = { open = platform.id })
                }
            }
        }
    }
    AdminFormDialog(forms.form, forms::dismiss)
    AdminConfirmSheet(confirm)
}

/** How a platform stands: off, connected, or on and what the gateway says of it; a failure in the gateway's own words. */
@Composable
private fun platformState(platform: MessagingPlatform): String = when {
    platform.failed -> platform.errorMessage?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.moon_admin_state_platform_failed, platform.name)
    !platform.configured -> stringResource(Res.string.gwadmin_platform_needs_keys)
    !platform.enabled -> stringResource(Res.string.gwa3_off)
    platform.state == "connected" -> stringResource(Res.string.app_connected)
    else -> listOf(stringResource(Res.string.gwa3_on), platform.state.replace('_', ' ')).filter { it.isNotBlank() }.joinToString(", ")
}

private fun platformMark(platform: MessagingPlatform): WorldMark = when {
    platform.failed -> WorldMark(1f, PhaseTone.NeedsYou)
    !platform.enabled -> WorldMark(0f, PhaseTone.Quiet)
    platform.state == "connected" -> WorldMark(1f, PhaseTone.Lit)
    else -> WorldMark(0.5f, PhaseTone.Working)
}

@Composable
private fun PlatformRow(platform: MessagingPlatform, onClick: () -> Unit) = AdminRow(
    platform.name.ifBlank { platform.id },
    if (platform.configured || platform.failed) platformState(platform) else platform.description,
    seed = platform.id, state = platformMark(platform).takeIf { platform.configured || platform.failed },
    lineInk = Theme[colors][if (platform.failed) danger else textTertiary],
    onClick = onClick,
)

/** One platform's page: its switch, which asks first, the keys it has, as the gateway masks them, and a test while it is on. */
@Composable
private fun PlatformPage(platform: MessagingPlatform, notice: AdminNotice?, loading: Boolean, busy: String?, confirm: AdminConfirmState, model: MessagingViewModel, onBack: () -> Unit, onKeys: () -> Unit) {
    AdminPage(platform.name.ifBlank { platform.id }, onBack, subtitle = platformState(platform), loading = loading || busy != null, actions = { AdminHeadWorld(platform.id, platformMark(platform)) }) {
        AdminNews(notice)
        if (platform.description.isNotBlank()) AdminHint(platform.description)
        val on = stringResource(Res.string.gwadmin_platform_enable, platform.name)
        val onAsk = AdminAsk(on, stringResource(Res.string.gwadmin_platform_enable_detail, platform.name), stringResource(Res.string.common_turn_on)) { model.setEnabled(platform, true) }
        val offAsk = AdminAsk(on, stringResource(Res.string.gwadmin_platform_disable_detail, platform.name), stringResource(Res.string.gwadmin_turn_off), destructive = true) { model.setEnabled(platform, false) }
        LunaGroup(title = null) {
            SwitchRow(on, null, platform.enabled, onCheckedChange = { checked -> confirm.ask(if (checked) onAsk else offAsk) }, enabled = busy == null)
            for (key in platform.envVars) {
                Divider()
                val preview = key.redactedValue?.takeIf { key.isSet && it.isNotBlank() }
                AdminValueRow(key.key, preview ?: stringResource(if (key.isSet) Res.string.gwadmin_key_set else Res.string.gwadmin_key_unset), mono = preview != null)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (platform.envVars.isNotEmpty()) {
                AdminPageKey(
                    stringResource(Res.string.gwadmin_platform_keys, platform.name), onClick = onKeys, enabled = busy == null, icon = Glyphs.KeyRound,
                    variant = if (platform.configured) ButtonVariant.Secondary else ButtonVariant.Primary,
                )
            }
            if (platform.enabled) {
                AdminPageKey(stringResource(Res.string.gwadmin_platform_test, platform.name), onClick = { model.test(platform) }, enabled = busy == null, loading = busy == "test:${platform.id}", variant = ButtonVariant.Secondary)
            }
        }
    }
}

/** A Telegram bot being made in Telegram itself: open it there, then say who may talk to it. */
@Composable
private fun TelegramWaiting(flow: TelegramFlow, title: String, busy: String?, forms: AdminFormState, model: MessagingViewModel) {
    val uri = LocalUriHandler.current
    val save = stringResource(Res.string.app_save)
    val allowTitle = stringResource(Res.string.gwadmin_telegram_allow)
    val allowDetail = stringResource(Res.string.gwadmin_telegram_allow_detail)
    val allowIds = stringResource(Res.string.gwadmin_telegram_ids)
    AdminWaiting(
        of = flow.setup.pairingId to flow.ready, title = title,
        words = stringResource(if (flow.ready) Res.string.gwadmin_telegram_ready else Res.string.gwadmin_telegram_waiting, flow.status?.botUsername ?: flow.setup.suggestedUsername),
    ) {
        if (flow.ready) {
            AdminSheetKey(allowTitle, enabled = busy == null, onClick = {
                forms.open(AdminForm(allowTitle, allowDetail, listOf(AdminField("ids", allowIds, initial = flow.status?.ownerUserId.orEmpty(), placeholder = "123456789")), save) { v ->
                    model.applyTelegram(v["ids"].orEmpty().split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() })
                })
            })
        } else {
            AdminSheetKey(stringResource(Res.string.gwadmin_telegram_open), onClick = { runCatching { uri.openUri(flow.setup.deepLink) } }, icon = Glyphs.ExternalLink)
        }
        AdminSheetKey(stringResource(Res.string.common_cancel), onClick = model::cancelTelegram, variant = ButtonVariant.Ghost)
    }
}

private val PairingRequest.who: String get() = userName.ifBlank { userId }
private val PairedUser.who: String get() = userName?.takeIf { it.isNotBlank() } ?: userId

/** The people who may write to Hermes, those who wait to first. Each opens a sheet with the one thing to decide about them. */
@Composable
private fun WhoMayWrite(pairing: Pairing?, busy: String?, confirm: AdminConfirmState, forms: AdminFormState, model: MessagingViewModel) {
    val codeTitle = stringResource(Res.string.gwadmin_pairing_code)
    val codeDetail = stringResource(Res.string.gwadmin_pairing_code_detail)
    val platformField = stringResource(Res.string.gwadmin_pairing_platform)
    val codeField = stringResource(Res.string.gwadmin_oauth_code)
    val approveWord = stringResource(Res.string.gwadmin_pairing_approve)
    var waiting by remember { mutableStateOf<PairingRequest?>(null) }
    var allowed by remember { mutableStateOf<PairedUser?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LunaGroupLabel(stringResource(Res.string.gwadmin_pairing))
        AdminHint(stringResource(Res.string.gwadmin_pairing_intro))
        for (request in pairing?.pending.orEmpty()) {
            AdminRow(
                request.who, listOf(request.platform, stringResource(Res.string.gwadmin_pairing_waiting, request.ageMinutes)).joinToString(", "),
                seed = request.userId, state = WorldMark(1f, PhaseTone.NeedsYou), lineInk = Theme[colors][eclipse],
                onClick = { waiting = request },
            )
        }
        for (user in pairing?.approved.orEmpty()) AdminRow(user.who, user.platform, seed = user.userId, onClick = { allowed = user })
        AdminRow(codeTitle, icon = Glyphs.KeyRound, wide = true, enabled = busy == null, onClick = {
            forms.open(AdminForm(codeTitle, codeDetail, listOf(AdminField("platform", platformField, placeholder = "telegram"), AdminField("code", codeField)), approveWord) { v ->
                model.approve(v["platform"].orEmpty().lowercase(), code = v["code"])
            })
        })
        if (!pairing?.pending.isNullOrEmpty()) {
            val clear = stringResource(Res.string.gwadmin_pairing_clear)
            val ask = AdminAsk(clear, stringResource(Res.string.gwadmin_pairing_clear_detail), clear, destructive = true, run = model::clearPending)
            AdminDangerWords(clear, onClick = { confirm.ask(ask) }, enabled = busy == null)
        }
    }
    AdminSheet(
        waiting, onDismiss = { waiting = null },
        keys = { request ->
            // One without an id can only be let in by its code.
            if (request.requestId.isNotBlank()) {
                AdminSheetKey(stringResource(Res.string.gwadmin_pairing_approve_named, request.who), enabled = busy == null, onClick = {
                    waiting = null
                    model.approve(request.platform, requestId = request.requestId)
                })
            }
            AdminSheetKey(stringResource(Res.string.common_cancel), onClick = { waiting = null }, variant = ButtonVariant.Ghost)
        },
    ) { request ->
        LunaSheetTitle(request.who, "${request.platform}, ${request.userId}", leading = { World(request.userId, size = 44.dp) })
        AdminSheetWords(stringResource(Res.string.gwadmin_pairing_approve_detail, request.who, request.platform))
    }
    AdminSheet(allowed, onDismiss = { allowed = null }) { user ->
        LunaSheetTitle(user.who, "${user.platform}, ${user.userId}", modifier = Modifier.padding(bottom = 4.dp), leading = { World(user.userId, size = 44.dp) })
        val revoke = stringResource(Res.string.gwadmin_pairing_revoke)
        val ask = AdminAsk(revoke, stringResource(Res.string.gwadmin_pairing_revoke_detail, user.who, user.platform), revoke, destructive = true) { model.revoke(user.platform, user.userId) }
        SheetAction(revoke, Glyphs.UserX, destructive = true, onClick = {
            allowed = null
            confirm.ask(ask)
        })
    }
}
