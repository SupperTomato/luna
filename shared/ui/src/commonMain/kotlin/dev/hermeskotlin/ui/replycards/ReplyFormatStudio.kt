package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.replyformats.ReplyFormats
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.WandSparkles
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import org.jetbrains.compose.resources.stringResource

/**
 * "Design a format…" in a settled reply's menu, in an open chat (Settings › Chat › Reply formats): a sheet to describe
 * how replies like this one should look, which asks Hermes for a ```luna-format-draft (a paid turn, only on the tap of
 * Ask Hermes) or puts that request in the composer to look over first. The draft comes back as a preview with Approve.
 */
@Composable
internal fun replyFormatItems(message: ChatMessage.Assistant, text: String): List<RowMenuItem> {
    if (!LocalAppSettings.current.replies4.replyFormats || message.streaming || text.isBlank()) return emptyList()
    val host = LocalReplyCardsHost.current ?: return emptyList()
    var open by remember { mutableStateOf(false) }
    // Composed only once opened: every reply's menu offers it.
    if (open) ReplyFormatStudioSheet(text, host, onClose = { open = false })
    return listOf(RowMenuItem(stringResource(Res.string.replies4_format_design), Glyphs.WandSparkles) { open = true })
}

@Composable
internal fun ReplyFormatStudioSheet(reply: String, host: ReplyCardsHost?, onClose: () -> Unit) {
    var visible by remember { mutableStateOf(true) }
    val wish = rememberTextFieldState()
    val desktop = LocalDesktopLayout.current

    // Closed by one of its own keys, a phone's sheet slides out and then says so; a desktop's panel is simply gone.
    fun close() {
        visible = false
        if (desktop) onClose()
    }
    LunaChatSheet(visible = visible, onDismiss = { visible = false; onClose() }) {
        LunaSheetTitle(stringResource(Res.string.replies4_format_studio_title), stringResource(Res.string.replies4_format_studio_detail))
        Column(Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge)) {
            TextField(
                wish,
                modifier = Modifier.fillMaxWidth(),
                placeholder = stringResource(Res.string.replies4_format_studio_hint),
                singleLine = false,
                maxLines = 5,
            )
            CardQuiet(stringResource(Res.string.replies4_format_send_note), Modifier.padding(top = 12.dp, bottom = 18.dp), color = Theme[colors][textTertiary])
            val send = host?.send
            Button(
                stringResource(Res.string.replies4_format_send),
                onClick = {
                    send?.invoke(ReplyFormats.draftPrompt(reply, wish.text.toString()))
                    close()
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = send != null,
            )
            if (host != null) {
                Button(
                    stringResource(Res.string.replies4_format_compose),
                    onClick = {
                        host.compose(ReplyFormats.draftPrompt(reply, wish.text.toString()))
                        close()
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    variant = ButtonVariant.Ghost,
                )
            }
        }
    }
}
