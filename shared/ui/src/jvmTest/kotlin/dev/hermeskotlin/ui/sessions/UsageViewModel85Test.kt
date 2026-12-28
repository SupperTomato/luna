package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.models.ProviderRateLimit
import dev.hermeskotlin.core.models.SubscriptionAccount
import dev.hermeskotlin.core.models.SubscriptionUsage
import dev.hermeskotlin.core.models.SubscriptionWindow
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.ModelsUsageSettings
import dev.hermeskotlin.core.settings.withBudgetsAt
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class UsageViewModel85Test {
    @Test
    fun accountLimitExpiresWithoutAnotherCatalogOrAnInventedAllowance() = runDesktopComposeUiTest(width = 360, height = 780) {
        var now = Instant.parse("2099-01-01T00:00:00Z").toEpochMilliseconds()
        val clock = object : Clock { override fun now() = Instant.fromEpochMilliseconds(now) }
        val accounts = listOf(
            SubscriptionAccount("Work", emptyList(), limited = true, resetsAtMillis = now + 1000),
            SubscriptionAccount("Other", listOf(SubscriptionWindow("Week", 10.0))),
        )
        val rows = listOf(SubscriptionUsage("provider", accounts = accounts))
        setContent { HermesTheme(ColorScheme.Dark) { SubscriptionUsageView(rows, null, {}, {}, clock = clock) } }
        onNodeWithText("Account limited").assertExists()
        runOnIdle { now += 1000 }
        mainClock.advanceTimeBy(1200)
        onNodeWithText("Account limited").assertDoesNotExist()
        onNodeWithText("Unavailable").assertExists()
        onNodeWithContentDescription("90.0% remaining · 10.0% used").assertExists()
    }

    @Test
    fun staleAllowancesStayVisibleButAreNotPresentedAsCurrent() = runDesktopComposeUiTest(width = 360, height = 780) {
        val usage = listOf(SubscriptionUsage("Example", listOf(SubscriptionWindow("Week", 10.0))))
        setContent { HermesTheme(ColorScheme.Light) { SubscriptionUsageView(usage, null, {}, {}, error = "network") } }
        onNodeWithText("Couldn’t refresh usage. Showing the last report.").assertExists()
        onNodeWithContentDescription("90.0% remaining · 10.0% used").assertExists()
        onNodeWithText("Try again").assertDoesNotExist()
    }

    @Test
    fun perModelCooldownDoesNotImplyAnAccountOutage() {
        for (theme in listOf(ColorScheme.Light, ColorScheme.Dark)) {
            runDesktopComposeUiTest(width = 360, height = 780) {
                var now = Instant.parse("2099-01-01T00:00:00Z").toEpochMilliseconds()
                val clock = object : Clock { override fun now() = Instant.fromEpochMilliseconds(now) }
                val rows = listOf(SubscriptionUsage("Example", limits = listOf(ProviderRateLimit("small", now + 1000))),
                    SubscriptionUsage("Pool", accounts = listOf(SubscriptionAccount("Work", emptyList(), unavailable = true))))
                setContent { HermesTheme(theme) { SubscriptionUsageView(rows, null, {}, {}, clock = clock) } }
                onNodeWithText("Model rate limit: small").assertExists()
                onNodeWithText("Account limited").assertDoesNotExist()
                onNodeWithText("Sign-in unavailable. Check this account in Providers.").assertExists()
                runOnIdle { now += 1000 }
                mainClock.advanceTimeBy(1200)
                onNodeWithText("Model rate limit: small").assertDoesNotExist()
                onNodeWithText("Unavailable").assertExists()
            }
        }
    }

    @Test
    fun currentScopeShowsTheSavedThresholdAndDailyAlert() = runDesktopComposeUiTest(width = 360, height = 780) {
        val key = "https://example.test#work"
        val settings = AppSettings().withBudgetsAt(key) { it.copy(monthlyBudgetUsd = 10.0, budgetAlertPercent = 75, dailyTokenBudget = 500) }
        val state = InsightsExtrasState(budgetKey = key, monthCost = 7.5, todayTokens = 501)
        val extras = InsightsExtrasHost(state, setAllProfiles = {}, updateSettings = {}, onOpenChat = null, exportCsv = {}, shareCard = {})
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalAppSettings provides settings, LocalInsightsExtras provides extras) { ProfileBudgets86() }
            }
        }
        onNodeWithText("75% of the monthly budget used").assertExists()
        onNodeWithText("Daily token budget exceeded").assertExists()
    }

    @Test
    fun badBudgetInputCannotSilentlyRemoveTheWarningOrOverwriteOtherEdits() = runDesktopComposeUiTest(width = 360, height = 780) {
        var settings = ModelsUsageSettings(quickModel = "other")
        val extras = InsightsExtrasHost(InsightsExtrasState(), setAllProfiles = {}, updateSettings = { settings = it(settings) },
            onOpenChat = null, exportCsv = {}, shareCard = {})
        setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalInsightsExtras provides extras) { ProfileBudgets86() }
            }
        }
        onNodeWithText("This month").performClick()
        val fields = onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("1e999")
        onNodeWithText("Save").assertIsNotEnabled()
        fields[0].performTextReplacement("2,50")
        fields[1].performTextReplacement("101")
        onNodeWithText("Save").assertIsNotEnabled()
        fields[1].performTextReplacement("75")
        fields[2].performTextReplacement("3.5")
        onNodeWithText("Save").assertIsNotEnabled()
        fields[2].performTextReplacement("500")
        onNodeWithText("Save").performClick()
        runOnIdle {
            assertEquals(ModelsUsageSettings(monthlyBudgetUsd = 2.5, budgetAlertPercent = 75, dailyTokenBudget = 500, quickModel = "other"), settings)
        }
    }
}
