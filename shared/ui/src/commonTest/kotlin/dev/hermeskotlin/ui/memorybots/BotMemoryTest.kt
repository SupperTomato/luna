package dev.hermeskotlin.ui.memorybots

import dev.hermeskotlin.core.journey.JourneyNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val DAY = 86_400L

/** What a bot remembers, as its page lists it: sentences under the days they are from. */
class BotMemoryTest {
    private val day: (Long) -> String = { "day ${it / DAY}" }

    private fun memory(index: Int, label: String, at: Long?) = JourneyNode(id = "memory:memory:$index:f$index", label = label, kind = "memory", timestamp = at)

    @Test
    fun memoriesStandUnderTheirDaysTheNewestFirst() {
        val days = rememberedDays(
            listOf(
                memory(0, "The recipes are in Drafts", 3 * DAY),
                JourneyNode(id = "weekly-notes", label = "weekly-notes", timestamp = 9 * DAY),
                memory(1, "The studio is closed on Mondays", 5 * DAY + 60),
                memory(2, "Mornings are for writing", 5 * DAY + 60),
                memory(3, "Short answers, please", null),
            ),
            bodies = emptyMap(),
            dayOf = day,
        )
        assertEquals(listOf("day 5", "day 3", null), days.map { it.name })
        // Of what was written at one time, the later in its file comes first.
        assertEquals(listOf("Mornings are for writing", "The studio is closed on Mondays"), days.first().memories.map { it.words })
    }

    @Test
    fun aMemoryIsKeptWholeAndListedAsOneSentence() {
        val node = memory(0, "The studio", 5 * DAY)
        val body = "- The **studio** is closed\n  on Mondays.\n<!-- observed:\n2026-10-01 -->"
        val memory = rememberedDays(listOf(node), mapOf(node.id to body), day).single().memories.single()
        assertEquals("- The **studio** is closed\n  on Mondays.", memory.body)
        assertEquals("The studio is closed on Mondays.", memory.words)
    }

    @Test
    fun whatCameWithoutItsTextGoesByItsTitle() {
        val memory = rememberedDays(listOf(memory(0, "Likes short answers <!-- observed: 3 -->", null)), emptyMap(), day).single().memories.single()
        assertEquals("Likes short answers", memory.words)
    }

    @Test
    fun aMinusIsNotTheMarkOfAList() {
        assertEquals("-5 °C is too cold for the plants", memoryWords("-5 °C is too cold for the plants"))
    }

    @Test
    fun theFirstOnesKeepTheNamesOfTheirDays() {
        val days = rememberedDays((0 until 5).map { memory(it, "Thing $it", (9 - it / 2) * DAY) }, emptyMap(), day)
        assertEquals(listOf(2, 2, 1), days.map { it.memories.size })
        assertEquals(listOf(2, 1), days.upTo(3).map { it.memories.size })
        assertEquals(days, days.upTo(99))
        assertTrue(days.upTo(0).isEmpty())
    }
}
