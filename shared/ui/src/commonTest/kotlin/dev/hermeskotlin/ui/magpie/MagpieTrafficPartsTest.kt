package dev.hermeskotlin.ui.magpie

import dev.hermeskotlin.core.magpie.TRAFFIC_OTHER
import dev.hermeskotlin.core.magpie.TrafficMetric
import dev.hermeskotlin.core.magpie.TrafficShare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Who carried a period, and what each had carried before it. */
class MagpieTrafficPartsTest {

    private val rows = listOf(
        TrafficShare(TRAFFIC_OTHER, "2 more", calls = 40, prevCalls = 10),
        TrafficShare("model-a", "Model A", calls = 10, prevCalls = 30),
        TrafficShare("model-b", "Model B", calls = 50),
    )

    @Test
    fun theMostComesFirstAndEveryOtherOneLast() {
        assertEquals(listOf("model-b", "model-a", TRAFFIC_OTHER), trafficParts(rows, TrafficMetric.Requests).map { it.id })
    }

    @Test
    fun aPartKeepsTheShareItHadBefore() {
        val part = trafficParts(rows, TrafficMetric.Requests).single { it.id == "model-a" }
        assertEquals(0.1, part.share, 1e-9)
        assertEquals(0.75, part.shareBefore!!, 1e-9)
        assertEquals(-2.0 / 3, part.change!!, 1e-9)
        assertFalse(part.isNew)
    }

    @Test
    fun whatCarriedNothingBeforeIsNew() {
        val part = trafficParts(rows, TrafficMetric.Requests).first()
        assertTrue(part.isNew)
        assertEquals(0.0, part.shareBefore)
        assertNull(part.change)
    }

    @Test
    fun withoutAPeriodBeforeNothingIsNew() {
        val parts = trafficParts(rows.map { it.copy(prevCalls = 0) }, TrafficMetric.Requests)
        assertTrue(parts.none { it.isNew || it.shareBefore != null || it.change != null })
    }

    @Test
    fun aPeriodThatCostNothingHasNoShares() {
        assertTrue(trafficParts(rows, TrafficMetric.Cost).all { it.now == 0.0 && it.share == 0.0 })
    }
}
