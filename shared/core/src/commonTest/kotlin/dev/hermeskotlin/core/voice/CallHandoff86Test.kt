package dev.hermeskotlin.core.voice

import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CallHandoff86Test {
    private val gateway = GatewayUrl.parse("https://dashboard.example/sub")
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val key = "a".repeat(43)
    private val offer = "b".repeat(43)

    @Test
    fun ordinaryCallsDoNotSendHandoffDataAndOnlyAnExtendedAnswerCanOffer() = runTest {
        var extended = false
        val requests = mutableListOf<String>()
        val api = AudioApi(createHttpClient(MockEngine { req ->
            val body = req.body.toByteArray().decodeToString()
            requests += req.url.encodedPath
            if (req.url.encodedPath.endsWith("/session")) {
                assertFalse(body.contains("session_id"))
                val extra = if (extended) """"call_key":"$key","release_id":"original",""" else ""
                respond("""{${extra}"transport":{"sdp":"answer"}}""", headers = json)
            } else {
                assertEquals(HttpMethod.Post, req.method)
                assertEquals("/sub/api/audio/voice-live/handoff", req.url.encodedPath)
                assertEquals("work", req.url.parameters["profile"])
                assertFalse(req.url.toString().contains(key))
                assertFalse(req.url.toString().contains("chat-1"))
                val sent = Json.parseToJsonElement(body).jsonObject
                assertEquals("offer", sent["action"]!!.jsonPrimitive.content)
                assertEquals("chat-1", sent["session_id"]!!.jsonPrimitive.content)
                assertEquals(key, sent["key"]!!.jsonPrimitive.content)
                assertEquals(setOf("action", "session_id", "key"), sent.keys)
                assertFalse("history" in sent)
                respond("""{"state":"offered","offer":"$offer","ttl":120}""", headers = json)
            }
        }))
        suspend fun answer() = assertIs<ApiResult.Success<LiveAnswer>>(api.startVoiceLive(gateway, "sdp", emptyList(), "work")).value
        assertNull(answer().callKey)
        extended = true
        val call = answer()
        assertFalse(key in call.toString())
        val route = HandoffRoute(gateway, "work", "chat-1", SignInGate.holding { it })
        val proof = assertNotNull(call.callKey)
        val response = api.handoff.exchange(route, HandoffAction.Offer, proof)
        assertEquals(HandoffPhase.Offered, assertIs<ApiResult.Success<HandoffReply>>(response).value.phase)
        SignInGate.change { }
        assertEquals(ApiResult.SessionExpired, api.handoff.exchange(route, HandoffAction.Offer, proof))
        assertEquals(3, requests.size)
    }

    @Test
    fun oldGatewayHtmlReplayWrongOfferAndUntrustedLandingFailClosed() = runTest {
        var response = "<html>old dashboard</html>"
        var status = HttpStatusCode.NotFound
        var count = 0
        val api = AudioApi(createHttpClient(MockEngine {
            count++
            respond(response, status, json)
        }))
        val route = HandoffRoute(gateway, null, "chat-1", SignInGate.holding { it })
        val receiver = HandoffKey.fresh()
        suspend fun check() = api.handoff.exchange(route, HandoffAction.Status, receiver, offer)
        assertIs<ApiResult.Failed>(check())
        status = HttpStatusCode.OK
        assertIs<ApiResult.Failed>(check())
        response = """{"state":"ready","offer":"$key","ttl":80,"code":"123456"}"""
        assertIs<ApiResult.Failed>(check())
        response = """{"state":"ready","offer":"$offer","ttl":0,"code":"123456"}"""
        assertIs<ApiResult.Failed>(check())
        response = """{"state":"ready","offer":"$offer","ttl":80,"code":"123456"}"""
        assertIs<ApiResult.Success<HandoffReply>>(check())
        for (url in listOf("https://someone:pass@dashboard.example", "http://exposed.example")) {
            assertTrue(api.handoff.exchange(route.copy(gateway = GatewayUrl.parse(url)), HandoffAction.Claim, receiver) !is ApiResult.Success)
        }
        assertEquals(5, count)
    }

    @Test
    fun ordinaryUnmanagedAnswersStillWorkButCannotProveAnOffer() = runTest {
        var fields = ""
        val api = AudioApi(createHttpClient(MockEngine {
            respond("""{"transport":{"sdp":"answer"},"engine":"gpt-live",$fields}""", headers = json)
        }))
        for (extra in listOf(
            """"call_key":"$key"""",
            """"call_key":"$key","release_id":"  """",
            """"release_id":"managed"""",
            """"call_key":"bad","release_id":"managed"""",
        )) {
            fields = extra
            val call = assertIs<ApiResult.Success<LiveAnswer>>(api.startVoiceLive(gateway, "sdp", emptyList(), "work")).value
            assertEquals("answer", call.sdp)
            assertNull(call.callKey)
        }
    }

    @Test
    fun aDialMustReturnBothANewProofAndAManagedSession() = runTest {
        var fields = ""
        val api = AudioApi(createHttpClient(MockEngine {
            val answer = """{"engine":"gpt-live","transport":{"sdp":"new"},$fields}"""
            respond("""{"state":"connecting","offer":"$offer","ttl":90,"answer":$answer,"history":[]}""", headers = json)
        }))
        val route = HandoffRoute(gateway, "work", "chat-1", SignInGate.holding { it })
        suspend fun dial() = api.handoff.exchange(route, HandoffAction.Dial, HandoffKey.fresh(), offer, attempt = key, sdp = "v=0")
        fields = """"release_id":"new""""
        assertIs<ApiResult.Failed>(dial())
        fields = """"call_key":"$key""""
        assertIs<ApiResult.Failed>(dial())
        fields += """, "release_id":"new""""
        val answer = assertNotNull(assertIs<ApiResult.Success<HandoffReply>>(dial()).value.answer)
        assertEquals("new", answer.releaseId)
        assertNotNull(answer.callKey)
    }

    @Test
    fun onlyConfirmedUnderOriginalProfileAndSignInProvesManagedClose() = runTest {
        var outcome = "unknown"
        val ids = mutableListOf<String>()
        val api = AudioApi(createHttpClient(MockEngine { req ->
            assertEquals(HttpMethod.Post, req.method)
            assertEquals("/sub/api/audio/voice-live/release", req.url.encodedPath)
            assertEquals("work", req.url.parameters["profile"])
            val body = Json.parseToJsonElement(req.body.toByteArray().decodeToString()).jsonObject
            assertEquals(setOf("engine", "release_id"), body.keys)
            assertEquals("gpt-live", body["engine"]!!.jsonPrimitive.content)
            ids += body["release_id"]!!.jsonPrimitive.content
            respond("""{"outcome":"$outcome"}""", headers = json)
        }))
        val route = HandoffRoute(gateway, "work", "chat-1", SignInGate.holding { it })
        val call = LiveAnswer("answer", releaseId = "original")
        assertFalse(api.handoff.settle(route, call.copy(releaseId = null)))
        assertFalse(api.handoff.settle(route, call.copy(releaseId = " ")))
        assertFalse(api.handoff.settle(route, call.copy(engine = "other")))
        assertFalse(api.handoff.settle(route, call))
        outcome = "confirmed"
        assertTrue(api.handoff.settle(route, call))
        SignInGate.change { }
        assertFalse(api.handoff.settle(route, call))
        assertEquals(listOf("original", "original"), ids)
    }
}
