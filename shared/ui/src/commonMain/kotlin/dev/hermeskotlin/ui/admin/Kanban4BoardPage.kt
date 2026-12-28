package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.inbox.keepLineBreaks
import dev.hermeskotlin.core.kanban4.Kanban4Attachment
import dev.hermeskotlin.core.kanban4.Kanban4BoardView
import dev.hermeskotlin.core.kanban4.Kanban4Column
import dev.hermeskotlin.core.kanban4.Kanban4Progress
import dev.hermeskotlin.core.kanban4.Kanban4Task
import dev.hermeskotlin.core.kanban4.Kanban4TaskDetail
import dev.hermeskotlin.core.kanban4.Kanban4Workflow
import dev.hermeskotlin.core.kanban4.kanban4Age
import dev.hermeskotlin.core.kanban4.kanban4Warnings
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.ContextMenu
import dev.hermeskotlin.designsystem.components.HorizontalScrollbar
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MenuRow
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.icons.Archive
import dev.hermeskotlin.designsystem.icons.ArrowRightLeft
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.File
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.SquareKanban
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.chat.GatewayFileViewer
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.chat.fileDownload
import dev.hermeskotlin.ui.chat.fileLoad
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.eink4.eInk4Grey
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.settings.LunaIconTile
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.workspace.LineWord
import dev.hermeskotlin.ui.workspace.PartName
import dev.hermeskotlin.ui.workspace.WordKey
import dev.hermeskotlin.ui.workspace.WordLine
import dev.hermeskotlin.ui.workspace.rowPress
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.mp.KoinPlatform

/** Each lane's name in the user's language. */
internal val KANBAN4_LANE_NAMES: Map<String, StringResource> = mapOf(
    "triage" to Res.string.files4_kanban_lane_triage,
    "todo" to Res.string.files4_kanban_lane_todo,
    "scheduled" to Res.string.files4_kanban_lane_scheduled,
    "ready" to Res.string.files4_kanban_lane_ready,
    "running" to Res.string.files4_kanban_lane_running,
    "blocked" to Res.string.files4_kanban_lane_blocked,
    "review" to Res.string.files4_kanban_lane_review,
    "done" to Res.string.files4_kanban_lane_done,
)

@Composable
internal fun kanban4LaneName(lane: String): String = KANBAN4_LANE_NAMES[lane]?.let { stringResource(it) } ?: lane

/**
 * How far a task has come, as its moon: dark before anyone may start, a crescent once it's ready, half while it runs (or
 * as much as its subtasks are done), nearly full in review and full when it's done. A blocked one is an eclipse: it waits
 * for the user.
 */
internal fun kanban4Moon(status: String, progress: Kanban4Progress? = null): WorldMark = when (status) {
    "scheduled" -> WorldMark(0.12f, PhaseTone.Quiet)
    "ready" -> WorldMark(0.28f, PhaseTone.Lit)
    // Under way it's neither dark nor full, whatever the subtasks say.
    "running" -> WorldMark(progress?.takeIf { it.total > 0 }?.let { (it.done.toFloat() / it.total).coerceIn(0.2f, 0.9f) } ?: 0.5f, PhaseTone.Working)
    "blocked" -> WorldMark(1f, PhaseTone.NeedsYou)
    "review" -> WorldMark(0.85f, PhaseTone.Lit)
    "done" -> WorldMark(1f, PhaseTone.Lit)
    else -> WorldMark(0f, PhaseTone.Quiet)
}

/** The lanes a task in [status] may be moved to by hand. Ready on a blocked card resets its failure budget: only the reviewed recovery does that. */
internal fun kanban4Moves(status: String): List<String> = Kanban4Workflow.movesFrom(status).filterNot { status == "blocked" && it == "ready" }

/** The native board, over the screen (from Gateway admin › Kanban): it reads the board only while it's open. */
@Composable
internal fun Kanban4BoardPage(
    gateway: GatewayUrl,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    /** A task to open once the board is read, on [focusBoard] (null: the board shown): a receipt card's tap (chatfinish5). */
    focusTask: String? = null,
    focusBoard: String? = null,
    model: Kanban4BoardViewModel = koinViewModel(),
) {
    LaunchedEffect(gateway, profile, focusBoard, focusTask) {
        model.bind(gateway, profile)
        if (focusTask != null) model.focusTask(focusBoard, focusTask)
        else if (focusBoard != null && model.state.value.shownBoard != focusBoard) model.pickBoard(focusBoard)
    }
    AdminSessionExpiry(model, onSessionExpired)
    val state = model.state.collectAsStateWithLifecycle().value
    if (!model.boundTo(gateway, profile)) return
    val busy by model.busy.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    // The live tail runs while the page is open, for the board shown (a new board opens a new socket).
    LaunchedEffect(model, state.shownBoard, state.view != null) { if (state.view != null) model.follow() }
    val confirm = key(gateway, profile, state.shownBoard) { rememberAdminConfirm() }
    val forms = key(gateway, profile, state.shownBoard) { rememberAdminForm() }
    var moving by key(gateway, profile, state.shownBoard) { remember { mutableStateOf<Kanban4Task?>(null) } }
    val words = rememberKanban4Words()
    Dialog(onDismissRequest = onBack, properties = fullScreenDialogProperties()) {
        Kanban4Frame(stringResource(Res.string.files4_kanban_board), onBack, subtitle = profile, loading = state.loading, onRefresh = model::refresh, widest = KANBAN4_WIDEST) {
            val error = state.loadError
            if (state.boards == null || (state.view == null && error != null)) {
                if (error != null) {
                    Box(Modifier.weight(1f).verticalScrollWithBar()) {
                        AdminLoadError(error.takeUnless { it.res == Res.string.gwadmin_not_on_gateway } ?: AdminNotice(res = Res.string.gwa3_kanban_missing, error = true), model::refresh)
                    }
                } else AdminCardLoading(rows = 5)
                return@Kanban4Frame
            }
            AdminNoticeLine(notice, Modifier.padding(bottom = 8.dp))
            Kanban4BoardView(
                state = state,
                busy = busy != null,
                onPickBoard = model::pickBoard,
                onPickLane = model::pickLane,
                onOpen = model::openTask,
                onNewTask = { forms.open(kanban4NewTaskForm(words, state.view, model)) },
                onNewBoard = { forms.open(kanban4NameForm(words, null, model)) },
                onRename = { slug, name -> forms.open(kanban4NameForm(words, slug to name, model)) },
                onArchive = { slug, name -> confirm.ask(kanban4ArchiveAsk(words, slug, name, model)) },
                onMove = { moving = it },
            )
        }
        Kanban4MoveSheet(moving, onDismiss = { moving = null }, onMove = model::move)
        AdminConfirmDialog(confirm)
        AdminFormDialog(forms.form, forms::dismiss)
        if (state.open != null) {
            key(gateway, profile, state.shownBoard, state.open) {
                Kanban4TaskPage(gateway, profile, state, busy != null, model, onClose = model::closeTask)
            }
        }
    }
}

/**
 * A page of the board's own, over the whole window: its head, then [content] in the height that's left. Unlike an
 * [AdminScaffold] it doesn't scroll, so that each lane can by itself and a page's key can stay at its foot.
 */
@Composable
private fun Kanban4Frame(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    loading: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    large: Boolean = false,
    widest: Dp = 720.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Theme[colors][background]).halo().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = widest).fillMaxSize()) {
            LunaPageHead(title, onBack, subtitle = subtitle?.takeIf { it.isNotBlank() }, large = large, maxLines = 4) {
                when {
                    loading -> Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
                    onRefresh != null -> IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.gwadmin_refresh), onClick = onRefresh)
                }
            }
            LunaHermesLook { Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = LunaHermesEdge), content = content) }
        }
    }
}

/**
 * The board drawn from [state]: which board it is (a tap opens the others), then its lanes as a line of words over the
 * tasks of the one shown, to swipe through, with New task at the foot. In a wide window the lanes stand side by side
 * instead. Where the page scrolls as a whole the shown lane is simply laid out. Pure, for previews and snapshots.
 */
@Composable
internal fun Kanban4BoardView(
    state: Kanban4UiState,
    busy: Boolean,
    onPickBoard: (String) -> Unit,
    onPickLane: (String) -> Unit,
    onOpen: (String) -> Unit,
    onNewTask: () -> Unit,
    onNewBoard: () -> Unit,
    onRename: (slug: String, name: String) -> Unit,
    onArchive: (slug: String, name: String) -> Unit,
    /** Move, from a task held or right-clicked: the same as on its page. Null: only there. */
    onMove: ((Kanban4Task) -> Unit)? = null,
) {
    var choosing by remember { mutableStateOf(false) }
    // A plain holder: only the click reads it, for the desktop's popover.
    val line = remember { arrayOfNulls<Rect>(1) }
    val view = state.view
    val lanes = remember(view) { view?.let(Kanban4Workflow::lanes).orEmpty() }
    val now = view?.now ?: 0L
    val mover: (Kanban4Task) -> (() -> Unit)? = { task -> if (onMove == null || busy || kanban4Moves(task.status).isEmpty()) null else ({ onMove(task) }) }
    BoxWithConstraints(Modifier.fillMaxWidth().eInk4Grey()) {
        val fills = constraints.hasBoundedHeight
        val wide = fills && maxWidth >= KANBAN4_SIDE_BY_SIDE
        // On a cover screen or a phone on its side a key at the foot would take the room of the tasks.
        val keyAbove = wide || fills && maxHeight < KANBAN4_SHORT
        Column(if (fills) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Kanban4BoardLine(
                        state.boards?.boards?.firstOrNull { it.slug == state.shownBoard }?.label ?: state.shownBoard.orEmpty(),
                        live = if (view != null) state.live else null,
                        onClick = { choosing = true },
                        modifier = Modifier.onGloballyPositioned { line[0] = it.boundsInWindow() },
                    )
                }
                if (keyAbove && view != null) {
                    Button(stringResource(Res.string.files4_kanban_new_task), onNewTask, Modifier.padding(end = LunaHermesInset), size = ButtonSize.Small, leadingIcon = Glyphs.Plus, enabled = !busy)
                }
            }
            when {
                view == null -> AdminCardLoading(rows = 5)
                wide -> Kanban4SideBySide(lanes, now, onOpen, mover, Modifier.weight(1f))
                else -> {
                    WordLine(
                        lanes.map { lane -> LineWord(lane.name, kanban4LaneName(lane.name), lane.tasks.size.takeIf { it > 0 }) },
                        picked = state.lane,
                        onPick = onPickLane,
                        modifier = Modifier.reach(LunaHermesEdge, LunaHermesEdge),
                    )
                    if (fills) {
                        Kanban4Pages(lanes, state.lane, onPickLane, now, onOpen, mover, Modifier.weight(1f).reach(LunaHermesEdge, LunaHermesEdge))
                    } else {
                        val tasks = lanes.firstOrNull { it.name == state.lane }?.tasks.orEmpty()
                        if (tasks.isEmpty()) Box(Modifier.padding(top = 8.dp)) { AdminHint(stringResource(Res.string.files4_kanban_lane_empty)) }
                        tasks.forEach { task -> Kanban4TaskRow(task, now, onClick = { onOpen(task.id) }, onMove = mover(task)) }
                    }
                    if (!keyAbove) {
                        Button(
                            stringResource(Res.string.files4_kanban_new_task), onNewTask,
                            Modifier.fillMaxWidth().padding(start = LunaHermesInset, end = LunaHermesInset, top = if (fills) 8.dp else 20.dp, bottom = 12.dp),
                            size = ButtonSize.Large, leadingIcon = Glyphs.Plus, enabled = !busy,
                        )
                    }
                }
            }
        }
    }
    Kanban4BoardsSheet(choosing, line[0], state, busy, onDismiss = { choosing = false }, onPickBoard, onNewBoard, onRename, onArchive)
}

/** The board shown and whether its changes come in by themselves ([live]; null while it's being read), as one button to the others. */
@Composable
private fun Kanban4BoardLine(name: String, live: Boolean?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val ink = Theme[colors][textSecondary]
    Row(
        modifier
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .handCursor()
            .clickable(interactionSource = null, indication = rowPress(shape), role = Role.Button, onClickLabel = stringResource(Res.string.files4_kanban_boards), onClick = onClick)
            .padding(horizontal = LunaHermesInset),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (live != null) PhaseMark(if (live) 1f else 0f, size = 8.dp, tone = if (live) PhaseTone.Good else PhaseTone.Quiet)
        Text(
            when (live) {
                true -> stringResource(Res.string.moon_workspace_board_live, name)
                false -> stringResource(Res.string.moon_workspace_board_not_live, name)
                null -> name
            },
            style = Theme[typography][eyebrow], color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
        UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
    }
}

/** The lanes to swipe through, one page each, kept with the lane picked in the line of words over them. */
@Composable
private fun Kanban4Pages(
    lanes: List<Kanban4Column>, lane: String, onPickLane: (String) -> Unit, now: Long,
    onOpen: (String) -> Unit, mover: (Kanban4Task) -> (() -> Unit)?, modifier: Modifier,
) {
    val at = lanes.indexOfFirst { it.name == lane }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = at) { lanes.size }
    val motion = lunaMotionAllowed()
    LaunchedEffect(at) {
        if (pager.currentPage == at && !pager.isScrollInProgress) return@LaunchedEffect
        if (motion) pager.animateScrollToPage(at) else pager.scrollToPage(at)
    }
    val shown by rememberUpdatedState(lanes)
    val pick by rememberUpdatedState(onPickLane)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page -> shown.getOrNull(page)?.let { pick(it.name) } }
    }
    HorizontalPager(pager, modifier, verticalAlignment = Alignment.Top) { page ->
        lanes.getOrNull(page)?.let { Kanban4Lane(it.tasks, now, onOpen, mover, Modifier.fillMaxSize()) }
    }
}

/** One lane's tasks, scrolling by themselves; a lane with none says so. */
@Composable
private fun Kanban4Lane(tasks: List<Kanban4Task>, now: Long, onOpen: (String) -> Unit, mover: (Kanban4Task) -> (() -> Unit)?, modifier: Modifier) {
    if (tasks.isEmpty()) {
        Box(modifier) { EmptyState(Glyphs.SquareKanban, stringResource(Res.string.files4_kanban_lane_empty), body = "") }
        return
    }
    Kanban4TaskList(tasks, now, onOpen, mover, modifier, PaddingValues(start = LunaHermesEdge, end = LunaHermesEdge, top = 4.dp, bottom = 24.dp))
}

@Composable
private fun Kanban4TaskList(
    tasks: List<Kanban4Task>, now: Long, onOpen: (String) -> Unit, mover: (Kanban4Task) -> (() -> Unit)?, modifier: Modifier, padding: PaddingValues,
) {
    val list = rememberLazyListState()
    // Ids tell a board's tasks apart, unless a gateway sends one twice, which a list can't take for keys.
    val ids = remember(tasks) { tasks.distinctBy { it.id }.size == tasks.size }
    ScrollbarBox(list, modifier) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding) {
            items(tasks.size, key = if (ids) ({ i: Int -> tasks[i].id }) else null) { i ->
                Kanban4TaskRow(tasks[i], now, onClick = { onOpen(tasks[i].id) }, onMove = mover(tasks[i]))
            }
        }
    }
}

/** Every lane at once, parted by air alone; one with nothing in it takes no more than its name. */
@Composable
private fun Kanban4SideBySide(lanes: List<Kanban4Column>, now: Long, onOpen: (String) -> Unit, mover: (Kanban4Task) -> (() -> Unit)?, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widths = remember(lanes, maxWidth) { kanban4LaneWidths(maxWidth, lanes.map { it.tasks.isEmpty() }) }
        val sideways = rememberScrollState()
        Row(Modifier.fillMaxSize().fadeWhereMore(sideways, sideways = true).horizontalScroll(sideways).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(KANBAN4_LANE_AIR)) {
            lanes.forEachIndexed { i, lane ->
                Column(Modifier.width(widths[i]).fillMaxHeight()) {
                    PartName(kanban4LaneName(lane.name), Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, bottom = 6.dp), count = lane.tasks.size.takeIf { it > 0 })
                    if (lane.tasks.isNotEmpty()) Kanban4TaskList(lane.tasks, now, onOpen, mover, Modifier.weight(1f).fillMaxWidth(), PaddingValues(bottom = 24.dp))
                }
            }
        }
        if (LocalDesktopLayout.current) HorizontalScrollbar(sideways, Modifier.align(Alignment.BottomStart).fillMaxWidth())
    }
}

/**
 * How wide each lane is in [room]: one with nothing in it only as wide as its name, the others share what's left, but
 * never so narrow that titles break up or so wide that they run on. What doesn't fit then scrolls sideways.
 */
internal fun kanban4LaneWidths(room: Dp, empty: List<Boolean>): List<Dp> {
    val full = empty.count { !it }
    if (full == 0) return empty.map { KANBAN4_LANE_EMPTY }
    val left = room - KANBAN4_LANE_EMPTY * (empty.size - full) - KANBAN4_LANE_AIR * (empty.size - 1)
    val each = (left / full).coerceIn(KANBAN4_LANE_LEAST, KANBAN4_LANE_MOST)
    return empty.map { if (it) KANBAN4_LANE_EMPTY else each }
}

private val KANBAN4_LANE_EMPTY = 118.dp
private val KANBAN4_LANE_LEAST = 272.dp
private val KANBAN4_LANE_MOST = 380.dp
private val KANBAN4_LANE_AIR = 20.dp

/** From this width on, the lanes stand side by side. */
private val KANBAN4_SIDE_BY_SIDE = 720.dp
private val KANBAN4_WIDEST = 1480.dp
private val KANBAN4_SHORT = 360.dp

/**
 * A task on the board: who has it, with its own moon ([kanban4Moon]), its title and one quiet line of what else there is
 * to know, a warning first; how long it has been at it stands at the end. Held, or right-clicked, it can be moved.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Kanban4TaskRow(task: Kanban4Task, now: Long, onClick: () -> Unit, onMove: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val move = stringResource(Res.string.files4_kanban_move)
    val warnings = kanban4Warnings(task).takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.moon_workspace_warnings, it, it) }
    val facts = kanban4Facts(task)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (menu) Modifier.background(Theme[colors][surface2]) else Modifier)
            .then(if (onMove != null) Modifier.onSecondaryPress { menu = true } else Modifier)
            .handCursor()
            .combinedClickable(
                interactionSource = null, indication = rowPress(shape), role = Role.Button,
                onLongClick = onMove, onLongClickLabel = move.takeIf { onMove != null }, onClick = onClick,
            )
            .padding(horizontal = LunaHermesInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Kanban4Face(task, 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(task.title.ifBlank { task.id }, style = lunaRowWords, color = Theme[colors][textColor], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (warnings != null || facts.isNotEmpty()) {
                val waits = Theme[colors][eclipse]
                Text(
                    buildAnnotatedString {
                        if (warnings != null) withStyle(SpanStyle(color = waits)) { append(warnings) }
                        if (warnings != null && facts.isNotEmpty()) append(", ")
                        append(facts.joinToString(", "))
                    },
                    style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        kanban4Age(task.currentRunStartedAt ?: task.startedAt ?: task.createdAt, now)?.takeIf { now > 0 }?.let {
            Text(it, style = Theme[typography][caption].copy(lineHeight = lunaRowWords.lineHeight), color = Theme[colors][textMuted], singleLine = true)
        }
    }
    if (onMove != null) {
        ContextMenu(menu, onDismiss = { menu = false }) {
            MenuRow(stringResource(Res.string.tasks85_open_task), Glyphs.SquareKanban, onClick = { menu = false; onClick() })
            MenuRow(move, Glyphs.ArrowRightLeft, onClick = { menu = false; onMove() })
        }
    }
}

/** Who has the task, as their world with the task's moon at its side; the moon alone while nobody does. */
@Composable
private fun Kanban4Face(task: Kanban4Task, size: Dp) {
    val moon = kanban4Moon(task.status, task.progress)
    val who = task.assignee?.takeIf { it.isNotBlank() }
    if (who != null) World(who, size = size, mark = moon)
    else Box(Modifier.size(size), contentAlignment = Alignment.Center) { PhaseMark(moon.lit, size = size * 0.45f, tone = moon.tone) }
}

/** What a task's quiet line says, in words: who, how many of its subtasks are done, its priority and its comments. */
@Composable
private fun kanban4Facts(task: Kanban4Task): List<String> = listOfNotNull(
    task.assignee?.takeIf { it.isNotBlank() },
    task.progress?.takeIf { it.total > 0 }?.let { stringResource(Res.string.pl4_kanban_progress, it.done, it.total) },
    task.priority.takeIf { it != 0 }?.let { stringResource(Res.string.moon_workspace_priority, it) },
    task.commentCount.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.moon_workspace_comments, it, it) },
)

/** The gateway's boards to pick from, then what can be done with the one shown, and a new one. */
@Composable
private fun Kanban4BoardsSheet(
    visible: Boolean, anchor: Rect?, state: Kanban4UiState, busy: Boolean, onDismiss: () -> Unit,
    onPickBoard: (String) -> Unit, onNewBoard: () -> Unit, onRename: (slug: String, name: String) -> Unit, onArchive: (slug: String, name: String) -> Unit,
) {
    val boards = state.boards?.boards.orEmpty().filterNot { it.archived }
    val shown = boards.firstOrNull { it.slug == state.shownBoard }
    LunaChatSheet(visible = visible, onDismiss = onDismiss, anchor = anchor) {
        LunaSheetTitle(
            stringResource(Res.string.files4_kanban_boards),
            subtitle = stringResource(if (state.live) Res.string.files4_kanban_live else Res.string.files4_kanban_not_live),
        )
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            LunaSheetCard(Modifier.selectableGroup()) {
                boards.forEach { board ->
                    val here = board.slug == state.shownBoard
                    LunaSheetRow(
                        board.label,
                        Modifier.semantics { selected = here },
                        subtitle = listOfNotNull(pluralStringResource(Res.plurals.moon_workspace_tasks, board.total, board.total), board.projectName?.takeIf { it.isNotBlank() }).joinToString(", "),
                        selected = here,
                        titleMaxLines = 2,
                        onClick = {
                            onDismiss()
                            if (!here) onPickBoard(board.slug)
                        },
                        leading = { World(board.slug, size = 38.dp) },
                    )
                }
            }
            // A change under way is waited out: its answer may rename or close the very board these would act on.
            if (!busy) {
                if (shown != null) {
                    LunaSheetLabel(shown.label)
                    SheetAction(stringResource(Res.string.files4_kanban_rename_board), Glyphs.Pencil, onClick = { onDismiss(); onRename(shown.slug, shown.label) })
                    if (shown.slug != "default") {
                        SheetAction(stringResource(Res.string.files4_kanban_archive_board), Glyphs.Archive, onClick = { onDismiss(); onArchive(shown.slug, shown.label) }, destructive = true)
                    }
                }
                Button(
                    stringResource(Res.string.files4_kanban_new_board), onClick = { onDismiss(); onNewBoard() },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge, vertical = 12.dp), variant = ButtonVariant.Secondary, leadingIcon = Glyphs.Plus,
                )
            }
        }
    }
}

/** Where [task] goes next: the lanes it may be moved to, each with its moon, and one key that names the one picked. */
@Composable
private fun Kanban4MoveSheet(task: Kanban4Task?, onDismiss: () -> Unit, onMove: (id: String, lane: String) -> Unit) {
    // Kept while the sheet goes down, so its words don't go blank.
    var last by remember { mutableStateOf(task) }
    if (task != null) last = task
    LunaChatSheet(visible = task != null, onDismiss = onDismiss) {
        val moved = last ?: return@LunaChatSheet
        val lanes = remember(moved.status) { kanban4Moves(moved.status) }
        var to by remember(moved.id, moved.status) { mutableStateOf(lanes.firstOrNull().orEmpty()) }
        LunaSheetTitle(stringResource(Res.string.files4_kanban_move), subtitle = moved.title.ifBlank { moved.id })
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            LunaSheetCard(Modifier.selectableGroup()) {
                lanes.forEach { lane ->
                    val moon = kanban4Moon(lane)
                    LunaSheetRow(
                        kanban4LaneName(lane),
                        Modifier.semantics { selected = lane == to },
                        selected = lane == to,
                        onClick = { to = lane },
                        leading = { Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { PhaseMark(moon.lit, size = 16.dp, tone = moon.tone) } },
                    )
                }
            }
        }
        Button(
            stringResource(Res.string.moon_workspace_move_to, kanban4LaneName(to)),
            onClick = {
                onDismiss()
                onMove(moved.id, to)
            },
            modifier = Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 14.dp),
            size = ButtonSize.Large,
            enabled = to.isNotEmpty(),
        )
    }
}

/** A task's page, over the board: its letter ([Kanban4TaskDetailView]), the forms its keys open and the viewer for its files. */
@Composable
private fun Kanban4TaskPage(gateway: GatewayUrl, profile: String?, state: Kanban4UiState, busy: Boolean, model: Kanban4BoardViewModel, onClose: () -> Unit) {
    val forms = rememberAdminForm()
    var moving by remember { mutableStateOf<Kanban4Task?>(null) }
    var viewing by remember { mutableStateOf<GatewayFile?>(null) }
    val media = remember { KoinPlatform.getKoinOrNull()?.getOrNull<MediaApi>() }
    val notice by model.notice.collectAsStateWithLifecycle()
    val id = state.open ?: return
    val task = state.detail?.task ?: state.view?.task(id) ?: Kanban4Task(id = id)
    val assignTitle = stringResource(Res.string.files4_kanban_assign)
    val assignHint = stringResource(Res.string.files4_kanban_assign_hint, state.view?.assignees.orEmpty().joinToString(", ").ifEmpty { "—" })
    val commentTitle = stringResource(Res.string.files4_kanban_comment)
    val save = stringResource(Res.string.gwa3_save)
    Dialog(onDismissRequest = onClose, properties = fullScreenDialogProperties()) {
        val refresh = { model.openTask(id) }
        Kanban4Frame(task.title.ifBlank { task.id }, onClose, onRefresh = refresh.takeUnless { busy }, large = true) {
            AdminNoticeLine(notice?.takeUnless { it == state.detailError }, Modifier.padding(bottom = 8.dp))
            val error = state.detailError
            if (error != null) {
                Box(Modifier.weight(1f).verticalScrollWithBar()) { AdminLoadError(error, refresh) }
                return@Kanban4Frame
            }
            Kanban4TaskDetailView(
                task = task,
                detail = state.detail,
                now = state.view?.now ?: 0L,
                busy = busy || state.detail == null,
                onMove = { moving = task },
                canMove = kanban4Moves(task.status).isNotEmpty(),
                onAssign = {
                    forms.open(AdminForm(assignTitle, assignHint, listOf(AdminField("who", assignTitle, initial = task.assignee.orEmpty(), required = false)), save) { v -> model.assign(task.id, v["who"].orEmpty()) })
                },
                onComment = {
                    forms.open(AdminForm(commentTitle, null, listOf(AdminField("body", commentTitle, multiline = true)), save) { v -> model.comment(task.id, v["body"].orEmpty()) })
                },
                onFile = { path -> viewing = GatewayFile(path) },
                board = state.shownBoard,
                onRecover = model::recover,
                onLinked = if (busy) null else model::openTask,
            )
        }
        Kanban4MoveSheet(moving, onDismiss = { moving = null }, onMove = model::move)
        AdminFormDialog(forms.form, forms::dismiss)
        val open = viewing
        if (open != null && media != null) {
            GatewayFileViewer(
                open,
                onDismiss = { viewing = null },
                load = { media.fileLoad(gateway, it, profile) },
                download = { media.fileDownload(gateway, it, profile) },
            )
        }
    }
}

/**
 * A task as a letter: who has it and how far it is, what stops it if anything does, what was asked and what came of it,
 * the tasks round it and what happened, newest first. Then one key, to move it on, which keeps to the foot where the
 * page doesn't scroll as a whole. Drawn from what was read alone, for previews and snapshots.
 */
@Composable
internal fun Kanban4TaskDetailView(
    task: Kanban4Task,
    detail: Kanban4TaskDetail?,
    now: Long,
    busy: Boolean,
    onMove: () -> Unit,
    canMove: Boolean,
    onAssign: () -> Unit,
    onComment: () -> Unit,
    onFile: (String) -> Unit,
    board: String? = null,
    onRecover: ((Kanban4TaskDetail) -> Unit)? = null,
    onLinked: ((String) -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().eInk4Grey()) {
        val fills = constraints.hasBoundedHeight
        val letter = @Composable { Kanban4Letter(task, detail, now, busy, onAssign, onComment, onFile, board, onRecover, onLinked) }
        val moveOn = @Composable {
            Button(
                stringResource(Res.string.files4_kanban_move), onMove,
                Modifier.fillMaxWidth().padding(start = LunaHermesInset, end = LunaHermesInset, top = if (fills) 8.dp else 0.dp, bottom = 12.dp),
                // What gets a stopped task going again is the page's lit key while there is one.
                variant = if (kanbanCanRecover(detail, board, onRecover)) ButtonVariant.Secondary else ButtonVariant.Primary,
                size = if (fills && maxHeight < KANBAN4_SHORT) ButtonSize.Small else ButtonSize.Large, enabled = canMove && !busy,
            )
        }
        if (fills) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScrollWithBar().padding(top = 4.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) { letter() }
                moveOn()
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(28.dp)) {
                letter()
                moveOn()
            }
        }
    }
}

@Composable
private fun Kanban4Letter(
    task: Kanban4Task,
    detail: Kanban4TaskDetail?,
    now: Long,
    busy: Boolean,
    onAssign: () -> Unit,
    onComment: () -> Unit,
    onFile: (String) -> Unit,
    board: String?,
    onRecover: ((Kanban4TaskDetail) -> Unit)?,
    onLinked: ((String) -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Kanban4Face(task, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(task.assignee?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.moon_workspace_nobody_yet), style = lunaRowWords, color = Theme[colors][textColor])
            Text(
                listOfNotNull(
                    kanban4LaneName(task.status),
                    task.progress?.takeIf { it.total > 0 }?.let { stringResource(Res.string.pl4_kanban_progress, it.done, it.total) },
                    task.priority.takeIf { it != 0 }?.let { stringResource(Res.string.moon_workspace_priority, it) },
                ).joinToString(", "),
                style = Theme[typography][bodySmall], color = Theme[colors][textSecondary],
            )
        }
        WordKey(stringResource(Res.string.files4_kanban_assign), onAssign, enabled = !busy)
    }
    if (detail != null) KanbanTaskReview(detail, board, busy, onRecover)
    val asked = task.body?.takeIf { it.isNotBlank() }
    val result = task.result?.takeIf { it.isNotBlank() && it != asked }
    val soFar = task.latestSummary?.takeIf { it.isNotBlank() && it != asked && it != result }
    if (asked != null) Kanban4Passage(null, asked)
    if (soFar != null) Kanban4Passage(stringResource(Res.string.moon_workspace_so_far), soFar)
    if (result != null) Kanban4Passage(stringResource(Res.string.chat_subagent_result), result)
    if (detail == null) {
        AdminCardLoading(rows = 4)
        return
    }
    KanbanDependencies(detail, onLinked)
    KanbanHistory(detail, now, busy, onComment)
    if (detail.attachments.isNotEmpty()) Kanban4Files(detail.attachments, onFile)
    // What a command line calls it.
    if (task.title.isNotBlank()) {
        CopyableOnDesktop { Text(task.id, style = Theme[typography][code], color = Theme[colors][textMuted], modifier = Modifier.padding(horizontal = LunaHermesInset)) }
    }
}

/** A stretch of the letter, set for reading, under its [name] if it has one. */
@Composable
private fun Kanban4Passage(name: String?, words: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (name != null) PartName(name)
        // Tasks are written line by line, which plain Markdown would run together.
        CopyableOnDesktop { MarkdownText(remember(words) { keepLineBreaks(words) }) }
    }
}

@Composable
private fun Kanban4Files(files: List<Kanban4Attachment>, onFile: (String) -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Column(Modifier.fillMaxWidth()) {
        PartName(stringResource(Res.string.chat_attach_files), Modifier.padding(start = LunaHermesInset, end = LunaHermesInset, bottom = 4.dp), count = files.size)
        files.forEach { file ->
            val path = file.storedPath
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(shape)
                    .handCursor(path != null)
                    .clickable(interactionSource = null, indication = rowPress(shape), enabled = path != null, role = Role.Button, onClick = { path?.let(onFile) })
                    .padding(horizontal = LunaHermesInset, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LunaIconTile(Glyphs.File)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(file.filename, style = lunaRowWords, color = Theme[colors][textColor], maxLines = 3, overflow = TextOverflow.Ellipsis)
                    file.size?.let { Text(bytesText(it), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
                }
            }
        }
    }
}

private fun kanban4NewTaskForm(words: Kanban4Words, view: Kanban4BoardView?, model: Kanban4BoardViewModel): AdminForm = AdminForm(
    title = words.newTask,
    message = null,
    fields = listOf(
        AdminField("title", words.title),
        AdminField("body", words.body, required = false, multiline = true),
        AdminField("who", words.assignee, required = false, supporting = view?.assignees?.joinToString(", ")),
    ),
    confirm = words.create,
) { v -> model.create(v["title"].orEmpty(), v["body"].orEmpty(), v["who"].orEmpty()) }

private fun kanban4NameForm(words: Kanban4Words, board: Pair<String, String>?, model: Kanban4BoardViewModel): AdminForm = AdminForm(
    title = if (board == null) words.newBoard else words.rename,
    message = null,
    fields = listOf(AdminField("name", words.name, initial = board?.second.orEmpty())),
    confirm = words.save,
) { v -> if (board == null) model.createBoard(v["name"].orEmpty()) else model.renameBoard(board.first, v["name"].orEmpty()) }

private fun kanban4ArchiveAsk(words: Kanban4Words, slug: String, name: String, model: Kanban4BoardViewModel): AdminAsk =
    AdminAsk(words.archive, words.archiveDetail.replace("%1\$s", name), words.archive, destructive = true) { model.archiveBoard(slug) }

/** The forms' words in the language shown, read in composition (the forms are built in callbacks). */
internal class Kanban4Words(
    val newTask: String, val title: String, val body: String, val assignee: String, val create: String,
    val newBoard: String, val rename: String, val name: String, val save: String, val archive: String,
    val archiveDetail: String,
)

@Composable
internal fun rememberKanban4Words(): Kanban4Words {
    val archiveDetail = stringResource(Res.string.files4_kanban_archive_detail, "%1\$s")
    return Kanban4Words(
        newTask = stringResource(Res.string.files4_kanban_new_task),
        title = stringResource(Res.string.files4_kanban_title),
        body = stringResource(Res.string.files4_kanban_body),
        assignee = stringResource(Res.string.files4_kanban_assignee),
        create = stringResource(Res.string.files4_kanban_create),
        newBoard = stringResource(Res.string.files4_kanban_new_board),
        rename = stringResource(Res.string.files4_kanban_rename_board),
        name = stringResource(Res.string.files4_kanban_name),
        save = stringResource(Res.string.gwa3_save),
        archive = stringResource(Res.string.files4_kanban_archive_board),
        archiveDetail = archiveDetail,
    )
}
