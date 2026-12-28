package dev.hermeskotlin.ui.entry3

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.EntryAutomation3Settings
import dev.hermeskotlin.ui.assistant.ScreenCapture
import dev.hermeskotlin.ui.assistant.ScreenItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When the assistant's panel offers its three prompts, and how many actions stand beside each other on a sheet. */
class Entry3PanelPromptsTest {

    private val calendar = ScreenCapture(app = "Calendar", items = listOf(ScreenItem("Dentist 09:30")))

    @Test
    fun theyAreOfferedForTheFirstQuestionAboutAScreenThatCame() {
        assertTrue(entry3OffersPrompts(AppSettings(), ChatState(), calendar, connected = true))
        assertTrue(entry3OffersPrompts(AppSettings(), ChatState(), ScreenCapture(screenshot = byteArrayOf(1)), connected = true))
        assertFalse(entry3OffersPrompts(AppSettings(), ChatState(), ScreenCapture(pending = 2), connected = true), "No screen has come yet")
        assertFalse(entry3OffersPrompts(AppSettings(), ChatState(), calendar, connected = false))
        val asked = ChatState(messages = listOf(ChatMessage.User("u1", "What's on today?")))
        assertFalse(entry3OffersPrompts(AppSettings(), asked, calendar, connected = true))
    }

    @Test
    fun theSettingPutsThemAway() {
        val off = AppSettings(entryAutomation3 = EntryAutomation3Settings(panelChips = false))
        assertFalse(entry3OffersPrompts(off, ChatState(), calendar, connected = true))
    }

    @Test
    fun actionsStandInTwosUntilAWordWouldBreak() {
        // A 360dp phone, inside the panes' margins, with the longest word of the six in English and in German.
        assertEquals(2, quickActionColumns(336.dp, longest = 86.dp))
        assertEquals(1, quickActionColumns(336.dp, longest = 118.dp))
        // The narrowest phone keeps two for short words, and large text puts them one under the other.
        assertEquals(2, quickActionColumns(296.dp, longest = 86.dp))
        assertEquals(1, quickActionColumns(296.dp, longest = 86.dp * 1.3f))
    }
}
