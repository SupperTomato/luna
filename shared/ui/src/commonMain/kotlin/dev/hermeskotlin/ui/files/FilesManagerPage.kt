package dev.hermeskotlin.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.FolderInput
import dev.hermeskotlin.designsystem.icons.FolderPlus
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.Upload
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.files.FilesManagerApi
import dev.hermeskotlin.core.files.FolderEntry
import dev.hermeskotlin.core.files.GatewayFolders
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.FolderBrowserState
import dev.hermeskotlin.ui.chat.FolderEntries
import dev.hermeskotlin.ui.chat.FolderPath
import dev.hermeskotlin.ui.chat.FolderReading
import dev.hermeskotlin.ui.chat.GatewayFileViewer
import dev.hermeskotlin.ui.chat.WorkingFolderPicker
import dev.hermeskotlin.ui.chat.fileDownload
import dev.hermeskotlin.ui.chat.fileFacts
import dev.hermeskotlin.ui.chat.fileLoad
import dev.hermeskotlin.ui.chat.fileSaver
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.SubpageHeader
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.getKoin

/**
 * Gateway admin › Files: the gateway computer's folders as a file manager, from its home folder. Changes go through
 * the gateway's own file routes (FilesManagerApi), only where its file browser may go.
 */
@Composable
internal fun FilesManagerPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit) {
    val koin = getKoin()
    val folders = remember { koin.getOrNull<GatewayFolders>() }
    val api = remember { koin.getOrNull<FilesManagerApi>() }
    val media = remember { koin.getOrNull<MediaApi>() }
    if (folders == null || api == null || media == null) return
    val scope = rememberCoroutineScope()
    val state = remember(gateway, profile) { FolderBrowserState(folders, gateway, profile, "~/", root = null, scope = scope) }
    var viewing by remember { mutableStateOf<GatewayFile?>(null) }
    PlatformBackHandler(enabled = viewing == null) { if (!state.up()) onBack() }
    FilesPageFrame {
        SubpageHeader(stringResource(Res.string.files3_title), onBack = { if (!state.up()) onBack() }, actions = { FilesDownloadsButton() })
        FolderPath(state.dir, state.root, onGo = state::go)
        FilesManagedList(state, api, gateway, profile, onFile = { viewing = GatewayFile(it.path) }, modifier = Modifier.weight(1f).fillMaxWidth())
    }
    viewing?.let { open ->
        GatewayFileViewer(
            open,
            onDismiss = { viewing = null },
            load = { media.fileLoad(gateway, it, profile) },
            download = { media.fileDownload(gateway, it, profile) },
            saver = remember(media, gateway, profile) { media.fileSaver(gateway, profile) },
        )
    }
}

/**
 * The folder [state] shows, with the file manager's tools: Upload and New folder over its rows, and in each entry's sheet
 * Rename, Move, Delete (asked first, naming what goes) and a download to the device.
 */
@Composable
internal fun FilesManagedList(
    state: FolderBrowserState,
    api: FilesManagerApi,
    gateway: GatewayUrl,
    profile: String?,
    onFile: (FolderEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val controller = remember(state, api) {
        FilesManagerController(api, gateway, profile, scope, dir = { state.dir }, reload = state::reload)
    }
    val picker = rememberFilesUploadPicker(onPicked = controller::upload, onError = { controller.notice = FilesNotice.Failed("", it) })
    var naming by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<FolderEntry?>(null) }
    var moving by remember { mutableStateOf<FolderEntry?>(null) }
    val extra = filesEntryExtras(gateway, profile)
    Column(modifier) {
        controller.busy?.let { FilesBusyLine(it) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val tools: @Composable () -> Unit = {
                FilesToolbar(idle = controller.busy == null && state.contents?.problem == null, onUpload = picker::pick, onNewFolder = { naming = true })
            }
            FolderReading(
                state,
                showFiles = true,
                emptyDetail = stringResource(Res.string.files3_empty_detail),
                modifier = Modifier.fillMaxSize(),
                head = tools,
            ) { entries, more ->
                FilesEntryCard(
                    entries,
                    enabled = controller.busy == null,
                    canMove = controller.canMove,
                    onOpen = { entry -> if (entry.dir) state.open(entry) else onFile(entry) },
                    onRename = { renaming = it },
                    onMove = { moving = it },
                    onDelete = { controller.askDelete(it) },
                    extraItems = extra.items,
                    more = more,
                    head = tools,
                )
            }
            FilesNoticeToast(controller.notice, onDismiss = { controller.notice = null }, Modifier.align(Alignment.BottomCenter))
        }
    }
    FilesNameDialog(
        visible = naming,
        title = stringResource(Res.string.files3_new_folder),
        detail = stringResource(Res.string.files3_new_folder_detail, state.dir),
        initial = "",
        action = stringResource(Res.string.files3_create),
        onDismiss = { naming = false },
        onDone = {
            naming = false
            controller.newFolder(it)
        },
    )
    renaming?.let { entry ->
        FilesNameDialog(
            visible = true,
            title = stringResource(Res.string.files3_rename_title, entry.name),
            detail = stringResource(Res.string.files3_rename_detail, GatewayFolders.parentOf(entry.path) ?: entry.path),
            initial = entry.name,
            action = stringResource(Res.string.files3_rename),
            onDismiss = { renaming = null },
            onDone = {
                renaming = null
                controller.rename(entry, it)
            },
        )
    }
    moving?.let { entry ->
        WorkingFolderPicker(
            gateway,
            profile,
            current = GatewayFolders.parentOf(entry.path),
            onPick = {
                moving = null
                controller.move(entry, it)
            },
            onDismiss = { moving = null },
            title = stringResource(Res.string.files3_move),
        )
    }
    FilesConfirmDialog(controller)
    extra.dialogs()
}

/** The file manager's page: the sky behind it, clear of the system bars. */
@Composable
internal fun FilesPageFrame(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().skyBackground().windowInsetsPadding(WindowInsets.safeDrawing), content = content)
}

/** Upload and New folder, a thumb's height each, from the page's margin. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilesToolbar(idle: Boolean, onUpload: () -> Unit, onNewFolder: () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = PageGutter, end = PageCardSide, top = 8.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(stringResource(Res.string.files3_upload), onClick = onUpload, enabled = idle, variant = ButtonVariant.Secondary, size = ButtonSize.Medium, leadingIcon = Glyphs.Upload)
        Button(stringResource(Res.string.files3_new_folder), onClick = onNewFolder, enabled = idle, variant = ButtonVariant.Secondary, size = ButtonSize.Medium, leadingIcon = Glyphs.FolderPlus)
    }
}

/**
 * A folder's entries, each with a sheet of what can be done with it besides opening it: a press and hold, or a right click,
 * brings it up, unless the gateway is still at the last thing it was told to do ([enabled] false). [extraItems] adds rows
 * to that sheet. [head] scrolls with the rows; [more] when the gateway's listing stopped short of everything in the folder.
 */
@Composable
internal fun FilesEntryCard(
    entries: List<FolderEntry>,
    enabled: Boolean,
    canMove: Boolean,
    onOpen: (FolderEntry) -> Unit,
    onRename: (FolderEntry) -> Unit,
    onMove: (FolderEntry) -> Unit,
    onDelete: (FolderEntry) -> Unit,
    extraItems: @Composable (entry: FolderEntry, dismiss: () -> Unit) -> Unit = { _, _ -> },
    more: Boolean = false,
    head: (@Composable () -> Unit)? = null,
) {
    var asked by remember { mutableStateOf<FolderEntry?>(null) }
    val ask: (FolderEntry) -> Unit = { asked = it }
    FolderEntries(
        entries,
        onOpen,
        more = more,
        onActions = ask.takeIf { enabled },
        note = stringResource(if (isDesktop) Res.string.moon_media_files_right_click else Res.string.moon_media_files_hold),
        head = head,
    )
    val dismiss = { asked = null }
    // The last one asked about, still drawn while its sheet goes.
    var shown by remember { mutableStateOf<FolderEntry?>(null) }
    asked?.let { shown = it }
    ActionSheet(visible = asked != null, onDismiss = dismiss) {
        shown?.let { entry ->
            fun act(go: (FolderEntry) -> Unit): () -> Unit = {
                dismiss()
                go(entry)
            }
            SheetHeader(entry.name, if (entry.dir) null else fileFacts(entry.name))
            extraItems(entry, dismiss)
            SheetAction(stringResource(Res.string.files3_rename), Glyphs.Pencil, onClick = act(onRename))
            if (canMove) SheetAction(stringResource(Res.string.files3_move), Glyphs.FolderInput, onClick = act(onMove))
            SheetAction(stringResource(Res.string.files3_delete), Glyphs.Trash2, onClick = act(onDelete), destructive = true)
        }
    }
}

/** More of the file manager that another part of the area adds: rows of an entry's sheet, which close it first, and their dialogs. */
internal class FilesEntryExtras(
    val items: @Composable (entry: FolderEntry, dismiss: () -> Unit) -> Unit = { _, _ -> },
    val dialogs: @Composable () -> Unit = {},
)

/** What the gateway is at, in words, over a line that fills as an upload gets there. */
@Composable
private fun FilesBusyLine(busy: FilesBusy) {
    val words = when (busy.kind) {
        FilesBusyKind.Upload -> stringResource(Res.string.files3_uploading, busy.label, busy.fraction?.let { "${(it * 100).toInt()}%" } ?: "")
        FilesBusyKind.Folder -> stringResource(Res.string.files3_making, busy.label)
        FilesBusyKind.Rename -> stringResource(Res.string.files3_renaming, busy.label)
        FilesBusyKind.Delete -> stringResource(Res.string.files3_deleting, busy.label)
        FilesBusyKind.Move -> stringResource(Res.string.files3_moving, busy.label)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (busy.fraction == null) Spinner(Modifier.size(14.dp))
            Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        busy.fraction?.let { FilesProgressBar(it, Modifier.padding(top = 8.dp)) }
    }
}

/** A thin line lit as far as [fraction]. */
@Composable
internal fun FilesProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Theme[radii][radiusFull])
    Box(modifier.fillMaxWidth().height(3.dp).background(Theme[colors][surface3], shape)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(3.dp).background(Theme[colors][accent], shape))
    }
}

/** Asks for a name: a new folder's, or an entry's new one. */
@Composable
private fun FilesNameDialog(
    visible: Boolean,
    title: String,
    detail: String,
    initial: String,
    action: String,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit,
) {
    val name = rememberTextFieldState(initial)
    LaunchedEffect(visible, initial) { if (visible) name.setTextAndPlaceCursorAtEnd(initial) }
    val valid = FilesManagerApi.validName(name.text.toString())
    val submit = { if (valid) onDone(name.text.toString().trim()) }
    Dialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        message = detail,
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(action, onClick = submit, enabled = valid, size = ButtonSize.Small)
        },
    ) {
        TextField(
            state = name,
            autofocus = true,
            error = if (name.text.isNotEmpty() && !valid) stringResource(Res.string.files3_bad_name) else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { submit() },
        )
    }
}

/** Delete, delete a folder with everything in it, or replace an uploaded file: each named in full before it goes. */
@Composable
private fun FilesConfirmDialog(controller: FilesManagerController) {
    val asked = controller.confirm
    val title: String
    val detail: String
    val yes: String
    val onYes: () -> Unit
    var onNo: () -> Unit = controller::dismissConfirm
    var noLabel = stringResource(Res.string.common_cancel)
    when (asked) {
        null -> return
        is FilesConfirm.Delete -> {
            title = stringResource(if (asked.entry.dir) Res.string.files3_delete_folder_title else Res.string.files3_delete_title, asked.entry.name)
            detail = stringResource(Res.string.files3_delete_detail, asked.entry.path)
            yes = stringResource(Res.string.files3_delete)
            onYes = controller::confirmDelete
        }
        is FilesConfirm.DeleteAll -> {
            title = stringResource(Res.string.files3_delete_all_title, asked.entry.name)
            detail = stringResource(Res.string.files3_delete_all_detail, asked.entry.path)
            yes = stringResource(Res.string.files3_delete_all)
            onYes = controller::confirmDelete
        }
        is FilesConfirm.Replace -> {
            title = stringResource(Res.string.files3_replace_title, asked.file.name)
            detail = stringResource(Res.string.files3_replace_detail, asked.folder, asked.file.name)
            yes = stringResource(Res.string.files3_replace)
            onYes = { controller.answerReplace(true) }
            onNo = { controller.answerReplace(false) }
            noLabel = stringResource(Res.string.files3_keep)
        }
    }
    Dialog(
        visible = true,
        onDismissRequest = onNo,
        title = title,
        message = detail,
        actions = {
            Button(noLabel, onClick = onNo, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(yes, onClick = onYes, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
}

@Composable
private fun FilesNoticeToast(notice: FilesNotice?, onDismiss: () -> Unit, modifier: Modifier) {
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        delay(4_000)
        onDismiss()
    }
    val words = notice?.let { filesNoticeText(it) } ?: return
    Box(modifier.padding(PageCardSide)) {
        Toast(words, modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(), onDismiss = onDismiss)
    }
}

@Composable
internal fun filesNoticeText(notice: FilesNotice): String = when (notice) {
    is FilesNotice.Uploaded -> if (notice.count == 1) stringResource(Res.string.files3_uploaded, notice.name)
    else stringResource(Res.string.files3_uploaded_many, notice.count)
    is FilesNotice.Made -> stringResource(Res.string.files3_made, notice.name)
    is FilesNotice.Renamed -> stringResource(Res.string.files3_renamed, notice.name)
    is FilesNotice.Deleted -> stringResource(Res.string.files3_deleted, notice.name)
    is FilesNotice.Moved -> stringResource(Res.string.files3_moved, notice.name, notice.folder)
    is FilesNotice.Exists -> stringResource(Res.string.files3_exists, notice.name)
    FilesNotice.BadName -> stringResource(Res.string.files3_bad_name)
    FilesNotice.MoveUnsupported -> stringResource(Res.string.files3_move_unsupported)
    is FilesNotice.RenameUnsupported -> stringResource(Res.string.files3_rename_unsupported) + (notice.detail?.let { " ($it)" } ?: "")
    FilesNotice.Expired -> stringResource(Res.string.files3_expired)
    is FilesNotice.Failed -> stringResource(Res.string.files3_failed, notice.message.ifBlank { notice.name })
}
