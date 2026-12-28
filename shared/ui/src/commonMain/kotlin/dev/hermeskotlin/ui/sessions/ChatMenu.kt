package dev.hermeskotlin.ui.sessions

import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.canBranchStored
import dev.hermeskotlin.core.threads.ChatThread
import dev.hermeskotlin.core.threads.ThreadsRepository
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ActionSheet
import dev.hermeskotlin.designsystem.components.MenuSeparator
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.SheetSection
import dev.hermeskotlin.designsystem.components.SheetTiles
import dev.hermeskotlin.designsystem.components.Toast
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Archive
import dev.hermeskotlin.designsystem.icons.ArchiveRestore
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.CircleDot
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.FolderInput
import dev.hermeskotlin.designsystem.icons.Gauge
import dev.hermeskotlin.designsystem.icons.GitBranch
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Hash
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.PinOff
import dev.hermeskotlin.designsystem.icons.RotateCcw
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.icons.Target
import dev.hermeskotlin.designsystem.icons.TextSearch
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.ui.chat.SaveOutcome
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.chat.transcriptFileName
import dev.hermeskotlin.ui.chat.transcriptMarkdown
import dev.hermeskotlin.ui.files.FilesPdfExportAction
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The open chat's options, after Desktop's session menu: rename, pin, export, copy the id, archive and
 * delete. Shares the sidebar's [SessionsViewModel], so the list reflects each change straight away.
 */
@Composable
internal fun ChatMenu(
    visible: Boolean,
    sessionId: String?,
    title: String,
    messages: List<ChatMessage>,
    onDismiss: () -> Unit,
    onRenamed: (String?) -> Unit,
    /** The chat is deleted; [next] is the one listed in its place, to open (null when none is left). */
    onDeleted: (next: SessionSummary?) -> Unit,
    onUsage: () -> Unit,
    onProcesses: () -> Unit,
    onCheckpoints: () -> Unit,
    /** The chat's goal and loops sheet; null when the chat has no goal, loop or heartbeat. */
    onControl: (() -> Unit)? = null,
    /**
     * A bot's permanent chat: its title is what makes it the bot's, so Rename, Archive and Delete would
     * lose the bot its conversation. Those are left to Desktop, which asks first.
     */
    botChat: Boolean = false,
    /** For a bot's chat: start it over (archived, a new one begun). */
    onStartFresh: (() -> Unit)? = null,
    /** Opens the stored chat a thread was started fresh into, by id and title. */
    onOpenChat: (String, String) -> Unit = { _, _ -> },
    /** Opens Find in chat over the open chat. */
    onFind: (() -> Unit)? = null,
    /** The desktop's options button, for the menu to hang from; null opens it at the pointer. */
    anchor: Rect? = null,
    /** The chats as the sidebar lists them, for the one to open in a deleted chat's place. */
    shownChats: ShownChats? = null,
    /** More rows for the menu (the chat's files, its working folder), given the menu's dismiss. */
    extraActions: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    viewModel: SessionsViewModel = koinViewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val threads by viewModel.threads.collectAsStateWithLifecycle()
    // A thread's chat starts fresh in place: the thread stays, its chat is filed away.
    val thread = sessionId?.takeUnless { botChat }?.let { id -> ThreadsRepository.threadFor(id, threads, state.sessions) }
    var freshThread by remember { mutableStateOf<ChatThread?>(null) }
    var renameTarget by remember { mutableStateOf<SessionSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<SessionSummary?>(null) }
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    val media = rememberMediaActions()
    val scope = rememberCoroutineScope()
    var exported by remember { mutableStateOf<SaveOutcome?>(null) }
    // The chat's folder and Done mark, kept on this device (ChatListLens.kt).
    val chatLens = viewModel.listedGatewayUrl?.let { rememberChatListLens(it) }
    val filed = !botChat && sessionId != null && chatLens?.canFile == true
    var folderPick by remember { mutableStateOf<String?>(null) }
    // A phone shares the export instead, so only a failed one (the JSON export's) has something to say here.
    ExportedToast(exported, onDismiss = { exported = null })

    // The listed row knows pinned/archived; a chat not loaded in the list yet falls back to its id and title.
    val session = sessionId?.let { id ->
        state.sessions.find { it.id == id } ?: state.searchResults?.find { it.id == id } ?: SessionSummary(id, title = title)
    }
    ChatActionsSheet(
        session = session.takeIf { visible },
        anchor = anchor,
        onDismiss = onDismiss,
        onTogglePinned = viewModel::togglePinned.takeUnless { botChat },
        onRename = { s: SessionSummary -> renameTarget = s }.takeUnless { botChat },
        onToggleArchived = viewModel::toggleArchived.takeUnless { botChat },
        onDelete = { s: SessionSummary -> deleteTarget = s }.takeUnless { botChat },
        onExport = {
            val bytes = transcriptMarkdown(title, messages).encodeToByteArray()
            val name = transcriptFileName(title, it.id)
            // A desktop exports to a file it picks, as any desktop app's Export does; a phone hands it to the share sheet.
            // A cancelled Save dialog (null) has nothing to tell.
            if (isDesktop) scope.launch { exported = media.saveOutcome(bytes, name) } else media.share(bytes, name)
        },
        onCopyId = { clipboard.setText(AnnotatedString(it.id)) },
        onFind = onFind?.let { find -> { _: SessionSummary -> find() } },
        onUsage = { onUsage() },
        onProcesses = { onProcesses() },
        onCheckpoints = { onCheckpoints() },
        onControl = onControl?.let { open -> { _: SessionSummary -> open() } },
        onStartFresh = onStartFresh?.let { start -> { _: SessionSummary -> start() } }
            ?: thread?.let { t -> { _: SessionSummary -> freshThread = t } },
        extraActions = if (filed) ({ dismiss -> ChatFolderActions(chatLens, sessionId, dismiss) { folderPick = it } }) else null,
        tools = extraActions,
        copies = { dismiss ->
            HermesJsonExportAction(sessionId, title, viewModel, dismiss) { exported = it }
            FilesPdfExportAction(title, messages, dismiss) { exported = it }
        },
    )
    ChatFolderPickerSheet(chatLens, folderPick, title, onDismiss = { folderPick = null })
    StartThreadFreshDialog(freshThread, onDismiss = { freshThread = null }) { t ->
        viewModel.startFresh(t) { fresh -> onOpenChat(fresh.sessionId, fresh.title) }
    }
    RenameDialog(
        renameTarget,
        onDismiss = { renameTarget = null },
        onRename = { s, newTitle ->
            viewModel.rename(s, newTitle)
            onRenamed(newTitle.trim().ifBlank { null })
        },
    )
    DeleteDialog(
        deleteTarget,
        onDismiss = { deleteTarget = null },
        onDelete = {
            // Before the delete, which takes the row out of the list at once.
            val next = shownChats?.after(it)
            viewModel.delete(it)
            onDeleted(next)
        },
    )
}

/**
 * A chat's own menu, from a row of a list or from the open chat: its title in the serif, the three things most come for as
 * tiles, then what else can be done with it by kind, and Delete alone at the end. What a caller leaves null isn't offered.
 */
@Composable
internal fun ChatActionsSheet(
    session: SessionSummary?,
    onDismiss: () -> Unit,
    /** Null leaves Pin, Rename, Archive and Delete out, as for a bot's chat, whose title is what makes it the bot's. */
    onTogglePinned: ((SessionSummary) -> Unit)?,
    onRename: ((SessionSummary) -> Unit)?,
    onToggleArchived: ((SessionSummary) -> Unit)?,
    onDelete: ((SessionSummary) -> Unit)?,
    onDuplicate: ((SessionSummary) -> Unit)? = null,
    onExport: ((SessionSummary) -> Unit)? = null,
    onCopyId: ((SessionSummary) -> Unit)? = null,
    onUsage: ((SessionSummary) -> Unit)? = null,
    onProcesses: ((SessionSummary) -> Unit)? = null,
    onCheckpoints: ((SessionSummary) -> Unit)? = null,
    /** The chat's goal and loops sheet; null when the chat has no goal, loop or heartbeat. */
    onControl: ((SessionSummary) -> Unit)? = null,
    /** A bot's or a thread's chat: file it away and begin an empty one. */
    onStartFresh: ((SessionSummary) -> Unit)? = null,
    /** Moves the chat to another project; null when there is no other project with a folder. */
    onMoveToProject: ((SessionSummary) -> Unit)? = null,
    /** Makes the chat a thread; null when it can't be one (a thread's chat already, or archived). */
    onMakeThread: ((SessionSummary) -> Unit)? = null,
    /** Picks several chats, beginning with this one; null from inside an open chat. */
    onSelect: ((SessionSummary) -> Unit)? = null,
    /** Marks the chat unread (true) or read (false); null from inside an open chat, which is being read. */
    onSetUnread: ((SessionSummary, Boolean) -> Unit)? = null,
    /** Which of those the chat gets, by what its row shows: Mark unread (true), Mark read (false) or neither (null). */
    readMark: Boolean? = null,
    /** Find in chat, for the open chat's options; null in a list's. */
    onFind: ((SessionSummary) -> Unit)? = null,
    /** The button it opened from, on the desktop; null opens it at the pointer, as a right-click's menu. */
    anchor: Rect? = null,
    /** More rows on where the chat is kept (its folder, its Done mark), given the sheet's dismiss. */
    extraActions: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    /** What the open chat has at hand (its files, its terminal, its notes), given the sheet's dismiss. */
    tools: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    /** More ways to take the chat along (as JSON, as a PDF), given the sheet's dismiss. */
    copies: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
) {
    // Keep the last target while the sheet animates out.
    var shown by remember { mutableStateOf(session) }
    var shownMark by remember { mutableStateOf(readMark) }
    if (session != null) {
        shown = session
        shownMark = readMark
    }
    ActionSheet(visible = session != null, onDismiss = onDismiss, anchor = anchor) {
        val s = shown ?: return@ActionSheet
        val age = ageOf(s.activityAt)?.let { stringResource(Res.string.sessions_active_ago, agoPhrase(it)) }
        SheetHeader(s.displayTitle, age)
        fun act(block: (SessionSummary) -> Unit) = { onDismiss(); block(s) }
        MenuRows {
            if (onTogglePinned != null || onRename != null || onToggleArchived != null) {
                SheetTiles {
                    onTogglePinned?.let {
                        SheetAction(
                            stringResource(if (s.pinned) Res.string.sessions_unpin else Res.string.sessions_pin),
                            if (s.pinned) Glyphs.PinOff else Glyphs.Pin,
                            act(it),
                        )
                    }
                    onRename?.let { SheetAction(stringResource(Res.string.sessions_rename), Glyphs.Pencil, act(it)) }
                    onToggleArchived?.let {
                        SheetAction(
                            stringResource(if (s.archived) Res.string.sessions_unarchive else Res.string.sessions_archive),
                            if (s.archived) Glyphs.ArchiveRestore else Glyphs.Archive,
                            act(it),
                        )
                    }
                }
            }
            onFind?.let { SheetAction(stringResource(Res.string.app_find_in_chat), Glyphs.TextSearch, act(it)) }
            onSelect?.let { SheetAction(stringResource(Res.string.sessions_select), Glyphs.ListChecks, act(it)) }
            onSetUnread?.let { set ->
                shownMark?.let { unread ->
                    SheetAction(
                        stringResource(if (unread) Res.string.sessions_mark_unread else Res.string.sessions_mark_read),
                        if (unread) Glyphs.CircleDot else Glyphs.Check,
                        act { chat -> set(chat, unread) },
                    )
                }
            }
            onStartFresh?.let { SheetAction(stringResource(Res.string.sessions_start_fresh), Glyphs.RotateCcw, act(it)) }
            if (session != null && s.canBranchStored && onDuplicate != null) {
                SheetAction(stringResource(Res.string.branch85_duplicate), Glyphs.GitBranch, act(onDuplicate))
            }
            ChatMuteSheetAction(s.id, onDismiss)
            if (tools != null) SheetSection(stringResource(Res.string.moon_lists_menu_tools)) { tools(onDismiss) }
            if (onUsage != null || onProcesses != null || onCheckpoints != null || onControl != null) {
                SheetSection(stringResource(Res.string.moon_lists_menu_work)) {
                    onUsage?.let { SheetAction(stringResource(Res.string.sessions_usage_and_cost), Glyphs.Gauge, act(it)) }
                    onProcesses?.let { SheetAction(stringResource(Res.string.sessions_background_processes), Glyphs.SquareTerminal, act(it)) }
                    onCheckpoints?.let { SheetAction(stringResource(Res.string.sessions_checkpoints), Glyphs.History, act(it)) }
                    onControl?.let { SheetAction(stringResource(Res.string.sessions_goal_and_loops), Glyphs.Target, act(it)) }
                }
            }
            if (onMoveToProject != null || onMakeThread != null || extraActions != null) {
                SheetSection(stringResource(Res.string.moon_lists_menu_place)) {
                    onMoveToProject?.let { SheetAction(stringResource(Res.string.sessions_move_to_project), Glyphs.FolderInput, act(it)) }
                    onMakeThread?.let { SheetAction(stringResource(Res.string.sessions_make_thread), Glyphs.Hash, act(it)) }
                    extraActions?.invoke(onDismiss)
                }
            }
            if (onExport != null || onCopyId != null || copies != null) {
                SheetSection(stringResource(Res.string.moon_lists_menu_copies)) {
                    onExport?.let { SheetAction(stringResource(Res.string.sessions_export_markdown), Glyphs.Download, act(it)) }
                    copies?.invoke(onDismiss)
                    onCopyId?.let { SheetAction(stringResource(Res.string.sessions_copy_session_id), Glyphs.Copy, act(it)) }
                }
            }
            onDelete?.let {
                MenuRule()
                SheetAction(stringResource(Res.string.sessions_delete), Glyphs.Trash2, act(it), destructive = true)
            }
        }
    }
}

/** The rows of an action sheet under its header, which scroll where the window has no room for them all; a desktop's menu scrolls itself. */
@Composable
internal fun ColumnScope.MenuRows(rows: @Composable ColumnScope.() -> Unit) {
    if (LocalDesktopLayout.current) rows() else Column(Modifier.weight(1f, fill = false).verticalScrollWithBar(), content = rows)
}

/** The rule between two kinds of an action sheet's rows, on the sheet's margin; a desktop's menu draws its own. */
@Composable
internal fun MenuRule() = if (LocalDesktopLayout.current) MenuSeparator() else SheetHairline()

/** A hairline across a sheet, from margin to margin. */
@Composable
internal fun SheetHairline() =
    Box(Modifier.fillMaxWidth().padding(horizontal = SheetGutter, vertical = 8.dp).height(1.dp).background(Theme[colors][stroke]))

/**
 * A row of a sheet that opens or takes what it names. Its light stops short of the sheet's sides, as the kit's own rows' does;
 * what it holds starts [SheetRowInset] further in, on the sheet's margin. [onClickLabel] tells a screen reader what a tap does,
 * where the row's words name only a thing.
 */
@Composable
internal fun Modifier.sheetRow(onClickLabel: String? = null, onClick: () -> Unit): Modifier {
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    return padding(horizontal = SHEET_ROW_SIDE)
        .clip(shape)
        .background(pressFill(press))
        .handCursor()
        .clickable(
            press,
            rememberHoverIndication(Theme[colors][textColor], shape),
            onClickLabel = onClickLabel,
            role = Role.Button,
            onClick = onClick,
        )
}

private val SHEET_ROW_SIDE = 10.dp

/** From the edge of a [sheetRow]'s light to the sheet's margin. */
internal val SheetRowInset = SheetGutter - SHEET_ROW_SIDE

/** Where the export went ("Saved to …"), or why it didn't, along the bottom like the archive toast; it goes by itself. */
@Composable
private fun ExportedToast(exported: SaveOutcome?, onDismiss: () -> Unit) {
    // Kept while the toast fades out, so its text doesn't vanish first.
    var shown by remember { mutableStateOf(exported) }
    if (exported != null) shown = exported
    // Keyed on the export (a SaveOutcome is not a data class), not its text: saving to the same file again shows
    // the toast its full time again.
    LaunchedEffect(exported) {
        if (exported == null) return@LaunchedEffect
        delay(EXPORTED_MILLIS)
        onDismiss()
    }
    val moves = lunaMotionAllowed()
    Box(Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = exported != null,
            enter = if (moves) fadeIn() + slideInVertically { it / 2 } else fadeIn(),
            exit = if (moves) fadeOut() + slideOutVertically { it / 2 } else fadeOut(),
        ) {
            shown?.let { outcome -> Toast(outcome.text, Modifier.widthIn(max = MaxToastWidth).fillMaxWidth(), onDismiss = onDismiss) }
        }
    }
}

private const val EXPORTED_MILLIS = 5_000L
