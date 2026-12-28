package dev.hermeskotlin.core.scratch

import dev.hermeskotlin.core.auth.AuthUser
import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.storage.KeyValueStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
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

class Scratchpad86Test {
    private val url = GatewayUrl.parse("https://gateway.example/sub")
    private val user = HermesJson.decodeFromString<AuthUser>("""{"provider":"stub","user_id":"alice","org_id":"blue"}""")
    private val scope = "f8f46447a89160735fd4dee648178a22f9fb58f2190ae391f3dd575b83045097"
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val first = "a".repeat(64)
    private val next = "b".repeat(64)
    private val client = createHttpClient(MockEngine { error("local edits never contact the gateway") })

    private suspend fun chat(
        gateway: GatewayUrl = url, who: AuthUser = user, profile: String = "default", id: String = "example-1",
    ) = assertNotNull(ScratchChat.bind(gateway, who, profile, id, SignInGate.holding { it }, privateChat = false))

    @Test
    fun localOnlySurvivesReopenAndIsPrivateToTheAccountGatewayProfileAndChat() = runTest {
        val kv = InMemoryKeyValueStore()
        val store = Scratchpads(kv, client)
        val here = chat()
        val draft = ScratchDraft("A draft\r\n🌙  ")
        assertEquals(ScratchDraft(), store.local(here))
        assertTrue(store.write(here, ScratchDraft(), draft))
        assertFalse(store.write(here, ScratchDraft(), ScratchDraft("stale editor")))
        assertEquals(draft, Scratchpads(kv, client).local(chat()))
        for (other in listOf(chat(who = user.copy(userId = "bob")), chat(who = user.copy(provider = "other")),
            chat(who = AuthUser(userId = "alice", provider = "stub")), chat(who = user.copy(issuer = "different")),
            chat(profile = "work"),
            chat(id = "example-2"), chat(gateway = GatewayUrl.parse("https://gateway.example/other")))) {
            assertEquals(ScratchDraft(), store.local(other))
        }
        assertTrue(store.write(here, draft, ScratchDraft()))
        assertEquals(ScratchDraft(), store.local(here))
    }

    @Test
    fun noUnknownOwnerNoIncognitoAndSignOutRevokesOldEditors() = runTest {
        val epoch = SignInGate.holding { it }
        for (who in listOf(null, user.copy(provider = " "), user.copy(userId = "a\u0000b"),
            user.copy(provider = "loopback", userId = "local"))) {
            assertNull(ScratchChat.bind(url, who, "default", "chat", epoch, false))
        }
        assertNull(ScratchChat.bind(url, user, "default", "chat", epoch, true))
        assertNull(ScratchChat.bind(url, user, null, "chat", epoch, false))
        assertNull(ScratchChat.bind(url, user, "default", "", epoch, false))
        var permitted = true
        val store = Scratchpads(InMemoryKeyValueStore(), client) { permitted }
        val old = chat()
        assertTrue(store.write(old, ScratchDraft(), ScratchDraft("original")))
        permitted = false
        assertNull(store.local(old))
        assertFalse(store.write(old, ScratchDraft("original"), ScratchDraft("private")))
        assertEquals(ScratchIssue.Access, store.check(old))
        permitted = true
        SignInGate.change { }
        assertNull(store.local(old))
        assertFalse(store.write(old, ScratchDraft("original"), ScratchDraft("other")))
        assertEquals(ScratchIssue.Access, store.check(old))
        assertEquals(ScratchDraft(), store.local(chat(who = user.copy(userId = "bob"))))
        assertEquals(ScratchDraft("original"), store.local(chat()))
    }

    @Test
    fun readSaveConflictAndConditionalDeleteMatchDashboardContract() = runTest {
        val bodies = mutableListOf<String>()
        val gateway = createHttpClient(MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("https://gateway.example/sub/api/luna/notes", request.url.toString())
            val raw = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
            bodies += raw
            val body = Json.parseToJsonElement(raw).jsonObject
            assertEquals(scope, body.getValue("scope").jsonPrimitive.content)
            assertEquals("example-1", body.getValue("session_id").jsonPrimitive.content)
            assertEquals("default", body.getValue("profile").jsonPrimitive.content)
            assertFalse(raw.contains("alice"))
            val action = body.getValue("action").jsonPrimitive.content
            if (action == "read") assertFalse("revision" in body)
            else assertEquals(first, body.getValue("revision").jsonPrimitive.content)
            if (action != "save") assertFalse("text" in body)
            when (action) {
                "read" -> respond("""{"scope":"$scope","revision":"$first","text":null}""", HttpStatusCode.OK, json)
                "save" -> {
                    assertEquals("draft", body.getValue("text").jsonPrimitive.content)
                    respond("""{"scope":"$scope","revision":"$next","text":"draft"}""", HttpStatusCode.OK, json)
                }
                "delete" -> respond("""{"scope":"$scope","revision":"$next","text":"newer"}""", HttpStatusCode.Conflict, json)
                else -> error("unexpected action")
            }
        })
        val store = Scratchpads(InMemoryKeyValueStore(), gateway)
        val here = chat()
        assertNull(assertIs<ScratchCopy>(store.check(here)).text)
        assertEquals("draft", assertIs<ScratchCopy>(store.save(here, "draft", first)).text)
        val changed = assertIs<ScratchCopy>(store.delete(here, first))
        assertTrue(changed.conflict)
        assertEquals("newer", changed.text)
        assertEquals(next, changed.revision)
        assertEquals(3, bodies.size)
        assertEquals(ScratchDraft(), store.local(here))
    }

    @Test
    fun oldOfflineWrongScopeAndMalformedRepliesNeverChangeOrForwardTheDraft() = runTest {
        val replies = listOf(404 to "Not Found", 405 to "", 401 to "", 503 to "", 302 to "", 200 to "<html>",
            200 to """{"scope":"other","revision":"$first","text":"bad"}""",
            200 to """{"scope":"$scope","revision":"$first"}""",
            409 to """{"scope":"$scope","revision":"bad","text":null}""",
            200 to """{"scope":"$scope","revision":"$first","text":"${"x".repeat(110_000)}"}""")
        var count = 0
        val gateway = createHttpClient(MockEngine { request ->
            val raw = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
            assertFalse("draft" in raw)
            val (status, text) = replies[count++]
            respond(text, HttpStatusCode.fromValue(status), json)
        })
        val store = Scratchpads(InMemoryKeyValueStore(), gateway)
        val here = chat()
        val draft = ScratchDraft("draft")
        assertTrue(store.write(here, ScratchDraft(), draft))
        for ((status, _) in replies) {
            val issue = assertIs<ScratchIssue>(store.check(here))
            if (status == 404 || status == 405) assertEquals(ScratchIssue.Unsupported, issue)
            assertEquals(draft, store.local(here))
        }
        assertIs<ScratchIssue>(store.save(here, "🌙".repeat(4097), first))
        assertIs<ScratchIssue>(store.delete(here, ""))
        assertEquals(replies.size, count)
    }

    @Test
    fun unreadableLocalDataIsNotOverwritten() = runTest {
        val broken = object : KeyValueStore {
            override suspend fun get(key: String) = "{truncated"
            override suspend fun put(key: String, value: String) = error("must preserve")
            override suspend fun remove(key: String) = error("must preserve")
        }
        val store = Scratchpads(broken, client)
        assertNull(store.local(chat()))
        assertFalse(store.write(chat(), ScratchDraft(), ScratchDraft("other")))
    }
}
