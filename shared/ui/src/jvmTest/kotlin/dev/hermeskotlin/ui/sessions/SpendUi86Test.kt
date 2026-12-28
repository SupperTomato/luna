package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.withBudgetsAt
import dev.hermeskotlin.core.settings.withSpendLimit
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.ProvideAppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SpendUi86Test {
    @Test
    fun explicitArmAndConfirmedDisableFromAnEmptyProfileAtPhoneWidth() {
        for (scheme in listOf(ColorScheme.Light, ColorScheme.Dark)) {
            runSkikoComposeUiTest(size = Size(360f, 600f), density = Density(1f)) {
                val key = "https://example.test#work"
                val account = "a".repeat(64)
                var prefs by mutableStateOf(AppSettings().withBudgetsAt(key) { it.copy(monthlyBudgetUsd = 1.25) })
                val changes = mutableListOf<Long?>()
                val host = InsightsExtrasHost(
                    state = InsightsExtrasState(budgetKey = key), setAllProfiles = {}, updateSettings = {},
                    onOpenChat = null, exportCsv = {}, shareCard = {}, spendAccount = account,
                    changeSpend = { was, next ->
                        assertEquals(was, prefs.ops4Device.spendLimits[key]?.get(account))
                        prefs = prefs.withSpendLimit(key, account, next)
                        changes.add(next)
                    },
                )
                setContent {
                    ProvideAppLanguage("en") {
                        CompositionLocalProvider(LocalDesktopLayout provides false, LocalAppSettings provides prefs,
                            LocalInsightsExtras provides host) {
                            HermesTheme(scheme) {
                                Column(Modifier.verticalScroll(rememberScrollState())) { ProfileBudgets86() }
                            }
                        }
                    }
                }
                waitUntil { onAllNodes(hasText("Hard spending limit")).fetchSemanticsNodes().isNotEmpty() }
                // The row only opens the sheet, whose foot has the keys.
                onNodeWithText("Hard spending limit").performScrollTo().performClick()
                waitUntil { onAllNodes(hasText("Set limit: $1.25")).fetchSemanticsNodes().isNotEmpty() }
                waitForIdle()
                val enable = onNodeWithText("Set limit: $1.25")
                val bounds = enable.fetchSemanticsNode().boundsInRoot
                assertTrue(bounds.left >= 0 && bounds.right <= 360f && bounds.width > 0)
                assertTrue(bounds.top >= 0 && bounds.bottom <= 600f, "The sheet's keys must be on the screen")
                assertTrue(changes.isEmpty())
                enable.performClick()
                onNodeWithText("Turn off limit").performClick()
                onNodeWithText("Cancel").performClick()
                assertEquals(listOf<Long?>(1_250_000L), changes.toList())
                repeat(2) { onNodeWithText("Turn off limit").performClick() }
                waitForIdle()
                assertEquals(listOf(1_250_000L, null), changes.toList())
                assertTrue(prefs.ops4Device.spendLimits.isEmpty())
            }
        }
    }
}
