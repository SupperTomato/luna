package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.CatalogPlugin
import dev.hermeskotlin.core.admin.InstalledPlugin
import dev.hermeskotlin.core.admin.PluginAutoUpdate
import dev.hermeskotlin.core.admin.PluginChange
import dev.hermeskotlin.core.admin.PluginMarketApi
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class PluginMarketUiState(
    val installed: List<InstalledPlugin>? = null,
    val catalog: List<CatalogPlugin>? = null,
    val autoUpdate: PluginAutoUpdate? = null,
    val loadError: AdminNotice? = null,
    val loading: Boolean = false,
)

/** The agent-plugin market: what's installed (on, off, update, remove), the curated catalog, and automatic updates. */
class PluginMarketViewModel(private val api: PluginMarketApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(PluginMarketUiState())
    val state: StateFlow<PluginMarketUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = PluginMarketUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.installed(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { installed ->
            _state.update { it.copy(installed = installed, loading = false) }
            val url = gateway ?: return@load
            viewModelScope.launch {
                (api.catalog(url) as? ApiResult.Success)?.value?.let { v -> if (gateway == url) _state.update { it.copy(catalog = v) } }
                (api.autoUpdate(url) as? ApiResult.Success)?.value?.let { v -> if (gateway == url) _state.update { it.copy(autoUpdate = v) } }
            }
        }
    }

    fun install(plugin: CatalogPlugin) = change("install:${plugin.name}", plugin.label) { url -> api.install(url, plugin.name) }

    fun setEnabled(plugin: InstalledPlugin, on: Boolean) = change("enable:${plugin.name}", plugin.name) { url -> api.setEnabled(url, plugin.name, on) }

    fun update(name: String) = change("update:$name", name) { url -> api.update(url, name) }

    fun remove(plugin: InstalledPlugin) = change("remove:${plugin.name}", plugin.name) { url -> api.remove(url, plugin.name) }

    fun updateAll() = act("update-all", { url, _ -> api.updateAll(url) }) {
        notify(AdminNotice(res = Res.string.gwadmin_plugins_updated_all))
        refresh()
    }

    fun setAutoUpdate(on: Boolean) = act("auto", { url, _ -> api.setAutoUpdate(url, on) }) { auto -> _state.update { it.copy(autoUpdate = auto) } }

    /**
     * Runs a plugin change. One that needs the user to agree to new capabilities or a scan's findings changed
     * nothing; it's said so, and the change is left for the desktop's review.
     */
    private fun change(key: String, name: String, call: suspend (GatewayUrl) -> ApiResult<PluginChange>) = act(key, { url, _ -> call(url) }) { result ->
        notify(
            when {
                result.consentRequired || result.scanBlocked -> AdminNotice(res = Res.string.gwadmin_plugin_needs_review, args = listOf(name), error = true)
                result.ok -> AdminNotice(res = Res.string.gwadmin_plugin_changed, args = listOf(name))
                else -> AdminNotice(raw = result.error ?: result.message, error = true)
            },
        )
        refresh()
    }
}

/** Plugins: the ones the gateway has, each with a page of its own, how they are kept up to date, and the catalog, whose rows ask to install. */
@Composable
internal fun PluginMarketPage(
    gateway: GatewayUrl,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    model: PluginMarketViewModel = koinViewModel(),
    settingsModel: PluginSettingsViewModel = koinViewModel(),
) {
    LaunchedEffect(gateway, profile) {
        model.bind(gateway, profile)
        settingsModel.bind(gateway, profile)
    }
    // Kept here, above the pages that open over the list: what's typed is still there on the way back.
    val find = rememberTextFieldState()
    var open by rememberSaveable(gateway, profile) { mutableStateOf<String?>(null) }
    // An installed plugin's settings form, over its page.
    var settingsFor by remember(gateway, profile) { mutableStateOf<String?>(null) }
    val settingsState by settingsModel.state.collectAsStateWithLifecycle()
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    AdminEntryOver(settingsFor, onClose = { settingsFor = null }, entry = { PluginSettingsPage(settingsModel, it, onBack = { settingsFor = null }) }) {
        AdminEntryOver(
            state.installed?.firstOrNull { it.name == open }, onClose = { open = null },
            entry = { plugin ->
                val settings = settingsState.entries?.any { it.key == plugin.name || it.name == plugin.name } == true
                PluginPage(plugin, notice, state.loading, busy, confirm, model, onBack = { open = null }, onSettings = { settingsFor = plugin.name }.takeIf { settings })
            },
        ) {
            AdminScaffold(stringResource(Res.string.gwadmin_plugins), onBack, loading = state.loading, onRefresh = model::refresh) {
                val installed = state.installed
                val error = state.loadError
                if (installed == null) {
                    if (error != null) AdminLoadError(error, model::refresh) else AdminRowsLoading()
                    return@AdminScaffold
                }
                AdminNews(notice)
                LunaHermesFind(find, stringResource(Res.string.obsidian_workspace_find_plugin))
                val query = find.text.toString()
                val mine = installed.filter { workspaceFinds(query, it.name, it.description, it.source) }
                val offered = state.catalog.orEmpty().filter { workspaceFinds(query, it.label, it.name, it.description, it.category, it.maintainer, it.tier) }
                if (mine.isEmpty() && offered.isEmpty() && query.isNotBlank()) WorkspaceNothingFound(query)
                if (mine.isNotEmpty()) {
                    LunaGroup(stringResource(Res.string.gwadmin_plugins_installed), flat = true) {
                        for (plugin in mine) {
                            val gone = plugin.removedReason != null
                            AdminRow(
                                plugin.name, pluginState(plugin), seed = plugin.name, state = pluginMark(plugin),
                                lineInk = Theme[colors][if (gone) danger else textTertiary], onClick = { open = plugin.name },
                            )
                        }
                    }
                }
                // Updating is for all of them, so it makes way for what was looked for.
                if (query.isBlank()) PluginUpdates(state.autoUpdate, busy, confirm, model)
                if (offered.isNotEmpty()) {
                    LunaGroup(stringResource(Res.string.gwadmin_plugins_catalog), flat = true) {
                        for (plugin in offered) CatalogRow(plugin, busy, confirm, model)
                    }
                }
                if (query.isBlank()) AdminHint(stringResource(Res.string.gwadmin_plugins_intro))
            }
        }
    }
    AdminConfirmSheet(confirm)
}

/** Whether plugins are updated without asking, and doing it now, for all of them. */
@Composable
private fun PluginUpdates(auto: PluginAutoUpdate?, busy: String?, confirm: AdminConfirmState, model: PluginMarketViewModel) {
    LunaGroup(stringResource(Res.string.st3_updates_open)) {
        if (auto != null) {
            val title = stringResource(Res.string.gwadmin_plugins_auto)
            val onDetail = stringResource(Res.string.gwadmin_plugins_auto_on_detail)
            val offDetail = stringResource(Res.string.gwadmin_plugins_auto_off_detail)
            val turnOn = stringResource(Res.string.common_turn_on)
            val turnOff = stringResource(Res.string.gwadmin_turn_off)
            SwitchRow(title, stringResource(Res.string.gwadmin_plugins_auto_detail), auto.autoApply, { on ->
                confirm.ask(AdminAsk(title, if (on) onDetail else offDetail, if (on) turnOn else turnOff) { model.setAutoUpdate(on) })
            }, enabled = busy == null)
            Divider()
        }
        val all = stringResource(Res.string.gwadmin_plugins_update_all)
        val detail = stringResource(Res.string.gwadmin_plugins_update_all_detail)
        val ask = AdminAsk(all, detail, all, run = model::updateAll)
        AdminRow(all, detail, enabled = busy == null, end = if (busy == "update-all") { { Spinner(Modifier.size(18.dp)) } } else null, onClick = { confirm.ask(ask) })
    }
}

/** On, off, or there without having been loaded, with its version and where it came from. Taken out of the catalog comes before all that. */
@Composable
private fun pluginState(plugin: InstalledPlugin): String {
    plugin.removedReason?.let { return stringResource(Res.string.gwadmin_plugin_removed_from_catalog, it) }
    val status = when (plugin.runtimeStatus) {
        "enabled" -> stringResource(Res.string.gwa3_on)
        "disabled" -> stringResource(Res.string.gwa3_off)
        "inactive" -> stringResource(Res.string.moon_admin_plugin_inactive)
        else -> plugin.runtimeStatus
    }
    return listOf(status, plugin.version.takeIf { it.isNotBlank() }?.let { "v$it" }.orEmpty(), plugin.source).filter { it.isNotBlank() }.joinToString(", ")
}

private fun pluginMark(plugin: InstalledPlugin): WorldMark = when {
    plugin.removedReason != null -> WorldMark(1f, PhaseTone.NeedsYou)
    plugin.enabled -> WorldMark(1f, PhaseTone.Lit)
    else -> WorldMark(0f, PhaseTone.Quiet)
}

/** One installed plugin's page: what it is, its switch, its settings, an update and the end of it. Hermes's own have no switch: they say in words that they're on. */
@Composable
private fun PluginPage(plugin: InstalledPlugin, notice: AdminNotice?, loading: Boolean, busy: String?, confirm: AdminConfirmState, model: PluginMarketViewModel, onBack: () -> Unit, onSettings: (() -> Unit)?) {
    AdminPage(plugin.name, onBack, subtitle = pluginState(plugin), loading = loading || busy != null, actions = { AdminHeadWorld(plugin.name, pluginMark(plugin)) }) {
        AdminNews(notice)
        if (plugin.description.isNotBlank()) AdminHint(plugin.description)
        if (plugin.source != "bundled") {
            val title = stringResource(Res.string.gwadmin_plugin_enable, plugin.name)
            val onDetail = stringResource(Res.string.gwadmin_plugin_enable_detail, plugin.name)
            val offDetail = stringResource(Res.string.gwadmin_plugin_disable_detail, plugin.name)
            val turnOn = stringResource(Res.string.common_turn_on)
            val turnOff = stringResource(Res.string.gwadmin_turn_off)
            LunaGroup(title = null) {
                SwitchRow(title, null, plugin.enabled, enabled = busy == null, onCheckedChange = { on ->
                    confirm.ask(AdminAsk(title, if (on) onDetail else offDetail, if (on) turnOn else turnOff, destructive = !on) { model.setEnabled(plugin, on) })
                })
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onSettings != null) AdminPageKey(stringResource(Res.string.af2_plugin_settings_named, plugin.name), onClick = onSettings, icon = Glyphs.SlidersHorizontal)
            if (plugin.canUpdate) {
                val update = stringResource(Res.string.common_update)
                val ask = AdminAsk(update, stringResource(Res.string.gwadmin_plugin_update_detail, plugin.name), update) { model.update(plugin.name) }
                AdminPageKey(
                    stringResource(Res.string.gwadmin_plugin_update_named, plugin.name), onClick = { confirm.ask(ask) }, enabled = busy == null, loading = busy == "update:${plugin.name}",
                    icon = Glyphs.RefreshCw, variant = ButtonVariant.Secondary,
                )
            }
        }
        if (plugin.canRemove) {
            val remove = stringResource(Res.string.gwadmin_plugin_remove)
            val ask = AdminAsk(remove, stringResource(Res.string.gwadmin_plugin_remove_detail, plugin.name), stringResource(Res.string.common_remove), destructive = true) { model.remove(plugin) }
            AdminDangerWords(remove, onClick = { confirm.ask(ask) }, enabled = busy == null)
        }
    }
}

/**
 * One plugin of the catalog: what it does, and whose it is. Tapped, it asks to install it and says what it would be
 * allowed. An installed one updates from its own page: the catalog's name isn't always the plugin's.
 */
@Composable
private fun CatalogRow(plugin: CatalogPlugin, busy: String?, confirm: AdminConfirmState, model: PluginMarketViewModel) {
    val ask = AdminAsk(
        stringResource(Res.string.gwadmin_plugin_install_title, plugin.label),
        listOfNotNull(plugin.description, plugin.capabilitySummary).filter { it.isNotBlank() }.distinct().joinToString("\n\n"),
        stringResource(Res.string.common_install),
    ) { model.install(plugin) }
    AdminRow(
        plugin.label, plugin.description, seed = plugin.name,
        more = listOfNotNull(
            stringResource(Res.string.gwadmin_mcp_installed).takeIf { plugin.installed },
            stringResource(Res.string.gwadmin_plugin_update_available).takeIf { plugin.updateAvailable },
            plugin.tier,
            plugin.version.takeIf { it.isNotBlank() }?.let { "v$it" },
            plugin.maintainer.takeIf { it.isNotBlank() },
        ).joinToString(", "),
        enabled = busy == null || plugin.installed,
        end = if (busy == "install:${plugin.name}") { { Spinner(Modifier.size(18.dp)) } } else null,
        onClick = { confirm.ask(ask) }.takeIf { !plugin.installed },
    )
}
