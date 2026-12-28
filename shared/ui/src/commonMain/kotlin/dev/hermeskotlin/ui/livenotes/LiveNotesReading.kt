package dev.hermeskotlin.ui.livenotes

import dev.hermeskotlin.core.livenotes.LiveNotesCard
import dev.hermeskotlin.core.livenotes.LiveNotesCardType
import dev.hermeskotlin.core.livenotes.LiveNotesDoc

/** The parts of the notes that stand under a name of their own. */
internal enum class LiveNotesPart { Outline, Summary, Insights, KeyPoints, Questions, Definitions, Concepts, Examples, Recaps }

/** What stands on the notes' page, one under the other ([liveNotesLines]). [key] tells the list which is which as it grows. */
internal sealed interface LiveNotesLine {
    val key: String

    /** The name of a [part], and how many things are in it where that is worth a number. */
    data class Name(val part: LiveNotesPart, val count: Int? = null) : LiveNotesLine {
        override val key get() = "part:$part"
    }

    /** The running outline, or the summary it ends as, in Markdown; blank before the first one is written. */
    data class Outline(val text: String) : LiveNotesLine {
        override val key get() = "outline"
    }

    /** An insight as it comes in, with when that was and what kind it is. */
    data class Insight(val card: LiveNotesCard, val nth: Int) : LiveNotesLine {
        override val key get() = "card:$nth"
    }

    /** The same once the page is at rest, under the name of its kind: only what it says. */
    data class Point(val text: String, val nth: Int) : LiveNotesLine {
        override val key get() = "card:$nth"
    }

    /** The transcript's name. It folds the transcript away, unless there is nothing else to read ([folds]). */
    data class Transcript(val open: Boolean, val folds: Boolean) : LiveNotesLine {
        override val key get() = "transcript"
    }

    /** Something that was said. */
    data class Sentence(val text: String, val nth: Int) : LiveNotesLine {
        override val key get() = "said:$nth"
    }

    /** Where a voice chat had the microphone, and for how long ("2:05"). */
    data class Gap(val length: String, val nth: Int) : LiveNotesLine {
        override val key get() = "said:$nth"
    }
}

/**
 * The notes in the order they are read. While they are taken ([busy]) the outline comes first and grows, then the insights,
 * the newest at the top, since what was just said is what one looks for. At rest a summary comes first, then who does what
 * and what else was worth noting, kind by kind. The transcript stands under it all, folded unless [transcriptOpen].
 */
internal fun liveNotesLines(doc: LiveNotesDoc, busy: Boolean, transcriptOpen: Boolean): List<LiveNotesLine> = buildList {
    val cards = doc.cards.withIndex().toList()
    if (busy) {
        add(LiveNotesLine.Name(LiveNotesPart.Outline))
        add(LiveNotesLine.Outline(doc.outline))
        if (cards.isNotEmpty()) {
            add(LiveNotesLine.Name(LiveNotesPart.Insights, cards.size))
            cards.asReversed().mapTo(this) { (nth, card) -> LiveNotesLine.Insight(card, nth) }
        }
    } else {
        val recaps = cards.filter { it.value.type == LiveNotesCardType.Recap }
        // A session too short for an outline still has its recaps to sum it up.
        val summary = doc.outline.ifBlank { recaps.joinToString("\n\n") { it.value.text } }
        if (summary.isNotBlank()) {
            add(LiveNotesLine.Name(LiveNotesPart.Summary))
            add(LiveNotesLine.Outline(summary))
        }
        for ((type, part) in KindsInOrder) {
            if (type == LiveNotesCardType.Recap && doc.outline.isBlank()) continue
            val kind = cards.filter { it.value.type == type }
            if (kind.isEmpty()) continue
            add(LiveNotesLine.Name(part, kind.size.takeIf { it > 1 }))
            kind.mapTo(this) { (nth, card) -> LiveNotesLine.Point(card.text, nth) }
        }
    }
    if (doc.sentences.isNotEmpty()) {
        val alone = !busy && doc.cards.isEmpty() && doc.outline.isBlank()
        val open = transcriptOpen || alone
        add(LiveNotesLine.Transcript(open, folds = !alone))
        if (open) doc.sentences.mapIndexedTo(this) { nth, said -> liveNotesGap(said)?.let { LiveNotesLine.Gap(it, nth) } ?: LiveNotesLine.Sentence(said, nth) }
    }
}

/** Key points first: in a meeting they are what was decided and who does what. */
private val KindsInOrder = listOf(
    LiveNotesCardType.ExamPoint to LiveNotesPart.KeyPoints,
    LiveNotesCardType.Question to LiveNotesPart.Questions,
    LiveNotesCardType.Definition to LiveNotesPart.Definitions,
    LiveNotesCardType.Concept to LiveNotesPart.Concepts,
    LiveNotesCardType.Example to LiveNotesPart.Examples,
    LiveNotesCardType.Recap to LiveNotesPart.Recaps,
)

/** How long a voice chat kept the microphone, where [sentence] is the mark it left in the transcript ("⏸ 2:05"); else null. */
internal fun liveNotesGap(sentence: String): String? = GAP.matchEntire(sentence)?.groupValues?.get(1)

private val GAP = Regex("⏸ (\\d+:\\d{2})")

/** The last thing that was said, for the page's foot; null before anything was. */
internal fun liveNotesHeard(doc: LiveNotesDoc): String? = doc.sentences.lastOrNull { liveNotesGap(it) == null }

/** What the page is called once it has a session: the first line of what the user said it is about; null for nothing said. */
internal fun liveNotesTitle(context: String): String? = context.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }

/** The folded set-up in a line: what the session is about, if that was said, and how often cards come. */
internal fun liveNotesSetupLine(context: String, every: String): String =
    listOf(context.split(WHITESPACE).filter { it.isNotEmpty() }.joinToString(" "), every).filter { it.isNotEmpty() }.joinToString()

private val WHITESPACE = Regex("\\s+")
