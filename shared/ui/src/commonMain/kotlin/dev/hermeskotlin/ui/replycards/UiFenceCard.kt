@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.ReplyDataCard
import dev.hermeskotlin.core.uicards4.UiCardAction
import dev.hermeskotlin.core.uicards4.UiCardNode
import dev.hermeskotlin.core.uicards4.UiFenceCards
import dev.hermeskotlin.core.uicards4.UiTone
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.CodeView
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.round
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.text as textColor

/**
 * Draws a `ui` fence the model wrote as native Compose: cards, text, metrics, tables, charts and the small
 * form controls whose values a Send button carries back to the agent.
 */
@Composable
internal fun UiFenceCard(block: UiCardNode, modifier: Modifier = Modifier, stableKey: Int? = null) {
    // A live card (UiProgramCard5) redraws with new values and keeps its inputs: its own key, not its content's.
    val blockHash = stableKey ?: remember(block) { uiCardContentHash(block) }
    val values = remember(blockHash) { mutableStateMapOf<String, String>() }
    val host = LocalReplyCardsHost.current
    val send = host?.takeUnless { it.running || it.questionOpen }?.send
    var sent by rememberSaveable(blockHash) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val leads = remember(block) { uiCardLeads(block) }

    CompositionLocalProvider(LocalUiCardCanSend provides (!sent && send != null), LocalUiCardLeads provides leads) {
        Column(modifier.fillMaxWidth()) {
            UiCardNodeView(
                node = block,
                path = ROOT,
                blockHash = blockHash,
                values = values,
                onAction = { node, action ->
                    when (action) {
                        is UiCardAction.Send -> if (!sent && send != null) {
                            sent = true
                            send(UiFenceCards.sendText(action, node, values.toList()))
                        }
                        is UiCardAction.Copy -> action.text?.takeIf { it.isNotBlank() }?.let { words ->
                            scope.launch { clipboard.setClipEntry(plainTextClipEntry(words)) }
                        }
                        is UiCardAction.Open -> { runCatching { uriHandler.openUri(action.url) } }
                    }
                },
            )
        }
    }
}

private const val ROOT = "root"

private val LocalUiCardCanSend = compositionLocalOf { false }

/** The one figure of a card that stands large and the one key that is lit, by their paths: a card has one of each at most. */
private class UiCardLeads(val figure: String?, val button: String?)

private val LocalUiCardLeads = compositionLocalOf { UiCardLeads(null, null) }

/** The first figure leads; of the keys that send, the first the model marked as the main one (`info`), else the first harmless one. */
private fun uiCardLeads(root: UiCardNode): UiCardLeads {
    var figure: String? = null
    val sends = ArrayList<Pair<String, UiTone>>()
    fun walk(node: UiCardNode, path: String) {
        when (UiFenceCards.canonical(node.type)) {
            "metric" -> if (figure == null) figure = path
            "button" -> if (node.action() is UiCardAction.Send) sends += path to UiFenceCards.tone(node.string("tone"))
            else -> node.children.forEachIndexed { i, child -> walk(child, "$path/$i") }
        }
    }
    walk(root, ROOT)
    val button = sends.firstOrNull { it.second == UiTone.Info } ?: sends.firstOrNull { it.second != UiTone.Bad }
    return UiCardLeads(figure, button?.first)
}

/** The card's content as one hash, so a form keeps its values while scrolling and starts fresh when the model redraws it. */
private fun uiCardContentHash(node: UiCardNode): Int {
    var hash = 31 * node.type.hashCode() + node.id.hashCode()
    hash = 31 * hash + node.props.toString().hashCode()
    node.children.forEach { hash = 31 * hash + uiCardContentHash(it) }
    return hash
}

@Composable
private fun UiCardNodeView(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
    onAction: (UiCardNode, UiCardAction) -> Unit,
) {
    // A live card's program can hide a part (`bind.hidden`); live tabs and steppers are drawn in UiCardLive5.kt.
    if (LocalUiCardInput5.current != null && node.bool("hidden") == true) return
    if (UiCardLive5(node, path, blockHash, values) { child, childPath -> UiCardNodeView(child, childPath, blockHash, values, onAction) }) return
    when (UiFenceCards.canonical(node.type)) {
        "card", "stack" -> UiCardStack(node, path, blockHash, values, onAction)
        "row" -> UiCardRow(node, path, blockHash, values, onAction)
        "grid" -> UiCardGrid(node, path, blockHash, values, onAction)
        "divider" -> CardHairline()
        "text" -> UiCardText(node)
        "heading" -> UiCardHeading(node)
        "callout" -> UiCardCallout(node)
        "metric" -> uiCardFigure(node)?.let { CardStat(it, size = if (path == LocalUiCardLeads.current.figure) CardFigureSize.Display else CardFigureSize.Title) }
        "badge" -> UiCardBadge(node)
        "table" -> UiCardTable(node)
        "chart" -> UiCardChart(node)
        "list" -> UiCardList(node)
        "progress" -> UiCardProgress(node)
        "code" -> UiCardCode(node)
        "button" -> UiCardButton(node, path, onAction)
        "choice" -> UiCardChoice(node, path, blockHash, values)
        "slider" -> UiCardSlider(node, path, blockHash, values)
        "toggle" -> UiCardToggle(node, path, blockHash, values)
        "checklist" -> UiCardChecklist(node, path, blockHash, values)
        else -> UiCardParts(node, path, blockHash, values, onAction)
    }
}

// ── How parts stand to each other ────────────────────────────────────────────────────────────────────────────────

@Composable
private fun UiCardStack(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
    onAction: (UiCardNode, UiCardAction) -> Unit,
) {
    val title = node.string("title")
    Column(Modifier.fillMaxWidth()) {
        if (title != null) UiCardTitle(title, Modifier.padding(bottom = 12.dp))
        UiCardParts(node, path, blockHash, values, onAction)
    }
}

/** Parts under each other. Figures that follow one another are set together, as one group with the first in the lead. */
@Composable
private fun UiCardParts(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
    onAction: (UiCardNode, UiCardAction) -> Unit,
) {
    val live = LocalUiCardInput5.current != null
    val groups = remember(node, live) { figureGroups(node.children, live) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReplyCardGap)) {
        groups.forEach { group ->
            if (group.size > 1) {
                UiCardFigures(group.map { node.children[it] }, "$path/${group.first()}")
            } else {
                UiCardNodeView(node.children[group.first()], "$path/${group.first()}", blockHash, values, onAction)
            }
        }
    }
}

/** The places of [children], those of figures in a row together and every other by itself; a [live] card's hidden parts left out. */
private fun figureGroups(children: List<UiCardNode>, live: Boolean): List<List<Int>> {
    val groups = ArrayList<MutableList<Int>>()
    var figures = false
    children.forEachIndexed { i, child ->
        if (live && child.bool("hidden") == true) return@forEachIndexed
        val figure = UiFenceCards.canonical(child.type) == "metric"
        if (figure && figures) groups.last().add(i) else groups.add(mutableListOf(i))
        figures = figure
    }
    return groups
}

/** Figures that belong together, the first of them at [path]. */
@Composable
private fun UiCardFigures(metrics: List<UiCardNode>, path: String) {
    val stats = metrics.mapNotNull { uiCardFigure(it) }
    CardStats(stats, lead = stats.size != 2 && path == LocalUiCardLeads.current.figure)
}

@Composable
private fun UiCardRow(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
    onAction: (UiCardNode, UiCardAction) -> Unit,
) {
    if (node.onlyFigures()) {
        UiCardFigures(node.children, "$path/0")
        return
    }
    CompositionLocalProvider(LocalUiCardBeside provides true) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            node.children.forEachIndexed { index, child ->
                UiCardNodeView(child, "$path/$index", blockHash, values, onAction)
            }
        }
    }
}

/** Whether a part shares its line with others, so a key there is only as wide as its words. */
private val LocalUiCardBeside = compositionLocalOf { false }

private fun UiCardNode.onlyFigures(): Boolean = children.size > 1 && children.all { UiFenceCards.canonical(it.type) == "metric" }

/** The narrowest a grid's column gets, at the normal text size. */
private val GRID_COLUMN = 136.dp

/** As many columns as the model asked for, as long as each has room for words. */
@Composable
private fun UiCardGrid(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
    onAction: (UiCardNode, UiCardAction) -> Unit,
) {
    if (node.onlyFigures()) {
        UiCardFigures(node.children, "$path/0")
        return
    }
    val asked = (node.int("columns") ?: 2).coerceIn(1, 6)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth.atTextSize() / GRID_COLUMN).toInt().coerceIn(1, asked)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            node.children.withIndex().chunked(columns).forEach { cells ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    cells.forEach { (index, child) ->
                        Box(Modifier.weight(1f)) { UiCardNodeView(child, "$path/$index", blockHash, values, onAction) }
                    }
                    repeat(columns - cells.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// ── Words and figures ────────────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun UiCardTitle(words: String, modifier: Modifier = Modifier, color: Color = Theme[colors][textColor]) =
    Text(words, style = Theme[typography][headingStyle], color = color, modifier = modifier.semantics { heading() })

@Composable
private fun UiCardText(node: UiCardNode) {
    val text = node.string("text") ?: node.string("content") ?: return
    CardProse(text, color = toneInk(UiFenceCards.tone(node.string("tone"))))
}

@Composable
private fun UiCardHeading(node: UiCardNode) {
    val text = node.string("text") ?: node.string("title") ?: return
    UiCardTitle(text, color = toneInk(UiFenceCards.tone(node.string("tone"))))
}

@Composable
private fun UiCardCallout(node: UiCardNode) {
    val text = node.string("text") ?: node.string("content") ?: return
    CardCallout(node.string("title").orEmpty(), text, UiFenceCards.tone(node.string("tone")))
}

/** A metric as a figure and its words. */
@Composable
private fun uiCardFigure(node: UiCardNode): StatWords? {
    val value = node.string("value") ?: return null
    val tone = UiFenceCards.tone(node.string("tone"))
    return StatWords(value, node.string("label").orEmpty(), node.string("note").orEmpty(), ink = if (tone == UiTone.Neutral) Color.Unspecified else toneInk(tone))
}

@Composable
private fun UiCardBadge(node: UiCardNode) {
    val text = node.string("text") ?: node.string("label") ?: return
    CardState(text, UiFenceCards.tone(node.string("tone")))
}

@Composable
private fun UiCardTable(node: UiCardNode) {
    val columns = remember(node) { node.strings("columns").take(UiFenceCards.MAX_TABLE_COLUMNS) }
    val rows = remember(node) {
        node.array("rows")
            ?.mapNotNull { it as? JsonArray }
            ?.take(UiFenceCards.MAX_TABLE_ROWS)
            ?.map { row -> row.take(UiFenceCards.MAX_TABLE_COLUMNS).map { UiFenceCards.cellText(it) } }
            .orEmpty()
    }
    CardTable(columns, rows, copyable = false)
}

@Composable
private fun UiCardChart(node: UiCardNode) {
    val series = remember(node) { node.chartSeries() }
    val count = series.maxOfOrNull { it.values.size } ?: return
    val suppliedLabels = node.strings("labels").take(UiFenceCards.MAX_CHART_POINTS)
    val labels = List(count) { suppliedLabels.getOrNull(it).orEmpty() }
    val kind = when (node.string("kind")?.trim()?.lowercase()) {
        "line" -> ReplyDataCard.ChartKind.Line
        "area" -> ReplyDataCard.ChartKind.Area
        "pie" -> ReplyDataCard.ChartKind.Pie
        "donut" -> ReplyDataCard.ChartKind.Donut
        else -> ReplyDataCard.ChartKind.Bar
    }
    ChartView(ReplyDataCard.Chart(kind, "", labels, series.map { ReplyDataCard.Series(it.name.orEmpty(), it.values) }, node.string("unit").orEmpty()))
}

/** A list: rows with a hairline between where the things in it have a line of their own, else its words after a small point. */
@Composable
private fun UiCardList(node: UiCardNode) {
    val items = node.array("items") ?: node.array("children") ?: return
    val lines = remember(items) { items.take(50).map { it.listLine() } }
    if (lines.any { it.second.isNotEmpty() }) {
        Column(Modifier.widthIn(max = CardRowsWidth).fillMaxWidth()) {
            lines.forEachIndexed { i, (words, detail) ->
                if (i > 0) CardHairline()
                if (words.isEmpty()) CardRow(detail) else CardRow(words, detail = detail)
            }
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) { lines.forEach { (words, _) -> CardBullet(words) } }
    }
}

/** What a list's item says, and the line under it: a plain value has none. */
private fun JsonElement.listLine(): Pair<String, String> {
    val item = this as? JsonObject ?: return UiFenceCards.cellText(this) to ""
    fun words(vararg keys: String) = keys.firstNotNullOfOrNull { (item[it] as? JsonPrimitive)?.contentOrNull }.orEmpty()
    return words("title", "text") to words("detail", "note")
}

/** One line of a plain list, its second row under its first word. */
@Composable
internal fun CardBullet(words: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CardMarkGap)) {
        // On the middle of the first line, whatever the size of the text.
        Text("•", style = cardRowStyle(), color = Theme[colors][textTertiary])
        CardProse(words, Modifier.weight(1f))
    }
}

@Composable
private fun UiCardProgress(node: UiCardNode) {
    val label = node.string("label")
    val value = node.double("value") ?: 0.0
    val max = (node.double("max") ?: 100.0).takeIf { it > 0.0 } ?: 100.0
    val fraction = (value / max).coerceIn(0.0, 1.0).toFloat()
    if (label == null) {
        CardShareLine(fraction, Modifier.widthIn(max = CardRowsWidth).padding(vertical = 6.dp), thickness = 3.dp)
    } else {
        CardShareRow(label, uiCardNumberText(fraction * 100.0) + "%", fraction, Modifier.widthIn(max = CardRowsWidth), thickness = 3.dp)
    }
}

@Composable
private fun UiCardCode(node: UiCardNode) {
    val text = node.string("text") ?: node.string("code") ?: return
    CodeView(
        text = text,
        language = node.string("language"),
        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
    )
}

// ── What one answers with ────────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun UiCardButton(node: UiCardNode, path: String, onAction: (UiCardNode, UiCardAction) -> Unit) {
    // A key that stands alone is as wide as the card on a phone; one among others takes the width of its words.
    val width = if (LocalUiCardBeside.current) Modifier else Modifier.cardKey()
    // A live card's run button (`on` without an action) runs its program instead of sending anything.
    val input = LocalUiCardInput5.current
    if (input != null && node.string("on") != null && node.props["action"] == null && node.event() == null) {
        Button(
            text = node.string("text") ?: node.string("label") ?: "Run",
            onClick = { input(path, null) },
            modifier = width,
            variant = ButtonVariant.Secondary,
        )
        return
    }
    val action = node.action() ?: return
    // A model may send an empty text (or only whitespace): fall through to its label, event, then the action's
    // own name, so a button is never a blank circle.
    val text = sequenceOf(node.string("text"), node.string("label"), node.event())
        .firstOrNull { !it.isNullOrBlank() }
        ?: when (action) {
            is UiCardAction.Send -> "Send"
            is UiCardAction.Copy -> "Copy"
            is UiCardAction.Open -> "Open"
        }
    Button(
        text = text,
        onClick = { onAction(node, action) },
        modifier = width,
        variant = when {
            path == LocalUiCardLeads.current.button -> ButtonVariant.Primary
            UiFenceCards.tone(node.string("tone")) == UiTone.Bad -> ButtonVariant.Danger
            else -> ButtonVariant.Secondary
        },
        enabled = action !is UiCardAction.Send || LocalUiCardCanSend.current,
    )
}

/** Options this short stand beside each other; more, or longer ones, are read from a list. */
private const val SHORT_OPTIONS = 32

@Composable
private fun UiCardChoice(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
) {
    val options = node.options()
    val fieldKey = node.fieldKey(path)
    val input = LocalUiCardInput5.current
    var selected by rememberSaveable(blockHash, path, uiCardLive5Value(node, input)) {
        mutableStateOf(node.string("value").orEmpty())
    }
    SideEffect { values[fieldKey] = selected }
    CardOptions(node.string("label"), options, setOf(selected), many = false) { picked ->
        selected = picked
        input?.invoke(path, JsonPrimitive(picked))
    }
}

/** What there is to pick from, by value and name: a few short ones as chips, else a row each with its moon. */
@Composable
internal fun CardOptions(label: String?, options: List<Pair<String, String>>, picked: Set<String>, many: Boolean, enabled: Boolean = true, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        if (!label.isNullOrEmpty()) CardQuiet(label, Modifier.padding(bottom = 6.dp))
        if (enabled && !many && options.size <= 4 && options.sumOf { it.second.length } <= SHORT_OPTIONS) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (value, name) -> Chip(name, selected = value in picked, onClick = { onPick(value) }) }
            }
        } else {
            options.forEach { (value, name) -> CardPickRow(name, value in picked, many, enabled = enabled) { onPick(value) } }
        }
    }
}

@Composable
private fun UiCardSlider(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
) {
    val min = (node.double("min") ?: 0.0).coerceIn(-1e12, 1e12)
    val max = (node.double("max") ?: 100.0).coerceIn(-1e12, 1e12).takeIf { it > min } ?: (min + 100.0)
    val step = (node.double("step") ?: 1.0).takeIf { it > 0 } ?: 1.0
    val initial = (node.double("value") ?: min).coerceIn(min, max)
    val fieldKey = node.fieldKey(path)
    val input = LocalUiCardInput5.current
    var value by rememberSaveable(blockHash, path, uiCardLive5Value(node, input)) { mutableStateOf(initial) }
    val shown = uiCardNumberText(value)
    SideEffect { values[fieldKey] = shown }
    UiCardRangeSlider(node.string("label").orEmpty(), shown, ((value - min) / (max - min)).toFloat(), enabled = true) { fraction ->
        val offset = fraction * (max - min)
        val stops = offset / step
        val snapped = if (stops.isFinite()) kotlin.math.floor(stops + 0.5) * step else offset
        val next = (min + snapped).coerceIn(min, max)
        if (next != value) {
            value = next
            input?.invoke(path, JsonPrimitive(next))
        }
    }
}

@Composable
private fun UiCardToggle(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
) {
    val fieldKey = node.fieldKey(path)
    val input = LocalUiCardInput5.current
    var checked by rememberSaveable(blockHash, path, uiCardLive5Value(node, input)) { mutableStateOf(node.bool("value") ?: false) }
    SideEffect { values[fieldKey] = checked.toString() }
    CardSwitchRow(node.string("label") ?: node.string("text") ?: "", checked) {
        checked = !checked
        input?.invoke(path, JsonPrimitive(checked))
    }
}

@Composable
private fun UiCardChecklist(
    node: UiCardNode,
    path: String,
    blockHash: Int,
    values: MutableMap<String, String>,
) {
    val options = node.options()
    val fieldKey = node.fieldKey(path)
    val input = LocalUiCardInput5.current
    var selected by rememberSaveable(blockHash, path, uiCardLive5Value(node, input)) {
        mutableStateOf(node.strings("values").toCollection(ArrayList()))
    }
    val chosen = selected.toSet()
    SideEffect { values[fieldKey] = chosen.joinToString(", ") }
    CardOptions(node.string("label"), options, chosen, many = true) { picked ->
        selected = if (picked in chosen) ArrayList(chosen - picked) else ArrayList(chosen + picked)
        input?.invoke(path, JsonArray(selected.map { JsonPrimitive(it) }))
    }
}

private fun UiCardNode.fieldKey(path: String): String = id?.takeIf { it.isNotBlank() } ?: string("label") ?: path

private data class UiCardSeries(val name: String?, val values: List<Double>)

private fun UiCardNode.chartSeries(): List<UiCardSeries> {
    val fromSeries = array("series")?.mapNotNull { element ->
        when (element) {
            is JsonObject -> {
                val values = (element["values"] as? JsonArray)?.mapNotNull { value ->
                    (value as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.takeIf { it.isFinite() && kotlin.math.abs(it) <= 1e100 }
                }.orEmpty().take(UiFenceCards.MAX_CHART_POINTS)
                val name = (element["name"] as? JsonPrimitive)?.contentOrNull
                if (values.isEmpty()) null else UiCardSeries(name, values)
            }
            is JsonArray -> {
                val values = element.mapNotNull { value ->
                    (value as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.takeIf { it.isFinite() && kotlin.math.abs(it) <= 1e100 }
                }.take(UiFenceCards.MAX_CHART_POINTS)
                if (values.isEmpty()) null else UiCardSeries(null, values)
            }
            else -> null
        }
    }.orEmpty().take(8)
    if (fromSeries.isNotEmpty()) return fromSeries
    val values = array("values")?.mapNotNull { value ->
        (value as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.takeIf { it.isFinite() && kotlin.math.abs(it) <= 1e100 }
    }.orEmpty().take(UiFenceCards.MAX_CHART_POINTS)
    return if (values.isEmpty()) emptyList() else listOf(UiCardSeries(null, values))
}

private fun uiCardNumberText(value: Double): String {
    val rounded = round(value * 1000.0) / 1000.0
    return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else rounded.toString()
}
