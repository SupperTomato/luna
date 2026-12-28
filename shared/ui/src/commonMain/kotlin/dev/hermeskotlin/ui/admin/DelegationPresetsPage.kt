package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.core.admin.DelegationPresets
import dev.hermeskotlin.core.admin.DelegationPresetsApi
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class PresetsUiState(val presets: DelegationPresets? = null, val loading: Boolean = false, val loadError: AdminNotice? = null)

/** The advanced-delegation plugin's route presets: switch, save the current setup, rename, delete. */
class DelegationPresetsViewModel(private val api: DelegationPresetsApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(PresetsUiState())
    val state: StateFlow<PresetsUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = PresetsUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.list(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { presets ->
            _state.update { it.copy(presets = presets, loading = false) }
        }
    }

    private fun changed(presets: DelegationPresets, notice: AdminNotice) {
        _state.update { it.copy(presets = presets) }
        notify(notice)
    }

    fun use(name: String) = act("use:$name", { url, p -> api.use(url, p, name) }) { changed(it, AdminNotice(res = Res.string.gwa3_presets_used, args = listOf(name))) }

    fun save(name: String) {
        val overwrite = _state.value.presets?.names?.contains(name.trim()) == true
        act("save", { url, p -> api.save(url, p, name, overwrite) }) { changed(it, AdminNotice(res = Res.string.gwa3_presets_saved, args = listOf(name.trim()))) }
    }

    fun rename(name: String, newName: String) = act("rename:$name", { url, p -> api.rename(url, p, name, newName) }) {
        changed(it, AdminNotice(res = Res.string.gwa3_presets_renamed, args = listOf(newName.trim())))
    }

    fun delete(name: String) = act("delete:$name", { url, p -> api.delete(url, p, name) }) { changed(it, AdminNotice(res = Res.string.gwa3_presets_deleted, args = listOf(name))) }
}

/** Delegation presets: which one subagents are routed by, said first, then all of them, each with a sheet that switches to it, renames it or lets it go. */
@Composable
internal fun DelegationPresetsPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: DelegationPresetsViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val forms = rememberAdminForm()
    var picked by remember(gateway, profile) { mutableStateOf<String?>(null) }
    AdminScaffold(stringResource(Res.string.gwa3_presets), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
        val presets = state.presets
        val error = state.loadError
        if (presets == null) {
            if (error != null) {
                AdminLoadError(error.takeUnless { it.res == Res.string.gwadmin_not_on_gateway } ?: AdminNotice(res = Res.string.gwa3_presets_missing, error = true), model::refresh)
            } else {
                AdminRowsLoading()
            }
            return@AdminScaffold
        }
        AdminNews(notice)
        presets.active?.takeIf { it.isNotBlank() }?.let { AdminStatement(stringResource(Res.string.moon_admin_state_preset, it)) }
        LunaGroup(title = null, flat = true) {
            if (presets.names.isEmpty()) AdminHint(stringResource(Res.string.gwa3_presets_none))
            for (name in presets.names) {
                val active = name == presets.active
                AdminRow(
                    name, if (active) stringResource(Res.string.gwa3_presets_active) else null, seed = name, state = if (active) WorldMark(1f, PhaseTone.Lit) else null,
                    end = if (busy == "use:$name") { { Spinner(Modifier.size(18.dp)) } } else null, onClick = { picked = name },
                )
            }
            val save = stringResource(Res.string.gwa3_presets_save)
            val form = AdminForm(
                save,
                stringResource(Res.string.gwa3_presets_save_detail),
                listOf(AdminField("name", stringResource(Res.string.gwa3_presets_name), initial = presets.active.orEmpty(), supporting = stringResource(Res.string.gwa3_presets_overwrite_hint))),
                save,
            ) { v -> model.save(v["name"].orEmpty()) }
            AdminRow(save, icon = Glyphs.Plus, wide = true, enabled = busy == null, end = if (busy == "save") { { Spinner(Modifier.size(18.dp)) } } else null, onClick = { forms.open(form) })
        }
        AdminHint(stringResource(Res.string.gwa3_presets_intro))
    }
    val active = state.presets?.active
    AdminSheet(
        picked, onDismiss = { picked = null },
        keys = { name ->
            if (name != active) {
                val ask = AdminAsk(stringResource(Res.string.gwa3_presets_use_title, name), stringResource(Res.string.gwa3_presets_use_detail, name), stringResource(Res.string.gwa3_presets_use)) { model.use(name) }
                AdminSheetKey(stringResource(Res.string.gwa3_presets_use), enabled = busy == null, onClick = {
                    picked = null
                    confirm.ask(ask)
                })
            }
        },
    ) { name ->
        LunaSheetTitle(name, if (name == active) stringResource(Res.string.gwa3_presets_active) else null, leading = { World(name, size = 44.dp) })
        if (busy == null) {
            val rename = stringResource(Res.string.gwa3_rename)
            val form = AdminForm(rename, null, listOf(AdminField("name", stringResource(Res.string.gwa3_presets_name), initial = name)), rename) { v -> model.rename(name, v["name"].orEmpty()) }
            SheetAction(rename, Glyphs.Pencil, onClick = {
                picked = null
                forms.open(form)
            })
            val delete = stringResource(Res.string.gwa3_delete)
            val ask = AdminAsk(stringResource(Res.string.gwa3_presets_delete_title, name), stringResource(Res.string.gwa3_presets_delete_detail, name), delete, destructive = true) { model.delete(name) }
            SheetAction(delete, Glyphs.Trash2, destructive = true, onClick = {
                picked = null
                confirm.ask(ask)
            })
        }
    }
    AdminConfirmSheet(confirm)
    AdminFormDialog(forms.form, forms::dismiss)
}
