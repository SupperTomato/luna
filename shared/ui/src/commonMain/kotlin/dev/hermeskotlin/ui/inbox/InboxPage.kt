package dev.hermeskotlin.ui.inbox

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.inbox.InboxLayout
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Inbox
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.LocalBarPlace
import dev.hermeskotlin.ui.components.LocalPageEnd
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.MessageBanner
import dev.hermeskotlin.ui.sessions.SelectionHeader
import dev.hermeskotlin.ui.sessions.SelectionState
import dev.hermeskotlin.ui.shell.roomyWindow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The sidebar's Inbox: what the cron jobs the user follows have reported, newest first, and each run read in
 * full. Picking the jobs, and which of them notify, is its own page.
 */
@Composable
internal fun InboxPage(
    gateway: SavedGateway,
    visible: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    /** A run to open, from a tapped notification ([InboxRun.key]); [onOpenedKey] once it has been. */
    openKey: String? = null,
    onOpenedKey: () -> Unit = {},
    /** Opens a chat about a report: its own, or a new one with the report attached. */
    onOpenChat: (ReportChat) -> Unit = {},
    viewModel: InboxViewModel = koinViewModel(),
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    LaunchedEffect(gateway) { viewModel.bind(gateway) }
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    val openChat by rememberUpdatedState(onOpenChat)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                // The app checks the chat is of the gateway it is on still.
                is InboxEvent.OpenChat -> openChat(event.chat)
                is InboxEvent.Copy -> clipboard.setText(AnnotatedString(event.text))
            }
        }
    }
    // In sight: the page reads the gateway when it comes into view, and on its nudges only while it shows.
    DisposableEffect(visible) {
        viewModel.setVisible(visible)
        onDispose { viewModel.setVisible(false) }
    }
    // The two lists keep their place while the page is away: a report, the follow or groups page, or a folder
    // opened over the folders. A list off screen can come back at its top, so where each was when it went is
    // kept (the run list's per folder) and put back when it returns. A folder opened afresh starts at its top.
    val foldersList = rememberLazyListState(viewModel.places[ShownList.Folders.name]?.index ?: 0, viewModel.places[ShownList.Folders.name]?.offset ?: 0)
    val runsKey = ShownList.Runs.name + "/" + state.shownFilter.key
    val runsList = rememberLazyListState(viewModel.places[runsKey]?.index ?: 0, viewModel.places[runsKey]?.offset ?: 0)
    val showing = when {
        state.open != null || state.choosing || state.grouping -> null
        state.atFolders -> ShownList.Folders.name
        else -> runsKey
    }
    var last by remember { mutableStateOf(showing) }
    var lastPlace by remember { mutableStateOf(ListPlace()) }
    val showingNow by rememberUpdatedState(showing)
    LaunchedEffect(foldersList) { foldersList.places().collect { if (showingNow == ShownList.Folders.name) lastPlace = it } }
    // The run list is on screen whichever folder it shows. (Compared with [runsKey] here, the collector kept the
    // key of the folder it started in, so in any other folder every move was dropped.)
    LaunchedEffect(runsList) {
        runsList.places().collect { if (showingNow?.startsWith(ShownList.Runs.name) == true) lastPlace = it }
    }
    LaunchedEffect(showing) {
        val before = last
        if (before != null && before != showing) viewModel.places[before] = lastPlace
        last = showing
        if (showing == null) return@LaunchedEffect
        val place = viewModel.places[showing] ?: ListPlace()
        lastPlace = place
        if (showing == ShownList.Folders.name) foldersList.restore(place) else runsList.restore(place)
    }
    LaunchedEffect(openKey) {
        if (openKey != null) {
            viewModel.openKey(openKey)
            onOpenedKey()
        }
    }
    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(4_000)
            viewModel.dismissMessage()
        }
    }
    PlatformBackHandler(enabled = visible && state.open != null) { viewModel.closeRun() }
    PlatformBackHandler(enabled = visible && state.open == null && state.choosing) { viewModel.closeJobs() }
    PlatformBackHandler(enabled = visible && state.open == null && !state.choosing && state.showingLog) { viewModel.closePushLog() }
    PlatformBackHandler(enabled = visible && state.open == null && !state.choosing && state.grouping) { viewModel.closeGroups() }
    // In a folder, back goes to the folders before it leaves the Inbox.
    val inFolder = state.groups.layout == InboxLayout.Folders && state.shownFilter != InboxFilter.All
    PlatformBackHandler(enabled = visible && state.open == null && !state.choosing && !state.grouping && inFolder) {
        viewModel.setFilter(InboxFilter.All)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            when {
                state.open != null -> RunView(
                    state.open,
                    state.nameOf(state.open),
                    state.openLoading,
                    state.openNote,
                    onBack = viewModel::closeRun,
                    fetching = state.fetching,
                    onAsk = { viewModel.ask(state.open) },
                    onContinue = state.open.session?.let { { viewModel.continueChat(state.open) } },
                    onCopy = { viewModel.copy(state.open) },
                )
                // push4: every push this phone kept ([158], Push4InboxLog.kt).
                state.showingLog -> Push4PushLogView(
                    entries = viewModel.pushLogEntries.collectAsStateWithLifecycle().value,
                    proposals = LocalAppSettings.current.push4.proposalButtons,
                    onBack = viewModel::closePushLog,
                    onClear = viewModel::clearPushLog,
                    onOpenChat = viewModel::openLogChat,
                    onProposal = viewModel::sendProposal,
                    visible = visible,
                )
                state.choosing -> FollowView(state, viewModel)
                state.grouping -> GroupsView(state, viewModel)
                else -> InboxView(
                    state,
                    viewModel,
                    onBack = onBack,
                    onOpenSettings = onOpenSettings,
                    foldersList = foldersList,
                    runsList = runsList,
                    onRetryReports = viewModel::refresh,
                    onOpenNeedsYou = { id, title, profile ->
                        openChat(ReportChat(gateway.gatewayUrl.value, profile, title, storedSessionId = id))
                    },
                    visible = visible,
                )
            }
        }
        state.message?.let {
            // Over the shade the bar throws on the page's end.
            val foot = LunaFeedEdge + LocalPageEnd.current
            MessageBanner(it.text(), onDismiss = viewModel::dismissMessage, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = foot))
        }
    }
}

/** What the Inbox has to show under whatever waits on the user. */
internal enum class InboxReports { Loading, LoadFailed, NoFailedRuns, Blocked, None, Folders, Runs }

/** Reports always show, however the last look at the gateway went; with none, why there are none. */
internal fun inboxReports(state: InboxUiState): InboxReports = when {
    state.shown.isNotEmpty() -> if (state.atFolders) InboxReports.Folders else InboxReports.Runs
    state.loading -> InboxReports.Loading
    state.error != null -> InboxReports.LoadFailed
    state.shownFilter == InboxFilter.Failed -> InboxReports.NoFailedRuns
    state.block != null -> InboxReports.Blocked
    else -> InboxReports.None
}

/**
 * The Inbox itself. Its Moon says at a glance whether anything waits for the user, and the line under its name says it in
 * words. What waits comes first in the list, whatever is under it, and a key brings it back into reach from further
 * down; then what came earlier, as folders or as reports by day. All there is to choose is on one sheet, behind the one
 * key over that list.
 */
@Composable
internal fun InboxView(
    state: InboxUiState,
    viewModel: InboxActions,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    foldersList: LazyListState = rememberLazyListState(),
    runsList: LazyListState = rememberLazyListState(),
    /** Opens the chat a request is from: its stored id, title and profile (null: the chat open now). */
    onOpenNeedsYou: (String, String, String?) -> Unit = { _, _, _ -> },
    /** What waits on the user across chats, for the panes on top; read live by default. */
    needs: List<LunaNeedsYouItem> = rememberLunaNeedsYouItems(),
    onRetryReports: () -> Unit = {},
    /** Whether the page is in sight: only then is the system's back its own, to stop picking reports. */
    visible: Boolean = true,
) {
    val shown = state.shown
    val reports = inboxReports(state)
    val folders = state.groups.layout == InboxLayout.Folders
    val inFolder = folders && state.shownFilter != InboxFilter.All
    // Approvals and questions sit on top of the Inbox itself, not in a job's folder.
    val asks = if (state.shownFilter == InboxFilter.All) needs else emptyList()
    val waiting = asks.size + state.outside.size
    val listed = waiting > 0 || state.profileErrors.isNotEmpty() || reports == InboxReports.Runs || reports == InboxReports.Folders || reports == InboxReports.Loading

    // The reports being picked, of those the list has now.
    var picking by remember { mutableStateOf(SelectionState()) }
    val keys = remember(shown) { shown.mapTo(LinkedHashSet()) { it.key } }
    val picks = if (reports == InboxReports.Runs) picking.retain(keys) else SelectionState()
    PlatformBackHandler(enabled = visible && picks.active) { picking = SelectionState() }

    var options by remember { mutableStateOf(false) }
    // Where the options key is, for a desktop's menu to hang from. A plain holder: only opening the menu reads it.
    val optionsPlace = remember { arrayOfNulls<Rect>(1) }
    val narrowed = state.shownBot != null || !folders && state.shownFilter != InboxFilter.All
    val optionsKey: @Composable RowScope.() -> Unit = { InboxOptionsKey(narrowed, optionsPlace, onClick = { options = true }) }
    var renaming by remember { mutableStateOf<JobChip?>(null) }
    var folderMenu by remember { mutableStateOf<InboxFolder?>(null) }
    var runMenu by remember { mutableStateOf<InboxRun?>(null) }

    val desktop = LocalDesktopLayout.current
    val moon = listed && !inFolder && !picks.active && roomyWindow()
    // With no reports the list keeps a place of its own: the other two's, put back by InboxPage, would be lost in it.
    val noReportsList = rememberLazyListState()
    val list = when (reports) {
        InboxReports.Folders -> foldersList
        InboxReports.Runs -> runsList
        else -> noReportsList
    }
    val head: @Composable (Modifier) -> Unit = { modifier ->
        InboxHead(onBack.takeUnless { LocalBarPlace.current }, inboxWords(state, waiting).takeIf { listed }, besideMoon = moon, modifier, keys = if (listed) null else optionsKey)
    }
    // On a phone the page's name goes up with what is under it. On a desktop it stays, and its way back with it.
    val headInList = listed && !desktop && !inFolder && !picks.active

    // A desktop's page has another beside it for the Moon to stay out of.
    Box(Modifier.fillMaxSize().then(if (desktop) Modifier.clipToBounds() else Modifier)) {
        if (moon) InboxMoon(eclipsed = waiting > 0, list, scrolls = headInList, Modifier.align(Alignment.TopEnd))
        Column(Modifier.fillMaxSize()) {
            when {
                picks.active -> SelectionHeader(
                    count = picks.ids.size,
                    allSelected = picks.allSelected(keys),
                    canSelectAll = keys.isNotEmpty(),
                    onCancel = { picking = SelectionState() },
                    onToggleAll = { picking = picks.toggleAll(keys) },
                )
                inFolder -> LunaPageHead(
                    inboxFilterName(state) ?: stringResource(Res.string.inbox_title),
                    onBack = { viewModel.setFilter(InboxFilter.All) },
                    subtitle = folderWords(state),
                    large = false,
                    actions = optionsKey,
                )
                !headInList -> head(Modifier)
            }
            if (!listed) {
                InboxWithoutReports(state, viewModel, onOpenSettings, onRetryReports)
            } else {
                val days = remember(shown) { lunaFeedDays(shown) { it.at } }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    key(list) {
                        ScrollbarBox(list, Modifier.fillMaxSize()) {
                            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = lunaFeedPadding(top = if (headInList) 0.dp else 4.dp)) {
                                // First whether or not anything is in it, so what comes in while the list is at its top shows there.
                                item(key = "needs") {
                                    Column(Modifier.fillMaxWidth()) {
                                        if (headInList) head(Modifier.reach(LunaFeedEdge, LunaFeedEdge))
                                        if (moon) Spacer(Modifier.height(16.dp))
                                        Push4OutsideApprovals(state.outside, inset = false, onAnswer = viewModel::answerOutside)
                                        LunaInboxNeedsYou(asks, lead = state.outside.isEmpty(), onOpenNeedsYou)
                                        // The bots whose Inbox couldn't be read (push4, Push4InboxBots.kt).
                                        Push4InboxProfileErrors(state.profileErrors, onRetryReports, inset = false, Modifier.padding(top = LunaAskAir))
                                        if (shown.isNotEmpty()) state.block?.let {
                                            LunaFeedNotice(blockWords(it), stringResource(Res.string.inbox_open_settings), onOpenSettings, Modifier.padding(top = LunaAskAir))
                                        }
                                    }
                                }
                                val above = waiting > 0
                                val listKey = if (inFolder) null else optionsKey
                                when (reports) {
                                    InboxReports.Folders -> folderRows(state, above, listKey, onOpen = viewModel::setFilter, onMenu = { folderMenu = it })
                                    InboxReports.Runs -> runRows(
                                        state, days, above, picks, listKey, viewModel,
                                        onPick = { picking = picks.toggle(it.key) },
                                        onMenu = { runMenu = it },
                                    )
                                    InboxReports.Loading -> item(key = "loading") { LunaFeedSkeleton(cards = 1, inset = false) }
                                    else -> item(key = "none") { NoReportsBelow(state, reports, onOpenSettings, onRetryReports, optionsKey) }
                                }
                            }
                        }
                    }
                    NeedsYouBar(waiting, list, Modifier.align(Alignment.TopCenter))
                    if (picks.active) PickedKeys(
                        runs = shown.filter { it.key in picks.ids },
                        state = state,
                        onSetRead = { runs, read ->
                            runs.forEach { viewModel.setRead(it, read) }
                            picking = SelectionState()
                        },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }

    RenameJobDialog(renaming, onDismiss = { renaming = null }) { chip, name ->
        viewModel.renameJob(chip, name)
        renaming = null
    }
    InboxOptions(
        options, optionsPlace[0], state, viewModel,
        onDismiss = { options = false },
        onRename = {
            options = false
            renaming = it
        },
        onSelect = if (reports == InboxReports.Runs) ({ picking = picking.start() }) else null,
    )
    FolderMenu(
        folder = folderMenu,
        // Only a job's folder renames; a group is renamed on the groups page.
        canRename = (folderMenu?.filter as? InboxFilter.Job)?.let { f -> state.chips.any { it.filter == f } } == true,
        onDismiss = { folderMenu = null },
        onRename = { folder ->
            folderMenu = null
            renaming = (folder.filter as? InboxFilter.Job)?.let { f -> state.chips.firstOrNull { it.filter == f } }
        },
        onMarkRead = { folder ->
            folderMenu = null
            viewModel.markFolderRead(folder.filter)
        },
    )
    // The run as the list has it now: read or not, and with its chat once a read in full learned it.
    val menuRun = runMenu?.let { r -> state.runs.firstOrNull { it.key == r.key } ?: r }
    RunMenu(
        run = menuRun,
        name = menuRun?.let(state::nameOf).orEmpty(),
        unread = menuRun?.let(state::isUnread) == true,
        canMarkUnread = menuRun?.let(state::canMarkUnread) == true,
        onDismiss = { runMenu = null },
        onAsk = { runMenu = null; viewModel.ask(it) },
        onContinue = { runMenu = null; viewModel.continueChat(it) },
        onSetRead = { r, read -> runMenu = null; viewModel.setRead(r, read) },
        onCopy = { runMenu = null; viewModel.copy(it) },
        onSelect = { runMenu = null; picking = picking.start(it.key) },
    )
}

/** The page's name and under it in words what its Moon shows ([quiet]), both kept off that Moon where there is one. */
@Composable
private fun InboxHead(onBack: (() -> Unit)?, quiet: String?, besideMoon: Boolean, modifier: Modifier = Modifier, keys: (@Composable RowScope.() -> Unit)? = null) {
    // What the Moon takes of the line: a long name is set smaller beside it, and the words take a second line.
    val taken = if (besideMoon) moonSize() * 7 / 8 else 0.dp
    Column(modifier.fillMaxWidth()) {
        LunaPageHead(stringResource(Res.string.inbox_title), onBack, Modifier.padding(end = taken), maxLines = 1) { keys?.invoke(this) }
        if (quiet != null) {
            // As near its title as the head's own second line would be.
            Text(
                quiet, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary],
                modifier = Modifier.padding(start = PageGutter, end = PageGutter + taken).offset(y = (-9).dp),
            )
        }
    }
}

/** How large the page's Moon is: smaller on a desktop, whose head is lower. */
@Composable
private fun moonSize() = if (LocalDesktopLayout.current) 132.dp else 176.dp

/**
 * The Moon in the page's corner, a little out of the frame: in the Earth's shadow while something waits for the user
 * ([eclipsed]), else as it stands tonight. It goes up with the head where that [scrolls] with [list], and fades where the
 * list moves under it.
 */
@Composable
private fun InboxMoon(eclipsed: Boolean, list: LazyListState, scrolls: Boolean, modifier: Modifier = Modifier) {
    val past by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    if (past) return
    val size = moonSize()
    // Its light is drawn round it. That room belongs to it here, or the fade would cut the light off at the rim.
    val light = size * 0.36f
    val place = modifier
        .offset(x = light + size / 8, y = -light)
        .graphicsLayer {
            val moved = list.firstVisibleItemScrollOffset.toFloat()
            if (scrolls) translationY = -moved else alpha = (1f - moved / MOON_FADES_OVER.toPx()).coerceIn(0f, 1f)
        }
    val moon: @Composable (Boolean) -> Unit = { dark ->
        Box(Modifier.padding(light)) {
            // With no pane over its foot it stands higher, clear of the key over the list.
            if (dark) EclipsedMoon(size) else RealMoon(size, Modifier.offset(y = size * -0.26f))
        }
    }
    if (lunaMotionAllowed()) Crossfade(eclipsed, place, tween(MOON_TURNS_MILLIS)) { moon(it) } else Box(place) { moon(eclipsed) }
}

private val MOON_FADES_OVER = 72.dp
private const val MOON_TURNS_MILLIS = 700

/** What the page holds, for the line under its name: how much waits for the user, else what is new; then what it is narrowed to. */
@Composable
private fun inboxWords(state: InboxUiState, waiting: Int): String {
    val unread = state.shown.count(state::isUnread)
    val failedOnly = state.shownFilter == InboxFilter.Failed
    val holds = when {
        waiting > 0 -> needYouWords(waiting)
        failedOnly -> pluralStringResource(Res.plurals.inbox_failed_count, state.shown.size, state.shown.size)
        unread > 0 -> pluralStringResource(Res.plurals.moon_feed_new_reports, unread, unread)
        state.loading && state.shown.isEmpty() -> stringResource(Res.string.inbox_loading)
        else -> stringResource(Res.string.moon_feed_nothing_new)
    }
    return listOfNotNull(holds, inboxFilterName(state).takeUnless { failedOnly && waiting == 0 }, state.shownBot?.let(::push4BotLabel)).joinToString(", ")
}

/** "Three things need you": the first few numbers in words, as a page says them. */
@Composable
internal fun needYouWords(count: Int): String =
    stringArrayResource(Res.array.moon_feed_things_need_you).getOrNull(count - 1) ?: stringResource(Res.string.moon_feed_many_need_you, count)

/** What a folder holds, for the line under its name: how many reports, and how many of them are new. */
@Composable
private fun folderWords(state: InboxUiState): String? {
    val runs = state.shown.size
    if (runs == 0) return null
    val unread = state.shown.count(state::isUnread)
    return listOfNotNull(
        // Only the newest runs are on the phone while the gateway has more: the count says so.
        pluralStringResource(if (state.more) Res.plurals.inbox_recent_reports else Res.plurals.inbox_reports, runs, runs),
        if (unread > 0) pluralStringResource(Res.plurals.inbox_unread_count, unread, unread) else null,
    ).joinToString(", ")
}

/** What the reports are narrowed to, by name: a job, a group or the failed ones. Null while all of them show. */
@Composable
internal fun inboxFilterName(state: InboxUiState): String? = when (val filter = state.shownFilter) {
    is InboxFilter.Job -> state.chips.firstOrNull { it.filter == filter }?.label
    is InboxFilter.Group -> filter.name ?: stringResource(Res.string.inbox_other)
    InboxFilter.Failed -> stringResource(Res.string.inbox_failed)
    InboxFilter.All -> null
}

/** The page with nothing on it: why it's empty and the one thing to do about that. */
@Composable
private fun InboxWithoutReports(state: InboxUiState, viewModel: InboxActions, onOpenSettings: () -> Unit, onRetry: () -> Unit) {
    when (inboxReports(state)) {
        InboxReports.LoadFailed -> LunaFeedEmpty(
            stringResource(Res.string.inbox_load_failed_title),
            state.error?.text(),
            icon = Glyphs.TriangleAlert,
            error = true,
            action = { Button(stringResource(Res.string.inbox_try_again), onClick = onRetry, variant = ButtonVariant.Secondary) },
        )
        InboxReports.NoFailedRuns ->
            LunaFeedEmpty(stringResource(Res.string.inbox_no_failed_runs), stringResource(Res.string.inbox_no_failed_runs_detail))
        InboxReports.Blocked -> LunaFeedEmpty(
            stringResource(Res.string.inbox_empty),
            state.block?.let { blockWords(it) },
            icon = Glyphs.Inbox,
            action = { Button(stringResource(Res.string.inbox_open_settings), onClick = onOpenSettings) },
        )
        else -> LunaFeedEmpty(
            stringResource(Res.string.luna_inbox_all_clear),
            stringResource(Res.string.luna_inbox_all_clear_detail),
            action = {
                Button(stringResource(Res.string.inbox_choose_jobs), onClick = viewModel::chooseJobs, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.ListChecks)
            },
        )
    }
}

/** The same where something waits and so keeps the list there: under its panes, why no reports follow. */
@Composable
private fun NoReportsBelow(state: InboxUiState, reports: InboxReports, onOpenSettings: () -> Unit, onRetry: () -> Unit, key: @Composable RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        LunaFeedLabel(stringResource(Res.string.moon_feed_earlier), trailing = key)
        when (reports) {
            InboxReports.LoadFailed -> state.error?.let { LunaFeedNotice(it.text(), stringResource(Res.string.inbox_try_again), onRetry) }
            InboxReports.Blocked -> state.block?.let { LunaFeedNotice(blockWords(it), stringResource(Res.string.inbox_open_settings), onOpenSettings) }
            else -> Text(
                stringResource(if (reports == InboxReports.NoFailedRuns) Res.string.inbox_no_failed_runs else Res.string.inbox_empty),
                style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = LunaFeedInset, vertical = 6.dp),
            )
        }
    }
}

/** Why no new reports come, and what puts it right. */
@Composable
private fun blockWords(block: InboxBlock): String = when (block) {
    InboxBlock.PushOff -> stringResource(Res.string.inbox_needs_push)
    InboxBlock.PluginOld -> stringResource(Res.string.inbox_needs_plugin, InboxViewModel.NEEDS_PLUGIN)
}

/**
 * The way back to what waits on the user once [list] has scrolled past it: how many there are, and a tap to the top.
 * It floats over the list, so nothing moves as it comes and goes.
 */
@Composable
private fun NeedsYouBar(waiting: Int, list: LazyListState, modifier: Modifier = Modifier) {
    val past by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    // Kept while the bar fades, so it never counts down to none.
    var count by remember { mutableIntStateOf(waiting) }
    if (waiting > 0) count = waiting
    val scope = rememberCoroutineScope()
    val motion = lunaMotionAllowed()
    val words = stringResource(Res.string.luna_inbox_needs_you)
    AnimatedVisibility(waiting > 0 && past, modifier, enter = fadeIn(), exit = fadeOut()) {
        Row(
            Modifier
                .padding(vertical = 8.dp)
                .glass(CircleShape, Theme[colors][surfaceElevated], floating = true)
                .handCursor()
                .clickable(role = Role.Button) { scope.launch { if (motion) list.animateScrollToItem(0) else list.scrollToItem(0) } }
                .semantics { contentDescription = "$words, $count" }
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhaseMark(1f, size = 10.dp, tone = PhaseTone.NeedsYou)
            Text(words, style = Theme[typography][label], color = Theme[colors][text], maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
            Text(count.toString(), style = Theme[typography][label], color = Theme[colors][textSecondary], maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
            UnstyledIcon(Glyphs.ArrowUp, contentDescription = null, tint = Theme[colors][textSecondary], modifier = Modifier.size(16.dp))
        }
    }
}

/** Where a list was scrolled to: its first item showing, and how far that item is scrolled off the top. */
data class ListPlace(val index: Int = 0, val offset: Int = 0)

/** Where this list is, each time it moves. */
private fun LazyListState.places(): Flow<ListPlace> =
    snapshotFlow { ListPlace(firstVisibleItemIndex, firstVisibleItemScrollOffset) }.distinctUntilChanged()

/** The Inbox's two lists. */
private enum class ShownList { Folders, Runs }

/** Puts the list back at [place], unless it is there already. */
private suspend fun LazyListState.restore(place: ListPlace) {
    if (firstVisibleItemIndex == place.index && firstVisibleItemScrollOffset == place.offset) return
    scrollToItem(place.index, place.offset)
}
