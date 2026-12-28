package dev.hermeskotlin.ui.rooms

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How a room's members share the one square its row gives their worlds. */
class ObsidianRoomFacesTest {

    @Test
    fun upToThreeMembersShowTheirWorldAndALargerRoomItsFirstThree() {
        assertEquals(0, conjunction(0).size)
        assertEquals(listOf(ConjunctionPlace(1f, 0.5f, 0.5f)), conjunction(1))
        assertEquals(2, conjunction(2).size)
        for (members in 3..12) assertEquals(conjunction(3), conjunction(members), "$members members")
        assertEquals(3, conjunction(3).size)
    }

    @Test
    fun theWorldsJustTouch() {
        for (members in 2..3) {
            val places = conjunction(members)
            places.forEachIndexed { i, one ->
                places.drop(i + 1).forEach { other ->
                    val apart = hypot(one.x - other.x, one.y - other.y)
                    assertTrue(abs(apart - (one.size + other.size) / 2) < 0.005f, "$members members: $one and $other")
                }
            }
        }
    }

    @Test
    fun theyStayInsideTheSquareTheLargestFirst() {
        for (members in 1..3) {
            val places = conjunction(members)
            for (one in places) for (middle in listOf(one.x, one.y)) {
                assertTrue(middle - one.size / 2 > -0.001f && middle + one.size / 2 < 1.001f, "$members members: $one")
            }
            assertEquals(places.sortedByDescending { it.size }, places)
        }
    }
}
