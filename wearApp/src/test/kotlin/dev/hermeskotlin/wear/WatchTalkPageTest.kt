package dev.hermeskotlin.wear

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.wearlink.ReplyPhase
import dev.hermeskotlin.wearlink.ReplyUpdate
import dev.hermeskotlin.wearlink.WatchChat
import dev.hermeskotlin.wearlink.WatchRing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the talk page and the chats say for what goes on, in which light, and what brings the talk page up by itself. */
class WatchTalkPageTest {

    private val rest = Listening()
    private val chat = WatchLine.Raw("Weekend in Kyoto")
    private val cover = TalkMiddle.Cover("Weekend in Kyoto", WatchLine.Raw("Opus 5.5"))
    private val call = WatchCallState("call-1", CallStage.Live)

    private fun turn(phase: ReplyPhase, text: String = "", said: String? = "Will it rain?", activity: String? = null, error: String? = null, id: String = "ask-1") =
        WatchTurn(id, said, ReplyUpdate(id, phase, text = text, activity = activity, error = error))

    private fun middle(mic: Listening = rest, call: WatchCallState? = null, turn: WatchTurn? = null, speaking: Boolean = false): TalkMiddle =
        talkMiddle(mic, call, turn, speaking, cover)

    private fun mood(mic: Listening = rest, call: WatchCallState? = null, turn: WatchTurn? = null, speaking: Boolean = false): WatchMood =
        talkMood(mic, call, turn, speaking)

    @Test
    fun atRestThePageIsItsChat() {
        assertEquals(cover, middle())
        assertEquals(WatchMood.Idle, mood())
    }

    @Test
    fun theMicrophoneGoesBeforeEverythingElse() {
        val earlier = turn(ReplyPhase.Done, text = "Light rain.")
        assertEquals(TalkMiddle.Words(WatchLine.Res(R.string.wear_listening), chat), middle(Listening(recording = true), turn = earlier))
        assertEquals(WatchMood.Listening, mood(Listening(recording = true), turn = earlier, speaking = true))
        assertEquals(TalkMiddle.Words(WatchLine.Res(R.string.wear_checking_phone), chat), middle(Listening(waiting = true), turn = earlier))
        assertEquals(WatchMood.Working, mood(Listening(waiting = true), turn = earlier))
        // Trouble is the one thing here a tap puts away.
        assertEquals(TalkMiddle.Words(NOTHING_HEARD, notice = true), middle(Listening(error = NOTHING_HEARD), turn = earlier))
        assertEquals(WatchMood.Failed, mood(Listening(error = NOTHING_HEARD), turn = earlier))
        // In a chat not begun there is no name to give yet.
        assertEquals(
            TalkMiddle.Words(WatchLine.Res(R.string.wear_listening), WatchLine.Res(R.string.wear_history_assistant)),
            talkMiddle(Listening(recording = true), null, null, false, TalkMiddle.Cover(title = null)),
        )
    }

    @Test
    fun aCallThatIsOverSaysHowItEnded() {
        val over = call.copy(stage = CallStage.Ended)
        assertEquals(TalkMiddle.Words(WatchLine.Res(R.string.wear_call_ended), chat), middle(call = over))
        assertEquals(WatchMood.Idle, mood(call = over))
        assertEquals(TalkMiddle.Words(WatchLine.Raw("The call dropped"), chat), middle(call = over.copy(error = "The call dropped")))
        assertEquals(WatchMood.Failed, mood(call = over.copy(error = "The call dropped")))
    }

    @Test
    fun whileHermesWorksThePageHasTheQuestionAndWhatIsDoneAboutIt() {
        val searching = turn(ReplyPhase.Working, activity = "Searching the web")
        assertEquals(TalkMiddle.Words(WatchLine.Raw("Will it rain?"), WatchLine.Raw("Searching the web"), asked = true), middle(turn = searching))
        assertEquals(WatchMood.Working, mood(turn = searching))
        val waits = turn(ReplyPhase.WaitingOnPhone)
        assertEquals(TalkMiddle.Words(WatchLine.Raw("Will it rain?"), WatchLine.Res(R.string.wear_waiting_on_phone), asked = true), middle(turn = waits))
        assertEquals(WatchMood.Waiting, mood(turn = waits))
        // Not written down yet, there is only what is done with it.
        assertEquals(TalkMiddle.Words(WatchLine.Res(R.string.wear_transcribing), chat), middle(turn = turn(ReplyPhase.Transcribing, said = null)))
    }

    @Test
    fun anAnswerStandsUnderItsQuestionFromItsFirstWords() {
        val coming = turn(ReplyPhase.Working, text = "Light")
        assertEquals(TalkMiddle.Answer("Will it rain?", "Light", WatchLine.Res(R.string.wear_thinking)), middle(turn = coming))
        val whole = turn(ReplyPhase.Done, text = "Light rain after four.")
        assertEquals(TalkMiddle.Answer("Will it rain?", "Light rain after four."), middle(turn = whole))
        assertEquals(WatchMood.Idle, mood(turn = whole))
        // Read aloud, the page says so in words as well as in its light.
        assertEquals(TalkMiddle.Answer("Will it rain?", "Light rain after four.", WatchLine.Res(R.string.wear_now_speaking)), middle(turn = whole, speaking = true))
        assertEquals(WatchMood.Speaking, mood(turn = whole, speaking = true))
        // One that broke off keeps what came, and says why it goes no further.
        val broken = turn(ReplyPhase.Failed, text = "Light", error = "The gateway went away")
        assertEquals(TalkMiddle.Answer("Will it rain?", "Light", WatchLine.Raw("The gateway went away")), middle(turn = broken))
        assertEquals(WatchMood.Failed, mood(turn = broken))
    }

    @Test
    fun aTurnWithoutAnAnswerSaysWhyOrWhatWasAsked() {
        assertEquals(
            TalkMiddle.Words(WatchLine.Raw("No answer"), WatchLine.Res(R.string.wear_said, listOf("Will it rain?"))),
            middle(turn = turn(ReplyPhase.Failed, error = "No answer")),
        )
        assertEquals(TalkMiddle.Words(WatchLine.Res(R.string.wear_something_wrong), chat), middle(turn = turn(ReplyPhase.Failed, said = null)))
        // Stopped before a word came.
        assertEquals(TalkMiddle.Words(WatchLine.Raw("Will it rain?"), asked = true), middle(turn = turn(ReplyPhase.Done)))
        assertEquals(TalkMiddle.Words(chat), middle(turn = turn(ReplyPhase.Done, said = null)))
    }

    @Test
    fun aVoiceWithNoTurnOfItsOwnSaysHowToStopIt() {
        assertEquals(TalkMiddle.Words(WatchLine.Res(R.string.wear_now_speaking), WatchLine.Res(R.string.wear_tap_to_stop)), middle(speaking = true))
        assertEquals(WatchMood.Speaking, mood(speaking = true))
    }

    @Test
    fun eachNewThingBringsTheTalkPageUpOnce() {
        assertNull(talkNow(null, null, rest))
        assertNull(talkNow(call.copy(stage = CallStage.Ended), null, rest))
        // One turn is one thing until it ends, known by its ask: a reply into a thread is told from the others by it.
        assertEquals("ask-1", talkNow(null, turn(ReplyPhase.Sending), rest))
        assertEquals("ask-1", talkNow(null, turn(ReplyPhase.Working, text = "Light"), rest))
        assertNull(talkNow(null, turn(ReplyPhase.Done, text = "Light rain."), rest))
        assertEquals("ask-2", talkNow(null, turn(ReplyPhase.Sending, id = "ask-2"), rest))
        // A recording after one that failed is a new one, though the failure still stands there.
        val recording = talkNow(null, null, Listening(recording = true))
        assertEquals(recording, talkNow(null, null, Listening(waiting = true)))
        val failed = talkNow(null, null, Listening(error = NOTHING_HEARD))
        assertTrue(recording != null && failed != null && recording != failed)
        assertNotEquals(talkNow(call, null, rest), talkNow(call.copy(id = "call-2"), null, rest))
    }

    @Test
    fun aChatsLineSaysWhatGoesOnInIt() {
        assertNull(hereNow(null, null, speaking = false))
        assertNull(hereNow(call.copy(stage = CallStage.Ended), turn(ReplyPhase.Done, text = "Light rain."), speaking = false))
        assertEquals(WatchLine.Res(R.string.wear_call_live) to MoonState.Working, hereNow(call, null, speaking = false))
        assertEquals(WatchLine.Raw("Searching the web") to MoonState.Working, hereNow(null, turn(ReplyPhase.Working, activity = "Searching the web"), speaking = false))
        assertEquals(WatchLine.Res(R.string.wear_waiting_on_phone) to MoonState.NeedsYou, hereNow(null, turn(ReplyPhase.WaitingOnPhone), speaking = false))
        assertEquals(WatchLine.Res(R.string.wear_now_speaking) to MoonState.Working, hereNow(null, turn(ReplyPhase.Done, text = "Light rain."), speaking = true))
    }

    @Test
    fun theHomeNamesAFewOthersAndNoneTwice() {
        val chats = (1..6).map { WatchChat("c$it", "Chat $it") }
        assertEquals(listOf("c1", "c2", "c3"), homeChats(chats, current = null, waiting = emptyList()).map { it.id })
        // The one the watch talks in and the one that waits have rows of their own above these.
        assertEquals(listOf("c2", "c4", "c5"), homeChats(chats, current = "c1", waiting = listOf(WatchRing("r1", "c3", "Chat 3"))).map { it.id })
    }

    @Test
    fun theLastWordsUnderAChatAreItsOwn() {
        val picked = WatchChatChoice("c1", "Weekend in Kyoto")
        // Just picked, it has said nothing here: the reply the watch kept is another chat's.
        assertNull(lastSaid(picked, turn = null, kept = "Water the tomatoes."))
        assertEquals("Light rain after 4 pm", lastSaid(picked.copy(model = "Opus 5.5"), turn = null, kept = "Light rain **after 4 pm**"))
        assertEquals("Light rain", lastSaid(picked, turn(ReplyPhase.Working, text = "Light rain"), kept = "Water the tomatoes."))
        assertNull(lastSaid(picked.copy(contextPercent = 12), turn(ReplyPhase.Sending), kept = null))
    }

    @Test
    fun theLightAnswersToTheVoiceAndEveryStateHasItsOwn() {
        for (mood in listOf(WatchMood.Listening, WatchMood.Speaking)) {
            val quiet = rimLight(mood, Moonlight, voice = 0f)
            val loud = rimLight(mood, Moonlight, voice = 1f)
            assertTrue(loud.strength > quiet.strength && loud.reach > quiet.reach, "$mood")
        }
        val lights = WatchMood.entries.associateWith { rimLight(it, Moonlight) }
        assertEquals(WatchMood.entries.size, lights.values.map { Triple(it.core, it.strength, it.half) }.distinct().size)
        // At rest, and muted, nothing burns beyond the edge.
        assertEquals(setOf(WatchMood.Idle, WatchMood.Muted), lights.filterValues { it.strength == 0f }.keys)
    }

    @Test
    fun theKeyStandsOnTheEdgeAndThePagesEndAboveIt() {
        for (near in listOf(0f, 0.7f, 1f)) {
            val dial = 192f
            val key = dial - 9f - WatchTarget.value
            assertTrue(rimPlace(dial, dial, near).top < key, "The key hangs over the edge at $near")
            assertTrue(footRoom(192.dp, near) > 192.dp - key.dp, "The last line lies under the key at $near")
        }
    }
}
