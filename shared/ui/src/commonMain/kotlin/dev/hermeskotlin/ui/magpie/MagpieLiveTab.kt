package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.LIVE_LONG_WAIT_MS
import dev.hermeskotlin.core.magpie.LIVE_ROLL_MS
import dev.hermeskotlin.core.magpie.LiveEvent
import dev.hermeskotlin.core.magpie.LiveEventGroup
import dev.hermeskotlin.core.magpie.LiveHealthApp
import dev.hermeskotlin.core.magpie.LiveHealthBlock
import dev.hermeskotlin.core.magpie.LiveHealthKind
import dev.hermeskotlin.core.magpie.LiveHealthReply
import dev.hermeskotlin.core.magpie.LiveLane
import dev.hermeskotlin.core.magpie.LiveProblem
import dev.hermeskotlin.core.magpie.LiveProblemKind
import dev.hermeskotlin.core.magpie.LiveReply
import dev.hermeskotlin.core.magpie.LiveRequest
import dev.hermeskotlin.core.magpie.LiveSample
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.liveDrift
import dev.hermeskotlin.core.magpie.liveGroupEvents
import dev.hermeskotlin.core.magpie.liveMergeReadings
import dev.hermeskotlin.core.magpie.liveProblems
import dev.hermeskotlin.core.magpie.liveRollingSlots
import dev.hermeskotlin.core.magpie.liveSlowModel
import dev.hermeskotlin.core.magpie.overviewEpochMs
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** How the Live tab reads and shows: every [poll] seconds, other apps' requests listed too, health over [days], whose. */
internal data class MagpieLiveControls(
    val poll: Int = 5,
    val others: Boolean = false,
    val days: Int = 7,
    val wholeGateway: Boolean = false,
)

private val POLLS = listOf(2, 5, 10, 30)
private val HEALTH_DAYS = listOf(1, 7, 30)

/** How many requests under way stand open; the rest are a tap away. */
private const val LISTED = 8

/** The Live tab: Hermes's requests under way, read again every few seconds while shown, and its health. */
@Composable
internal fun MagpieLiveTab() {
    var poll by rememberSaveable { mutableIntStateOf(5) }
    var others by rememberSaveable { mutableStateOf(false) }
    var days by rememberSaveable { mutableIntStateOf(7) }
    var wholeGateway by rememberSaveable { mutableStateOf(false) }
    val magpie = LocalMagpie.current
    val live = rememberMagpie("live", every = poll.seconds) { it.decodeMagpie<LiveReply>() }
    val health = rememberMagpie("health", mapOf("days" to days.toString()), every = 120.seconds) { it.decodeMagpie<LiveHealthReply>() }
    val now = rememberLiveClock(1000)
    // Every reading while the tab is open, for the ten-minute chart (each reply brings the plugin's own too), and what
    // was under way at one of them and gone at the next.
    var readings by remember { mutableStateOf(emptyList<LiveSample>()) }
    var done by remember { mutableStateOf(emptyList<LiveDone>()) }
    var seen by remember { mutableStateOf<LiveReply?>(null) }
    val latest = live.value
    LaunchedEffect(latest?.fetchedAt) {
        if (latest != null) {
            readings = liveMergeReadings(readings, latest.rolling(overviewEpochMs(latest.fetchedAt)))
            done = liveDone(done, seen, latest)
            seen = latest
        }
    }
    MagpieLoaded(live, Modifier.fillMaxSize()) { reply ->
        MagpieLiveView(
            reply,
            health.value,
            now,
            readings = readings.takeIf { it.isNotEmpty() },
            controls = MagpieLiveControls(poll, others, days, wholeGateway),
            onControls = {
                poll = it.poll
                others = it.others
                days = it.days
                wholeGateway = it.wholeGateway
            },
            notes = live.notes,
            healthNotes = health.notes,
            healthError = health.error,
            onRefresh = live.retry,
            onTab = { magpie?.select(it) },
            done = done,
        )
    }
}

/**
 * The Live tab drawn from a [reply] (and [health]) at [nowMs]: the timers run on from the reply's reading. What Hermes does
 * is said in a sentence, then what is wrong at this moment, the requests under way and, once they end, the ledger they
 * sink into ([done]). How the last minutes, the last hour and the last days went stands under them.
 */
@Composable
internal fun MagpieLiveView(
    reply: LiveReply,
    health: LiveHealthReply?,
    nowMs: Long,
    /** The readings kept while the tab is open; null: the reply's own. */
    readings: List<LiveSample>? = null,
    controls: MagpieLiveControls = MagpieLiveControls(),
    onControls: (MagpieLiveControls) -> Unit = {},
    notes: List<String> = emptyList(),
    healthNotes: List<String> = emptyList(),
    healthError: String? = null,
    onRefresh: () -> Unit = {},
    onTab: (MagpieTab) -> Unit = {},
    done: List<LiveDone> = emptyList(),
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 792.dp
        MagpieTabScroll {
            if (reply.configured == false) {
                MagpieSentence(stringResource(Res.string.magpie_live_now), line = stringResource(Res.string.magpie_live_now_detail))
                MagpieNotes(notes)
                MagpieEmpty(stringResource(Res.string.magpie_live_not_configured))
            } else {
                LiveNow(reply, readings, done, nowMs, controls, onControls, notes, wide, onTab)
            }
            LiveHealth(health, controls, onControls, healthNotes, healthError, wide)
            LiveReads(reply.fetchedAt, controls, onControls, onRefresh)
        }
    }
}

@Composable
private fun LiveNow(
    reply: LiveReply,
    readings: List<LiveSample>?,
    done: List<LiveDone>,
    nowMs: Long,
    controls: MagpieLiveControls,
    onControls: (MagpieLiveControls) -> Unit,
    notes: List<String>,
    wide: Boolean,
    onTab: (MagpieTab) -> Unit,
) {
    val fetchedMs = overviewEpochMs(reply.fetchedAt)
    val drift = liveDrift(fetchedMs, nowMs)
    val problems = liveProblems(reply, drift)
    val points = readings ?: reply.rolling(fetchedMs)
    LiveStanding(reply, clear = problems.isEmpty())
    MagpieNotes(notes)
    LiveTrouble(reply, problems.filter { it.kind in WRONG_NOW }, drift)
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
            Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                LiveUnderWay(reply, drift, controls, onControls)
                LiveEnded(done, nowMs)
                LiveHour(reply, onTab)
                LiveWentWrong(reply.recent, nowMs)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                LiveTenMinutes(points, nowMs)
                LiveChats(reply, liveInstant(nowMs))
                LiveAccounts(reply.lanes)
                LiveGatewayPart(reply)
            }
        }
    } else {
        LiveUnderWay(reply, drift, controls, onControls)
        LiveEnded(done, nowMs)
        LiveTenMinutes(points, nowMs)
        LiveChats(reply, liveInstant(nowMs))
        LiveAccounts(reply.lanes)
        LiveHour(reply, onTab)
        LiveWentWrong(reply.recent, nowMs)
        LiveGatewayPart(reply)
    }
}

// ── this moment ─────────────────────────────────────────────────────────────────────────────

/** What Hermes does at this moment, in a sentence, with what its requests are at; [clear] when nothing went wrong lately either. */
@Composable
private fun LiveStanding(reply: LiveReply, clear: Boolean) {
    val count = reply.hermes.count
    val looping = reply.loops.now
    val at = when {
        count > 0 -> livePhaseSummary(reply.hermes.inflight).joinToString(", ")
        looping -> ""
        else -> stringResource(Res.string.magpie_live_idle_detail)
    }
    MagpieSentence(
        when {
            looping -> stringResource(Res.string.magpie_live_looping)
            count > 0 -> pluralStringResource(Res.plurals.magpie_live_requests_in_flight, count, count)
            else -> stringResource(Res.string.magpie_live_idle)
        },
        line = listOf(at, if (clear) stringResource(Res.string.magpie_live_no_problems) else "").filter { it.isNotBlank() }.joinToString("\n"),
    )
}

/** The problems that hold Hermes up at this moment; the others are the last hour's and stand in its table. */
private val WRONG_NOW = setOf(LiveProblemKind.Loop, LiveProblemKind.Limit, LiveProblemKind.Queue, LiveProblemKind.Slow)

/** What a kind of problem means for Hermes, and whether it passes by itself. */
@Composable
private fun problemText(kind: LiveProblemKind, windowMin: Int): String = when (kind) {
    LiveProblemKind.Loop -> stringResource(Res.string.magpie_live_problem_loop_text, windowMin)
    LiveProblemKind.Limit -> stringResource(Res.string.magpie_live_problem_limit_text)
    LiveProblemKind.Queue -> stringResource(Res.string.magpie_live_problem_queue_text)
    LiveProblemKind.Slow -> stringResource(Res.string.magpie_live_problem_slow_text)
    LiveProblemKind.Errors -> stringResource(Res.string.magpie_live_problem_errors_text)
    LiveProblemKind.LoopsEarlier -> stringResource(Res.string.magpie_live_problem_loops_earlier_text)
    LiveProblemKind.Retries -> stringResource(Res.string.magpie_live_problem_retries_text)
    LiveProblemKind.Canceled -> stringResource(Res.string.magpie_live_problem_canceled_text)
}

/** What is wrong at this moment ([problems], of [WRONG_NOW]), worst first, on the tab's one pane. */
@Composable
private fun LiveTrouble(reply: LiveReply, problems: List<LiveProblem>, drift: Long) {
    if (problems.isEmpty()) return
    MagpiePane(Modifier.padding(vertical = 4.dp)) {
        problems.forEachIndexed { i, problem ->
            if (i > 0) MagpieDivider(Modifier.padding(start = MagpieStateWords))
            val n = problem.count.toInt()
            val which = when (problem.kind) {
                LiveProblemKind.Loop -> reply.loops.chats.firstOrNull()?.let { stringResource(Res.string.magpie_live_quoted, liveChatName(it.title, it.chat)) }.orEmpty()
                LiveProblemKind.Slow -> liveSlowModel(reply, drift)
                else -> ""
            }
            MagpieState(
                when (problem.kind) {
                    LiveProblemKind.Loop -> pluralStringResource(Res.plurals.magpie_live_problem_loop, n, n)
                    LiveProblemKind.Limit -> stringResource(Res.string.magpie_live_problem_limit)
                    LiveProblemKind.Queue -> pluralStringResource(Res.plurals.magpie_live_problem_queue, n, n)
                    else -> pluralStringResource(Res.plurals.magpie_live_problem_slow, n, n)
                },
                line = listOf(which, problemText(problem.kind, reply.loops.windowMin)).filter { it.isNotBlank() }.joinToString("\n"),
                tone = if (problem.bad) MagpieTone.Bad else MagpieTone.Warn,
            )
        }
    }
}

// ── the requests ────────────────────────────────────────────────────────────────────────────

/** The requests under way, the longest running first, with the switch that lists the other apps' among them. */
@Composable
private fun LiveUnderWay(reply: LiveReply, drift: Long, controls: MagpieLiveControls, onControls: (MagpieLiveControls) -> Unit) {
    var all by remember { mutableStateOf(false) }
    val mine = reply.hermes.inflight
    val others = reply.others.inflight
    val listed = if (controls.others) (mine + others).sortedByDescending { it.elapsedMs } else mine
    val shown = if (all) listed else listed.take(LISTED)
    MagpieCard(title = if (listed.isEmpty()) null else stringResource(Res.string.moon_magpiea_live_longest)) {
        if (listed.isNotEmpty()) {
            Column {
                shown.forEachIndexed { i, item ->
                    RequestRow(
                        item,
                        drift,
                        other = controls.others && item.match.isBlank(),
                        // A chat's speed is told once.
                        same = item.chat.isNotBlank() && item.speed != null && shown.take(i).any { it.chat == item.chat },
                    )
                }
            }
        } else if (controls.others) {
            MagpieEmpty(stringResource(Res.string.magpie_live_nothing_gateway))
        }
        if (listed.size > LISTED) {
            MagpieLink(
                if (all) stringResource(Res.string.magpie_live_show_longest, LISTED) else stringResource(Res.string.magpie_live_show_all, listed.size),
                { all = !all },
            )
        }
        Column(Modifier.magpieReach()) {
            SwitchRow(
                stringResource(Res.string.magpie_live_show_others),
                if (controls.others || others.isEmpty()) null else pluralStringResource(Res.plurals.moon_magpiea_live_others, others.size, others.size),
                controls.others,
                { onControls(controls.copy(others = it)) },
            )
        }
        reply.filter?.how?.takeIf { it.isNotBlank() }?.let { MagpieQuiet(it) }
    }
}

/**
 * One request under way: a moon that waxes as it comes along, the model asked, how long it has run, and in words what it is
 * at and who serves it. Its chat's speed stands under the time, once for each chat ([same]: told above). An [other] app's
 * request steps back and starts with whose it is.
 */
@Composable
private fun RequestRow(item: LiveRequest, drift: Long, other: Boolean, same: Boolean) {
    val ms = item.elapsedMs + drift
    val facts = listOfNotNull(
        if (other) item.agent.takeIf { it.isNotBlank() } else null,
        livePhaseName(item.phase),
        magpieAccountName(item.providerName, item.account).takeIf { it.isNotBlank() },
        if (item.attempt > 1) stringResource(Res.string.moon_magpiea_live_try, item.attempt) else null,
        if (item.fallback) stringResource(Res.string.moon_magpiea_live_fallback) else null,
        if (item.phase == "thinking" && ms > LIVE_LONG_WAIT_MS) stringResource(Res.string.moon_magpiea_live_slow) else null,
        item.ttftMs?.let { stringResource(Res.string.magpie_live_first_word, liveSeconds(it.toDouble())) },
        if (same) stringResource(Res.string.moon_magpiea_live_same_chat) else null,
    )
    val first = with(LocalDensity.current) { lunaRowWords.lineHeight.toDp() }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
        Box(Modifier.width(MagpieStateWords).height(first), contentAlignment = Alignment.CenterStart) {
            PhaseMark(livePhaseLit(item.phase), tone = if (other) PhaseTone.Quiet else PhaseTone.Working)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                item.model.ifBlank { stringResource(Res.string.magpie_live_no_model) },
                style = lunaRowWords,
                color = Theme[colors][if (other) textSecondary else text],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(facts.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][if (other) textTertiary else textSecondary])
        }
        Column(Modifier.padding(start = 14.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                liveElapsed(ms),
                style = lunaRowWords.copy(fontWeight = FontWeight.Normal).magpieFigures(),
                color = Theme[colors][if (other) textSecondary else text],
                maxLines = 1,
            )
            if (!same) RequestSpeed(item)
        }
    }
}

/** How fast a request's chat writes, over a thin line of its last two minutes; brighter while it is writing. */
@Composable
private fun RequestSpeed(item: LiveRequest) {
    val speed = item.speed
    val rated = speed != null && speed.rated
    if (!rated && item.phase != "answering") return
    val live = speed?.live == true
    Text(
        if (speed != null && rated) liveTps(if (live) speed.now else speed.avg) else stringResource(Res.string.magpie_live_measuring),
        style = Theme[typography][caption].magpieFigures(),
        color = Theme[colors][if (live) textSecondary else textTertiary],
        maxLines = 1,
    )
    val curve = speed?.curve.orEmpty().map { it ?: 0.0 }
    if (rated && curve.size > 1) {
        MagpieSparkline(curve, Modifier.width(52.dp), color = Theme[colors][if (live) accent else textMuted], height = 16.dp)
    }
}

/** The requests that were under way here and have ended, as the ledger they sink into; nothing while none has. */
@Composable
private fun LiveEnded(done: List<LiveDone>, nowMs: Long) {
    if (done.isEmpty()) return
    MagpieCard(title = stringResource(Res.string.moon_magpiea_live_done), subtitle = stringResource(Res.string.moon_magpiea_live_done_detail)) {
        Column {
            done.forEach { ended ->
                val request = ended.request
                LedgerRow(
                    time = ledgerTime(ended.at / 1000.0, nowMs),
                    title = request.model.ifBlank { stringResource(Res.string.magpie_live_a_request) },
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                    detail = listOf(magpieAccountName(request.providerName, request.account), stringResource(Res.string.moon_magpiea_live_ran, liveElapsed(ended.ms)))
                        .filter { it.isNotBlank() }.joinToString(", "),
                    detailLines = 2,
                    gutter = 0.dp,
                )
            }
        }
    }
}

// ── the last ten minutes ────────────────────────────────────────────────────────────────────

/** How many requests were under way over the last ten minutes: Hermes's as the lit line, the whole gateway's quieter behind it. */
@Composable
private fun LiveTenMinutes(points: List<LiveSample>, nowMs: Long) {
    val last = points.lastOrNull()?.at
    // An old reading shows its own ten minutes.
    val end = if (last != null && nowMs - last > 90_000) last else nowMs
    val inSpan = points.filter { it.at >= end - LIVE_ROLL_MS && it.at <= end }
    val mine = inSpan.map { it.hermes }
    MagpieCard(
        title = stringResource(Res.string.magpie_live_rolling),
        subtitle = if (mine.size > 1) stringResource(Res.string.moon_magpiea_live_peak, mine.max(), magpieFixed(mine.average(), 1)) else null,
    ) {
        if (mine.size > 1) {
            MagpiePlot {
                TwoLines(liveRollingSlots(inSpan, end))
                MagpieAxis(listOf(stringResource(Res.string.magpie_live_ten_min_ago), stringResource(Res.string.magpie_now)))
            }
            TrafficLegendRow {
                MagpieLegend(Theme[colors][accent], stringResource(Res.string.magpie_live_hermes))
                MagpieLegend(
                    Theme[colors][textMuted],
                    stringResource(Res.string.magpie_live_whole_gateway),
                    value = stringResource(Res.string.moon_magpiea_at_most, magpieCount(inSpan.maxOf { it.gateway })),
                )
            }
        } else {
            MagpieEmpty(stringResource(Res.string.magpie_live_collecting))
        }
    }
}

/** Two thin lines over one ground: each slot's Hermes and gateway count, broken where nothing was read. */
@Composable
private fun TwoLines(slots: List<Pair<Int, Int>?>) {
    val lit = Theme[colors][accent]
    val quiet = Theme[colors][textMuted]
    val ground = Theme[colors][stroke]
    val peak = slots.filterNotNull().maxOfOrNull { maxOf(it.first, it.second) }?.coerceAtLeast(1) ?: 1
    Canvas(Modifier.fillMaxWidth().height(76.dp)) {
        val step = size.width / (slots.size - 1).coerceAtLeast(1)
        val air = 3.dp.toPx()
        fun y(count: Int) = size.height - air - count.toFloat() / peak * (size.height - air * 2)
        drawLine(ground, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        // The gateway's first, so that Hermes's lies over it.
        for (hermes in listOf(false, true)) {
            val ink = if (hermes) lit else quiet
            val path = Path()
            var open = false
            slots.forEachIndexed { i, slot ->
                if (slot == null) {
                    open = false
                    return@forEachIndexed
                }
                val at = Offset(i * step, y(if (hermes) slot.first else slot.second))
                if (open) path.lineTo(at.x, at.y) else path.moveTo(at.x, at.y)
                // A lone reading between two gaps is a dot.
                if (!open && slots.getOrNull(i + 1) == null) drawCircle(ink, 1.5.dp.toPx(), at)
                open = true
            }
            drawPath(path, ink, style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// ── chats and accounts ──────────────────────────────────────────────────────────────────────

@Composable
private fun LiveChats(reply: LiveReply, now: Instant) {
    val lines = remember(reply) { liveChatLines(reply.chats, reply.loops.chats) }
    MagpieCard(title = stringResource(Res.string.magpie_live_chats), subtitle = stringResource(Res.string.magpie_live_chats_detail)) {
        if (lines.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_live_chats_empty))
        } else {
            Column { lines.forEach { ChatRow(it, now) } }
        }
    }
}

/** A chat as its world, with what it is at under its name and its average speed at the end; a loop is told under that. */
@Composable
private fun ChatRow(line: LiveChatLine, now: Instant) {
    val chat = line.chat
    val loop = line.loop
    val id = chat?.chat ?: loop?.chat.orEmpty()
    val name = liveChatName(chat?.title.orEmpty().ifBlank { loop?.title.orEmpty() }, id)
    val speed = chat?.avgTps ?: 0.0
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        World(
            id.ifBlank { name },
            size = 42.dp,
            mark = when {
                loop != null || chat?.looping == true -> WorldMark(1f, PhaseTone.NeedsYou)
                chat != null && chat.inFlight > 0 -> WorldMark(0.5f, PhaseTone.Working)
                else -> null
            },
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(name, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (chat != null) {
                val state = if (chat.inFlight > 0) {
                    stringResource(Res.string.magpie_live_chat_in_flight, chat.inFlight)
                } else {
                    stringResource(
                        when (chat.state) {
                            "working" -> Res.string.magpie_live_chat_working
                            "tool" -> Res.string.magpie_live_chat_tool
                            "between" -> Res.string.magpie_live_chat_between
                            else -> Res.string.magpie_live_chat_idle
                        },
                    )
                }
                val requests = pluralStringResource(Res.plurals.magpie_live_chat_requests, chat.requests, chat.requests)
                MagpieQuiet(listOfNotNull(state, requests, chat.last?.let { magpieAgo(it, now) }).joinToString(", ").replaceFirstChar { it.uppercase() })
            }
            if (loop != null || chat?.looping == true) {
                val facts = listOfNotNull(
                    loop?.loops?.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.magpie_live_replies_stopped, it, it) },
                    loop?.caught?.takeIf { it > 0 }?.let { stringResource(Res.string.magpie_live_caught, it) },
                    loop?.model?.takeIf { it.isNotBlank() },
                    loop?.last?.let { magpieAgo(it, now) },
                )
                Text(
                    if (facts.isEmpty()) stringResource(Res.string.magpie_live_kind_loop) else stringResource(Res.string.magpie_live_looping_chat, facts.joinToString(", ")),
                    style = Theme[typography][bodySmall],
                    color = MagpieTone.Bad.color(),
                )
                loop?.text?.takeIf { it.isNotBlank() }?.let { MagpieQuiet(it) }
            }
        }
        if (speed > 0) {
            Text(
                liveTps(speed),
                style = Theme[typography][bodySmall].copy(lineHeight = lunaRowWords.lineHeight).magpieFigures(),
                color = Theme[colors][textSecondary],
                maxLines = 1,
            )
        }
    }
}

/** The accounts every app's requests go to at this moment: how much of each is taken, and who waits for it. */
@Composable
private fun LiveAccounts(lanes: List<LiveLane>) {
    MagpieCard(title = stringResource(Res.string.moon_magpiea_live_accounts), subtitle = stringResource(Res.string.moon_magpiea_live_accounts_detail)) {
        if (lanes.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_live_lanes_empty))
        } else {
            // One without a limit is measured against the busiest.
            val most = lanes.maxOf { it.busy }.coerceAtLeast(1)
            Column {
                lanes.forEach { lane ->
                    val limit = lane.limit
                    MagpieShareRow(
                        magpieAccountName(lane.providerName, lane.account).ifBlank { stringResource(Res.string.magpie_live_account) },
                        if (limit != null) stringResource(Res.string.moon_magpiea_live_busy_of, lane.busy, limit) else stringResource(Res.string.magpie_live_lane_busy, lane.busy),
                        lane.busy.toDouble() / (limit?.takeIf { it > 0 } ?: most),
                        detail = if (lane.waiting > 0) stringResource(Res.string.magpie_live_lane_waiting, lane.waiting) else null,
                        tone = if (lane.waiting > 0) MagpieTone.Warn else MagpieTone.Neutral,
                    )
                }
            }
        }
    }
}

/** The gateway as a whole: every app's requests, the queue, whether Hermes's key is held back, the tool calls running. */
@Composable
private fun LiveGatewayPart(reply: LiveReply) {
    val gateway = reply.gateway
    val limit = reply.limit
    val waiting = gateway.waiting
    MagpieCard(title = stringResource(Res.string.magpie_live_whole_gateway)) {
        Column {
            MagpieKeyValue(stringResource(Res.string.magpie_live_in_flight), magpieCount(gateway.inflight))
            MagpieKeyValue(
                stringResource(Res.string.magpie_live_queue),
                when {
                    waiting == null -> "—"
                    waiting > 0 -> stringResource(Res.string.magpie_live_lane_waiting, waiting)
                    else -> stringResource(Res.string.magpie_live_queue_empty)
                },
                tone = if ((waiting ?: 0) > 0) MagpieTone.Warn else MagpieTone.Neutral,
            )
            val key = if (limit.keyName.isNotBlank()) stringResource(Res.string.magpie_live_key, limit.keyName) else stringResource(Res.string.magpie_live_hermes_key)
            MagpieKeyValue(
                stringResource(Res.string.magpie_live_rate_limit),
                when {
                    !limit.known -> "—"
                    limit.limited -> stringResource(Res.string.magpie_live_limited) + ", " + key
                    else -> stringResource(Res.string.magpie_live_ok) + ", " + key
                },
                tone = if (limit.limited) MagpieTone.Bad else MagpieTone.Neutral,
            )
            MagpieKeyValue(stringResource(Res.string.magpie_live_tools_sub).replaceFirstChar { it.uppercase() }, magpieCount(gateway.tools))
        }
    }
}

// ── tables of two sides ─────────────────────────────────────────────────────────────────────

/**
 * One side's figure in a table of two: whose it is ([who]), how many, and what [share] of all its requests that is. A count of
 * nothing steps back beside those that count something.
 */
private fun side(who: String, count: Long?, share: String? = null, tone: MagpieTone = MagpieTone.Neutral) =
    MagpieCell(who, magpieCount(count), share, tone, faint = (count ?: 0L) == 0L)

// ── the last hour ───────────────────────────────────────────────────────────────────────────

/** The last hour in figures, Hermes's beside the whole gateway's; what met Hermes says what that means. */
@Composable
private fun LiveHour(reply: LiveReply, onTab: (MagpieTab) -> Unit) {
    val hour = reply.hour
    val me = hour.hermes
    val everyone = hour.gateway
    val window = reply.loops.windowMin
    val mine = stringResource(Res.string.magpie_live_hermes)
    val theirs = stringResource(Res.string.magpie_live_whole_gateway)
    val since = overviewEpochMs(hour.since)
    MagpieCard(
        title = stringResource(Res.string.magpie_live_hour),
        subtitle = since?.let { stringResource(Res.string.moon_magpiea_live_since, liveClockTime(it)) },
    ) {
        Column {
            MagpieTableHead(listOf(mine to null, theirs to null))
            MagpieTableRow(stringResource(Res.string.magpie_live_hour_requests), listOf(side(mine, me.calls), side(theirs, everyone.calls)))
            MagpieTableRow(
                stringResource(Res.string.magpie_live_hour_retried),
                listOf(side(mine, me.retried), side(theirs, everyone.retried)),
                words = if (me.retried > 0) problemText(LiveProblemKind.Retries, window) else null,
            )
            MagpieTableRow(
                stringResource(Res.string.magpie_live_hour_handed_on),
                // Only counted for Hermes.
                listOf(side(mine, me.handedOn), side(theirs, null)),
                words = if (me.handedOn > 0 && me.retried == 0L) problemText(LiveProblemKind.Retries, window) else null,
            )
            MagpieTableRow(
                stringResource(Res.string.magpie_live_hour_failed),
                listOf(side(mine, me.errors, tone = MagpieTone.Bad), side(theirs, everyone.errors)),
                words = if (me.errors > 0) problemText(LiveProblemKind.Errors, window) else null,
            )
            MagpieTableRow(
                stringResource(Res.string.magpie_live_hour_canceled),
                listOf(side(mine, me.canceled), side(theirs, everyone.canceled)),
                words = if (me.canceled > 0) problemText(LiveProblemKind.Canceled, window) else null,
            )
            MagpieTableRow(
                stringResource(Res.string.magpie_live_hour_loops),
                listOf(side(mine, me.loops, tone = MagpieTone.Bad), side(theirs, everyone.loops)),
                // A loop of this moment is told at the head of the page.
                words = if (me.loops > 0 && !reply.loops.now) problemText(LiveProblemKind.LoopsEarlier, window) else null,
            )
        }
        if (!hour.complete) MagpieQuiet(stringResource(Res.string.magpie_live_hour_partial, hour.rowsRead))
        if (me.errors > 0) MagpieLink(stringResource(Res.string.magpie_live_see_requests), { onTab(MagpieTab.Requests) })
    }
}

/** Every request of Hermes's that met trouble in the last hour, as a ledger; the same trouble again and again is one line. */
@Composable
private fun LiveWentWrong(recent: List<LiveEvent>, nowMs: Long) {
    val groups = remember(recent) { liveGroupEvents(recent) }
    MagpieCard(title = stringResource(Res.string.magpie_live_went_wrong)) {
        if (groups.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_live_went_wrong_none), tone = MagpieTone.Good)
        } else {
            Column { groups.forEach { EventRow(it, nowMs) } }
        }
    }
}

/** One of them: when it last happened, the model, and in words what happened. Only what left Hermes without its answer has a mark. */
@Composable
private fun EventRow(group: LiveEventGroup, nowMs: Long) {
    val e = group.event
    val kind = stringResource(
        when (e.kind) {
            "loop" -> Res.string.magpie_live_kind_loop
            "canceled" -> Res.string.magpie_live_kind_canceled
            "handed_on" -> Res.string.magpie_live_kind_handed_on
            "retried" -> Res.string.magpie_live_kind_retried
            else -> Res.string.magpie_live_kind_error
        },
    )
    val lost = e.kind !in setOf("canceled", "handed_on", "retried")
    LedgerRow(
        time = ledgerTime(overviewEpochMs(e.t)?.let { it / 1000.0 }, nowMs),
        title = e.model.ifBlank { stringResource(Res.string.magpie_live_a_request) },
        modifier = Modifier.semantics(mergeDescendants = true) {},
        detail = listOfNotNull(
            kind,
            e.providerName.takeIf { it.isNotBlank() },
            e.text.takeIf { it.isNotBlank() },
            e.tries.takeIf { it > 1 }?.let { stringResource(Res.string.magpie_live_tries, it) },
            e.status?.takeIf { it != 200 }?.let { stringResource(Res.string.magpie_live_status, it) },
            e.ms.takeIf { it > 0 }?.let { liveSeconds(it.toDouble()) },
            group.times.takeIf { it > 1 }?.let { pluralStringResource(Res.plurals.moon_magpiea_times, it, it) },
        ).joinToString(", "),
        detailLines = 4,
        gutter = 0.dp,
        mark = if (lost) ({ MagpieDot(MagpieTone.Bad) }) else null,
    )
}

// ── health ──────────────────────────────────────────────────────────────────────────────────

@Composable
private fun healthColor(kind: LiveHealthKind): Color = when (kind) {
    LiveHealthKind.Errors -> Theme[colors][danger]
    LiveHealthKind.Retried -> magpieSeriesColor(5)
    LiveHealthKind.Canceled -> magpieSeriesColor(7)
    LiveHealthKind.Loops -> magpieSeriesColor(4)
}

@Composable
private fun healthName(kind: LiveHealthKind): String = stringResource(
    when (kind) {
        LiveHealthKind.Errors -> Res.string.magpie_live_health_failed
        LiveHealthKind.Retried -> Res.string.magpie_live_health_retried
        LiveHealthKind.Canceled -> Res.string.magpie_live_health_canceled
        LiveHealthKind.Loops -> Res.string.magpie_live_health_loops
    },
)

@Composable
private fun healthText(kind: LiveHealthKind): String = stringResource(
    when (kind) {
        LiveHealthKind.Errors -> Res.string.magpie_live_health_failed_text
        LiveHealthKind.Retried -> Res.string.magpie_live_health_retried_text
        LiveHealthKind.Canceled -> Res.string.magpie_live_health_canceled_text
        LiveHealthKind.Loops -> Res.string.magpie_live_health_loops_text
    },
)

/** How the last day, week or month went, for Hermes or the whole gateway. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveHealth(
    health: LiveHealthReply?,
    controls: MagpieLiveControls,
    onControls: (MagpieLiveControls) -> Unit,
    notes: List<String>,
    error: String?,
    wide: Boolean,
) {
    val days = controls.days
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MagpieSectionTitle(stringResource(Res.string.magpie_live_health))
        MagpieQuiet(stringResource(if (days == 1) Res.string.moon_magpiea_live_health_hours else Res.string.moon_magpiea_live_health_days))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(magpieChipRows)) {
        MagpieChoices(listOf(false, true), controls.wholeGateway, { onControls(controls.copy(wholeGateway = it)) }, {
            stringResource(if (it) Res.string.magpie_live_whole_gateway else Res.string.magpie_live_hermes)
        })
        MagpieChoices(HEALTH_DAYS, days, { onControls(controls.copy(days = it)) }, {
            if (it == 1) stringResource(Res.string.magpie_live_range_day) else stringResource(Res.string.magpie_live_range_days, it)
        })
    }
    val block = health?.let { if (controls.wholeGateway) it.gateway else it.hermes }
    when {
        health == null && error != null -> MagpieNotice(error, MagpieTone.Bad)
        health == null -> MagpieSkeleton(cards = 1)
        block == null -> MagpieEmpty(notes.joinToString("\n").ifBlank { stringResource(Res.string.magpie_live_health_none_data) })
        else -> {
            MagpieNotes(notes)
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
                    Column(Modifier.weight(1.6f)) { HealthTable(health, block, controls.wholeGateway) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                        HealthDays(block, days)
                        HealthApps(health.apps, block)
                    }
                }
            } else {
                HealthTable(health, block, controls.wholeGateway)
                HealthDays(block, days)
                HealthApps(health.apps, block)
            }
        }
    }
}

/** The four kinds of trouble, each with what it is, how often it came and what share of the requests that was, for both sides. */
@Composable
private fun HealthTable(health: LiveHealthReply, block: LiveHealthBlock, wholeGateway: Boolean) {
    val other = if (wholeGateway) health.hermes else health.gateway
    val hermes = stringResource(Res.string.magpie_live_hermes)
    val gateway = stringResource(Res.string.magpie_live_whole_gateway)
    val mine = if (wholeGateway) gateway else hermes
    val theirs = if (wholeGateway) hermes else gateway
    Column {
        MagpieTableHead(
            listOfNotNull(
                mine to stringResource(Res.string.magpie_live_of, magpieCount(block.calls)),
                other?.let { theirs to stringResource(Res.string.magpie_live_of, magpieCount(it.calls)) },
            ),
        )
        LiveHealthKind.entries.forEach { kind ->
            val rate = block.rate(kind) ?: 0.0
            val tone = when {
                kind == LiveHealthKind.Loops -> MagpieTone.Bad
                kind == LiveHealthKind.Errors && rate >= 0.05 -> MagpieTone.Bad
                kind == LiveHealthKind.Errors && rate >= 0.01 -> MagpieTone.Warn
                else -> MagpieTone.Neutral
            }
            MagpieTableRow(
                healthName(kind),
                listOfNotNull(
                    side(mine, block.count(kind), livePercent(block.rate(kind)), tone),
                    other?.let { side(theirs, it.count(kind), livePercent(it.rate(kind))) },
                ),
                words = healthText(kind),
                mark = healthColor(kind),
            )
        }
    }
}

/** When the trouble came, by day or by hour, in the colours of the table; nothing while it all came at once. */
@Composable
private fun HealthDays(block: LiveHealthBlock, days: Int) {
    if (block.series.count { it.problems > 0 } <= 1) return
    MagpieCard(title = stringResource(if (days == 1) Res.string.magpie_live_by_hour else Res.string.magpie_live_by_day)) {
        MagpiePlot {
            MagpieStackedBars(
                block.series.map { p -> listOf(p.errors, p.retried, p.canceled, p.loops).map { it.toDouble() } },
                LiveHealthKind.entries.map { healthColor(it) },
                height = 88.dp,
            )
            MagpieAxis(listOf(block.series.first().label, block.series.last().label))
        }
    }
}

@Composable
private fun HealthApps(apps: List<LiveHealthApp>, block: LiveHealthBlock) {
    val troubled = block.series.filter { it.problems > 0 }
    MagpieCard(
        title = stringResource(Res.string.magpie_live_apps),
        subtitle = when (troubled.size) {
            0 -> stringResource(Res.string.magpie_live_health_clean)
            1 -> stringResource(Res.string.magpie_live_health_one_day, troubled.first().label)
            else -> stringResource(Res.string.magpie_live_apps_detail)
        },
    ) {
        if (apps.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_live_apps_empty), tone = MagpieTone.Good)
        } else {
            Column { apps.forEach { HealthApp(it) } }
        }
    }
}

@Composable
private fun HealthApp(app: LiveHealthApp) {
    val facts = listOfNotNull(
        app.loops.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.magpie_live_loops, it.toInt(), it.toInt()) },
        app.errors.takeIf { it > 0 }?.let { stringResource(Res.string.magpie_live_n_failed, magpieCount(it)) },
        app.retried.takeIf { it > 0 }?.let { stringResource(Res.string.magpie_live_n_retried, magpieCount(it)) },
        app.canceled.takeIf { it > 0 }?.let { stringResource(Res.string.magpie_live_n_canceled, magpieCount(it)) },
    )
    val failing = if (app.calls > 0) app.errors.toDouble() / app.calls else 0.0
    MagpieRow(
        app.name.ifBlank { app.id },
        detail = facts.joinToString(", ").ifBlank { null },
        value = if (failing >= 0.05) stringResource(Res.string.magpie_live_pct_failed, livePercent(failing)) else null,
        valueDetail = stringResource(Res.string.magpie_live_of, magpieCount(app.calls)),
        tone = if (failing >= 0.05) MagpieTone.Bad else MagpieTone.Neutral,
    )
}

// ── how it is read ──────────────────────────────────────────────────────────────────────────

/** How often the page reads, when it last did, and the way to have it read at once. */
@Composable
private fun LiveReads(fetchedAt: String?, controls: MagpieLiveControls, onControls: (MagpieLiveControls) -> Unit, onRefresh: () -> Unit) {
    MagpieCard(
        title = stringResource(Res.string.moon_magpiea_live_reads),
        subtitle = fetchedAt?.let { stringResource(Res.string.magpie_updated, magpieAgo(it)) },
        trailing = { MagpieLink(stringResource(Res.string.magpie_live_refresh), onRefresh) },
    ) {
        MagpieChoices(POLLS, controls.poll, { onControls(controls.copy(poll = it)) }, { stringResource(Res.string.magpie_live_every, it) })
    }
}
