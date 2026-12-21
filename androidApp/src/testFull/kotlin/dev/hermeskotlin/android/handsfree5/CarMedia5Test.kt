package dev.hermeskotlin.android.handsfree5

import android.app.Application
import android.media.session.PlaybackState
import android.os.Bundle
import android.service.media.MediaBrowserService
import android.view.KeyEvent
import dev.hermeskotlin.android.car4.Car4Hermes
import dev.hermeskotlin.android.car4.Car4Job
import dev.hermeskotlin.android.car4.Car4JobSource
import dev.hermeskotlin.android.car4.Car4Outbox
import dev.hermeskotlin.android.car4.Car4Presence
import dev.hermeskotlin.android.car4.Car4Relay
import dev.hermeskotlin.android.car4.Car4Speaker
import dev.hermeskotlin.wearlink.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CarMedia5Test {
    private class FakeRelay : Car4Relay {
        val asks = mutableListOf<WatchAsk>()
        val stops = mutableListOf<String>()
        val chatRequests = mutableListOf<String>()
        override val busy = MutableStateFlow(false)
        override fun chats(requestId: String) { chatRequests += requestId }
        override fun history(request: HistoryRequest) = Unit
        override fun ask(ask: WatchAsk, recording: ByteArray?) { asks += ask }
        override fun stop(askId: String) { stops += askId }
    }

    private class FakeSpeaker : Car4Speaker {
        override val speaking = MutableStateFlow(false)
        val said = mutableListOf<String>()
        override fun speak(scope: WatchScope?, text: String) { said += text }
        override fun stop() = Unit
    }

    private class FakeMic : CarMedia5Mic {
        var starts = 0
        var cancels = 0
        override fun start() { starts++ }
        override fun cancel() { cancels++ }
        override fun release() = Unit
    }

    private val relay = FakeRelay()
    private val speaker = FakeSpeaker()
    private val outbox = Car4Outbox()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var clock = 0L
    private var ids = 0
    private val mic = FakeMic()

    private val words = CarMedia5Words(
        appName = "Luna", listening = "Listening…", listeningHint = "Say it", working = "Working…", speaking = "Hermes",
        idleHint = "Press play", playAgain = "Press play again", notHeard = "Didn’t hear that",
    )

    private val hermes = Car4Hermes(relay, outbox, speaker, object : Car4JobSource {
        override suspend fun jobs() = Result.success(emptyList<Car4Job>())
        override suspend fun run(job: Car4Job) = true
    }, scope, moreInChat = { "More in the chat." }, newId = { "id-${++ids}" }).also { it.start() }

    private fun controller() = CarMedia5Controller(hermes, words) { clock }.also { it.attach(mic, scope) }

    @After
    fun tearDown() {
        scope.cancel()
        Car4Presence.reset()
    }

    @Test
    fun aPlayRightAsTheDriveStartsIsSetAsideOnceThenTalks() {
        val c = controller()
        clock = 1_000
        c.play()
        assertEquals(0, mic.starts)
        assertEquals(CarMedia5Card(CarMedia5Phase.Idle, "Luna", "Press play again"), c.card())
        c.play()
        assertEquals(1, mic.starts)
        assertEquals(CarMedia5Phase.Listening, c.card().phase)
        c.heardSoFar("what's the")
        assertEquals("what's the", c.card().subtitle)
        c.heard("What's the weather tomorrow")
        assertEquals("What's the weather tomorrow", relay.asks.single().text)
        assertEquals(CarMedia5Phase.Working, c.card().phase)
        assertEquals("What's the weather tomorrow", c.card().subtitle)
    }

    @Test
    fun choosingTalkInTheListIsNeverSetAside() {
        val c = controller()
        c.play(fromList = true)
        assertEquals(1, mic.starts)
        // Stop while listening: nothing goes out.
        c.stop()
        assertEquals(1, mic.cancels)
        c.heard("late words")
        assertTrue(relay.asks.isEmpty())
        assertEquals(CarMedia5Phase.Idle, c.card().phase)
    }

    @Test
    fun theWheelsDoublePressCountsOnceAndStopsAReply() = runBlocking {
        val c = controller()
        clock = 10_000
        assertTrue(c.key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, down = true, repeat = 0))
        assertEquals(1, mic.starts)
        clock = 10_400
        // Within the guard: the second press of a double press does nothing.
        assertTrue(c.key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, down = true, repeat = 0))
        assertEquals(CarMedia5Phase.Listening, c.card().phase)
        c.heard("Turn the music down")
        // The reply is working: the wheel's button stops it.
        clock = 13_000
        c.key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, down = true, repeat = 0)
        assertEquals(listOf(relay.asks.single().id), relay.stops)
        // Other keys aren't this surface's.
        assertFalse(c.key(KeyEvent.KEYCODE_VOLUME_UP, down = true, repeat = 0))
    }

    @Test
    fun voiceSearchAndTheKeyboardSendTheirWordsAndNothingHeardSaysSo() {
        val c = controller()
        clock = 9_000
        c.play()
        c.heard("")
        assertEquals("Didn’t hear that", c.card().subtitle)
        c.play()
        c.micFailed("The microphone is busy.")
        assertEquals("The microphone is busy.", c.card().subtitle)
        assertTrue(relay.asks.isEmpty())
        c.search("  Remind me to call the garage  ")
        assertEquals("Remind me to call the garage", relay.asks.single().text)
        c.search("   ")
        assertEquals(1, relay.asks.size)
    }

    @Test
    fun theCardReadsTheReplyWhileItsSpoken() = runBlocking {
        val c = controller()
        c.search("Hello")
        val ask = relay.asks.single()
        outbox.send(Car4Outbox.NODE, WearPaths.REPLY, WearJson.encode(ReplyUpdate(ask.id, ReplyPhase.Done, text = "Hi there.\nHow can I help?")))
        speaker.speaking.value = true
        assertEquals(CarMedia5Card(CarMedia5Phase.Speaking, "Hermes", "Hi there. How can I help?"), c.card())
        speaker.speaking.value = false
        assertEquals(CarMedia5Phase.Idle, c.card().phase)
    }

    @Test
    fun onlyAndroidAutoMayBrowseAndNeverForResumption() {
        assertTrue(carMedia5MayBrowse(CarMedia5Service.ANDROID_AUTO, null))
        assertFalse(carMedia5MayBrowse("org.fixture.player", null))
        val recent = Bundle().apply { putBoolean(MediaBrowserService.BrowserRoot.EXTRA_RECENT, true) }
        assertFalse(carMedia5MayBrowse(CarMedia5Service.ANDROID_AUTO, recent))
    }

    @Test
    fun idleOffersPlayAndEverythingElseStop() {
        val idle = carMedia5Playback(CarMedia5Phase.Idle)
        assertEquals(PlaybackState.STATE_PAUSED, idle.state)
        assertTrue(idle.actions and PlaybackState.ACTION_PLAY != 0L)
        assertTrue(idle.actions and PlaybackState.ACTION_PLAY_FROM_SEARCH != 0L)
        for (phase in listOf(CarMedia5Phase.Listening, CarMedia5Phase.Working, CarMedia5Phase.Speaking)) {
            val state = carMedia5Playback(phase)
            assertTrue(state.actions and PlaybackState.ACTION_STOP != 0L)
            assertEquals(0L, state.actions and PlaybackState.ACTION_PLAY)
        }
    }

    @Test
    fun longLinesAreCut() {
        assertEquals("a b", carMedia5Line("a\n  b"))
        assertEquals(120, carMedia5Line("x".repeat(300)).length)
    }
}
