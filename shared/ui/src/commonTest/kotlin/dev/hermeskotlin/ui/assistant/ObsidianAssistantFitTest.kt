package dev.hermeskotlin.ui.assistant

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.ui.voice.DictationState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * How the assistant's panel shares out the height it has: a tall phone, the cover screen, and what the keyboard leaves
 * of either. The line to ask on comes first, then the panel's first line, then the rim of the moon it listens with. And
 * what the one lit key does next.
 */
class ObsidianAssistantFitTest {

    @Test
    fun aTallWindowLeavesAQuarterToTheAppBehind() {
        val fit = assistantCardFit(800.dp)
        assertEquals(600f, fit.maxHeight.value, 0.01f)
        assertTrue(fit.header)
    }

    @Test
    fun theCoverScreenUsesMoreOfItsHeightAndKeepsTheHeader() {
        val fit = assistantCardFit(350.dp)
        assertEquals(308f, fit.maxHeight.value, 0.01f)
        assertTrue(fit.header)
    }

    @Test
    fun aKeyboardOverTheCoverScreenLeavesTheRoomToTheComposer() {
        val fit = assistantCardFit(150.dp)
        assertFalse(fit.header, "The header gives way before the field and Send do")
        assertEquals(142f, fit.maxHeight.value, 0.01f, "All of the window but a strip of the app behind")
    }

    @Test
    fun theCardStaysInItsWindowAndNeverJumpsAsTheKeyboardSlides() {
        val cards = (0..1200).map { assistantCardFit(it.dp).maxHeight.value }
        cards.forEachIndexed { window, card -> assertTrue(card in 0f..window + 0.01f, "A ${card}dp card in a ${window}dp window") }
        cards.zipWithNext().forEachIndexed { window, (from, to) ->
            assertTrue(to - from in -0.01f..1.01f, "From ${window}dp to ${window + 1}dp the card went from $from to $to")
        }
    }

    @Test
    fun theHeaderComesAndGoesOnce() {
        val shown = (0..1200).map { assistantCardFit(it.dp).header }
        assertFalse(shown.first())
        assertTrue(shown.last())
        assertEquals(1, shown.zipWithNext().count { (a, b) -> a != b })
    }

    @Test
    fun theRimStandsOnAPhoneAndTheCoverScreenButNotOverAKeyboard() {
        fun shows(window: Int) = assistantShowsRim(assistantCardFit(window.dp).maxHeight)
        assertTrue(shows(800))
        assertTrue(shows(350))
        assertFalse(shows(280), "What a keyboard leaves of a small phone")
        assertFalse(shows(150), "What a keyboard leaves of the cover screen")
        val all = (0..1200).map(::shows)
        assertEquals(1, all.zipWithNext().count { (a, b) -> a != b }, "It comes and goes once as the keyboard slides")
        // Without the first line nothing would say that the panel listens but the rim, and the words have no room over it.
        for (window in 0..1200) if (shows(window)) assertTrue(assistantCardFit(window.dp).header, "A rim without a first line in ${window}dp")
    }

    @Test
    fun theLitKeyIsTheMicrophoneUntilThereIsSomethingToSend() {
        val idle = AssistantCardState(AssistantPhase.Ready, connected = true)
        assertEquals(AssistantKey.Dictate, assistantKey(idle, hasText = false))
        assertEquals(AssistantKey.Send, assistantKey(idle, hasText = true))
        assertEquals(AssistantKey.Send, assistantKey(idle.copy(includeScreen = true), hasText = false), "The screen is a question by itself")
        assertEquals(AssistantKey.Dictate, assistantKey(idle.copy(includeScreen = true, screenOffered = false), hasText = false), "It went with the first question")
        val circled = ScreenContext("Calendar", listOf("Dentist 09:30"), null, circled = true)
        assertEquals(AssistantKey.Send, assistantKey(idle.copy(circled = circled, screenOffered = false), hasText = false))
    }

    @Test
    fun theLitKeyEndsWhatIsUnderWay() {
        val listening = AssistantCardState(AssistantPhase.Ready, connected = true, dictation = DictationState(recording = true))
        assertEquals(AssistantKey.Finish, assistantKey(listening, hasText = true), "Finishing sends what was said")
        assertEquals(AssistantKey.Writing, assistantKey(listening.copy(dictation = DictationState(transcribing = true)), hasText = true))
        val running = AssistantCardState(AssistantPhase.Ready, chat = ChatState(running = true), connected = true, includeScreen = true)
        assertEquals(AssistantKey.Stop, assistantKey(running, hasText = false))
        assertEquals(AssistantKey.Send, assistantKey(running, hasText = true), "Words typed meanwhile correct the turn")
    }

    @Test
    fun onlyWhatHasSomethingInItIsShown() {
        val asked = ChatMessage.User("u1", "What's on today?")
        val answer = ChatMessage.Assistant("a1", text = "The dentist, at 09:30.")
        val shown = assistantExchanges(listOf(asked, ChatMessage.Assistant("a0"), answer, ChatMessage.User("u2", "Reacted", hidden = true)))
        assertEquals(listOf(asked, answer), shown)
    }
}
