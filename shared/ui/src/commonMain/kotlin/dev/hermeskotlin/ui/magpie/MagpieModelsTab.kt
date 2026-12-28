package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.ModelsModel
import dev.hermeskotlin.core.magpie.ModelsReply
import dev.hermeskotlin.core.magpie.ModelsSort
import dev.hermeskotlin.core.magpie.ascendingFirst
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.modelsHighlights
import dev.hermeskotlin.core.magpie.modelsSorted
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.ArrowUpDown
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.prompt
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.ReportSkeleton
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.home.lunaNight
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaIconTile
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.time.Clock
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val PERIODS = listOf(7, 30)

/** How many models the list opens with; the rest come with a tap. */
private const val MODELS_FIRST = 12

/** The Models tab: which model answers most, what is worth knowing of the others, and all of them in any order. */
@Composable
internal fun MagpieModelsTab() {
    var days by rememberSaveable { mutableStateOf(30) }
    val load = handbookKeep(rememberMagpie("usage-models", mapOf("days" to "$days")) { it.decodeMagpie<ModelsReply>() })
    MagpieLoaded(load, skeleton = { ReportSkeleton() }) { reply ->
        MagpieModelsView(reply, days = days, onDays = { days = it }, notes = load.notes, fetchedAt = load.fetchedAt)
    }
}

/** The Models tab drawn from its reply; [picked] is the model whose page is open. */
@Composable
internal fun MagpieModelsView(
    reply: ModelsReply,
    days: Int = reply.days,
    onDays: (Int) -> Unit = {},
    notes: List<String> = emptyList(),
    fetchedAt: String? = null,
    picked: String? = null,
) {
    var open by rememberSaveable { mutableStateOf(picked) }
    val models = reply.models
    val period: @Composable ColumnScope.() -> Unit = {
        MagpieChoices(PERIODS, days, onDays, { stringResource(Res.string.magpie_models_days, it) })
        MagpieNotes(notes)
    }
    if (models.isEmpty()) {
        HandbookNothing(MagpieTab.Models, stringResource(Res.string.magpie_models_none, reply.days), over = period)
        return
    }
    val onPick: (String) -> Unit = { open = it }
    MagpieTabScroll {
        period()
        ModelsLead(reply)
        if (isDesktop) {
            MagpieColumns(left = { WorthKnowing(models, onPick) }, right = { CostSpeed(models, onPick) })
            EveryModel(reply, onPick)
        } else {
            WorthKnowing(models, onPick)
            EveryModel(reply, onPick)
            CostSpeed(models, onPick)
        }
        Column(Modifier.padding(horizontal = HandbookInset).padding(top = 14.dp)) {
            if (reply.sample.rows > 0) {
                TrafficFootnote(stringResource(Res.string.moon_magpieb_models_sample, magpieCount(reply.sample.rows), magpieCount(reply.sample.of)))
            }
            TrafficFootnote(stringResource(Res.string.magpie_models_estimates))
            MagpieUpdated(fetchedAt, Modifier.padding(top = 4.dp))
        }
    }
    HandbookSheet(models.firstOrNull { it.model == open }, onDismiss = { open = null }) { MagpieModelPage(it, reply) }
}

/** The page's first sentence: who answered most, then of how many models and how many requests failed. */
@Composable
private fun ModelsLead(reply: ModelsReply) {
    val total = reply.totalCalls
    val most = reply.models.maxByOrNull { it.calls } ?: return
    val made = pluralStringResource(Res.plurals.moon_magpieb_models_used, reply.models.size, reply.models.size, reply.days)
    val failed = if (reply.totalErrors > 0 && total > 0) {
        stringResource(Res.string.moon_magpieb_models_failed, trafficRate(reply.totalErrors.toDouble() / total))
    } else {
        stringResource(Res.string.moon_magpieb_models_none_failed)
    }
    HandbookLead(
        pluralStringResource(Res.plurals.moon_magpieb_models_lead, handbookMany(total), most.label, trafficRate(partOf(most.calls, total)), magpieCount(total)),
        line = "$made $failed",
    )
}

private fun partOf(n: Long, total: Long): Double? = if (total > 0) n.toDouble() / total else null

/** The models that stand out, each with what for. Nothing where too few requests were timed to say. */
@Composable
private fun WorthKnowing(models: List<ModelsModel>, onPick: (String) -> Unit) {
    val best = remember(models) { modelsHighlights(models) }
    if (best.fastestStart == null && best.fastestOutput == null && best.cheapest == null && best.mostFailed == null) return
    val median = stringResource(Res.string.magpie_models_median)
    val average = stringResource(Res.string.magpie_models_average)
    HandbookPart(stringResource(Res.string.moon_magpieb_worth_knowing)) {
        best.fastestStart?.let { m ->
            HandbookRow(
                m.label,
                line = stringResource(Res.string.magpie_models_fastest_start),
                figure = magpieDuration(m.firstToken),
                under = if (m.firstTokenIsMedian) median else average,
                onClick = { onPick(m.model) },
            )
        }
        best.fastestOutput?.let { m ->
            HandbookRow(
                m.label,
                line = stringResource(Res.string.magpie_models_fastest_output),
                figure = trafficTps(m.speed),
                under = if (m.speedIsMedian) median else average,
                onClick = { onPick(m.model) },
            )
        }
        best.cheapest?.let { m ->
            HandbookRow(
                m.label,
                line = stringResource(Res.string.moon_magpieb_models_cheapest),
                figure = magpieUsd(m.costPer1k),
                under = stringResource(Res.string.moon_magpieb_per_thousand),
                onClick = { onPick(m.model) },
            )
        }
        best.mostFailed?.let { m ->
            HandbookRow(
                m.label,
                line = stringResource(Res.string.moon_magpieb_models_failed_most),
                figure = trafficRate(m.failRate),
                under = stringResource(Res.string.magpie_models_failures_of, magpieCount(m.errors), magpieCount(models.sumOf { it.errors })),
                onClick = { onPick(m.model) },
            )
        }
    }
}

// Every model, in the order of what one wants to know.

private fun ModelsSort.label(): StringResource = when (this) {
    ModelsSort.Name -> Res.string.magpie_models_col_model
    ModelsSort.Requests -> Res.string.magpie_models_requests
    ModelsSort.Tokens -> Res.string.magpie_models_tokens
    ModelsSort.Cost -> Res.string.magpie_models_cost
    ModelsSort.PerThousand -> Res.string.magpie_models_col_per_thousand
    ModelsSort.Cache -> Res.string.magpie_models_col_cache
    ModelsSort.FirstToken -> Res.string.magpie_models_first_token
    ModelsSort.Speed -> Res.string.magpie_models_col_speed
    ModelsSort.Errors -> Res.string.magpie_models_errors
}

/** What [m] comes to in this order, as it's written. */
private fun ModelsSort.cell(m: ModelsModel): String = when (this) {
    ModelsSort.Name -> m.label
    ModelsSort.Requests -> magpieCount(m.calls)
    ModelsSort.Tokens -> magpieCount(m.tokens)
    ModelsSort.Cost -> magpieUsd(m.cost)
    ModelsSort.PerThousand -> magpieUsd(m.costPer1k)
    ModelsSort.Cache -> magpiePercent(m.cacheHit, 1)
    ModelsSort.FirstToken -> magpieDuration(m.firstToken)
    ModelsSort.Speed -> trafficTps(m.speed)
    ModelsSort.Errors -> if (m.errors > 0) trafficRate(m.failRate) else "0"
}

/** The same as a number, for the line that sets one model beside the others; null where nobody measured it. */
private fun ModelsSort.amount(m: ModelsModel): Double? = when (this) {
    ModelsSort.Name -> null
    ModelsSort.Requests -> m.calls.toDouble()
    ModelsSort.Tokens -> m.tokens.toDouble()
    ModelsSort.Cost -> m.cost
    ModelsSort.PerThousand -> m.costPer1k
    ModelsSort.Cache -> m.cacheHit
    ModelsSort.FirstToken -> m.firstToken
    ModelsSort.Speed -> m.speed
    ModelsSort.Errors -> m.failRate
}

@Composable
private fun EveryModel(reply: ModelsReply, onPick: (String) -> Unit) {
    val models = reply.models
    var sort by rememberSaveable { mutableStateOf(ModelsSort.Requests) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }
    val rows = remember(models, sort, ascending) { modelsSorted(models, sort, ascending) }
    val choose: (ModelsSort) -> Unit = { s ->
        if (s == sort) ascending = !ascending else {
            sort = s
            ascending = s.ascendingFirst
        }
    }
    HandbookPart(
        stringResource(Res.string.magpie_models_all),
        count = models.size,
        end = { HandbookOrder(ModelsSort.entries, sort, choose, { stringResource(it.label()) }, ascending = ascending) },
    ) {
        val shown = if (all) rows else rows.take(MODELS_FIRST)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 720.dp) {
                ModelsTable(shown, sort, ascending, choose, onPick)
            } else {
                val whole = models.sumOf { sort.amount(it) ?: 0.0 }
                // A share of the cache is a share of the whole already; anything else is set beside the largest.
                val most = if (sort == ModelsSort.Cache) 1.0 else models.maxOf { sort.amount(it) ?: 0.0 }
                Column { shown.forEach { ModelsRow(it, sort, whole, most) { onPick(it.model) } } }
            }
        }
        if (rows.size > MODELS_FIRST) {
            HandbookMore(all, rows.size) { all = !all }
        }
        if (reply.more > 0) HandbookWords(stringResource(Res.string.magpie_models_more_not_listed, reply.more), ink = Theme[colors][textTertiary])
    }
}

/** One model of the list on a phone: what the list is in the order of at its end, the rest of what counts in a line under it. */
@Composable
private fun ModelsRow(m: ModelsModel, sort: ModelsSort, whole: Double, most: Double, onClick: () -> Unit) {
    val amount = sort.amount(m)
    val timed = sort == ModelsSort.FirstToken || sort == ModelsSort.Speed
    val facts = listOfNotNull(
        if (sort == ModelsSort.Requests) null else handbookRequests(m.calls),
        if (sort == ModelsSort.Cost) null else magpieUsd(m.cost),
        if (sort == ModelsSort.FirstToken) null else m.firstToken?.let { stringResource(Res.string.moon_magpieb_first_after, magpieDuration(it)) },
        if (sort == ModelsSort.Speed) null else m.speed?.let(::trafficTps),
        if (timed && m.sample in 1..4) pluralStringResource(Res.plurals.moon_magpieb_models_timed, m.sample, m.sample) else null,
    )
    HandbookRow(
        m.label,
        line = facts.joinToString(", "),
        figure = if (sort == ModelsSort.Name) null else sort.cell(m),
        under = when (sort) {
            ModelsSort.Requests, ModelsSort.Tokens, ModelsSort.Cost -> trafficRate(if (whole > 0 && amount != null) amount / whole else null)
            ModelsSort.FirstToken -> m.ttftP90?.let { stringResource(Res.string.moon_magpieb_ninety, magpieDuration(it)) }
            ModelsSort.Errors -> stringResource(Res.string.magpie_models_n_failed, magpieCount(m.errors))
            else -> null
        },
        share = amount?.takeIf { most > 0 }?.let { it / most },
        tone = if (sort == ModelsSort.Errors && m.errors > 0) MagpieTone.Bad else MagpieTone.Neutral,
        onClick = onClick,
    )
}

private val TABLE_COLUMNS = ModelsSort.entries.filter { it != ModelsSort.Name }

/** How many of the wide table's number columns the models' names take. */
private const val NAME_COLUMN = 2.6f

/** The same list where there is room for all of its figures: one line a model, a column for each, a tap on its head to sort. */
@Composable
private fun ModelsTable(rows: List<ModelsModel>, sort: ModelsSort, ascending: Boolean, choose: (ModelsSort) -> Unit, onPick: (String) -> Unit) {
    val gap = Arrangement.spacedBy(12.dp)
    val figures = Theme[typography][bodySmall].magpieFigures()
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = HandbookInset), horizontalArrangement = gap) {
            MagpieHeadCell(stringResource(ModelsSort.Name.label()), Modifier.weight(NAME_COLUMN), end = false, sorted = sort == ModelsSort.Name, ascending = ascending) { choose(ModelsSort.Name) }
            TABLE_COLUMNS.forEach { c ->
                MagpieHeadCell(stringResource(c.label()), Modifier.weight(1f), sorted = sort == c, ascending = ascending) { choose(c) }
            }
        }
        rows.forEach { m ->
            // So many figures so far apart are only kept in line by one drawn under them.
            MagpieDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .magpieKey { onPick(m.model) }
                    .heightIn(min = maxOf(44.dp, MinTouchTarget))
                    .padding(horizontal = LunaRowInset),
                horizontalArrangement = gap,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    m.label,
                    style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium),
                    color = Theme[colors][text],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(NAME_COLUMN),
                )
                TABLE_COLUMNS.forEach { c ->
                    Text(
                        c.cell(m),
                        style = figures,
                        color = when {
                            c == ModelsSort.Errors && m.errors > 0 -> Theme[colors][danger]
                            c == sort -> Theme[colors][text]
                            else -> Theme[colors][textSecondary]
                        },
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

// Cost against speed.

@Composable
private fun CostSpeed(models: List<ModelsModel>, onPick: (String) -> Unit) {
    var byTps by rememberSaveable { mutableStateOf(true) }
    val points = models.filter { it.costPer1k != null && (if (byTps) it.speed else it.firstToken) != null }
    HandbookPart(
        stringResource(if (byTps) Res.string.magpie_models_cost_speed else Res.string.magpie_models_cost_first),
        line = when {
            points.isEmpty() -> null
            points.size < models.size -> stringResource(Res.string.magpie_models_plotted, points.size, models.size)
            else -> stringResource(Res.string.magpie_models_scatter_hint)
        },
    ) {
        MagpieChoices(listOf(true, false), byTps, { byTps = it }, {
            stringResource(if (it) Res.string.magpie_models_axis_speed else Res.string.magpie_models_axis_first)
        })
        if (points.isEmpty()) {
            HandbookWords(stringResource(Res.string.magpie_models_no_scatter))
        } else {
            Column(Modifier.padding(horizontal = HandbookInset)) {
                Scatter(points, byTps, onPick)
                TrafficFootnote(stringResource(if (byTps) Res.string.magpie_models_axes_speed else Res.string.magpie_models_axes_first), Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Scatter(points: List<ModelsModel>, byTps: Boolean, onPick: (String) -> Unit) {
    // Cost per 1,000 requests spans decades: log10(1 + cost) keeps cheap and dear models both readable.
    val xs = points.map { log10(1 + (it.costPer1k ?: 0.0)) }
    val ys = points.map { if (byTps) it.speed ?: 0.0 else (it.firstToken ?: 0.0) / 1000 }
    val xMax = (xs.maxOrNull() ?: 1.0).coerceAtLeast(0.1) * 1.08
    val levels = remember(points, byTps) { modelsLevels(ys.maxOrNull() ?: 0.0) }
    val costs = remember(points) { modelsCosts(xMax) }
    val maxCalls = points.maxOf { it.calls }.coerceAtLeast(1).toDouble()
    val measurer = rememberTextMeasurer()
    val names = Theme[typography][caption].copy(color = Theme[colors][textSecondary])
    val small = Theme[typography][caption].magpieFigures().copy(color = Theme[colors][textTertiary])
    val levelWords = remember(levels, small, measurer) { levels.map { measurer.measure(modelsLevel(it, levels[1], byTps), small) } }
    val costWords = remember(costs, small, measurer) { costs.map { measurer.measure(modelsCost(it), small) } }
    val grid = Theme[colors][stroke]
    val lit = Theme[colors][accent]
    val night = lunaNight()
    val named = (if (points.size <= 8) points else points.sortedByDescending { it.calls }.take(6)).map { it.model }.toSet()
    val description = stringResource(if (byTps) Res.string.magpie_models_cost_speed else Res.string.magpie_models_cost_first)
    val density = LocalDensity.current
    val start = levelWords.maxOf { it.size.width } + with(density) { 10.dp.toPx() }
    val foot = costWords.maxOf { it.size.height } + with(density) { 10.dp.toPx() }
    // Room for the biggest bubble at either end.
    val room = with(density) { 20.dp.toPx() }
    val place = { size: Size, i: Int ->
        val base = size.height - foot
        Offset(start + room + (xs[i] / xMax).toFloat() * (size.width - start - 2 * room), base - (ys[i] / levels.last()).toFloat() * (base - room))
    }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height((if (points.size > 6) 240.dp else 200.dp) + with(density) { foot.toDp() })
            .semantics { contentDescription = description }
            .pointerInput(points, byTps, start, foot) {
                detectTapGestures { tap ->
                    points.indices.minByOrNull { (place(size.toSize(), it) - tap).getDistanceSquared() }?.let { onPick(points[it].model) }
                }
            },
    ) {
        val base = size.height - foot
        levels.forEachIndexed { i, level ->
            val y = base - (level / levels.last()).toFloat() * (base - room)
            drawLine(grid, Offset(start, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = if (i > 0) magpieDashes() else null)
            drawText(levelWords[i], topLeft = Offset(start - 10.dp.toPx() - levelWords[i].size.width, y - levelWords[i].size.height / 2f))
        }
        costs.forEachIndexed { i, cost ->
            val x = start + room + (log10(1 + cost) / xMax).toFloat() * (size.width - start - 2 * room)
            val wide = costWords[i].size.width
            drawLine(grid, Offset(x, base), Offset(x, base + 4.dp.toPx()), 1.dp.toPx())
            drawText(costWords[i], topLeft = Offset((x - wide / 2f).coerceAtMost(size.width - wide), base + 8.dp.toPx()))
        }
        val centers = points.indices.map { place(size, it) }
        val radii = points.map { 4.dp.toPx() + 14.dp.toPx() * sqrt(it.calls / maxCalls).toFloat() }
        // Small moons, lit from the upper left; the biggest first, so that small ones stay on top.
        points.indices.sortedByDescending { points[it].calls }.forEach { i ->
            val r = radii[i]
            val light = Brush.radialGradient(
                listOf(lit.fade(if (night) 0.92f else 0.14f), lit.fade(if (night) 0.22f else 0.58f)),
                center = centers[i] + Offset(-0.42f * r, -0.46f * r),
                radius = 1.7f * r,
            )
            drawCircle(light, r, centers[i])
            drawCircle(lit.fade(0.45f), r, centers[i], style = Stroke(0.75.dp.toPx()))
        }
        // The busiest models' names first; one that would cover another name or another model's bubble is left out.
        val placed = mutableListOf<Rect>()
        val bubbles = points.indices.map { Rect(centers[it], radii[it] + 2.dp.toPx()) }
        points.indices.filter { points[it].model in named }.sortedByDescending { points[it].calls }.forEach { i ->
            val laid = measurer.measure(points[i].label.let { if (it.length > 28) it.take(27) + "…" else it }, names)
            val wide = laid.size.width.toFloat()
            val tall = laid.size.height.toFloat()
            val top = (centers[i].y - tall / 2).coerceIn(0f, (base - tall).coerceAtLeast(0f))
            val clear = radii[i] + 5.dp.toPx()
            val spot = listOf(centers[i].x + clear, centers[i].x - clear - wide)
                .filter { it >= start && it + wide <= size.width }
                .map { Rect(it, top, it + wide, top + tall) }
                .firstOrNull { rect -> placed.none { it.overlaps(rect) } && bubbles.indices.none { b -> b != i && bubbles[b].overlaps(rect) } }
            if (spot != null) {
                placed += spot
                drawText(laid, topLeft = spot.topLeft)
            }
        }
    }
}

/** Where a chart's lines stand: from nothing up to at least [most] in round steps, two to four of them, with the least room left over. */
internal fun modelsLevels(most: Double): List<Double> {
    if (!(most > 0) || most.isInfinite()) return listOf(0.0, 1.0)
    val unit = 10.0.pow(floor(log10(most / 4)))
    val fits = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * unit to ceil(most / (it * unit) - 0.001).toInt() }.filter { (_, steps) -> steps in 2..4 }
    // Of two that end alike, the one with fewer lines.
    val (step, steps) = fits.minWith(compareBy<Pair<Double, Int>>({ (step, steps) -> step * steps }, { (_, steps) -> steps }))
    return (0..steps).map { it * step }
}

/** A line's [level] in words, as exact as a [step] from one to the next needs. */
private fun modelsLevel(level: Double, step: Double, byTps: Boolean): String {
    val digits = (0..2).firstOrNull { abs(step * 10.0.pow(it) - (step * 10.0.pow(it)).roundToLong()) < 1e-6 } ?: 3
    val figure = if (level == 0.0) "0" else magpieFixed(level, digits)
    return if (byTps || level == 0.0) figure else "$figure s"
}

/** The costs named under a chart that reaches [end] on its log scale: nothing, then the powers of ten and what else is round and has room. */
internal fun modelsCosts(end: Double): List<Double> {
    val named = mutableListOf(0.0)
    listOf(1.0 to 0.11, 5.0 to 0.2, 2.0 to 0.2).forEach { (part, apart) ->
        for (power in 5 downTo -2) {
            val cost = part * 10.0.pow(power)
            val at = log10(1 + cost) / end
            if (at <= 1 && named.size < 5 && named.all { abs(log10(1 + it) / end - at) >= apart }) named += cost
        }
    }
    return named.sorted()
}

private fun modelsCost(cost: Double): String = if (cost == 0.0 || cost >= 1) "$" + magpieCount(cost.roundToLong()) else magpieUsd(cost)

// One model's page.

/** What one model did in the period: three facts under its name, its timings, its days, who served it and what went wrong. */
@Composable
internal fun MagpieModelPage(m: ModelsModel, reply: ModelsReply) {
    val copy = stringResource(Res.string.magpie_models_copy_id)
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(m.label, subtitle = m.model.takeIf { it != m.label }, trailing = { CopyButton(m.model, label = copy) })
        HandbookLeaf {
            HandbookFigures(
                listOf(
                    magpieCount(m.calls) to stringResource(Res.string.moon_magpieb_models_share, trafficRate(partOf(m.calls, reply.totalCalls))),
                    magpieUsd(m.cost) to (m.costPer1k?.let { stringResource(Res.string.magpie_models_per_thousand, magpieUsd(it)) } ?: stringResource(Res.string.magpie_models_cost)),
                    magpieDuration(m.firstToken) to stringResource(Res.string.moon_magpieb_to_first),
                ),
            )
            ModelsTimings(m, Modifier.padding(horizontal = HandbookInset).padding(top = 14.dp))
            ModelsDays(m, reply.labels)
            ModelsServed(m)
            if (m.efforts.isNotEmpty()) {
                HandbookPart(stringResource(Res.string.magpie_models_effort)) {
                    m.efforts.forEach { MagpieKeyValue(it.id, magpieCount(it.n), Modifier.padding(horizontal = HandbookInset)) }
                }
            }
            ModelsFailures(m, reply.sample.rows)
        }
    }
}

@Composable
private fun ModelsTimings(m: ModelsModel, modifier: Modifier) {
    val ninety: @Composable (Double?) -> String? = { slow -> slow?.let { stringResource(Res.string.moon_magpieb_ninety, magpieDuration(it)) } }
    Column(modifier) {
        MagpieKeyValue(stringResource(Res.string.magpie_models_first_token), listOfNotNull(magpieDuration(m.firstToken), ninety(m.ttftP90)).joinToString(", "))
        MagpieKeyValue(
            stringResource(Res.string.magpie_models_output_speed),
            listOfNotNull(trafficTps(m.speed), m.tpsP90?.let { stringResource(Res.string.moon_magpieb_tenth_over, trafficTps(it)) }).joinToString(", "),
        )
        MagpieKeyValue(stringResource(Res.string.magpie_models_whole), listOfNotNull(magpieDuration(m.msP50), ninety(m.msP90)).joinToString(", "))
        MagpieKeyValue(
            stringResource(Res.string.magpie_models_errors),
            if (m.errors > 0) listOf(stringResource(Res.string.magpie_models_n_failed, magpieCount(m.errors)), trafficRate(m.failRate)).joinToString(", ")
            else stringResource(Res.string.moon_magpieb_none),
            tone = if (m.errors > 0) MagpieTone.Bad else MagpieTone.Neutral,
        )
        if (m.canceled > 0) MagpieKeyValue(stringResource(Res.string.magpie_routing_c_canceled).replaceFirstChar { it.uppercase() }, magpieCount(m.canceled))
        MagpieKeyValue(stringResource(Res.string.magpie_models_tokens), magpieCount(m.tokens))
        if (m.cacheHit != null) MagpieKeyValue(stringResource(Res.string.magpie_models_col_cache), magpiePercent(m.cacheHit, 1))
        if (m.sample in 1..4) {
            Text(
                pluralStringResource(Res.plurals.moon_magpieb_models_timed, m.sample, m.sample).replaceFirstChar { it.uppercase() },
                style = Theme[typography][caption],
                color = Theme[colors][textTertiary],
            )
        }
    }
}

/** The model's days as moons; with only a day or two of requests, they are named instead. */
@Composable
private fun ModelsDays(m: ModelsModel, labels: List<String>) {
    val day: (Int) -> String = { i -> labels.getOrNull(i) ?: "${i + 1}" }
    val busy = m.trend.indices.filter { m.trend[it] > 0 }
    HandbookPart(stringResource(Res.string.magpie_models_per_day)) {
        when {
            busy.size >= 3 -> {
                var picked by remember(m) { mutableStateOf<Int?>(null) }
                HandbookMoons(m.trend, picked, { picked = it }, { stringResource(Res.string.magpie_models_day_requests, day(it), magpieCount(m.trend[it].toLong())) })
                val shown = picked
                val most = busy.maxBy { m.trend[it] }
                HandbookWords(
                    if (shown != null) stringResource(Res.string.magpie_models_day_requests, day(shown), handbookRequests(m.trend[shown].toLong()))
                    else pluralStringResource(Res.plurals.moon_magpieb_moons_requests, handbookMany(m.trend[most].toLong()), day(most), magpieCount(m.trend[most].toLong())),
                )
            }
            busy.isNotEmpty() -> {
                val named = busy.map { stringResource(Res.string.magpie_models_day_requests, day(it), magpieCount(m.trend[it].toLong())) }.joinToString(", ")
                HandbookWords(stringResource(Res.string.magpie_models_only_days, named))
            }
            else -> HandbookWords(stringResource(Res.string.magpie_models_no_requests))
        }
    }
}

@Composable
private fun ModelsServed(m: ModelsModel) {
    HandbookPart(stringResource(Res.string.magpie_models_served_by)) {
        if (m.providers.isEmpty()) HandbookWords(stringResource(Res.string.magpie_models_no_providers))
        m.providers.forEach { p ->
            HandbookRow(
                p.label,
                figure = magpieCount(p.calls),
                under = trafficRate(partOf(p.calls, m.calls)),
                share = partOf(p.calls, m.calls),
                line = listOfNotNull(
                    p.ttftMs?.let { stringResource(Res.string.moon_magpieb_first_after, magpieDuration(it)) },
                    p.tps?.let(::trafficTps),
                    p.errors.takeIf { it > 0 }?.let { stringResource(Res.string.magpie_models_n_failed, magpieCount(it)) },
                ).joinToString(", ").ifBlank { null },
            )
        }
    }
    if (m.gateway.isNotEmpty()) {
        HandbookPart(stringResource(Res.string.magpie_models_across_magpie)) {
            m.gateway.forEach { g ->
                MagpieKeyValue(g.provider + (if (g.variant.isNotBlank()) " (${g.variant})" else ""), trafficTps(g.tps), Modifier.padding(horizontal = HandbookInset))
            }
        }
    }
}

@Composable
private fun ModelsFailures(m: ModelsModel, sampleRows: Long) {
    HandbookPart(stringResource(Res.string.magpie_models_latest_failures)) {
        if (m.recentErrors.isEmpty()) {
            HandbookWords(stringResource(Res.string.moon_magpieb_models_no_failure, magpieCount(minOf(sampleRows, m.calls))))
        }
        m.recentErrors.forEach { e ->
            HandbookRow(
                listOf(e.status, e.type).filter { it.isNotBlank() }.joinToString(", ").ifEmpty { stringResource(Res.string.magpie_models_no_detail) },
                line = listOf(e.provider, e.text).filter { it.isNotBlank() }.joinToString(": ").ifEmpty { null },
                lines = 4,
                stamp = magpieAgo(e.t),
            )
        }
    }
}

// What the handbook pages of Magpie share (this one, the catalogue, providers, routing, agents, the library, the
// playground, voice, the gateway and tools): sentences and rows that stand on the page itself, days as moons, an order
// as steps. Panes, notices, choices and lines of settings are MagpieKit's.

/** How far in from a tab's body its words stand: on the page's margin, whatever the body itself leaves at its sides. */
internal val HandbookInset: Dp = (PageGutter - MagpieGutter).coerceAtLeast(0.dp)

/** Between a row's mark and its words. */
private val HandbookMarkGap = 14.dp

/**
 * [load] with the reply that was shown before it while its own is on its way or can't be read: picking another period
 * keeps the page and what picks the period in place, under what went wrong if something did.
 */
@Composable
internal fun <T : Any> handbookKeep(load: MagpieLoad<T>): MagpieLoad<T> {
    val held = remember { HandbookHeld<T>() }
    if (load.value != null) held.item = load.value
    val last = held.item
    return if (load.value == null && last != null) load.copy(value = last) else load
}

/** [n] as the quantity a plural is picked by. */
internal fun handbookMany(n: Long): Int = n.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

/** "1 request", "2.2K requests". */
@Composable
internal fun handbookRequests(n: Long): String = pluralStringResource(Res.plurals.magpie_providers_requests, handbookMany(n), magpieCount(n))

/** How a page opens: what it comes to, as a sentence in the serif, then a quiet [line] of what that is made of. */
@Composable
internal fun HandbookLead(says: String, modifier: Modifier = Modifier, line: String? = null) {
    Column(modifier.fillMaxWidth().padding(horizontal = HandbookInset).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(says, style = Theme[typography][title], color = Theme[colors][text], modifier = Modifier.semantics { heading() })
        if (!line.isNullOrBlank()) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
}

/** How a page opens that comes to one number: that [figure] in the serif at its largest, then in [words] what it counts. */
@Composable
internal fun HandbookBig(figure: String, words: String, modifier: Modifier = Modifier) {
    LunaHermesStat(figure, words, modifier.fillMaxWidth().padding(horizontal = HandbookInset).padding(top = 8.dp), big = true, captionLines = 6)
}

/** What a thing's page says of it first, in the serif a step under its title. */
@Composable
internal fun HandbookSays(words: String, modifier: Modifier = Modifier) {
    Text(words, style = Theme[typography][section], color = Theme[colors][text], modifier = modifier.fillMaxWidth().padding(horizontal = HandbookInset, vertical = 4.dp))
}

/** A quiet sentence on the page's margin. */
@Composable
internal fun HandbookWords(words: String, modifier: Modifier = Modifier, ink: Color = Theme[colors][textSecondary]) {
    Text(words, style = Theme[typography][bodySmall], color = ink, modifier = modifier.fillMaxWidth().padding(horizontal = HandbookInset, vertical = 4.dp))
}

/** What someone asked, in the serif: a line or two as a headline, a step smaller the more there is to read. */
@Composable
internal fun HandbookAsked(words: String, modifier: Modifier = Modifier) {
    val step = when {
        words.length <= 90 -> prompt
        words.length <= 260 -> dev.hermeskotlin.designsystem.heading
        else -> section
    }
    Text(words, style = Theme[typography][step], color = Theme[colors][text], modifier = modifier)
}

/**
 * A part of a page: its [name] in the serif with how many it holds after it, what changes the part at the [end] of that
 * line, a quiet [line] under it, then what is in it.
 */
@Composable
internal fun HandbookPart(
    name: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    line: String? = null,
    end: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = HandbookInset),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(name, Modifier.weight(1f, fill = false).alignByBaseline())
                if (count != null) Text("$count", style = Theme[typography][caption], color = Theme[colors][textMuted], maxLines = 1, modifier = Modifier.alignByBaseline())
            }
            if (end != null) Box(Modifier.magpieLevel().widthIn(max = 200.dp)) { end() }
        }
        if (line != null) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = HandbookInset))
        content()
    }
}

/**
 * A row that stands on the page: what it is ([name]) and at the line's end what counts about it, a [figure] in [tone] or
 * a quiet [stamp] of when it was. Under them a quiet [line], and a quiet word [under] the figure. With a [share] a fine
 * line runs under the name first, as long as the thing's part of the whole, and an id of it stands there in [code] type.
 * [trouble] says what is wrong with it, in the ink of what broke, or of what only [waits] for the user, and the [foot] is
 * what one can do about that. A [mark] stands in the column before the words and [end] after them; a [dim] one is there
 * but not in use. With [onClick] the whole row takes the tap.
 */
@Composable
internal fun HandbookRow(
    name: String,
    modifier: Modifier = Modifier,
    line: String? = null,
    lines: Int = 2,
    figure: String? = null,
    tone: MagpieTone = MagpieTone.Neutral,
    stamp: String? = null,
    under: String? = null,
    share: Double? = null,
    code: String? = null,
    trouble: String? = null,
    waits: Boolean = false,
    dim: Boolean = false,
    onClick: (() -> Unit)? = null,
    mark: (@Composable () -> Unit)? = null,
    foot: (@Composable () -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
) {
    val quiet = Theme[typography][bodySmall].magpieFigures()
    val faint = Theme[colors][textTertiary]
    val tall = share != null || trouble != null || foot != null || (mark != null && lines > 3 && !line.isNullOrBlank())
    Row(
        modifier
            .fillMaxWidth()
            .magpieRow(onClick)
            // A foot is a link, whose touch target brings room of its own.
            .padding(top = 9.dp, bottom = if (foot == null) 9.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(HandbookMarkGap),
        verticalAlignment = if (tall) Alignment.Top else Alignment.CenterVertically,
    ) {
        mark?.invoke()
        // At the top of a tall row the first line of words stands level with the middle of its mark.
        Column(Modifier.weight(1f).padding(top = if (tall && mark != null) 3.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    name,
                    style = lunaRowWords,
                    color = if (dim) Theme[colors][textSecondary] else Theme[colors][text],
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
                if (figure != null) {
                    Text(figure, style = lunaRowWords.magpieFigures(), color = if (dim) faint else tone.textColor(), maxLines = 1, modifier = Modifier.alignByBaseline())
                } else if (stamp != null) {
                    Text(stamp, style = quiet, color = faint, maxLines = 1, modifier = Modifier.alignByBaseline())
                }
            }
            if (share != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    MagpieMeter(share, Modifier.weight(1f), tone = if (tone == MagpieTone.Warn || tone == MagpieTone.Bad) tone else MagpieTone.Accent, height = 2.dp)
                    // Lines of one length, so that they can be read against each other, whatever stands after them.
                    if (under != null) Text(under, style = quiet, color = faint, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.widthIn(min = 56.dp))
                }
            }
            // The word under the figure stands at the end of the first line there is under the name.
            val beside: @Composable () -> Unit = {
                if (under != null && share == null) Text(under, style = quiet, color = faint, textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.widthIn(max = 150.dp))
            }
            if (code != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(code, style = Theme[typography][dev.hermeskotlin.designsystem.code], color = faint, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    beside()
                }
            }
            if (!line.isNullOrBlank() || (code == null && under != null && share == null)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(line.orEmpty(), style = quiet, color = faint, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (code == null) beside()
                }
            }
            if (trouble != null) Text(trouble, style = Theme[typography][bodySmall], color = Theme[colors][if (waits) eclipse else danger], maxLines = 5, overflow = TextOverflow.Ellipsis)
            foot?.invoke()
        }
        end?.invoke()
    }
}

/**
 * A line of a ledger that stands on the page: when it was ([at], as the plugin writes times) in the column on the left,
 * what it was, a quiet [line] under it and at the end its [figure]. With [onClick] the whole line takes the tap.
 */
@Composable
internal fun HandbookLedger(
    at: String,
    name: String,
    modifier: Modifier = Modifier,
    line: String? = null,
    lines: Int = 2,
    figure: String? = null,
    onClick: (() -> Unit)? = null,
) {
    LedgerRow(
        handbookStamp(at),
        name,
        if (onClick != null) modifier.magpieKey(onClick = onClick) else modifier.semantics(mergeDescendants = true) {},
        detail = line,
        detailLines = lines,
        gutter = if (onClick != null) LunaRowInset else 0.dp,
        mark = if (figure == null) null else ({ Text(figure, style = lunaRowWords.magpieFigures(), color = Theme[colors][text], maxLines = 1) }),
    )
}

/** When something was, as short as a ledger's column of times: the clock for today, the weekday within the week, the day this year, the month before that. */
internal fun handbookStamp(at: LocalMoment, now: LocalMoment, use24Hour: Boolean, words: TimeWords = TimeWords.current): String =
    // A list that isn't grouped by days has no heading to tell yesterday's clock from today's.
    if (now.epochDay - at.epochDay == 1L) words.weekdaysShort[at.dayOfWeek - 1] else ledgerTime(at, now, use24Hour, words)

/** [handbookStamp] of a time the plugin wrote; empty where it wrote none. */
@Composable
internal fun handbookStamp(at: String): String {
    val use24Hour = uses24HourClock()
    val then = magpieInstant(at)?.toEpochMilliseconds() ?: return ""
    return handbookStamp(localMoment(then), localMoment(Clock.System.now().toEpochMilliseconds()), use24Hour)
}

/** A row's mark: a glyph with nothing behind it, the words after it as far in as on the app's other pages. */
@Composable
internal fun HandbookMark(icon: ImageVector) {
    Box(Modifier.padding(end = LunaMarkGap - HandbookMarkGap)) { LunaIconTile(icon) }
}

/** The same room for a small moon, which says how the row's thing stands. */
@Composable
internal fun HandbookMoon(lit: Float, tone: PhaseTone = PhaseTone.Lit) {
    Box(Modifier.padding(end = LunaMarkGap - HandbookMarkGap).size(LunaMarkColumn), contentAlignment = Alignment.Center) { PhaseMark(lit, size = 16.dp, tone = tone) }
}

/** Two to four figures that say most about a thing, in the serif over what they count, side by side while they fit. */
@Composable
internal fun HandbookFigures(figures: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    TrafficGrid(figures, modifier.padding(horizontal = HandbookInset), minWidth = 84.dp, maxPerRow = 4, spacing = 14.dp, rowSpacing = 14.dp) { (figure, words), each ->
        LunaHermesStat(figure, words, each, captionLines = 3)
    }
}

/**
 * How much is used of something that runs out, such as a window of a quota: its [name], the [value] at the line's end, a
 * fine line under them as long as the [used] part (of 1), and a quiet [line] of when it starts again. Only a [tone] that
 * warns takes a colour.
 */
@Composable
internal fun HandbookUsed(name: String, value: String, used: Double?, modifier: Modifier = Modifier, tone: MagpieTone = MagpieTone.Neutral, line: String? = null) {
    val quiet = Theme[typography][bodySmall].magpieFigures()
    val warns = tone == MagpieTone.Warn || tone == MagpieTone.Bad
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(name, style = quiet, color = Theme[colors][textSecondary], modifier = Modifier.weight(1f).alignByBaseline())
            Text(value, style = quiet.copy(fontWeight = FontWeight.Medium), color = if (warns) tone.textColor() else Theme[colors][text], modifier = Modifier.alignByBaseline())
        }
        if (used != null) MagpieMeter(used, tone = if (warns) tone else MagpieTone.Accent, height = 2.dp)
        if (!line.isNullOrBlank()) Text(line, style = quiet, color = Theme[colors][textTertiary])
    }
}

/**
 * What a list is in the order of, in words that open its other orders. For a list that also turns round, picking the
 * order it has already turns it, and the arrow says which way it runs ([ascending]).
 */
@Composable
internal fun <T> HandbookOrder(options: List<T>, chosen: T, onChoose: (T) -> Unit, name: @Composable (T) -> String, ascending: Boolean? = null) =
    HandbookPick(
        options, chosen, onChoose, name,
        spoken = stringResource(Res.string.moon_magpieb_order, name(chosen)),
        icon = Glyphs.ArrowUpDown,
        end = when (ascending) {
            null -> Glyphs.ArrowUpDown
            true -> Glyphs.ArrowUp
            false -> Glyphs.ArrowDown
        },
    )

/**
 * What of a list one sees, in words that open the other choices: each with its [icon] and [count], how many it would
 * show. [spoken] is the choice as a screen reader says it; words [atStart] of a line open their menu from there.
 */
@Composable
internal fun <T> HandbookPick(
    options: List<T>,
    chosen: T,
    onChoose: (T) -> Unit,
    name: @Composable (T) -> String,
    spoken: String,
    icon: ImageVector,
    end: ImageVector = icon,
    atStart: Boolean = false,
    count: (T) -> Int? = { null },
) {
    var open by remember { mutableStateOf(false) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        alignment = if (atStart) AnchorAlignment.Start else AnchorAlignment.End,
        items = { options.forEach { each -> MenuChoice(name(each), icon, selected = each == chosen, onClick = { onChoose(each) }, count = count(each)) } },
    ) {
        MagpieLink(name(chosen), onClick = { open = true }, modifier = Modifier.semantics { contentDescription = spoken }, icon = end)
    }
}

/** The end of a list that opened with its first rows: words that show all [count] of it, or the first ones again. */
@Composable
internal fun HandbookMore(all: Boolean, count: Int, onClick: () -> Unit) {
    MagpieLink(
        if (all) stringResource(Res.string.magpie_routing_show_fewer) else stringResource(Res.string.moon_magpieb_show_all, count),
        onClick,
        Modifier.padding(horizontal = HandbookInset),
    )
}

/** The end of a list too long to show at once: words that bring [next] more of it, and how far it has come. */
@Composable
internal fun HandbookNext(shown: Int, of: Int, next: Int, onClick: () -> Unit) {
    if (shown >= of) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = HandbookInset),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { MagpieLink(stringResource(Res.string.magpie_catalogue_show_more, minOf(next, of - shown)), onClick) }
        Text(
            stringResource(Res.string.moon_magpieb_shown_of, magpieCount(shown), magpieCount(of)),
            style = Theme[typography][bodySmall].magpieFigures(),
            color = Theme[colors][textTertiary],
        )
    }
}

/**
 * Words that open what stands under them in place, and close it again: a [name] with how many it holds, and a quiet
 * [line] of what that is. Whether it's [open] is kept by who calls it, where it can outlive the page.
 */
@Composable
internal fun HandbookFold(
    name: String,
    open: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    line: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = stringResource(if (open) Res.string.app_expanded else Res.string.app_collapsed)
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .magpieKey(onClick = onToggle)
                .semantics { stateDescription = state }
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = LunaRowInset, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = lunaRowWords, color = Theme[colors][text], modifier = Modifier.weight(1f, fill = false))
                if (count != null) Text(magpieCount(count), style = Theme[typography][bodySmall].magpieFigures(), color = Theme[colors][textMuted], maxLines = 1)
                UnstyledIcon(
                    Glyphs.ChevronDown,
                    contentDescription = null,
                    tint = Theme[colors][textTertiary],
                    modifier = Modifier.size(14.dp).rotate(if (open) 180f else 0f),
                )
            }
            if (!line.isNullOrBlank()) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        if (open) content()
    }
}

/** The rows of a part that is still being read: a name and a quieter line each, fainter down the list. */
@Composable
internal fun HandbookWaiting(rows: Int = 3, modifier: Modifier = Modifier) {
    val loading = stringResource(Res.string.app_loading)
    Column(modifier.fillMaxWidth().padding(horizontal = HandbookInset).semantics(mergeDescendants = true) { contentDescription = loading }) {
        repeat(rows) { i ->
            Column(Modifier.height(58.dp).alpha((1f - i * 0.2f).coerceAtLeast(0.2f)), verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically)) {
                Skeleton(Modifier.fillMaxWidth(WAITING_LINES[i % WAITING_LINES.size]).height(12.dp), CircleShape)
                Skeleton(Modifier.fillMaxWidth(WAITING_LINES[(i + 1) % WAITING_LINES.size] * 0.8f).height(9.dp), CircleShape)
            }
        }
    }
}

private val WAITING_LINES = listOf(0.56f, 0.8f, 0.42f)

/**
 * Days, or hours, as moons: the fuller, the more there was. [values] run from the oldest to the newest, line by line. A
 * tap on one picks it and another lets it go ([onPick]); [says] is what one comes to, for a screen reader.
 */
@Composable
internal fun HandbookMoons(values: List<Double>, picked: Int?, onPick: (Int?) -> Unit, says: @Composable (Int) -> String, modifier: Modifier = Modifier) {
    if (values.isEmpty()) return
    val most = values.max()
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val tall = MinTouchTarget
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = HandbookInset)) {
        // Seven to a line on a phone, as a calendar has them, each with room for a finger.
        val across = handbookMoonsAcross(values.size, (maxWidth / 44.dp).toInt())
        Column(Modifier.widthIn(max = 48.dp * across)) {
            values.indices.chunked(across).forEach { line ->
                Row(Modifier.fillMaxWidth()) {
                    line.forEach { i ->
                        val words = says(i)
                        Box(
                            Modifier
                                .weight(1f)
                                .height(tall)
                                .clip(shape)
                                .then(if (i == picked) Modifier.background(Theme[colors][surface3]) else Modifier)
                                .handCursor()
                                .clickable(role = Role.Button) { onPick(if (i == picked) null else i) }
                                .semantics {
                                    contentDescription = words
                                    selected = i == picked
                                },
                            contentAlignment = Alignment.Center,
                        ) { PhaseMark(handbookLit(values[i], most), size = if (across > 8) 26.dp else 32.dp) }
                    }
                    repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** A day that the plugin writes as "2026-01-12", in the order and the words of the reader's language: "Jan 12". Anything else as it is. */
internal fun handbookDay(day: String, words: TimeWords = TimeWords.current): String {
    val parts = day.split('-')
    val month = parts.getOrNull(1)?.toIntOrNull()?.let { words.monthsShort.getOrNull(it - 1) } ?: return day
    val date = parts.getOrNull(2)?.toIntOrNull() ?: return day
    return fill(words.monthDay, month, date)
}

/** The day that was [back] days ago, as the reader says it: "Today", "Monday" within the week, "Jan 12" before that. */
internal fun handbookBack(back: Int, nowMillis: Long = Clock.System.now().toEpochMilliseconds()): String =
    dayHeading(localMoment(nowMillis - back * 86_400_000L), localMoment(nowMillis))

/** How many of [count] moons stand on a line with room for [room]: as many as fill every line, or all it holds where no number near that does. */
internal fun handbookMoonsAcross(count: Int, room: Int): Int {
    val most = room.coerceIn(1, 16)
    if (count <= most) return count.coerceAtLeast(1)
    return (most downTo (most + 1) / 2).firstOrNull { count % it == 0 } ?: most
}

/** How full the moon of [value] is beside that of the largest, [most]: dark for nothing, a sliver at least for something. */
internal fun handbookLit(value: Double, most: Double): Float = if (value <= 0 || most <= 0) 0f else (value / most).coerceIn(0.06, 1.0).toFloat()

/**
 * One step of an order that is read downwards: a small moon on the hairline that joins it to the one [before] it and the
 * one [after], then what it is. How much of the moon is [lit], and in which [tone], says how the step stands.
 */
@Composable
internal fun HandbookStep(
    lit: Float,
    modifier: Modifier = Modifier,
    tone: PhaseTone = PhaseTone.Lit,
    before: Boolean = true,
    after: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val line = Theme[colors][strokeStrong]
    val moon = 12.dp
    // Level with the middle of the first line of words, at the reader's text size.
    val middle = 8.dp + with(LocalDensity.current) { 11.sp.toDp() }
    Row(
        modifier.fillMaxWidth().drawBehind {
            val x = moon.toPx() / 2
            val at = if (layoutDirection == LayoutDirection.Rtl) size.width - x else x
            val clear = moon.toPx() / 2 + 5.dp.toPx()
            if (before) drawLine(line, Offset(at, 0f), Offset(at, (middle.toPx() - clear).coerceAtLeast(0f)), 1.dp.toPx())
            if (after) drawLine(line, Offset(at, middle.toPx() + clear), Offset(at, size.height), 1.dp.toPx())
        },
        horizontalArrangement = Arrangement.spacedBy(HandbookMarkGap),
    ) {
        Box(Modifier.height(middle * 2), contentAlignment = Alignment.Center) { PhaseMark(lit, size = moon, tone = tone) }
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
    }
}

/** What a [HandbookStep] says: what it is and at the line's end its [figure], a quiet [line] under it, then what is wrong with it. */
@Composable
internal fun HandbookStepWords(name: String, line: String? = null, figure: String? = null, trouble: String? = null, dim: Boolean = false) {
    val ink = if (dim) Theme[colors][textSecondary] else Theme[colors][text]
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, style = lunaRowWords, color = ink, modifier = Modifier.weight(1f).alignByBaseline())
        if (figure != null) Text(figure, style = lunaRowWords.magpieFigures(), color = ink, maxLines = 1, modifier = Modifier.alignByBaseline())
    }
    if (!line.isNullOrBlank()) Text(line, style = Theme[typography][bodySmall].magpieFigures(), color = Theme[colors][textTertiary])
    if (!trouble.isNullOrBlank()) Text(trouble, style = Theme[typography][bodySmall], color = Theme[colors][eclipse])
}

/** [names] one after another; after the [first] few, how many more there are: "a, b and 4 more". */
@Composable
internal fun handbookNames(names: List<String>, first: Int = 8): String {
    val more = names.size - first
    return if (more > 0) pluralStringResource(Res.plurals.moon_magpieb_and_more, more, names.take(first).joinToString(", "), more) else names.joinToString(", ")
}

/** A [sentence] that ends on a day: where the day brings a full stop of its own, as in "12. Jan.", that one is enough. */
internal fun handbookStop(sentence: String): String = if (sentence.endsWith("..")) sentence.dropLast(1) else sentence

/** Lines that belong together, such as the addresses of something: on the page's margin, with a [MagpieDivider] between them. */
@Composable
internal fun HandbookLines(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(vertical = 2.dp), content = content)

/** A line of a [HandbookFacts]: what it's about, what that is, and a quiet [line] on it. */
internal class HandbookFact(val name: String, val value: String, val line: String? = null, val tone: MagpieTone = MagpieTone.Neutral)

/** Facts or settings that belong together, with a hairline between them. */
@Composable
internal fun HandbookFacts(facts: List<HandbookFact>, modifier: Modifier = Modifier) {
    if (facts.isEmpty()) return
    HandbookLines(modifier) {
        facts.forEachIndexed { i, fact ->
            if (i > 0) MagpieDivider()
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}) {
                MagpieKeyValue(fact.name, fact.value, tone = fact.tone)
                if (!fact.line.isNullOrBlank()) Text(fact.line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(bottom = 6.dp))
            }
        }
    }
}

/**
 * Something to copy, such as an address or an id: what it is ([name], unless the part it's in says so), then it in code
 * type, and at the end the key that copies it ([copy] names that for a screen reader, where the name isn't enough).
 */
@Composable
internal fun HandbookCode(name: String?, value: String, modifier: Modifier = Modifier, copy: String? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (name != null) Text(name, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            CopyableOnDesktop { Text(value, style = Theme[typography][code], color = Theme[colors][text]) }
        }
        CopyButton(value, label = copy ?: name?.let { stringResource(Res.string.chat_copy_image_named, it) })
    }
}

/** What opens a [view] of Magpie's own dashboard in the browser; null where the reply names no address for it. */
@Composable
internal fun handbookMagpie(dashboardUrl: String, view: String? = null): (() -> Unit)? {
    val uri = LocalUriHandler.current
    if (!dashboardUrl.startsWith("http://") && !dashboardUrl.startsWith("https://")) return null
    val page = dashboardUrl.trimEnd('/') + if (view != null) "/?view=$view" else "/"
    return { runCatching { uri.openUri(page) } }
}

/** The way to Magpie's own dashboard, where what a page here shows is changed. */
@Composable
internal fun HandbookOut(dashboardUrl: String, view: String?, modifier: Modifier = Modifier, words: String = stringResource(Res.string.magpie_providers_open_magpie)) {
    val open = handbookMagpie(dashboardUrl, view) ?: return
    MagpieLink(words, open, modifier.padding(horizontal = HandbookInset), icon = Glyphs.ExternalLink)
}

/**
 * A tab with nothing in it yet, or one that Magpie couldn't read ([broken]): what picks or explains what it shows stays
 * where it is ([over]), the Moon and [words] under it.
 */
@Composable
internal fun HandbookNothing(
    tab: MagpieTab,
    words: String,
    over: @Composable ColumnScope.() -> Unit = {},
    broken: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(start = MagpieGutter, end = MagpieGutter, top = 4.dp), verticalArrangement = Arrangement.spacedBy(MagpieGap), content = over)
        Box(Modifier.weight(1f)) {
            EmptyState(
                if (broken) Glyphs.CloudOff else tab.icon,
                stringResource(if (broken) Res.string.magpie_load_failed else Res.string.magpie_empty),
                words,
                error = broken,
                action = action,
            )
        }
    }
}

/** What was there last: a period's reply while the next is read, or what a sheet is about while it slides away. */
private class HandbookHeld<T>(var item: T? = null)

/** The page of one thing, over the list it's in: open while there is an [item]. The [foot] stays in sight under what scrolls. */
@Composable
internal fun <T : Any> HandbookSheet(item: T?, onDismiss: () -> Unit, foot: @Composable ColumnScope.(T) -> Unit = {}, content: @Composable ColumnScope.(T) -> Unit) =
    HandbookOver(item, onDismiss) { about ->
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar().padding(bottom = 12.dp)) { content(about) }
        foot(about)
    }

/** The sheet of a [HandbookSheet] on its own, for a page whose foot and body share something: its [content] scrolls itself. */
@Composable
internal fun <T : Any> HandbookOver(item: T?, onDismiss: () -> Unit, content: @Composable ColumnScope.(T) -> Unit) {
    val held = remember { HandbookHeld<T>() }
    if (item != null) held.item = item
    val about = held.item
    BottomSheet(visible = item != null, onDismiss = onDismiss) { if (about != null) content(about) }
}

/** The key at the foot of a [HandbookSheet], from margin to margin. */
@Composable
internal fun HandbookKey(words: String, onClick: () -> Unit, variant: ButtonVariant = ButtonVariant.Primary, enabled: Boolean = true) {
    Button(
        words,
        onClick,
        Modifier.fillMaxWidth().padding(horizontal = SheetGutter).padding(top = 10.dp, bottom = 4.dp),
        variant = variant,
        size = ButtonSize.Large,
        enabled = enabled,
    )
}

/** What stands under the title of a page in a sheet: the parts of the tabs, their words on the sheet's own margin. */
@Composable
internal fun HandbookLeaf(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SheetGutter - HandbookInset), content = content)
}
