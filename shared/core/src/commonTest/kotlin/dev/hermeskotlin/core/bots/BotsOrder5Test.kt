package dev.hermeskotlin.core.bots

import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class BotsOrder5Test {
    private fun bot(name: String, pinned: Boolean = false) = Bot(
        name,
        uiMeta = if (pinned) buildJsonObject { putJsonObject(BotMeta.KEY) { put("pinned", true) } } else null,
    )

    @Test
    fun eachGroupKeepsItsFrozenOrderAndPinnedStayOnTop() {
        // As the roster lists them by activity: pinned first.
        val byActivity = listOf(bot("p2", pinned = true), bot("p1", pinned = true), bot("c"), bot("a"), bot("b"))
        val manual = botsInManualOrder(byActivity, listOf("a", "p1", "b", "p2", "c"))
        assertEquals(listOf("p1", "p2", "a", "b", "c"), manual.map { it.name })
    }

    @Test
    fun aNewBotGoesToTheEndOfItsGroup() {
        val byActivity = listOf(bot("pinnedNew", pinned = true), bot("p"), bot("fresh"), bot("old"))
        val manual = botsInManualOrder(byActivity, listOf("p", "old"))
        assertEquals(listOf("pinnedNew", "p", "old", "fresh"), manual.map { it.name })
    }

    @Test
    fun noOrderYetKeepsActivity() {
        val byActivity = listOf(bot("x"), bot("y"))
        assertEquals(byActivity, botsInManualOrder(byActivity, emptyList()))
    }

    @Test
    fun theFrozenOrderFollowsWhatShowsAndKeepsBotsMissingFromOneRead() {
        assertEquals(listOf("b", "a", "gone"), frozenBotsOrder(listOf("b", "a"), listOf("a", "gone", "b")))
        assertEquals(listOf("a"), frozenBotsOrder(emptyList(), listOf("a")))
    }

    @Test
    fun moveUpAndDownStopAtTheEnds() {
        val names = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), movedBot(names, "b", up = true))
        assertEquals(listOf("a", "c", "b"), movedBot(names, "b", up = false))
        assertEquals(names, movedBot(names, "a", up = true))
        assertEquals(names, movedBot(names, "c", up = false))
        assertEquals(names, movedBot(names, "zz", up = true))
    }

    @Test
    fun theSortIsKeptPerGateway() = runTest {
        val kv = InMemoryKeyValueStore()
        val store = BotsOrder5Store(kv)
        store.set("https://one.fixture.example", BotsOrder5(manual = true, order = listOf("a", "a", "b")))
        val again = BotsOrder5Store(kv)
        again.load()
        assertEquals(BotsOrder5(true, listOf("a", "b")), again.orders.value["https://one.fixture.example"])
        assertEquals(null, again.orders.value["https://two.fixture.example"])
    }
}
