package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.core.admin.ForeignSessionsApi
import dev.hermeskotlin.core.admin.HousekeepingApi
import dev.hermeskotlin.core.admin.PruneResult
import dev.hermeskotlin.core.admin.SessionStats
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroupLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class HousekeepingUiState(
    val stats: SessionStats? = null,
    val emptyCount: Int? = null,
    val loadError: AdminNotice? = null,
    val loading: Boolean = false,
    val pruneDays: Int = 90,
    /** What a dry run found for [pruneDays]; a prune is only offered once it's known. */
    val preview: PruneResult? = null,
)

/** Counts, deleting empty chats and pruning old ones (previewed first). Other agents' chats have their own page. */
class HousekeepingViewModel(
    private val api: HousekeepingApi,
    @Suppress("unused") private val foreign: ForeignSessionsApi,
    diagnostics: DiagnosticsLog?,
) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(HousekeepingUiState())
    val state: StateFlow<HousekeepingUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = HousekeepingUiState()
    }

    override fun refresh() {
        _state.update { it.copy(loading = true, loadError = null, preview = null) }
        load({ url, p -> api.stats(url, p) }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { stats ->
            _state.update { it.copy(stats = stats, loading = false) }
            val url = gateway ?: return@load
            val p = profile
            viewModelScope.launch {
                (api.emptyCount(url, p) as? ApiResult.Success)?.value?.let { n -> if (gateway == url) _state.update { it.copy(emptyCount = n) } }
            }
        }
    }

    fun deleteEmpty() = act("empty", { url, p -> api.deleteEmpty(url, p) }) { n ->
        notify(AdminNotice(res = Res.string.gwadmin_sessions_empty_deleted, args = listOf(n)))
        refresh()
    }

    fun pickDays(days: Int) = _state.update { it.copy(pruneDays = days, preview = null) }

    fun preview() {
        val days = _state.value.pruneDays
        act("preview", { url, p -> api.prune(url, p, days, dryRun = true) }) { result -> if (_state.value.pruneDays == days) _state.update { it.copy(preview = result) } }
    }

    fun prune() {
        val days = _state.value.pruneDays
        act("prune", { url, p -> api.prune(url, p, days, dryRun = false) }) { result ->
            notify(AdminNotice(res = Res.string.gwadmin_sessions_pruned, args = listOf(result.removed)))
            refresh()
        }
    }

}

/** The chats this gateway keeps: how many and where they came from, then letting the empty and the old ones go, counted before anything goes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HousekeepingPage(
    gateway: GatewayUrl,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    /** Opens the page for other agents' chats (filter, search, preview, import). */
    onOpenImport: () -> Unit = {},
    model: HousekeepingViewModel = koinViewModel(),
) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    AdminScaffold(stringResource(Res.string.gwadmin_sessions), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
        val stats = state.stats
        val error = state.loadError
        if (stats == null) {
            if (error != null) {
                AdminLoadError(error, model::refresh)
            } else {
                AdminStatementLoading()
                AdminRowsLoading(rows = 3)
            }
            return@AdminScaffold
        }
        AdminNews(notice)
        LunaHermesStat(
            stats.total.toString(), pluralStringResource(Res.plurals.moon_admin_chats_kept, stats.total, stats.archived, stats.messages.toString()),
            Modifier.padding(horizontal = LunaHermesTextInset), big = true,
        )
        if (stats.bySource.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LunaGroupLabel(stringResource(Res.string.gwadmin_sessions_by_source))
                Column(Modifier.padding(horizontal = LunaHermesTextInset), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for ((source, count) in stats.bySource.entries.sortedByDescending { it.value }) AdminMeter(source, count.toString(), count / stats.total.coerceAtLeast(1).toFloat())
                }
            }
        }
        val empty = state.emptyCount ?: 0
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LunaGroupLabel(stringResource(Res.string.gwadmin_sessions_empty))
            AdminHint(stringResource(Res.string.gwadmin_sessions_empty_value, empty))
            if (empty > 0) {
                val delete = stringResource(Res.string.gwadmin_sessions_empty_delete)
                val ask = AdminAsk(delete, stringResource(Res.string.gwadmin_sessions_empty_delete_detail, empty), delete, destructive = true, run = model::deleteEmpty)
                AdminDangerWords(delete, onClick = { confirm.ask(ask) }, enabled = busy == null)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LunaGroupLabel(stringResource(Res.string.gwadmin_sessions_prune))
            AdminHint(stringResource(Res.string.gwadmin_sessions_prune_detail))
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (days in HousekeepingApi.PRUNE_DAYS) Chip(stringResource(Res.string.gwadmin_sessions_days, days), selected = state.pruneDays == days, onClick = { model.pickDays(days) })
            }
            // Counted first: letting go is only offered for a number that is known.
            val preview = state.preview
            if (preview == null) {
                Button(
                    stringResource(Res.string.gwadmin_sessions_preview), onClick = model::preview, modifier = Modifier.padding(horizontal = LunaHermesInset),
                    variant = ButtonVariant.Secondary, enabled = busy == null, loading = busy == "preview",
                )
            } else {
                val found = preview.matched ?: 0
                AdminOutcome(
                    stringResource(Res.string.gwadmin_sessions_preview_value, found, preview.skippedOpen), running = false, failed = false,
                    modifier = Modifier.padding(horizontal = LunaHermesInset, vertical = 4.dp),
                )
                if (found > 0) {
                    val prune = stringResource(Res.string.gwadmin_sessions_prune_now, found)
                    val ask = AdminAsk(prune, stringResource(Res.string.gwadmin_sessions_prune_confirm, found, state.pruneDays), prune, destructive = true, run = model::prune)
                    AdminDangerWords(prune, onClick = { confirm.ask(ask) }, enabled = busy == null)
                }
            }
        }
        AdminRow(stringResource(Res.string.gwa3_import), stringResource(Res.string.gwa3_import_detail), icon = Glyphs.MessagesSquare, onClick = onOpenImport)
    }
    AdminConfirmSheet(confirm)
}
