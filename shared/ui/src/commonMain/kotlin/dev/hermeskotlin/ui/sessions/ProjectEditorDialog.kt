package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.projects.FolderListing
import dev.hermeskotlin.core.projects.StoredProject
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Archive
import dev.hermeskotlin.designsystem.icons.FolderOpen
import dev.hermeskotlin.designsystem.icons.FolderPlus
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chats3.Chats3ProjectBriefAction
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ProjectEditorHost(vm: SessionsViewModel, gateway: GatewayUrl, profile: String?) {
    val editor = vm.projectEditor
    val live = editor.state.collectAsStateWithLifecycle().value?.takeIf { it.owner == gateway to profile }
    // What it last showed, while the sheet slides away.
    var shown by remember(gateway, profile) { mutableStateOf(live) }
    if (live != null) shown = live
    val state = shown ?: return
    key(gateway, profile) {
        ProjectEditorDialog(
            state, editor::ask, editor::confirm, editor::cancel, editor::close, editor::retry,
            listFolders = { dir, prefix ->
                if (vm.listedFor.value != state.owner || (vm.connectionState.value as? ConnectionState.Connected)?.gateway != gateway) {
                    throw IllegalStateException()
                }
                vm.projectFolders(dir, prefix)
            },
            visible = live != null,
            onRename = { name -> state.target?.let { vm.renameProject(it, name) } },
            brief = { Chats3ProjectBriefAction(gateway, state.target, editor::close) },
        )
    }
}

/**
 * The sheet a project is managed on: its name, the folders it is made of, its brief, and putting it away. Under it are the
 * pages for a folder to add, for the gateway's folders to pick it from, and for what is about to change, which is only sent
 * from there; Back goes one page up and never applies a change. Without a project it lists the archived ones.
 */
@Composable
internal fun ProjectEditorDialog(
    state: ProjectEditorState,
    onAsk: (ProjectEdit) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    listFolders: suspend (String, String) -> FolderListing,
    visible: Boolean = true,
    /** Gives the project another name; null only shows the one it has. */
    onRename: ((String) -> Unit)? = null,
    /** The row that opens the project's brief; null leaves it out. */
    brief: (@Composable () -> Unit)? = null,
) {
    val row = state.current
    val edit = state.pending
    val name = remember(row?.id, row?.name) { TextFieldState(row?.name.orEmpty()) }
    val path = rememberTextFieldState()
    val label = rememberTextFieldState()
    var adding by rememberSaveable(row) { mutableStateOf(false) }
    var primary by rememberSaveable(row) { mutableStateOf(false) }
    var browsing by rememberSaveable(row) { mutableStateOf<String?>(null) }
    val dir = browsing
    val inner = edit != null || dir != null || adding
    val back: () -> Unit = {
        when {
            dir != null -> browsing = null
            edit != null -> onCancel()
            else -> adding = false
        }
    }
    // Put away while the gateway is asked: it comes up again only if there is something to put right.
    var away by remember { mutableStateOf(false) }
    LaunchedEffect(away, visible, state.busy) {
        if (away && !(visible && state.busy)) {
            if (visible && state.error == null) onClose() else away = false
        }
    }
    val open = visible && !away
    BottomSheet(
        visible = open,
        onDismiss = { if (state.busy && edit != null) away = true else onClose() },
        onEscape = back.takeIf { inner },
    ) {
        if (!isDesktop) PlatformBackHandler(enabled = open && inner, onBack = back)
        key(edit, adding, dir != null) {
            when {
                dir != null -> {
                    FolderPicker(dir, onOpen = { browsing = it }, listFolders = listFolders, makeFolder = null)
                    SheetKeys(quiet = { QuietKey(Res.string.common_back, back) }) {
                        Button(
                            stringResource(Res.string.sessions_use_this_folder),
                            onClick = {
                                path.edit { replace(0, length, FolderPath.picked(dir)) }
                                browsing = null
                            },
                            size = ButtonSize.Large,
                        )
                    }
                }
                edit != null -> ReviewPage(edit, state.records!!.projects.first { it.id == edit.id }, state.busy, onConfirm, onCancel)
                adding && row != null -> AddFolderPage(
                    row, state, path, label, primary,
                    onPrimary = { primary = it },
                    onBrowse = { browsing = FolderPath.dirOf(path.text.toString()) },
                    onCancel = { adding = false },
                    onAsk = onAsk,
                )
                else -> ProjectPage(
                    state, name, onAsk, onClose, onRetry, onRename, brief,
                    onAdd = { folders ->
                        path.edit { replace(0, length, "") }
                        label.edit { replace(0, length, "") }
                        // The first folder is where its chats start.
                        primary = folders.isEmpty()
                        adding = true
                    },
                )
            }
        }
    }
}

/** The project itself, or the archived ones: the page the others are reached from. */
@Composable
private fun ColumnScope.ProjectPage(
    state: ProjectEditorState,
    name: TextFieldState,
    onAsk: (ProjectEdit) -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onRename: ((String) -> Unit)?,
    brief: (@Composable () -> Unit)?,
    onAdd: (folders: List<String>) -> Unit,
) {
    val row = state.current
    val project = state.target
    val typed = name.text.toString().trim()
    val renamed = onRename != null && row != null && typed.isNotEmpty() && typed != row.name
    val done = {
        if (renamed) onRename?.invoke(typed)
        onClose()
    }
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
        when {
            project == null -> SheetHeader(stringResource(Res.string.projects85_archived))
            row != null && !row.archived && onRename != null -> NameHead(
                stringResource(Res.string.projects85_manage), name,
                label = stringResource(Res.string.sessions_project_name), hint = row.name, enabled = !state.busy, onDone = done,
            )
            else -> WorldHead(row?.name ?: project.label)
        }
        state.error?.let { SheetNote(it.text(), wrong = true) }
        when {
            state.busy -> LunaSheetSkeleton(rows = 3)
            // An old gateway can still show the tree's paths, but they are not editable records.
            state.records == null -> project?.let { p ->
                p.folders.ifEmpty { listOfNotNull(p.path) }.forEach { path -> PlaceRow(name = null, path = path) { FolderMark(primary = false) } }
            }
            project == null -> {
                val archived = state.records.projects.filter { it.archived }
                if (archived.isEmpty()) SheetNote(stringResource(Res.string.projects85_empty))
                archived.forEach { ArchivedRow(it, state, onAsk) }
            }
            row == null -> SheetNote(stringResource(Res.string.projects85_missing))
            row.archived -> ArchivedRow(row, state, onAsk)
            else -> {
                ProjectFolders(row, state, onAsk)
                if (ProjectAction.Add !in state.unsupported) {
                    SheetAction(stringResource(Res.string.projects85_add), Glyphs.FolderPlus, onClick = { onAdd(row.folders.map { it.path }) })
                }
                SheetHairline()
                brief?.invoke()
                if (state.records.canArchive) {
                    if (ProjectAction.Archive !in state.unsupported) {
                        SheetAction(stringResource(Res.string.projects85_archive), Glyphs.Archive, onClick = { onAsk(ProjectEdit(ProjectAction.Archive, row.id)) })
                    }
                } else {
                    SheetNote(stringResource(Res.string.projects85_no_archive))
                }
            }
        }
    }
    val retry = !state.busy && (state.error != null || state.records != null && project != null && row == null)
    if (retry && state.records == null) {
        SheetKeys { Button(stringResource(Res.string.sessions_try_again), onRetry, size = ButtonSize.Large) }
    } else {
        SheetKeys(quiet = { if (retry) QuietKey(Res.string.sessions_try_again, onRetry) }) {
            Button(stringResource(if (renamed) Res.string.sessions_save else Res.string.sessions_done), onClick = done, size = ButtonSize.Large)
        }
    }
}

/** The project's folders, the one new chats start in with the lit moon; a tap on another asks to make it that. */
@Composable
private fun ProjectFolders(row: StoredProject, state: ProjectEditorState, onAsk: (ProjectEdit) -> Unit) {
    SectionLabel(stringResource(Res.string.projects85_folders), Modifier.padding(horizontal = SheetGutter, vertical = 4.dp))
    Text(
        stringResource(Res.string.projects85_hint),
        style = Theme[typography][bodySmall],
        color = Theme[colors][textSecondary],
        modifier = Modifier.padding(start = SheetGutter, end = SheetGutter, bottom = 8.dp),
    )
    row.folders.forEach { folder ->
        val primary = folder.path == row.primary
        val canMove = !primary && ProjectAction.Primary !in state.unsupported
        val remove = stringResource(Res.string.projects85_remove)
        PlaceRow(
            name = folder.label?.takeIf { it.isNotBlank() },
            path = folder.path,
            line = when {
                primary -> stringResource(Res.string.projects85_primary)
                canMove -> stringResource(Res.string.projects85_make_primary)
                else -> null
            },
            onClick = if (canMove) ({ onAsk(ProjectEdit(ProjectAction.Primary, row.id, folder.path)) }) else null,
            end = {
                Button(
                    stringResource(Res.string.common_remove),
                    onClick = { onAsk(ProjectEdit(ProjectAction.Remove, row.id, folder.path)) },
                    variant = ButtonVariant.Ghost,
                    size = ButtonSize.Small,
                    enabled = ProjectAction.Remove !in state.unsupported,
                    accessibleLabel = stringResource(Res.string.sessions_with_detail, remove, folder.path),
                )
            },
        ) { FolderMark(primary) }
    }
}

@Composable
private fun FolderMark(primary: Boolean) = PhaseMark(if (primary) 1f else 0f, size = 14.dp, tone = if (primary) PhaseTone.Lit else PhaseTone.Quiet)

/** A project put away: a tap asks to bring it back, where the gateway can. */
@Composable
private fun ArchivedRow(row: StoredProject, state: ProjectEditorState, onAsk: (ProjectEdit) -> Unit) {
    val can = state.records?.canArchive == true && ProjectAction.Restore !in state.unsupported
    PlaceRow(
        name = row.name,
        path = row.primary ?: row.id,
        line = if (can) stringResource(Res.string.projects85_restore) else null,
        onClick = if (can) ({ onAsk(ProjectEdit(ProjectAction.Restore, row.id)) }) else null,
    ) { World(row.name, size = 28.dp) }
}

/** A folder to add to the project: typed, or picked from the gateway's own. */
@Composable
private fun ColumnScope.AddFolderPage(
    row: StoredProject,
    state: ProjectEditorState,
    path: TextFieldState,
    label: TextFieldState,
    primary: Boolean,
    onPrimary: (Boolean) -> Unit,
    onBrowse: () -> Unit,
    onCancel: () -> Unit,
    onAsk: (ProjectEdit) -> Unit,
) {
    val typed = path.text.toString().trim()
    val aside = Modifier.padding(horizontal = SheetGutter)
    SheetHeader(stringResource(Res.string.projects85_add), row.name)
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        state.error?.let { SheetNote(it.text(), wrong = true) }
        TextField(path, aside, label = stringResource(Res.string.sessions_project_folder), supportingText = stringResource(Res.string.projects85_path_hint))
        SheetAction(stringResource(Res.string.sessions_browse_folders), Glyphs.FolderOpen, onClick = onBrowse)
        TextField(label, aside, label = stringResource(Res.string.projects85_label))
        if (row.folders.isNotEmpty()) {
            Box(aside) { ChatFilterSwitch(stringResource(Res.string.projects85_make_primary), primary, onPrimary) }
        }
    }
    SheetKeys(quiet = { QuietKey(Res.string.common_cancel, onCancel) }) {
        Button(
            stringResource(Res.string.projects85_add),
            onClick = { onAsk(ProjectEdit(ProjectAction.Add, row.id, typed, label.text.toString().trim().ifEmpty { null }, primary)) },
            size = ButtonSize.Large,
            enabled = validProjectPath(typed, row) && ProjectAction.Add !in state.unsupported,
        )
    }
}

/** What is about to change, word for word as it is sent, and the key that sends it. */
@Composable
private fun ColumnScope.ReviewPage(edit: ProjectEdit, row: StoredProject, busy: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val changesPrimary = when (edit.action) {
        ProjectAction.Primary -> true
        ProjectAction.Add -> edit.primary
        ProjectAction.Remove -> edit.path == row.primary
        ProjectAction.Archive, ProjectAction.Restore -> false
    }
    SheetHeader(stringResource(edit.action.title))
    Column(
        Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar().padding(horizontal = SheetGutter),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(edit.action.question, row.name), style = Theme[typography][body], color = Theme[colors][textColor])
        edit.label?.let { ReviewFact(it) }
        Text(edit.path.ifEmpty { row.primary ?: row.id }, style = Theme[typography][code], color = Theme[colors][textColor])
        if (edit.primary) ReviewFact(stringResource(Res.string.projects85_primary))
        if (changesPrimary && row.primary != null) ReviewFact(stringResource(Res.string.projects85_folder_note))
    }
    SheetKeys(quiet = { QuietKey(Res.string.common_cancel, onCancel, enabled = !busy) }) {
        Button(
            stringResource(edit.action.yes), onConfirm, size = ButtonSize.Large, loading = busy,
            variant = if (edit.action == ProjectAction.Remove) ButtonVariant.Danger else ButtonVariant.Primary,
        )
    }
}

@Composable
private fun ReviewFact(words: String) = Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])

/** The key beside a sheet's lit one. */
@Composable
private fun QuietKey(words: StringResource, onClick: () -> Unit, enabled: Boolean = true) =
    Button(stringResource(words), onClick, variant = ButtonVariant.Ghost, size = ButtonSize.Large, enabled = enabled)

private val ProjectAction.title: StringResource
    get() = when (this) {
        ProjectAction.Add -> Res.string.projects85_add
        ProjectAction.Remove -> Res.string.projects85_remove
        ProjectAction.Primary -> Res.string.projects85_make_primary
        ProjectAction.Archive -> Res.string.projects85_archive
        ProjectAction.Restore -> Res.string.projects85_restore
    }

private val ProjectAction.question: StringResource
    get() = when (this) {
        ProjectAction.Add -> Res.string.projects85_add_detail
        ProjectAction.Remove -> Res.string.projects85_remove_detail
        ProjectAction.Primary -> Res.string.projects85_primary_detail
        ProjectAction.Archive -> Res.string.projects85_archive_detail
        ProjectAction.Restore -> Res.string.projects85_restore_detail
    }

private val ProjectAction.yes: StringResource
    get() = when (this) {
        ProjectAction.Add -> Res.string.chat_add
        ProjectAction.Remove -> Res.string.common_remove
        ProjectAction.Primary -> Res.string.common_apply
        ProjectAction.Archive -> Res.string.sessions_archive
        ProjectAction.Restore -> Res.string.chat_restore
    }
