package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.replycards.MemoryRecall
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.LocalFileLinks
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.icons.Brain
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Image
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A user's prompt with the `<memory-context>` an external memory provider put in it (and `[Image attached: …]`
 * markers) lifted out, while Settings › Chat › Fold recalled memory is on; null when there's nothing to lift.
 * Only what's shown changes: the stored row and what was sent stay as they are.
 */
@Composable
internal fun rememberMemoryLift(message: ChatMessage.User): MemoryRecall.Lifted? {
    val on = LocalAppSettings.current.replyCards.foldMemoryContext
    return remember(message.text, on) { if (on) runCatching { MemoryRecall.lift(message.text) }.getOrNull() else null }
}

/** Under what the user asked, as quiet rows: the pictures it said were attached, and the recalled memory, folded. */
@Composable
internal fun MemoryContextNotice(lift: MemoryRecall.Lifted?, key: String) {
    if (lift == null) return
    val files = LocalFileLinks.current
    if (lift.attachedImages.isNotEmpty()) {
        Column(Modifier.fillMaxWidth()) {
            lift.attachedImages.forEach { path ->
                CardRow(path.substringAfterLast('/'), mark = { CardMark(Glyphs.Image) }, onClick = files?.let { open -> { open(path) } })
            }
        }
    }
    val memory = lift.memory ?: return
    var open by rememberSaveable(key) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().foldsGently()) {
        CardFoldKey(
            if (lift.memoryItems > 0) pluralStringResource(Res.plurals.rcards_recalled, lift.memoryItems, lift.memoryItems) else stringResource(Res.string.rcards_memory_notice_plain),
            open,
            icon = Glyphs.Brain,
            ink = Theme[colors][textSecondary],
        ) { open = !open }
        if (open) {
            MarkdownText(
                memory,
                Modifier.padding(start = CardMarkColumn + CardMarkGap, bottom = 10.dp),
                textStyle = Theme[typography][bodySmall].copy(color = Theme[colors][textSecondary]),
            )
        }
    }
}

/**
 * How much memory [message] drew on: what the gateway said during its turn, else (read back later) the recalled
 * block in the prompt it answered. Null when neither says.
 */
@Composable
internal fun rememberReplyMemoryRecall(message: ChatMessage.Assistant): MemoryRecall.Note? {
    val live = message.memoryRecall
    val host = LocalReplyCardsHost.current
    val messages = host?.messages
    return remember(live, message.key, messages) {
        live ?: messages?.let { all ->
            val at = all.indexOfFirst { it.key == message.key }
            if (at <= 0) return@let null
            val prompt = (at - 1 downTo 0).asSequence().map { all[it] }.firstOrNull { it is ChatMessage.User } as? ChatMessage.User ?: return@let null
            runCatching { MemoryRecall.lift(prompt.text) }.getOrNull()?.takeIf { it.memory != null }?.let { MemoryRecall.Note(it.memoryItems.takeIf { n -> n > 0 }, emptyList()) }
        }
    }
}

/** The words for a recall: "Recalled 12 memories", or "Recalled memory". */
@Composable
internal fun memoryRecallWords(note: MemoryRecall.Note): String {
    val count = note.count
    return if (count != null && count > 0) pluralStringResource(Res.plurals.rcards_recalled, count, count) else stringResource(Res.string.rcards_recalled_plain)
}
