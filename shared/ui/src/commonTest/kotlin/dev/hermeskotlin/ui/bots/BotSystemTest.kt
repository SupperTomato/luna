package dev.hermeskotlin.ui.bots

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The bots as worlds round Hermes' Moon: when they are drawn so, and that each has a place of its own. */
class BotSystemTest {
    private val phones = listOf(300.dp, 320.dp, 360.dp, 412.dp)

    private fun distance(from: DpOffset, to: DpOffset): Dp = hypot((from.x - to.x).value, (from.y - to.y).value).dp

    @Test
    fun theListTakesOverWhereTheSystemHasNoRoom() {
        for (others in 1..7) assertTrue(botsAsSystem(others, 360.dp, fontScale = 1f, plain = false), "$others others")
        assertFalse(botsAsSystem(0, 360.dp, fontScale = 1f, plain = false), "nobody to go round")
        assertFalse(botsAsSystem(8, 360.dp, fontScale = 1f, plain = false), "too many")
        assertFalse(botsAsSystem(3, 280.dp, fontScale = 1f, plain = false), "a narrow pane")
        assertFalse(botsAsSystem(3, 360.dp, fontScale = 1.3f, plain = false), "large text")
        assertFalse(botsAsSystem(3, 360.dp, fontScale = 1f, plain = true), "a cover screen or high contrast")
    }

    @Test
    fun aBotStandsNearerTheMoreItDoes() {
        val idle = listOf(60.0, 5 * 3_600.0, 3 * 86_400.0, 30 * 86_400.0).map { botNearness(busy = false, idleSeconds = it) }
        assertEquals(idle.sortedDescending(), idle)
        assertEquals(1f, botNearness(busy = true, idleSeconds = null))
        assertTrue(idle.first() < 1f)
        assertEquals(0f, botNearness(busy = false, idleSeconds = null))
    }

    @Test
    fun theFrontPlacesComeFirst() {
        for (width in listOf(320.dp, 360.dp, 412.dp)) for (others in 1..7) {
            val plan = SystemPlan(width, others)
            val down = systemSeats(others).map { plan.place(it).y }
            assertEquals(down.sortedDescending(), down, "$others others at $width")
        }
    }

    @Test
    fun theBusiestBotGetsTheFrontPlaceAndTheOthersKeepTheirOrder() {
        val seats = seatedOrbiters(listOf(Orbiter("first", 0.2f), Orbiter("busy", 1f), Orbiter("second", 0.2f)))
        assertEquals(systemSeats(3), listOf("busy", "first", "second").map { seats[it] })
    }

    @Test
    fun worldsKeepClearOfTheMoonAndOfEachOtherAndTheirNamesStayOnThePage() {
        for (width in phones + 600.dp) for (others in 1..7) {
            val plan = SystemPlan(width, others)
            // As large as they get.
            val world = plan.world(1f)
            val places = systemSeats(others).map(plan::place)
            assertEquals(others, places.size)
            places.forEachIndexed { i, place ->
                val at = "world $i of $others at $width"
                assertTrue(distance(place, DpOffset.Zero) > (plan.moon + world) / 2, "$at runs into the Moon")
                assertTrue(abs(place.x.value).dp + plan.cell / 2 <= width / 2, "$at has its name cut")
                places.drop(i + 1).forEach { other -> assertTrue(distance(place, other) > world, "$at runs into its neighbour") }
            }
        }
    }

    @Test
    fun aWorldGoesTheShorterWayRound() {
        assertEquals(20f, turnBetween(350f, 10f))
        assertEquals(-20f, turnBetween(10f, 350f))
        assertEquals(0f, turnBetween(42f, 42f))
        // Its turn goes on past a whole one as it moves.
        assertEquals(-30f, turnBetween(400f, 10f))
    }
}
