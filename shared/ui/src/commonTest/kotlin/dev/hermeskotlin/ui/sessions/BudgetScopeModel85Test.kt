package dev.hermeskotlin.ui.sessions

import androidx.lifecycle.ViewModelStore
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.insights.InsightsApi
import dev.hermeskotlin.core.insights.UsageExtrasApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.settings.ModelsUsageSpendCaps
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.sync.syncableSettings
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetScopeModel85Test {
    private val dispatcher = UnconfinedTestDispatcher()
    private val views = ViewModelStore()
    private val a = SavedGateway("https://a.example.test")
    private val b = SavedGateway("https://b.example.test")
    private val reads = mutableListOf<Pair<String, String?>>()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() {
        views.clear()
        Dispatchers.resetMain()
    }

    private fun page(settings: SettingsStore, failUsage: Boolean = false): InsightsExtrasViewModel {
        val config = MockEngineConfig()
        config.dispatcher = dispatcher
        config.addHandler { request ->
            assertEquals(HttpMethod.Get, request.method)
            val body = when (request.url.encodedPath) {
                "/api/sessions" -> """{"sessions":[]}"""
                "/api/profiles/active" -> """{"current":"work"}"""
                "/api/profiles" -> """{"profiles":[{"name":"work"},{"name":"second"}]}"""
                "/api/analytics/usage" -> {
                    reads += request.url.host to request.url.parameters["profile"]
                    if (failUsage) return@addHandler respond("offline", HttpStatusCode.BadGateway)
                    """{"daily":[]}"""
                }
                else -> error(request.url.encodedPath)
            }
            respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = createHttpClient(MockEngine(config))
        return InsightsExtrasViewModel(InsightsApi(client), UsageExtrasApi(client), ProfilesApi(client), settings)
            .also { views.put("extras", it) }
    }

    @Test
    fun optInOnOneProfileDoesNotTriggerBudgetReadsOnAnotherOrOnAnotherGateway() = runTest(dispatcher) {
        val disk = InMemoryKeyValueStore()
        val first = page(SettingsStore(disk, backgroundScope))
        first.bind(a, "work", 7)
        runCurrent()
        assertEquals(emptyList(), reads)
        first.updateSettings { it.copy(monthlyBudgetUsd = 10.0, dailyTokenBudget = 500) }
        runCurrent()
        assertEquals(0.0, first.state.value.monthCost)
        val restored = page(SettingsStore(disk, backgroundScope))
        restored.bind(a, "work", 7)
        runCurrent()
        assertEquals(0L, restored.state.value.todayTokens)
        restored.bind(a, null, 7)
        runCurrent()
        assertNull(restored.state.value.todayTokens)
        restored.bind(b, "work", 7)
        runCurrent()
        assertNull(restored.state.value.monthCost)
        assertEquals(listOf<Pair<String, String?>>("a.example.test" to "work", "a.example.test" to "work"), reads)
    }

    @Test
    fun oneProfilesWarningAndBotCapUseOneReportAndDoNotSyncOrFollowTheNameToAnotherGateway() = runTest(dispatcher) {
        val settings = SettingsStore(InMemoryKeyValueStore(), backgroundScope)
        val page = page(settings)
        page.bind(a, "work", 7)
        runCurrent()
        val before = syncableSettings(settings.settings.value!!)
        page.updateSettings { it.copy(monthlyBudgetUsd = 3.0, botCaps = mapOf("work" to ModelsUsageSpendCaps(dailyUsd = 2.0))) }
        runCurrent()
        assertEquals(0.0, page.state.value.botSpend.single().month)
        page.updateSettings { it.copy(monthlyBudgetUsd = 3.0) }
        runCurrent()
        assertEquals(1, reads.size)
        assertEquals(before, syncableSettings(settings.settings.value!!))
        page.bind(b, "work", 7)
        runCurrent()
        assertEquals(1, reads.size)
        assertEquals(emptyList(), page.state.value.botSpend)
    }

    @Test
    fun existingDeviceBudgetStillWarnsButClearingItHereIsDurable() = runTest(dispatcher) {
        val settings = SettingsStore(InMemoryKeyValueStore(), backgroundScope)
        settings.update { it.copy(modelsUsage = it.modelsUsage.copy(dailyTokenBudget = 900)) }
        val page = page(settings)
        page.bind(a, null, 30)
        runCurrent()
        assertEquals(0L, page.state.value.todayTokens)
        page.updateSettings { it.copy(dailyTokenBudget = null) }
        runCurrent()
        page.bind(b, null, 30)
        runCurrent()
        assertEquals(0L, page.state.value.todayTokens)
        page.bind(a, null, 7)
        runCurrent()
        assertNull(page.state.value.todayTokens)
        assertEquals(2, reads.size)
    }

    @Test
    fun anUnreadableBotReportNeverLooksLikeZeroSpend() = runTest(dispatcher) {
        val settings = SettingsStore(InMemoryKeyValueStore(), backgroundScope)
        val page = page(settings, failUsage = true)
        page.bind(a, "work", 7)
        page.updateSettings { it.copy(botCaps = mapOf("second" to ModelsUsageSpendCaps(dailyUsd = 5.0))) }
        runCurrent()
        assertTrue(page.state.value.budgetError)
        assertFalse(page.state.value.botSpend.any { it.today == null && it.month == null })
    }
}
