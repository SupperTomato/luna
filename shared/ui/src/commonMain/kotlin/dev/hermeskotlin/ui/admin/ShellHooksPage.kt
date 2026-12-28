package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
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
import androidx.lifecycle.viewModelScope
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.Checkpoints
import dev.hermeskotlin.core.admin.MaintenanceApi
import dev.hermeskotlin.core.admin.ShellHook
import dev.hermeskotlin.core.admin.ShellHooks
import dev.hermeskotlin.core.admin.ShellHooksApi
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class ShellHooksUiState(
    val hooks: ShellHooks? = null,
    val checkpoints: Checkpoints? = null,
    val loading: Boolean = false,
    val loadError: AdminNotice? = null,
    /** The checkpoint prune this page started, followed until it ends. */
    val prune: FollowedAction? = null,
)

/** The profile's shell hooks (list, add, remove) and its `/rollback` checkpoints (size, prune). */
class ShellHooksViewModel(private val api: ShellHooksApi, private val maintenance: MaintenanceApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(ShellHooksUiState())
    val state: StateFlow<ShellHooksUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = ShellHooksUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null) }
        load({ url, p -> api.list(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { hooks ->
            _state.update { it.copy(hooks = hooks, loading = false) }
            readCheckpoints()
        }
    }

    private fun readCheckpoints() {
        val url = gateway ?: return
        val p = profile
        viewModelScope.launch {
            (api.checkpoints(url, p) as? ApiResult.Success)?.value?.let { cp -> if (gateway == url && profile == p) _state.update { it.copy(checkpoints = cp) } }
        }
    }

    fun add(event: String, command: String, matcher: String, timeout: String) {
        val seconds = timeout.trim().takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: return notify(AdminNotice(res = Res.string.gwa3_hooks_timeout_invalid, error = true)) }
        act("add", { url, p -> api.add(url, p, event, command, matcher, seconds) }) {
            notify(AdminNotice(res = Res.string.gwa3_hooks_added, args = listOf(event)))
            refresh()
        }
    }

    fun remove(hook: ShellHook) = act("remove:${hook.event}:${hook.command}", { url, p -> api.remove(url, p, hook.event, hook.command) }) {
        notify(AdminNotice(res = Res.string.gwa3_hooks_removed, args = listOf(hook.event)))
        refresh()
    }

    fun prune() {
        if (_state.value.prune?.running == true) return
        act("prune", { url, p -> maintenance.pruneCheckpoints(url, p) }) { started ->
            if (!started.ok || started.name.isBlank()) {
                notify(AdminNotice(raw = started.message ?: started.error, res = if (started.message == null && started.error == null) Res.string.gwadmin_action_unnamed else null, error = true))
                return@act
            }
            _state.update { it.copy(prune = FollowedAction(started.name, started.actionId)) }
            follow(started.name, started.actionId)
        }
    }

    private fun follow(name: String, actionId: String?) {
        val url = gateway ?: return
        val p = profile
        viewModelScope.launch {
            followAdminAction(
                read = { maintenance.actionStatus(url, name, p, actionId = actionId) },
                stillBound = { gateway == url && profile == p },
                onStatus = { status -> _state.update { it.copy(prune = it.prune?.copy(status = status)) } },
                onLost = { _state.update { it.copy(prune = it.prune?.copy(lostTrack = true)) } },
                onFailure = { failure(it)?.let(::notify) },
            )
            if (_state.value.prune?.status?.running == false) readCheckpoints()
        }
    }
}

/** Shell hooks: each with the event it waits for, whether it may run and the command it runs, then what `/rollback` keeps on disk. */
@Composable
internal fun ShellHooksPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: ShellHooksViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val forms = rememberAdminForm()
    var picked by remember(gateway, profile) { mutableStateOf<ShellHook?>(null) }
    AdminScaffold(stringResource(Res.string.gwa3_hooks), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
        val hooks = state.hooks
        val error = state.loadError
        if (hooks == null) {
            if (error != null) AdminLoadError(error, model::refresh) else AdminRowsLoading()
            return@AdminScaffold
        }
        AdminNews(notice)
        LunaGroup(title = null, flat = true) {
            if (hooks.hooks.isEmpty()) AdminHint(stringResource(Res.string.gwa3_hooks_none))
            for (hook in hooks.hooks) {
                AdminRow(
                    hook.event, hookState(hook), seed = hook.command, state = hookMark(hook), more = hook.command, moreCode = true,
                    lineInk = Theme[colors][if (!hook.allowed) eclipse else if (!hook.executable) danger else textTertiary], onClick = { picked = hook },
                )
            }
            val add = stringResource(Res.string.gwa3_hooks_add)
            val events = hooks.validEvents.ifEmpty { listOf("on_session_end") }
            val form = AdminForm(
                title = add,
                message = stringResource(Res.string.gwa3_hooks_add_detail),
                fields = listOf(
                    AdminField("event", stringResource(Res.string.gwa3_hooks_event), options = events, initial = events.first()),
                    AdminField("command", stringResource(Res.string.gwa3_hooks_command), placeholder = "~/.hermes/hooks/notify.sh"),
                    AdminField("matcher", stringResource(Res.string.gwa3_hooks_matcher), required = false, supporting = stringResource(Res.string.gwa3_hooks_matcher_hint)),
                    AdminField("timeout", stringResource(Res.string.gwa3_hooks_timeout), required = false, placeholder = "60"),
                ),
                confirm = add,
            ) { v -> model.add(v["event"].orEmpty(), v["command"].orEmpty(), v["matcher"].orEmpty(), v["timeout"].orEmpty()) }
            AdminRow(add, icon = Glyphs.Plus, wide = true, enabled = busy == null, end = if (busy == "add") { { Spinner(Modifier.size(18.dp)) } } else null, onClick = { forms.open(form) })
        }
        AdminHint(stringResource(Res.string.gwa3_hooks_intro))
        KeptCheckpoints(state.checkpoints, state.prune, busy, confirm, model)
    }
    AdminSheet(picked, onDismiss = { picked = null }) { hook ->
        LunaSheetTitle(hook.event, hookState(hook), leading = { World(hook.command, size = 44.dp, mark = hookMark(hook)) })
        AdminCodeLine(hook.command, Modifier.padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, bottom = 8.dp))
        val remove = stringResource(Res.string.gwa3_delete)
        val ask = AdminAsk(stringResource(Res.string.gwa3_hooks_remove_title, hook.event), stringResource(Res.string.gwa3_hooks_remove_detail, hook.command), remove, destructive = true) { model.remove(hook) }
        if (busy == null) {
            SheetAction(remove, Glyphs.Trash2, destructive = true, onClick = {
                picked = null
                confirm.ask(ask)
            })
        }
    }
    AdminConfirmSheet(confirm)
    AdminFormDialog(forms.form, forms::dismiss)
}

/** Whether a hook may run and can, and what narrows it. */
@Composable
private fun hookState(hook: ShellHook): String = listOfNotNull(
    stringResource(if (hook.allowed) Res.string.gwa3_hooks_allowed else Res.string.gwa3_hooks_not_allowed),
    if (hook.executable) null else stringResource(Res.string.gwa3_hooks_not_executable),
    hook.matcher?.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.gwa3_hooks_matcher_value, it) },
    hook.timeout?.let { stringResource(Res.string.gwa3_hooks_timeout_value, it) },
).joinToString(", ").replaceFirstChar { it.uppercase() }

private fun hookMark(hook: ShellHook): WorldMark = if (hook.allowed && hook.executable) WorldMark(1f, PhaseTone.Lit) else WorldMark(1f, PhaseTone.NeedsYou)

/** The files `/rollback` goes back to: how much room they take, and letting the old ones go. */
@Composable
private fun KeptCheckpoints(kept: Checkpoints?, prune: FollowedAction?, busy: String?, confirm: AdminConfirmState, model: ShellHooksViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LunaGroupLabel(stringResource(Res.string.gwa3_checkpoints))
        if (kept == null) {
            AdminStatementLoading()
        } else {
            AdminStatement(
                pluralStringResource(Res.plurals.moon_admin_checkpoints, kept.sessions.size, kept.sessions.size, bytesText(kept.totalBytes)),
                stringResource(Res.string.gwa3_checkpoints_hint),
            )
        }
        Column {
            val words = stringResource(Res.string.gwa3_checkpoints_prune)
            val ask = AdminAsk(words, stringResource(Res.string.gwa3_checkpoints_prune_detail), words, destructive = true, run = model::prune)
            AdminDangerWords(words, onClick = { confirm.ask(ask) }, enabled = busy == null && prune?.running != true)
            if (prune != null) AdminActionOutcome(prune, start = LunaHermesInset)
        }
    }
}
