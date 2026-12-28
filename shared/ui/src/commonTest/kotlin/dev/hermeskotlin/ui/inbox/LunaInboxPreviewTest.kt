package dev.hermeskotlin.ui.inbox

import dev.hermeskotlin.core.chat.ClarifyQuestion
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.core.proactive.ProactiveBriefJob
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A report's start on its Inbox row: a Markdown table reads as its cells, not as pipes and rules. */
class LunaInboxPreviewTest {
    @Test
    fun aTableReadsAsItsCells() {
        val report = "**Backups:** all 6 finished.\n\n| Host | Size |\n|---|---|\n| nas | 412 GB |\n"
        assertEquals("Backups: all 6 finished. Host, Size nas, 412 GB", report.toPreview())
    }

    @Test
    fun aRowLeavesOutTheHeadingItOpensWith() {
        assertEquals("Weather: clear", "# Morning briefing\n\n**Weather:** clear".lunaRowPreview())
        assertEquals("Only a heading", "# Only a heading".lunaRowPreview())
    }

    @Test
    fun emphasisMarksGoButSnakeCaseAndProductsStay() {
        assertEquals(
            "Test reply Here is bold, italic and inline code. my_file_name and 2*3*4 stay",
            "## Test reply\nHere is **bold**, *italic* and `inline code`.\nmy_file_name and 2*3*4 stay".toPreview(),
        )
    }

    @Test
    fun textWithoutATableIsAsBefore() {
        assertEquals("Outside -12 Inside 20", "- Outside -12\n* Inside 20".toPreview())
    }

    @Test
    fun aRowOfOneJobIsHeadedByItsReportsFirstSentence() {
        assertEquals("All 6 backups finished" to "The oldest is 3 days old.", "All 6 backups finished. The oldest is 3 days old.".lunaRowStart())
        assertEquals("All 6 backups finished" to "nas: 412 GB", "# Nightly backup\n\nAll 6 backups finished.\n- nas: 412 GB".lunaRowStart())
        // "OK" by itself would head every row alike.
        assertEquals("OK. All good" to null, "OK. All good.".lunaRowStart())
        // A number's point ends no sentence.
        assertEquals("The disk is 81.5 percent full" to null, "The disk is 81.5 percent full".lunaRowStart())
        assertEquals("" to null, "".lunaRowStart())
    }

    @Test
    fun theDailyBriefReadsAsItsWordsRatherThanItsJson() {
        val brief = InboxRun(
            job = "brief", run = "report", label = ProactiveBriefJob.NAME,
            text = """
                {"headline": "A calm day", "summary": "One meeting, then nothing.",
                 "sections": [{"id": "today", "title": "Today", "items": [{"title": "Sample meeting", "time": "16:00", "detail": "In the small room"}]}]}
            """.trimIndent(),
        )
        assertEquals("A calm day", brief.rowPreview())
        assertEquals("A calm day" to null, brief.rowStart())
        assertEquals("## A calm day\n\nOne meeting, then nothing.\n\n### Today\n\n- **16:00 Sample meeting**\n  In the small room", brief.reads())
        // Any other job's report stays as it wrote it, JSON or not.
        val other = brief.copy(label = "Sample job")
        assertEquals(other.text, other.reads())
    }

    @Test
    fun whatHasLeftAListStaysInItsPlaceUntilItHasFolded() {
        fun shown(before: String, now: String) = withLeaving(before.toList(), now.toList()) { it.toString() }.joinToString("")
        assertEquals("abc", shown(before = "abc", now = "ac"))
        assertEquals("abc", shown(before = "abc", now = ""))
        assertEquals("abcd", shown(before = "abc", now = "cd"))
        assertEquals("xa", shown(before = "a", now = "xa"))
    }

    @Test
    fun theInboxAnswersOneQuestionWhoseChoicesFitTheirKeys() {
        fun answered(vararg questions: ClarifyQuestion) = InputRequest.Clarify("sample", questions.toList()).answeredHere
        val plain = ClarifyQuestion(qid = null, question = "Which sample?")
        assertTrue(answered(plain))
        assertTrue(answered(plain.copy(choices = listOf("The first", "The second"))))
        // A form is sent as one, and a sentence doesn't fit a key: both are answered in their chat.
        assertFalse(answered(plain, plain))
        assertFalse(answered(plain.copy(choices = listOf("The first", "The second, but only once every one of the others has been looked at"))))
        // Of several choices each is a chip, on one line.
        val several = plain.copy(choices = listOf("Every sample there has been so far"))
        assertTrue(answered(several))
        assertFalse(answered(several.copy(multiSelect = true)))
        assertFalse(answered(plain.copy(question = " ")))
    }
}
