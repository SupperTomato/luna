package dev.hermeskotlin.core.journey

import dev.hermeskotlin.core.admin.MemoryAdminApi
import dev.hermeskotlin.core.admin.MemoryStatus
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MemoryReset86Test {
    @Test
    fun noResetWithoutTheConfirmedFileRevisionAndExplicitAck() = runTest {
        val gateway = GatewayUrl.parse("https://example.test")
        val calls = mutableListOf<String>()
        val stamps = mapOf("memory" to "a".repeat(64), "user" to "b".repeat(64), "all" to "c".repeat(64))
        val status = MemoryStatus(revisions = stamps, writeProfile = "work")
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val api = MemoryAdminApi(createHttpClient(MockEngine { req ->
            calls += "${req.method.value} ${req.url.encodedPath}?${req.url.encodedQuery} ${req.body.toByteArray().decodeToString()}"
            when (calls.size) {
                1 -> respond("{}", HttpStatusCode.Conflict, json)
                2 -> respond("{}", HttpStatusCode.OK, json)
                else -> respond("""{"ok":true}""", HttpStatusCode.OK, json)
            }
        }))
        assertIs<ApiResult.Failed>(api.reset(gateway, "work", "all", MemoryStatus()))
        assertIs<ApiResult.Failed>(api.reset(gateway, "other", "user", status))
        assertIs<ApiResult.Failed>(api.reset(gateway, "work", "unknown", status))
        assertIs<ApiResult.Failed>(api.reset(gateway, null, "memory", status.copy(revisions = stamps + ("memory" to "?"))))
        assertTrue(calls.isEmpty())
        assertEquals(409, assertIs<ApiResult.Failed>(api.reset(gateway, "work", "all", status)).status)
        assertIs<ApiResult.Failed>(api.reset(gateway, null, "memory", status))
        assertIs<ApiResult.Success<*>>(api.reset(gateway, null, "user", status))
        assertEquals(3, calls.size)
        listOf("all", "memory", "user").forEachIndexed { index, target ->
            assertTrue(calls[index].startsWith("POST /api/memory/reset/conditional?profile=work "))
            assertTrue(stamps.getValue(target) in calls[index] && target in calls[index])
        }
    }
}
