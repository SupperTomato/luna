package dev.hermeskotlin.core.journey

import dev.hermeskotlin.core.admin.OpsCatalog
import dev.hermeskotlin.core.admin.OpsMethod
import dev.hermeskotlin.core.agents4.ForgetTopic
import dev.hermeskotlin.core.agents4.ForgetTopicBot
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MemoryBatch86Test {
    private val gateway = GatewayUrl.parse("https://example.test")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun forgetUsesOneGuardPerFileAndNeverRetriesARefusalAsALegacyDelete() = runTest {
        val calls = mutableListOf<String>()
        val memory = "a".repeat(64)
        val user = "b".repeat(64)
        val graph = """{"nodes":[
            {"id":"memory:memory:0:aaaaaaaaaaaa","kind":"memory","memorySource":"memory","label":"Travel"},
            {"id":"memory:memory:1:bbbbbbbbbbbb","kind":"memory","memorySource":"memory","label":"Travel plans"},
            {"id":"memory:profile:2:cccccccccccc","kind":"memory","memorySource":"profile","label":"Travel dates"}],
            "memory":[{"source":"memory","body":"Travel","fingerprint":"aaaaaaaaaaaa"},
                {"source":"memory","body":"Travel plans","fingerprint":"bbbbbbbbbbbb"},
                {"source":"profile","body":"Travel dates","fingerprint":"cccccccccccc"}],
            "memoryRevisions":{"memory":"$memory","user":"$user"}}"""
        val client = createHttpClient(MockEngine { req ->
            assertEquals("work", req.url.parameters["profile"])
            if (req.method == HttpMethod.Get) {
                calls += "${req.url.encodedPath}:${req.url.parameters["conditional"]}"
                respond(graph, HttpStatusCode.OK, json)
            } else {
                val body = Json.parseToJsonElement(req.body.toByteArray().decodeToString()).jsonObject
                calls += "${req.method.value} ${req.url.encodedPath}:${body["revision"]?.jsonPrimitive?.content}:${body["ids"]?.jsonArray?.size}"
                if (body["revision"]?.jsonPrimitive?.content == user) respond("""{"detail":"changed"}""", HttpStatusCode.Conflict, json)
                else respond("""{"ok":true}""", HttpStatusCode.OK, json)
            }
        })
        val api = ForgetTopic(client, JourneyApi(client))
        val result = api.search(gateway, listOf(ForgetTopicBot("work", "Work")), "travel")
        val refused = api.forgetReviewed(gateway, result.matches.map { it.copy(revision = null) })
        assertEquals(0, refused.removed)
        assertEquals(3, refused.refused.size)
        val report = api.forgetReviewed(gateway, result.matches)
        assertEquals(listOf("/api/learning/graph:true", "DELETE /api/learning/memories/conditional:$user:1",
            "DELETE /api/learning/memories/conditional:$memory:2"), calls)
        assertEquals(2, report.removed)
        assertEquals("profile", report.refused.single().first.source)
    }

    @Test
    fun operationsConsoleCannotBypassTheRevisionCheck() {
        val operations = OpsCatalog.all.filter { it.method != OpsMethod.GET &&
            (it.route.startsWith("/api/learning/node") || it.route.startsWith("/api/memory/reset")) }
        assertEquals(3, operations.size)
        for (op in operations) {
            assertTrue(op.route.endsWith("/conditional"))
            assertTrue(op.fields.any { it.key == "revision" && it.required })
        }
    }
}
