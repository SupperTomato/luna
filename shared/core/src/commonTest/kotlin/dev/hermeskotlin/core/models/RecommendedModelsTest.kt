package dev.hermeskotlin.core.models

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The gateway's recommended model on the provider in use (B1-12), asked once per provider and kept. */
class RecommendedModelsTest {

    private val url = GatewayUrl.parse("https://gateway.fixture.example")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun asksForTheProviderInUseAndKeepsTheAnswer() = runTest {
        val asked = mutableListOf<String>()
        val models = RecommendedModels(createHttpClient(MockEngine { request ->
            asked += "${request.url.encodedPath}?${request.url.encodedQuery}"
            respond("""{"provider":"magpie","model":"fixture/model-a","free_tier":null}""", HttpStatusCode.OK, json)
        }))
        assertEquals("fixture/model-a", models.recommended(url, "Magpie", profile = "work"))
        assertEquals("fixture/model-a", models.recommended(url, "magpie", profile = "work"))
        assertEquals(listOf("/api/model/recommended-default?provider=magpie&profile=work"), asked)
    }

    @Test
    fun anotherProvidersAnswerOrNoModelIsNoRecommendation() = runTest {
        val models = RecommendedModels(createHttpClient(MockEngine { request ->
            when (request.url.parameters["provider"]) {
                "magpie" -> respond("""{"provider":"other","model":"fixture/model-a"}""", HttpStatusCode.OK, json)
                else -> respond("""{"provider":"empty","model":""}""", HttpStatusCode.OK, json)
            }
        }))
        assertNull(models.recommended(url, "magpie"))
        assertNull(models.recommended(url, "empty"))
        assertNull(models.recommended(url, " "))
    }

    @Test
    fun aGatewayWithoutTheRouteIsAskedAgainLater() = runTest {
        var calls = 0
        val models = RecommendedModels(createHttpClient(MockEngine {
            calls++
            if (calls == 1) respond("""{"detail":"Not Found"}""", HttpStatusCode.NotFound, json)
            else respond("""{"provider":"magpie","model":"fixture/model-b"}""", HttpStatusCode.OK, json)
        }))
        assertNull(models.recommended(url, "magpie"))
        assertEquals("fixture/model-b", models.recommended(url, "magpie"))
        assertEquals(2, calls)
    }
}
