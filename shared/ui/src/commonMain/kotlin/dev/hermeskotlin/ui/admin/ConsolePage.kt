package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.ConsoleLine
import dev.hermeskotlin.core.admin.ConsoleState
import dev.hermeskotlin.core.admin.GatewayConsole
import dev.hermeskotlin.core.diagnostics.DiagnosticsLog
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The gateway's Hermes Console for this page: opened when the page binds, closed when it goes. */
class ConsoleViewModel(private val console: GatewayConsole, private val diagnostics: DiagnosticsLog?) : AdminViewModel(diagnostics) {
    val state: StateFlow<ConsoleState> = console.state

    override fun reset() = console.close()

    override fun refresh() {
        val url = gateway ?: return
        diagnostics?.record("console", "opening")
        console.open(viewModelScope, url, profile)
    }

    fun send(line: String) {
        viewModelScope.launch { console.send(line) }
    }

    fun confirm() {
        viewModelScope.launch { console.confirm() }
    }

    fun cancel() {
        viewModelScope.launch { console.cancel() }
    }

    override fun onCleared() {
        console.close()
    }
}

/** The console: the page is what was typed and what came of it, and the line one types on stands at its foot. */
@Composable
internal fun ConsolePage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, model: ConsoleViewModel = koinViewModel()) {
    LaunchedEffect(gateway, profile) { model.bind(gateway, profile) }
    val state by model.state.collectAsStateWithLifecycle()
    val input = rememberTextFieldState()
    val list = rememberLazyListState()
    LaunchedEffect(state.lines.size) { if (state.lines.isNotEmpty()) list.scrollToItem(state.lines.lastIndex) }
    val closed = state.phase == ConsoleState.Phase.Closed
    val dead = closed && state.lines.isEmpty() && state.error != null
    val send = {
        val line = input.text.toString()
        if (line.isNotBlank() && !state.running && state.confirm == null) {
            model.send(line)
            input.clearText()
        }
    }
    AdminTextPage(
        stringResource(Res.string.gwadmin_console), onBack, subtitle = profile,
        actions = {
            if (closed && !dead) IconButton(Glyphs.Plug, contentDescription = stringResource(Res.string.gwadmin_console_reconnect), onClick = model::refresh)
        },
        foot = if (dead) {
            null
        } else {
            {
                state.error?.takeIf { closed }?.let { AdminOutcome(it, running = false, failed = true, modifier = Modifier.padding(horizontal = PageGutter, vertical = 4.dp)) }
                AdminCommandLine(
                    input, hint = stringResource(Res.string.moon_admin_type_command), lead = state.prompt.trim(),
                    runLabel = stringResource(Res.string.gwadmin_console_run), onRun = send,
                    enabled = state.phase == ConsoleState.Phase.Open && state.confirm == null,
                    running = state.running, stopLabel = stringResource(Res.string.gwadmin_console_stop), onStop = model::cancel,
                )
            }
        },
    ) { end ->
        when {
            dead -> EmptyState(Glyphs.SquareTerminal, stringResource(Res.string.gwadmin_console_closed), state.error.orEmpty(), error = true) {
                Button(stringResource(Res.string.gwadmin_console_reconnect), onClick = model::refresh, variant = ButtonVariant.Secondary)
            }
            state.lines.isEmpty() && state.phase == ConsoleState.Phase.Connecting -> AdminTextLoading()
            state.lines.isEmpty() -> AdminTextNote(stringResource(Res.string.gwadmin_console_intro))
            else -> CopyableOnDesktop {
                ScrollbarBox(list) {
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = 18.dp, bottom = end + 24.dp)) {
                        itemsIndexed(state.lines) { i, line -> ConsoleText(line, first = i == 0) }
                    }
                }
            }
        }
    }
    // The gateway holds a command that changes something until it's confirmed here.
    AdminAskSheet(
        state.confirm?.let { AdminAsk(stringResource(Res.string.gwadmin_console_confirm), it.message, stringResource(Res.string.gwadmin_console_run), run = model::confirm) },
        onDismiss = model::cancel, command = state.confirm?.command, onConfirm = { it.run() },
    )
    // Leaving the page closes the console; coming back opens a new one.
    DisposableEffect(model) { onDispose { model.unbind() } }
}

/** One line of the console. What was typed is the brightest and has air over it, so that each command and its answer read as one. */
@Composable
private fun ConsoleText(line: ConsoleLine, first: Boolean) {
    Text(
        line.text.ifEmpty { " " },
        style = Theme[typography][code],
        color = Theme[colors][
            when (line.kind) {
                ConsoleLine.Kind.Input -> text
                ConsoleLine.Kind.Error -> danger
                ConsoleLine.Kind.Info -> textTertiary
                ConsoleLine.Kind.Output -> textSecondary
            },
        ],
        modifier = Modifier.padding(top = if (line.kind == ConsoleLine.Kind.Input && !first) 16.dp else 0.dp),
    )
}
