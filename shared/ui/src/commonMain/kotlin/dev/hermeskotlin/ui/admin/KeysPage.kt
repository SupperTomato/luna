package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.EnvKey
import dev.hermeskotlin.core.admin.ProvidersApi
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class KeysUiState(val keys: List<EnvKey>? = null, val loadError: AdminNotice? = null, val loading: Boolean = false)

/** The profile's `.env` keys: listed masked as the gateway previews them, only ever written or removed from here. */
class KeysViewModel(private val api: ProvidersApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(KeysUiState())
    val state: StateFlow<KeysUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = KeysUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.envKeys(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { keys ->
            _state.update { it.copy(keys = keys, loading = false) }
        }
    }

    fun set(key: String, value: String) = act("set:$key", { url, p -> api.setEnvKey(url, p, key, value) }) {
        notify(AdminNotice(res = Res.string.gwadmin_key_saved, args = listOf(key)))
        refresh()
    }

    fun delete(key: String) = act("delete:$key", { url, p -> api.deleteEnvKey(url, p, key) }) {
        notify(AdminNotice(res = Res.string.gwadmin_key_removed, args = listOf(key)))
        refresh()
    }
}

/**
 * The profile's keys: the ones it has, each under whose it is, then the long list of those it could have, folded until it
 * is asked for or something in it is looked for. A key that is set opens a sheet with its masked preview; one that isn't
 * goes straight to being typed.
 */
@Composable
internal fun KeysPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: KeysViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val forms = rememberAdminForm()
    val nameLabel = stringResource(Res.string.gwadmin_key_name)
    val valueLabel = stringResource(Res.string.gwadmin_key_value)
    val editDetail = stringResource(Res.string.gwadmin_key_edit_detail)
    val addTitle = stringResource(Res.string.gwadmin_key_add)
    val save = stringResource(Res.string.app_save)
    // Writes one key: a new one's name too; the value is typed hidden and never shown again.
    fun edit(existing: String?) = forms.open(
        AdminForm(
            title = existing ?: addTitle,
            message = editDetail,
            fields = listOfNotNull(
                AdminField("name", nameLabel, placeholder = "MY_API_KEY").takeIf { existing == null },
                AdminField("value", valueLabel, password = true),
            ),
            confirm = save,
        ) { values ->
            val name = existing ?: values["name"].orEmpty()
            if (ProvidersApi.validKeyName(name)) model.set(name, values["value"].orEmpty())
        },
    )
    val filter = rememberTextFieldState()
    var picked by remember(gateway, profile) { mutableStateOf<String?>(null) }
    AdminScaffold(stringResource(Res.string.gwadmin_keys), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
        val keys = state.keys
        val error = state.loadError
        if (keys == null) {
            if (error != null) AdminLoadError(error, model::refresh) else AdminRowsLoading()
            return@AdminScaffold
        }
        AdminNews(notice)
        LunaHermesFind(filter, stringResource(Res.string.gwadmin_keys_filter))
        val query = filter.text.toString()
        val (set, unset) = keys.filter { !it.channelManaged && workspaceFinds(query, it.name, it.providerLabel, it.description) }.partition { it.isSet }
        if (query.isNotBlank() && set.isEmpty() && unset.isEmpty()) WorkspaceNothingFound(query)
        if (set.isNotEmpty() || query.isBlank()) {
            LunaGroup(stringResource(Res.string.gwadmin_key_set), flat = true) {
                if (set.isEmpty()) AdminHint(stringResource(Res.string.gwadmin_keys_none))
                for (key in set) KeyRow(key, onClick = { picked = key.name })
                if (query.isBlank()) AdminRow(addTitle, icon = Glyphs.Plus, wide = true, enabled = busy == null, onClick = { edit(null) })
            }
        }
        if (unset.isNotEmpty()) {
            if (query.isBlank()) {
                AdminFold(pluralStringResource(Res.plurals.moon_admin_keys_unset, unset.size, unset.size)) { for (key in unset) KeyRow(key, onClick = { edit(key.name) }) }
            } else {
                LunaGroup(stringResource(Res.string.gwadmin_key_unset), flat = true) { for (key in unset) KeyRow(key, onClick = { edit(key.name) }) }
            }
        }
        AdminHint(stringResource(Res.string.gwadmin_keys_intro))
    }
    AdminSheet(
        state.keys?.firstOrNull { it.name == picked }, onDismiss = { picked = null },
        keys = { key ->
            AdminSheetKey(stringResource(Res.string.gwadmin_key_edit, key.name), enabled = busy == null, onClick = {
                picked = null
                edit(key.name)
            })
        },
    ) { key ->
        LunaSheetTitle(key.providerLabel.ifBlank { key.name }, key.description.takeIf { it.isNotBlank() }, leading = { World(key.world, size = 44.dp) })
        LunaSheetCard { AdminValueRow(key.name, key.redactedValue ?: stringResource(Res.string.gwadmin_key_set), mono = key.redactedValue != null) }
        val remove = stringResource(Res.string.gwadmin_key_remove)
        val ask = AdminAsk(remove, stringResource(Res.string.gwadmin_key_remove_detail, key.name), stringResource(Res.string.common_remove), destructive = true) { model.delete(key.name) }
        SheetAction(remove, Glyphs.Trash2, destructive = true, onClick = {
            picked = null
            confirm.ask(ask)
        })
    }
    AdminFormDialog(forms.form, forms::dismiss)
    AdminConfirmSheet(confirm)
}

/** One provider's keys share its world; a key that is nobody's has its own. */
private val EnvKey.world: String get() = providerLabel.ifBlank { name }

/** A key under whose it is, its name in code type; one nobody claims goes by its name, with what it is for. */
@Composable
private fun KeyRow(key: EnvKey, onClick: () -> Unit) {
    val named = key.providerLabel.isNotBlank()
    AdminRow(
        if (named) key.providerLabel else key.name,
        if (named) key.name else key.description,
        seed = key.world, lineCode = named, lineInk = Theme[colors][textSecondary],
        onClick = onClick,
    )
}
