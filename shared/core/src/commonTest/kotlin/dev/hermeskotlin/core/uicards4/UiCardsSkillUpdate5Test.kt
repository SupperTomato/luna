package dev.hermeskotlin.core.uicards4

import dev.hermeskotlin.core.gateway.*
import dev.hermeskotlin.core.network.createHttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class UiCardsSkillUpdate5Test {
    @Test
    fun anOlderInstalledCopyIsWrittenOverOnlyOnTheTap() = runTest {
        assertEquals("2", UiCardsSkill.VERSION)
        assertTrue("## Live cards" in UiCardsSkill.CONTENT)
        var installed = UiCardsSkill.CONTENT.replace("version: ${UiCardsSkill.VERSION}", "version: 1")
        assertEquals("1", UiCardsSkill.versionOf(installed))
        var puts = 0
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val client = createHttpClient(MockEngine { request ->
            when {
                request.method == HttpMethod.Put && request.url.encodedPath == "/api/skills/content" -> {
                    val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()) as JsonObject
                    assertEquals(UiCardsSkill.NAME, body["name"]?.jsonPrimitive?.content)
                    installed = body.getValue("content").jsonPrimitive.content
                    puts++
                    respond("{}", headers = json)
                }
                request.url.encodedPath == "/api/skills/content" ->
                    respond(buildJsonObject { put("name", UiCardsSkill.NAME); put("content", installed) }.toString(), headers = json)
                else -> respond("""[{"name":"${UiCardsSkill.NAME}","enabled":true}]""", headers = json)
            }
        })
        try {
            val api = UiCardsSkillApi(client)
            val gateway = GatewayUrl.parse("https://fixture.example")
            assertEquals(UiCardsSkillState.Outdated, api.state(gateway, null))
            assertEquals(0, puts)
            assertEquals(UiCardsSkillState.Installed, api.update(gateway, null))
            assertEquals(1, puts)
            assertEquals(UiCardsSkill.VERSION, UiCardsSkill.versionOf(installed))
            assertEquals(UiCardsSkillState.Installed, api.state(gateway, null))
        } finally {
            client.close()
        }
    }
}
