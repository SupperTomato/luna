package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.core.admin.AuxiliaryModels
import dev.hermeskotlin.core.admin.CredentialPool
import dev.hermeskotlin.core.admin.CustomEndpoint
import dev.hermeskotlin.core.admin.CustomEndpoints
import dev.hermeskotlin.core.admin.EndpointProbe
import dev.hermeskotlin.core.admin.OAuthProvider
import dev.hermeskotlin.core.admin.OAuthStart
import dev.hermeskotlin.core.admin.PooledKey
import dev.hermeskotlin.core.admin.ProvidersApi
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LogOut
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Stethoscope
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import dev.hermeskotlin.ui.settings.LunaValueRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** A model change the gateway held back until the user confirms a costly model. */
data class HeldModel(val provider: String, val model: String, val task: String?, val message: String)

/** An OAuth sign-in going on now: what to show the user, and its poll. */
data class OAuthSignIn(val provider: OAuthProvider, val start: OAuthStart)

data class ProvidersUiState(
    val endpoints: CustomEndpoints? = null,
    val auxiliary: AuxiliaryModels? = null,
    val pool: List<CredentialPool>? = null,
    val oauth: List<OAuthProvider>? = null,
    val loadError: AdminNotice? = null,
    val detailErrors: List<AdminNotice> = emptyList(),
    val loading: Boolean = false,
    val probe: EndpointProbe? = null,
    val held: HeldModel? = null,
    val signIn: OAuthSignIn? = null,
)

/**
 * Where the profile's models come from: OpenAI-compatible endpoints (the LAN gateway, say), the default and
 * side-task models, pooled keys and OAuth sign-ins. Keys only go out; what comes back is the gateway's masked preview.
 */
class ProvidersViewModel(private val api: ProvidersApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(ProvidersUiState())
    val state: StateFlow<ProvidersUiState> = _state.asStateFlow()
    private var poller: Job? = null
    private var details: Job? = null

    override fun reset() {
        details?.cancel()
        poller?.cancel()
        _state.value = ProvidersUiState()
    }

    override fun refresh() {
        details?.cancel()
        _state.update { it.copy(loading = true, loadError = null, detailErrors = emptyList(), auxiliary = null, pool = null, oauth = null) }
        load({ url, p -> api.customEndpoints(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { endpoints ->
            _state.update { it.copy(endpoints = endpoints) }
            readRest()
        }
    }

    /** The other sections, each on its own: one a gateway doesn't have leaves the others. */
    private fun readRest() {
        val url = gateway ?: return
        val p = profile
        details = viewModelScope.launch {
            fun <T> section(result: ApiResult<T>): T? {
                if (result is ApiResult.Success) return result.value
                failure(result)?.let { error -> _state.update { it.copy(detailErrors = (it.detailErrors + error).distinct()) } }
                return null
            }
            val auxiliary = api.auxiliaryModels(url, p)
            if (!isActive || gateway != url || profile != p) return@launch
            val tasks = section(auxiliary)
            _state.update { it.copy(auxiliary = tasks) }
            val pool = api.credentialPool(url, p)
            if (!isActive || gateway != url || profile != p) return@launch
            val keys = section(pool)
            _state.update { it.copy(pool = keys) }
            val oauth = api.oauthProviders(url, p)
            if (!isActive || gateway != url || profile != p) return@launch
            val accounts = section(oauth)
            _state.update { it.copy(oauth = accounts, loading = false) }
        }
    }

    fun probe(name: String, baseUrl: String, model: String, apiKey: String?) =
        act("probe", { url, _ -> api.probeEndpoint(url, name, baseUrl, model, apiKey) }) { probe -> _state.update { it.copy(probe = probe) } }

    fun saveEndpoint(name: String, baseUrl: String, model: String, apiKey: String?, makeDefault: Boolean) =
        act("save-endpoint", { url, p -> api.saveEndpoint(url, p, name, baseUrl, model, apiKey, makeDefault) }) {
            notify(AdminNotice(res = Res.string.gwadmin_endpoint_saved, args = listOf(name)))
            refresh()
        }

    fun activate(id: String) = act("activate:$id", { url, p -> api.activateEndpoint(url, p, id) }) {
        notify(AdminNotice(res = Res.string.gwadmin_endpoint_activated, args = listOf(id)))
        refresh()
    }

    fun deleteEndpoint(id: String) = act("delete:$id", { url, p -> api.deleteEndpoint(url, p, id) }) {
        notify(AdminNotice(res = Res.string.gwadmin_endpoint_deleted, args = listOf(id)))
        refresh()
    }

    /** Sets the default model ([task] null) or a side task's; a costly one is held for [confirmHeld]. */
    fun setModel(provider: String, model: String, task: String?, confirmed: Boolean = false) =
        act("model", { url, p -> api.setModel(url, p, provider, model, task, confirmed) }) { result ->
            if (result.confirmRequired) {
                _state.update { it.copy(held = HeldModel(provider, model, task, result.confirmMessage.orEmpty())) }
            } else {
                _state.update { it.copy(held = null) }
                notify(AdminNotice(res = Res.string.gwadmin_model_saved, args = listOf(model)))
                refresh()
            }
        }

    fun confirmHeld() {
        val held = _state.value.held ?: return
        _state.update { it.copy(held = null) }
        setModel(held.provider, held.model, held.task, confirmed = true)
    }

    fun dropHeld() = _state.update { it.copy(held = null) }

    fun addPooledKey(provider: String, apiKey: String, label: String?) =
        act("pool-add", { url, p -> api.addPooledKey(url, p, provider, apiKey, label) }) {
            notify(AdminNotice(res = Res.string.gwadmin_pool_added, args = listOf(provider)))
            refresh()
        }

    fun removePooledKey(provider: String, index: Int) =
        act("pool-remove", { url, p -> api.removePooledKey(url, p, provider, index) }) {
            notify(AdminNotice(res = Res.string.gwadmin_pool_removed, args = listOf(provider)))
            refresh()
        }

    fun signIn(provider: OAuthProvider) = act("oauth:${provider.id}", { url, p -> api.startOAuth(url, p, provider.id) }) { start ->
        _state.update { it.copy(signIn = OAuthSignIn(provider, start)) }
        pollSignIn()
    }

    /** The code a PKCE sign-in's page showed, pasted back. */
    fun submitCode(code: String) {
        val signIn = _state.value.signIn ?: return
        act("oauth-code", { url, p -> api.submitOAuthCode(url, p, signIn.provider.id, signIn.start.sessionId, code) }) { }
    }

    fun cancelSignIn() {
        val signIn = _state.value.signIn ?: return
        poller?.cancel()
        _state.update { it.copy(signIn = null) }
        val url = gateway ?: return
        viewModelScope.launch { api.cancelOAuth(url, signIn.start.sessionId) }
    }

    fun signOut(provider: OAuthProvider) = act("signout:${provider.id}", { url, p -> api.disconnectOAuth(url, p, provider.id) }) {
        notify(AdminNotice(res = Res.string.gwadmin_oauth_signed_out, args = listOf(provider.name)))
        refresh()
    }

    private fun pollSignIn() {
        val url = gateway ?: return
        val p = profile
        poller?.cancel()
        poller = viewModelScope.launch {
            repeat(MAX_POLLS) {
                delay(POLL_MS)
                val signIn = _state.value.signIn ?: return@launch
                val read = api.pollOAuth(url, p, signIn.provider.id, signIn.start.sessionId)
                if (!isActive || gateway != url || profile != p || _state.value.signIn !== signIn) return@launch
                val poll = (read as? ApiResult.Success)?.value
                when {
                    read !is ApiResult.Success && read !is ApiResult.Unavailable -> {
                        _state.update { it.copy(signIn = null) }
                        failure(read)?.let(::notify)
                        return@launch
                    }
                    poll == null || poll.pending -> Unit
                    poll.approved -> {
                        _state.update { it.copy(signIn = null) }
                        notify(AdminNotice(res = Res.string.gwadmin_oauth_signed_in, args = listOf(signIn.provider.name)))
                        refresh()
                        return@launch
                    }
                    else -> {
                        _state.update { it.copy(signIn = null) }
                        notify(AdminNotice(raw = poll.errorMessage ?: poll.status, error = true))
                        return@launch
                    }
                }
            }
            _state.update { it.copy(signIn = null) }
            notify(AdminNotice(res = Res.string.gwadmin_oauth_timed_out, error = true))
        }
    }

    companion object {
        private const val POLL_MS = 2_000L
        private const val MAX_POLLS = 300
    }
}

@Composable
internal fun ProvidersPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: ProvidersViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = key(gateway, profile) { rememberAdminConfirm() }
    val forms = key(gateway, profile) { rememberAdminForm() }
    val uri = LocalUriHandler.current
    val w = ProviderWords.current()
    // Which endpoint's page is open, by its id, and which account or pooled key's sheet.
    var open by rememberSaveable(gateway, profile) { mutableStateOf<String?>(null) }
    var account by remember(gateway, profile) { mutableStateOf<String?>(null) }
    var pooled by remember(gateway, profile) { mutableStateOf<PooledEntry?>(null) }
    AdminEntryOver(
        state.endpoints?.endpoints?.firstOrNull { it.id == open }, onClose = { open = null },
        entry = { EndpointPage(it, notice, busy, confirm, model, onBack = { open = null }) },
    ) {
        AdminScaffold(stringResource(Res.string.gwadmin_providers), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
            val endpoints = state.endpoints
            val error = state.loadError
            if (endpoints == null) {
                if (error != null) {
                    AdminLoadError(error, model::refresh)
                } else {
                    AdminStatementLoading()
                    AdminRowsLoading()
                }
                return@AdminScaffold
            }
            AdminNews(notice)
            AdminNoticeLine(error)
            state.detailErrors.forEach { AdminNoticeLine(it) }
            state.signIn?.let { signIn -> SignInPane(signIn, busy, onOpen = { runCatching { uri.openUri(it) } }, onCode = { forms.open(w.codeForm(model::submitCode)) }, onCancel = model::cancelSignIn) }
            val current = endpoints.current
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AdminStatement(
                    current.model.ifBlank { current.provider }.ifBlank { "?" },
                    listOf(stringResource(Res.string.gwadmin_default_model), current.provider).filter { it.isNotBlank() }.joinToString(", "),
                )
                Button(
                    stringResource(Res.string.gwadmin_model_change),
                    onClick = { forms.open(w.modelForm(null, current.provider, current.model) { provider, m -> model.setModel(provider, m, null) }) },
                    modifier = Modifier.padding(horizontal = LunaHermesInset), variant = ButtonVariant.Secondary, enabled = busy == null, loading = busy == "model",
                )
            }
            state.oauth?.takeIf { it.isNotEmpty() }?.let { providers ->
                LunaGroup(stringResource(Res.string.gwadmin_oauth), flat = true) {
                    for (provider in providers) {
                        AdminRow(provider.name.ifBlank { provider.id }, accountState(provider), seed = provider.id, state = if (provider.signedIn) WorldMark(1f, PhaseTone.Lit) else null, onClick = { account = provider.id })
                    }
                }
            }
            LunaGroup(stringResource(Res.string.gwadmin_endpoints), flat = true) {
                AdminHint(stringResource(Res.string.gwadmin_endpoints_intro))
                for (endpoint in endpoints.endpoints) {
                    AdminRow(
                        endpoint.name.ifBlank { endpoint.id },
                        listOfNotNull(stringResource(Res.string.gwadmin_endpoint_current).takeIf { endpoint.isCurrent }, endpoint.model.takeIf { it.isNotBlank() }).joinToString(", "),
                        seed = endpoint.id, state = if (endpoint.isCurrent) WorldMark(1f, PhaseTone.Lit) else null,
                        onClick = { open = endpoint.id },
                    )
                }
                AdminRow(stringResource(Res.string.gwadmin_endpoint_add), icon = Glyphs.Plus, wide = true, onClick = {
                    forms.open(w.endpointForm { name, base, m, key, makeDefault -> model.saveEndpoint(name, base, m, key, makeDefault) })
                })
                AdminRow(
                    stringResource(Res.string.gwadmin_endpoint_probe), stringResource(Res.string.gwadmin_endpoint_probe_detail), icon = Glyphs.Stethoscope, wide = true,
                    enabled = busy == null, end = if (busy == "probe") { { Spinner(Modifier.size(18.dp)) } } else null,
                    onClick = { forms.open(w.probeForm { name, base, m, key -> model.probe(name, base, m, key) }) },
                )
                state.probe?.let { probe ->
                    AdminOutcome(
                        listOfNotNull(
                            stringResource(if (probe.ok) Res.string.gwadmin_probe_ok else Res.string.gwadmin_probe_failed), probe.message,
                            probe.models.take(12).joinToString(", ").takeIf { it.isNotBlank() },
                        ).joinToString("\n"),
                        running = false, failed = !probe.ok,
                        modifier = Modifier.padding(start = AdminWorldWords, end = LunaHermesInset, bottom = 8.dp),
                    )
                }
            }
            state.auxiliary?.takeIf { it.tasks.isNotEmpty() }?.let { aux ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LunaGroupLabel(stringResource(Res.string.gwadmin_aux_models))
                    AdminHint(stringResource(Res.string.gwadmin_aux_intro))
                    LunaGroup(title = null) {
                        aux.tasks.forEachIndexed { i, task ->
                            if (i > 0) Divider()
                            LunaValueRow(task.label ?: task.task, task.hint, listOf(task.model, task.provider).filter { it.isNotBlank() }.joinToString(", "), onClick = {
                                forms.open(w.modelForm(task.label ?: task.task, task.provider, task.model) { provider, m -> model.setModel(provider, m, task.task) })
                            })
                        }
                    }
                }
            }
            // Mixture-of-agents presets and per-model capabilities (ModelsAdminSections.kt).
            ModelsAdminSections(gateway, profile, current.provider, current.model)
            state.pool?.let { pools ->
                LunaGroup(stringResource(Res.string.gwadmin_pool), flat = true) {
                    AdminHint(stringResource(Res.string.gwadmin_pool_intro))
                    for (pool in pools) for (entry in pool.entries) {
                        AdminRow(
                            entry.label.ifBlank { pool.provider }, listOf(pool.provider, entry.source, entry.lastStatus.orEmpty()).filter { it.isNotBlank() }.joinToString(", "),
                            seed = pool.provider, onClick = { pooled = PooledEntry(pool.provider, entry) },
                        )
                    }
                    AdminRow(stringResource(Res.string.gwadmin_pool_add), icon = Glyphs.Plus, wide = true, onClick = {
                        forms.open(w.poolForm { provider, key, label -> model.addPooledKey(provider, key, label) })
                    })
                }
            }
        }
    }
    AccountSheet(state.oauth?.firstOrNull { it.id == account }, free = busy == null && state.signIn == null, confirm, onDismiss = { account = null }, onSignIn = model::signIn, onSignOut = model::signOut)
    AdminSheet(pooled, onDismiss = { pooled = null }) { one ->
        LunaSheetTitle(one.key.label.ifBlank { one.provider }, listOf(one.provider, one.key.source, one.key.lastStatus.orEmpty()).filter { it.isNotBlank() }.joinToString(", "), leading = { World(one.provider, size = 44.dp) })
        if (one.key.tokenPreview.isNotBlank()) LunaSheetCard { AdminValueRow(stringResource(Res.string.gwadmin_field_api_key), one.key.tokenPreview, mono = true) }
        val remove = stringResource(Res.string.gwadmin_pool_remove)
        val ask = AdminAsk(remove, stringResource(Res.string.gwadmin_pool_remove_detail, one.key.label, one.provider), stringResource(Res.string.common_remove), destructive = true) {
            model.removePooledKey(one.provider, one.key.index)
        }
        SheetAction(remove, Glyphs.Trash2, destructive = true, onClick = {
            pooled = null
            confirm.ask(ask)
        })
    }
    // A costly model is held back until it is said to be meant.
    val held = state.held
    AdminAskSheet(
        held?.let { AdminAsk(stringResource(Res.string.gwadmin_model_confirm_title), listOf(it.model, it.message).filter { words -> words.isNotBlank() }.joinToString("\n"), stringResource(Res.string.gwadmin_model_confirm), run = model::confirmHeld) },
        onDismiss = { model.dropHeld() },
        onConfirm = { it.run() },
    )
    AdminFormDialog(forms.form, forms::dismiss)
    AdminConfirmSheet(confirm)
}

/** One pooled key and whose it is. */
private class PooledEntry(val provider: String, val key: PooledKey)

/** What an account's row says: whether it is signed in, or how one signs in to it. */
@Composable
private fun accountState(provider: OAuthProvider): String = when {
    provider.statusUnavailable -> stringResource(Res.string.model85_sign_in_unknown)
    provider.inherited -> stringResource(Res.string.model85_sign_in_inherited)
    provider.freeTier -> stringResource(Res.string.pt4_free_tier)
    provider.signedIn -> stringResource(Res.string.gwadmin_oauth_signed_in_state)
    !provider.canSignInHere -> stringResource(Res.string.gwadmin_oauth_not_here)
    else -> stringResource(Res.string.gwadmin_oauth_signed_out_state)
}

/** One account: how it stands, and signing in or out; for one that only signs in on the gateway itself, the command that does. */
@Composable
private fun AccountSheet(account: OAuthProvider?, free: Boolean, confirm: AdminConfirmState, onDismiss: () -> Unit, onSignIn: (OAuthProvider) -> Unit, onSignOut: (OAuthProvider) -> Unit) {
    AdminSheet(
        account, onDismiss,
        keys = { provider ->
            if (provider.canSignInHere && !provider.signedIn && !provider.statusUnavailable) {
                AdminSheetKey(stringResource(Res.string.gwadmin_oauth_sign_in, provider.name.ifBlank { provider.id }), enabled = free, onClick = {
                    onDismiss()
                    onSignIn(provider)
                })
            }
        },
    ) { provider ->
        LunaSheetTitle(provider.name.ifBlank { provider.id }, accountState(provider), leading = { World(provider.id, size = 44.dp) })
        val command = provider.cliCommand
        if (!provider.signedIn && !provider.canSignInHere && !command.isNullOrBlank()) AdminCodeLine(command, Modifier.padding(horizontal = LunaSheetCardEdge))
        if (provider.signedIn && provider.disconnectable && !provider.inherited) {
            val out = stringResource(Res.string.gwadmin_oauth_sign_out)
            val ask = AdminAsk(out, stringResource(Res.string.gwadmin_oauth_sign_out_detail, provider.name), out, destructive = true) { onSignOut(provider) }
            SheetAction(out, Glyphs.LogOut, destructive = true, onClick = {
                onDismiss()
                confirm.ask(ask)
            })
        }
    }
}

/** One endpoint's page: where it is, what it serves and with which key, then making it the one in use and taking it away. */
@Composable
private fun EndpointPage(endpoint: CustomEndpoint, notice: AdminNotice?, busy: String?, confirm: AdminConfirmState, model: ProvidersViewModel, onBack: () -> Unit) {
    val name = endpoint.name.ifBlank { endpoint.id }
    AdminPage(
        name, onBack, subtitle = stringResource(Res.string.gwadmin_endpoint_current).takeIf { endpoint.isCurrent }, loading = busy != null,
        actions = { AdminHeadWorld(endpoint.id, if (endpoint.isCurrent) WorldMark(1f, PhaseTone.Lit) else null) },
    ) {
        AdminNews(notice)
        LunaGroup(title = null) {
            AdminValueRow(stringResource(Res.string.gwadmin_field_base_url), endpoint.baseUrl, mono = true)
            Divider()
            AdminValueRow(stringResource(Res.string.gwadmin_field_model), endpoint.model.ifBlank { "?" })
            Divider()
            val preview = endpoint.apiKeyPreview?.takeIf { endpoint.hasApiKey && it.isNotBlank() }
            AdminValueRow(
                stringResource(Res.string.gwadmin_field_api_key),
                preview ?: stringResource(if (endpoint.hasApiKey) Res.string.gwadmin_key_set else Res.string.gwadmin_key_unset), mono = preview != null,
            )
            if (endpoint.models.size > 1) {
                Divider()
                AdminValueRow(stringResource(Res.string.moon_admin_models_offered), endpoint.models.joinToString("\n"))
            }
        }
        if (!endpoint.isCurrent) {
            val use = stringResource(Res.string.gwadmin_endpoint_use)
            val ask = AdminAsk(use, stringResource(Res.string.gwadmin_endpoint_use_detail, name), use) { model.activate(endpoint.id) }
            AdminPageKey(use, onClick = { confirm.ask(ask) }, enabled = busy == null)
        }
        val remove = stringResource(Res.string.gwadmin_endpoint_delete)
        val ask = AdminAsk(remove, stringResource(Res.string.gwadmin_endpoint_delete_detail, name), stringResource(Res.string.common_remove), destructive = true) { model.deleteEndpoint(endpoint.id) }
        AdminDangerWords(remove, onClick = { confirm.ask(ask) }, enabled = busy == null)
    }
}

/** The sign-in that is going on: the page to open, the code to type there or to bring back. */
@Composable
private fun SignInPane(signIn: OAuthSignIn, busy: String?, onOpen: (String) -> Unit, onCode: () -> Unit, onCancel: () -> Unit) {
    val pkce = signIn.start.flow == "pkce"
    val page = signIn.start.verificationUrl ?: signIn.start.authUrl
    AdminWaiting(
        of = signIn.start.sessionId,
        title = stringResource(Res.string.gwadmin_oauth_signing_in, signIn.provider.name),
        words = stringResource(if (pkce) Res.string.gwadmin_oauth_pkce_hint else Res.string.gwadmin_oauth_device_hint),
        code = signIn.start.userCode,
    ) {
        if (page != null) AdminSheetKey(stringResource(Res.string.gwadmin_oauth_open), onClick = { onOpen(page) }, icon = Glyphs.ExternalLink)
        if (pkce) AdminSheetKey(stringResource(Res.string.gwadmin_oauth_paste), onClick = onCode, variant = ButtonVariant.Secondary, enabled = busy == null)
        AdminSheetKey(stringResource(Res.string.common_cancel), onClick = onCancel, variant = ButtonVariant.Ghost)
    }
}

/** The words the page's forms need, read once per composition so the forms can be built outside it. */
private class ProviderWords(
    val provider: String, val model: String, val modelTitle: String, val modelDetail: String, val save: String,
    val endpointTitle: String, val endpointDetail: String, val name: String, val baseUrl: String, val apiKey: String,
    val apiKeyHint: String, val makeDefault: String, val yes: String, val no: String, val probe: String, val probeDetail: String,
    val poolTitle: String, val poolDetail: String, val label: String, val codeTitle: String, val codeDetail: String, val code: String,
    val send: String, val auxTitle: String,
) {
    fun modelForm(task: String?, provider: String, model: String, onSave: (String, String) -> Unit) = AdminForm(
        title = task?.let { auxTitle.replace("%1\$s", it) } ?: modelTitle,
        message = modelDetail,
        fields = listOf(AdminField("provider", this.provider, initial = provider), AdminField("model", this.model, initial = model)),
        confirm = save,
    ) { onSave(it["provider"].orEmpty(), it["model"].orEmpty()) }

    fun endpointForm(onSave: (String, String, String, String?, Boolean) -> Unit) = AdminForm(
        title = endpointTitle,
        message = endpointDetail,
        fields = listOf(
            AdminField("name", name, placeholder = "lan-gateway"),
            AdminField("base", baseUrl, placeholder = "https://host:port/v1"),
            AdminField("model", model),
            AdminField("key", apiKey, password = true, required = false, supporting = apiKeyHint),
            AdminField("default", makeDefault, options = listOf(no, yes)),
        ),
        confirm = save,
    ) { onSave(it["name"].orEmpty(), it["base"].orEmpty(), it["model"].orEmpty(), it["key"]?.takeIf { k -> k.isNotBlank() }, it["default"] == yes) }

    fun probeForm(onProbe: (String, String, String, String?) -> Unit) = AdminForm(
        title = probe,
        message = probeDetail,
        fields = listOf(
            AdminField("base", baseUrl, placeholder = "https://host:port/v1"),
            AdminField("model", model, required = false),
            AdminField("key", apiKey, password = true, required = false),
        ),
        confirm = probe,
    ) { onProbe("probe", it["base"].orEmpty(), it["model"].orEmpty(), it["key"]?.takeIf { k -> k.isNotBlank() }) }

    fun poolForm(onAdd: (String, String, String?) -> Unit) = AdminForm(
        title = poolTitle,
        message = poolDetail,
        fields = listOf(AdminField("provider", provider, placeholder = "openrouter"), AdminField("key", apiKey, password = true), AdminField("label", label, required = false)),
        confirm = save,
    ) { onAdd(it["provider"].orEmpty().lowercase(), it["key"].orEmpty(), it["label"]) }

    fun codeForm(onSend: (String) -> Unit) = AdminForm(codeTitle, codeDetail, listOf(AdminField("code", code, password = true)), send) { onSend(it["code"].orEmpty()) }

    companion object {
        @Composable
        fun current() = ProviderWords(
            provider = stringResource(Res.string.gwadmin_field_provider),
            model = stringResource(Res.string.gwadmin_field_model),
            modelTitle = stringResource(Res.string.gwadmin_model_change),
            modelDetail = stringResource(Res.string.gwadmin_model_change_detail),
            save = stringResource(Res.string.app_save),
            endpointTitle = stringResource(Res.string.gwadmin_endpoint_add),
            endpointDetail = stringResource(Res.string.gwadmin_endpoint_add_detail),
            name = stringResource(Res.string.gwadmin_field_name),
            baseUrl = stringResource(Res.string.gwadmin_field_base_url),
            apiKey = stringResource(Res.string.gwadmin_field_api_key),
            apiKeyHint = stringResource(Res.string.gwadmin_field_api_key_hint),
            makeDefault = stringResource(Res.string.gwadmin_field_make_default),
            yes = stringResource(Res.string.gwadmin_yes),
            no = stringResource(Res.string.gwadmin_no),
            probe = stringResource(Res.string.gwadmin_endpoint_probe),
            probeDetail = stringResource(Res.string.gwadmin_endpoint_probe_detail),
            poolTitle = stringResource(Res.string.gwadmin_pool_add),
            poolDetail = stringResource(Res.string.gwadmin_pool_add_detail),
            label = stringResource(Res.string.gwadmin_field_label),
            codeTitle = stringResource(Res.string.gwadmin_oauth_paste),
            codeDetail = stringResource(Res.string.gwadmin_oauth_paste_detail),
            code = stringResource(Res.string.gwadmin_oauth_code),
            send = stringResource(Res.string.gwadmin_send),
            auxTitle = stringResource(Res.string.gwadmin_aux_change),
        )
    }
}
