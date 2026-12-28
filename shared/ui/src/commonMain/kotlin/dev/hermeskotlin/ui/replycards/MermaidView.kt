package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.MermaidDiagram
import dev.hermeskotlin.core.replycards.ReplyDataCard
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.HorizontalScrollbar
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/**
 * A diagram in the card's own hand: soft shapes with no outline, thin lines that bend, and words of the card's own size,
 * which never shrink. In the chat ([fit]) one that is too wide wraps its words sooner, a flow turns to run the other way,
 * and what is wider even so scrolls sideways. Without [fit] all of it stands in the room there is, for a viewer to zoom.
 */
@Composable
internal fun MermaidDrawing(diagram: MermaidDiagram, fit: Boolean = true) {
    val step = stringResource(Res.string.moon_cards_diagram_step)
    when (diagram) {
        is MermaidDiagram.Pie -> ChartView(remember(diagram) { sharesOf(diagram) }, tall = !fit)
        is MermaidDiagram.Flow ->
            DiagramView(diagram, remember(diagram, step) { flowWords(diagram, step) }, fit) { pen, room -> flowPicture(diagram, pen, room) }
        is MermaidDiagram.Sequence ->
            DiagramView(diagram, remember(diagram, step) { sequenceWords(diagram, step) }, fit) { pen, room -> sequencePicture(diagram, pen, room) }
    }
}

/** A pie as a chart of shares: in percent, or its own figures where it was written to show them. */
private fun sharesOf(pie: MermaidDiagram.Pie): ReplyDataCard.Chart {
    val whole = pie.slices.sumOf { it.value }
    val values = pie.slices.map { if (pie.showData) it.value else round(it.value / whole * 1000) / 10 }
    return ReplyDataCard.Chart(ReplyDataCard.ChartKind.Donut, "", pie.slices.map { it.label }, listOf(ReplyDataCard.Series("", values)), if (pie.showData) "" else "%")
}

/** Draws what [picture] makes of the room there is: how wide that is in the chat, or null where the whole is to be seen. */
@Composable
private fun DiagramView(diagram: MermaidDiagram, spoken: String, fit: Boolean, picture: (DiagramPen, Float?) -> DiagramPicture) {
    val pen = rememberDiagramPen()
    // A diagram runs the way it was written in every language, so one that scrolls starts at the left.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints {
            if (fit) {
                val room = constraints.maxWidth.toFloat()
                val drawing = remember(diagram, pen, room) { picture(pen, room) }
                val scroll = rememberScrollState()
                val scrolls by rememberScrolls(scroll)
                Column {
                    Box(Modifier.fillMaxWidth().fadeWhereMore(scroll).horizontalScroll(scroll, enabled = scrolls), contentAlignment = Alignment.Center) {
                        DiagramCanvas(drawing, 1f, spoken)
                    }
                    if (LocalDesktopLayout.current && scrolls) HorizontalScrollbar(scroll, Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            } else {
                val drawing = remember(diagram, pen) { picture(pen, null) }
                DiagramCanvas(drawing, minOf(1f, constraints.maxWidth / drawing.width, constraints.maxHeight / drawing.height), spoken)
            }
        }
    }
}

@Composable
private fun DiagramCanvas(picture: DiagramPicture, zoom: Float, spoken: String) {
    val density = LocalDensity.current
    val wide = with(density) { (picture.width * zoom).toDp() }
    val high = with(density) { (picture.height * zoom).toDp() }
    Canvas(Modifier.size(wide, high).semantics { contentDescription = spoken }) {
        scale(zoom, Offset.Zero) { picture.draw(this) }
    }
}

/** A diagram measured and placed once; every frame draws from that. */
internal class DiagramPicture(val width: Float, val height: Float, val draw: DrawScope.() -> Unit)

/** The first of [tries] no wider than [room], or the narrowest of them all. */
internal fun fitting(room: Float, tries: Sequence<DiagramPicture>): DiagramPicture {
    val wider = ArrayList<DiagramPicture>()
    for (picture in tries) {
        if (picture.width <= room) return picture
        wider += picture
    }
    return wider.minBy { it.width }
}

// ── What it is drawn with ────────────────────────────────────────────────────────────────────────────────────────

/** The width a name may take before it wraps, the widest first. */
internal val DiagramNameWidths = listOf(152.dp, 116.dp, 88.dp)

/** How many words are kept measured, so the tries at a width and the other way round share them. */
private const val WORDS_KEPT = 256

/** The theme's colours a diagram is drawn in, read from the tokens, so every scheme and high contrast follow. */
internal data class DiagramInk(val line: Color, val rail: Color, val fill: Color, val edge: Color, val note: Color, val lit: Color)

/** Words as they were set: [width] is that of their longest line, which can be less than the room they had. */
internal class DiagramText(val layout: TextLayoutResult) {
    val width: Float = (0 until layout.lineCount).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
    val height: Float = layout.size.height.toFloat()
    val size: Size get() = Size(width, height)
}

/** Sets a diagram's words and holds its colours, in the pixels of one screen. */
internal class DiagramPen(density: Density, private val measurer: TextMeasurer, private val names: TextStyle, private val quiet: TextStyle, val ink: DiagramInk) :
    Density by density {
    /** The name of a box or of somebody. */
    fun name(words: String, most: Dp) = set(words, names, most)

    /** What is said on a line, between two, or in a note. */
    fun quiet(words: String, most: Dp) = set(words, quiet, most)

    /** Wraps at [most], but never within a word: one that is longer has its own width, up to twice that. */
    private fun set(words: String, style: TextStyle, most: Dp): DiagramText {
        val room = most.roundToPx()
        val wrapped = measurer.measure(words, style, constraints = Constraints(maxWidth = room))
        val word = ceil(wrapped.multiParagraph.minIntrinsicWidth).toInt()
        return DiagramText(if (word <= room) wrapped else measurer.measure(words, style, constraints = Constraints(maxWidth = minOf(word, room * 2))))
    }
}

@Composable
private fun rememberDiagramPen(): DiagramPen {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = WORDS_KEPT)
    val names = Theme[typography][label].copy(color = Theme[colors][text], textAlign = TextAlign.Center)
    val quiet = Theme[typography][caption].copy(color = Theme[colors][textSecondary], textAlign = TextAlign.Center)
    val ink = DiagramInk(
        line = Theme[colors][textTertiary],
        rail = Theme[colors][strokeStrong],
        fill = Theme[colors][surface3],
        edge = softEdge(),
        note = Theme[colors][accentSoft],
        lit = Theme[colors][accent],
    )
    return remember(density, measurer, names, quiet, ink) { DiagramPen(density, measurer, names, quiet, ink) }
}

/** Draws [words] around their middle. */
internal fun DrawScope.drawWords(words: DiagramText, middle: Offset) =
    drawText(words.layout, topLeft = Offset(middle.x - words.layout.size.width / 2f, middle.y - words.height / 2))

/** A soft shape: its fill, and an edge only in the looks that outline things. */
internal fun DrawScope.drawSoft(shape: Path, fill: Color, edge: Color) {
    drawPath(shape, fill)
    if (edge != Color.Transparent) drawPath(shape, edge, style = Stroke(1.dp.toPx()))
}

/** A diagram's thin line: dots where it was written dotted, round at its ends and corners. */
internal fun DrawScope.diagramStroke(dotted: Boolean = false, thick: Boolean = false): Stroke {
    val width = if (thick) 2.25.dp else if (dotted) 1.6.dp else 1.25.dp
    val dots = if (dotted) PathEffect.dashPathEffect(floatArrayOf(0.5f, 4.5.dp.toPx())) else null
    return Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dots)
}

/** An open arrowhead with its tip at [tip], pointing along [way], which is one step along one axis. */
internal fun Path.addArrow(density: Density, tip: Offset, way: Offset) = with(density) {
    val back = tip - way * 6.dp.toPx()
    val aside = Offset(-way.y, way.x) * 3.75.dp.toPx()
    moveTo((back + aside).x, (back + aside).y)
    lineTo(tip.x, tip.y)
    lineTo((back - aside).x, (back - aside).y)
}

/** The ground of [size] around [middle]. */
internal fun groundOf(middle: Offset, size: Size): Rect = Rect(Offset(middle.x - size.width / 2, middle.y - size.height / 2), size)

/** The smallest ground that holds all of [grounds]. */
internal fun boundsOf(grounds: List<Rect>): Rect = Rect(grounds.minOf { it.left }, grounds.minOf { it.top }, grounds.maxOf { it.right }, grounds.maxOf { it.bottom })

// ── What it says ─────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * A flow line by line, for whoever can't see it: "from Order to Pay: yes; …", and the boxes no line leads to or from by
 * their names. [step] is how the reader's language says it, with %1$s and %2$s for the two ends.
 */
internal fun flowWords(flow: MermaidDiagram.Flow, step: String): String {
    val names = flow.nodes.associate { it.id to it.label }
    val joined = flow.edges.flatMapTo(HashSet()) { listOf(it.from, it.to) }
    val lines = flow.edges.map { stepWords(names[it.from].orEmpty(), names[it.to].orEmpty(), it.label, step) }
    return (lines + flow.nodes.filter { it.id !in joined }.map { it.label }).filter { it.isNotEmpty() }.joinToString("; ", transform = ::oneLine)
}

/** A sequence step by step, in the same words, with its notes where they stand. */
internal fun sequenceWords(sequence: MermaidDiagram.Sequence, step: String): String {
    val names = sequence.participants.associate { it.id to it.label }
    return sequence.steps.map {
        when (it) {
            is MermaidDiagram.MessageStep -> stepWords(names[it.message.from].orEmpty(), names[it.message.to].orEmpty(), it.message.text, step)
            is MermaidDiagram.NoteStep -> it.note.text
        }
    }.ifEmpty { sequence.participants.map { it.label } }.filter { it.isNotEmpty() }.joinToString("; ", transform = ::oneLine)
}

/** Where a flow starts and ends has no name: a line from there is only where it leads. */
private fun stepWords(from: String, to: String, said: String, step: String): String {
    val way = if (from.isEmpty() || to.isEmpty()) from + to else step.replace("%1\$s", from).replace("%2\$s", to)
    return if (said.isEmpty()) way else "$way: $said"
}

private fun oneLine(words: String): String = words.replace('\n', ' ')

/** 12, 12.5, not 12.0 or 12.500000001. */
internal fun trimNumber(value: Double, decimals: Int = 2): String {
    if (value.isNaN() || value.isInfinite()) return value.toString()
    var factor = 1.0
    repeat(decimals) { factor *= 10 }
    val rounded = round(value * factor) / factor
    return if (rounded == floor(rounded) && abs(rounded) < 1e15) rounded.toLong().toString() else rounded.toString()
}
