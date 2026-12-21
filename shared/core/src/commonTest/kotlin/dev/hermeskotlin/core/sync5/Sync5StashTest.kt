package dev.hermeskotlin.core.sync5

import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Sync5StashTest {
    private var now = 1_000L
    private val kv = InMemoryKeyValueStore()
    private fun stash() = Sync5Stash(kv, clock = { now++ }, random = Random(7))

    @Test
    fun stashedDraftsAreListedNewestFirstFromEveryChatAndKept() = runTest {
        val s = stash()
        s.stash("first thought", "https://gw.fixture.example", null, "c1", "Groceries")
        s.stash("   ", null, null, null, null)
        s.stash("second thought", "https://gw.fixture.example", "helper", "c2", "Taxes")
        assertEquals(listOf("second thought", "first thought"), s.items.value!!.map { it.text })
        // Another start reads the same list back.
        assertEquals(listOf("second thought", "first thought"), stash().load().map { it.text })
    }

    @Test
    fun pickingOneSwapsItWithWhatIsInTheBox() = runTest {
        val s = stash()
        val kept = s.stash("the long question", null, null, "c1", "Chat one")!!
        val back = s.swap(kept.id, "what I was typing", null, null, "c2", "Chat two")
        assertEquals("the long question", back)
        val list = s.items.value!!
        assertEquals(listOf("what I was typing"), list.map { it.text })
        assertEquals("Chat two", list.single().title)
        // An empty box puts nothing aside.
        assertEquals("what I was typing", s.swap(list.single().id, "  ", null, null, "c2", null))
        assertTrue(s.items.value!!.isEmpty())
        assertNull(s.swap("gone", "x", null, null, null, null))
    }

    @Test
    fun theOldestGoPastTheLimit() = runTest {
        val s = stash()
        repeat(Sync5Stash.MAX + 5) { s.stash("draft $it", null, null, null, null) }
        val list = s.items.value!!
        assertEquals(Sync5Stash.MAX, list.size)
        assertEquals("draft ${Sync5Stash.MAX + 4}", list.first().text)
    }

    @Test
    fun removeTakesOneOut() = runTest {
        val s = stash()
        val a = s.stash("a", null, null, null, null)!!
        s.stash("b", null, null, null, null)
        s.remove(a.id)
        assertEquals(listOf("b"), s.items.value!!.map { it.text })
    }
}
