package dev.hermeskotlin.ui.roomsbots

import dev.hermeskotlin.core.roomsbots.ArenaAnswer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How the Arena puts what its bots said, and are saying, into rounds. */
class ArenaPageTest {
    @Test
    fun whoIsStillWritingStandsAfterWhoIsDone() {
        val rounds = arenaRounds(
            answers = listOf(ArenaAnswer("painter", 1, "Blue"), ArenaAnswer("mason", 1, "", error = "timeout")),
            live = mapOf(("gardener" to 1) to "Gre"),
        )
        assertEquals(
            listOf(1 to listOf(ArenaWords("painter", "Blue"), ArenaWords("mason", "", error = "timeout"), ArenaWords("gardener", "Gre", whole = false))),
            rounds,
        )
    }

    @Test
    fun anAnswerTakesThePlaceOfItsHalf() {
        val rounds = arenaRounds(listOf(ArenaAnswer("painter", 1, "Blue")), mapOf(("painter" to 1) to "Bl"))
        assertEquals(listOf(ArenaWords("painter", "Blue")), rounds.single().second)
    }

    @Test
    fun roundsStandInTheirOrder() {
        val rounds = arenaRounds(
            answers = listOf(ArenaAnswer("painter", 2, "Still blue"), ArenaAnswer("painter", 1, "Blue")),
            live = mapOf(("mason" to 2) to "Gre"),
        )
        assertEquals(listOf(1, 2), rounds.map { it.first })
        assertEquals(listOf("painter", "mason"), rounds.last().second.map { it.bot })
        assertTrue(arenaRounds(emptyList(), emptyMap()).isEmpty())
    }
}
