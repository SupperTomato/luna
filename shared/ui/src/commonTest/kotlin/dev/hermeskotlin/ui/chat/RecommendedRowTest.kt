package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.models.ModelCatalog
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.ModelProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The quick picker's Recommended row (B1-12) is only the provider in use's own copy, never the current model. */
class RecommendedRowTest {
    private val routed = ModelOption("fixture/model-a", "magpie")
    private val elsewhere = ModelOption("fixture/model-a", "other")
    private val catalog = ModelCatalog(listOf(
        ModelProvider("other", "Other", listOf(elsewhere)),
        ModelProvider("magpie", "Magpie", listOf(routed, ModelOption("fixture/model-b", "magpie"))),
    ))

    @Test
    fun theRowKeepsTheProviderInUse() {
        val row = recommendedRow(catalog, "magpie", "fixture/model-a", current = "fixture/model-b")!!
        assertEquals(listOf(routed), row.variants)
    }

    @Test
    fun noRowForTheCurrentModelAnUnofferedOneOrNoProvider() {
        assertNull(recommendedRow(catalog, "magpie", "fixture/model-b", current = "fixture/model-b"))
        assertNull(recommendedRow(catalog, "magpie", "fixture/missing", current = null))
        assertNull(recommendedRow(catalog, null, "fixture/model-a", current = null))
        assertNull(recommendedRow(catalog, "magpie", null, current = null))
    }
}
