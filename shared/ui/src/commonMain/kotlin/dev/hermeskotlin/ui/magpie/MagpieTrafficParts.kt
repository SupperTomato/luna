package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.TrafficMetric
import dev.hermeskotlin.core.magpie.TrafficShare
import dev.hermeskotlin.core.magpie.trafficChange
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.textMuted
import kotlin.math.abs

// Small parts the Traffic, Models, Chats, Context and Privacy tabs share: a grid that fits its width, a series' mark,
// thin lines, legends and rates. Named `traffic…` / `Traffic…` after the first of them.

/**
 * [items] in rows, as many to a row as fit at [minWidth] (at most [maxPerRow], fewer when the reader's text is large),
 * the last row's as wide as the others'.
 */
@Composable
internal fun <T> TrafficGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    minWidth: Dp = 140.dp,
    maxPerRow: Int = 6,
    spacing: Dp = MagpieGap,
    rowSpacing: Dp = spacing,
    /** Each row's items as tall as its tallest (not for items that measure their own width, which can't be asked). */
    equalHeight: Boolean = false,
    item: @Composable (T, Modifier) -> Unit,
) {
    if (items.isEmpty()) return
    // Text a step up still goes two to a row on a phone, as the headline figures do.
    val fontScale = LocalDensity.current.fontScale
    val least = if (fontScale < 1.3f) minWidth else minWidth * fontScale.coerceAtMost(2f)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val fits = ((maxWidth + spacing) / (least + spacing)).toInt().coerceIn(1, maxPerRow).coerceAtMost(items.size)
        val perRow = magpieEvenRows(items.size, fits)
        Column(verticalArrangement = Arrangement.spacedBy(rowSpacing)) {
            items.chunked(perRow).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().then(if (equalHeight) Modifier.height(IntrinsicSize.Min) else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    row.forEach { item(it, Modifier.weight(1f).then(if (equalHeight) Modifier.fillMaxHeight() else Modifier)) }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * What a model or a provider carried of a period: how much ([now]) and what [share] of all of it, the share it had in the
 * period before ([shareBefore], null when nothing came then), and by how much its own amount changed ([change], null
 * without a before of its own). [other] is every one past the first few together.
 */
internal data class TrafficPart(
    val id: String,
    val label: String,
    val other: Boolean,
    val now: Double,
    val share: Double,
    val shareBefore: Double?,
    val change: Double?,
) {
    /** It carried nothing in the period before, though others did. */
    val isNew: Boolean get() = shareBefore == 0.0 && now > 0
}

/** [rows] by what they carried of [metric], the most first and "every other one" last. */
internal fun trafficParts(rows: List<TrafficShare>, metric: TrafficMetric): List<TrafficPart> {
    val all = rows.sumOf { metric.now(it) }
    val allBefore = rows.sumOf { metric.before(it) }
    return rows.map { row ->
        val now = metric.now(row)
        val before = metric.before(row)
        TrafficPart(
            id = row.id,
            label = row.label,
            other = row.isOther,
            now = now,
            share = if (all > 0) now / all else 0.0,
            shareBefore = if (allBefore > 0) before / allBefore else null,
            change = trafficChange(now, before),
        )
    }.sortedWith(compareBy<TrafficPart> { it.other }.thenByDescending { it.now })
}

/** A share with one decimal below 10% ("4.2%"), whole above ("42%"). */
internal fun trafficRate(fraction: Double?): String =
    magpiePercent(fraction, if (fraction != null && abs(fraction) < 0.1 && fraction != 0.0) 1 else 0)

/** Tokens per second, "84 tok/s". */
internal fun trafficTps(value: Double?): String = if (value == null || value.isNaN()) "—" else magpieFixed(value, 0) + " tok/s"

/** The short line in a series' [color] that goes before its name, as a chart's legend has it. */
@Composable
internal fun TrafficSwatch(color: Color, modifier: Modifier = Modifier, size: Dp = 12.dp) {
    Box(modifier.width(size).height(3.dp).background(color, CircleShape))
}

/** The quiet colour of "every other one together". */
@Composable
internal fun trafficOtherColor(): Color = Theme[colors][textMuted].fade(0.55f)

/** Legend entries that wrap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrafficLegendRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** A thin line lit to [fraction] in [color]: a share, not an allowance used up. */
@Composable
internal fun TrafficBar(fraction: Double, color: Color, modifier: Modifier = Modifier, height: Dp = 2.dp) =
    MagpieLine(fraction, color, modifier, height)

/** A range on a thin line: the stretch from [from] to [to] (fractions of it) in a faint light, and a small tick at [from]. */
@Composable
internal fun TrafficRangeBar(from: Double, to: Double?, color: Color, modifier: Modifier = Modifier) {
    val rest = Theme[colors][stroke]
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val thick = 2.dp.toPx()
        val y = (size.height - thick) / 2
        val round = CornerRadius(thick / 2)
        drawRoundRect(rest, topLeft = Offset(0f, y), size = Size(size.width, thick), cornerRadius = round)
        magpieFromStart {
            val start = (size.width * from.coerceIn(0.0, 1.0)).toFloat()
            if (to != null && to > from) {
                val end = (size.width * to.coerceIn(0.0, 1.0)).toFloat()
                drawRoundRect(color.fade(0.45f), topLeft = Offset(start, y), size = Size((end - start).coerceAtLeast(thick), thick), cornerRadius = round)
            }
            val x = (start - thick / 2).coerceAtMost(size.width - thick).coerceAtLeast(0f)
            drawRoundRect(color, topLeft = Offset(x, 0f), size = Size(thick, size.height), cornerRadius = round)
        }
    }
}

/** A quiet note under what it is about. */
@Composable
internal fun TrafficFootnote(note: String, modifier: Modifier = Modifier) = MagpieQuiet(note, modifier.padding(top = 4.dp))
