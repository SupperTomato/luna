package dev.hermeskotlin.ui.assistant

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.AttachmentKind
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ShownAttachment
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Maximize2
import dev.hermeskotlin.designsystem.icons.ScanText
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.MessageTimeLabel
import dev.hermeskotlin.ui.chat.SentAttachments
import dev.hermeskotlin.ui.chat.rememberImageBitmap
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The messages the panel shows: what was asked, and every answer with something in it. */
internal fun assistantExchanges(messages: List<ChatMessage>): List<ChatMessage> = messages.filter {
    it is ChatMessage.User && !it.hidden || it is ChatMessage.Assistant && it.text.isNotBlank()
}

/**
 * What was asked and answered: each question small and quiet, its answer in the page's own text on the same margin, with
 * nothing round either. The end stays in view as it is written. Once the last answer stands ([answered]), what one does with
 * it stands under it.
 */
@Composable
internal fun AssistantExchanges(messages: List<ChatMessage>, answered: Boolean, onOpenLuna: () -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(scroll) {
        // Before the first layout it says there is no end.
        snapshotFlow { scroll.maxValue }.filter { it != Int.MAX_VALUE }.collectLatest { scroll.animateScrollTo(it) }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .fadeWhereMore(scroll)
            .verticalScroll(scroll)
            .padding(start = SheetGutter, end = SheetGutter, top = 4.dp, bottom = 16.dp),
    ) {
        messages.forEachIndexed { index, message ->
            key(message.key) {
                when (message) {
                    is ChatMessage.User -> Asked(message, Modifier.padding(top = if (index == 0) 0.dp else 28.dp))
                    is ChatMessage.Assistant -> MarkdownText(message.text, Modifier.padding(top = if (index == 0) 0.dp else 10.dp), streaming = message.streaming)
                    else -> Unit
                }
            }
        }
        val answer = messages.lastOrNull() as? ChatMessage.Assistant
        if (answered && answer != null) AnswerKeys(answer.text, onOpenLuna)
    }
}

/** A question, small over its answer; what was shown with it is a small picture at the line's start. */
@Composable
private fun Asked(message: ChatMessage.User, modifier: Modifier) {
    val (screen, others) = remember(message.attachments) { message.attachments.partition { it.isScreen } }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (others.isNotEmpty()) SentAttachments(others)
        if (screen.isNotEmpty() || message.text.isNotBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (screen.isNotEmpty()) ShownScreen(screen)
                Text(message.text, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
                MessageTimeLabel(message.timestamp)
            }
        }
    }
}

/** The screen, or the part of it that was circled, as it went along with a question; the mark of a text where no picture did. */
@Composable
private fun ShownScreen(screen: List<ShownAttachment>) {
    val shot = screen.firstOrNull { it.kind == AttachmentKind.Image }
    val circled = shot?.name == ScreenContext.CIRCLED_NAME
    val picture = shot?.let { it.thumbnail ?: it.original }?.let { rememberImageBitmap(it, maxEdge = 160) }
    val words = stringResource(if (circled) Res.string.assistant_what_you_circled else Res.string.assistant_this_screen)
    if (picture == null) {
        UnstyledIcon(Glyphs.ScanText, contentDescription = words, tint = Theme[colors][textTertiary], modifier = Modifier.size(18.dp))
        return
    }
    val shape = RoundedCornerShape(Theme[radii][radiusXSmall] / 2)
    // A circled strip stays the strip it was; the whole screen is cut to its own shape.
    val room = if (circled) Modifier.heightIn(max = 34.dp).widthIn(max = 56.dp) else Modifier.size(width = 22.dp, height = 34.dp)
    Image(picture, contentDescription = words, contentScale = if (circled) ContentScale.Fit else ContentScale.Crop, modifier = room.clip(shape))
}

/** The screen as the assistant sends it ([ScreenContext.toAttachments]), with its picture at hand if it had one. */
private val ShownAttachment.isScreen: Boolean
    get() = name == ScreenContext.TEXT_NAME ||
        (name == ScreenContext.SCREENSHOT_NAME || name == ScreenContext.CIRCLED_NAME) && (thumbnail != null || original != null)

/** What one does with an answer here: take its words along, or go on with it in Luna. */
@Composable
private fun AnswerKeys(answer: String, onOpenLuna: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    FlowRow(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            stringResource(Res.string.chat_copy),
            onClick = { scope.launch { clipboard.setClipEntry(plainTextClipEntry(answer)) } },
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Small,
            leadingIcon = Glyphs.Copy,
        )
        Button(
            stringResource(Res.string.assistant_open_in_app),
            onClick = onOpenLuna,
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Small,
            leadingIcon = Glyphs.Maximize2,
        )
    }
}
