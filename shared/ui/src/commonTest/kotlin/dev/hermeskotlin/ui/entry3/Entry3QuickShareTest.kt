package dev.hermeskotlin.ui.entry3

import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.DraftStart
import dev.hermeskotlin.core.entry3.Entry3ShareAction
import dev.hermeskotlin.core.entry3.entry3ShareMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class Entry3QuickShareTest {
    @Test
    fun noQuickActionCreatesAMessageWithoutTextOrFiles() {
        for (action in Entry3ShareAction.entries) {
            assertEquals("", entry3ShareMessage(action, null, 0), action.name)
            assertEquals("", entry3ShareMessage(action, " \n\t", 0), action.name)
        }
    }

    @Test
    fun summarizeKeepsTheFileErrorWithoutSchedulingASend() {
        val draft = ComposeDraft(notice = "File too large.")
        val quick = entry3QuickDraft(draft, Entry3ShareAction.Summarize)

        assertNotEquals(DraftStart.Send, quick.start)
        assertEquals(draft.notice, quick.notice)
    }
}
