package dev.hermeskotlin.ui.magpie

import kotlin.math.log10
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The figures along the Models tab's chart are round ones, with room between them. */
class MagpieModelsPartsTest {

    @Test
    fun aChartsLinesStandAtRoundFigures() {
        assertEquals(listOf(0.0, 50.0, 100.0, 150.0), modelsLevels(140.0))
        assertEquals(listOf(0.0, 2.5, 5.0), modelsLevels(4.1))
        assertEquals(listOf(0.0, 1.0), modelsLevels(0.0))
        for (most in listOf(0.07, 0.6, 1.0, 3.0, 9.9, 62.0, 88.0, 157.0, 1234.0)) {
            val levels = modelsLevels(most)
            assertTrue(levels.size in 3..5, "$most: $levels")
            assertTrue(levels.last() >= most * 0.999 && levels.last() <= most * 2, "$most: $levels")
        }
    }

    @Test
    fun theCostsUnderAChartAreRound() {
        assertEquals(listOf(0.0, 1.0, 10.0, 100.0), modelsCosts(log10(161.0) * 1.08))
        assertEquals(listOf(0.0, 1.0, 2.0), modelsCosts(log10(5.0) * 1.08))
        // As cheap as it gets, a chart still names something beside nothing.
        assertEquals(listOf(0.0, 0.1, 0.2), modelsCosts(0.108))
    }
}
