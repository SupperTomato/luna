package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatOutputsLibrary
import dev.hermeskotlin.core.chat.DocumentOrigin
import dev.hermeskotlin.core.chat.LibraryContents
import dev.hermeskotlin.core.chat.LibraryItem
import dev.hermeskotlin.core.chat.SessionDocument
import dev.hermeskotlin.core.chat.documentsOf
import dev.hermeskotlin.core.files4.chatFiles4Key
import dev.hermeskotlin.core.files4.chatFiles4Merge
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Files
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LayoutGrid
import dev.hermeskotlin.designsystem.icons.Library
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.designsystem.icons.List
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.tintSky
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.SubpageHeader
import dev.hermeskotlin.ui.settings.groupNameStyle
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Which files the page lists: this chat's, sent and delivered, or what the agent made across the recent chats. */
internal enum class ChatFilesScope { ThisChat, AllChats }

/**
 * The files a chat has carried, from the chat menu: what the agent delivered, then what the person sent, newest first,
 * worked out from the open transcript and stored nowhere. All chats is the Library: the files and links the agent produced
 * across the recent chats, read from their transcripts on the gateway. A file is fetched only when opened, in the same
 * viewer a delivered file opens in; a link opens in the browser.
 */
@Composable
internal fun ChatFilesPage(
    gateway: GatewayUrl,
    profile: String?,
    messages: List<ChatMessage>,
    /** The chat's folder, where a file the prompt named relatively is looked for. */
    cwd: String?,
    onOpenChat: (sessionId: String, title: String) -> Unit,
    onDismiss: () -> Unit,
    initialScope: ChatFilesScope = ChatFilesScope.ThisChat,
    /** The stored chat, for reading older files from the gateway on a tap; null for a chat not stored yet. */
    sessionId: String? = null,
) {
    val media = koinInject<MediaApi>()
    var grid by rememberSaveable { mutableStateOf(false) }
    val older = rememberChatFiles4Older(gateway, profile, sessionId, cwd)
    val thumbnails = remember(gateway, profile, sessionId) { ChatFiles4Thumbnails() }
    var scope by rememberSaveable { mutableStateOf(initialScope) }
    var viewing by remember { mutableStateOf<GatewayFile?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        PlatformBackHandler(enabled = viewing == null, onBack = onDismiss)
        FolderPageFrame {
            SubpageHeader(
                stringResource(Res.string.portmedia_files_title),
                onBack = onDismiss,
                actions = {
                    // The chat's pictures as names or to be seen, which reads them from the gateway.
                    if (scope == ChatFilesScope.ThisChat) {
                        IconButton(
                            if (grid) Glyphs.List else Glyphs.LayoutGrid,
                            contentDescription = stringResource(if (grid) Res.string.files4_files_as_list else Res.string.files4_files_as_grid),
                            onClick = { grid = !grid },
                        )
                    }
                },
            )
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = PageGutter).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (one in ChatFilesScope.entries) {
                    Chip(
                        stringResource(if (one == ChatFilesScope.ThisChat) Res.string.portmedia_files_this_chat else Res.string.portmedia_files_all_chats),
                        selected = one == scope,
                        onClick = { scope = one },
                    )
                }
            }
            when (scope) {
                ChatFilesScope.ThisChat -> ThisChatFiles(
                    messages, cwd, onOpen = { viewing = it }, modifier = Modifier.weight(1f).fillMaxWidth(),
                    older = older, grid = grid, thumbnails = thumbnails,
                    loadThumbnail = { file -> chatFiles4Thumbnail(media.download(gateway, file.path, profile)) },
                )
                ChatFilesScope.AllChats -> LibraryFiles(
                    gateway, profile,
                    onOpen = { viewing = it },
                    onOpenChat = { id, title -> onDismiss(); onOpenChat(id, title) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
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
}

@Composable
internal fun ThisChatFiles(
    messages: List<ChatMessage>,
    cwd: String?,
    onOpen: (GatewayFile) -> Unit,
    modifier: Modifier,
    older: ChatFiles4OlderState? = null,
    grid: Boolean = false,
    thumbnails: ChatFiles4Thumbnails = remember { ChatFiles4Thumbnails() },
    loadThumbnail: suspend (GatewayFile) -> ImageBitmap? = { null },
) {
    // The transcript's files, newest first, then older ones read on a tap (core files4/ChatFiles4History.kt).
    val live = remember(messages, cwd) { runCatching { documentsOf(messages, cwd) }.getOrDefault(emptyList()).asReversed() }
    val olderFound = older?.found
    val documents = remember(live, olderFound) { chatFiles4Merge(live, olderFound?.documents.orEmpty()) }
    val footer: @Composable () -> Unit = {
        ChatFiles4Footer(available = older != null, older = olderFound, loading = older?.loading == true, onMore = { older?.more(live) })
    }
    when {
        documents.isEmpty() -> Column(modifier) {
            // The empty state takes all the height it's given: a box of its own leaves the footer room under it.
            Box(Modifier.weight(1f)) {
                EmptyState(Glyphs.Files, stringResource(Res.string.portmedia_files_none), stringResource(Res.string.portmedia_files_none_detail))
            }
            Box(Modifier.padding(bottom = 20.dp)) { footer() }
        }
        grid -> ChatFiles4Grid(documents, thumbnails, loadThumbnail, onOpen, modifier, footer)
        else -> DocumentList(documents, onOpen, modifier, footer = footer)
    }
}

/**
 * A chat's files on the page: what the agent made, then what the person sent, each under its name with how many there are.
 * [mosaic], where there is one, draws a group's pictures over its other files; without it they are rows like the rest.
 * [footer] goes after the last row.
 */
@Composable
internal fun DocumentList(
    documents: List<SessionDocument>,
    onOpen: (GatewayFile) -> Unit,
    modifier: Modifier = Modifier,
    mosaic: (LazyListScope.(group: String, pictures: List<SessionDocument>) -> Unit)? = null,
    footer: @Composable () -> Unit = {},
) {
    val (produced, sent) = remember(documents) { documents.partition { it.origin == DocumentOrigin.Produced } }
    val groups = listOf(
        Triple("produced", stringResource(Res.string.portmedia_files_from_agent), produced),
        Triple("sent", stringResource(Res.string.portmedia_files_from_you), sent),
    )
    FadingColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        for ((id, heading, files) in groups) {
            if (files.isEmpty()) continue
            item(key = "h:$id", contentType = "heading") { LunaSheetLabel(heading, count = files.size) }
            val (pictures, rows) = files.partition { mosaic != null && it.isImage }
            if (mosaic != null && pictures.isNotEmpty()) mosaic(id, pictures)
            items(rows, key = { "$id:" + chatFiles4Key(it) }, contentType = { "entry" }) { DocumentRow(it, onOpen) }
        }
        if (documents.any { it.file == null }) {
            item(key = "note", contentType = "note") { FolderNote(stringResource(Res.string.portmedia_files_unopenable)) }
        }
        item(key = "older", contentType = "footer") { footer() }
    }
}

@Composable
private fun LibraryFiles(
    gateway: GatewayUrl,
    profile: String?,
    onOpen: (GatewayFile) -> Unit,
    onOpenChat: (String, String) -> Unit,
    modifier: Modifier,
) {
    val library = koinInject<ChatOutputsLibrary>()
    val uriHandler = LocalUriHandler.current
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember(gateway, profile) { mutableStateOf<ApiResult<LibraryContents>?>(null) }
    LaunchedEffect(gateway, profile, attempt) {
        result = null
        result = library.collect(gateway, profile)
    }
    when (val read = result) {
        null -> Box(modifier) { ListSkeleton() }
        is ApiResult.Success -> {
            if (read.value.items.isEmpty()) {
                Box(modifier) {
                    EmptyState(Glyphs.Library, stringResource(Res.string.portmedia_library_none), stringResource(Res.string.portmedia_library_none_detail))
                }
                return
            }
            LibraryList(read.value, onOpen, onOpenLink = { runCatching { uriHandler.openUri(it) } }, onOpenChat, modifier)
        }
        else -> Box(modifier) {
            EmptyState(
                Glyphs.CloudOff,
                stringResource(Res.string.portmedia_library_failed),
                (read as? ApiResult.Unavailable)?.message ?: (read as? ApiResult.Failed)?.message ?: stringResource(Res.string.portmedia_folder_offline),
                error = true,
            ) {
                Button(stringResource(Res.string.chat_retry), onClick = { attempt++ }, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
            }
        }
    }
}

/** One chat in the Library, and what it produced. */
internal data class LibraryChat(val sessionId: String, val title: String, val items: List<LibraryItem>)

/** The Library's [items] under the chat each came from, both in the order they were collected: the newest chat first. */
internal fun libraryByChat(items: List<LibraryItem>): List<LibraryChat> =
    items.groupBy { it.sessionId }.map { (id, found) -> LibraryChat(id, found.first().chatTitle, found) }

/** The Library: what each chat produced under the chat's own title, whose key opens the chat as the rows open their file or link. */
@Composable
internal fun LibraryList(
    contents: LibraryContents,
    onOpen: (GatewayFile) -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenChat: (sessionId: String, title: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chats = remember(contents) { libraryByChat(contents.items) }
    FadingColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "summary", contentType = "note") {
            Text(
                stringResource(Res.string.portmedia_library_summary, contents.chatsRead),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                modifier = Modifier.padding(horizontal = PageGutter, vertical = 4.dp),
            )
        }
        for (chat in chats) {
            item(key = "h:${chat.sessionId}", contentType = "heading") {
                LibraryChatHeading(chat, onOpenChat = { onOpenChat(chat.sessionId, chat.title) })
            }
            items(
                chat.items,
                key = { "${it.sessionId}|${it.document?.file?.path ?: it.link}" },
                contentType = { "entry" },
            ) { made ->
                val document = made.document
                if (document != null) DocumentRow(document, onOpen) else LinkRow(made.link.orEmpty(), onOpenLink)
            }
        }
    }
}

/** A chat's title over what it produced, how much that is and when, and the key that opens the chat. */
@Composable
private fun LibraryChatHeading(chat: LibraryChat, onOpenChat: () -> Unit) {
    val spoken = "${chat.title}, ${chat.items.size}"
    val much = pluralStringResource(Res.plurals.moon_media_items, chat.items.size, chat.items.size)
    val whenMade = ledgerTime(chat.items.first().at)
    Row(
        // The key's glyph, not its touch area, ends on the page's margin.
        Modifier.fillMaxWidth().padding(start = PageGutter, end = PageCardSide, top = 14.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                chat.title,
                style = groupNameStyle,
                color = Theme[colors][textColor],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics {
                    heading()
                    contentDescription = spoken
                },
            )
            Text(
                if (whenMade.isEmpty()) much else "$much, $whenMade",
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            Glyphs.MessageSquare,
            contentDescription = stringResource(Res.string.obsidian_studio_open_chat_named, chat.title),
            onClick = onOpenChat,
        )
    }
}

/** A file the chat carried: its name over what it is and the folder it's in; greyed when there is nothing to open. */
@Composable
private fun DocumentRow(document: SessionDocument, onOpen: (GatewayFile) -> Unit) {
    val file = document.file
    val kind = remember(document) { if (document.isImage) GatewayFileKind.Image else GatewayFileKind.of(document.name) }
    val what = if (document.isImage) kindLabel(kind) else fileFacts(document.name)
    FileListRow(
        icon = kindIcon(kind),
        tint = kindTint(kind),
        title = document.name,
        detail = listOfNotNull(what, file?.folder?.takeIf { it.isNotEmpty() }).joinToString(", "),
        onOpen = { file?.let(onOpen) },
        enabled = file != null,
    )
}

/** A link the agent gave, by its address. */
@Composable
private fun LinkRow(link: String, onOpen: (String) -> Unit) = FileListRow(
    icon = Glyphs.Link,
    tint = Theme[colors][tintSky],
    title = link.substringAfter("://").removePrefix("www.").ifEmpty { link },
    detail = null,
    onOpen = { onOpen(link) },
)
