@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.ReplyDataCard
import dev.hermeskotlin.core.uicards4.OpenUiLang
import dev.hermeskotlin.core.uicards4.OpenUiLang.Value.Block
import dev.hermeskotlin.core.uicards4.OpenUiLang.Value.Bool
import dev.hermeskotlin.core.uicards4.OpenUiLang.Value.Num
import dev.hermeskotlin.core.uicards4.OpenUiLang.Value.Record
import dev.hermeskotlin.core.uicards4.UiFenceCards
import dev.hermeskotlin.core.uicards4.UiTone
import dev.hermeskotlin.core.uicards4.items
import dev.hermeskotlin.core.uicards4.text
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.icons.ArrowUpRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.hostOf
import kotlin.math.abs
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.text as textColor

internal class OpenUiActions(
    val send: ((String) -> Unit)?,
    val saved: JsonObject = JsonObject(emptyMap()),
    val save: ((String, JsonElement) -> Unit)? = null,
)

/** The one figure of a card that stands large and the block whose key is lit: a card has one of each at most. */
internal class OpenUiLeads(val figure: Block?, val key: Block?)

internal val LocalOpenUiLeads = compositionLocalOf { OpenUiLeads(null, null) }

/** The first figure leads. The lit key is that of the first form, else the first button that does no harm. */
internal fun openUiLeads(root: Block): OpenUiLeads {
    var figure: Block? = null
    var form: Block? = null
    var button: Block? = null
    fun walk(block: Block) {
        when (block.name) {
            "Stat" -> if (figure == null) figure = block
            "Form" -> if (form == null) form = block
            "Button" -> if (button == null && UiFenceCards.tone(block.string(2)) != UiTone.Bad) button = block
        }
        block.args.forEach { arg -> arg.items().forEach { if (it is Block) walk(it) } }
    }
    walk(root)
    return OpenUiLeads(figure, form ?: button)
}

/** A whole OpenUI card, on the pane it stands on. */
@Composable
internal fun OpenUiCard(root: Block, actions: OpenUiActions) {
    val leads = remember(root) { openUiLeads(root) }
    CompositionLocalProvider(LocalOpenUiLeads provides leads) { OpenUiView(root, actions) }
}

@Composable
internal fun OpenUiView(block: Block, actions: OpenUiActions, form: OpenUiFormState? = null) {
    val words = block.string(0)
    when (block.name) {
        "Stack" -> OpenUiColumn(block.children(0), actions, form, when (block.string(1)) { "s" -> 8.dp; "l" -> 24.dp; else -> ReplyCardGap })
        "Row" -> OpenUiRow(block, actions, form)
        "Grid" -> OpenUiGrid(block, actions, form)
        // A group: air parts it from the rest, and one the model marked has the sign of its kind beside it.
        "Card" -> {
            val tone = UiFenceCards.tone(block.string(1))
            if (tone == UiTone.Neutral) OpenUiColumn(block.children(0), actions, form) else CardMarked(tone) { OpenUiColumn(block.children(0), actions, form) }
        }
        "Collapsible" -> {
            var open by rememberSaveable { mutableStateOf(block.flag(2)) }
            Column(Modifier.fillMaxWidth()) {
                CardFoldKey(words, open) { open = !open }
                if (open) OpenUiColumn(block.children(1), actions, form)
            }
        }
        "Separator" -> CardHairline()
        "Heading" -> OpenUiTitle(words, block.string(1))
        "Text" -> when (block.string(1)) {
            "title" -> OpenUiTitle(words)
            "strong" -> CardWords(words)
            "muted", "small" -> CardQuiet(words)
            else -> CardProse(words)
        }
        "Badge" -> CardState(words, UiFenceCards.tone(block.string(1)))
        "Link" -> OpenUiLink(words, block.string(1))
        "Callout" -> CardCallout(block.string(1), block.string(2), UiFenceCards.tone(words))
        "Stat" -> CardStat(openUiStat(block, UiTone.Neutral), size = if (block === LocalOpenUiLeads.current.figure) CardFigureSize.Display else CardFigureSize.Title)
        "Table" -> OpenUiTable(block)
        "Checklist" -> OpenUiChecklist(block, actions)
        "KeyValue" -> CardFacts(remember(block) { block[0].items().filterIsInstance<Record>().take(50).map { it["label"].text() to it["value"].text() } })
        "LineChart", "BarChart", "DonutChart", "BarList", "Sparkline" -> OpenUiChart(block)
        "Button", "FollowUps" -> OpenUiButtons(block, actions)
        "Form" -> OpenUiForm(block, actions)
        "Input", "Select", "Choice", "Slider" -> if (form != null) OpenUiField(block, form)
    }
}

// ── How parts stand to each other ────────────────────────────────────────────────────────────────────────────────

/** Parts under each other: figures that follow one another set together, a hairline between two groups. */
@Composable
private fun OpenUiColumn(blocks: List<Block>, actions: OpenUiActions, form: OpenUiFormState?, gap: Dp = ReplyCardInnerGap) {
    val parts = remember(blocks) { openUiParts(blocks) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        parts.forEachIndexed { i, part ->
            if (part.size > 1) {
                OpenUiFigures(part)
            } else {
                if (i > 0 && part[0].name == "Card" && parts[i - 1].last().name == "Card") CardHairline()
                OpenUiView(part[0], actions, form)
            }
        }
    }
}

/** [blocks] one by one, but figures in a row as one part. */
internal fun openUiParts(blocks: List<Block>): List<List<Block>> {
    val parts = ArrayList<MutableList<Block>>()
    blocks.forEach { block ->
        if (block.figure() != null && parts.lastOrNull()?.last()?.figure() != null) parts.last().add(block) else parts.add(mutableListOf(block))
    }
    return parts
}

/** The figure this is, by itself or alone in a card of its own: a pane round one figure would say nothing. */
private fun Block.figure(): Block? = when (name) {
    "Stat" -> this
    "Card" -> children(0).singleOrNull()?.takeIf { it.name == "Stat" }
    else -> null
}

/** Figures that belong together; what the model marked one of them as shows in the words under it. */
@Composable
private fun OpenUiFigures(blocks: List<Block>) {
    val stats = blocks.mapNotNull { block -> block.figure()?.let { openUiStat(it, if (block.name == "Card") UiFenceCards.tone(block.string(1)) else UiTone.Neutral) } }
    CardStats(stats, lead = stats.size != 2 && blocks.first().figure() === LocalOpenUiLeads.current.figure)
}

@Composable
private fun openUiStat(block: Block, tone: UiTone): StatWords {
    val change = block.string(2).trim()
    return StatWords(block.string(1), block.string(0), change, changeTrend(change), if (tone == UiTone.Neutral) Color.Unspecified else toneInk(tone))
}

/** The way a change went by how it is written: `-3%` down, `0` neither, `+8%` or `12` up. Words say it themselves. */
internal fun changeTrend(change: String): ReplyDataCard.Trend? {
    val first = change.firstOrNull() ?: return null
    return when {
        change.trimEnd('%', ' ').replace(',', '.').toDoubleOrNull() == 0.0 -> ReplyDataCard.Trend.Flat
        first == '-' || first == '−' -> ReplyDataCard.Trend.Down
        first == '+' || first.isDigit() -> ReplyDataCard.Trend.Up
        else -> null
    }
}

/** Whether a part shares its line with others, so a key there is only as wide as its words. */
private val LocalOpenUiBeside = compositionLocalOf { false }

@Composable
private fun OpenUiRow(block: Block, actions: OpenUiActions, form: OpenUiFormState?) {
    val parts = block.children(0)
    if (parts.size > 1 && parts.all { it.figure() != null }) {
        OpenUiFigures(parts)
        return
    }
    CompositionLocalProvider(LocalOpenUiBeside provides true) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = when (block.string(1)) {
                "between" -> Arrangement.SpaceBetween
                "end" -> Arrangement.spacedBy(12.dp, Alignment.End)
                else -> Arrangement.spacedBy(12.dp)
            },
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { parts.forEach { OpenUiView(it, actions, form) } }
    }
}

/** The narrowest a grid's column gets, at the normal text size. */
private val GRID_COLUMN = 136.dp

/** As many columns as the model asked for, as long as each has room for words. */
@Composable
private fun OpenUiGrid(block: Block, actions: OpenUiActions, form: OpenUiFormState?) {
    val parts = block.children(0)
    if (parts.size > 1 && parts.all { it.figure() != null }) {
        OpenUiFigures(parts)
        return
    }
    val asked = (block.number(1)?.toInt() ?: 2).coerceIn(1, 4)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth.atTextSize() / GRID_COLUMN).toInt().coerceIn(1, asked)
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            parts.chunked(columns).forEach { cells ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    cells.forEach { Box(Modifier.weight(1f)) { OpenUiView(it, actions, form) } }
                    repeat(columns - cells.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// ── Words ────────────────────────────────────────────────────────────────────────────────────────────────────────

/** The name of a card or of a part of it, in the serif, with a quiet line under it where there is one. */
@Composable
internal fun OpenUiTitle(words: String, detail: String = "") {
    Column {
        Text(words, style = Theme[typography][headingStyle], color = Theme[colors][textColor], modifier = Modifier.semantics { heading() })
        if (detail.isNotEmpty()) CardQuiet(detail, Modifier.padding(top = 2.dp))
    }
}

/** A page to open: a row that says where it leads, or only a key where it shares its line. What isn't a web address stays words. */
@Composable
private fun OpenUiLink(words: String, address: String) {
    val url = remember(address) { UiFenceCards.safeOpen(address)?.url?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) } }
    val uri = LocalUriHandler.current
    val open = { runCatching { uri.openUri(url.orEmpty()) }; Unit }
    when {
        url == null -> CardProse(words)
        LocalOpenUiBeside.current -> Button(words, open, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
        else -> CardOpenRow(Glyphs.ArrowUpRight, words, detail = hostOf(url), onClick = open)
    }
}

@Composable
private fun OpenUiTable(block: Block) {
    val headers = remember(block) { block[0].items().map { it.text() }.take(8) }
    if (headers.isEmpty()) return
    val rows = remember(block) { block[1].items().take(50).map { row -> row.items().take(headers.size).map { it.text() } } }
    CardTable(headers, rows, copyable = false)
}

// ── What one answers with ────────────────────────────────────────────────────────────────────────────────────────

/** A key that sends its message, or the answers offered next as soft keys. A card sends once. */
@Composable
private fun OpenUiButtons(block: Block, actions: OpenUiActions) {
    var sent by rememberSaveable { mutableStateOf(false) }
    val send = actions.send
    val single = block.name == "Button"
    val buttons = if (single) listOf(block.string(0) to block.string(1)) else block[0].items().take(12).map { it.text() to it.text() }
    val alone = single && !LocalOpenUiBeside.current
    val variant = when {
        block === LocalOpenUiLeads.current.key -> ButtonVariant.Primary
        single && UiFenceCards.tone(block.string(2)) == UiTone.Bad -> ButtonVariant.Danger
        else -> ButtonVariant.Secondary
    }
    val keys: @Composable () -> Unit = {
        buttons.filter { it.first.isNotBlank() }.forEach { (caption, message) ->
            Button(
                caption,
                onClick = {
                    if (!sent && send != null && message.isNotBlank()) {
                        sent = true
                        send(message)
                    }
                },
                modifier = if (alone) Modifier.cardKey() else Modifier,
                variant = variant,
                enabled = !sent && send != null && message.isNotBlank(),
            )
        }
    }
    if (single) keys() else CardKeys(keys = keys)
}

@Composable
private fun OpenUiChecklist(block: Block, actions: OpenUiActions) {
    val items = remember(block) { block[0].items().filterIsInstance<Record>().distinctBy { it["label"].text() }.take(50) }
    val stateKey = "checklist:${block.string(1).ifBlank { "checklist" }}"
    val saved = actions.saved[stateKey] as? JsonObject
    val captions = items.map { it["label"].text() }
    var chosen by rememberSaveable {
        mutableStateOf(
            ArrayList(
                items.mapIndexedNotNull { index, item ->
                    val caption = captions[index]
                    val done = (saved?.get(caption) as? JsonPrimitive)?.booleanOrNull ?: ((item["done"] as? Bool)?.checked == true)
                    caption.takeIf { done }
                },
            ),
        )
    }
    Column(Modifier.fillMaxWidth()) {
        items.forEachIndexed { index, item ->
            val caption = captions[index]
            val checked = caption in chosen
            CardPickRow(caption, checked, many = true, detail = item["note"].text()) {
                chosen = if (checked) ArrayList(chosen - caption) else ArrayList(chosen + caption)
                actions.save?.invoke(stateKey, JsonObject(captions.associateWith { JsonPrimitive(it in chosen) }))
            }
        }
    }
}

// ── Charts ───────────────────────────────────────────────────────────────────────────────────────────────────────

private fun numbers(value: OpenUiLang.Value): List<Double> = value.items().mapNotNull { (it as? Num)?.number }.take(100)

@Composable
private fun OpenUiChart(block: Block) {
    when (block.name) {
        "Sparkline" -> {
            val points = remember(block) { numbers(block[0]) }
            val tone = UiFenceCards.tone(block.string(1))
            CardSparkline(points, Modifier.widthIn(max = CardRowsWidth).fillMaxWidth().height(32.dp), if (tone == UiTone.Neutral) Theme[colors][accent] else toneInk(tone))
        }
        "BarList" -> {
            val entries = block[0].items().filterIsInstance<Record>().take(30)
            val most = entries.maxOfOrNull { (it["value"] as Num).number }?.coerceAtLeast(1e-100) ?: return
            Column(Modifier.widthIn(max = CardRowsWidth), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                entries.forEach { entry ->
                    val share = ((entry["value"] as Num).number / most).coerceIn(0.0, 1.0).toFloat()
                    CardShareRow(entry["label"].text(), entry["note"].text().ifBlank { entry["value"].text() }, share)
                }
            }
        }
        "DonutChart" -> {
            val entries = remember(block) { block[0].items().filterIsInstance<Record>().take(30) }
            if (entries.isEmpty()) return
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (block.string(1).isNotBlank()) CardWords(block.string(1))
                ChartView(ReplyDataCard.Chart(ReplyDataCard.ChartKind.Donut, "", entries.map { it["label"].text() }, listOf(ReplyDataCard.Series("", entries.map { (it["value"] as Num).number })), ""))
            }
        }
        else -> {
            val labels = remember(block) { block[0].items().map { it.text() }.take(100) }
            val series = remember(block) { block[1].items().filterIsInstance<Record>().take(8).map { ReplyDataCard.Series(it["name"].text(), numbers(it["values"]).take(labels.size)) } }
            if (labels.isEmpty() || series.none { it.values.isNotEmpty() }) return
            val stacked = block.name == "BarChart" && block.flag(2) && series.size > 1
            val kind = when {
                block.name == "BarChart" -> ReplyDataCard.ChartKind.Bar
                block.flag(2) -> ReplyDataCard.ChartKind.Area
                else -> ReplyDataCard.ChartKind.Line
            }
            val chart = ReplyDataCard.Chart(kind, "", labels, series, "")
            if (stacked) OpenUiStackedBars(chart) else ChartView(chart)
        }
    }
}

/** Parts of a whole over time: slim bars, each series a stretch of them, and the names in their colours under the bars. */
@Composable
private fun OpenUiStackedBars(chart: ReplyDataCard.Chart) {
    val inks = rememberSeriesInks(chart.series.size)
    val base = Theme[colors][strokeStrong]
    val spoken = remember(chart) { chartWords(chart) }
    val rows = remember(chart) { chart.labels.indices.map { i -> chart.series.map { it.values.getOrNull(i) ?: 0.0 } } }
    val high = rows.maxOf { row -> row.sumOf { it.coerceAtLeast(0.0) } }
    val low = rows.minOf { row -> row.sumOf { it.coerceAtMost(0.0) } }
    val span = (high - low).takeIf { it > 0 } ?: 1.0
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(132.dp).semantics { contentDescription = spoken }) {
            val slot = size.width / rows.size
            val wide = minOf(slot * 0.62f, 12.dp.toPx())
            fun y(value: Double) = ((high - value) / span).toFloat() * size.height
            rows.forEachIndexed { index, row ->
                var positive = 0.0
                var negative = 0.0
                row.forEachIndexed { s, value ->
                    val from = if (value >= 0) positive else negative
                    val end = from + value
                    if (value >= 0) positive = end else negative = end
                    drawRect(inks[s].line, Offset((index + 0.5f) * slot - wide / 2, y(maxOf(from, end))), Size(wide, abs(y(from) - y(end))))
                }
            }
            drawLine(base, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1.dp.toPx())
        }
        // Bars run from left to right in every language, and so do the two labels under them.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Absolute.SpaceBetween) {
            CardCaption(chart.labels.first(), lines = 1)
            if (chart.labels.size > 1) CardCaption(chart.labels.last(), lines = 1)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            chart.series.forEachIndexed { s, series -> CardQuiet(series.name.ifEmpty { "${s + 1}" }, color = inks[s].words) }
        }
    }
}
