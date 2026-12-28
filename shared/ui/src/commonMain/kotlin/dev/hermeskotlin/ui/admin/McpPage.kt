package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.core.admin.McpAdminApi
import dev.hermeskotlin.core.admin.McpCatalogEntry
import dev.hermeskotlin.core.admin.McpOAuthFlow
import dev.hermeskotlin.core.admin.McpServerDraft
import dev.hermeskotlin.core.admin.McpServerInfo
import dev.hermeskotlin.core.admin.McpToolInfo
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.LogIn
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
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

/** The tools of one server, read by connecting to it, and which the user leaves out. */
data class McpToolsPick(val server: String, val tools: List<McpToolInfo>, val excluded: Set<String>, val includeMode: Boolean = false)

data class McpUiState(
    val servers: List<McpServerInfo>? = null,
    val catalog: List<McpCatalogEntry> = emptyList(),
    val loadError: AdminNotice? = null,
    val loading: Boolean = false,
    val flow: McpOAuthFlow? = null,
    val tools: McpToolsPick? = null,
)

/** Adding and removing MCP servers, the catalog, browser sign-in, and which of a server's tools the agent gets. */
class McpViewModel(private val api: McpAdminApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(McpUiState())
    val state: StateFlow<McpUiState> = _state.asStateFlow()
    private var poller: Job? = null

    override fun reset() {
        poller?.cancel()
        _state.value = McpUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.servers(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { servers ->
            _state.update { it.copy(servers = servers, loading = false) }
            val url = gateway ?: return@load
            val p = profile
            viewModelScope.launch {
                (api.catalog(url, p) as? ApiResult.Success)?.value?.let { entries -> if (gateway == url) _state.update { it.copy(catalog = entries) } }
            }
        }
    }

    fun add(draft: McpServerDraft) = act("add", { url, p -> api.add(url, p, draft) }) { server ->
        notify(AdminNotice(res = Res.string.gwadmin_mcp_added, args = listOf(server.name.ifBlank { draft.name })))
        refresh()
        // A remote server set to sign in with OAuth goes straight on to its sign-in.
        if (draft.auth == "oauth") signIn(draft.name)
    }

    fun remove(name: String) = act("remove:$name", { url, p -> api.remove(url, p, name) }) {
        notify(AdminNotice(res = Res.string.gwadmin_mcp_removed, args = listOf(name)))
        refresh()
    }

    fun install(entry: McpCatalogEntry, env: Map<String, String>) = act("install:${entry.name}", { url, p -> api.installFromCatalog(url, p, entry.name, env) }) {
        notify(AdminNotice(res = Res.string.gwadmin_mcp_added, args = listOf(entry.name)))
        refresh()
    }

    /** Connects to the server and lists its tools, to pick from. */
    fun pickTools(server: McpServerInfo) = act("tools:${server.name}", { url, p -> api.probe(url, p, server.name) }) { probe ->
        if (!probe.ok) {
            notify(AdminNotice(raw = probe.error ?: "", res = Res.string.gwadmin_mcp_probe_failed.takeIf { probe.error.isNullOrBlank() }, error = true))
        } else {
            val included = server.includedTools
            val excluded = if (included != null) probe.tools.map { it.name }.filterNot { it in included }.toSet() else server.excludedTools
            _state.update { it.copy(tools = McpToolsPick(server.name, probe.tools, excluded, includeMode = !included.isNullOrEmpty())) }
        }
    }

    /** Saves the tools switched off; [asInclude] writes the ones left on as an include list instead. */
    fun saveTools(excluded: Set<String>, asInclude: Boolean = false) {
        val pick = _state.value.tools ?: return
        val include = if (asInclude) pick.tools.map { it.name }.filterNot { it in excluded }.toSet() else null
        act("save-tools", { url, p -> if (include != null) api.setToolsFilter(url, p, pick.server, include, emptySet()) else api.setExcludedTools(url, p, pick.server, excluded) }) {
            _state.update { it.copy(tools = null) }
            notify(AdminNotice(res = Res.string.gwadmin_mcp_tools_saved, args = listOf(pick.server)))
            refresh()
        }
    }

    fun closeTools() = _state.update { it.copy(tools = null) }

    fun signIn(name: String) = act("auth:$name", { url, p -> api.startOAuth(url, p, name) }) { flow ->
        _state.update { it.copy(flow = flow) }
        if (flow.status == "error") {
            notify(AdminNotice(raw = flow.error, error = true))
            _state.update { it.copy(flow = null) }
        } else {
            pollFlow()
        }
    }

    fun cancelSignIn() {
        val flow = _state.value.flow ?: return
        poller?.cancel()
        _state.update { it.copy(flow = null) }
        val url = gateway ?: return
        val p = profile
        viewModelScope.launch { api.cancelOAuth(url, p, flow.flowId) }
    }

    private fun pollFlow() {
        val url = gateway ?: return
        val p = profile
        poller?.cancel()
        poller = viewModelScope.launch {
            repeat(MAX_POLLS) {
                delay(POLL_MS)
                val flow = _state.value.flow ?: return@launch
                val read = api.oauthFlow(url, p, flow.flowId)
                if (gateway != url) return@launch
                when (read) {
                    is ApiResult.Success -> {
                        val next = read.value
                        _state.update { it.copy(flow = next) }
                        if (next.done) {
                            _state.update { it.copy(flow = null) }
                            notify(
                                if (next.status == "approved") AdminNotice(res = Res.string.gwadmin_mcp_signed_in, args = listOf(next.serverName))
                                else AdminNotice(raw = next.error, error = true),
                            )
                            refresh()
                            return@launch
                        }
                    }
                    is ApiResult.Unavailable -> Unit
                    else -> {
                        _state.update { it.copy(flow = null) }
                        failure(read)?.let(::notify)
                        return@launch
                    }
                }
            }
            cancelSignIn()
            notify(AdminNotice(res = Res.string.gwadmin_oauth_timed_out, error = true))
        }
    }

    companion object {
        private const val POLL_MS = 2_000L

        /** The gateway gives a sign-in five minutes. */
        private const val MAX_POLLS = 160
    }
}

@Composable
internal fun McpPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: McpViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val forms = rememberAdminForm()
    val uri = LocalUriHandler.current
    val addForm = mcpAddForm(model::add)
    val installTitle = stringResource(Res.string.gwadmin_mcp_install)
    val installDetail = stringResource(Res.string.gwadmin_mcp_install_detail)
    // Which server's page is open, by its name. Its tools are read for that page alone.
    var open by rememberSaveable(gateway, profile) { mutableStateOf<String?>(null) }
    val close = {
        open = null
        model.closeTools()
    }
    val waiting: @Composable () -> Unit = {
        state.flow?.let { flow ->
            AdminWaiting(of = flow.flowId, title = stringResource(Res.string.gwadmin_oauth_signing_in, flow.serverName), words = stringResource(Res.string.gwadmin_mcp_oauth_hint)) {
                flow.authorizationUrl?.let { page -> AdminSheetKey(stringResource(Res.string.gwadmin_oauth_open), onClick = { runCatching { uri.openUri(page) } }, icon = Glyphs.ExternalLink) }
                AdminSheetKey(stringResource(Res.string.common_cancel), onClick = model::cancelSignIn, variant = ButtonVariant.Ghost)
            }
        }
    }
    AdminEntryOver(
        state.servers?.firstOrNull { it.name == open }, onClose = close,
        entry = { server -> McpServerPage(server, state, notice, busy, confirm, model, onBack = close, waiting = waiting) },
    ) {
        AdminScaffold(stringResource(Res.string.gwadmin_mcp), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
            val servers = state.servers
            val error = state.loadError
            if (servers == null) {
                if (error != null) AdminLoadError(error, model::refresh) else AdminRowsLoading()
                return@AdminScaffold
            }
            AdminNews(notice)
            waiting()
            LunaGroup(stringResource(Res.string.gwadmin_mcp_servers), flat = true) {
                for (server in servers) AdminRow(server.name, serverState(server), seed = server.name, state = serverMark(server), onClick = { open = server.name })
                AdminRow(stringResource(Res.string.gwadmin_mcp_add), icon = Glyphs.Plus, wide = true, enabled = busy == null, onClick = { forms.open(addForm) })
            }
            dev.hermeskotlin.ui.skilltools.McpImportSection(gateway, profile, onAdded = model::refresh)
            if (state.catalog.isNotEmpty()) {
                LunaGroup(stringResource(Res.string.gwadmin_mcp_catalog), flat = true) {
                    for (entry in state.catalog) {
                        val install = {
                            forms.open(
                                AdminForm(
                                    title = "$installTitle: ${entry.name}",
                                    message = installDetail,
                                    fields = entry.requiredEnv.map { env -> AdminField(env.name, env.prompt.ifBlank { env.name }, password = true, required = env.required) },
                                    confirm = installTitle,
                                ) { values -> model.install(entry, values.filterValues { it.isNotBlank() }) },
                            )
                        }
                        AdminRow(
                            entry.name, entry.description, seed = entry.name, enabled = busy == null || entry.installed,
                            more = if (entry.installed) stringResource(Res.string.gwadmin_mcp_installed) else entry.requiredEnv.joinToString(", ") { it.name },
                            onClick = install.takeIf { !entry.installed },
                        )
                    }
                }
            }
            AdminHint(stringResource(Res.string.gwadmin_mcp_intro))
        }
    }
    AdminFormDialog(forms.form, forms::dismiss)
    AdminConfirmSheet(confirm)
}

/** On or off, where it comes from, and how many of its tools the agent doesn't get. */
@Composable
private fun serverState(server: McpServerInfo): String = listOfNotNull(
    stringResource(if (server.enabled) Res.string.gwa3_on else Res.string.gwa3_off),
    server.plugin?.let { stringResource(Res.string.gwadmin_mcp_from_plugin, it) },
    server.excludedTools.size.takeIf { it > 0 }?.let { stringResource(Res.string.gwadmin_mcp_tools_hidden, it) },
).joinToString(", ")

private fun serverMark(server: McpServerInfo) = if (server.enabled) WorldMark(1f, PhaseTone.Lit) else WorldMark(0f, PhaseTone.Quiet)

/**
 * One server's page: where it runs and how it is reached, which of its tools the agent gets, once they have been read from
 * it, signing in to it, and taking it away. A plugin's server is the plugin's to change.
 */
@Composable
private fun McpServerPage(
    server: McpServerInfo,
    state: McpUiState,
    notice: AdminNotice?,
    busy: String?,
    confirm: AdminConfirmState,
    model: McpViewModel,
    onBack: () -> Unit,
    waiting: @Composable () -> Unit,
) {
    AdminPage(server.name, onBack, subtitle = serverState(server), loading = busy != null || state.loading, actions = { AdminHeadWorld(server.name, serverMark(server)) }) {
        AdminNews(notice)
        waiting()
        LunaGroup(title = null) {
            AdminValueRow(stringResource(if (server.remote) Res.string.moon_admin_address else Res.string.gwa3_hooks_command), server.target, mono = true)
            Divider()
            AdminValueRow(stringResource(Res.string.moon_admin_transport), server.transport)
            server.auth?.takeIf { it.isNotBlank() && it != "none" }?.let {
                Divider()
                AdminValueRow(stringResource(Res.string.gwadmin_mcp_auth), it)
            }
        }
        server.description?.takeIf { it.isNotBlank() }?.let { AdminHint(it) }
        val pick = state.tools?.takeIf { it.server == server.name }
        if (pick == null) {
            AdminPageKey(
                stringResource(Res.string.gwadmin_mcp_tools, server.name), onClick = { model.pickTools(server) }, enabled = busy == null, loading = busy == "tools:${server.name}",
                // While a sign-in waits in the browser, that has the page's one lit key.
                icon = Glyphs.ListChecks, variant = if (state.flow == null) ButtonVariant.Primary else ButtonVariant.Secondary,
            )
        } else {
            val saveTitle = stringResource(Res.string.gwadmin_mcp_tools_save)
            val saveDetail = stringResource(Res.string.gwadmin_mcp_tools_save_detail, pick.server)
            val save = stringResource(Res.string.app_save)
            McpTools(pick, busy, onSave = { excluded, asInclude -> confirm.ask(AdminAsk(saveTitle, saveDetail, save) { model.saveTools(excluded, asInclude) }) }, onClose = model::closeTools)
        }
        if (server.remote && server.auth != "header" && !server.fromPlugin) {
            AdminPageKey(
                stringResource(Res.string.gwadmin_oauth_sign_in, server.name), onClick = { model.signIn(server.name) }, enabled = busy == null && state.flow == null,
                icon = Glyphs.LogIn, variant = ButtonVariant.Secondary,
            )
        }
        if (!server.fromPlugin) {
            val remove = stringResource(Res.string.gwadmin_mcp_remove)
            val ask = AdminAsk(remove, stringResource(Res.string.gwadmin_mcp_remove_detail, server.name), stringResource(Res.string.common_remove), destructive = true) { model.remove(server.name) }
            AdminDangerWords(remove, onClick = { confirm.ask(ask) }, enabled = busy == null)
        }
    }
}

/** The tools of a server with a switch each; Save writes which are left out. */
@Composable
private fun McpTools(pick: McpToolsPick, busy: String?, onSave: (Set<String>, Boolean) -> Unit, onClose: () -> Unit) {
    val excluded = remember(pick) { mutableStateMapOf<String, Boolean>().apply { pick.excluded.forEach { put(it, true) } } }
    var asInclude by remember(pick) { mutableStateOf(pick.includeMode) }
    LunaGroup(stringResource(Res.string.gwadmin_mcp_tools, pick.server)) {
        if (pick.tools.isNotEmpty()) dev.hermeskotlin.ui.skilltools.McpFilterModeRow(asInclude) { asInclude = it }
        if (pick.tools.isEmpty()) AdminCardHint(stringResource(Res.string.gwadmin_mcp_no_tools))
        for (tool in pick.tools) {
            Divider()
            SwitchRow(tool.name, tool.description.lines().firstOrNull(), checked = excluded[tool.name] != true, onCheckedChange = { on -> excluded[tool.name] = !on })
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AdminPageKey(stringResource(Res.string.app_save), onClick = { onSave(excluded.filterValues { it }.keys.toSet(), asInclude) }, enabled = busy == null, loading = busy == "save-tools")
        AdminPageKey(stringResource(Res.string.common_cancel), onClick = onClose, variant = ButtonVariant.Ghost)
    }
}

/** The Add server form: a URL for a remote server, or a command to start; env lines and how it signs in. */
@Composable
private fun mcpAddForm(onAdd: (McpServerDraft) -> Unit): AdminForm {
    val none = stringResource(Res.string.gwadmin_mcp_auth_none)
    val oauth = stringResource(Res.string.gwadmin_mcp_auth_oauth)
    val header = stringResource(Res.string.gwadmin_mcp_auth_header)
    return AdminForm(
        title = stringResource(Res.string.gwadmin_mcp_add),
        message = stringResource(Res.string.gwadmin_mcp_add_detail),
        fields = listOf(
            AdminField("name", stringResource(Res.string.gwadmin_field_name), placeholder = "github"),
            AdminField("url", stringResource(Res.string.gwadmin_mcp_url), placeholder = "https://mcp.example.com/mcp", required = false),
            AdminField("command", stringResource(Res.string.gwadmin_mcp_command), placeholder = "npx -y @scope/server", required = false),
            AdminField("env", stringResource(Res.string.gwadmin_mcp_env), placeholder = "API_KEY=…", required = false, multiline = true, password = false),
            AdminField("auth", stringResource(Res.string.gwadmin_mcp_auth), options = listOf(none, oauth, header)),
            AdminField("token", stringResource(Res.string.gwadmin_mcp_token), password = true, required = false, supporting = stringResource(Res.string.gwadmin_mcp_token_hint)),
        ),
        confirm = stringResource(Res.string.gwadmin_mcp_add_confirm),
    ) { v ->
        val words = McpAdminApi.splitCommand(v["command"].orEmpty())
        val url = v["url"].orEmpty().takeIf { it.isNotBlank() }
        onAdd(
            McpServerDraft(
                name = v["name"].orEmpty(),
                url = url,
                command = words.firstOrNull().takeIf { url == null },
                args = if (url == null) words.drop(1) else emptyList(),
                env = McpAdminApi.parseEnvLines(v["env"].orEmpty()),
                auth = when (v["auth"]) {
                    oauth -> "oauth"
                    header -> "header"
                    else -> null
                }.takeIf { url != null },
                bearerToken = v["token"].takeIf { v["auth"] == header && url != null },
            ),
        )
    }
}
