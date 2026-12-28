package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.MaintenanceApi
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.SegmentedControl
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListFilter
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

data class LogsUiState(
    val file: String = MaintenanceApi.LOG_FILES.first(),
    val level: String = "ALL",
    val search: String = "",
    val lines: List<String>? = null,
    val loadError: AdminNotice? = null,
    val loading: Boolean = false,
    /** Read again every few seconds while the page is open. */
    val follow: Boolean = false,
)

/** The gateway's log files, read on the gateway with its own filters; following them reads again every few seconds. */
class LogsViewModel(private val api: MaintenanceApi, diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    private val _state = MutableStateFlow(LogsUiState())
    val state: StateFlow<LogsUiState> = _state.asStateFlow()
    private var follower: Job? = null

    override fun reset() {
        follower?.cancel()
        _state.value = LogsUiState()
    }

    override fun refresh() {
        val s = _state.value
        _state.update { it.copy(loading = true, loadError = null) }
        load(
            { url, p -> api.logs(url, p, s.file, LINES, s.level, s.search) },
            onError = { e -> _state.update { it.copy(loading = false, loadError = e) } },
        ) { log -> _state.update { it.copy(lines = log.lines, loading = false) } }
    }

    fun pick(file: String? = null, level: String? = null, search: String? = null) {
        _state.update { it.copy(file = file ?: it.file, level = level ?: it.level, search = search ?: it.search, lines = if (file != null) null else it.lines) }
        refresh()
    }

    fun setFollow(on: Boolean) {
        _state.update { it.copy(follow = on) }
        follower?.cancel()
        if (!on) return
        follower = viewModelScope.launch {
            while (isActive) {
                delay(FOLLOW_MS)
                val url = gateway ?: return@launch
                val s = _state.value
                val read = api.logs(url, profile, s.file, LINES, s.level, s.search)
                if (gateway == url && read is ApiResult.Success && _state.value.file == s.file) _state.update { it.copy(lines = read.value.lines) }
            }
        }
    }

    /** Stops following when the page goes away: nothing reads in the background. */
    fun stopFollowing() = setFollow(false)

    companion object {
        const val LINES = 300
        private const val FOLLOW_MS = 3_000L
    }
}

/** How bad a line of a log is, by the word it says it with. */
internal enum class LogLevel { Debug, Info, Warning, Error }

/** One line of a log: how bad it is, and where in it the [word] stands that says so. Without one it goes with the line before, as a traceback does with its error. */
internal data class LogLine(val words: String, val level: LogLevel, val word: IntRange? = null)

/** The level stands near the start, after the time; further on, the same word is part of what was logged. */
private const val LEVEL_WITHIN = 64

private val LEVEL_WORD = Regex("""\b(DEBUG|INFO|WARNING|WARN|ERROR|CRITICAL|FATAL)\b""")

/** [lines] with the level each one has, or takes from the one before it. */
internal fun logLines(lines: List<String>): List<LogLine> {
    var level = LogLevel.Info
    return lines.map { line ->
        val word = LEVEL_WORD.find(line)?.takeIf { it.range.first < LEVEL_WITHIN }
        if (word != null) {
            level = when (word.value) {
                "DEBUG" -> LogLevel.Debug
                "INFO" -> LogLevel.Info
                "WARNING", "WARN" -> LogLevel.Warning
                else -> LogLevel.Error
            }
        }
        LogLine(line, level, word?.range)
    }
}

/**
 * The gateway's logs: the whole page is the log, open at its end, where the newest lines are. Which file, how bad a line
 * must be, what it must say and whether to follow it are in one sheet; the line under the title says what is chosen.
 */
@OptIn(ExperimentalLayoutApi::class, kotlinx.coroutines.FlowPreview::class)
@Composable
internal fun LogsPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, onSessionExpired: () -> Unit, model: LogsViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    AdminSessionExpiry(model, onSessionExpired)
    DisposableEffect(model) { onDispose { model.stopFollowing() } }
    val state by model.state.collectAsStateWithLifecycle()
    val search = rememberTextFieldState(state.search)
    LaunchedEffect(search) {
        snapshotFlow { search.text.toString() }.debounce(500).collect { if (it != model.state.value.search) model.pick(search = it) }
    }
    var choosing by remember { mutableStateOf(false) }
    val chosen = stringResource(Res.string.moon_admin_log_shown)
    AdminTextPage(
        stringResource(Res.string.gwadmin_logs), onBack,
        subtitle = listOfNotNull(
            stringResource(Res.string.gwadmin_logs_lines, state.file),
            state.level.takeIf { it != "ALL" }?.let { stringResource(Res.string.moon_admin_log_level_up, it.lowercase()) },
            state.search.takeIf { it.isNotBlank() }?.let { "“$it”" },
            if (state.follow) stringResource(Res.string.moon_admin_log_followed) else null,
        ).joinToString(", "),
        loading = state.loading, onRefresh = model::refresh,
        actions = { IconButton(Glyphs.ListFilter, contentDescription = chosen, onClick = { choosing = true }) },
    ) { end ->
        val lines = state.lines
        val error = state.loadError
        when {
            lines == null && error != null -> Box(Modifier.padding(horizontal = PageGutter - LunaHermesTextInset)) { AdminLoadError(error, model::refresh) }
            lines == null -> AdminTextLoading()
            lines.isEmpty() -> AdminTextNote(stringResource(Res.string.gwadmin_logs_empty))
            // Newest last, as a log reads; the gateway already cut it to the last lines.
            else -> AdminLogText(lines, end)
        }
    }
    LunaChatSheet(choosing, onDismiss = { choosing = false }) {
        LunaHermesLook {
            LunaSheetTitle(chosen)
            Column(Modifier.padding(horizontal = LunaSheetEdge)) { LunaHermesFind(search, stringResource(Res.string.gwadmin_logs_search)) }
            LunaSheetLabel(stringResource(Res.string.moon_admin_log_file))
            SegmentedControl(MaintenanceApi.LOG_FILES, selected = state.file, onSelect = { model.pick(file = it) }, optionLabel = { it }, modifier = Modifier.padding(horizontal = LunaSheetEdge, vertical = 6.dp))
            LunaSheetLabel(stringResource(Res.string.moon_admin_log_level))
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (level in MaintenanceApi.LOG_LEVELS) {
                    Chip(level.lowercase().replaceFirstChar { it.uppercase() }, selected = state.level == level, onClick = { model.pick(level = level) })
                }
            }
            LunaSheetCard(Modifier.padding(top = 8.dp)) {
                SwitchRow(stringResource(Res.string.gwadmin_logs_follow), stringResource(Res.string.gwadmin_logs_follow_detail), state.follow, model::setFollow)
            }
        }
    }
}

/** A log on an [AdminTextPage], open at its end: how bad a line is told by its ink, and by its own word in a colour. */
@Composable
internal fun AdminLogText(lines: List<String>, end: Dp) {
    val scroll = rememberScrollFromEnd()
    val inks = LogInks(Theme[colors][text], Theme[colors][textSecondary], Theme[colors][textTertiary], Theme[colors][warning], Theme[colors][danger])
    val words = remember(lines, inks) { logText(logLines(lines), inks) }
    Box(Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll)) {
        CopyableOnDesktop {
            Text(words, style = Theme[typography][code], color = inks.plain, modifier = Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 18.dp, bottom = end + 24.dp))
        }
    }
}

/** What a log is written in: a line worth reading, a [plain] one, its time and what only a debugger wants, and the two words that are bad news. */
private data class LogInks(val strong: Color, val plain: Color, val quiet: Color, val warning: Color, val error: Color)

private fun logText(lines: List<LogLine>, inks: LogInks): AnnotatedString = buildAnnotatedString {
    lines.forEachIndexed { i, line ->
        if (i > 0) append('\n')
        val ink = when (line.level) {
            LogLevel.Debug -> inks.quiet
            LogLevel.Info -> inks.plain
            LogLevel.Warning, LogLevel.Error -> inks.strong
        }
        val word = line.word
        if (word == null) {
            withStyle(SpanStyle(color = ink)) { append(line.words) }
        } else {
            withStyle(SpanStyle(color = inks.quiet)) { append(line.words.substring(0, word.first)) }
            val said = when (line.level) {
                LogLevel.Warning -> inks.warning
                LogLevel.Error -> inks.error
                else -> inks.quiet
            }
            withStyle(SpanStyle(color = said)) { append(line.words.substring(word)) }
            withStyle(SpanStyle(color = ink)) { append(line.words.substring(word.last + 1)) }
        }
    }
}
