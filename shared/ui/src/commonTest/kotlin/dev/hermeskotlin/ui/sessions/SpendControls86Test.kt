package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.withBudgetsAt
import dev.hermeskotlin.core.settings.withSpendLimit
import dev.hermeskotlin.core.sync.syncableSettings
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpendControls86Test {
    private val account = "0".repeat(64)
    private val key = "https://example.test#work"
    private fun warning(amount: Double?) = AppSettings().withBudgetsAt(key) { it.copy(monthlyBudgetUsd = amount) }

    @Test
    fun onlyValidAmountsAndAnAuthenticatedSocketCanArmTheStop() {
        assertEquals(290_000L, warning(0.29).spendCandidate(key, account))
        assertEquals(25_000_000L, warning(25.0).spendCandidate(key, account))
        assertNull(warning(1.0).spendCandidate(key, null))
        assertNull(warning(1.0).spendCandidate(null, account))
        for (amount in listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -1.0, 0.0, 0.001, 0.035, 1e9)) {
            assertNull(warning(amount).spendCandidate(key, account))
        }
    }

    @Test
    fun savingOrClearingAlertsCannotRaiseOrEraseTheLimitAndNoSyncExportsIt() {
        val before = warning(2.5)
        val armed = before.withSpendLimit(key, account, checkNotNull(before.spendCandidate(key, account)))
        val restored = Json.decodeFromString(AppSettings.serializer(), Json.encodeToString(AppSettings.serializer(), armed))
        assertEquals(syncableSettings(before), syncableSettings(restored))
        assertNull(restored.spendCandidate(key, account))
        val higher = restored.withBudgetsAt(key) { it.copy(monthlyBudgetUsd = 5.0) }
        assertEquals(5_000_000L, higher.spendCandidate(key, account))
        val cleared = higher.withBudgetsAt(key) { it.copy(monthlyBudgetUsd = null) }
        assertEquals(2_500_000L, cleared.ops4Device.spendLimits[key]?.get(account))
        assertNull(cleared.spendCandidate(key, account))
    }
}
