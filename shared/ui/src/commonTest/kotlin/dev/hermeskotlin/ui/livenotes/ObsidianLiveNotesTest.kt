package dev.hermeskotlin.ui.livenotes

import dev.hermeskotlin.core.livenotes.LiveNotesCard
import dev.hermeskotlin.core.livenotes.LiveNotesCardType
import dev.hermeskotlin.core.livenotes.LiveNotesDoc
import dev.hermeskotlin.core.livenotes.LiveNotesState
import dev.hermeskotlin.ui.voice.VoiceSign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What Live notes' foot shows while it listens, what its folded set-up says, and the order the notes are read in. */
class ObsidianLiveNotesTest {

    private val doc = LiveNotesDoc(
        sentences = listOf("We move the launch to Thursday.", "⏸ 2:05", "Then Robin writes to the printer."),
        cards = listOf(
            LiveNotesCard(LiveNotesCardType.Concept, "The launch depends on the printed parts.", 1),
            LiveNotesCard(LiveNotesCardType.ExamPoint, "Robin writes to the printer.", 2),
            LiveNotesCard(LiveNotesCardType.Recap, "The launch moves to Thursday.", 3),
            LiveNotesCard(LiveNotesCardType.Question, "Who tells the venue?", 4),
            LiveNotesCard(LiveNotesCardType.ExamPoint, "The launch is on Thursday.", 5),
        ),
        outline = "- Launch\n  - moves to Thursday",
    )

    private fun parts(lines: List<LiveNotesLine>) = lines.filterIsInstance<LiveNotesLine.Name>().map { it.part }

    @Test
    fun theBarSaysListeningPausedOrFinishingAndNothingAtRest() {
        assertEquals(VoiceSign.Listening, liveNotesSign(LiveNotesState(listening = true)))
        // A voice chat has the microphone: it isn't listening, though it will be again.
        assertEquals(VoiceSign.Paused, liveNotesSign(LiveNotesState(listening = true, pausedForCall = true)))
        assertEquals(VoiceSign.Working, liveNotesSign(LiveNotesState(finishing = true)))
        assertNull(liveNotesSign(LiveNotesState()))
        assertNull(liveNotesSign(LiveNotesState(doc = LiveNotesDoc(sentences = listOf("Kept.")))))
    }

    @Test
    fun theFoldedSetUpSaysWhatTheNotesAreAboutAndHowOftenCardsCome() {
        assertEquals("Biology 101, 15 s", liveNotesSetupLine("Biology 101", "15 s"))
        // Lines and doubled spaces typed into the field stay one line.
        assertEquals("Biology 101 first year, 30 s", liveNotesSetupLine("  Biology 101 \n\n first   year ", "30 s"))
        assertEquals("15 s", liveNotesSetupLine(" \n ", "15 s"))
    }

    @Test
    fun whileItListensTheOutlineGrowsOverTheNewestInsight() {
        val lines = liveNotesLines(doc, busy = true, transcriptOpen = false)
        assertEquals(listOf(LiveNotesPart.Outline, LiveNotesPart.Insights), parts(lines))
        val insights = lines.filterIsInstance<LiveNotesLine.Insight>()
        assertEquals("The launch is on Thursday.", insights.first().card.text)
        assertEquals(5, insights.size)
        assertEquals(LiveNotesLine.Transcript(open = false, folds = true), lines.last())
        // Before the first outline its place says when it comes.
        assertTrue(LiveNotesLine.Outline("") in liveNotesLines(LiveNotesDoc(), busy = true, transcriptOpen = false))
    }

    @Test
    fun atRestASummaryComesFirstThenWhoDoesWhatThenTheTranscriptFolded() {
        val lines = liveNotesLines(doc, busy = false, transcriptOpen = false)
        assertEquals(listOf(LiveNotesPart.Summary, LiveNotesPart.KeyPoints, LiveNotesPart.Questions, LiveNotesPart.Concepts, LiveNotesPart.Recaps), parts(lines))
        assertEquals(LiveNotesLine.Outline(doc.outline), lines[1])
        val points = lines.filterIsInstance<LiveNotesLine.Point>().map { it.text }
        assertEquals(listOf("Robin writes to the printer.", "The launch is on Thursday."), points.take(2))
        assertEquals(doc.cards.map { it.text }.toSet(), points.toSet(), "No insight is lost")
        assertEquals(LiveNotesLine.Transcript(open = false, folds = true), lines.last())
    }

    @Test
    fun withoutAnOutlineTheRecapsAreTheSummary() {
        val lines = liveNotesLines(doc.copy(outline = ""), busy = false, transcriptOpen = false)
        assertEquals(LiveNotesLine.Outline("The launch moves to Thursday."), lines[1])
        assertTrue(LiveNotesPart.Recaps !in parts(lines), "Said once")
    }

    @Test
    fun theOpenTranscriptSaysWhereACallHadTheMicrophone() {
        val lines = liveNotesLines(doc, busy = false, transcriptOpen = true)
        assertEquals(
            listOf(
                LiveNotesLine.Transcript(open = true, folds = true),
                LiveNotesLine.Sentence("We move the launch to Thursday.", 0),
                LiveNotesLine.Gap("2:05", 1),
                LiveNotesLine.Sentence("Then Robin writes to the printer.", 2),
            ),
            lines.takeLast(4),
        )
        assertEquals("Then Robin writes to the printer.", liveNotesHeard(doc))
        assertEquals("We move the launch to Thursday.", liveNotesHeard(doc.copy(sentences = doc.sentences.take(2))), "A pause isn't something said")
        assertNull(liveNotesHeard(LiveNotesDoc()))
    }

    @Test
    fun aTranscriptAloneIsOpenAndDoesNotFold() {
        val alone = LiveNotesDoc(sentences = listOf("Just this."))
        assertEquals(
            listOf(LiveNotesLine.Transcript(open = true, folds = false), LiveNotesLine.Sentence("Just this.", 0)),
            liveNotesLines(alone, busy = false, transcriptOpen = false),
        )
        assertEquals(LiveNotesLine.Transcript(open = false, folds = true), liveNotesLines(alone, busy = true, transcriptOpen = false).last(), "Its notes are still to come")
    }

    @Test
    fun everyLineKeepsItsKeyAsTheNotesGrow() {
        val before = liveNotesLines(doc, busy = true, transcriptOpen = true)
        val more = doc.copy(sentences = doc.sentences + "And we need tape.", cards = doc.cards + LiveNotesCard(LiveNotesCardType.Example, "Tape.", 5))
        val after = liveNotesLines(more, busy = true, transcriptOpen = true)
        for (lines in listOf(before, after)) assertEquals(lines.size, lines.map { it.key }.toSet().size, "Two lines share a key")
        assertTrue(after.map { it.key }.containsAll(before.map { it.key }))
    }

    @Test
    fun thePageIsNamedAfterTheFirstLineOfWhatItIsAbout() {
        assertEquals("Biology 101", liveNotesTitle("\n Biology 101 \nfirst year"))
        assertNull(liveNotesTitle("  \n "))
    }
}
