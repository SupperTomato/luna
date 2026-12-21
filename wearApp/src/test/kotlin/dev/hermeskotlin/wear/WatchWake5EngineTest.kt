package dev.hermeskotlin.wear

import dev.hermeskotlin.wearlink.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The keyword model as the watch's wake engine (watchwake5), with stand-ins for the model, the microphone and the recognizer. */
class WatchWake5EngineTest {
    private class Engine(var available: Boolean = true, val answer: WakeHeard = WakeHeard.NotHeard, val takesMs: Long = 0) : WatchWakeEngine {
        val windows = mutableListOf<Long>()
        override fun available() = available
        override suspend fun listen(phrases: List<String>, windowMs: Long): WakeHeard {
            windows += windowMs
            if (takesMs > 0) delay(takesMs)
            return answer
        }
    }

    /** A keyword model that hears [heard] in the [atChunk]th tenth of a second, and spells only [spells]. */
    private class Model(var ready: Boolean = true, val spells: Set<String> = setOf("hey luna"), val heard: String? = "hey luna", val atChunk: Int = 3) : Listen4KeywordModel {
        var opened = 0
        var closed = 0
        override fun ready() = ready
        override fun open(phrases: List<String>, sensitivity: Listen4KeywordSensitivity): Listen4KeywordStream? {
            val known = phrases.filter { it in spells }
            if (known.isEmpty()) return null
            opened++
            return object : Listen4KeywordStream {
                var chunks = 0
                override fun accept(samples: FloatArray, count: Int): String? = if (++chunks == atChunk) heard?.takeIf { it in known } else null
                override fun close() {
                    closed++
                }
            }
        }
    }

    private class Mic(var opens: Boolean = true) : Listen4AudioSource {
        var open = 0
        override fun open(): Listen4AudioInput? = if (!opens) null else object : Listen4AudioInput {
            init {
                open++
            }
            override fun read(buffer: ShortArray): Int {
                Thread.sleep(2)
                return buffer.size
            }
            override fun close() {
                open--
            }
        }
    }

    private fun keyword(model: Model, mic: Mic) = WatchKeywordWakeAdapter(Listen4KeywordWakeEngine(model, mic, io = Dispatchers.Default))

    @Test
    fun theAdapterHearsThePhraseAndLetsTheMicrophoneGo(): Unit = runBlocking {
        val mic = Mic()
        val model = Model()
        val adapter = keyword(model, mic)
        assertTrue(adapter.available())
        assertEquals(WakeHeard.Heard, adapter.listen(listOf("hey luna"), 5_000))
        assertEquals(0, mic.open)
        assertEquals(1, model.closed)
    }

    @Test
    fun theAdapterKeepsTheEnginesFourOutcomes(): Unit = runBlocking {
        assertEquals(WakeHeard.NotHeard, keyword(Model(heard = null), Mic()).listen(listOf("hey luna"), 300))
        assertEquals(WakeHeard.NotHeard, keyword(Model(), Mic()).listen(emptyList(), 300))
        assertEquals(WakeHeard.Unavailable, keyword(Model(ready = false), Mic()).listen(listOf("hey luna"), 300))
        assertEquals(WakeHeard.Unavailable, keyword(Model(), Mic()).listen(listOf("ハロー"), 300))
        assertEquals(WakeHeard.Failed, keyword(Model(), Mic(opens = false)).listen(listOf("hey luna"), 300))
        assertFalse(keyword(Model(ready = false), Mic()).available())
    }

    @Test
    fun theRecognizerListensUnlessTheKeywordModelIsPicked() = runTest {
        val recognizer = Engine(answer = WakeHeard.Heard)
        val keyword = Engine(answer = WakeHeard.Heard)
        val engine = WatchWake5Engine(recognizer, keyword = { null }, lowBattery = { false })
        assertEquals(WakeHeard.Heard, engine.listen(listOf("hey luna"), 5_000))
        assertEquals(listOf(5_000L), recognizer.windows)
        assertTrue(keyword.windows.isEmpty())
    }

    @Test
    fun pickedAndReadyTheKeywordModelListensInsteadOfTheRecognizer() = runTest {
        val recognizer = Engine()
        val keyword = Engine(answer = WakeHeard.Heard)
        val engine = WatchWake5Engine(recognizer, keyword = { keyword }, lowBattery = { false })
        assertEquals(WakeHeard.Heard, engine.listen(listOf("hey luna"), 5_000))
        assertEquals(listOf(5_000L), keyword.windows)
        assertTrue(recognizer.windows.isEmpty())
        // Its other outcomes are its own: the window goes on as with the recognizer.
        assertEquals(WakeHeard.Failed, WatchWake5Engine(recognizer, { Engine(answer = WakeHeard.Failed) }, { false }).listen(listOf("x"), 5_000))
        assertEquals(WakeHeard.NotHeard, WatchWake5Engine(recognizer, { Engine(answer = WakeHeard.NotHeard) }, { false }).listen(listOf("x"), 5_000))
        assertTrue(recognizer.windows.isEmpty())
    }

    @Test
    fun aModelNotHereYetOrBrokenLeavesItToTheRecognizer() = runTest {
        val recognizer = Engine(answer = WakeHeard.Heard)
        val missing = Engine(available = false, answer = WakeHeard.Heard)
        val engine = WatchWake5Engine(recognizer, keyword = { missing }, lowBattery = { false })
        assertTrue(engine.available())
        assertEquals(WakeHeard.Heard, engine.listen(listOf("hey luna"), 5_000))
        assertTrue(missing.windows.isEmpty())
        // A keyword engine that throws while being made counts as missing too.
        assertEquals(WakeHeard.Heard, WatchWake5Engine(recognizer, keyword = { error("broken") }, lowBattery = { false }).listen(listOf("hey luna"), 5_000))
    }

    @Test
    fun aPhraseTheModelCantSpellHandsTheRestOfTheWindowToTheRecognizer() = runTest {
        val recognizer = Engine(answer = WakeHeard.Heard)
        val unspellable = Engine(answer = WakeHeard.Unavailable, takesMs = 1_200)
        val engine = WatchWake5Engine(recognizer, keyword = { unspellable }, lowBattery = { false }, now = { currentTime })
        assertEquals(WakeHeard.Heard, engine.listen(listOf("ハロー"), 5_000))
        assertEquals(listOf(3_800L), recognizer.windows)
        // Nothing left of the window: nothing more listens.
        val late = Engine(answer = WakeHeard.Unavailable, takesMs = 5_000)
        val after = Engine(answer = WakeHeard.Heard)
        assertEquals(WakeHeard.NotHeard, WatchWake5Engine(after, { late }, { false }, now = { currentTime }).listen(listOf("x"), 5_000))
        assertTrue(after.windows.isEmpty())
    }

    @Test
    fun onALowBatteryTheKeywordModelStops() = runTest {
        val recognizer = Engine(answer = WakeHeard.Heard)
        val keyword = Engine(answer = WakeHeard.Heard)
        var low = true
        val engine = WatchWake5Engine(recognizer, keyword = { keyword }, lowBattery = { low })
        engine.listen(listOf("hey luna"), 5_000)
        assertTrue(keyword.windows.isEmpty())
        assertEquals(1, recognizer.windows.size)
        low = false
        engine.listen(listOf("hey luna"), 5_000)
        assertEquals(1, keyword.windows.size)
        // Neither can listen: the window is skipped, as before.
        assertFalse(WatchWake5Engine(Engine(available = false), { Engine(available = false) }, { false }).available())
        assertFalse(WatchWake5Engine(Engine(available = false), { keyword }, { true }).available())
        assertTrue(WatchWake5Engine(Engine(available = false), { keyword }, { false }).available())
    }

    @Test
    fun inAWakeWindowTheKeywordModelStartsWhatTheMicButtonDoes(): Unit = runBlocking {
        val mic = Mic()
        val engine = WatchWake5Engine(Engine(available = false), keyword = { keyword(Model(), mic) }, lowBattery = { false })
        var started = 0
        val outcome = WatchWakeWindow(engine, claim = { true }).run(listOf("hey luna"), background = false, ready = { true }, start = { started++ })
        assertEquals(WakeOutcome.Started, outcome)
        assertEquals(1, started)
        assertEquals(0, mic.open)
    }
}
