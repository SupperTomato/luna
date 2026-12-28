package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.CircleCheck
import dev.hermeskotlin.designsystem.icons.CircleDashed
import dev.hermeskotlin.designsystem.icons.Folder
import dev.hermeskotlin.designsystem.icons.FolderInput
import dev.hermeskotlin.designsystem.icons.FolderMinus
import dev.hermeskotlin.designsystem.icons.FolderPlus
import dev.hermeskotlin.designsystem.icons.Glyphs
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.sessions.CRON_SOURCE
import dev.hermeskotlin.core.sessions.ChatFolderBook
import dev.hermeskotlin.core.sessions.ChatFolders
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Where a chat came from, as the chat list's source chips group it. */
sealed interface ChatSourceGroup {
    /** Luna, Hermes Desktop, the dashboard and the gateway's other own clients. */
    data object App : ChatSourceGroup

    /** The terminal: `hermes` (cli) and its TUI. */
    data object Terminal : ChatSourceGroup

    /** Scheduled jobs' runs and other machine-made chats. */
    data object Machine : ChatSourceGroup

    /** A messaging platform or bridge (`telegram`, `discord`…), by its source id. */
    data class Platform(val id: String) : ChatSourceGroup
}

/** The group [source] (a session's `source`) is in. Unknown or missing sources are the app's. */
fun chatSourceGroup(source: String?): ChatSourceGroup {
    val id = source?.trim()?.lowercase().orEmpty()
    return when {
        id in CHAT_SOURCE_TERMINAL -> ChatSourceGroup.Terminal
        id == CRON_SOURCE || id in CHAT_SOURCE_MACHINE -> ChatSourceGroup.Machine
        id.isEmpty() || id == "unknown" || id in CHAT_SOURCE_APP -> ChatSourceGroup.App
        else -> ChatSourceGroup.Platform(id)
    }
}

private val CHAT_SOURCE_TERMINAL = setOf("cli", "tui")
private val CHAT_SOURCE_MACHINE = setOf("oneshot", "subagent", "tool", "kanban")
private val CHAT_SOURCE_APP = setOf("desktop", "local", "gateway", "acp", "codex", "webui", "web", "dashboard", "app")

/**
 * The groups among [sessions] with how many chats each has: the app first, then the terminal, then platforms by count
 * (most first, then by name), machine runs last. Empty when they all come from one group, so the chips stay away.
 */
fun chatSourceCounts(sessions: List<SessionSummary>): List<Pair<ChatSourceGroup, Int>> {
    val counts = sessions.groupingBy { chatSourceGroup(it.source) }.eachCount()
    if (counts.size < 2) return emptyList()
    return counts.entries.sortedWith(
        compareBy<Map.Entry<ChatSourceGroup, Int>> {
            when (it.key) {
                ChatSourceGroup.App -> 0
                ChatSourceGroup.Terminal -> 1
                is ChatSourceGroup.Platform -> 2
                ChatSourceGroup.Machine -> 3
            }
        }.thenByDescending { it.value }.thenBy { (it.key as? ChatSourceGroup.Platform)?.id.orEmpty() },
    ).map { it.key to it.value }
}

/** Which chats the list's Done chips keep. */
enum class ChatDoneFilter { All, InProgress, Done }

/** The chat list's own narrowing: by where chats came from, by folder, and by Done. Nothing picked keeps every chat. */
data class ChatListLens(
    val source: ChatSourceGroup? = null,
    val folder: String? = null,
    val done: ChatDoneFilter = ChatDoneFilter.All,
    /** A #tag written in chat titles (chats3); null keeps every chat. */
    val tag: String? = null,
) {
    val active: Boolean get() = source != null || folder != null || done != ChatDoneFilter.All || tag != null

    /** Whether [session] stays in the list, with [book] saying its folder and Done mark. */
    fun keeps(session: SessionSummary, book: ChatFolderBook): Boolean {
        if (tag != null && tag !in dev.hermeskotlin.core.chats3.chatTitleTags(session.title)) return false
        if (source != null && chatSourceGroup(session.source) != source) return false
        if (folder != null && book.folderOf(session.id) != folder) return false
        return when (done) {
            ChatDoneFilter.All -> true
            ChatDoneFilter.InProgress -> !book.isDone(session.id)
            ChatDoneFilter.Done -> book.isDone(session.id)
        }
    }

    /** The lens with a folder or source that's gone (deleted, or no chats from it listed now) let go. */
    fun within(book: ChatFolderBook, sources: List<ChatSourceGroup>): ChatListLens = copy(
        folder = folder?.takeIf { it in book.folders },
        source = source?.takeIf { it in sources },
        done = if (book.done.isEmpty() && done == ChatDoneFilter.Done) ChatDoneFilter.All else done,
    )
}

/**
 * One chat list's lens and the gateway's folder book. The book lives in [ChatFolders] (Koin's, when the app is up; a
 * list drawn without it, as in previews and tests, has no folders and filters by source only).
 */
@Stable
class ChatListLensState internal constructor(
    val gateway: String,
    private val folders: ChatFolders?,
    private val scope: CoroutineScope,
) {
    var lens by mutableStateOf(ChatListLens())

    /** Every gateway's book, from [folders]; an empty map without them. */
    val books: StateFlow<Map<String, ChatFolderBook>> = folders?.books ?: MutableStateFlow(emptyMap())

    /** Folders can be made and chats filed and marked Done here. */
    val canFile: Boolean get() = folders != null

    init {
        if (folders != null) scope.launch { folders.load() }
    }

    fun book(books: Map<String, ChatFolderBook>): ChatFolderBook = books[gateway] ?: ChatFolderBook()

    fun setDone(chatId: String, done: Boolean) {
        val f = folders ?: return
        scope.launch { f.setDone(gateway, chatId, done) }
    }

    fun file(chatId: String, folder: String?) {
        val f = folders ?: return
        scope.launch { f.file(gateway, chatId, folder) }
    }

    /** Makes the folder [name] and files [chatId] there, when one is given. */
    fun newFolder(name: String, chatId: String? = null) {
        val f = folders ?: return
        scope.launch {
            val folder = f.addFolder(gateway, name) ?: return@launch
            if (chatId != null) f.file(gateway, chatId, folder)
        }
    }

    fun renameFolder(from: String, to: String) {
        val f = folders ?: return
        scope.launch { f.renameFolder(gateway, from, to) }
        if (lens.folder == from) lens = lens.copy(folder = dev.hermeskotlin.core.sessions.chatFolderName(to) ?: from)
    }

    fun deleteFolder(folder: String) {
        val f = folders ?: return
        scope.launch { f.deleteFolder(gateway, folder) }
        if (lens.folder == folder) lens = lens.copy(folder = null)
    }
}

/** The lens for [gateway]'s chat list; a new gateway starts with nothing picked. */
@Composable
internal fun rememberChatListLens(gateway: String): ChatListLensState {
    val scope = rememberCoroutineScope()
    return remember(gateway) {
        ChatListLensState(gateway, chatFoldersOrNull(), scope)
    }
}

/** Whether the chat [chatId] is marked Done; false where the app's folders aren't there (previews, tests). */
@Composable
internal fun chatIsDone(chatId: String): Boolean {
    val folders = remember { chatFoldersOrNull() } ?: return false
    val done by folders.doneIds.collectAsState()
    return chatId in done
}

internal fun chatFoldersOrNull(): ChatFolders? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ChatFolders>() }.getOrNull()

/** A chat marked Done is drawn faint. */
internal fun Modifier.chatDoneFaint(done: Boolean): Modifier = if (done) alpha(CHAT_DONE_ALPHA) else this

/** The check after a Done chat's title. */
@Composable
internal fun RowScope.ChatDoneCheck(done: Boolean) {
    if (!done) return
    val label = stringResource(Res.string.port2_folders_done)
    UnstyledIcon(
        Glyphs.CircleCheck,
        contentDescription = null,
        tint = Theme[colors][success],
        modifier = Modifier.size(14.dp).semantics { contentDescription = label },
    )
}

private const val CHAT_DONE_ALPHA = 0.55f

/**
 * What one chat list's lens can be set to, and what it is set to [now]: the [sources] its chats came from and the
 * [tags] in their titles, each with how many chats it has, and the gateway's folders and Done marks ([book]). Each
 * kind is empty until it has something to tell apart (two sources, a folder, a chat marked Done, a tag).
 */
internal class ChatLensChoices(
    private val lens: ChatListLensState,
    val now: ChatListLens,
    val book: ChatFolderBook,
    val sources: List<Pair<ChatSourceGroup, Int>>,
    val tags: List<Pair<String, Int>>,
) {
    val hasFolders: Boolean get() = !book.isEmpty
    val hasTags: Boolean get() = tags.isNotEmpty() || now.tag != null

    fun choose(changed: ChatListLens) {
        lens.lens = changed
    }
}

/** The choices for [lens] over [sessions]. It lets go of a source or folder that is gone, and picks a #tag tapped on a row. */
@Composable
internal fun rememberChatLensChoices(lens: ChatListLensState, sessions: List<SessionSummary>): ChatLensChoices {
    val books by lens.books.collectAsState()
    val book = lens.book(books)
    val sources = remember(sessions) { chatSourceCounts(sessions) }
    val tags = remember(sessions) { dev.hermeskotlin.ui.chats3.chats3TagCounts(sessions) }
    val current = lens.lens.within(book, sources.map { it.first })
    if (current != lens.lens) lens.lens = current
    // A tag tapped on a row picks it here (chats3/Chats3Extras.kt).
    val tapped by dev.hermeskotlin.ui.chats3.Chats3TagRequests.tapped.collectAsState()
    LaunchedEffect(tapped) {
        val tag = tapped ?: return@LaunchedEffect
        lens.lens = lens.lens.copy(tag = tag)
        dev.hermeskotlin.ui.chats3.Chats3TagRequests.tapped.value = null
    }
    return ChatLensChoices(lens, current, book, sources, tags)
}

/** Chips for where the chats came from: anywhere, or one source alone. */
@Composable
internal fun ChatLensSourceChips(choices: ChatLensChoices) {
    val now = choices.now
    Chip(text = stringResource(Res.string.port2_sources_all), selected = now.source == null, onClick = { choices.choose(now.copy(source = null)) })
    choices.sources.forEach { (group, count) ->
        Chip(
            text = chatSourceLabel(group),
            count = count,
            selected = now.source == group,
            onClick = { choices.choose(now.copy(source = if (now.source == group) null else group)) },
        )
    }
}

/** Chips for the gateway's folders, then In progress and Done once a chat is marked Done. A long press on a folder opens its [onOptions]. */
@Composable
internal fun ChatLensFolderChips(choices: ChatLensChoices, onOptions: (String) -> Unit) {
    val now = choices.now
    val book = choices.book
    book.folders.forEach { folder ->
        Chip(
            text = folder,
            count = book.filed.count { it.value == folder }.takeIf { it > 0 },
            selected = now.folder == folder,
            onClick = { choices.choose(now.copy(folder = if (now.folder == folder) null else folder)) },
            onLongClick = { onOptions(folder) },
            onLongClickLabel = stringResource(Res.string.port2_folders_options, folder),
        )
    }
    if (book.done.isNotEmpty()) {
        Chip(
            text = stringResource(Res.string.port2_folders_in_progress),
            selected = now.done == ChatDoneFilter.InProgress,
            onClick = { choices.choose(now.copy(done = if (now.done == ChatDoneFilter.InProgress) ChatDoneFilter.All else ChatDoneFilter.InProgress)) },
        )
        Chip(
            text = stringResource(Res.string.port2_folders_done),
            count = book.done.size,
            selected = now.done == ChatDoneFilter.Done,
            onClick = { choices.choose(now.copy(done = if (now.done == ChatDoneFilter.Done) ChatDoneFilter.All else ChatDoneFilter.Done)) },
        )
    }
}

/** Chips for the #tags in chat titles; the picked one stays even once no title has it. */
@Composable
internal fun ChatLensTagChips(choices: ChatLensChoices) {
    val now = choices.now
    now.tag?.takeIf { tag -> choices.tags.none { it.first == tag } }?.let { gone ->
        Chip(text = "#$gone", selected = true, onClick = { choices.choose(now.copy(tag = null)) })
    }
    choices.tags.forEach { (tag, count) ->
        Chip(text = "#$tag", count = count, selected = now.tag == tag, onClick = { choices.choose(now.copy(tag = if (now.tag == tag) null else tag)) })
    }
}

/** What the lens narrows the list to, as chips that let it go: for a line that shows it while the choices are folded away. */
@Composable
internal fun ChatLensPicks(choices: ChatLensChoices) {
    val now = choices.now
    now.source?.let { Chip(text = chatSourceLabel(it), selected = true, onClick = { choices.choose(now.copy(source = null)) }) }
    now.folder?.let { Chip(text = it, selected = true, onClick = { choices.choose(now.copy(folder = null)) }) }
    if (now.done != ChatDoneFilter.All) {
        Chip(
            text = stringResource(if (now.done == ChatDoneFilter.Done) Res.string.port2_folders_done else Res.string.port2_folders_in_progress),
            selected = true,
            onClick = { choices.choose(now.copy(done = ChatDoneFilter.All)) },
        )
    }
    now.tag?.let { Chip(text = "#$it", selected = true, onClick = { choices.choose(now.copy(tag = null)) }) }
}

/** [sessions] as [lens] keeps them, with the gateway's folder book. */
@Composable
internal fun ChatListLensState.kept(sessions: List<SessionSummary>): List<SessionSummary> {
    val books by books.collectAsState()
    val book = book(books)
    val now = lens
    return remember(sessions, book, now) { if (!now.active) sessions else sessions.filter { now.keeps(it, book) } }
}

/** A source group's chip label: the app, the terminal, scheduled runs, or the platform's name. */
@Composable
internal fun chatSourceLabel(group: ChatSourceGroup): String = when (group) {
    ChatSourceGroup.App -> stringResource(Res.string.port2_sources_app)
    ChatSourceGroup.Terminal -> stringResource(Res.string.port2_sources_terminal)
    ChatSourceGroup.Machine -> stringResource(Res.string.port2_sources_machine)
    is ChatSourceGroup.Platform -> chatPlatformName(group.id)
}

/** A platform's source id as a name: the known ones as they write themselves, others capitalised. */
fun chatPlatformName(id: String): String = when (id) {
    "api_server" -> "API"
    "whatsapp" -> "WhatsApp"
    "imessage" -> "iMessage"
    "bluebubbles" -> "BlueBubbles"
    "homeassistant" -> "Home Assistant"
    "wecom" -> "WeCom"
    "dingtalk" -> "DingTalk"
    else -> id.split('_', '-').joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
}

/**
 * A chat's folder and Done actions, for its actions sheet or menu: Mark done (or not done), and Move to folder…, which
 * opens [onPickFolder].
 */
@Composable
internal fun ChatFolderActions(lens: ChatListLensState?, chatId: String?, dismiss: () -> Unit, onPickFolder: (String) -> Unit) {
    if (lens == null || !lens.canFile || chatId == null) return
    val books by lens.books.collectAsState()
    val book = lens.book(books)
    val done = book.isDone(chatId)
    SheetAction(
        stringResource(if (done) Res.string.port2_folders_mark_not_done else Res.string.port2_folders_mark_done),
        if (done) Glyphs.CircleDashed else Glyphs.CircleCheck,
        {
            dismiss()
            lens.setDone(chatId, !done)
        },
    )
    SheetAction(stringResource(Res.string.port2_folders_move), Glyphs.FolderInput, {
        dismiss()
        onPickFolder(chatId)
    })
}

/** The desktop's right-click items for a chat's folder and Done mark, as [ChatFolderActions] has them. */
internal fun chatFolderMenuItems(
    lens: ChatListLensState,
    chatId: String,
    markDone: String,
    markNotDone: String,
    moveToFolder: String,
    onPickFolder: (String) -> Unit,
): List<RowMenuItem> {
    if (!lens.canFile) return emptyList()
    val done = lens.book(lens.books.value).isDone(chatId)
    return listOf(
        RowMenuItem(if (done) markNotDone else markDone, if (done) Glyphs.CircleDashed else Glyphs.CircleCheck) { lens.setDone(chatId, !done) },
        RowMenuItem(moveToFolder, Glyphs.FolderInput) { onPickFolder(chatId) },
    )
}

/** Picks the folder for [chatId]: one there is, none, or a new one named here. */
@Composable
internal fun ChatFolderPickerSheet(lens: ChatListLensState?, chatId: String?, title: String?, onDismiss: () -> Unit) {
    var shown by remember { mutableStateOf(chatId) }
    if (chatId != null) shown = chatId
    val name = remember { TextFieldState() }
    if (lens == null) return
    val books by lens.books.collectAsState()
    val book = lens.book(books)
    ActionSheet(visible = chatId != null, onDismiss = onDismiss) {
        val chat = shown ?: return@ActionSheet
        SheetHeader(stringResource(Res.string.port2_folders_move), title)
        val current = book.folderOf(chat)
        book.folders.forEach { folder ->
            SheetAction(
                if (folder == current) stringResource(Res.string.port2_folders_current, folder) else folder,
                Glyphs.Folder,
                {
                    onDismiss()
                    lens.file(chat, folder)
                },
            )
        }
        if (current != null) {
            SheetAction(stringResource(Res.string.port2_folders_none), Glyphs.FolderMinus, {
                onDismiss()
                lens.file(chat, null)
            })
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val make = {
                val typed = name.text.toString()
                if (typed.isNotBlank()) {
                    onDismiss()
                    lens.newFolder(typed, chat)
                    name.clearText()
                }
            }
            TextField(
                state = name,
                modifier = Modifier.weight(1f),
                placeholder = stringResource(Res.string.port2_folders_new_placeholder),
                leadingIcon = Glyphs.FolderPlus,
                onKeyboardAction = { make() },
            )
            Button(text = stringResource(Res.string.port2_folders_new), onClick = make, variant = ButtonVariant.Secondary)
        }
    }
}

/** A folder's options from its chip: rename it, or delete it (its chats stay, filed nowhere). */
@Composable
internal fun ChatFolderOptionsDialog(folder: String?, lens: ChatListLensState, onDismiss: () -> Unit) {
    var shown by remember { mutableStateOf(folder) }
    val name = remember { TextFieldState() }
    if (folder != null && folder != shown) {
        shown = folder
        name.setTextAndPlaceCursorAtEnd(folder)
    }
    val target = shown ?: return
    Dialog(
        visible = folder != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.port2_folders_options, target),
        message = stringResource(Res.string.port2_folders_delete_detail),
        actions = {
            Button(
                text = stringResource(Res.string.port2_folders_delete),
                onClick = {
                    onDismiss()
                    lens.deleteFolder(target)
                },
                variant = ButtonVariant.Ghost,
            )
            Button(
                text = stringResource(Res.string.port2_folders_rename),
                onClick = {
                    onDismiss()
                    lens.renameFolder(target, name.text.toString())
                },
            )
        },
    ) {
        TextField(state = name, label = stringResource(Res.string.port2_folders_name))
    }
}
