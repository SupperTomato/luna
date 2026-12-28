package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.files.FolderContents
import dev.hermeskotlin.core.files.FolderEntry
import dev.hermeskotlin.core.files.FolderProblem
import dev.hermeskotlin.core.files.GatewayFolders
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.GatewayFileKind
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SkyBackground
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Folder
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.tintAmber
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PageRowHeight
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.settings.rememberLunaPress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * A folder on the gateway being browsed: the folder shown ([dir]), its entries once read, and where Back stops
 * ([root]; null lets it climb to `/`). One per page; [scope] is the page's.
 */
@Stable
internal class FolderBrowserState(
    private val folders: GatewayFolders,
    private val gateway: GatewayUrl,
    private val profile: String?,
    start: String,
    val root: String?,
    private val scope: CoroutineScope,
) {
    var dir by mutableStateOf(GatewayFolders.normalized(start))
        private set
    var contents by mutableStateOf<FolderContents?>(null)
        private set
    private var job: Job? = null

    init {
        load()
    }

    /** Whether Back goes up a folder here, rather than closing the page. */
    val canGoUp: Boolean get() = GatewayFolders.parentOf(dir) != null && !sameFolder(dir, root)

    fun open(entry: FolderEntry) {
        if (!entry.dir) return
        go(entry.path)
    }

    /** Up one folder; false at [root] or the top, where the page closes instead. */
    fun up(): Boolean {
        if (!canGoUp) return false
        go(GatewayFolders.parentOf(dir) ?: return false)
        return true
    }

    fun go(folder: String) {
        dir = folder
        contents = null
        load()
    }

    fun reload() {
        contents = null
        load()
    }

    private fun load() {
        val asked = dir
        job?.cancel()
        job = scope.launch {
            val read = folders.list(gateway, profile, asked)
            if (dir == asked) contents = read
        }
    }
}

private fun sameFolder(a: String, b: String?) = b != null && a.trimEnd('/') == b.trimEnd('/')

/** Words for why a folder couldn't be listed. */
@Composable
internal fun folderProblemText(contents: FolderContents): String = when (contents.problem) {
    FolderProblem.NotFound -> stringResource(Res.string.portmedia_folder_not_found)
    FolderProblem.Denied -> stringResource(Res.string.portmedia_folder_denied)
    FolderProblem.NotAFolder -> stringResource(Res.string.portmedia_folder_not_folder)
    FolderProblem.OldGateway -> stringResource(Res.string.portmedia_folder_old_gateway)
    FolderProblem.Offline -> contents.detail ?: stringResource(Res.string.portmedia_folder_offline)
    FolderProblem.Other, null -> contents.detail ?: stringResource(Res.string.portmedia_folder_failed)
}

/** A folder on the way down to another: its name, and the path to go back to it by. */
internal data class FolderCrumb(val name: String, val path: String)

/**
 * The folders one goes through to get to [dir], itself last: from [root] on, where a page keeps to what is in one folder,
 * otherwise from the home folder (`~`) or `/`.
 */
internal fun folderCrumbs(dir: String, root: String? = null): List<FolderCrumb> =
    generateSequence(GatewayFolders.normalized(dir)) { if (sameFolder(it, root)) null else GatewayFolders.parentOf(it) }
        .map { FolderCrumb(it.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }, it) }
        .toList()
        .asReversed()

/**
 * Where a page of folders is, in words under its title: each folder on the way is one to go back to ([onGo]), the one shown
 * stands last in full ink. A way longer than the page is wide keeps its end in view and moves sideways.
 */
@Composable
internal fun FolderPath(dir: String, root: String?, onGo: (String) -> Unit, modifier: Modifier = Modifier) {
    val crumbs = remember(dir, root) { folderCrumbs(dir, root) }
    // From its end: the folder one is in is what the line is for.
    val scroll = rememberScrollState(Int.MAX_VALUE)
    LaunchedEffect(scroll, crumbs) {
        snapshotFlow { scroll.maxValue }.collect { if (it != Int.MAX_VALUE) scroll.scrollTo(it) }
    }
    val words = Theme[typography][body]
    Row(
        // The words take a tap over the air round them, which the title and the list have as theirs.
        modifier.fillMaxWidth().lunaReachOver((MinTouchTarget - words.lineHeightDp()) / 2 - 2.dp).fadeWhereMore(scroll, sideways = true).horizontalScroll(scroll)
            .padding(horizontal = PageGutter - CRUMB_SIDE),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { at, crumb ->
            val name = if (crumb.path == HOME) stringResource(Res.string.portmedia_cwd_home) else crumb.name
            val here = at == crumbs.lastIndex
            if (at > 0 && crumbs[at - 1].path != "/") {
                Text("/", style = words, color = Theme[colors][textMuted], modifier = Modifier.clearAndSetSemantics {})
            }
            Box(
                Modifier
                    .heightIn(min = MinTouchTarget)
                    .then(
                        if (here) Modifier else Modifier
                            .widthIn(min = MinTouchTarget)
                            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                            .handCursor()
                            .clickable(
                                interactionSource = null, indication = rememberLunaPress(), role = Role.Button,
                                onClickLabel = stringResource(Res.string.portmedia_open_named, name), onClick = { onGo(crumb.path) },
                            ),
                    )
                    .padding(horizontal = CRUMB_SIDE),
                // The first stands on the page's margin however short it is.
                contentAlignment = if (at == 0) Alignment.CenterStart else Alignment.Center,
            ) {
                Text(name, style = words, color = Theme[colors][if (here) textColor else textSecondary], maxLines = 1)
            }
        }
    }
}

/** What stands on either side of a folder's name in [FolderPath], and takes its taps. */
private val CRUMB_SIDE = 8.dp

/** The gateway user's own folder, as [GatewayFolders] writes it. */
private const val HOME = "~/"

/**
 * The folder [state] shows as a list: its folders, and its files where [showFiles] asks for them. A folder steps in, a file
 * goes to [onFile]. [head], the page's tools, scrolls with the rows. Fills the space it's given.
 */
@Composable
internal fun FolderList(
    state: FolderBrowserState,
    showFiles: Boolean,
    onFile: (FolderEntry) -> Unit,
    modifier: Modifier = Modifier,
    emptyDetail: String = stringResource(Res.string.portmedia_folder_empty_detail),
    head: (@Composable () -> Unit)? = null,
) = FolderReading(state, showFiles, emptyDetail, modifier, head) { entries, more ->
    FolderEntries(entries, onOpen = { if (it.dir) state.open(it) else onFile(it) }, more = more, head = head)
}

/**
 * Whatever came of reading the folder [state] shows: it is on its way, it couldn't be read and can be asked for again, there
 * is nothing in it, or its entries as [rows], which are told whether the gateway's listing stopped short of everything.
 * [head] stands over all but the rows, which draw it themselves so that it scrolls with them.
 */
@Composable
internal fun FolderReading(
    state: FolderBrowserState,
    showFiles: Boolean,
    emptyDetail: String,
    modifier: Modifier = Modifier,
    head: (@Composable () -> Unit)? = null,
    rows: @Composable (entries: List<FolderEntry>, more: Boolean) -> Unit,
) {
    Column(modifier) {
        val contents = state.contents
        val shown = remember(contents, showFiles) { contents?.entries?.filter { showFiles || it.dir }.orEmpty() }
        if (shown.isEmpty()) head?.invoke()
        when {
            contents == null -> ListSkeleton()
            shown.isNotEmpty() -> rows(shown, contents.more)
            contents.problem != null && contents.entries.isEmpty() -> EmptyState(
                Glyphs.CloudOff,
                stringResource(Res.string.portmedia_folder_failed),
                folderProblemText(contents),
                error = true,
            ) {
                Button(stringResource(Res.string.chat_retry), onClick = state::reload, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
            }
            else -> EmptyState(
                Glyphs.Folder,
                stringResource(if (showFiles) Res.string.portmedia_folder_empty else Res.string.portmedia_folder_no_subfolders),
                emptyDetail,
            )
        }
    }
}

/**
 * What is in a folder, as rows on the page itself: its folders, then its files, each kind under its name with how many there
 * are. [head] goes before them. [more] when the gateway's listing stopped short of everything in the folder. [onActions],
 * for what can be done with an entry besides opening it, comes with a press and hold or a right click; [note] says so after
 * the last row.
 */
@Composable
internal fun FolderEntries(
    entries: List<FolderEntry>,
    onOpen: (FolderEntry) -> Unit,
    more: Boolean = false,
    onActions: ((FolderEntry) -> Unit)? = null,
    note: String? = null,
    head: (@Composable () -> Unit)? = null,
) {
    val (folders, files) = remember(entries) { entries.partition { it.dir } }
    val groups = listOf(stringResource(Res.string.inbox_layout_folders) to folders, stringResource(Res.string.files3_title) to files)
    FadingColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (head != null) item(key = "head", contentType = "head") { head() }
        for ((heading, group) in groups) {
            if (group.isEmpty()) continue
            item(key = "h:$heading", contentType = "heading") { LunaSheetLabel(heading, count = group.size) }
            items(group, key = { (if (it.dir) "d:" else "f:") + it.name }, contentType = { "entry" }) { entry ->
                FolderEntryRow(entry, onOpen = { onOpen(entry) }, onActions = onActions?.let { ask -> { ask(entry) } })
            }
        }
        if (more) item(key = "more", contentType = "note") { FolderNote(stringResource(Res.string.portmedia_folder_more)) }
        if (note != null) item(key = "note", contentType = "note") { FolderNote(note) }
    }
}

/** A quiet word after a list's last row. */
@Composable
internal fun FolderNote(words: String) = Text(
    words,
    style = Theme[typography][bodySmall],
    color = Theme[colors][textTertiary],
    modifier = Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 14.dp),
)

@Composable
private fun FolderEntryRow(entry: FolderEntry, onOpen: () -> Unit, onActions: (() -> Unit)?) {
    val kind = remember(entry) { if (entry.dir) null else GatewayFileKind.of(entry.name) }
    FileListRow(
        icon = if (kind == null) Glyphs.Folder else kindIcon(kind),
        tint = if (kind == null) Theme[colors][tintAmber] else kindTint(kind),
        title = entry.name,
        detail = if (kind == null) null else fileFacts(entry.name),
        onOpen = onOpen,
        onActions = onActions,
    )
}

/**
 * One thing in a list of files, standing on the page: its mark, its name and a quiet line of what it is and where. A tap
 * opens it, unless it can't be opened from here ([enabled] false), which greys it. What else can be done with it, if there
 * is anything ([onActions]), is a press and hold or a right click away.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FileListRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    detail: String?,
    onOpen: () -> Unit,
    enabled: Boolean = true,
    onActions: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .padding(horizontal = PageCardSide)
            .fillMaxWidth()
            .heightIn(min = PageRowHeight)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor(enabled)
            .combinedClickable(
                interactionSource = null,
                indication = rememberLunaPress(),
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = if (onActions != null) stringResource(Res.string.files3_entry_menu, title) else null,
                onLongClick = onActions,
                onClick = onOpen,
            )
            .then(if (isDesktop && onActions != null) Modifier.onSecondaryPress(onPress = onActions) else Modifier)
            .padding(horizontal = LunaRowInset, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(icon, if (enabled) tint else Theme[colors][textMuted], size = TintedIconSize.Medium)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][if (enabled) textColor else textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrEmpty()) {
                // Cut in the middle: what it is stands first, and the folder it's in ends the path.
                Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            }
        }
    }
}

/** A full-window page frame for the browsers: the app's background, clear of the system bars. */
@Composable
internal fun FolderPageFrame(content: @Composable ColumnScope.() -> Unit) {
    // Luna's sky behind the page, as behind every screen.
    SkyBackground(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            content()
        }
    }
}
