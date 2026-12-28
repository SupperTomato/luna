package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.FullToolOutput
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.CodeView
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

internal fun interface ToolOutputReader {
    suspend fun read(tool: ToolActivity): FullToolOutput
}

internal val LocalToolOutputReader = staticCompositionLocalOf<ToolOutputReader?> { null }

/** Bind each read to the chat that drew the row, not the selected route when a tap lands. */
@Composable
internal fun rememberToolOutputReader(
    viewModel: ChatViewModel, chat: ChatSession?, storedId: String?, link: ConnectionState.Connected?,
): ToolOutputReader? = remember(viewModel, chat, storedId, link?.client) {
    if (chat == null || storedId == null) return@remember null
    ToolOutputReader { tool ->
        fun current(): Boolean {
            val target = viewModel.targetFor(chat) ?: return false
            return viewModel.screenShown.value && chat === viewModel.gatewayScreenOwner.value &&
                chat.ownerVersion == viewModel.chatOwnerVersion.value && chat.state.value.storedSessionId == storedId &&
                target.gateway.gatewayUrl == chat.gateway && target.profile == chat.profile &&
                (tool.savedOutput?.needsGateway != true || (link?.gateway == chat.gateway && viewModel.connectionState.value === link))
        }
        if (!current()) return@ToolOutputReader FullToolOutput.Unavailable
        val result = withContext(Dispatchers.Default) { chat.fullToolOutput(tool) }
        if (current()) result else FullToolOutput.Unavailable
    }
}

/** The original output block stays usable during a read and on failure. No request on composition or expansion. */
@Composable
internal fun ExpandableToolOutput(tool: ToolActivity, messageKey: String?, preview: @Composable () -> Unit) {
    val saved = tool.savedOutput
    if (saved == null || tool.running) {
        preview()
        return
    }
    val reader = LocalToolOutputReader.current
    // Losing the viewer, source or connection cancels the read. Never put the body in a saved-state Bundle.
    key(reader, saved, messageKey, tool.id, tool.name) {
        val scope = rememberCoroutineScope()
        var loading by remember { mutableStateOf(false) }
        var expanded by remember { mutableStateOf(false) }
        var result by remember { mutableStateOf<FullToolOutput?>(null) }
        val ready = result as? FullToolOutput.Ready
        if (expanded && ready != null) FullOutputText(ready) else preview()
        val note = when {
            !saved.available || reader == null || result == FullToolOutput.Unavailable -> Res.string.tools85_unavailable
            result == FullToolOutput.TooLarge -> Res.string.tools85_too_large
            result == FullToolOutput.Failed -> Res.string.tools85_failed
            else -> null
        }
        if (note != null) Text(stringResource(note), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        if (reader != null && (note == null || result == FullToolOutput.Failed)) {
            val label = when {
                loading -> Res.string.tools85_loading
                expanded -> Res.string.tools85_collapse
                result == FullToolOutput.Failed -> Res.string.chat_try_again
                else -> Res.string.tools85_view
            }
            Button(
                // Its word stands on the margin, under the other words, the light of a press a little past it.
                text = stringResource(label), modifier = Modifier.offset(x = -ButtonSize.Small.horizontalPadding),
                size = ButtonSize.Small, variant = ButtonVariant.Ghost,
                loading = loading, enabled = !loading,
                onClick = {
                    if (ready != null) expanded = !expanded
                    else if (!loading) {
                        loading = true
                        result = null
                        scope.launch {
                            try {
                                val read = reader.read(tool)
                                result = if (read is FullToolOutput.Ready) {
                                    val plain = withContext(Dispatchers.Default) { stripAnsi(read.text) }
                                    if (plain.isBlank()) FullToolOutput.Failed else read.copy(text = plain)
                                } else read
                                expanded = result is FullToolOutput.Ready
                            } catch (cancelled: CancellationException) {
                                currentCoroutineContext().ensureActive()
                                result = FullToolOutput.Failed
                            } catch (_: Exception) {
                                result = FullToolOutput.Failed
                            } finally {
                                loading = false
                            }
                        }
                    }
                },
            )
        }
    }
}

/** Only selectable text, never new cards, links or media. Copy stays within Android's clipboard budget. */
@Composable
private fun FullOutputText(output: FullToolOutput.Ready) {
    val pages = remember(output) { toolOutputPages(output.text) }
    var page by remember(output) { mutableIntStateOf(0) }
    val paged = pages.size > 1
    WellTitle(
        stringResource(if (output.failed) Res.string.chat_tool_error else Res.string.tools85_full),
        copy = pages[page],
        color = Theme[colors][if (output.failed) danger else textSecondary],
        copyLabel = stringResource(if (paged) Res.string.tools85_copy_page else Res.string.tools85_copy),
    )
    // The same well as every other piece of code: the lines scroll inside its rim, never over it.
    key(page) {
        CodeView(
            text = pages[page], language = null, wrap = true,
            modifier = Modifier.workWell().fillMaxWidth().heightIn(max = 300.dp).padding(vertical = 8.dp),
        )
    }
    if (paged) Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(Glyphs.ChevronLeft, stringResource(Res.string.tools85_previous), { if (page > 0) page-- }, enabled = page > 0)
        Text(stringResource(Res.string.chat_pdf_page_of, page + 1, pages.size), style = Theme[typography][caption], color = Theme[colors][textSecondary])
        IconButton(Glyphs.ChevronRight, stringResource(Res.string.tools85_next), { if (page < pages.lastIndex) page++ }, enabled = page < pages.lastIndex)
    }
}

internal fun toolOutputPages(text: String): List<String> = buildList {
    var start = 0
    while (start < text.length) {
        var end = minOf(start + 100_000, text.length)
        if (end < text.length) {
            val lineEnd = text.lastIndexOf('\n', end - 1) + 1
            if (lineEnd > start + 50_000) end = lineEnd
            if (text[end - 1].isHighSurrogate() || (text[end - 1] == '\r' && text[end] == '\n')) end--
        }
        add(text.substring(start, end))
        start = end
    }
}
