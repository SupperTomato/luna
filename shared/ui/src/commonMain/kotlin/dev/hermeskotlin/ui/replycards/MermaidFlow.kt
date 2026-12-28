package dev.hermeskotlin.ui.replycards

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.replycards.MermaidDiagram
import dev.hermeskotlin.core.replycards.MermaidDiagram.Direction
import dev.hermeskotlin.core.replycards.MermaidDiagram.Shape
import dev.hermeskotlin.core.replycards.MermaidLayout
import kotlin.math.abs
import kotlin.math.hypot

/** A flow of more boxes than this is only tried with its names at their narrowest. */
private const val FLOW_TRIES_MOST = 40

/** How far the sides of a leaning box lean, and how far a hexagon's come to a point. */
private val LEAN = 12.dp

/** How high the lid of a drum is. */
private val LID = 11.dp

/** Air inside a box beside its name, and above it. */
private val BOX_SIDE = 14.dp
private val BOX_AIR = 10.dp

/** The dot a flow starts from and the ringed one it ends in. */
private val FLOW_POINT = 16.dp

/** Between two boxes side by side, and what a line keeps from the boxes it goes round. */
private val FLOW_GAP = 20.dp
private val FLOW_AIR = 16.dp

/** From one step to the next, at least. */
private val FLOW_STEP = 38.dp

/** What the words on a line need between two steps besides their own height: the line's two ends and its arrow. */
private val FLOW_WORDS_AIR = 32.dp

private val Direction.sideways: Boolean get() = this == Direction.Right || this == Direction.Left

/** [flow] as it fits [room], or as it was written where the room is null and a viewer shows the whole. */
internal fun flowPicture(flow: MermaidDiagram.Flow, pen: DiagramPen, room: Float?): DiagramPicture {
    if (room == null) return flowPicture(flow, pen, DiagramNameWidths.first())
    val widths = if (flow.nodes.size > FLOW_TRIES_MOST) DiagramNameWidths.takeLast(1) else DiagramNameWidths
    val turned = flow.copy(direction = if (flow.direction.sideways) Direction.Down else Direction.Right)
    return fitting(room, sequenceOf(flow, turned).flatMap { way -> widths.asSequence().map { flowPicture(way, pen, it) } })
}

/** A line of the flow ready to draw, and the grounds it is left out on, where a box or somebody's words stand. */
private class FlowLine(val edge: MermaidDiagram.Edge, val line: Path, val arrows: Path, val left: List<Rect>)

private fun flowPicture(flow: MermaidDiagram.Flow, pen: DiagramPen, most: Dp): DiagramPicture = with(pen) {
    val sideways = flow.direction.sideways
    val air = FLOW_AIR.toPx()
    val names = flow.nodes.associate { it.id to name(it.label, if (it.shape == Shape.Diamond) most * 0.85f else most) }
    val sizes = flow.nodes.associate { it.id to boxSize(it.shape, names.getValue(it.id)) }
    val edges = flow.edges.filter { it.from in names && it.to in names }
    val said = edges.map { edge -> if (edge.label.isEmpty()) null else quiet(edge.label, most * 0.8f) }
    val spoken = said.map { (it?.size ?: Size.Zero).turned(sideways) }

    // A line from a box to itself runs beside it. Its room is kept on both sides, so the box stays in the middle.
    val loops = HashMap<String, Float>()
    edges.forEachIndexed { i, edge -> if (edge.from == edge.to) loops[edge.from] = (loops[edge.from] ?: 0f) + air * 1.5f + spoken[i].width }
    val placed = MermaidLayout.flow(
        flow.copy(edges = edges),
        size = { node ->
            val size = sizes.getValue(node.id)
            val beside = 2 * (loops[node.id] ?: 0f)
            if (sideways) size.width to size.height + beside else size.width + beside to size.height
        },
        gap = FLOW_GAP.toPx(),
        layerGap = maxOf(FLOW_STEP.toPx(), (spoken.maxOfOrNull { it.height } ?: 0f) + FLOW_WORDS_AIR.toPx()),
    )
    val boxes = placed.boxes.associate { it.node.id to groundOf(Offset(it.cx, it.cy), sizes.getValue(it.node.id)) }
    // The sides of a leaning box pass halfway inside the ground it stands on.
    val grounds = flow.nodes.associate { node ->
        val box = boxes.getValue(node.id)
        node.id to (if (node.shape == Shape.Slant) box.copy(left = box.left + LEAN.toPx() / 2, right = box.right - LEAN.toPx() / 2) else box).turned(sideways)
    }
    val ways = flowWays(grounds, placed.lines, spoken, air)

    val words = ways.mapIndexedNotNull { i, way -> said[i]?.let { it to way.words.turned(sideways) } }
    val taken = boxes.values + words.map { (text, middle) -> groundOf(middle, text.size).inflate(3.dp.toPx()) }
    val reach = 5.dp.toPx()
    val stretches = ways.map { way -> way.ground().turned(sideways).inflate(reach) }
    val lines = ways.mapIndexed { i, way -> flowLine(way, sideways, taken.filter { it.overlaps(stretches[i]) }) }
    val shapes = flow.nodes.map { boxPath(it.shape, boxes.getValue(it.id)) }
    val bounds = boundsOf(taken + stretches)

    DiagramPicture(bounds.width, bounds.height) {
        translate(-bounds.left, -bounds.top) {
            lines.forEach { drawFlowLine(it, ink) }
            flow.nodes.forEachIndexed { i, node ->
                val box = boxes.getValue(node.id)
                drawBox(node.shape, box, shapes[i], ink)
                val middle = if (node.shape == Shape.Cylinder) box.center + Offset(0f, LID.toPx() / 2) else box.center
                if (node.label.isNotEmpty()) drawWords(names.getValue(node.id), middle)
            }
            words.forEach { (text, middle) -> drawWords(text, middle) }
        }
    }
}

// ── The lines ────────────────────────────────────────────────────────────────────────────────────────────────────

private fun Offset.turned(sideways: Boolean) = if (sideways) Offset(y, x) else this
private fun Size.turned(sideways: Boolean) = if (sideways) Size(height, width) else this
private fun Rect.turned(sideways: Boolean) = if (sideways) Rect(top, left, bottom, right) else this

/**
 * How one line runs, worked out as if the flow ran down; one that runs sideways turns every point. [rail] is where it
 * runs along the boxes it goes round, null for a line straight on to the next, and [words] the middle of what it says.
 */
internal class FlowWay(val edge: MermaidDiagram.Edge, val start: Offset, val end: Offset, val rail: Float?, val words: Offset) {
    /** The ground its line covers. */
    fun ground(): Rect = Rect(minOf(start.x, end.x, rail ?: start.x), minOf(start.y, end.y), maxOf(start.x, end.x, rail ?: start.x), maxOf(start.y, end.y))
}

/** A step on: out of the foot of one box, across halfway, into the head of the other. */
private class FlowCurve(from: Rect, to: Rect) {
    private val down = to.center.y >= from.center.y
    val start: Offset = if (down) from.bottomCenter else from.topCenter
    val end: Offset = if (down) to.topCenter else to.bottomCenter

    /** The point of the curve that is [t] of the way along. */
    fun at(t: Float) = Offset(start.x + (end.x - start.x) * t * t * (3 - 2 * t), start.y + (end.y - start.y) * t * (1.5f * (1 - t) + t * t))

    fun passes(box: Rect) = (1 until CURVE_POINTS).any { box.contains(at(it / CURVE_POINTS.toFloat())) }
}

private const val CURVE_POINTS = 16

/**
 * How the [lines] of a flow that runs down run between its [boxes]. A step on is a curve from the foot of one box to the
 * head of the next. A step that would run behind a box on its way, or joins two that are joined already, goes round on
 * the left; a way back, and a line from a box to itself, go round on the right, so nothing lies on what it leads back
 * over. [said] is how large the words on each line are; they find a place beside each other's.
 */
internal fun flowWays(boxes: Map<String, Rect>, lines: List<MermaidLayout.Line>, said: List<Size>, air: Float): List<FlowWay> {
    val onwards = lines.filterNot { it.back }
    val leaving = onwards.groupingBy { it.edge.from }.eachCount()
    val coming = onwards.groupingBy { it.edge.to }.eachCount()
    val joined = HashSet<Pair<String, String>>()
    val written = ArrayList<Rect>()
    val laidLeft = ArrayList<Rect>()
    val laidRight = ArrayList<Rect>()
    val loopEnds = HashMap<String, Float>()
    val ways = arrayOfNulls<FlowWay>(lines.size)
    fun box(id: String) = boxes.getValue(id)

    // The shortest first, so a longer way round passes outside a shorter one. A box's own loop is the shortest.
    val order = lines.indices.sortedBy { i -> lines[i].edge.let { if (it.from == it.to) -1f else abs(box(it.from).center.y - box(it.to).center.y) } }
    for (i in order) {
        val edge = lines[i].edge
        val from = box(edge.from)
        val to = box(edge.to)
        val size = said[i]
        val curve = if (lines[i].back) null else FlowCurve(from, to)
        val clear = curve != null && joined.add(edge.from to edge.to) && boxes.values.none { it != from && it != to && curve.passes(it.inflate(air / 4)) }
        if (curve != null && clear) {
            val words = if (size == Size.Zero) curve.at(0.5f) else {
                // Where lines part the words stand nearer to where they lead, where they meet nearer to where they come from.
                val parts = (leaving[edge.from] ?: 0) > 1
                val meets = (coming[edge.to] ?: 0) > 1
                val first = if (parts && !meets) 0.68f else if (meets && !parts) 0.32f else 0.5f
                listOf(first, 0.5f, 0.65f, 0.35f).map(curve::at).firstOrNull { spot ->
                    val ground = groundOf(spot, size)
                    abs(curve.end.y - spot.y) >= (size.height + air) / 2 && abs(spot.y - curve.start.y) >= size.height / 2 && written.none { it.overlaps(ground) }
                } ?: curve.at(0.5f)
            }
            if (size != Size.Zero) written += groundOf(words, size)
            ways[i] = FlowWay(edge, curve.start, curve.end, rail = null, words)
            continue
        }

        val right = lines[i].back
        var start = if (right) from.centerRight else from.centerLeft
        var end = if (right) to.centerRight else to.centerLeft
        if (abs(end.y - start.y) < air) {
            start -= Offset(0f, air / 2)
            end += Offset(0f, air / 2)
        }
        val top = minOf(start.y, end.y)
        val bottom = maxOf(start.y, end.y)
        val middle = (top + bottom) / 2
        if (edge.from == edge.to) {
            // The room for it is kept beside its box, so it has only that to go round, and says its words past itself.
            val rail = (loopEnds[edge.from] ?: from.right) + air
            val words = Offset(rail + (air + size.width) / 2, middle)
            loopEnds[edge.from] = words.x + size.width / 2
            laidRight += Rect(rail, top, words.x + size.width / 2, bottom)
            ways[i] = FlowWay(edge, start, end, rail, words)
        } else {
            val laid = if (right) laidRight else laidLeft
            val beside = (boxes.values + laid).filter { it.bottom > top && it.top < bottom }
            val half = size.width / 2
            val out = maxOf(air, half + air / 2)
            val rail = if (right) beside.maxOf { it.right } + out else beside.minOf { it.left } - out
            laid += Rect(rail - half, top, rail + half, bottom)
            ways[i] = FlowWay(edge, start, end, rail, Offset(rail, middle))
        }
    }
    return ways.map { checkNotNull(it) }
}

/** The path of a line, drawn as if the flow ran down and turned where it runs sideways. */
private class FlowPath(private val sideways: Boolean) {
    val path = Path()

    fun move(x: Float, y: Float) = Offset(x, y).turned(sideways).let { path.moveTo(it.x, it.y) }

    fun line(x: Float, y: Float) = Offset(x, y).turned(sideways).let { path.lineTo(it.x, it.y) }

    /** Round the corner at [x], [y] to [toX], [toY]. */
    fun corner(x: Float, y: Float, toX: Float, toY: Float) =
        if (sideways) path.quadraticTo(y, x, toY, toX) else path.quadraticTo(x, y, toX, toY)

    /** To [toX], [toY], leaving and arriving straight down. */
    fun curve(fromX: Float, halfway: Float, toX: Float, toY: Float) =
        if (sideways) path.cubicTo(halfway, fromX, halfway, toX, toY, toX) else path.cubicTo(fromX, halfway, toX, halfway, toX, toY)
}

private fun Density.flowLine(way: FlowWay, sideways: Boolean, left: List<Rect>): FlowLine {
    val line = FlowPath(sideways)
    val arrows = Path()
    // An arrow stops just short of the box, so its tip is seen.
    val short = 2.dp.toPx()
    val start = way.start
    val end = way.end
    val on = if (end.y >= start.y) 1f else -1f
    fun arrow(tip: Offset, to: Offset) = arrows.addArrow(this, tip.turned(sideways), to.turned(sideways))
    line.move(start.x, start.y)
    if (way.rail == null) {
        val tip = Offset(end.x, end.y - on * short)
        line.curve(start.x, (start.y + tip.y) / 2, tip.x, tip.y)
        if (way.edge.arrow) arrow(tip, Offset(0f, on))
        if (way.edge.bothEnds) arrow(Offset(start.x, start.y + on * short), Offset(0f, -on))
    } else {
        val rail = way.rail
        val out = if (rail >= start.x) 1f else -1f
        val round = minOf(minOf(12.dp.toPx(), abs(end.y - start.y) / 2), minOf(abs(rail - start.x), abs(rail - end.x)))
        val tip = Offset(end.x + out * short, end.y)
        line.line(rail - out * round, start.y)
        line.corner(rail, start.y, rail, start.y + on * round)
        line.line(rail, end.y - on * round)
        line.corner(rail, end.y, rail - out * round, end.y)
        line.line(tip.x, tip.y)
        if (way.edge.arrow) arrow(tip, Offset(-out, 0f))
        if (way.edge.bothEnds) arrow(Offset(start.x + out * short, start.y), Offset(-out, 0f))
    }
    return FlowLine(way.edge, line.path, arrows, left)
}

/** The panes are translucent, so a line stops where something stands instead of being covered by it. */
private fun DrawScope.drawFlowLine(line: FlowLine, ink: DiagramInk) = withTransform(
    { line.left.forEach { clipRect(it.left, it.top, it.right, it.bottom, ClipOp.Difference) } },
) {
    drawPath(line.line, ink.line, style = diagramStroke(line.edge.dotted, line.edge.thick))
    drawPath(line.arrows, ink.line, style = diagramStroke(thick = line.edge.thick))
}

// ── The boxes ────────────────────────────────────────────────────────────────────────────────────────────────────

/** How large a box is round its name, so that every shape holds the whole of it. */
private fun Density.boxSize(shape: Shape, name: DiagramText): Size {
    val wide = name.width + 2 * BOX_SIDE.toPx()
    val high = name.height + 2 * BOX_AIR.toPx()
    return when (shape) {
        Shape.Start, Shape.End -> Size(FLOW_POINT.toPx(), FLOW_POINT.toPx())
        Shape.Diamond -> Size(name.width * 1.5f + 16.dp.toPx(), name.height * 2.2f + 24.dp.toPx())
        Shape.Circle -> (hypot(name.width, name.height) + 14.dp.toPx()).let { Size(it, it) }
        Shape.Hexagon, Shape.Slant, Shape.Subroutine -> Size(wide + LEAN.toPx(), high)
        Shape.Cylinder -> Size(wide, high + LID.toPx())
        Shape.Stadium -> Size(wide + 8.dp.toPx(), high)
        Shape.Rect, Shape.Round -> Size(maxOf(wide, 52.dp.toPx()), high)
    }
}

private fun Density.boxPath(shape: Shape, box: Rect): Path {
    val lean = LEAN.toPx()
    val soft = 7.dp.toPx()
    return when (shape) {
        Shape.Diamond -> softPolygon(listOf(box.topCenter, box.centerRight, box.bottomCenter, box.centerLeft), soft)
        Shape.Hexagon -> softPolygon(
            listOf(
                Offset(box.left + lean, box.top), Offset(box.right - lean, box.top), box.centerRight,
                Offset(box.right - lean, box.bottom), Offset(box.left + lean, box.bottom), box.centerLeft,
            ),
            soft,
        )
        Shape.Slant -> softPolygon(listOf(Offset(box.left + lean, box.top), box.topRight, Offset(box.right - lean, box.bottom), box.bottomLeft), soft)
        Shape.Cylinder -> Path().apply {
            val lid = LID.toPx()
            moveTo(box.left, box.top + lid / 2)
            arcTo(Rect(box.left, box.top, box.right, box.top + lid), 180f, 180f, forceMoveTo = false)
            lineTo(box.right, box.bottom - lid / 2)
            arcTo(Rect(box.left, box.bottom - lid, box.right, box.bottom), 0f, 180f, forceMoveTo = false)
            close()
        }
        Shape.Start, Shape.End, Shape.Circle, Shape.Stadium -> roundPath(box, box.height / 2)
        Shape.Round -> roundPath(box, 16.dp.toPx())
        Shape.Rect, Shape.Subroutine -> roundPath(box, 8.dp.toPx())
    }
}

/** [box] with round corners. */
internal fun roundPath(box: Rect, radius: Float): Path = Path().apply { addRoundRect(RoundRect(box, CornerRadius(minOf(radius, box.minDimension / 2)))) }

/** A shape with straight sides whose corners are rounded off. */
private fun softPolygon(corners: List<Offset>, soft: Float): Path = Path().apply {
    corners.forEachIndexed { i, corner ->
        val from = corner.towards(corners[(i + corners.size - 1) % corners.size], soft)
        val to = corner.towards(corners[(i + 1) % corners.size], soft)
        if (i == 0) moveTo(from.x, from.y) else lineTo(from.x, from.y)
        quadraticTo(corner.x, corner.y, to.x, to.y)
    }
    close()
}

/** The point [by] from here on the way to [other], half the way at most. */
private fun Offset.towards(other: Offset, by: Float): Offset {
    val way = other - this
    val long = way.getDistance()
    return if (long == 0f) this else this + way * (minOf(by, long / 2) / long)
}

/** Where the flow starts and ends is a small lit disc, everything else a soft shape. */
private fun DrawScope.drawBox(shape: Shape, box: Rect, path: Path, ink: DiagramInk) {
    if (shape == Shape.Start) return drawPath(path, ink.lit)
    if (shape == Shape.End) {
        val ring = 1.5.dp.toPx()
        drawCircle(ink.lit, (box.width - ring) / 2, box.center, style = Stroke(ring))
        return drawCircle(ink.lit, box.width / 4, box.center)
    }
    drawSoft(path, ink.fill, ink.edge)
    val hair = 1.dp.toPx()
    if (shape == Shape.Subroutine) {
        val inset = LEAN.toPx() / 2
        listOf(box.left + inset, box.right - inset).forEach { x -> drawLine(ink.rail, Offset(x, box.top), Offset(x, box.bottom), hair) }
    }
    if (shape == Shape.Cylinder) {
        val lid = LID.toPx()
        drawArc(ink.rail, 0f, 180f, useCenter = false, topLeft = box.topLeft, size = Size(box.width, lid), style = Stroke(hair))
    }
}
