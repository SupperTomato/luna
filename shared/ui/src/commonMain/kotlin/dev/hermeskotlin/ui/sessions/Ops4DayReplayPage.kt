package dev.hermeskotlin.ui.sessions

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.insights.Ops4DayDigest
import dev.hermeskotlin.core.insights.Ops4DayReplay
import dev.hermeskotlin.core.insights.Ops4DayReplayApi
import dev.hermeskotlin.core.insights.Ops4ReplayHour
import dev.hermeskotlin.core.insights.Ops4ReplayItem
import dev.hermeskotlin.core.insights.Ops4ReplayKind
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaLinkRow
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Clock
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The gateway and profile the Insights page shows, for its ways to look back. */
internal data class Ops4ReplayTarget(val gateway: GatewayUrl, val profile: String?)

internal val LocalOps4ReplayTarget = staticCompositionLocalOf<Ops4ReplayTarget?> { null }

/** Gives [content] (the Insights page) the gateway its ways to look back read from. */
@Composable
internal fun Ops4ReplayScope(gateway: GatewayUrl, profile: String?, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalOps4ReplayTarget provides Ops4ReplayTarget(gateway, profile), content = content)
}

/** "Last 24 hours": a row that opens the day's replay. Nothing is read until then. */
@Composable
internal fun Ops4DayReplayEntry() {
    val target = LocalOps4ReplayTarget.current ?: return
    var open by remember { mutableStateOf(false) }
    LunaLinkRow(stringResource(Res.string.ops4_replay_title), stringResource(Res.string.ops4_replay_entry_detail), Glyphs.History, onClick = { open = true })
    if (open) Ops4DayReplaySheet(target, onDismiss = { open = false })
}

@Composable
private fun Ops4DayReplaySheet(target: Ops4ReplayTarget, onDismiss: () -> Unit) {
    val api = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Ops4DayReplayApi>() }.getOrNull() }
    var replay by remember { mutableStateOf<Ops4DayReplay?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(target, reload) {
        api ?: return@LaunchedEffect
        error = null
        when (val read = api.load(target.gateway, target.profile, Clock.System.now().toEpochMilliseconds() / 1000.0)) {
            is ApiResult.Success -> replay = read.value
            else -> error = read.errorMessage ?: ""
        }
    }
    BottomSheet(visible = true, onDismiss = onDismiss) {
        val shown = replay
        val failed = error
        // Once the day is here it says for itself what it holds; the line then ends its ledger.
        SheetHeader(stringResource(Res.string.ops4_replay_title), if (shown == null) stringResource(Res.string.ops4_replay_subtitle) else null)
        when {
            shown != null -> {
                if (failed != null) {
                    Box(Modifier.padding(horizontal = LunaSheetCardEdge)) {
                        ListNotice(stringResource(Res.string.ops4_replay_failed, failed), stringResource(Res.string.sessions_try_again), onAction = { reload++ })
                    }
                }
                Ops4DayReplayView(shown, onRefresh = { reload++ })
            }
            failed != null -> LunaSheetEmpty(Glyphs.CloudOff, stringResource(Res.string.ops4_replay_failed, failed), error = true) {
                Button(stringResource(Res.string.sessions_try_again), onClick = { reload++ }, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
            }
            else -> LunaSheetSkeleton()
        }
    }
}

/**
 * The day as it was read: what it came to in a sentence, the Moon's way through its 24 hours, and everything that happened
 * as a ledger. The Moon and the ledger go together. An hour picked on the Moon's way, or reached by Play, brings up its
 * lines, and a ledger scrolled by hand takes the Moon along. Where there isn't the height for both, all of it is one scroll.
 */
@Composable
internal fun Ops4DayReplayView(replay: Ops4DayReplay, onRefresh: (() -> Unit)? = null, startHour: Int? = null) {
    val lines = remember(replay) { replayLines(replay) }
    val lastHour = replay.hours.lastIndex
    var hour by remember(replay) { mutableIntStateOf(startHour ?: replay.hours.indexOfLast { it.active + it.cronRuns + it.failures > 0 }.takeIf { it >= 0 } ?: lastHour) }
    var playing by remember(replay) { mutableStateOf(false) }
    // The hour whose lines the ledger is on its way to; while there is one, its scrolling is not the reader's.
    var wanted by remember(replay) { mutableStateOf<Int?>(null) }
    fun go(to: Int) {
        hour = to
        wanted = to
    }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        if (hour >= lastHour) go(0)
        while (hour < lastHour) {
            delay(PLAY_STEP_MS)
            go(hour + 1)
        }
        playing = false
    }
    val use24Hour = uses24HourClock()
    // The hours are the last 24 counted back from now (08:47 to 09:47), not the clock's own, so every time has its minutes.
    val clock = { at: Double -> clockTime(localMoment((at * 1000).toLong()), use24Hour, TimeWords.current) }
    val now = (replay.endEpochSeconds * 1000).toLong()
    val days = remember(lines) { lines.map { dayHeading(it.item.atEpochSeconds.toLong(), now) } }
    val moving = lunaMotionAllowed()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val apart = maxHeight >= ROOM_FOR_BOTH * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val list = remember(replay, apart) { LazyListState(if (apart) replayLineAt(lines, hour) else 0) }
        LaunchedEffect(wanted, list) {
            val to = wanted ?: return@LaunchedEffect
            try {
                if (apart) {
                    val line = replayLineAt(lines, to)
                    if (moving) list.animateScrollToItem(line) else list.scrollToItem(line)
                }
            } finally {
                // Taken over by a hand it is over too; by another hour, that one is what is wanted.
                if (wanted == to) wanted = null
            }
        }
        LaunchedEffect(list) {
            snapshotFlow {
                val view = list.layoutInfo.visibleItemsInfo
                if (!apart || !list.isScrollInProgress || wanted != null || view.isEmpty()) null
                else lineInView(view.first().index, view.last().index, list.layoutInfo.totalItemsCount).coerceAtMost(lines.lastIndex)
            }.collect { line ->
                if (line != null && line >= 0) {
                    playing = false
                    hour = lines[line].hour
                }
            }
        }
        val above = @Composable {
            Column(Modifier.fillMaxWidth()) {
                DaySaid(replay.digest, clock, onRefresh)
                DayArc(
                    replay, hour, playing, clock,
                    onSelect = {
                        playing = false
                        go(it)
                    },
                    onPlay = { playing = !playing },
                )
            }
        }
        val ledger: LazyListScope.() -> Unit = {
            itemsIndexed(lines) { i, line -> ReplayRow(line.item, days[i].takeIf { i == 0 || it != days[i - 1] }, now, lit = line.hour == hour) }
            item {
                Text(
                    stringResource(Res.string.ops4_replay_subtitle),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textTertiary],
                    modifier = Modifier.padding(start = SheetGutter, end = SheetGutter, top = 14.dp, bottom = 8.dp),
                )
            }
        }
        if (apart) {
            Column(Modifier.fillMaxWidth()) {
                above()
                ScrollbarBox(list, Modifier.weight(1f, fill = false)) { LazyColumn(Modifier.fillMaxWidth(), list, content = ledger) }
            }
        } else {
            ScrollbarBox(list) {
                LazyColumn(Modifier.fillMaxWidth(), list) {
                    item { above() }
                    ledger()
                }
            }
        }
    }
}

/** The height from which the Moon's way stays in place over a ledger that scrolls by itself, with words of the usual size. */
private val ROOM_FOR_BOTH = 460.dp

private const val PLAY_STEP_MS = 650L

/** Something that happened, and the hour of the day (0 to 23) it is in. */
internal data class ReplayLine(val hour: Int, val item: Ops4ReplayItem)

/** The day as a ledger tells it, from its first hour to now. */
internal fun replayLines(replay: Ops4DayReplay): List<ReplayLine> =
    replay.hours.indices.flatMap { hour -> replay.itemsIn(hour).asReversed().map { ReplayLine(hour, it) } }

/** The line to bring up for [hour]: its first, or the next one after it where nothing happened, or the last there is. */
internal fun replayLineAt(lines: List<ReplayLine>, hour: Int): Int =
    lines.indexOfFirst { it.hour >= hour }.let { if (it >= 0) it else lines.lastIndex }.coerceAtLeast(0)

/**
 * The line a reader is at, of [count] with [first] to [last] in view: the first of them at the list's top, the last of them
 * at its foot, and evenly in between. So both ends of the day are reached, though a list can't scroll past them.
 */
internal fun lineInView(first: Int, last: Int, count: Int): Int {
    val outOfView = count - (last - first + 1)
    return if (outOfView <= 0) first else first + ((last - first) * first / outOfView.toFloat()).roundToInt()
}

/** What the day came to: chats and runs in the serif, then what failed, and the rest in a quiet line. */
@Composable
private fun DaySaid(digest: Ops4DayDigest, clock: (Double) -> String, onRefresh: (() -> Unit)?) {
    val desktop = LocalDesktopLayout.current
    val chats = if (digest.chats > 0) pluralStringResource(Res.plurals.moon_pages_day_chats, digest.chats, digest.chats, digest.chatsStarted) else null
    val runs = if (digest.cronRuns > 0) pluralStringResource(Res.plurals.moon_pages_day_runs, digest.cronRuns, digest.cronRuns) else null
    val facts = listOfNotNull(
        digest.tokensToday?.let { stringResource(Res.string.moon_pages_day_tokens, compactCount(it)) },
        digest.kanbanDone?.let { pluralStringResource(Res.plurals.moon_pages_day_cards, it, it, digest.kanbanRunning ?: 0) },
    ).joinToString(", ").ifEmpty { null }
    val busiest = digest.busiestHour?.let { stringResource(Res.string.ops4_replay_busiest, clock(it)) }
    Row(
        // An icon button has room round its glyph, which is what meets the margin.
        Modifier.fillMaxWidth().padding(start = SheetGutter, end = if (onRefresh == null) SheetGutter else if (desktop) 16.dp else 11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                if (chats != null && runs != null) stringResource(Res.string.moon_pages_day_and, chats, runs) else chats ?: runs ?: stringResource(Res.string.moon_pages_day_nothing),
                style = Theme[typography][headingStyle],
                color = Theme[colors][textColor],
            )
            if (digest.failures > 0) {
                Text(pluralStringResource(Res.plurals.moon_pages_day_failed, digest.failures, digest.failures), style = Theme[typography][bodySmall], color = Theme[colors][danger])
            }
            val quiet = if (facts != null && busiest != null) stringResource(Res.string.moon_pages_two_sentences, facts, busiest) else facts ?: busiest
            if (quiet != null) Text(quiet, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        // Its glyph is on the first line of the words.
        if (onRefresh != null) IconButton(Glyphs.RefreshCw, stringResource(Res.string.ops4_replay_refresh), onRefresh, Modifier.offset(y = if (desktop) (-4).dp else (-10).dp))
    }
}

/**
 * The way the Moon takes over a day, in pixels: a part of a circle, [width] from end to end and [rise] high, with its top
 * at 0. A place on it runs from 0, where the day begins, to 1, which is now.
 */
internal class MoonArc(val width: Float, val rise: Float) {
    val radius: Float = (width * width / 4 + rise * rise) / (2 * rise)

    /** The angle from its top to either end. */
    private val reach: Float = asin((width / 2 / radius).coerceAtMost(1f))
    val degrees: Float = reach * 180f / PI.toFloat()

    fun at(place: Float): Offset {
        val angle = reach * (2 * place - 1)
        return Offset(width / 2 + radius * sin(angle), radius * (1 - cos(angle)))
    }

    /** The place that is over or under [x]; an end, for one past it. */
    fun placeAt(x: Float): Float = ((asin(((x - width / 2) / radius).coerceIn(-1f, 1f)) / reach + 1) / 2).coerceIn(0f, 1f)
}

/** How large the Moon is on its way. */
private val ARC_MOON = 42.dp

/**
 * The day as the Moon's way across it: a thin arc with a point for each hour, larger the more went on and in the colour of
 * trouble where something failed, and the Moon at [hour], with what that hour held under it. An hour is picked with a tap
 * or by dragging along the arc; the key under its middle plays through them.
 */
@Composable
private fun DayArc(replay: Ops4DayReplay, hour: Int, playing: Boolean, clock: (Double) -> String, onSelect: (Int) -> Unit, onPlay: () -> Unit) {
    val hours = replay.hours
    val most = remember(replay) { hours.maxOf { it.active + it.cronRuns }.coerceAtLeast(1) }
    val density = LocalDensity.current
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    val select by rememberUpdatedState(onSelect)
    val line = Theme[colors][strokeStrong]
    val light = Theme[colors][accent]
    val trouble = Theme[colors][danger]
    val still = Theme[colors][textMuted]
    val place by animateFloatAsState(
        (hour + 0.5f) / hours.size,
        when {
            !lunaMotionAllowed() -> snap()
            playing -> tween(PLAY_STEP_MS.toInt(), easing = LinearEasing)
            else -> tween(360)
        },
    )
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 10.dp)) {
        val arc = remember(maxWidth, density) {
            with(density) {
                val across = (maxWidth - ARC_MOON).toPx().coerceAtLeast(1f)
                MoonArc(across, minOf(across * 0.28f, 96.dp.toPx()))
            }
        }
        // The Moon's own half stands over the arc's top and past its ends.
        val edge = with(density) { ARC_MOON.toPx() / 2 }
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = with(density) { arc.rise.toDp() } + ARC_MOON)
                .pointerInput(arc, hours.size, mirrored) {
                    detectHorizontalDragGestures { change, _ ->
                        val x = if (mirrored) size.width - change.position.x else change.position.x
                        select((arc.placeAt(x - edge) * hours.size).toInt().coerceIn(0, hours.lastIndex))
                    }
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                scale(if (mirrored) -1f else 1f, 1f) {
                    translate(edge, edge) {
                        drawArc(
                            line,
                            startAngle = 270f - arc.degrees,
                            sweepAngle = arc.degrees * 2,
                            useCenter = false,
                            topLeft = Offset(arc.width / 2 - arc.radius, 0f),
                            size = Size(arc.radius * 2, arc.radius * 2),
                            style = Stroke(1.dp.toPx(), cap = StrokeCap.Round),
                        )
                        hours.forEachIndexed { i, held ->
                            val share = (held.active + held.cronRuns).toFloat() / most
                            val ink = if (held.failures > 0) trouble else if (share > 0f) light else still
                            val radius = if (share > 0f || held.failures > 0) 2.4f + 2.8f * sqrt(share) else 1f
                            drawCircle(ink, radius.dp.toPx(), arc.at((i + 0.5f) / hours.size))
                        }
                    }
                }
            }
            // Never closer to the arc's top than the Moon hangs down from it: words in a large size reach below its ends instead.
            HourSaid(hours[hour], clock, Modifier.align(Alignment.BottomCenter).padding(top = ARC_MOON + 6.dp))
            // An hour's own strip, as wide as its part of the arc: what a tap, a key or a screen reader takes hold of.
            Row(Modifier.matchParentSize()) {
                hours.forEachIndexed { i, held ->
                    val spoken = stringResource(Res.string.ops4_replay_bar, clock(held.startEpochSeconds), held.active, held.cronRuns, held.failures)
                    val from = if (i == 0) -edge else arc.at(i.toFloat() / hours.size).x
                    val to = if (i == hours.lastIndex) arc.width + edge else arc.at((i + 1f) / hours.size).x
                    Box(
                        Modifier
                            .weight(to - from)
                            .fillMaxHeight()
                            .handCursor()
                            // The Moon goes to the hour that has the keyboard, which is how one sees where it is.
                            .onFocusChanged { if (it.isFocused) select(i) }
                            .clickable(interactionSource = null, indication = null, role = Role.Tab) { select(i) }
                            .semantics {
                                selected = i == hour
                                contentDescription = spoken
                            },
                    )
                }
            }
            RealMoon(
                ARC_MOON,
                Modifier.offset {
                    val at = arc.at(place)
                    IntOffset(at.x.roundToInt(), at.y.roundToInt())
                },
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val small = Theme[typography][caption]
        Text(clock(hours.first().startEpochSeconds), style = small, color = Theme[colors][textTertiary], modifier = Modifier.weight(1f))
        IconButton(
            if (playing) Glyphs.Pause else Glyphs.Play,
            stringResource(if (playing) Res.string.ops4_replay_pause else Res.string.ops4_replay_play),
            onClick = onPlay,
            tint = Theme[colors][onAccent],
            containerColor = Theme[colors][accent],
        )
        Text(stringResource(Res.string.ops4_replay_now), style = small, color = Theme[colors][textTertiary], textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** The hour the Moon is at, from when to when, and what it held. */
@Composable
private fun HourSaid(held: Ops4ReplayHour, clock: (Double) -> String, modifier: Modifier = Modifier) {
    val counts = listOfNotNull(
        held.active.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.sessions_insights_day_chats, it, it) },
        held.cronRuns.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.moon_pages_day_runs, it, it) },
        held.failures.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.moon_pages_day_failed, it, it) },
    )
    Column(modifier.widthIn(max = 216.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(Res.string.ops4_replay_hour, clock(held.startEpochSeconds), clock(held.startEpochSeconds + 3_600)),
            style = Theme[typography][headingStyle].copy(fontFeatureSettings = "lnum").atMost(24.dp),
            color = Theme[colors][textColor],
            textAlign = TextAlign.Center,
        )
        Text(
            if (counts.isEmpty()) stringResource(Res.string.ops4_replay_quiet_hour) else counts.joinToString(", "),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            textAlign = TextAlign.Center,
        )
    }
}

/** A line of the ledger, under the name of its [day] where that begins. The lines of the hour the Moon is at are [lit]. */
@Composable
private fun ReplayRow(item: Ops4ReplayItem, day: String?, now: Long, lit: Boolean) {
    val failed = item.kind == Ops4ReplayKind.Failure
    Column(Modifier.fillMaxWidth()) {
        if (day != null) LunaSheetLabel(day)
        LedgerRow(
            time = ledgerTime(item.atEpochSeconds, now),
            title = item.title,
            modifier = Modifier.semantics(mergeDescendants = true) {},
            detail = stringResource(
                when (item.kind) {
                    Ops4ReplayKind.ChatStarted -> Res.string.moon_pages_day_started
                    Ops4ReplayKind.ChatActive -> Res.string.moon_pages_day_active
                    Ops4ReplayKind.CronRun -> Res.string.moon_pages_day_ran
                    Ops4ReplayKind.Failure -> Res.string.moon_pages_day_failure
                },
            ),
            fresh = lit,
            detailColor = Theme[colors][if (failed) danger else if (lit) textSecondary else textTertiary],
            mark = if (failed) ({ PhaseMark(1f, tone = PhaseTone.NeedsYou) }) else null,
        )
    }
}
