package dev.hermeskotlin.ui.replycards

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.replycards.MermaidDiagram

/** With more steps than this the names stand at the foot again, so one needn't scroll back to see who is who. */
private const val SEQUENCE_FOOT = 8

/** Air inside somebody's box, beside the name and above it. */
private val HEAD_SIDE = 14.dp
private val HEAD_AIR = 9.dp

/** How far a message to oneself runs out and down. */
private val SELF_OUT = 24.dp
private val SELF_DOWN = 14.dp

/** Between two steps, and between what a message says and its line. */
private val SEQUENCE_STEP = 20.dp
private val SEQUENCE_WORDS = 6.dp

/** [sequence] with its words wrapped so that it fits [room], or at their widest where the room is null. */
internal fun sequencePicture(sequence: MermaidDiagram.Sequence, pen: DiagramPen, room: Float?): DiagramPicture =
    if (room == null) sequencePicture(sequence, pen, DiagramNameWidths.first())
    else fitting(room, DiagramNameWidths.asSequence().map { sequencePicture(sequence, pen, it) })

/** The stretch of columns a message runs over, and how wide its words are. */
internal data class MessageSpan(val from: Int, val to: Int, val width: Float)

/**
 * Where everybody's line stands, from the first one's: far enough apart for the [heads] above them, [air] between two, and
 * for what is said between two of them. What a message past others still lacks is shared by the gaps it crosses.
 */
internal fun lifelines(heads: List<Float>, messages: List<MessageSpan>, air: Float): List<Float> {
    val gaps = FloatArray((heads.size - 1).coerceAtLeast(0)) { (heads[it] + heads[it + 1]) / 2 + air }
    messages.sortedBy { it.to - it.from }.forEach { message ->
        val crossed = message.from until message.to
        val lack = message.width - crossed.fold(0f) { sum, i -> sum + gaps[i] }
        if (lack > 0) crossed.forEach { gaps[it] += lack / (message.to - message.from) }
    }
    return gaps.runningFold(0f) { at, gap -> at + gap }
}

/** A message's line ready to draw, and the ground it covers. */
private class SequenceLine(val line: Path, val arrow: Path, val dotted: Boolean, val ground: Rect)

/** The line of [message] at the height [y] from one lifeline to another, or a little way out and back to its own. */
private fun Density.sequenceLine(message: MermaidDiagram.Message, from: Float, to: Float, y: Float): SequenceLine {
    val line = Path()
    val arrow = Path()
    // An arrow stops just short of the line it points at, so its tip is seen.
    val short = 2.dp.toPx()
    line.moveTo(from, y)
    if (from == to) {
        val loop = Rect(from, y, from + SELF_OUT.toPx(), y + SELF_DOWN.toPx())
        line.lineTo(loop.right - loop.height / 2, y)
        line.arcTo(Rect(loop.right - loop.height, y, loop.right, loop.bottom), -90f, 180f, forceMoveTo = false)
        line.lineTo(from + short, loop.bottom)
        if (message.arrow) arrow.addArrow(this, Offset(from + short, loop.bottom), Offset(-1f, 0f))
        return SequenceLine(line, arrow, message.dashed, loop)
    }
    val way = if (to > from) 1f else -1f
    line.lineTo(to - way * short, y)
    if (message.arrow) arrow.addArrow(this, Offset(to - way * short, y), Offset(way, 0f))
    return SequenceLine(line, arrow, message.dashed, Rect(minOf(from, to), y, maxOf(from, to), y))
}

private fun sequencePicture(sequence: MermaidDiagram.Sequence, pen: DiagramPen, most: Dp): DiagramPicture = with(pen) {
    val people = sequence.participants
    val columns = people.withIndex().associate { (i, somebody) -> somebody.id to i }
    val names = people.map { name(it.label, most * 0.8f) }
    val said = sequence.steps.map { step ->
        when (step) {
            is MermaidDiagram.MessageStep -> quiet(step.message.text, most * 1.3f)
            is MermaidDiagram.NoteStep -> quiet(step.note.text, most * 1.1f)
        }
    }
    val inset = 10.dp.toPx()
    val spans = sequence.steps.mapIndexedNotNull { i, step ->
        val message = (step as? MermaidDiagram.MessageStep)?.message ?: return@mapIndexedNotNull null
        val from = columns[message.from] ?: 0
        val to = columns[message.to] ?: 0
        when {
            from != to -> MessageSpan(minOf(from, to), maxOf(from, to), said[i].width + 2 * inset)
            // What one says to oneself stands before the next one's line; the last has nobody after it.
            from < people.lastIndex -> MessageSpan(from, from + 1, maxOf(said[i].width, SELF_OUT.toPx()) + 2 * inset)
            else -> null
        }
    }
    val centres = lifelines(names.map { it.width + 2 * HEAD_SIDE.toPx() }, spans, air = 14.dp.toPx())
    val headHeight = names.maxOf { it.height } + 2 * HEAD_AIR.toPx()
    val heads = names.mapIndexed { i, name -> groundOf(Offset(centres[i], headHeight / 2), Size(name.width + 2 * HEAD_SIDE.toPx(), headHeight)) }

    val lines = ArrayList<SequenceLine>()
    val words = ArrayList<Pair<DiagramText, Offset>>()
    val notes = ArrayList<Rect>()
    val step = SEQUENCE_STEP.toPx()
    var y = headHeight + step
    sequence.steps.forEachIndexed { i, entry ->
        val text = said[i]
        when (entry) {
            is MermaidDiagram.MessageStep -> {
                val from = centres[columns[entry.message.from] ?: 0]
                val to = centres[columns[entry.message.to] ?: 0]
                if (entry.message.text.isNotEmpty()) {
                    val middle = if (from == to) from + inset + text.width / 2 else (from + to) / 2
                    words += text to Offset(middle, y + text.height / 2)
                    y += text.height + SEQUENCE_WORDS.toPx()
                }
                lines += sequenceLine(entry.message, from, to, y)
                y += step + if (from == to) SELF_DOWN.toPx() else 0f
            }
            is MermaidDiagram.NoteStep -> {
                val over = entry.note.over.mapNotNull { columns[it] }.ifEmpty { listOf(0) }
                val from = centres[over.min()]
                val to = centres[over.max()]
                val air = 7.dp.toPx()
                val ground = Rect(0f, y, maxOf(text.width, to - from) + 2 * inset, y + text.height + 2 * air).let { it.translate((from + to - it.width) / 2, 0f) }
                notes += ground
                words += text to ground.center
                y = ground.bottom + step
            }
        }
    }
    val end = y
    val foot = if (sequence.steps.size <= SEQUENCE_FOOT) emptyList() else people.mapIndexed { i, somebody ->
        val name = quiet(somebody.label, most * 0.8f)
        name to Offset(centres[i], end + SEQUENCE_WORDS.toPx() + name.height / 2)
    }

    val written = (words + foot).map { (text, middle) -> groundOf(middle, text.size) }
    val bounds = boundsOf(heads + notes + written + lines.map { it.ground } + Rect(centres.first(), 0f, centres.last(), end))
    val taken = notes + words.map { (text, middle) -> groundOf(middle, text.size).inflate(3.dp.toPx()) }
    val shapes = heads.mapIndexed { i, head -> roundPath(head, if (people[i].actor) head.height / 2 else 8.dp.toPx()) }
    val noted = notes.map { roundPath(it, 8.dp.toPx()) }
    val rim = 1.dp.toPx()

    DiagramPicture(bounds.width + 2 * rim, bounds.height + 2 * rim) {
        translate(rim - bounds.left, rim - bounds.top) {
            centres.forEach { x ->
                withTransform({ taken.filter { x in it.left..it.right }.forEach { clipRect(it.left, it.top, it.right, it.bottom, ClipOp.Difference) } }) {
                    drawLine(ink.rail, Offset(x, headHeight), Offset(x, end), 1.dp.toPx())
                }
            }
            shapes.forEachIndexed { i, shape ->
                drawSoft(shape, ink.fill, ink.edge)
                drawWords(names[i], heads[i].center)
            }
            noted.forEach { drawSoft(it, ink.note, ink.edge) }
            lines.forEach {
                drawPath(it.line, ink.line, style = diagramStroke(it.dotted))
                drawPath(it.arrow, ink.line, style = diagramStroke())
            }
            (words + foot).forEach { (text, middle) -> drawWords(text, middle) }
        }
    }
}
