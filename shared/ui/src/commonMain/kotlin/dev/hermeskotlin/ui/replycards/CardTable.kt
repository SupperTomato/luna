package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.HorizontalScrollbar
import dev.hermeskotlin.designsystem.components.LocalReplyMarkdownWords
import dev.hermeskotlin.designsystem.components.LocalReplyTableOptions
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ReplyTableOptions
import dev.hermeskotlin.designsystem.components.ReplyTableSortOrder
import dev.hermeskotlin.designsystem.components.ReplyTableSorting
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import kotlin.math.abs

/** Between two columns. */
private val TABLE_GAP = 20.dp

/** Over and under the words of a row. */
private val TABLE_ROW_AIR = 10.dp

/** The narrowest a column of phrases gets before the table scrolls instead. */
private val TABLE_PHRASE = 96.dp

/** The widest a column of phrases gets in a table that scrolls anyway. */
private val TABLE_PHRASE_MOST = 220.dp

/** A cell of at most this many characters is a word or a figure and stays on one line. */
private const val SHORT_CELL = 14

/** The part of the room a first column may take and still be held in place while the rest scrolls under its edge. */
private const val HELD_PERCENT = 45

/** Where a table's columns and rows ended up: written while it is measured, read while it is drawn. All in pixels. */
private data class TableShape(
    val lefts: List<Int> = emptyList(),
    val widths: List<Int> = emptyList(),
    /** Where the hairlines go. */
    val lines: List<Int> = emptyList(),
    val width: Int = 0,
    /** How much of the start the held first column takes, 0 when nothing is held. */
    val held: Int = 0,
    val room: Int = 0,
) {
    /** Whether [column] is out of sight with the table scrolled by [scrolled]. */
    fun hides(column: Int, scrolled: Int): Boolean {
        val left = lefts.getOrNull(column) ?: return false
        if (column == 0 && held > 0) return false
        return left + widths[column] <= scrolled + held || left >= scrolled + room
    }
}

/**
 * A table on a card, without a grid: a quiet line of column names, hairlines between the rows, the first column in the
 * card's own words and every column of figures set to the end. It fills the card; phrases wrap before anything scrolls,
 * and one that is too wide even so scrolls under its first column and fades where it goes on. Sorting by a name and the
 * held column follow [LocalReplyTableOptions], as in a reply's own tables, and [copyable] puts Copy at its foot.
 */
@Composable
internal fun CardTable(headers: List<String>, rows: List<List<String>>, modifier: Modifier = Modifier, copyable: Boolean = true) {
    val columns = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    if (columns == 0) return
    val options = LocalReplyTableOptions.current
    val figures = remember(rows, columns) { List(columns) { isFigureColumn(rows, it) } }
    // The sorted column from 1, below zero when it descends, 0 for the order the rows were given in.
    var sort by rememberSaveable { mutableIntStateOf(0) }
    val order = if (sort == 0 || abs(sort) > columns) null else ReplyTableSortOrder(abs(sort) - 1, descending = sort < 0)
    val shown = remember(rows, order) { order?.let { ReplyTableSorting.order(rows, it) } ?: rows.indices.toList() }
    val scroll = rememberScrollState()
    val shape = remember { mutableStateOf(TableShape()) }
    val scrolls by rememberScrolls(scroll)
    val rule = Theme[colors][stroke]
    val target = MinTouchTarget
    Column(modifier.fillMaxWidth()) {
        Layout(
            content = {
                repeat(columns) { c ->
                    HeaderCell(
                        headers.getOrElse(c) { "" },
                        order?.takeIf { it.column == c },
                        // The first column names the rows: a year or a rank in it still starts at the card's edge.
                        toEnd = figures[c] && c > 0,
                        options,
                        Modifier.underHeld(c, scroll, shape).semantics { collectionItemInfo = CollectionItemInfo(0, 1, c, 1) },
                    ) {
                        val next = ReplyTableSortOrder.next(order, c)
                        sort = if (next == null) 0 else if (next.descending) -(next.column + 1) else next.column + 1
                    }
                }
                shown.forEachIndexed { r, row ->
                    repeat(columns) { c ->
                        BodyCell(
                            rows[row].getOrElse(c) { "" },
                            first = c == 0,
                            toEnd = figures[c] && c > 0,
                            Modifier.underHeld(c, scroll, shape).semantics { collectionItemInfo = CollectionItemInfo(r + 1, 1, c, 1) },
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .cardReach()
                // What goes under the held column fades beside it, not at the card's side.
                .fadeWhereMore(scroll) { shape.value.held.let { if (it > 0) it + CardPressReach.toPx() else 0f } }
                .horizontalScroll(scroll, enabled = scrolls)
                .padding(horizontal = CardPressReach)
                .drawBehind {
                    val s = shape.value
                    val from = if (s.held > 0) scroll.value.toFloat() else 0f
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    s.lines.forEach { y ->
                        val start = if (rtl) size.width - s.width else from
                        drawLine(rule, Offset(start, y.toFloat()), Offset(if (rtl) size.width else s.width.toFloat(), y.toFloat()), 1.dp.toPx())
                    }
                }
                .semantics { collectionInfo = CollectionInfo(rows.size + 1, columns) },
        ) { measurables, constraints ->
            val gap = TABLE_GAP.roundToPx()
            val air = TABLE_ROW_AIR.roundToPx()
            val cells = measurables.chunked(columns)
            val phrase = TABLE_PHRASE.roundToPx()
            val phraseMost = TABLE_PHRASE_MOST.roundToPx()
            val natural = IntArray(columns)
            val least = IntArray(columns)
            cells.forEachIndexed { r, line ->
                line.forEachIndexed { c, cell ->
                    val whole = cell.maxIntrinsicWidth(Constraints.Infinity)
                    val wraps = r == 0 || rows[shown[r - 1]].getOrElse(c) { "" }.length > SHORT_CELL
                    natural[c] = maxOf(natural[c], whole)
                    least[c] = maxOf(
                        least[c],
                        when {
                            !wraps -> whole
                            r == 0 -> cell.minIntrinsicWidth(Constraints.Infinity)
                            else -> minOf(whole, cell.minIntrinsicWidth(Constraints.Infinity).coerceIn(phrase, phraseMost))
                        },
                    )
                }
            }
            val between = gap * (columns - 1)
            // The scroll keeps the width it stands in as the least this may take; without one the table is as wide as it likes.
            val room = if (constraints.minWidth > 0) constraints.minWidth else natural.sum() + between
            val widths = cardColumnWidths(
                natural.toList(),
                least.toList(),
                spreads = List(columns) { it == 0 || !figures[it] },
                room = room - between,
                comfortable = CardRowsWidth.roundToPx() - between,
                widest = phraseMost,
            )
            val lefts = widths.runningFold(0) { left, width -> left + width + gap }.take(columns)
            val width = widths.sum() + between
            val holds = options.pinFirstColumn && columns > 1 && width > room && layoutDirection == LayoutDirection.Ltr && widths[0] * 100 <= room * HELD_PERCENT

            val headHeight = maxOf(
                if (options.sortable) target.roundToPx() else 0,
                cells[0].withIndex().maxOf { (c, cell) -> cell.maxIntrinsicHeight(widths[c]) },
            )
            val head = cells[0].mapIndexed { c, cell -> cell.measure(Constraints.fixed(widths[c], headHeight)) }
            val body = cells.drop(1).map { line -> line.mapIndexed { c, cell -> cell.measure(Constraints(maxWidth = widths[c])) } }
            // The words of a row stand on one line, whatever their size.
            val bases = body.map { line -> line.maxOf { it.firstLine() } }
            val lines = ArrayList<Int>(body.size)
            val tops = ArrayList<Int>(body.size)
            var bottom = headHeight
            body.forEachIndexed { r, line ->
                lines += bottom
                tops += bottom + air
                bottom += air + line.maxOf { bases[r] - it.firstLine() + it.height } + air
            }
            shape.value = TableShape(lefts, widths, lines, width, if (holds) widths[0] + gap / 2 else 0, room)

            layout(maxOf(width, constraints.minWidth), bottom) {
                // Only a held column follows the scroll, so no other table is placed again while it moves.
                val still = if (holds) scroll.value else 0
                head.forEachIndexed { c, cell -> cell.placeRelative(lefts[c] + if (c == 0) still else 0, 0) }
                body.forEachIndexed { r, line ->
                    line.forEachIndexed { c, cell ->
                        val inset = if (figures[c] && c > 0) widths[c] - cell.width else 0
                        cell.placeRelative(lefts[c] + inset + if (c == 0) still else 0, tops[r] + bases[r] - cell.firstLine())
                    }
                }
            }
        }
        if (LocalDesktopLayout.current && scrolls) HorizontalScrollbar(scroll, Modifier.fillMaxWidth().padding(top = 4.dp))
        val hidden by remember(order, scroll) { derivedStateOf { order != null && shape.value.hides(order.column, scroll.value) } }
        TableFoot(
            headers,
            rows,
            columns,
            copyable,
            sortedBy = if (hidden && order != null) options.words.sortedBy.replace(NAME_SLOT, headers.getOrElse(order.column) { "" }) else null,
            clearSort = options.words.clearSort,
        ) { sort = 0 }
    }
}

/** Where the name of a column goes in the words of [LocalReplyTableOptions]. */
private const val NAME_SLOT = "%1\$s"

/** Where a cell's first line stands, 0 for one without words. */
private fun Placeable.firstLine(): Int = this[FirstBaseline].let { if (it == AlignmentLine.Unspecified) 0 else it }

/** Whether every filled cell of [column] is a figure, so that the column is set to the end. */
internal fun isFigureColumn(rows: List<List<String>>, column: Int): Boolean {
    val filled = rows.map { ReplyTableSorting.plain(it.getOrElse(column) { "" }) }.filterNot(ReplyTableSorting::isBlankCell)
    return filled.isNotEmpty() && filled.all { ReplyTableSorting.numberOf(it) != null }
}

/**
 * How wide each column gets in [room]. Every column takes its [natural] width where they all fit, and the columns that
 * [spreads] says share what is left, up to a [comfortable] width of the whole. Where they don't fit, none goes below its
 * [least] and the rest is handed out evenly until a column has what it wants. Where even that is too much the table
 * scrolls, with no column over [widest] unless one word needs it, and the first narrow enough to be held.
 */
internal fun cardColumnWidths(natural: List<Int>, least: List<Int>, spreads: List<Boolean>, room: Int, comfortable: Int, widest: Int): List<Int> {
    val whole = natural.sum()
    if (whole <= room) {
        val takers = natural.indices.filter { spreads[it] }.ifEmpty { listOf(0) }
        val each = (minOf(room, maxOf(comfortable, whole)) - whole) / takers.size
        return natural.mapIndexed { i, width -> if (i in takers) width + each else width }
    }
    if (least.sum() <= room) {
        val widths = least.toIntArray()
        var left = room - least.sum()
        var short = widths.indices.filter { widths[it] < natural[it] }
        while (short.isNotEmpty() && left >= short.size) {
            val each = left / short.size
            short.forEach { i ->
                val more = minOf(each, natural[i] - widths[i])
                widths[i] += more
                left -= more
            }
            short = short.filter { widths[it] < natural[it] }
        }
        return widths.toList()
    }
    return natural.indices.map { i -> maxOf(least[i], minOf(natural[i], if (i == 0) minOf(widest, room * 2 / 5) else widest)) }
}

/** A column's name. Where the table sorts, it is the key for it, and the sorted one stands in full ink beside its arrow. */
@Composable
private fun HeaderCell(name: String, sorted: ReplyTableSortOrder?, toEnd: Boolean, options: ReplyTableOptions, modifier: Modifier, onSort: () -> Unit) {
    val words = options.words
    val state = sorted?.let { if (it.descending) words.descending else words.ascending }
    Box(
        modifier
            .then(if (options.sortable) Modifier.cardRowPress(label = words.sortBy.replace(NAME_SLOT, name), onClick = onSort) else Modifier)
            .semantics { if (state != null) stateDescription = state }
            .padding(bottom = 8.dp),
        contentAlignment = if (toEnd) Alignment.BottomEnd else Alignment.BottomStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The arrow's place is kept on every column, so none of them moves when another is sorted.
            if (toEnd && options.sortable) SortSign(sorted)
            Text(
                name,
                style = Theme[typography][caption],
                color = Theme[colors][if (sorted != null) text else textTertiary],
                textAlign = if (toEnd) TextAlign.End else TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (!toEnd && options.sortable) SortSign(sorted)
        }
    }
}

@Composable
private fun SortSign(sorted: ReplyTableSortOrder?) {
    Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
        if (sorted != null) {
            UnstyledIcon(if (sorted.descending) Glyphs.ArrowDown else Glyphs.ArrowUp, contentDescription = null, tint = Theme[colors][text], modifier = Modifier.size(12.dp))
        }
    }
}

/** A cell's words, or where a web address leads, as a link. */
@Composable
private fun BodyCell(words: String, first: Boolean, toEnd: Boolean, modifier: Modifier) {
    val style = if (first) cardRowStyle() else Theme[typography][bodySmall].tabularFigures()
    val link = Theme[colors][accentText]
    val line = remember(words, link) {
        buildAnnotatedString {
            if (isWebAddress(words)) {
                val styles = TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline))
                withLink(LinkAnnotation.Url(words, styles)) { append(words.substringAfter("://").removePrefix("www.").trimEnd('/')) }
            } else {
                append(words.ifBlank { "—" })
            }
        }
    }
    val ink = if (words.isBlank()) textMuted else if (first) text else textSecondary
    BasicText(line, modifier, style.copy(color = Theme[colors][ink], textAlign = if (toEnd) TextAlign.End else TextAlign.Start))
}

/** Whether a cell is a web address and nothing else. */
internal fun isWebAddress(words: String): Boolean =
    (words.startsWith("https://") || words.startsWith("http://")) && words.length > "https://".length && words.none { it.isWhitespace() }

/** Copy, and while the sorted column is out of sight what the table is sorted by, as the key that undoes it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TableFoot(headers: List<String>, rows: List<List<String>>, columns: Int, copyable: Boolean, sortedBy: String?, clearSort: String, onClearSort: () -> Unit) {
    if (!copyable && sortedBy == null) return
    val words = LocalReplyMarkdownWords.current
    // A key without a fill keeps its words on the card's edge, not its own inset.
    FlowRow(Modifier.offset(x = -ButtonSize.Small.horizontalPadding).padding(top = 2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        if (copyable) {
            CopyButton(remember(headers, rows) { markdownTable(headers, rows) }, visibleLabel = words.copyTable)
            if (LocalDesktopLayout.current) CopyButton(remember(headers, rows, columns) { tabbedTable(headers, rows, columns) }, visibleLabel = words.copyTableTsv)
        }
        if (sortedBy != null) Button(sortedBy, onClearSort, variant = ButtonVariant.Ghost, size = ButtonSize.Small, accessibleLabel = "$sortedBy, $clearSort")
    }
}

/** The table with a tab between cells, as a spreadsheet takes it. */
internal fun tabbedTable(headers: List<String>, rows: List<List<String>>, columns: Int): String =
    (listOf(headers) + rows).joinToString("\n") { row ->
        (0 until columns).joinToString("\t") { c -> row.getOrElse(c) { "" }.replace('\t', ' ').replace('\n', ' ') }
    }

/**
 * A cell of a column that scrolls under the held one stops at that one's edge. The panes are translucent, so the held
 * column can't cover it with a ground of its own.
 */
private fun Modifier.underHeld(column: Int, scroll: ScrollState, shape: State<TableShape>): Modifier =
    if (column == 0) this else drawWithContent {
        val s = shape.value
        val edge = if (s.held == 0) 0f else (s.held + scroll.value - s.lefts[column]).toFloat()
        when {
            edge <= 0f -> drawContent()
            edge < size.width -> clipRect(left = edge) { this@drawWithContent.drawContent() }
        }
    }
