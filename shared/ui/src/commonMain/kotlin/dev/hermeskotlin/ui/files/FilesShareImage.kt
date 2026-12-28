package dev.hermeskotlin.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog as WindowDialog
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ImageDown
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.FolderPageFrame
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The most of a reply a shared picture holds; a longer one ends with an ellipsis. */
const val FILES_CARD_MAX_CHARS = 6_000

/** [text] as it goes on a card: whole, or cut at a line or word near [FILES_CARD_MAX_CHARS] with an ellipsis. */
fun filesCardText(text: String): String {
    val trimmed = text.trim()
    if (trimmed.length <= FILES_CARD_MAX_CHARS) return trimmed
    val cut = trimmed.lastIndexOf('\n', FILES_CARD_MAX_CHARS).takeIf { it > FILES_CARD_MAX_CHARS / 2 }
        ?: trimmed.lastIndexOf(' ', FILES_CARD_MAX_CHARS).takeIf { it > FILES_CARD_MAX_CHARS / 2 }
        ?: FILES_CARD_MAX_CHARS
    return trimmed.substring(0, cut).trimEnd() + " …"
}

/** How wide the picture of a reply is drawn, where the window has that much room. */
private val CARD_WIDTH = 420.dp

/**
 * A reply drawn as a picture in the app's theme, shown first, then shared (or saved, on the desktop) as a PNG. It holds
 * the reply's text and who said it, nothing else: no gateway, no chat title, no other messages.
 */
@Composable
internal fun FilesShareImageDialog(text: String, speaker: String, onDismiss: () -> Unit) {
    val layer = rememberGraphicsLayer()
    val media = rememberMediaActions()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    val card = remember(text) { filesCardText(text) }
    WindowDialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        PlatformBackHandler(enabled = true, onBack = onDismiss)
        FolderPageFrame {
            LunaPageHead(stringResource(Res.string.files3_share_title), onBack = onDismiss, large = false)
            Box(
                Modifier.weight(1f).fillMaxWidth().verticalScrollWithBar()
                    .padding(start = PageCardSide, end = PageCardSide, top = 6.dp, bottom = 24.dp),
            ) {
                // Round only here: the picture itself has square corners, which the app it goes to rounds as it likes.
                Box(
                    Modifier.width(CARD_WIDTH).clip(RoundedCornerShape(Theme[radii][radiusLarge])).drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    },
                ) {
                    FilesReplyCard(card, speaker)
                }
            }
            said?.let {
                Text(
                    it,
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                    modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 6.dp, bottom = 4.dp),
                )
            }
            Button(
                stringResource(if (isDesktop) Res.string.files3_share_save else Res.string.files3_share_send),
                onClick = {
                    if (busy) return@Button
                    busy = true
                    scope.launch {
                        try {
                            val bitmap = layer.toImageBitmap()
                            val png = withContext(Dispatchers.Default) { filesEncodePng(bitmap) }
                            if (isDesktop) said = media.saveOutcome(png, "reply.png")?.text else media.share(png, "reply.png")
                        } catch (e: Exception) {
                            said = e.message
                        } finally {
                            busy = false
                        }
                    }
                },
                loading = busy,
                // As wide as the words in the picture over it.
                modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 6.dp, bottom = 16.dp)
                    .widthIn(max = CARD_WIDTH - (PageGutter - PageCardSide) * 2).fillMaxWidth(),
            )
        }
    }
}

/** A reply's Share as picture. */
@Composable
internal fun filesShareImageItems(message: dev.hermeskotlin.core.chat.ChatMessage.Assistant, text: String): List<dev.hermeskotlin.ui.sessions.RowMenuItem> {
    if (message.streaming || text.isBlank()) return emptyList()
    var open by remember { mutableStateOf(false) }
    if (open) FilesShareImageDialog(text, "Hermes", onDismiss = { open = false })
    return listOf(dev.hermeskotlin.ui.sessions.RowMenuItem(stringResource(Res.string.files3_share_item), Glyphs.ImageDown) { open = true })
}

/** The picture itself, one pane from edge to edge: who spoke, then the reply as the chat shows it. */
@Composable
internal fun FilesReplyCard(text: String, speaker: String) {
    Column(
        // The surface lets the ground through, and a picture has nothing behind it.
        Modifier.fillMaxWidth().background(Theme[colors][background]).background(Theme[colors][surface]).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(speaker, style = Theme[typography][heading], color = Theme[colors][textColor], maxLines = 1, overflow = TextOverflow.Ellipsis)
        MarkdownText(text)
    }
}
