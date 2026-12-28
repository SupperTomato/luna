package dev.hermeskotlin.core.settings

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class BudgetPersistence85Test {
    @Test
    fun scopedAlertsRoundTripWithoutRewritingLegacyDefaultsOrSiblingAlerts() {
        val old = AppSettings(modelsUsage = ModelsUsageSettings(monthlyBudgetUsd = 15.0))
        val key = "example-profile"
        val edited = old.withBudgetsAt(key) { it.copy(monthlyBudgetUsd = 4.0) }
        val saved = edited.copy(ops4Device = edited.ops4Device.copy(timingLog = true))
        val restored = Json.decodeFromString(AppSettings.serializer(), Json.encodeToString(AppSettings.serializer(), saved))
        assertEquals(4.0, restored.budgetsAt(key).monthlyBudgetUsd)
        assertEquals(15.0, restored.budgetsAt("different-profile").monthlyBudgetUsd)
        assertEquals(15.0, restored.modelsUsage.monthlyBudgetUsd)
        assertEquals(true, restored.ops4Device.timingLog)
    }
}
