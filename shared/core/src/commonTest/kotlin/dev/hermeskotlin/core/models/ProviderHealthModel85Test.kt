package dev.hermeskotlin.core.models

import dev.hermeskotlin.core.admin.OAuthProvider
import dev.hermeskotlin.core.admin.ProvidersApi
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class ProviderHealthModel85Test {
    @Test
    fun accountAndModelLimitsSurviveMissingWindowsOnTheExistingProfileRead() = runTest {
        val gateway = FakeGateway(backgroundScope)
        gateway.answer = answer@{ call ->
            if (call.method == "client.capabilities") return@answer "{}"
            assertEquals("model.options", call.method)
            assertEquals(setOf("profile"), call.params.keys)
            assertEquals("work", call.param("profile"))
            """{"providers":[
                {"slug":"account","limit":{"scope":"account","resets_at":"2099-01-02T03:00:00Z"}},
                {"slug":"single","limit":{"scope":"models","models":{"small":"2099-01-02T04:00:00Z"}}},
                {"slug":"unknown","limit":{"scope":"other"}},
                {"slug":"broken","limit":{"scope":"models","models":{"x":{},"y":"bad"}}},
                {"slug":"ambiguous","limit":{"scope":"account"}},
                {"slug":"ambiguous","limit":{"scope":"models","models":{"small":"2099-01-02T04:00:00Z"}}},
                {"slug":"plain","usage":{"windows":[]}}
            ]}"""
        }
        val connection = gateway.start()
        val rows = ModelsApi(connection).subscriptions(connection.state.value as ConnectionState.Connected, "work")
        assertEquals(1, gateway.sent("model.options").size)
        assertEquals(listOf("account", "single"), rows.map { it.provider })
        assertEquals(ProviderRateLimit(null, Instant.parse("2099-01-02T03:00:00Z").toEpochMilliseconds()), rows.first().limits.single())
        assertEquals(ProviderRateLimit("small", Instant.parse("2099-01-02T04:00:00Z").toEpochMilliseconds()), rows.last().limits.single())
        assertTrue(rows.none { it.hasWindows })
    }

    @Test
    fun aPoolWithOnlyDeadOrLimitedAccountsStillExplainsWhyItCannotServe() {
        val rows = parseSubscriptions(Json.parseToJsonElement("""{"providers":[
            {"slug":"pool","usage":{"accounts":[{"state":"unavailable","label":"A"},{"state":"limited","label":"B"}]}},
            {"slug":"nothing","usage":{"accounts":[{"state":"unknown"}]}},
            {"slug":"collision","limit":{"scope":"account"}},
            {"slug":"collision","limit":{"scope":"account"}}
        ]}""").jsonObject)
        assertEquals(listOf("pool"), rows.map { it.provider })
        assertFalse(rows.single().hasWindows)
        assertEquals(listOf("A", "B"), rows.single().accounts?.map { it.label })
    }

    @Test
    fun installedCliIsNotProofOfSignInAndLegacyLoginsStillWork() = runTest {
        val gateway = FakeGateway(backgroundScope)
        gateway.http = { request ->
            assertEquals("/api/providers/oauth", request.url.encodedPath)
            assertEquals("work", request.url.parameters["profile"])
            json("""{"providers":[
                {"id":"cli","flow":"external","status":{"logged_in":true,"auth_verified":false}},
                {"id":"legacy","status":{"logged_in":true,"inherited":true}},
                {"id":"current","status":{"logged_in":true,"auth_verified":true}},
                {"id":"free","status":{"logged_in":true,"free_tier":true}},
                {"id":"broken","status":{"logged_in":false,"error":"not available"}}
            ]}""")
        }
        val reply = ProvidersApi(gateway.client).oauthProviders(FakeGateway.URL, "work")
        val providers = assertIs<ApiResult.Success<List<OAuthProvider>>>(reply).value
        assertEquals(listOf(false, true, true, false, false), providers.map { it.signedIn })
        assertTrue(providers[1].inherited)
        assertTrue(providers[3].freeTier)
        assertTrue(providers.last().statusUnavailable)
    }

    @Test
    fun aCatalogAliasCannotInheritAnotherRowsLimitsAndNoPoolAverageIsInvented() {
        val rows = parseSubscriptions(Json.parseToJsonElement("""{"providers":[
            {"slug":"alias","name":"Custom","is_user_defined":true},
            {"slug":"alias","name":"Actual","limit":{"scope":"account"}},
            {"slug":"pool","usage":{"windows":[{"label":"not applicable","used_percent":1}],"accounts":[
                {"label":"A","state":"unavailable","windows":[{"label":"old","used_percent":4}]},
                {"label":"B","state":"unknown"}
            ]}}
        ]}""").jsonObject)
        assertEquals(listOf("Actual", "pool"), rows.map { it.name })
        assertEquals(ProviderRateLimit(null, null), rows.first().limits.single())
        assertTrue(rows.last().accounts.orEmpty().first().unavailable)
        assertTrue(rows.none { it.hasWindows })
    }
}
