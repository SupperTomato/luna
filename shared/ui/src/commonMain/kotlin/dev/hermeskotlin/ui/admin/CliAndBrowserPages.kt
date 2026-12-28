package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.BrowserCdpApi
import dev.hermeskotlin.core.admin.BrowserCdpState
import dev.hermeskotlin.core.admin.CliExecApi
import dev.hermeskotlin.core.admin.CliExecResult
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.icons.Eraser
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** One command run from the CLI page and what it printed. */
data class CliRun(val line: String, val result: CliExecResult)

data class CliUiState(val runs: List<CliRun> = emptyList())

/** `hermes <args>` on the gateway's machine, one at a time, each asked for first; the last few kept on the page. */
class CliViewModel(private val api: CliExecApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(CliUiState())
    val state: StateFlow<CliUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = CliUiState()
    }

    override fun refresh() = Unit

    fun run(line: String) {
        val argv = CliExecApi.argv(line)
        if (argv.isEmpty()) return
        val shown = (listOf("hermes") + argv).joinToString(" ")
        actRpc("run", { url, p -> api.run(url, p, argv) }) { result ->
            _state.update { it.copy(runs = (it.runs + CliRun(shown, result)).takeLast(KEEP)) }
            if (result.blocked) notify(AdminNotice(raw = result.hint, error = true))
        }
    }

    fun clear() = _state.update { it.copy(runs = emptyList()) }

    companion object {
        private const val KEEP = 10
    }
}

/**
 * Hermes's own command line: the last few commands and what they printed are the page, the newest at its end over the
 * line the next is typed on. Each asks before it runs.
 */
@Composable
internal fun CliPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: CliViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val input = rememberTextFieldState()
    val runTitle = stringResource(Res.string.gwa3_cli_run_title)
    val runWord = stringResource(Res.string.gwa3_run)
    val askTemplate = stringResource(Res.string.gwa3_cli_run_detail, "\u0000")
    val submit = {
        val argv = CliExecApi.argv(input.text.toString())
        if (argv.isNotEmpty() && busy == null) {
            val line = (listOf("hermes") + argv).joinToString(" ")
            val typed = input.text.toString()
            confirm.ask(AdminAsk(runTitle, askTemplate.replace("\u0000", line), runWord) { model.run(typed) })
        }
    }
    AdminTextPage(
        stringResource(Res.string.gwa3_cli), onBack, subtitle = profile,
        actions = {
            if (state.runs.isNotEmpty()) IconButton(Glyphs.Eraser, contentDescription = stringResource(Res.string.gwa3_clear), onClick = { model.clear() })
        },
        foot = {
            // A refused command says so where it stands; anything else that went wrong has no place in the text.
            notice?.takeIf { it.raw == null || it.raw != state.runs.lastOrNull()?.result?.hint }?.let {
                AdminOutcome(noticeText(it), running = false, failed = it.error, modifier = Modifier.padding(horizontal = PageGutter, vertical = 4.dp))
            }
            AdminCommandLine(
                input, hint = stringResource(Res.string.moon_admin_type_command), lead = "hermes", runLabel = runWord, onRun = submit,
                enabled = busy == null, running = busy == "run",
            )
        },
    ) { end ->
        if (state.runs.isEmpty()) {
            AdminTextNote(stringResource(Res.string.gwa3_cli_intro))
        } else {
            val scroll = rememberScrollFromEnd()
            Column(
                Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).padding(start = PageGutter, end = PageGutter, top = 18.dp, bottom = end + 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                for (run in state.runs) CliText(run)
            }
        }
    }
    AdminConfirmSheet(confirm)
}

/** One command, what it printed, and how it ended where that wasn't well. */
@Composable
private fun CliText(run: CliRun) {
    val result = run.result
    val type = Theme[typography][code]
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CopyableOnDesktop {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(run.line, style = type, color = Theme[colors][text])
                val printed = (result.hint ?: result.output).lines().takeLast(400).joinToString("\n").trimEnd()
                if (printed.isNotEmpty()) Text(printed, style = type, color = Theme[colors][textSecondary])
            }
        }
        if (result.blocked || result.code != 0) {
            AdminOutcome(
                if (result.blocked) stringResource(Res.string.gwa3_cli_blocked) else "${stringResource(Res.string.gwa3_cli_exit)} ${result.code}",
                running = false, failed = true, modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

data class BrowserUiState(val cdp: BrowserCdpState? = null, val loading: Boolean = false, val loadError: AdminNotice? = null)

/** Whether the agent's browser is attached to a Chrome over CDP; attach to an endpoint or let it go. */
class BrowserCdpViewModel(private val api: BrowserCdpApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(BrowserUiState())
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = BrowserUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> rpc { api.status(url, p) } }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { cdp ->
            _state.update { it.copy(cdp = cdp, loading = false) }
        }
    }

    fun connect(endpoint: String) {
        if (!BrowserCdpApi.plausibleEndpoint(endpoint)) {
            notify(AdminNotice(res = Res.string.gwa3_browser_bad_url, error = true))
            return
        }
        actRpc("connect", { url, p -> api.connect(url, p, endpoint) }) { cdp ->
            _state.update { it.copy(cdp = cdp) }
            notify(if (cdp.connected) AdminNotice(res = Res.string.gwa3_browser_connected) else AdminNotice(res = Res.string.gwa3_browser_not_connected, error = true))
        }
    }

    fun disconnect() = actRpc("disconnect", { url, p -> api.disconnect(url, p) }) { cdp ->
        _state.update { it.copy(cdp = cdp) }
        notify(AdminNotice(res = Res.string.gwa3_browser_disconnected))
    }
}

/** Which browser the agent works in, in a sentence, and the key that gives it another. */
@Composable
internal fun BrowserCdpPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: BrowserCdpViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val forms = rememberAdminForm()
    AdminScaffold(stringResource(Res.string.gwa3_browser), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
        val cdp = state.cdp
        val error = state.loadError
        if (cdp == null) {
            if (error != null) AdminLoadError(error, model::refresh) else AdminStatementLoading()
            return@AdminScaffold
        }
        AdminNews(notice)
        AdminStatement(
            stringResource(if (cdp.connected) Res.string.moon_admin_browser_attached else Res.string.moon_admin_browser_own),
            stringResource(Res.string.gwa3_browser_intro).takeIf { !cdp.connected },
        )
        cdp.url?.takeIf { cdp.connected && it.isNotBlank() }?.let { AdminCodeLine(it) }
        val connect = stringResource(Res.string.gwa3_browser_connect)
        val form = AdminForm(
            title = connect,
            message = stringResource(Res.string.gwa3_browser_connect_detail),
            fields = listOf(AdminField("url", stringResource(Res.string.gwa3_browser_endpoint), placeholder = "http://127.0.0.1:9222", initial = cdp.url.orEmpty())),
            confirm = connect,
        ) { v -> model.connect(v["url"].orEmpty()) }
        AdminPageKey(
            connect, onClick = { forms.open(form) }, enabled = busy == null, loading = busy == "connect", icon = Glyphs.Plug,
            variant = if (cdp.connected) ButtonVariant.Secondary else ButtonVariant.Primary,
        )
        AdminPrinted(cdp.messages, openAtFirst = !cdp.connected)
        AdminHint(stringResource(Res.string.gwa3_browser_how))
        if (cdp.connected) {
            val disconnect = stringResource(Res.string.gwa3_browser_disconnect)
            val ask = AdminAsk(disconnect, stringResource(Res.string.gwa3_browser_disconnect_detail), disconnect, destructive = true, run = model::disconnect)
            AdminDangerWords(disconnect, onClick = { confirm.ask(ask) }, enabled = busy == null)
        }
    }
    AdminConfirmSheet(confirm)
    AdminFormDialog(forms.form, forms::dismiss)
}
