package dev.hermeskotlin.ui.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog as WindowDialog
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.files.FilesDownloadState
import dev.hermeskotlin.core.files.FilesDownloadTask
import dev.hermeskotlin.core.files.FilesDownloads
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.FolderNote
import dev.hermeskotlin.ui.chat.kindIcon
import dev.hermeskotlin.ui.chat.kindTint
import dev.hermeskotlin.ui.chat.lunaReachOver
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

/** The download queue, when the app has one. */
internal fun filesDownloads(): FilesDownloads? = org.koin.mp.KoinPlatform.getKoinOrNull()?.getOrNull<FilesDownloads>()

/**
 * Downloads, for the header of a page of files: how many are still coming, and the page that lists them. It is a place
 * to go rather than something done to the folder, so it sits by Back and leaves the row over the list to Upload and New
 * folder.
 */
@Composable
internal fun FilesDownloadsButton() {
    val downloads = remember { filesDownloads() } ?: return
    var showing by remember { mutableStateOf(false) }
    val tasks by downloads.tasks.collectAsState()
    val active = tasks.count { it.state == FilesDownloadState.Running || it.state == FilesDownloadState.Queued }
    Button(
        if (active > 0) stringResource(Res.string.files3_downloads_active, active) else stringResource(Res.string.files3_downloads),
        onClick = { showing = true },
        variant = ButtonVariant.Ghost,
        size = ButtonSize.Small,
        leadingIcon = Glyphs.Download,
    )
    if (showing) FilesDownloadsPage(downloads, onBack = { showing = false })
}

/** The download in a file's sheet: Download to this device, which shows how it goes. */
@Composable
internal fun filesEntryExtras(gateway: GatewayUrl, profile: String?): FilesEntryExtras {
    val downloads = remember { filesDownloads() } ?: return FilesEntryExtras()
    var showing by remember { mutableStateOf(false) }
    return FilesEntryExtras(
        items = { entry, dismiss ->
            if (!entry.dir) SheetAction(stringResource(Res.string.files3_download), Glyphs.Download, onClick = {
                dismiss()
                downloads.enqueue(gateway, profile, entry.path, entry.name)
                showing = true
            })
        },
        dialogs = { if (showing) FilesDownloadsPage(downloads, onBack = { showing = false }) },
    )
}

/** The downloads, newest last: progress, where each went, why one failed; Cancel, Retry, Clear finished. */
@Composable
internal fun FilesDownloadsPage(downloads: FilesDownloads, onBack: () -> Unit) {
    val tasks by downloads.tasks.collectAsState()
    WindowDialog(onDismissRequest = onBack, properties = fullScreenDialogProperties()) {
        PlatformBackHandler(enabled = true, onBack = onBack)
        FilesDownloadsView(tasks, onBack, downloads::cancel, downloads::retry, downloads::clearEnded)
    }
}

@Composable
internal fun FilesDownloadsView(
    tasks: List<FilesDownloadTask>,
    onBack: () -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onClearEnded: () -> Unit,
) {
    ScreenScaffold(title = stringResource(Res.string.files3_downloads), onBack = onBack, scrollable = false) {
        if (tasks.isEmpty()) {
            Box(Modifier.weight(1f)) {
                EmptyState(Glyphs.Download, stringResource(Res.string.files3_downloads_none), stringResource(Res.string.files3_downloads_none_detail))
            }
            Box(Modifier.padding(bottom = 20.dp)) { FolderNote(stringResource(Res.string.files3_downloads_detail)) }
        } else {
            FadingColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(tasks, key = { it.id }) { task -> FilesDownloadRow(task, onCancel, onRetry) }
                // Where they go and what a stop costs: said once, after them.
                item(key = "note") { FolderNote(stringResource(Res.string.files3_downloads_detail)) }
            }
            if (tasks.any { it.state == FilesDownloadState.Done || it.state == FilesDownloadState.Failed || it.state == FilesDownloadState.Cancelled }) {
                Button(
                    stringResource(Res.string.files3_downloads_clear),
                    onClick = onClearEnded,
                    variant = ButtonVariant.Ghost,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = PageCardSide, vertical = 8.dp),
                )
            }
        }
    }
}

/** A file on its way or what became of it: in words under its name, and as a line that fills while it comes. One that stopped goes on from here. */
@Composable
private fun FilesDownloadRow(task: FilesDownloadTask, onCancel: (String) -> Unit, onRetry: (String) -> Unit) {
    val coming = task.state == FilesDownloadState.Running || task.state == FilesDownloadState.Queued
    val stopped = task.state == FilesDownloadState.Failed || task.state == FilesDownloadState.Cancelled
    val kind = remember(task.name) { GatewayFileKind.of(task.name) }
    Row(
        // The cross's target reaches past its glyph, which stands on the page's margin.
        Modifier.fillMaxWidth().padding(start = PageGutter, end = if (coming) 10.dp else PageGutter, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
    ) {
        TintedIcon(kindIcon(kind), kindTint(kind), size = TintedIconSize.Medium)
        Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(task.name, style = lunaRowWords, color = Theme[colors][textColor])
            Text(
                filesDownloadStatus(task),
                style = Theme[typography][bodySmall],
                color = Theme[colors][if (task.state == FilesDownloadState.Failed) danger else textTertiary],
            )
            if (task.state == FilesDownloadState.Running) task.fraction?.let { FilesProgressBar(it, Modifier.padding(top = 8.dp)) }
            if (stopped) {
                Button(
                    stringResource(Res.string.chat_retry),
                    onClick = { onRetry(task.id) },
                    variant = ButtonVariant.Secondary,
                    size = ButtonSize.Small,
                    leadingIcon = Glyphs.RefreshCw,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        if (coming) {
            IconButton(
                Glyphs.X,
                contentDescription = stringResource(Res.string.common_cancel),
                onClick = { onCancel(task.id) },
                // Level with the mark at the row's other end.
                modifier = Modifier.lunaReachOver((MinTouchTarget - TintedIconSize.Medium.size) / 2),
            )
        }
    }
}

@Composable
private fun filesDownloadStatus(task: FilesDownloadTask): String = when (task.state) {
    FilesDownloadState.Queued -> if (task.done > 0) stringResource(Res.string.files3_download_resuming, filesSize(task.done)) else stringResource(Res.string.files3_download_waiting)
    FilesDownloadState.Running -> if (task.total > 0) stringResource(Res.string.files3_download_progress, filesSize(task.done), filesSize(task.total))
    else filesSize(task.done)
    FilesDownloadState.Done -> stringResource(Res.string.files3_download_saved, task.savedTo.orEmpty())
    FilesDownloadState.Failed -> stringResource(Res.string.files3_download_failed, task.reason.orEmpty())
    FilesDownloadState.Cancelled -> stringResource(Res.string.files3_download_cancelled)
}

/** [bytes] as `12.4 MB`. */
internal fun filesSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "${(bytes / 100_000_000) / 10.0} GB"
    bytes >= 1_000_000 -> "${(bytes / 100_000) / 10.0} MB"
    bytes >= 1_000 -> "${bytes / 1_000} KB"
    else -> "$bytes B"
}
