package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.QUOTAS_WARN
import dev.hermeskotlin.core.magpie.QuotasAccount
import dev.hermeskotlin.core.magpie.QuotasHistoryAccount
import dev.hermeskotlin.core.magpie.QuotasHistoryCurrent
import dev.hermeskotlin.core.magpie.QuotasHistoryReply
import dev.hermeskotlin.core.magpie.QuotasHistoryWindow
import dev.hermeskotlin.core.magpie.quotasHistoryPick
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.User
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.time.Instant

// ── time ──

/** A time the plugin wrote, as epoch ms. */
internal fun quotasMs(text: String?): Long? = magpieInstant(text)?.toEpochMilliseconds()

internal fun quotasInstant(ms: Long): Instant = Instant.fromEpochMilliseconds(ms)

/** A moment on the local calendar: its clock today, else "Dec 18, 14:05". */
@Composable
internal fun quotasWhen(ms: Long, nowMs: Long): String {
    val words = TimeWords.current
    val at = localMoment(ms)
    val clock = clockTime(at, uses24HourClock(), words)
    if (at.epochDay == localMoment(nowMs).epochDay) return clock
    return fill(words.withClock, fill(words.monthDay, words.monthsShort[at.month - 1], at.day), clock)
}

// ── what a history says ──

/** A window's [readings] in the stretches between its resets: a new one starts where the share used falls by more than a quarter. */
internal fun quotasStretches(readings: List<Pair<Long, Double>>): List<List<Pair<Long, Double>>> {
    val stretches = mutableListOf<MutableList<Pair<Long, Double>>>()
    readings.forEachIndexed { i, reading ->
        if (i == 0 || readings[i - 1].second - reading.second > 25) stretches.add(mutableListOf(reading)) else stretches.last().add(reading)
    }
    return stretches
}

/** The share used by [ms] (epoch) if the pace so far goes on, in a straight line from the last reading; null when there's no pace yet. */
internal fun QuotasHistoryCurrent.quotasPaceAt(ms: Long): Double? {
    val end = projected ?: return null
    val from = at * 1000
    return used + (end - used) * (ms - from) / (reset * 1000 - from).coerceAtLeast(1)
}

/**
 * What share of the window was used at [ms] (epoch): its last reading by then or, after [nowMs], what its pace leads to.
 * Null before its first reading, past its reset, and ahead of time when it has no pace.
 */
internal fun QuotasHistoryWindow.quotasShareAt(ms: Long, nowMs: Long): Double? {
    if (ms <= nowMs) return readings.lastOrNull { it.first <= ms }?.second
    return current?.takeIf { ms <= it.reset * 1000 }?.quotasPaceAt(ms)
}

/** Where the chart ends: at the last reset to come ([resetMs]), but with no more than a third of its width still ahead of [nowMs]. */
internal fun quotasChartEnd(startMs: Long, nowMs: Long, resetMs: Long): Long =
    min(max(nowMs, resetMs), nowMs + ((nowMs - startMs) * 0.45).toLong()).coerceAtLeast(startMs + 1)

/**
 * The words under the chart and the moments they stand at, on the reader's own clock: each day by its name at its noon, or
 * every sixth hour of a chart that covers two days or less, midnight as the day it starts.
 */
internal fun quotasAxis(startMs: Long, endMs: Long, use24Hour: Boolean, words: TimeWords): List<Pair<Long, String>> {
    val from = startMs - startMs % 60_000
    val today = localMoment(from).let { (it.hour * 60L + it.minute) * 60_000 }
    fun day(ms: Long) = words.weekdaysShort[localMoment(ms).dayOfWeek - 1]
    if (endMs - startMs > 2 * QUOTAS_DAY_MS) {
        return generateSequence(from - today + QUOTAS_DAY_MS / 2) { it + QUOTAS_DAY_MS }
            .dropWhile { it < startMs }
            .takeWhile { it <= endMs }
            .map { it to day(it) }
            .toList()
    }
    val step = QUOTAS_DAY_MS / 4
    return generateSequence(from - today % step + step) { it + step }
        .takeWhile { it <= endMs }
        .map { ms -> ms to localMoment(ms).let { if (it.hour == 0) day(ms) else clockTime(it, use24Hour, words) } }
        .toList()
}

private fun quotasWhole(used: Double): String = "${min(used, 999.0).roundToLong()}%"

/** An account of the history by its name, its plan and the start of whose it is. */
private fun quotasHistoryWords(a: QuotasHistoryAccount): String =
    magpieAccountName(listOf(a.name, a.plan).filter { it.isNotBlank() }.joinToString(" "), a.user).ifBlank { a.id }

/** Where a window's pace leads by its reset: that it runs out first, a warning, or the share used by then. */
@Composable
private fun quotasHistoryForecast(c: QuotasHistoryCurrent?, nowMs: Long): Pair<MagpieTone, String>? {
    if (c == null) return null
    val out = c.runsOutAt
    val share = c.projected
    return when {
        out != null -> MagpieTone.Warn to stringResource(
            Res.string.magpie_quotas_history_runs_out,
            magpieUntil(out.toString(), quotasInstant(nowMs)),
            magpieDuration(max(60_000L, (c.reset - out) * 1000).toDouble()),
        )
        share != null -> MagpieTone.Good to stringResource(Res.string.magpie_quotas_history_projected, quotasWhole(share))
        else -> null
    }?.let { (tone, words) -> tone to words.replaceFirstChar { it.uppercase() } }
}

/** What a window has used now, or got to at most when it isn't running. */
@Composable
private fun quotasStands(w: QuotasHistoryWindow): String {
    val used = w.current?.used
    return if (used != null) stringResource(Res.string.magpie_quotas_used, quotasWhole(used)) else stringResource(Res.string.magpie_quotas_peak, quotasWhole(w.peak))
}

// ── the history on the page ──

/** The stretches of time the history can cover, in days. */
private val QUOTAS_DAYS = listOf(1, 3, 7)

/** How many other accounts stand under the one shown; the rest are in its menu. */
private const val QUOTAS_OTHERS = 4

private val QUOTAS_CHART = 172.dp

/** How each window of an account filled over the days, where its pace leads by its reset, and the other accounts to look at. */
@Composable
internal fun QuotasHistoryPart(
    history: QuotasHistoryReply?,
    error: String?,
    days: Int,
    onDays: (Int) -> Unit,
    accounts: List<QuotasAccount>,
    nowMs: Long,
) {
    var wanted by rememberSaveable { mutableStateOf<String?>(null) }
    val list = history?.accounts.orEmpty()
    val pick = quotasHistoryPick(list, wanted, accounts)
    MagpieCard(title = stringResource(Res.string.moon_magpiea_quotas_history), subtitle = stringResource(Res.string.magpie_quotas_history_hint)) {
        MagpieChoices(
            QUOTAS_DAYS,
            days,
            onDays,
            { if (it == 1) stringResource(Res.string.moon_magpiea_hours_24) else pluralStringResource(Res.plurals.moon_magpiea_n_days, it, it) },
        )
        when {
            history == null && error != null -> MagpieNotice(error, MagpieTone.Bad)
            history == null -> QuotasChartOnItsWay()
            pick == null -> MagpieEmpty(stringResource(Res.string.magpie_quotas_history_none, days))
            else -> {
                QuotasHistoryChoice(list, pick) { wanted = it }
                QuotasCourse(pick, history, nowMs)
                QuotasOthers(list.filter { it.id != pick.id }, nowMs) { wanted = it }
            }
        }
        if (history != null && history.idleAccounts > 0) {
            MagpieQuiet(pluralStringResource(Res.plurals.magpie_quotas_idle, history.idleAccounts, history.idleAccounts))
        }
    }
}

/** The chart before it can be drawn: the lines of its levels, as light passing over them. */
@Composable
private fun QuotasChartOnItsWay() {
    Column(Modifier.fillMaxWidth().height(QUOTAS_CHART).padding(vertical = 20.dp), verticalArrangement = Arrangement.SpaceBetween) {
        repeat(3) { Skeleton(Modifier.fillMaxWidth().height(2.dp), CircleShape) }
    }
}

/** Whose windows the chart shows, in words that open a menu of every account with a history and how far each got. */
@Composable
private fun QuotasHistoryChoice(list: List<QuotasHistoryAccount>, pick: QuotasHistoryAccount, onPick: (String) -> Unit) {
    val name = quotasHistoryWords(pick)
    if (list.size == 1) {
        MagpieLabel(name, maxLines = 2)
        return
    }
    val spoken = stringResource(Res.string.magpie_quotas_pick_account) + ", " + name
    MagpiePicker(
        options = list,
        selected = pick,
        onSelect = { onPick(it.id) },
        label = { quotasHistoryWords(it) + ", " + stringResource(Res.string.magpie_quotas_peak, quotasWhole(it.peak)) },
        icon = Glyphs.User,
        alignment = AnchorAlignment.Start,
    ) { _, open -> MagpieLink(name, open, Modifier.semantics { contentDescription = spoken }, Glyphs.ChevronDown) }
}

/** An [account]'s chart and, under it, what each window has used: now, or at the moment that was tapped. */
@Composable
private fun QuotasCourse(account: QuotasHistoryAccount, history: QuotasHistoryReply, nowMs: Long) {
    val inks = magpieSeries()
    val readMs = history.now * 1000
    var picked by remember(account.id, history.days) { mutableStateOf<Long?>(null) }
    QuotasChart(account, inks, history.start * 1000, readMs, picked, onPick = { picked = it })
    val at = picked
    Column {
        MagpieLabel(
            when {
                at == null -> stringResource(Res.string.magpie_quotas_now).replaceFirstChar { it.uppercase() }
                at > readMs -> quotasWhen(at, nowMs) + ", " + stringResource(Res.string.magpie_quotas_forecast)
                else -> quotasWhen(at, nowMs)
            },
            Modifier.padding(bottom = 2.dp),
        )
        account.windows.forEachIndexed { i, w ->
            QuotasReading(
                w,
                inks[i % inks.size],
                if (at == null) quotasStands(w) else w.quotasShareAt(at, readMs)?.let { stringResource(Res.string.magpie_quotas_used, quotasWhole(it)) } ?: "—",
                if (at == null) quotasHistoryForecast(w.current, nowMs) else null,
            )
        }
    }
    MagpieQuiet(stringResource(Res.string.moon_magpiea_quotas_chart_words))
}

/** A window by the chart: a bit of its line, its name, the share used, and under them where its pace leads. */
@Composable
private fun QuotasReading(w: QuotasHistoryWindow, ink: Color, value: String, forecast: Pair<MagpieTone, String>?) {
    val first = with(LocalDensity.current) { lunaRowWords.lineHeight.toDp() }
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(16.dp).height(first), contentAlignment = Alignment.Center) { Box(Modifier.fillMaxWidth().height(2.dp).background(ink, CircleShape)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(w.name, style = lunaRowWords, color = Theme[colors][text])
            if (forecast != null) {
                val (tone, words) = forecast
                Text(words, style = Theme[typography][bodySmall], color = if (tone == MagpieTone.Warn) tone.color() else Theme[colors][textTertiary])
            }
        }
        Text(value, style = lunaRowWords.copy(fontWeight = FontWeight.Normal).magpieFigures(), color = Theme[colors][text], maxLines = 1)
    }
}

/** The other accounts with a history, each with the course of its fullest window, on a key that puts it in the chart. */
@Composable
private fun QuotasOthers(others: List<QuotasHistoryAccount>, nowMs: Long, onPick: (String) -> Unit) {
    if (others.isEmpty()) return
    Column(Modifier.padding(top = 6.dp)) {
        MagpieLabel(stringResource(Res.string.magpie_quotas_other_accounts), Modifier.padding(bottom = 2.dp))
        others.take(QUOTAS_OTHERS).forEach { a -> key(a.id) { QuotasOther(a, nowMs) { onPick(a.id) } } }
    }
    if (others.size > QUOTAS_OTHERS) MagpieQuiet(stringResource(Res.string.magpie_quotas_more_in_picker, others.size - QUOTAS_OTHERS))
}

@Composable
private fun QuotasOther(a: QuotasHistoryAccount, nowMs: Long, onClick: () -> Unit) {
    val w = a.windows.firstOrNull() ?: return
    val early = quotasHistoryForecast(w.current, nowMs)?.takeIf { it.first == MagpieTone.Warn }
    Row(
        Modifier.magpieKey(onClick = onClick).padding(horizontal = LunaRowInset).fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(quotasHistoryWords(a), style = lunaRowWords, color = Theme[colors][text])
            Text(w.name + ", " + quotasStands(w), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            if (early != null) Text(early.second, style = Theme[typography][bodySmall], color = early.first.color())
        }
        MagpieSparkline(
            w.readings.map { it.second },
            Modifier.width(64.dp),
            color = early?.first?.color() ?: Theme[colors][accent],
            height = 22.dp,
            range = 0.0..100.0,
        )
    }
}

/** A window's line on the chart: its [ink], its readings between resets, and its pace. */
private class QuotasCurve(val ink: Color, val stretches: List<List<Pair<Long, Double>>>, val pace: QuotasHistoryCurrent?)

/**
 * One account's windows over time (share used), the first lit and the others in their series' colours: broken at each reset,
 * the first window's resets dotted, the pace dashed on to the reset with a ring where it runs out first. A tap picks a
 * moment, whose readings stand under the chart; one on the moment picked drops it.
 */
@Composable
private fun QuotasChart(account: QuotasHistoryAccount, inks: List<Color>, startMs: Long, nowMs: Long, picked: Long?, onPick: (Long?) -> Unit) {
    val measurer = rememberTextMeasurer()
    val words = TimeWords.current
    val use24 = uses24HourClock()
    val small = Theme[typography][caption].magpieFigures().copy(color = Theme[colors][textTertiary])
    val level = Theme[colors][stroke]
    val quiet = Theme[colors][textMuted]
    val ink = Theme[colors][text]
    val warn = Theme[colors][eclipse]
    val nowWord = stringResource(Res.string.magpie_quotas_now)
    val who = quotasHistoryWords(account)
    val endMs = quotasChartEnd(startMs, nowMs, account.windows.maxOfOrNull { (it.current?.reset ?: 0L) * 1000 } ?: 0L)
    val marks = remember(startMs, endMs, use24, words) { quotasAxis(startMs, endMs, use24, words) }
    val curves = remember(account, inks) { account.windows.mapIndexed { i, w -> QuotasCurve(inks[i % inks.size], quotasStretches(w.readings), w.current) } }
    val resets = account.windows.firstOrNull()?.resets.orEmpty().map { it * 1000 }
    MagpiePlot {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(QUOTAS_CHART)
                .pointerInput(account.id, startMs, endMs, picked, onPick) {
                    detectTapGestures { tap ->
                        val across = size.width.coerceAtLeast(1).toFloat()
                        val held = picked?.let { (it - startMs).toFloat() / (endMs - startMs) * across }
                        val at = startMs + ((tap.x / across).coerceIn(0f, 1f) * (endMs - startMs)).toLong()
                        onPick(if (held != null && abs(held - tap.x) < 16.dp.toPx()) null else at)
                    }
                }
                .semantics { contentDescription = who },
        ) {
            val tall = measurer.measure("100%", small).size.height
            val top = tall + 3.dp.toPx()
            val floor = size.height - tall - 7.dp.toPx()
            val over = top - tall - 1.dp.toPx()
            val hair = 1.dp.toPx()
            fun x(ms: Long) = ((ms - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f) * size.width
            fun y(share: Double) = floor - (share / 100).coerceIn(0.0, 1.0).toFloat() * (floor - top)

            drawLine(level, Offset(0f, floor), Offset(size.width, floor), hair)
            listOf(50, 100).forEach { share ->
                val at = y(share.toDouble())
                drawLine(level, Offset(0f, at), Offset(size.width, at), hair, pathEffect = magpieDashes())
                drawText(measurer.measure("$share%", small), topLeft = Offset(0f, at - top + over))
            }
            drawLine(warn.fade(0.5f), Offset(0f, y(QUOTAS_WARN)), Offset(size.width, y(QUOTAS_WARN)), hair, pathEffect = magpieDashes())
            resets.filter { it in startMs..endMs }.forEach { at ->
                drawLine(quiet, Offset(x(at), top), Offset(x(at), floor), hair, pathEffect = magpieDashes(1.dp, 3.dp))
            }

            // The first window last, over the others.
            curves.indices.reversed().forEach { i ->
                val curve = curves[i]
                val lead = i == 0
                curve.stretches.forEach { stretch ->
                    val path = Path()
                    stretch.forEachIndexed { k, (ms, share) -> if (k == 0) path.moveTo(x(ms), y(share)) else path.lineTo(x(ms), y(share)) }
                    if (lead && stretch.size > 1) {
                        val under = Path().apply {
                            addPath(path)
                            lineTo(x(stretch.last().first), floor)
                            lineTo(x(stretch.first().first), floor)
                            close()
                        }
                        drawPath(under, curve.ink.fade(MAGPIE_WASH))
                    }
                    drawPath(path, curve.ink, style = Stroke((if (lead) 1.75.dp else 1.25.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                val pace = curve.pace
                if (pace != null && pace.projected != null && pace.reset * 1000 > nowMs) {
                    val out = pace.runsOutAt?.let { it * 1000 }
                    val to = minOf(pace.reset * 1000, endMs, out ?: Long.MAX_VALUE)
                    drawLine(
                        if (out != null) warn else curve.ink.fade(0.7f),
                        Offset(x(pace.at * 1000), y(pace.used)),
                        Offset(x(to), y(pace.quotasPaceAt(to) ?: pace.used)),
                        1.25.dp.toPx(),
                        pathEffect = magpieDashes(5.dp, 4.dp),
                    )
                    if (out != null && out <= endMs) drawCircle(warn, 3.5.dp.toPx(), Offset(x(out), y(100.0)), style = Stroke(1.5.dp.toPx()))
                }
                curve.stretches.lastOrNull()?.lastOrNull()?.let { (ms, share) -> drawCircle(curve.ink, (if (lead) 3.dp else 2.5.dp).toPx(), Offset(x(ms), y(share))) }
            }

            drawLine(quiet, Offset(x(nowMs), top), Offset(x(nowMs), floor), hair)
            val now = measurer.measure(nowWord, small)
            drawText(now, topLeft = Offset((x(nowMs) - now.size.width / 2f).coerceAtMost(size.width - now.size.width).coerceAtLeast(0f), over))
            if (picked != null) {
                drawLine(ink, Offset(x(picked), top), Offset(x(picked), floor), hair)
                account.windows.forEachIndexed { i, w ->
                    w.quotasShareAt(picked, nowMs)?.let { drawCircle(curves[i].ink, 3.dp.toPx(), Offset(x(picked), y(it))) }
                }
            }

            val named = marks.map { (ms, name) -> x(ms) to measurer.measure(name, small) }
            val widest = named.maxOfOrNull { it.second.size.width } ?: 0
            val every = ceil(named.size * (widest + 8.dp.toPx()) / size.width.coerceAtLeast(1f)).toInt().coerceAtLeast(1)
            named.forEachIndexed { i, (at, name) ->
                val left = at - name.size.width / 2f
                // One that would hang over an end is left out rather than pushed under its neighbour.
                if (i % every == 0 && left >= 0f && left + name.size.width <= size.width) drawText(name, topLeft = Offset(left, size.height - name.size.height))
            }
        }
    }
}
