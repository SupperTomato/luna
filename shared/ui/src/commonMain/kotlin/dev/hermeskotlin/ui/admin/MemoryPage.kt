package dev.hermeskotlin.ui.admin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.core.admin.MemoryAdminApi
import dev.hermeskotlin.core.admin.MemoryProvider
import dev.hermeskotlin.core.admin.MemoryProviderConfig
import dev.hermeskotlin.core.admin.MemoryStatus
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class MemoryUiState(
    val status: MemoryStatus? = null,
    val loadError: AdminNotice? = null,
    val loading: Boolean = false,
    /** A provider's settings, read to edit them. */
    val config: MemoryProviderConfig? = null,
)

/** The profile's memory provider: switch it, set it up, edit its settings, or erase the built-in memory. */
class MemoryViewModel(private val api: MemoryAdminApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(MemoryUiState())
    val state: StateFlow<MemoryUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = MemoryUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.status(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { status ->
            _state.update { it.copy(status = status, loading = false) }
        }
    }

    fun use(provider: String) = act("use:$provider", { url, p -> api.setProvider(url, p, provider) }) {
        notify(AdminNotice(res = Res.string.gwadmin_memory_switched, args = listOf(provider.ifBlank { "built-in" })))
        refresh()
    }

    fun setUp(provider: String) = act("setup:$provider", { url, p -> api.setUp(url, p, provider) }) {
        notify(AdminNotice(res = Res.string.gwadmin_memory_setup_done, args = listOf(provider)))
        refresh()
    }

    fun openConfig(provider: String) = act("config:$provider", { url, p -> api.config(url, p, provider) }) { config ->
        _state.update { it.copy(config = config.copy(name = config.name.ifBlank { provider })) }
    }

    fun closeConfig() = _state.update { it.copy(config = null) }

    /** Saves typed values (a blank secret keeps the stored one) and makes the provider the active one. */
    fun saveConfig(config: MemoryProviderConfig, values: Map<String, String>) {
        val secrets = config.fields.filter { it.secret }.map { it.key }.toSet()
        val sent = values.filter { (k, v) -> k !in secrets || v.isNotBlank() }
        act("save-config", { url, p -> api.saveConfig(url, p, config.name, sent) }) {
            _state.update { it.copy(config = null) }
            notify(AdminNotice(res = Res.string.gwadmin_memory_saved, args = listOf(config.label.ifBlank { config.name })))
            refresh()
        }
    }

    fun eraseBuiltin(target: String, reviewed: MemoryStatus) {
        if (_state.value.status !== reviewed || !reviewed.canReset) return
        act("reset", { url, p ->
            when (val result = api.reset(url, p, target, reviewed)) {
                ApiResult.SessionExpired -> ApiResult.SessionExpired
                else -> ApiResult.Success(result)
            }
        }) { result ->
            if (_state.value.status !== reviewed) return@act
            val message = when {
                result is ApiResult.Success -> Res.string.gwadmin_memory_reset_done
                result is ApiResult.Failed && result.status == 409 -> Res.string.mem86_reset_changed
                result is ApiResult.Failed && result.status in listOf(404, 405, 428) -> Res.string.mem86_update
                else -> Res.string.mem85_unconfirmed
            }
            notify(AdminNotice(res = message, error = result !is ApiResult.Success))
            refresh()
        }
    }
}

/**
 * Memory: what Hermes remembers with, said first, then every provider there is, each with a sheet that switches to it, sets
 * it up or opens its settings, then what waits, how full it is and how it learns (memorybots/, agents4/).
 */
@Composable
internal fun MemoryPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: MemoryViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    // Staged memory and skill writes waiting for a yes (memorybots/PendingWritesPage.kt); the sizes are read again after.
    var waitingOpen by rememberSaveable { mutableStateOf(false) }
    val closeWaiting = {
        waitingOpen = false
        model.refresh()
    }
    if (!waitingOpen) AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val forms = rememberAdminForm()
    val keepSecret = stringResource(Res.string.gwadmin_memory_secret_keep)
    val save = stringResource(Res.string.app_save)
    // A provider's settings as a form once they're read; a secret starts blank and stays as it is unless typed.
    LaunchedEffect(state.config) {
        val config = state.config ?: return@LaunchedEffect
        forms.open(
            AdminForm(
                title = config.label.ifBlank { config.name },
                message = null,
                fields = config.fields.map { f ->
                    AdminField(
                        key = f.key,
                        label = f.label.ifBlank { f.key },
                        placeholder = f.placeholder.takeIf { it.isNotBlank() },
                        initial = if (f.secret) "" else f.text,
                        password = f.secret,
                        required = f.required && !(f.secret && f.isSet),
                        supporting = listOfNotNull(f.description.takeIf { it.isNotBlank() }, keepSecret.takeIf { f.secret && f.isSet }).joinToString(" "),
                        options = f.options.map { it.value }.ifEmpty { if (f.kind == "boolean") listOf("true", "false") else emptyList() },
                    )
                },
                confirm = save,
            ) { values -> model.saveConfig(config, values) },
        )
    }
    var picked by remember(gateway, profile) { mutableStateOf<String?>(null) }
    AdminEntryOver(
        true.takeIf { waitingOpen }, onClose = closeWaiting,
        entry = { dev.hermeskotlin.ui.memorybots.PendingWritesPage(gateway, profile, onBack = closeWaiting, onSessionExpired = onSessionExpired) },
    ) {
        AdminScaffold(stringResource(Res.string.gwadmin_memory_title), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
            val status = state.status
            val error = state.loadError
            if (status == null) {
                if (error != null) {
                    AdminLoadError(error, model::refresh)
                } else {
                    AdminStatementLoading()
                    AdminRowsLoading()
                }
                return@AdminScaffold
            }
            AdminNews(notice)
            AdminStatement(
                if (status.active.isBlank()) stringResource(Res.string.moon_admin_memory_own) else stringResource(Res.string.moon_admin_memory_with, status.active),
                stringResource(Res.string.gwadmin_memory_builtin_detail),
            )
            LunaGroup(stringResource(Res.string.gwadmin_memory_providers), flat = true) {
                val builtin = stringResource(Res.string.gwadmin_memory_builtin)
                val use = stringResource(Res.string.gwadmin_memory_use)
                val ask = AdminAsk(use, stringResource(Res.string.gwadmin_memory_use_detail, builtin), use) { model.use("") }
                val alone = status.active.isBlank()
                AdminRow(
                    builtin, if (alone) stringResource(Res.string.gwadmin_memory_active) else use, seed = "builtin", state = if (alone) WorldMark(1f, PhaseTone.Lit) else null,
                    enabled = busy == null, onClick = { confirm.ask(ask) }.takeIf { !alone },
                )
                for (provider in status.providers) {
                    val active = provider.name == status.active
                    AdminRow(
                        provider.name, if (active) stringResource(Res.string.gwadmin_memory_active) else memoryState(provider), more = provider.description,
                        seed = provider.name, state = if (active) WorldMark(1f, PhaseTone.Lit) else null, onClick = { picked = provider.name },
                    )
                }
            }
            // The waiting-for-you row, fill gauges, learning switches and a scoped reset (memorybots/MemoryLearningSections.kt).
            dev.hermeskotlin.ui.memorybots.MemoryBotsMemorySections(gateway, profile, status, resetting = busy == "reset", onReset = { model.eraseBuiltin(it, status) }, onOpenWaiting = { waitingOpen = true })
            // Search what the bots remember about one topic and forget the ticked entries (agents4/ForgetTopicPage.kt).
            dev.hermeskotlin.ui.agents4.ForgetTopicEntry(gateway, profile)
        }
    }
    ProviderSheet(state.status?.providers?.firstOrNull { it.name == picked }, active = state.status?.active, free = busy == null, confirm, model, onDismiss = { picked = null })
    AdminFormDialog(forms.form) {
        forms.dismiss()
        model.closeConfig()
    }
    AdminConfirmSheet(confirm)
}

/** What the gateway says of a provider that isn't in use: whether it could be, or what it lacks. */
@Composable
private fun memoryState(provider: MemoryProvider): String = when (provider.status) {
    "ready" -> stringResource(Res.string.moon_admin_memory_ready)
    "needs_config" -> stringResource(Res.string.moon_admin_memory_needs_settings)
    "unavailable" -> stringResource(Res.string.moon_admin_memory_needs_setup)
    "missing" -> stringResource(Res.string.moon_admin_memory_missing)
    else -> provider.status.replace('_', ' ')
}

/** One provider: switching to it once it is ready, setting it up before that, and its settings. */
@Composable
private fun ProviderSheet(provider: MemoryProvider?, active: String?, free: Boolean, confirm: AdminConfirmState, model: MemoryViewModel, onDismiss: () -> Unit) {
    AdminSheet(
        provider, onDismiss,
        keys = { one ->
            if (one.name != active && one.status == "ready") {
                val use = stringResource(Res.string.gwadmin_memory_use)
                val ask = AdminAsk(use, stringResource(Res.string.gwadmin_memory_use_detail, one.name), use) { model.use(one.name) }
                AdminSheetKey(stringResource(Res.string.gwadmin_memory_use_named, one.name), enabled = free, onClick = {
                    onDismiss()
                    confirm.ask(ask)
                })
            } else if (!one.available && one.status != "missing") {
                val setUp = stringResource(Res.string.gwadmin_memory_setup)
                val ask = AdminAsk(setUp, stringResource(Res.string.gwadmin_memory_setup_detail, one.name), setUp) { model.setUp(one.name) }
                AdminSheetKey(stringResource(Res.string.gwadmin_memory_setup_named, one.name), enabled = free, onClick = {
                    onDismiss()
                    confirm.ask(ask)
                })
            }
        },
    ) { one ->
        LunaSheetTitle(one.name, if (one.name == active) stringResource(Res.string.gwadmin_memory_active) else memoryState(one), leading = { World(one.name, size = 44.dp) })
        if (one.description.isNotBlank()) AdminSheetWords(one.description)
        SheetAction(stringResource(Res.string.gwadmin_memory_settings, one.name), Glyphs.SlidersHorizontal, onClick = {
            onDismiss()
            model.openConfig(one.name)
        })
    }
}
