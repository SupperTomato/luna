package dev.hermeskotlin.ui.admin

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.core.admin.ProvidersApi
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ProvidersModel85Test {
    private val dispatcher = UnconfinedTestDispatcher()
    private val store = ViewModelStore()
    private val url = GatewayUrl.parse("https://gateway.example.test")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun lateHealthReadCannotReplaceTheNewProfilesAccounts() = runTest(dispatcher) {
        val held = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val requests = mutableListOf<String>()
        val config = MockEngineConfig()
        config.dispatcher = dispatcher
        config.addHandler { request ->
            assertEquals(HttpMethod.Get, request.method)
            val profile = request.url.parameters["profile"]
            val path = request.url.encodedPath
            requests += path
            if (path == "/api/providers/oauth" && profile == "first") {
                started.complete(Unit)
                held.await()
            }
            respond(when (path) {
                "/api/providers/custom-endpoints", "/api/model/auxiliary", "/api/credentials/pool" -> "{}"
                "/api/providers/oauth" -> """{"providers":[{"id":"$profile","status":{"logged_in":true}}]}"""
                else -> error(path)
            }, headers = json)
        }
        val model = ProvidersViewModel(ProvidersApi(createHttpClient(MockEngine(config))), null)
        store.put("page", model)
        model.bind(url, "first")
        started.await()
        model.bind(url, "next")
        model.state.first { it.oauth != null }
        held.complete(Unit)
        model.viewModelScope.coroutineContext.job.children.forEach { it.join() }
        assertEquals("next", model.state.value.oauth?.single()?.id)
        assertEquals(2, requests.count { it == "/api/providers/oauth" })
    }

    @Test
    fun failedRefreshDoesNotLeaveThePreviousSignInAvailableForActions() = runTest(dispatcher) {
        var failed = false
        val config = MockEngineConfig()
        config.dispatcher = dispatcher
        config.addHandler { request ->
            when {
                request.url.encodedPath != "/api/providers/oauth" -> respond("{}", headers = json)
                failed -> respond("""{"detail":"offline"}""", HttpStatusCode.BadGateway, json)
                else -> respond("""{"providers":[{"id":"sample","status":{"logged_in":true}}]}""", headers = json)
            }
        }
        val model = ProvidersViewModel(ProvidersApi(createHttpClient(MockEngine(config))), null)
        store.put("page", model)
        model.bind(url, null)
        model.state.first { it.oauth != null }
        failed = true
        model.refresh()
        model.viewModelScope.coroutineContext.job.children.forEach { it.join() }
        assertNull(model.state.value.oauth)
        assertEquals(1, model.state.value.detailErrors.size)
    }
}
