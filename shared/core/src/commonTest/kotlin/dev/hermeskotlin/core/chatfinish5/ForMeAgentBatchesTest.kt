package dev.hermeskotlin.core.chatfinish5

import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.ToolReceipt
import dev.hermeskotlin.core.chatextras4.ForMeTask
import dev.hermeskotlin.core.chatextras4.ForMeTasks
import dev.hermeskotlin.core.chatextras4.forMeChatKey
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** chatfinish5: Hermes's For me steps become one notice per batch, never the user's own; the badge's count. Invented data. */
class ForMeAgentBatchesTest {
    private var clock = 1_000L
    private val chat = forMeChatKey("https://fixture.example", null, "s1")

    @Test
    fun stepsFiledWithinThreeSecondsAreOneBatchWithTheOpenCount() = runTest {
        val tasks = ForMeTasks(InMemoryKeyValueStore()) { clock++ }
        val batches = ForMeAgentBatches(backgroundScope, tasks)
        val seen = mutableListOf<ForMeBatch>()
        backgroundScope.launch { batches.batches.collect { seen += it } }
        runCurrent()

        tasks.add(chat, "Water the fixture plants")
        batches.filed(chat, "s1", null, "Garden", tasks.addAll(chat, listOf("Sign the form"), ForMeTask.BY_AGENT))
        advanceTimeBy(2_000)
        batches.filed(chat, "s1", null, "Garden", tasks.addAll(chat, listOf("Call the bank", "Book a slot"), ForMeTask.BY_AGENT))
        advanceTimeBy(2_999)
        runCurrent()
        assertTrue(seen.isEmpty(), "still within 3 s of the last step")
        advanceTimeBy(2)
        runCurrent()

        val batch = seen.single()
        assertEquals(listOf("Sign the form", "Call the bank", "Book a slot"), batch.items)
        assertEquals("s1", batch.sessionId)
        assertEquals("Garden", batch.title)
        // The user's own step counts toward the badge, but isn't told.
        assertEquals(4, batch.openCount)
    }

    @Test
    fun aStepTheUserAddsNeverNotifies() = runTest {
        val tasks = ForMeTasks(InMemoryKeyValueStore()) { clock++ }
        val batches = ForMeAgentBatches(backgroundScope, tasks)
        val seen = mutableListOf<ForMeBatch>()
        backgroundScope.launch { batches.batches.collect { seen += it } }
        runCurrent()
        val mine = listOfNotNull(tasks.add(chat, "Bring the fixture passport"))
        batches.filed(chat, "s1", null, null, mine)
        advanceTimeBy(10_000)
        runCurrent()
        assertTrue(seen.isEmpty())
    }

    @Test
    fun eachChatIsItsOwnBatch() = runTest {
        val tasks = ForMeTasks(InMemoryKeyValueStore()) { clock++ }
        val batches = ForMeAgentBatches(backgroundScope, tasks)
        val seen = mutableListOf<ForMeBatch>()
        backgroundScope.launch { batches.batches.collect { seen += it } }
        runCurrent()
        val other = forMeChatKey("https://fixture.example", "work", "s2")
        batches.filed(chat, "s1", null, null, tasks.addAll(chat, listOf("One"), ForMeTask.BY_AGENT))
        batches.filed(other, "s2", "work", null, tasks.addAll(other, listOf("Two"), ForMeTask.BY_AGENT))
        advanceTimeBy(3_100)
        runCurrent()
        assertEquals(setOf("s1", "s2"), seen.map { it.sessionId }.toSet())
        assertEquals("work", seen.first { it.sessionId == "s2" }.profile)
    }

    private fun call(id: String, running: Boolean, items: List<String> = listOf("Sign the form")) =
        ToolActivity(id, "request_human_task", running = running, receipt = if (running) null else ToolReceipt.ForMe(items))

    private fun state(running: Boolean, vararg tools: ToolActivity) =
        ChatState(storedSessionId = "s1", running = running, messages = listOf(ChatMessage.Assistant("a1", tools = tools.toList())))

    @Test
    fun onlyCallsThatFinishLiveAreFiledAndEachOnce() {
        val seen = ForMeAgentSeen()
        // From history, with no turn running: marked seen, never filed.
        assertTrue(forMeAgentFinished(state(false, call("old", false)), seen).isEmpty())
        // Seen running, then finished: filed once.
        assertTrue(forMeAgentFinished(state(true, call("old", false), call("c1", true)), seen).isEmpty())
        assertEquals(listOf("c1"), forMeAgentFinished(state(true, call("old", false), call("c1", false)), seen).map { it.first })
        assertTrue(forMeAgentFinished(state(false, call("old", false), call("c1", false)), seen).isEmpty())
        // Started and finished between two looks while the turn runs: still filed.
        assertEquals(listOf("c2"), forMeAgentFinished(state(true, call("c2", false)), seen).map { it.first })
    }

    @Test
    fun theBadgeCountsOpenStepsOnlyWhileItsSwitchIsOn() = runTest {
        val settings = SettingsStore(InMemoryKeyValueStore(), backgroundScope)
        val tasks = ForMeTasks(InMemoryKeyValueStore()) { clock++ }
        tasks.add(chat, "One")
        val done = tasks.add(chat, "Two")!!
        tasks.toggle(chat, done.id)
        settings.settings.first { it != null }
        assertEquals(0, forMeBadgeCount(settings, tasks).first())
        settings.update { it.copy(forMeBadge = true) }
        assertEquals(1, forMeBadgeCount(settings, tasks).first())
        assertEquals(0, forMeBadgeCount(settings, null).first())
    }
}
