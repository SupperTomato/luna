package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.replycards.TurnFileChanges
import dev.hermeskotlin.core.replycards.TurnFileChanges.Action
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.icons.FileDiff
import dev.hermeskotlin.designsystem.icons.FileMinus
import dev.hermeskotlin.designsystem.icons.FilePen
import dev.hermeskotlin.designsystem.icons.FilePlus
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MoveRight
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.LocalOpenToolDetails
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Under a finished reply whose turn wrote or patched files: how many and by how many lines, as one quiet row on the page.
 * Opened, each file stands under it with what happened to it, and a tap opens the call that changed it (its diff) in the
 * tool details.
 */
@Composable
internal fun FilesChangedCard(message: ChatMessage.Assistant) {
    if (message.streaming || !LocalAppSettings.current.replyCards.filesChanged) return
    val summary = remember(message.tools) { runCatching { TurnFileChanges.summarize(message.tools) }.getOrNull() } ?: return
    var open by rememberSaveable(message.key) { mutableStateOf(false) }
    val openDetails = LocalOpenToolDetails.current
    Column(Modifier.widthIn(max = CardRowsWidth).fillMaxWidth().foldsGently()) {
        CardFoldKey(
            pluralStringResource(Res.plurals.rcards_files_changed, summary.files.size, summary.files.size),
            open,
            icon = Glyphs.FileDiff,
            end = changedLines(summary.added, summary.removed),
        ) { open = !open }
        if (open) summary.files.forEach { file ->
            ChangedFile(file, onOpen = openDetails?.let { details -> { details(message.key, file.toolId) } })
        }
    }
}

@Composable
private fun ChangedFile(file: TurnFileChanges.FileChange, onOpen: (() -> Unit)?) {
    val (icon, happened) = when (file.action) {
        Action.Added -> Glyphs.FilePlus to stringResource(Res.string.rcards_file_added)
        Action.Deleted -> Glyphs.FileMinus to stringResource(Res.string.rcards_file_deleted)
        Action.Renamed -> Glyphs.MoveRight to stringResource(Res.string.rcards_file_renamed)
        Action.Modified -> Glyphs.FilePen to stringResource(Res.string.rcards_file_modified)
    }
    val lines = changedLines(file.added, file.removed)
    CardRow(
        file.path.substringAfterLast('/'),
        detail = listOfNotNull(
            happened,
            file.from?.let { stringResource(Res.string.rcards_file_from, it) },
            file.path.substringBeforeLast('/', "").takeIf { it.isNotEmpty() },
        ).joinToString(", "),
        mark = { CardMark(icon) },
        end = if (lines.isEmpty()) null else ({ CardCaption(lines, color = Theme[colors][textSecondary], lines = 1) }),
        onClick = onOpen,
    )
}

/** How many lines came and went, only what did: "+40 −12", "+40", nothing for a file that only moved. */
internal fun changedLines(added: Int, removed: Int): String =
    listOfNotNull("+$added".takeIf { added > 0 }, "−$removed".takeIf { removed > 0 }).joinToString(" ")
