package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.ForeignPreview
import dev.hermeskotlin.core.admin.ForeignSession
import dev.hermeskotlin.core.admin.ForeignSessionsApi
import dev.hermeskotlin.core.admin.ForeignTurn
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class ForeignImportUiState(
    /** `claude`, `codex`, or null for both. */
    val source: String? = null,
    val sessions: List<ForeignSession>? = null,
    val nextOffset: Int? = null,
    val unreadable: Int = 0,
    val loading: Boolean = false,
    val loadError: AdminNotice? = null,
    val query: String = "",
    /** The chat being previewed, and its tail once read. */
    val previewing: ForeignSession? = null,
    val preview: ForeignPreview? = null,
    /** The Hermes chat the last import made (or found), ready to open. */
    val imported: Pair<String, String>? = null,
) {
    val shown: List<ForeignSession> get() = ForeignSessionsApi.search(sessions.orEmpty(), query)
}

/** Claude Code and Codex chats on the gateway's machine: filter, search, preview, import, then open in the chat. */
class ForeignImportViewModel(private val api: ForeignSessionsApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(ForeignImportUiState())
    val state: StateFlow<ForeignImportUiState> = _state.asStateFlow()

    override fun reset() {
        _state.value = ForeignImportUiState()
    }

    override fun refresh() {
        val source = _state.value.source
        _state.update { it.copy(loading = true, loadError = null, sessions = null, nextOffset = null) }
        load({ url, p -> rpc { api.list(url, p, 0, PAGE, source) } }, onError = { e -> _state.update { it.copy(loading = false, loadError = e) } }) { page ->
            if (_state.value.source != source) return@load
            _state.update { it.copy(loading = false, sessions = page.sessions, nextOffset = page.nextOffset, unreadable = page.unreadable) }
        }
    }

    fun pickSource(source: String?) {
        if (_state.value.source == source) return
        _state.update { it.copy(source = source) }
        refresh()
    }

    fun search(query: String) = _state.update { it.copy(query = query) }

    fun more() {
        val offset = _state.value.nextOffset ?: return
        val source = _state.value.source
        actRpc("more", { url, p -> api.list(url, p, offset, PAGE, source) }) { page ->
            if (_state.value.source != source) return@actRpc
            _state.update { it.copy(sessions = it.sessions.orEmpty() + page.sessions.filter { s -> it.sessions.orEmpty().none { o -> o.id == s.id } }, nextOffset = page.nextOffset, unreadable = it.unreadable + page.unreadable) }
        }
    }

    fun preview(session: ForeignSession) {
        _state.update { it.copy(previewing = session, preview = null) }
        actRpc("preview:${session.id}", { url, p -> api.preview(url, p, session.id) }) { preview ->
            if (_state.value.previewing?.id == session.id) _state.update { it.copy(preview = preview) }
        }
    }

    fun closePreview() = _state.update { it.copy(previewing = null, preview = null) }

    fun import(session: ForeignSession) = actRpc("import:${session.id}", { url, p -> api.import(url, p, session.id) }) { (id, already) ->
        if (id != null) _state.update { it.copy(imported = id to session.title) }
        notify(AdminNotice(res = if (already) Res.string.gwadmin_foreign_already else Res.string.gwadmin_foreign_imported, args = listOf(session.title)))
    }

    companion object {
        const val PAGE = 25
    }
}

/** Other agents' chats on the gateway's machine: found by words and by whose they are; each opens as the conversation it is, and can be brought in from there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ForeignImportPage(
    gateway: GatewayUrl,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    /** Opens a Hermes chat by id and title; null where the app can't from here. */
    onOpenSession: ((String, String?) -> Unit)?,
    model: ForeignImportViewModel = koinViewModel(),
) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    val state by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    val confirm = rememberAdminConfirm()
    val search = rememberTextFieldState(state.query)
    LaunchedEffect(search) { snapshotFlow { search.text.toString() }.collect(model::search) }
    AdminEntryOver(
        state.previewing, onClose = { model.closePreview() },
        entry = { session -> ForeignChat(session, state, notice, busy, confirm, model, onOpenSession) },
    ) {
        AdminScaffold(stringResource(Res.string.gwa3_import), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh) {
            // What narrows the list is one block: words to look for, then whose chats.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LunaHermesFind(search, stringResource(Res.string.gwa3_import_search))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(stringResource(Res.string.gwa3_import_all), selected = state.source == null, onClick = { model.pickSource(null) })
                    Chip("Claude Code", selected = state.source == "claude", onClick = { model.pickSource("claude") })
                    Chip("Codex", selected = state.source == "codex", onClick = { model.pickSource("codex") })
                }
            }
            AdminNews(notice)
            OpenImported(state.imported, onOpenSession)
            val sessions = state.sessions
            val error = state.loadError
            if (sessions == null) {
                if (error != null) AdminLoadError(error, model::refresh) else AdminRowsLoading()
                return@AdminScaffold
            }
            LunaGroup(stringResource(Res.string.gwa3_import_found), flat = true) {
                val shown = state.shown
                if (shown.isEmpty()) AdminHint(stringResource(Res.string.gwadmin_foreign_none))
                for (session in shown) {
                    AdminRow(session.title, foreignFacts(session), seed = session.id, more = session.excerpt.lines().firstOrNull(), enabled = busy == null, onClick = { model.preview(session) })
                }
            }
            if (state.unreadable > 0) AdminHint(stringResource(Res.string.gwa3_import_unreadable, state.unreadable))
            if (state.nextOffset != null) {
                AdminPageKey(stringResource(Res.string.gwa3_more), onClick = model::more, variant = ButtonVariant.Secondary, enabled = busy == null, loading = busy == "more")
            }
            AdminHint(stringResource(Res.string.gwadmin_foreign_intro))
        }
    }
    AdminConfirmSheet(confirm)
}

/** Whose chat it is, how long, and the folder it was about. */
@Composable
private fun foreignFacts(session: ForeignSession): String =
    listOfNotNull(sourceLabel(session.source), stringResource(Res.string.gwadmin_foreign_turns, session.turns), session.cwd).joinToString(", ")

private fun sourceLabel(source: String): String? = when (source) {
    "claude" -> "Claude Code"
    "codex" -> "Codex"
    "" -> null
    else -> source
}

/** The way to the Hermes chat the last import made, for as long as this page is open. */
@Composable
private fun OpenImported(imported: Pair<String, String>?, onOpenSession: ((String, String?) -> Unit)?) {
    if (imported == null || onOpenSession == null) return
    val (id, title) = imported
    AdminPageKey(stringResource(Res.string.gwa3_import_open, title), onClick = { onOpenSession(id, title) }, icon = Glyphs.MessagesSquare)
}

/** The end of one such chat, set as Luna sets its own, and bringing it in. */
@Composable
private fun ForeignChat(
    session: ForeignSession,
    state: ForeignImportUiState,
    notice: AdminNotice?,
    busy: String?,
    confirm: AdminConfirmState,
    model: ForeignImportViewModel,
    onOpenSession: ((String, String?) -> Unit)?,
) {
    AdminPage(session.title, onBack = { model.closePreview() }, subtitle = foreignFacts(session), loading = busy != null, actions = { AdminHeadWorld(session.id) }) {
        AdminNews(notice)
        val mine = state.imported?.takeIf { it.second == session.title }
        if (mine != null && onOpenSession != null) {
            OpenImported(mine, onOpenSession)
        } else {
            val import = stringResource(Res.string.gwadmin_foreign_import)
            val ask = AdminAsk(import, stringResource(Res.string.gwadmin_foreign_import_detail, session.title, session.label), import) { model.import(session) }
            AdminPageKey(import, onClick = { confirm.ask(ask) }, enabled = busy == null, loading = busy == "import:${session.id}", icon = Glyphs.Download)
        }
        val preview = state.preview
        if (preview == null) {
            if (busy == "preview:${session.id}") AdminTextLoading(side = LunaHermesTextInset)
            return@AdminPage
        }
        if (preview.alreadyImported != null) AdminHint(stringResource(Res.string.gwa3_import_already_hint))
        if (preview.truncated) AdminHint(stringResource(Res.string.gwa3_import_tail, preview.turns.size, preview.total))
        for (turn in preview.turns) ForeignTurnText(turn)
    }
}

/** What was asked in the book's voice, what was answered in the text one reads in; anything else (a tool's) under whose it is. */
@Composable
private fun ForeignTurnText(turn: ForeignTurn) {
    val words = turn.content.take(600)
    val asked = turn.role == "user"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!asked && turn.role != "assistant") AdminHint(turn.role.replaceFirstChar { it.uppercase() })
        CopyableOnDesktop {
            Text(
                words, style = if (asked) askedStyle(words) else Theme[typography][body], color = Theme[colors][text],
                modifier = Modifier.padding(horizontal = LunaHermesTextInset).then(if (asked) Modifier.semantics { heading() } else Modifier),
            )
        }
    }
}
