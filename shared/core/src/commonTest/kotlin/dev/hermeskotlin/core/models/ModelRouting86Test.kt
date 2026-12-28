package dev.hermeskotlin.core.models

import dev.hermeskotlin.core.chat.SessionUsage
import dev.hermeskotlin.core.network.HermesJson
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ModelRouting86Test {
    @Test
    fun classifiesLocallyByContentAndLiveContextNotCumulativeSpend() {
        assertEquals(RouteKind86.Simple, routeKind86("Hello?"))
        assertEquals(RouteKind86.Simple, routeKind86("Decode a word", usage = SessionUsage(input = 120_000)))
        assertEquals(RouteKind86.Complex, routeKind86("Compare these trade-offs step by step"))
        assertEquals(RouteKind86.Complex, routeKind86("分析这个计划"))
        assertEquals(RouteKind86.Complex, routeKind86("words ".repeat(120)))
        assertEquals(RouteKind86.Code, routeKind86("Refactor this function step by step"))
        assertEquals(RouteKind86.Code, routeKind86("```kt\r\nfun main() {}\r\n```"))
        assertEquals(RouteKind86.Code, routeKind86("Corrige este código"))
        assertEquals(RouteKind86.LongContext, routeKind86("debug " + "x".repeat(100_000)))
        assertEquals(RouteKind86.LongContext, routeKind86("next?", usage = SessionUsage(contextUsed = 50_000)))
        assertEquals(RouteKind86.LongContext, routeKind86("next?", usage = SessionUsage(contextPercent = 90)))
        assertEquals(RouteKind86.Attachment, routeKind86("debug this", true, SessionUsage(contextPercent = 90)))
        assertEquals(RouteKind86.Attachment, routeKind86("", true))
    }

    @Test
    fun usesOnlyExactUsablePairsNeverAliasesOrTypedAndUnavailableModels() {
        val catalog = ModelCatalog.parse(HermesJson.parseToJsonElement("""{
          "providers":[
            {"slug":"a","models":["same","dropped","vendor/model:free","reset","x --global"],"unavailable_models":["dropped"]},
            {"slug":"b","models":["same","local:free"]},
            {"slug":"c","authenticated":false,"models":["same"]},
            {"slug":"custom:desk","authenticated":false,"models":["model:v1"]},
            {"slug":"bad --global","models":["same"]}
          ]}""").jsonObject).withChosen(setOf("a", "bad --global"))
        assertEquals(
            listOf(RouteTarget86("a", "same"), RouteTarget86("a", "vendor/model:free"),
                RouteTarget86("b", "local:free"), RouteTarget86("custom:desk", "model:v1")),
            catalog.routeOptions86().map { RouteTarget86(it.provider, it.id) },
        )
    }

    @Test
    fun scopeHasNoDelimiterCollisionsOrSecretsAndSettingsStartOff() {
        fun key(gateway: String = "https://one.example", profile: String? = "work", session: String = "chat", owner: String = "local\u0000one") =
            routeKey86(gateway, profile, session, owner)
        assertFalse(RouteRules86().enabled)
        val id = key()
        assertEquals(id, key())
        assertNotEquals(id, key(gateway = "https://two.example"))
        assertNotEquals(id, key(profile = "Work"))
        assertNotEquals(id, key(owner = "local\u0000two"))
        assertNotEquals(id, key(session = "other"))
        assertNotEquals(key(profile = "b|c"), key(profile = "b", session = "c|chat"))
        assertNotEquals(key(profile = null), key(profile = ""))
        assertTrue(id.startsWith(routePrefix86("https://one.example", "work", "chat")))
        assertFalse(id.contains("one"))
        assertFalse(id.contains("work"))
        assertFalse(id.contains("chat"))
    }
}
