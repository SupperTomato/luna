package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.TRAFFIC_OTHER
import dev.hermeskotlin.core.magpie.TrafficDay
import dev.hermeskotlin.core.magpie.TrafficHeatReply
import dev.hermeskotlin.core.magpie.TrafficMetric
import dev.hermeskotlin.core.magpie.TrafficReply
import dev.hermeskotlin.core.magpie.TrafficSavings
import dev.hermeskotlin.core.magpie.TrafficStack
import dev.hermeskotlin.core.magpie.TrafficStacks
import dev.hermeskotlin.core.magpie.TrafficSummary
import dev.hermeskotlin.core.magpie.TrafficTotals
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.trafficChange
import dev.hermeskotlin.core.magpie.trafficHeatSummary
import dev.hermeskotlin.core.magpie.trafficRunning
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.MenuSeparator
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.icons.Calendar
import dev.hermeskotlin.designsystem.icons.ChartColumn
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Cpu
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Layers
import dev.hermeskotlin.designsystem.icons.Minus
import dev.hermeskotlin.designsystem.icons.Server
import dev.hermeskotlin.designsystem.icons.TrendingUp
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

private val PERIODS = listOf(7, 14, 30)
private val HEAT_PERIODS = listOf(7, 30)

/** With so few days of traffic, or fewer, each is a row with all its numbers rather than a bar in an empty chart. */
private const val FEW_DAYS = 3

/** What a day's bar is made of: nothing but its height, the models that answered, or their providers. */
private enum class TrafficSplit { Total, Model, Provider }

/** The Traffic tab: a period against the one before, day by day, who carried it, its tokens and the hours it comes at. */
@Composable
internal fun MagpieTrafficTab() {
    var days by rememberSaveable { mutableStateOf(30) }
    var heatDays by rememberSaveable { mutableStateOf(30) }
    val load = trafficKeep(rememberMagpie("usage-traffic", mapOf("days" to "$days")) { it.decodeMagpie<TrafficReply>() })
    val heat = trafficKeep(rememberMagpie("usage-heatmap", mapOf("days" to "$heatDays")) { it.decodeMagpie<TrafficHeatReply>() })
    // The daily split by model or provider comes with the page's summary, as on the desktop.
    val summary = rememberMagpie("summary") { it.decodeMagpie<TrafficSummary>() }
    MagpieLoaded(load, Modifier.fillMaxSize()) { reply ->
        MagpieTrafficView(
            reply,
            days = days,
            onDays = { days = it },
            heat = heat.value,
            heatDays = heatDays,
            onHeatDays = { heatDays = it },
            heatError = heat.error,
            onHeatRetry = heat.retry,
            stacks = summary.value?.hermes?.stack,
            notes = load.notes,
            fetchedAt = load.fetchedAt,
        )
    }
}

/**
 * [load] with its last value kept while a new query is read (a period just picked), so the tab doesn't fall back
 * to a skeleton for every change.
 */
@Composable
internal fun <T : Any> trafficKeep(load: MagpieLoad<T>): MagpieLoad<T> {
    val kept = remember { arrayOfNulls<Any>(1) }
    if (load.value != null) kept[0] = load.value
    @Suppress("UNCHECKED_CAST")
    val last = kept[0] as T?
    return if (load.value == null && load.error == null && last != null) load.copy(value = last) else load
}

/**
 * The Traffic tab drawn from its replies (the hours' and the summary's split may be missing). It counts one thing at a
 * time, requests, tokens or cost, and its figure, its chart, who carried it and the hours all speak of that one.
 */
@Composable
internal fun MagpieTrafficView(
    reply: TrafficReply,
    days: Int = reply.days,
    onDays: (Int) -> Unit = {},
    heat: TrafficHeatReply? = null,
    heatDays: Int = 30,
    onHeatDays: (Int) -> Unit = {},
    heatError: String? = null,
    onHeatRetry: () -> Unit = {},
    stacks: TrafficStacks? = null,
    notes: List<String> = emptyList(),
    fetchedAt: String? = null,
) {
    var metric by rememberSaveable { mutableStateOf(TrafficMetric.Requests) }
    var split by rememberSaveable { mutableStateOf(TrafficSplit.Total) }
    var byProvider by rememberSaveable { mutableStateOf(false) }
    val splits = TrafficSplit.entries.filter { stacks.of(it) != null }
    val stack = stacks.of(split)
    val other = trafficOtherColor()
    val inks = stack?.keys?.mapIndexed { i, key -> key.id to if (key.id == TRAFFIC_OTHER) other else magpieSeriesColor(i) }.orEmpty().toMap()
    val lead: @Composable () -> Unit = {
        TrafficLead(
            reply, metric, { metric = it }, stack, inks, splits, split,
            onSplit = {
                split = it
                // Who carried it is then told of the same, in the chart's colours.
                if (it != TrafficSplit.Total) byProvider = it == TrafficSplit.Provider
            },
        )
    }
    val who: @Composable () -> Unit = {
        val listed = if (byProvider) TrafficSplit.Provider else TrafficSplit.Model
        TrafficWho(reply, metric, byProvider, { byProvider = it }, if (split == listed) inks else emptyMap())
    }
    val hours: @Composable () -> Unit = { TrafficHours(heat, heatDays, onHeatDays, heatError, onHeatRetry, metric) }
    // A period without a request has nobody who carried it and no tokens to tell of.
    val any = reply.current.totals.calls > 0
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 792.dp
        MagpieTabScroll {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MagpieChoices(PERIODS, days, onDays, { stringResource(Res.string.magpie_traffic_days, it) })
                MagpieCovers(trafficRange(reply), fetchedAt)
            }
            MagpieNotes(notes)
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
                    Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                        lead()
                        TrafficNumbers(reply)
                        hours()
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                        if (any) {
                            who()
                            TrafficTokens(reply)
                        }
                    }
                }
            } else {
                lead()
                if (any) who()
                TrafficNumbers(reply)
                if (any) TrafficTokens(reply)
                hours()
            }
            TrafficFootnote(stringResource(Res.string.magpie_traffic_estimates))
        }
    }
}

/** The replies' days split as [split] asks; null for the whole, or when nothing says how they were. */
private fun TrafficStacks?.of(split: TrafficSplit): TrafficStack? = when (split) {
    TrafficSplit.Total -> null
    TrafficSplit.Model -> this?.model
    TrafficSplit.Provider -> this?.provider
}?.takeIf { it.keys.isNotEmpty() }

/** The days the tab covers, and those it compares them with. */
@Composable
private fun trafficRange(reply: TrafficReply): String {
    val now = reply.current.series
    val before = reply.previous.series
    return when {
        now.isEmpty() -> stringResource(Res.string.magpie_traffic_last_days, reply.days)
        before.isEmpty() -> stringResource(Res.string.magpie_traffic_range, now.first().words(), now.last().words())
        else -> stringResource(Res.string.magpie_traffic_range_against, now.first().words(), now.last().words(), before.first().words(), before.last().words())
    }
}

/** The day in the reader's own words, or as the reply names it where it gives no date. */
private fun TrafficDay.words(): String = magpieDay(time).takeIf { it != time } ?: label.ifBlank { time }

// ── what is counted ─────────────────────────────────────────────────────────────────────────

private fun TrafficMetric.format(value: Double): String = when (this) {
    TrafficMetric.Cost -> magpieUsd(value)
    else -> magpieCount(value.toLong())
}

private fun TrafficMetric.total(totals: TrafficTotals): Double = when (this) {
    TrafficMetric.Requests -> totals.calls.toDouble()
    TrafficMetric.Tokens -> totals.allTokens.toDouble()
    TrafficMetric.Cost -> totals.cost
}

@Composable
private fun TrafficMetric.label(): String = stringResource(
    when (this) {
        TrafficMetric.Requests -> Res.string.magpie_traffic_requests
        TrafficMetric.Tokens -> Res.string.magpie_traffic_tokens
        TrafficMetric.Cost -> Res.string.magpie_traffic_cost
    },
)

@Composable
private fun TrafficMetric.perDay(): String = stringResource(
    when (this) {
        TrafficMetric.Requests -> Res.string.magpie_traffic_requests_per_day
        TrafficMetric.Tokens -> Res.string.magpie_traffic_tokens_per_day
        TrafficMetric.Cost -> Res.string.magpie_traffic_cost_per_day
    },
)

@Composable
private fun TrafficMetric.inDays(days: Int): String = stringResource(
    when (this) {
        TrafficMetric.Requests -> Res.string.moon_magpiea_requests_days
        TrafficMetric.Tokens -> Res.string.moon_magpiea_traffic_tokens_days
        TrafficMetric.Cost -> Res.string.moon_magpiea_traffic_cost_days
    },
    days,
)

@Composable
private fun TrafficMetric.onDay(day: String): String = stringResource(
    when (this) {
        TrafficMetric.Requests -> Res.string.moon_magpiea_traffic_requests_on
        TrafficMetric.Tokens -> Res.string.moon_magpiea_traffic_tokens_on
        TrafficMetric.Cost -> Res.string.moon_magpiea_traffic_cost_on
    },
    day,
)

/** [value] with what it counts after it, for where it stands by itself in a sentence. */
@Composable
private fun TrafficMetric.counted(value: Double): String = when (this) {
    TrafficMetric.Requests -> stringResource(Res.string.magpie_traffic_n_requests, format(value))
    TrafficMetric.Tokens -> stringResource(Res.string.magpie_traffic_n_tokens, format(value))
    TrafficMetric.Cost -> format(value)
}

// ── the period and its days ─────────────────────────────────────────────────────────────────

/**
 * What went through in the period as the tab's one large figure, how it compares with the period before, and its days as the
 * tab's one chart. A tapped day takes the figure and the words under it over, until it is tapped again.
 */
@Composable
private fun TrafficLead(
    reply: TrafficReply,
    metric: TrafficMetric,
    onMetric: (TrafficMetric) -> Unit,
    stack: TrafficStack?,
    inks: Map<String, Color>,
    splits: List<TrafficSplit>,
    split: TrafficSplit,
    onSplit: (TrafficSplit) -> Unit,
) {
    var average by rememberSaveable { mutableStateOf(true) }
    var running by rememberSaveable { mutableStateOf(false) }
    var picked by remember(reply) { mutableStateOf<Int?>(null) }
    val series = reply.current.series
    val active = series.indices.filter { series[it].calls > 0 }
    val few = active.size <= FEW_DAYS
    val day = if (few) null else picked?.let { series.getOrNull(it) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LunaHermesStat(
                metric.format(if (day != null) metric.of(day) else metric.total(reply.current.totals)),
                if (day != null) metric.onDay(day.words()) else metric.inDays(reply.days),
                big = true,
            )
            MagpieQuiet(if (day != null) dayFacts(day, metric) else trafficCompared(reply, metric))
        }
        when {
            active.isEmpty() -> MagpieEmpty(stringResource(Res.string.magpie_traffic_no_traffic))
            few -> FewDays(series, active, metric, stack, inks)
            else -> DaysChart(series, active.size, metric, stack, inks, average, running, picked) { picked = it }
        }
        Column {
            MagpieChoices(TrafficMetric.entries, metric, onMetric, { it.label() })
            if (active.isNotEmpty() && (!few || splits.isNotEmpty())) {
                ChartMenu(
                    splits, split, onSplit,
                    average = average && !running,
                    onAverage = {
                        // A running total has no average to draw, so asking for one goes back to the days.
                        average = running || !average
                        running = false
                    },
                    running = running,
                    onRunning = { running = !running },
                    lines = !few,
                )
            }
        }
    }
}

/** How the period compares with the one before it, in a sentence. */
@Composable
private fun trafficCompared(reply: TrafficReply, metric: TrafficMetric): String {
    val change = trafficChange(metric.total(reply.current.totals), metric.total(reply.previous.totals))
    return when {
        !reply.comparable || change == null -> stringResource(Res.string.magpie_traffic_nothing_before, reply.days)
        abs(change) < 0.02 -> stringResource(Res.string.moon_magpiea_traffic_same, reply.days)
        change > 0 -> stringResource(Res.string.moon_magpiea_traffic_more, magpieChangeSize(change), reply.days)
        else -> stringResource(Res.string.moon_magpiea_traffic_less, magpieChangeSize(change), reply.days)
    }
}

/** What else is known of a day, beside the one thing the tab counts. */
@Composable
private fun dayFacts(day: TrafficDay, metric: TrafficMetric): String = listOfNotNull(
    if (metric == TrafficMetric.Requests) null else stringResource(Res.string.magpie_traffic_n_requests, magpieCount(day.calls)),
    if (metric == TrafficMetric.Tokens) null else stringResource(Res.string.magpie_traffic_n_tokens, magpieCount(day.tokens)),
    if (metric == TrafficMetric.Cost) null else magpieUsd(day.cost),
    if (day.errors > 0) stringResource(Res.string.magpie_traffic_failed, magpieCount(day.errors)) else null,
).joinToString(", ")

/** The days as slim bars, what their colours and the dashed line stand for, and what a tap on one does. */
@Composable
private fun DaysChart(
    series: List<TrafficDay>,
    active: Int,
    metric: TrafficMetric,
    stack: TrafficStack?,
    inks: Map<String, Color>,
    average: Boolean,
    running: Boolean,
    picked: Int?,
    onPick: (Int?) -> Unit,
) {
    val each = remember(series, metric) { series.map { metric.of(it) } }
    val parts = remember(series, metric, stack) { stack?.parts(metric, series.size) }
    val values = if (running) trafficRunning(each) else each
    val mean = if (average && !running) each.average() else null
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MagpieChart(
            values = values,
            name = { metric.format(values[it]) + ", " + series[it].words() },
            ends = listOf(series.first().words(), series.last().words()),
            description = metric.perDay(),
            selected = picked,
            onSelect = onPick,
            mean = mean,
            parts = if (running && parts != null) runningParts(parts) else parts,
            partColors = inks.values.toList(),
        )
        if (mean != null || parts != null) {
            TrafficLegendRow {
                if (stack != null && parts != null) {
                    SplitLegend(stack, if (picked != null) parts[picked] else summedParts(parts), inks, metric)
                }
                if (mean != null) AverageLegend(stringResource(Res.string.magpie_traffic_average_a_day, metric.format(mean)))
            }
        }
        MagpieQuiet(
            if (picked != null) stringResource(Res.string.moon_magpiea_traffic_day_back)
            else stringResource(Res.string.moon_magpiea_traffic_days_tap, active, series.size),
        )
    }
}

/** Each part of the days added up over them. */
private fun summedParts(parts: List<List<Double>>): List<Double> =
    List(parts.firstOrNull()?.size ?: 0) { part -> parts.sumOf { it[part] } }

/** Each part added up day by day, so the bars grow as their total does. */
private fun runningParts(parts: List<List<Double>>): List<List<Double>> {
    val runs = List(parts.firstOrNull()?.size ?: 0) { part -> trafficRunning(parts.map { it[part] }) }
    return parts.indices.map { day -> runs.map { it[day] } }
}

/** What each colour of a split stands for, with how much of [values] is its. */
@Composable
private fun SplitLegend(stack: TrafficStack, values: List<Double>, inks: Map<String, Color>, metric: TrafficMetric) {
    stack.keys.forEachIndexed { i, key ->
        val value = values.getOrElse(i) { 0.0 }
        if (value > 0) {
            MagpieLegend(
                inks[key.id] ?: trafficOtherColor(),
                if (key.id == TRAFFIC_OTHER) stringResource(Res.string.magpie_traffic_other) else key.label,
                value = metric.format(value),
            )
        }
    }
}

/** Where the chart's dashed line stands, in [words] after a bit of that line. */
@Composable
private fun AverageLegend(words: String) {
    val ink = Theme[colors][textMuted]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Canvas(Modifier.width(14.dp).height(1.dp)) {
            drawLine(ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = size.height, pathEffect = magpieDashes(4.dp, 3.dp))
        }
        Text(words, style = Theme[typography][caption].magpieFigures(), color = Theme[colors][textSecondary])
    }
}

/** The few days that had any traffic, each with all its numbers. */
@Composable
private fun FewDays(series: List<TrafficDay>, active: List<Int>, metric: TrafficMetric, stack: TrafficStack?, inks: Map<String, Color>) {
    val total = active.sumOf { metric.of(series[it]) }
    val parts = remember(series, metric, stack) { stack?.parts(metric, series.size) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MagpieQuiet(stringResource(Res.string.magpie_traffic_only_days, active.joinToString(", ") { series[it].words() }, series.size))
        active.forEach { at ->
            val day = series[at]
            val share = if (total > 0) metric.of(day) / total else 0.0
            MagpieShareRow(
                day.words(),
                metric.format(metric.of(day)),
                share.takeIf { parts == null },
                detail = listOf(magpiePercent(share), dayFacts(day, metric)).joinToString(", "),
            )
            if (parts != null) MagpieShareBar(parts[at], inks.values.toList())
        }
        if (stack != null && parts != null) TrafficLegendRow { SplitLegend(stack, summedParts(parts), inks, metric) }
    }
}

/** How the chart is drawn, behind one link so that it stays plain: what its bars are made of ([splits]) and, of many days, its [lines]. */
@Composable
private fun ChartMenu(
    splits: List<TrafficSplit>,
    split: TrafficSplit,
    onSplit: (TrafficSplit) -> Unit,
    average: Boolean,
    onAverage: () -> Unit,
    running: Boolean,
    onRunning: () -> Unit,
    lines: Boolean,
) {
    var open by remember { mutableStateOf(false) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        alignment = AnchorAlignment.Start,
        items = {
            if (splits.isNotEmpty()) {
                (listOf(TrafficSplit.Total) + splits).forEach { option ->
                    MenuChoice(
                        stringResource(
                            when (option) {
                                TrafficSplit.Total -> Res.string.magpie_traffic_split_total
                                TrafficSplit.Model -> Res.string.magpie_traffic_split_model
                                TrafficSplit.Provider -> Res.string.magpie_traffic_split_provider
                            },
                        ),
                        when (option) {
                            TrafficSplit.Total -> Glyphs.ChartColumn
                            TrafficSplit.Model -> Glyphs.Cpu
                            TrafficSplit.Provider -> Glyphs.Server
                        },
                        selected = option == split,
                        onClick = {
                            open = false
                            onSplit(option)
                        },
                    )
                }
            }
            if (splits.isNotEmpty() && lines) MenuSeparator()
            if (lines) {
                MenuChoice(
                    stringResource(Res.string.magpie_traffic_average),
                    Glyphs.Minus,
                    selected = average,
                    onClick = {
                        open = false
                        onAverage()
                    },
                )
                MenuChoice(
                    stringResource(Res.string.magpie_traffic_running),
                    Glyphs.TrendingUp,
                    selected = running,
                    onClick = {
                        open = false
                        onRunning()
                    },
                )
            }
        },
    ) { MagpieLink(stringResource(Res.string.moon_magpiea_traffic_drawn), { open = true }, icon = Glyphs.ChevronDown) }
}

// ── who carried it ──────────────────────────────────────────────────────────────────────────

/**
 * The models or the providers that carried the period, each a thin line as long as its share with a tick where that was in
 * the period before. The lines take the chart's colours ([inks]) while its bars are split the same way.
 */
@Composable
private fun TrafficWho(reply: TrafficReply, metric: TrafficMetric, byProvider: Boolean, onByProvider: (Boolean) -> Unit, inks: Map<String, Color>) {
    val rows = if (byProvider) reply.providers else reply.models
    val parts = remember(rows, metric) { trafficParts(rows, metric) }
    MagpieCard(
        title = stringResource(Res.string.magpie_traffic_who),
        subtitle = stringResource(if (byProvider) Res.string.magpie_traffic_who_hint_providers else Res.string.magpie_traffic_who_hint_models, reply.days),
        trailing = {
            MagpiePick(
                listOf(false, true), byProvider, onByProvider,
                { stringResource(if (it) Res.string.magpie_traffic_providers else Res.string.magpie_traffic_models) },
                Glyphs.Layers,
            )
        },
    ) {
        if (parts.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_traffic_no_traffic))
        } else {
            Column {
                parts.forEach { part ->
                    val change = part.change
                    MagpieShareRow(
                        if (part.other) stringResource(Res.string.magpie_traffic_other) else part.label,
                        metric.format(part.now),
                        part.share,
                        detail = listOfNotNull(
                            trafficRate(part.share),
                            when {
                                part.isNew -> stringResource(Res.string.magpie_traffic_new)
                                change != null -> magpieChange(change)
                                else -> null
                            },
                        ).joinToString(", "),
                        color = if (inks.isEmpty()) Theme[colors][accent] else inks[part.id] ?: trafficOtherColor(),
                        mark = part.shareBefore,
                    )
                }
            }
            if (parts.any { it.shareBefore != null }) MagpieQuiet(stringResource(Res.string.moon_magpiea_traffic_tick))
        }
    }
}

// ── in numbers ──────────────────────────────────────────────────────────────────────────────

/** An error rate from here on is worth a colour when it rises; under it, one failure more already looks like a jump. */
private const val ERRORS_MATTER = 0.01

/** The period's six numbers beside what they were before, each with how much it changed and what it comes to. */
@Composable
private fun TrafficNumbers(reply: TrafficReply) {
    val now = reply.current.totals
    val calls = now.calls.takeIf { it > 0 }
    if (calls == null && !reply.comparable) return
    val aDay = now.calls.toDouble() / reply.days.coerceAtLeast(1)
    val errors = trafficChange(now.errorRate, reply.previous.totals.errorRate)
    MagpieCard(title = stringResource(Res.string.moon_magpiea_traffic_numbers)) {
        Column {
            if (reply.comparable) {
                MagpieTableHead(listOf(stringResource(Res.string.magpie_traffic_this_period) to null, stringResource(Res.string.magpie_traffic_before) to null))
            }
            NumberRow(
                reply, Res.string.magpie_traffic_requests, { it.calls.toDouble() }, { magpieCount(it.toLong()) },
                stringResource(Res.string.magpie_traffic_about_a_day, if (aDay >= 10) magpieCount(aDay.toLong()) else magpieFixed(aDay).removeSuffix(".0")),
            )
            NumberRow(
                reply, Res.string.magpie_traffic_tokens, { it.allTokens.toDouble() }, { magpieCount(it.toLong()) },
                calls?.let { stringResource(Res.string.magpie_traffic_per_request, magpieCount(now.allTokens / it)) },
            )
            NumberRow(
                reply, Res.string.magpie_traffic_cost, { it.cost }, ::magpieUsd,
                calls?.let { stringResource(Res.string.magpie_traffic_per_request, magpieUsd(now.cost / it)) },
            )
            NumberRow(
                reply, Res.string.magpie_traffic_error_rate, { it.errorRate }, ::trafficRate,
                stringResource(Res.string.magpie_traffic_failed, magpieCount(now.errors)),
                tone = if (errors != null && errors >= 0.1 && (now.errorRate ?: 0.0) >= ERRORS_MATTER) MagpieTone.Bad else MagpieTone.Neutral,
            )
            NumberRow(reply, Res.string.magpie_traffic_first_token, { it.ttftMs }, ::magpieDuration, stringResource(Res.string.magpie_traffic_average_wait))
            NumberRow(reply, Res.string.magpie_traffic_cache_hits, { it.cacheHit }, { magpiePercent(it, 1) }, stringResource(Res.string.magpie_traffic_of_prompt))
        }
    }
}

/** One of the period's numbers and, where there is a period to compare with, what it was before; under them how much it changed and [words] on it. */
@Composable
private fun NumberRow(
    reply: TrafficReply,
    name: StringResource,
    of: (TrafficTotals) -> Double?,
    format: (Double) -> String,
    words: String?,
    tone: MagpieTone = MagpieTone.Neutral,
) {
    val now = of(reply.current.totals)?.takeIf { !it.isNaN() }
    val before = if (reply.comparable) of(reply.previous.totals)?.takeIf { !it.isNaN() } else null
    val change = trafficChange(now, before)
    MagpieTableRow(
        stringResource(name),
        listOfNotNull(
            MagpieCell(stringResource(Res.string.magpie_traffic_this_period), now?.let(format) ?: "—"),
            if (reply.comparable) MagpieCell(stringResource(Res.string.magpie_traffic_before), before?.let(format) ?: "—", faint = true) else null,
        ),
        words = listOfNotNull(change?.let { magpieChange(it) }, words).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { null },
        wordsTone = tone,
    )
}

// ── tokens and the cache ────────────────────────────────────────────────────────────────────

/** What the period's tokens were, as one line in four colours, and what the cache saved of their price. */
@Composable
private fun TrafficTokens(reply: TrafficReply) {
    val totals = reply.current.totals
    val parts = listOf(totals.input, totals.cacheRead, totals.cacheWrite, totals.output)
    val all = parts.sum()
    val savings = reply.savings?.takeIf { it.cacheRead > 0 }
    MagpieCard(title = stringResource(Res.string.moon_magpiea_traffic_tokens), subtitle = stringResource(Res.string.magpie_traffic_tokens_hint)) {
        if (all <= 0) {
            MagpieEmpty(stringResource(Res.string.magpie_traffic_no_tokens))
        } else {
            MagpieStatGrid(
                listOfNotNull(
                    MagpieStat(
                        magpieCount(all),
                        stringResource(Res.string.magpie_traffic_tokens),
                        totals.cacheHit?.let { stringResource(Res.string.magpie_traffic_from_cache, magpiePercent(it, 1)) },
                    ),
                    savings?.let {
                        MagpieStat(
                            magpieUsd(it.net.coerceAtLeast(0.0)),
                            stringResource(Res.string.magpie_traffic_saved),
                            stringResource(Res.string.magpie_traffic_instead_of, magpieUsd(it.cost), magpieUsd(it.withoutCache)),
                        )
                    },
                ),
                flat = true,
            )
            MagpieShareBar(parts.map { it.toDouble() }, ChatsTokenColors)
            MagpieChatsTokenLegend(parts)
            if (totals.reasoning > 0) MagpieQuiet(stringResource(Res.string.magpie_traffic_thinking, magpieCount(totals.reasoning)))
            if (savings != null) SavedByTheCache(savings)
        }
    }
}

/** What the cache saved, model by model; those that saved hardly anything are one sentence. */
@Composable
private fun SavedByTheCache(savings: TrafficSavings) {
    val (big, rest) = savings.split()
    val all = savings.byModel.sumOf { it.saved.coerceAtLeast(0.0) }
    if (big.isNotEmpty()) {
        MagpieLabel(stringResource(Res.string.magpie_traffic_saved_per_model), Modifier.padding(top = 8.dp), maxLines = 2)
        Column {
            big.forEach { model ->
                val saved = model.saved.coerceAtLeast(0.0)
                val share = if (all > 0) saved / all else 0.0
                MagpieShareRow(model.label, magpieUsd(saved), share, detail = magpiePercent(share))
            }
        }
    }
    val priced = savings.pricedShare
    MagpieQuiet(
        listOfNotNull(
            if (rest.isEmpty()) null else stringResource(Res.string.magpie_traffic_more_saved, rest.size, magpieUsd(rest.sumOf { it.saved.coerceAtLeast(0.0) })),
            stringResource(Res.string.magpie_traffic_write_extra, magpieUsd(savings.writeExtra)),
            if (priced == null || priced >= 0.98) null else stringResource(Res.string.magpie_traffic_priced_share, magpiePercent(priced)),
        ).joinToString(" "),
    )
}

// ── when it comes ───────────────────────────────────────────────────────────────────────────

private val WEEKDAYS = listOf(
    Res.string.magpie_traffic_mon, Res.string.magpie_traffic_tue, Res.string.magpie_traffic_wed, Res.string.magpie_traffic_thu,
    Res.string.magpie_traffic_fri, Res.string.magpie_traffic_sat, Res.string.magpie_traffic_sun,
)

private fun hour(h: Int): String = h.toString().padStart(2, '0') + ":00"

/** The week by its hours, over a period of its own: when the traffic comes, and when nothing does. */
@Composable
private fun TrafficHours(heat: TrafficHeatReply?, days: Int, onDays: (Int) -> Unit, error: String?, onRetry: () -> Unit, metric: TrafficMetric) {
    MagpieCard(
        title = stringResource(Res.string.moon_magpiea_traffic_when),
        subtitle = stringResource(Res.string.moon_magpiea_traffic_when_hint),
        trailing = { MagpiePick(HEAT_PERIODS, days, onDays, { stringResource(Res.string.magpie_traffic_days, it) }, Glyphs.Calendar) },
    ) {
        when {
            heat == null && error == null -> HoursSkeleton()
            heat == null -> MagpieNotice(error.orEmpty(), MagpieTone.Bad) { MagpieLink(stringResource(Res.string.magpie_retry), onRetry) }
            else -> HoursOfTheWeek(heat, metric)
        }
    }
}

@Composable
private fun HoursSkeleton() {
    val loading = stringResource(Res.string.app_loading)
    Column(
        Modifier.fillMaxWidth().padding(vertical = 10.dp).clearAndSetSemantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        repeat(WEEKDAYS.size) { Skeleton(Modifier.fillMaxWidth().height(2.dp), CircleShape) }
    }
}

/** The dots, the busiest hour in words or the one tapped in its place, and what else the week says. */
@Composable
private fun HoursOfTheWeek(heat: TrafficHeatReply, metric: TrafficMetric) {
    val grid = remember(heat, metric) { heat.grid(metric) }
    val summary = remember(grid) { trafficHeatSummary(grid) }
    var picked by remember(grid) { mutableStateOf<Pair<Int, Int>?>(null) }
    val names = WEEKDAYS.map { stringResource(it) }
    val peakDay = summary.peakDay
    val peakHour = summary.peakHour
    if (!heat.complete || peakDay == null || peakHour == null) {
        MagpieEmpty(stringResource(Res.string.magpie_traffic_no_traffic))
        return
    }
    MagpieHours(
        rows = summary.shownDays.map { grid[it] },
        names = summary.shownDays.map { names[it] },
        description = stringResource(Res.string.moon_magpiea_traffic_when),
        picked = picked,
        onPick = { picked = it },
    )
    val at = picked
    val busiest = names[summary.busiestDay ?: peakDay]
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (at != null) {
            val day = summary.shownDays[at.first]
            Text(
                stringResource(Res.string.magpie_traffic_heat_cell, names[day], hour(at.second), metric.counted(grid[day][at.second])),
                style = Theme[typography][bodySmall].magpieFigures(),
                color = Theme[colors][text],
            )
        } else {
            Text(
                stringResource(Res.string.magpie_traffic_busiest_hour, names[peakDay], hour(peakHour), metric.counted(summary.peak)),
                style = Theme[typography][bodySmall].magpieFigures(),
                color = Theme[colors][textSecondary],
            )
        }
        MagpieQuiet(
            listOf(
                when {
                    summary.shownDays.size < 7 -> stringResource(Res.string.magpie_traffic_only_active_weekdays, summary.quietHours)
                    summary.quietHours > 0 -> stringResource(Res.string.magpie_traffic_busiest_day, busiest, summary.quietHours)
                    else -> stringResource(Res.string.magpie_traffic_busiest_day_every_hour, busiest)
                },
                if (heat.fromRows) stringResource(Res.string.magpie_traffic_from_rows, magpieCount(heat.covered)) else stringResource(Res.string.magpie_traffic_from_hourly),
            ).joinToString(" "),
        )
    }
}
