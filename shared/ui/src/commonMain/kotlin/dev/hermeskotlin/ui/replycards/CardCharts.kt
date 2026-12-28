package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.ReplyDataCard
import dev.hermeskotlin.core.replycards.ReplyDataCard.ChartKind
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.tintedIconColors
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** A chart's points as words, for whoever can't see the drawing: "Mon: in 12, out 4 km; Tue: …". */
internal fun chartWords(chart: ReplyDataCard.Chart): String = chart.labels.mapIndexedNotNull { i, label ->
    val points = chart.series.mapNotNull { series ->
        val value = series.values.getOrNull(i) ?: return@mapNotNull null
        if (chart.series.size > 1 && series.name.isNotEmpty()) "${series.name} ${trimNumber(value)}" else trimNumber(value)
    }
    if (points.isEmpty()) null else "$label: ${points.joinToString(", ")}" + if (chart.unit.isEmpty()) "" else " ${chart.unit}"
}.joinToString("; ")

/**
 * A chart, thin and quiet: a line or slim bars in the lit colour over at most three hairlines, the last value named where
 * the line ends. Several series each take a hue and carry their name at their end, so there is no legend to look up. Bars
 * whose names don't fit under them, and bars across, are rows of a name, a value and a thin line. A pie is lines of
 * shares; a donut keeps a thin ring beside them.
 */
@Composable
internal fun ChartView(chart: ReplyDataCard.Chart, tall: Boolean = false) {
    if (chart.labels.isEmpty() || chart.series.isEmpty()) return
    when (chart.kind) {
        ChartKind.Pie, ChartKind.Donut -> SharesView(chart, tall)
        ChartKind.HorizontalBar -> BarRows(chart, tall)
        ChartKind.Bar -> if (chart.labels.size > BAR_ROWS_MOST) {
            PlotView(chart, tall)
        } else {
            val measurer = rememberTextMeasurer(cacheSize = 0)
            val style = Theme[typography][caption]
            val density = LocalDensity.current
            val widest = remember(chart, style, density) { with(density) { chart.labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp() } }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if ((widest + 6.dp) * chart.labels.size <= maxWidth - PLOT_SIDES) PlotView(chart, tall) else BarRows(chart, tall)
            }
        }
        ChartKind.Line, ChartKind.Area -> PlotView(chart, tall)
    }
}

/** More bars than this are a run of time, where a few of the labels say enough. */
private const val BAR_ROWS_MOST = 12

/** What the figures at the start of a plot and the names at its end take of the width, about. */
private val PLOT_SIDES = 88.dp

private val PLOT_HEIGHT = 148.dp
private val PLOT_HEIGHT_TALL = 296.dp

/** The widest a bar gets. */
private val PLOT_BAR = 10.dp

/** The point at a line's end. */
private val PLOT_POINT = 3.dp

/** The part of the width the names at the end may take. */
private const val PLOT_NAMES = 0.34f

// ── Colours ──────────────────────────────────────────────────────────────────────────────────────────────────────

/** The colour a series is drawn in, and the same hue as an ink one can read, for its name. */
internal class SeriesInk(val line: Color, val words: Color)

/** One series is drawn in the lit colour, several in the theme's series tints; the seventh starts again, paler. */
@Composable
internal fun rememberSeriesInks(count: Int): List<SeriesInk> {
    val lit = Theme[colors][accent]
    val ink = Theme[colors][text]
    val paper = Theme[colors][background]
    val tints = lunaSeriesTints.map { Theme[colors][it] }
    return remember(count, lit, ink, paper, tints) {
        if (count <= 1) return@remember listOf(SeriesInk(lit, ink))
        val night = paper.luminance() < 0.5f
        List(count) { i ->
            val tint = tints[i % tints.size]
            SeriesInk(if (i < tints.size) tint else tint.fade(0.55f), tintedIconColors(tint, night, ink, paper).second)
        }
    }
}

// ── Lines and bars ───────────────────────────────────────────────────────────────────────────────────────────────

/** The stretch of figures a chart shows, and where its hairlines go. */
internal data class ChartScale(val bottom: Double, val top: Double, val lines: List<Double>)

/**
 * Round figures around [values], with three lines at most. From zero, as a bar's length is its value; a line far above
 * zero ([fromZero] false) starts near its lowest point instead, or its ups and downs would be too small to see.
 */
internal fun chartScale(values: List<Double>, fromZero: Boolean): ChartScale {
    val real = values.filter { it.isFinite() }
    val most = real.maxOrNull() ?: 0.0
    val least = real.minOrNull() ?: 0.0
    val whole = real.all { it == floor(it) }
    if (least < 0) {
        val bottom = -roundAbove(-least, whole)
        val top = if (most > 0) roundAbove(most, whole) else 0.0
        return ChartScale(bottom, top, listOf(bottom, 0.0, top).distinct())
    }
    if (most <= 0) return ChartScale(0.0, 1.0, listOf(0.0))
    if (fromZero || least < most / 2 || least == most) {
        val step = roundAbove(most / 2, whole)
        return ChartScale(0.0, step * 2, listOf(0.0, step, step * 2))
    }
    var step = roundAbove((most - least) / 2, whole)
    while (true) {
        val bottom = floor(least / step) * step
        if (bottom + step * 2 >= most) return ChartScale(bottom, bottom + step * 2, listOf(bottom, bottom + step, bottom + step * 2))
        step = roundAbove(step * 1.01, whole)
    }
}

private val ROUND_FIGURES = doubleArrayOf(1.0, 1.2, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0)

/** The next round figure from [x] (over zero) up; a [whole] one where the values are whole, as nobody drinks 2.5 cups. */
private fun roundAbove(x: Double, whole: Boolean): Double {
    var unit = 10.0.pow(floor(log10(x)))
    while (true) {
        ROUND_FIGURES.forEach { figure ->
            val round = figure * unit
            if (round >= x * (1 - 1e-9) && (!whole || round == floor(round))) return round
        }
        unit *= 10
    }
}

/**
 * Where names that want to stand at [centres] go so that none covers another: each one's top, moved no further than it
 * takes, between [from] and [to].
 */
internal fun spreadApart(centres: List<Float>, heights: List<Float>, from: Float, to: Float): List<Float> {
    val order = centres.indices.sortedBy { centres[it] }
    val tops = FloatArray(centres.size)
    var edge = from
    order.forEach { i ->
        tops[i] = maxOf(centres[i] - heights[i] / 2, edge)
        edge = tops[i] + heights[i]
    }
    // Back up from the foot, where they ran past it.
    edge = to
    order.asReversed().forEach { i ->
        tops[i] = minOf(tops[i], edge - heights[i])
        edge = tops[i]
    }
    return tops.toList()
}

/**
 * Which labels under a chart are shown, and where each starts: all where they fit, else every second, every third and so
 * on, so what is left out is left out evenly. The first is always there, and the last wherever the two fit.
 */
internal fun axisLabels(centres: List<Float>, widths: List<Float>, air: Float, to: Float): List<Pair<Int, Float>> {
    if (centres.isEmpty()) return emptyList()
    val last = centres.lastIndex
    fun left(i: Int) = (centres[i] - widths[i] / 2).coerceIn(0f, (to - widths[i]).coerceAtLeast(0f))
    fun clear(a: Int, b: Int) = left(a) + widths[a] + air <= left(b)
    val step = (1..centres.size).first { step -> (step..last step step).all { clear(it - step, it) } }
    val shown = (0..last step step).toMutableList()
    while (shown.size > 1 && shown.last() != last && !clear(shown.last(), last)) shown.removeAt(shown.lastIndex)
    if (shown.last() != last && clear(shown.last(), last)) shown += last
    return shown.map { it to left(it) }
}

/** Where a series ends: its last value, that value's place among the labels, and what is written beside it. */
private class SeriesEnd(val series: Int, val at: Int, val value: Double, val words: TextLayoutResult)

@Composable
private fun PlotView(chart: ReplyDataCard.Chart, tall: Boolean) {
    val inks = rememberSeriesInks(chart.series.size)
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val axis = Theme[typography][caption].copy(color = Theme[colors][textTertiary])
    val names = Theme[typography][caption].copy(color = Theme[colors][text], fontWeight = FontWeight.Medium)
    val rule = Theme[colors][stroke]
    val base = Theme[colors][strokeStrong]
    val bars = chart.kind == ChartKind.Bar
    val spoken = remember(chart) { chartWords(chart) }
    val scale = remember(chart) { chartScale(chart.series.flatMap { it.values }.filterNotNull(), fromZero = chart.kind != ChartKind.Line) }
    val count = chart.labels.size
    val scroll = rememberScrollState()
    val scrolls by rememberScrolls(scroll)
    // A hundred bars need more than the card is wide; a line only gets denser.
    val least = if (bars) PLOT_SIDES + (count * (chart.series.size * 5 + 4)).dp else 0.dp
    val line = with(LocalDensity.current) { axis.lineHeight.toDp() }
    Spacer(
        Modifier
            .fillMaxWidth()
            .fadeWhereMore(scroll, sideways = true).horizontalScroll(scroll, enabled = scrolls)
            .widthIn(min = least)
            .height((if (tall) PLOT_HEIGHT_TALL else PLOT_HEIGHT) + line * 2)
            .semantics { contentDescription = spoken }
            .drawWithCache {
                val air = 8.dp.toPx()
                val hair = 1.dp.toPx()
                val row = line.toPx()
                val point = PLOT_POINT.toPx()
                // Zero at the foot says itself; it is written only where values go below it.
                val figures = scale.lines.map { figure -> if (figure == 0.0 && scale.bottom == 0.0) null else measurer.measure(trimNumber(figure), axis, maxLines = 1) }
                val ends = chart.series.mapIndexedNotNull { s, series ->
                    val at = series.values.indexOfLast { it != null }
                    val value = series.values.getOrNull(at) ?: return@mapIndexedNotNull null
                    val room = Constraints(maxWidth = (size.width * PLOT_NAMES).toInt().coerceAtLeast(1))
                    SeriesEnd(s, at, value, measurer.measure(endWords(chart, s, value, inks[s].words), names, TextOverflow.Ellipsis, maxLines = 2, constraints = room))
                }
                val left = (figures.maxOf { it?.size?.width ?: 0 }).let { if (it > 0) it + air else 0f }
                val right = size.width - (ends.maxOfOrNull { it.words.size.width } ?: 0) - air
                val top = row
                val bottom = size.height - row - 6.dp.toPx()
                fun y(value: Double) = (bottom - (value - scale.bottom) / (scale.top - scale.bottom) * (bottom - top)).toFloat()
                val slot = (right - left) / count
                fun x(i: Int) = if (bars || count == 1) left + slot * (i + 0.5f) else left + point + (right - left - 2 * point) * i / (count - 1)

                val paths = chart.series.mapIndexed { s, series ->
                    if (bars) barPath(series.values, chart.series.size, s, slot, minOf(PLOT_BAR.toPx(), slot * 0.62f / chart.series.size), ::x, ::y) else linePath(series.values, ::x, ::y)
                }
                val fills = if (chart.kind == ChartKind.Area) chart.series.map { areaPath(it.values, ::x, ::y) } else emptyList()
                val tops = spreadApart(ends.map { y(it.value) }, ends.map { it.words.size.height.toFloat() }, 0f, size.height)
                val labels = chart.labels.map { measurer.measure(it, axis, maxLines = 1) }
                val shown = axisLabels(List(count) { x(it) }, labels.map { it.size.width.toFloat() }, air, size.width)
                // From the top down, so of two that would touch the higher figure is the one that stays.
                val written = ArrayList<Pair<TextLayoutResult, Float>>()
                figures.zip(scale.lines).sortedByDescending { it.second }.forEach { (words, figure) ->
                    val from = y(figure) - row
                    if (words != null && (written.isEmpty() || from >= written.last().second + row)) written += words to from
                }

                onDrawBehind {
                    scale.lines.forEach { figure -> drawLine(if (figure == 0.0) base else rule, Offset(0f, y(figure)), Offset(right, y(figure)), hair) }
                    written.forEach { (words, from) -> drawText(words, topLeft = Offset(0f, from)) }
                    fills.forEachIndexed { s, fill -> drawPath(fill, inks[s].line.fade(0.1f)) }
                    paths.forEachIndexed { s, path ->
                        if (bars) drawPath(path, inks[s].line) else drawPath(path, inks[s].line, style = Stroke(1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    ends.forEachIndexed { e, end ->
                        if (!bars) drawCircle(inks[end.series].line, point, Offset(x(end.at), y(end.value)))
                        drawText(end.words, topLeft = Offset(size.width - ends.maxOf { it.words.size.width }, tops[e]))
                    }
                    shown.forEach { (i, start) -> drawText(labels[i], topLeft = Offset(start, bottom + 6.dp.toPx())) }
                }
            },
    )
}

/** What stands where a series ends: its value, after its name where there are several to tell apart. */
private fun endWords(chart: ReplyDataCard.Chart, series: Int, value: Double, ink: Color): AnnotatedString = buildAnnotatedString {
    if (chart.series.size > 1) {
        withStyle(SpanStyle(color = ink)) { append(chart.series[series].name.ifEmpty { "${series + 1}" }) }
        append(' ')
    }
    append(valueWords(value, chart.unit))
}

/** A value with its unit: "12 km", "42%". */
private fun valueWords(value: Double, unit: String): String = trimNumber(value) + if (unit.isEmpty() || unit == "%") unit else " $unit"

/** Slim bars from zero, round at the end away from it. */
private fun barPath(values: List<Double?>, of: Int, series: Int, slot: Float, width: Float, x: (Int) -> Float, y: (Double) -> Float): Path = Path().apply {
    val between = if (of > 1) minOf(width * 0.2f, slot * 0.04f) else 0f
    val group = width * of + between * (of - 1)
    val round = CornerRadius(width * 0.35f)
    values.forEachIndexed { i, value ->
        if (value == null || value == 0.0) return@forEachIndexed
        val left = x(i) - group / 2 + series * (width + between)
        val rect = Rect(left, minOf(y(value), y(0.0)), left + width, maxOf(y(value), y(0.0)))
        val none = CornerRadius.Zero
        addRoundRect(if (value > 0) RoundRect(rect, round, round, none, none) else RoundRect(rect, none, none, round, round))
    }
}

/** One line through the values; it stops where one is missing, and a value alone between two gaps is a point. */
private fun linePath(values: List<Double?>, x: (Int) -> Float, y: (Double) -> Float): Path = Path().apply {
    values.forEachIndexed { i, value ->
        if (value == null) return@forEachIndexed
        if (i > 0 && values[i - 1] != null) lineTo(x(i), y(value)) else moveTo(x(i), y(value))
        // A line of no length still draws its round ends.
        if (values.getOrNull(i - 1) == null && values.getOrNull(i + 1) == null) lineTo(x(i), y(value))
    }
}

/** What lies between a line and zero, a stretch for every run without a gap. */
private fun areaPath(values: List<Double?>, x: (Int) -> Float, y: (Double) -> Float): Path = Path().apply {
    var from = -1
    values.forEachIndexed { i, value ->
        if (value == null) return@forEachIndexed
        if (from < 0) {
            from = i
            moveTo(x(i), y(0.0))
        }
        lineTo(x(i), y(value))
        if (values.getOrNull(i + 1) == null) {
            lineTo(x(i), y(0.0))
            close()
            from = -1
        }
    }
}

/** A run of figures as one thin line with its last point marked. The words beside it say the figures; this only shows how they went. */
@Composable
internal fun CardSparkline(values: List<Double>, modifier: Modifier = Modifier, color: Color = Theme[colors][accent]) {
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val point = PLOT_POINT.toPx()
        val least = values.min()
        val span = (values.max() - least).takeIf { it > 0 }
        val x = { i: Int -> if (values.size == 1) size.width - point else point + (size.width - 2 * point) * i / (values.size - 1) }
        val y = { value: Double -> if (span == null) size.height / 2 else (size.height - point - (value - least) / span * (size.height - 2 * point)).toFloat() }
        drawPath(linePath(values, x, y), color, style = Stroke(1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, point, Offset(x(values.lastIndex), y(values.last())))
    }
}

// ── Rows with a line ─────────────────────────────────────────────────────────────────────────────────────────────

/** A name, its value at the row's end, and how much that is as a thin line under both. */
@Composable
internal fun CardShareRow(
    name: String,
    value: String,
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = Theme[colors][accent],
    thickness: Dp = 2.dp,
    quiet: Boolean = false,
) {
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Beside(
            start = { if (quiet) CardQuiet(name) else CardWords(name) },
            end = { Text(value, style = Theme[typography][bodySmall].tabularFigures(), color = Theme[colors][textSecondary]) },
            modifier = Modifier.fillMaxWidth(),
        )
        CardShareLine(fraction, Modifier.padding(top = 6.dp), color, thickness)
    }
}

/** Bars across, as rows: a name, its value and a line as long as it. With several series, a line for each under the name. */
@Composable
private fun BarRows(chart: ReplyDataCard.Chart, tall: Boolean) {
    val inks = rememberSeriesInks(chart.series.size)
    val spoken = remember(chart) { chartWords(chart) }
    val most = remember(chart) { chart.series.flatMap { it.values }.filterNotNull().maxOfOrNull { abs(it) }?.takeIf { it > 0 } ?: 1.0 }
    Column(
        Modifier.scrollingIf(tall).widthIn(max = CardRowsWidth).fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        chart.labels.forEachIndexed { i, label ->
            if (chart.series.size == 1) {
                val value = chart.series[0].values.getOrNull(i)
                CardShareRow(label, value?.let { valueWords(it, chart.unit) }.orEmpty(), (abs(value ?: 0.0) / most).toFloat())
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardWords(label)
                    chart.series.forEachIndexed { s, series ->
                        val value = series.values.getOrNull(i) ?: return@forEachIndexed
                        CardShareRow(series.name.ifEmpty { "${s + 1}" }, valueWords(value, chart.unit), (abs(value) / most).toFloat(), color = inks[s].line, quiet = true)
                    }
                }
            }
        }
    }
}

/** The parts of a whole. A share reads best as the length of a line, so the ring of a donut only adds the whole. */
@Composable
private fun SharesView(chart: ReplyDataCard.Chart, tall: Boolean) {
    val values = remember(chart) { List(chart.labels.size) { (chart.series.first().values.getOrNull(it) ?: 0.0).coerceAtLeast(0.0) } }
    val total = values.sum()
    val ring = chart.kind == ChartKind.Donut && total > 0
    val inks = rememberSeriesInks(if (ring) values.size else 1)
    val rows: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.widthIn(max = CardRowsWidth), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            chart.labels.forEachIndexed { i, name ->
                val share = if (total > 0) values[i] / total else 0.0
                val percent = trimNumber(share * 100, 1) + "%"
                val shown = if (chart.unit == "%" || total <= 0) valueWords(values[i], chart.unit) else "${valueWords(values[i], chart.unit)}, $percent"
                CardShareRow(name, shown, share.toFloat(), color = inks[i % inks.size].line)
            }
        }
    }
    if (!ring) {
        rows(Modifier.scrollingIf(tall))
        return
    }
    val size = if (tall) 208.dp else 148.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if ((maxWidth - size - 24.dp).atTextSize() >= SHARE_ROWS) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Ring(chart, values, total, inks, size)
                rows(Modifier.weight(1f).scrollingIf(tall))
            }
        } else {
            Column(Modifier.fillMaxWidth().scrollingIf(tall), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Ring(chart, values, total, inks, size)
                rows(Modifier)
            }
        }
    }
}

/** How much room the rows need to stand beside the ring. */
private val SHARE_ROWS = 200.dp

/** One thin ring cut into its shares, and in it the whole, or the largest share where the figures are percent already. */
@Composable
private fun Ring(chart: ReplyDataCard.Chart, values: List<Double>, total: Double, inks: List<SeriesInk>, size: Dp) {
    val most = values.indices.maxBy { values[it] }
    val percent = chart.unit == "%"
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 6.dp.toPx()
            val round = this.size.minDimension - stroke
            // A fine cut between two shares, none where there is only one.
            val cut = if (values.count { it > 0 } > 1) 2.5f else 0f
            var start = -90f
            values.forEachIndexed { i, value ->
                val sweep = (value / total * 360).toFloat()
                if (value > 0) drawArc(inks[i].line, start + cut / 2, (sweep - cut).coerceAtLeast(0.6f), useCenter = false, topLeft = Offset(stroke / 2, stroke / 2), size = Size(round, round), style = Stroke(stroke))
                start += sweep
            }
        }
        Column(Modifier.width(size - 36.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            CardFigure(trimNumber(if (percent) values[most] else total) + if (percent) "%" else "", size = CardFigureSize.Title)
            val under = if (percent) chart.labels[most] else chart.unit
            if (under.isNotEmpty()) CardCaption(under, color = Theme[colors][textSecondary], lines = 1)
        }
    }
}

/** Full screen is as high as its box, so a long list scrolls there; in the chat it takes the height it needs. */
@Composable
private fun Modifier.scrollingIf(tall: Boolean): Modifier = if (tall) verticalScroll(rememberScrollState()) else this
