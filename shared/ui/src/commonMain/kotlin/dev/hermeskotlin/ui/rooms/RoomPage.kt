package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.DropdownMenuPanelScope
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.HorizonBarVeil
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalWindowFit
import dev.hermeskotlin.ui.WindowFit
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.chat.BarButton
import dev.hermeskotlin.ui.chat.BarStatus
import dev.hermeskotlin.ui.chat.READING_WIDTH
import dev.hermeskotlin.ui.chat.TopBar
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The page every room stands on, the gateway's own and the Desktop room's copy alike: its head, what was said, its foot.

/**
 * A room's page. [head], [lines] and [foot] each keep clear of the system's bars by themselves, so that the horizon at the
 * foot runs from edge to edge. The app's sky shows through behind them.
 */
@Composable
internal fun RoomPage(head: @Composable ColumnScope.() -> Unit, foot: @Composable () -> Unit, lines: @Composable () -> Unit) {
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            // A desktop's bar has the whole pane, with the window's own buttons at its end.
            Modifier.windowInsetsPadding(sides).then(if (isDesktop) Modifier else Modifier.widthIn(max = READING_WIDTH)).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = head,
        )
        Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(sides)) { lines() }
        foot()
    }
}

/** A room's name under the worlds of who is in it, as a chat has its own; everything it can do is in one [menu]. */
@Composable
internal fun RoomHead(
    name: String,
    members: List<RoomMember>,
    faces: BotFaces,
    status: BarStatus?,
    onOpenSidebar: () -> Unit,
    menu: @Composable DropdownMenuPanelScope.() -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    TopBar(
        // A room opened from a notification has no name until its first read.
        title = name.ifBlank { stringResource(Res.string.rooms_room) },
        titleFace = members.takeIf { it.isNotEmpty() }?.let { { RoomConjunction(it, faces, HEAD_FACE) } },
        status = status,
        onOpenSidebar = onOpenSidebar,
        onNewChat = null,
        onOpenMenu = null,
        trailing = {
            DropdownMenu(expanded = open, onExpandedChange = { open = it }, items = menu) {
                BarButton(Glyphs.Ellipsis, stringResource(Res.string.rooms_options), onClick = { open = true })
            }
        },
    )
}

/** Whose a room is, or where it runs, in a quiet line of its own under its head. */
@Composable
internal fun RoomHeadNote(words: String) {
    Text(
        words,
        modifier = Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, bottom = 4.dp),
        style = Theme[typography][caption],
        color = Theme[colors][textSecondary],
    )
}

/**
 * A room's foot, on the Moon's horizon: what it has to say before the next message ([over]), then the [composer]. Both
 * stand on it because its veil darkens whatever is behind. Where there is little height [over] gives way, never the
 * composer.
 */
@Composable
internal fun RoomFoot(over: @Composable ColumnScope.() -> Unit, composer: @Composable () -> Unit) {
    val cover = LocalWindowFit.current == WindowFit.Cover
    Box(
        Modifier
            .fillMaxWidth()
            .horizon(veil = roomVeil())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(top = HorizonRise + if (cover) 2.dp else 10.dp)) {
            Column(Modifier.weight(1f, fill = false), content = over)
            composer()
        }
    }
}

/** How far over a room's foot what was said goes dark, and so what a list leaves clear at its end. A cover screen has less to give. */
@Composable
internal fun roomVeil(): Dp = if (LocalWindowFit.current == WindowFit.Cover) 16.dp else HorizonBarVeil

/**
 * What was said in a room, oldest first, each line known by its [lineKey]. [omitted] is how many older ones a copy left out.
 * [foundSeq] is the line Find is on and [findWords] what it marks.
 */
@Composable
internal fun RoomLineList(
    lines: List<RoomLine>,
    listState: LazyListState,
    faces: BotFaces,
    onOpenFile: (String?, GatewayFile) -> Unit,
    lineKey: (RoomLine) -> Any,
    omitted: Int = 0,
    foundSeq: Int? = null,
    findWords: RoomFind5Words? = null,
) {
    val end = roomVeil()
    val measure = Modifier.widthIn(max = READING_WIDTH - PageGutter * 2).fillMaxWidth()
    ScrollbarBox(listState, Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = 12.dp, bottom = end),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (omitted > 0) item(key = "omitted") {
                Text(
                    pluralStringResource(Res.plurals.rooms_earlier_messages, omitted, omitted),
                    modifier = measure.padding(bottom = 14.dp),
                    style = Theme[typography][caption],
                    color = Theme[colors][textTertiary],
                )
            }
            itemsIndexed(lines, key = { _, line -> lineKey(line) }) { index, line ->
                val before = lines.getOrNull(index - 1)
                Box(measure.padding(top = roomLineAir(before, line))) {
                    RoomFind5Mark(found = line.seq == foundSeq, words = findWords?.on(line)) {
                        when (line) {
                            is RoomLine.Message -> if (line.fromUser) UserLine(line) else MemberLine(line, continued = roomLineFollows(before, line), faces, onOpenFile)
                            is RoomLine.System -> SystemLine(line)
                        }
                    }
                }
            }
        }
    }
}

/** A room nobody has spoken in yet: who is here, large, over [words] that say so. */
@Composable
internal fun QuietRoom(members: List<RoomMember>, faces: BotFaces, words: String) {
    val cover = LocalWindowFit.current == WindowFit.Cover
    // Scrolls where the keyboard leaves it too little.
    Column(Modifier.fillMaxSize().verticalScrollWithBar(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = if (cover) 8.dp else 28.dp, bottom = roomVeil()),
            verticalArrangement = Arrangement.spacedBy(if (cover) 14.dp else 24.dp),
        ) {
            if (members.isNotEmpty()) RoomConjunction(members, faces, size = if (cover) 64.dp else 128.dp)
            Text(words, style = Theme[typography][heading], color = Theme[colors][textSecondary])
        }
    }
}

/** A question and its answer as they will stand, while a room's log is read. */
@Composable
internal fun RoomLinesOnTheirWay() {
    val loading = stringResource(Res.string.app_loading)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .widthIn(max = READING_WIDTH)
                .fillMaxWidth()
                .padding(horizontal = PageGutter, vertical = 18.dp)
                .semantics(mergeDescendants = true) { contentDescription = loading },
        ) {
            Skeleton(Modifier.fillMaxWidth(0.7f).height(20.dp), CircleShape)
            Row(Modifier.padding(top = 28.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Skeleton(Modifier.size(24.dp), CircleShape)
                Skeleton(Modifier.width(84.dp).height(12.dp), CircleShape)
            }
            listOf(1f, 0.94f, 0.58f).forEach { width -> Skeleton(Modifier.padding(bottom = 14.dp).fillMaxWidth(width).height(12.dp), CircleShape) }
        }
    }
}

/** A room's worlds in its head, beside two lines of words. */
private val HEAD_FACE = 34.dp
