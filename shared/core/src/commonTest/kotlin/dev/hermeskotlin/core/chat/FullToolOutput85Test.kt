package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.cache.InMemoryOfflineDao
import dev.hermeskotlin.core.cache.OfflineCache
import dev.hermeskotlin.core.cache.PlainSealer
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.sessions.SessionMessage
import dev.hermeskotlin.core.sessions.SessionsApi
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FullToolOutput85Test {
    private val calls = """[{"id":"same","function":{"name":"terminal"}}]"""
    private val first = """{"id":11,"role":"assistant","session_id":"parent","tool_calls":$calls}"""
    private val preview = """{"id":12,"role":"tool","session_id":"parent","tool_call_id":"same","tool_name":"terminal",
        "content":"first preview","content_truncated":true,"content_bytes":9000,"content_chars":9000}"""

    @Test
    fun aReusedCallIdDoesNotStealAnotherTurnsPreview() {
        val rows = HermesJson.decodeFromString<List<SessionMessage>>("""[
            $first, $preview,
            {"id":13,"role":"user","content":"again"},
            {"id":14,"role":"assistant","tool_calls":$calls},
            {"id":15,"role":"tool","tool_call_id":"same","content":"second"},
            {"id":16,"role":"user","content":"one more"},
            {"id":17,"role":"assistant","tool_calls":$calls}
        ]""")
        val tools = historyToMessages(rows, "current").filterIsInstance<ChatMessage.Assistant>().map { it.tools.single() }
        assertEquals(listOf("first preview", "second", null), tools.map { it.output })
    }

    @Test
    fun openingASavedChatRequestsWholeRowsAndDoesNotAutoFetchAnUnexpectedPreview() = runTest {
        val requests = mutableListOf<Pair<String, String?>>()
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                requests += request.url.encodedPath to request.url.parameters["tool_preview_chars"]
                json("""{"session_id":"current","profile":"work","messages":[$first,$preview]}""")
            }
        }
        val chat = ChatSession(FakeGateway.URL, "current", null, gateway.connection, SessionsApi(gateway.client), backgroundScope, "work")
        chat.start()
        val state = chat.state.first { it.historyLoaded }
        assertNull(state.historyError)
        val tool = assertIs<ChatMessage.Assistant>(state.messages.single()).tools.single()
        assertEquals("first preview", tool.output)
        assertEquals(listOf<Pair<String, String?>>("/api/sessions/current/messages" to null), requests)
    }

    private suspend fun FakeGateway.open(scope: kotlinx.coroutines.CoroutineScope, profile: String? = "work", sessionId: String = "current"): Pair<ChatSession, ToolActivity> {
        val chat = ChatSession(FakeGateway.URL, sessionId, null, connection, SessionsApi(client), scope, profile)
        chat.start()
        val state = chat.state.first { it.historyLoaded }
        assertNull(state.historyError)
        return chat to assertIs<ChatMessage.Assistant>(state.messages.single()).tools.single()
    }

    private val output = "a".repeat(4_500) + "MIDDLE🚀" + "b".repeat(4_500)
    private val terminal = JsonPrimitive("""{"output":"$output","exit_code":2}""")
    private val whole = """{"session_id":"current","profile":"work","message":{"id":12,"role":"tool",
        "session_id":"parent","tool_call_id":"same","tool_name":"terminal","content":$terminal}}"""

    @Test
    fun aCutResultDoesNotImplyExitZeroButAnExplicitGatewayExitStillCounts() {
        val rows = HermesJson.decodeFromString<List<SessionMessage>>("""[$first,$preview]""")
        fun reply(content: String, session: String? = null) = assertIs<ChatMessage.Assistant>(
            historyToMessages(listOf(rows.first(), rows.last().copy(content = JsonPrimitive(content))), session).single(),
        )
        val cut = terminal.content.take(2_048)
        for (session in listOf(null, "current")) {
            val partial = reply(cut, session)
            val command = CommandLog.entries(partial, commandsOnly = true).single()
            assertNull(command.exitCode)
            assertFalse(command.running)
            assertFalse(command.failed)
            assertFalse(partial.tools.single().completed)
            if (session != null) assertTrue(partial.tools.single().savedOutput?.needsGateway == true)
        }
        assertNull(CommandLog.entries(reply("partial log\n\nExit code 0"), commandsOnly = true).single().exitCode)
        // Hermes can also slice just the JSON output field and keep the real exit code.
        val prefix = output.take(2_048)
        val failed = reply("""{"output":"$prefix","exit_code":2}""", "current")
        val entry = CommandLog.entries(failed, commandsOnly = true).single()
        assertEquals(prefix, entry.output)
        assertEquals(2, entry.exitCode)
        assertTrue(entry.failed)
        assertEquals(1, CommandLog.summary(failed)?.failed)
        assertTrue(failed.tools.single().savedOutput?.needsGateway == true)
        val stderr = reply("""{"stderr":"$prefix","exit_code":1}""")
        assertEquals(1, CommandLog.entries(stderr, commandsOnly = true).single().exitCode)
        val ok = reply("""{"output":"$prefix","exit_code":0}""")
        assertEquals(0, CommandLog.entries(ok, commandsOnly = true).single().exitCode)
    }

    @Test
    fun tapReadsTheResultRowOfTheStoredChatNotTheCallOrAncestorAndDoesNotClipAgain() = runTest {
        val requests = mutableListOf<String>()
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                assertEquals(HttpMethod.Get, request.method)
                requests += request.url.encodedPath + "?" + request.url.encodedQuery
                if (requests.size == 1) {
                    val row = preview.replace("\"id\":12", "\"row_id\":12")
                    json("""{"session_id":"my chat","profile":"work","messages":[$first,$row]}""")
                } else json(whole.replace("current", "my chat"))
            }
        }
        val (chat, tool) = gateway.open(backgroundScope, sessionId = "my chat")
        assertEquals(1, requests.size)
        val ready = assertIs<FullToolOutput.Ready>(chat.fullToolOutput(tool))
        assertEquals("$output\n\nExit code 2", ready.text)
        assertTrue(ready.failed)
        assertEquals("/api/sessions/my%20chat/messages/12?profile=work", requests.last())
        assertEquals(2, requests.size)
        assertEquals("first preview", tool.output)
    }

    @Test
    fun usesTheSameStoredRouteWhenThePageWasResolvedToANewerSegment() = runTest {
        val paths = mutableListOf<String>()
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                paths += request.url.encodedPath
                if (paths.size == 1) json("""{"session_id":"current","profile":"work","messages":[$first,$preview]}""")
                else json(whole)
            }
        }
        val (chat, tool) = gateway.open(backgroundScope, sessionId = "opened")
        assertIs<FullToolOutput.Ready>(chat.fullToolOutput(tool))
        assertEquals(listOf("/api/sessions/opened/messages", "/api/sessions/opened/messages/12"), paths)
    }

    @Test
    fun outOfOrderSiblingsAndReusedIdsKeepTheirOwnRows() = runTest {
        val parallel = first.replace(calls, """[{"id":"b","function":{"name":"search"}},{"id":"same","function":{"name":"terminal"}}]""")
        val sibling = preview.replace("12", "13").replace("same", "b").replace("terminal", "search")
        val next = preview.replace("12", "15")
        val paths = mutableListOf<String>()
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                paths += request.url.encodedPath
                when (request.url.encodedPath.substringAfterLast('/')) {
                    "messages" -> json("""{"session_id":"current","profile":"work","messages":[
                        $parallel,$preview,$sibling,${first.replace("11", "14")},$next]}""")
                    "13" -> json(whole.replace("12", "13").replace("same", "b").replace("terminal", "search"))
                    "15" -> json(whole.replace("12", "15"))
                    else -> json(whole)
                }
            }
        }
        val chat = ChatSession(FakeGateway.URL, "current", null, gateway.connection, SessionsApi(gateway.client), backgroundScope, "work")
        chat.start()
        val tools = (chat.state.first { it.historyLoaded }.messages.single() as ChatMessage.Assistant).tools
        assertEquals(listOf("b", "same", "same"), tools.map { it.id })
        tools.forEach { assertIs<FullToolOutput.Ready>(chat.fullToolOutput(it)) }
        assertEquals(listOf("messages", "13", "12", "15"), paths.map { it.substringAfterLast('/') })
    }

    @Test
    fun aPrefetchedFailureStillExpandsOfflineAfterReceivingAPreview() = runTest {
        val rows = HermesJson.decodeFromString<List<SessionMessage>>("""[$first,$preview]""")
        val full = rows.last().copy(content = terminal, contentTruncated = null, contentBytes = null, contentChars = null)
        val cache = OfflineCache(InMemoryOfflineDao(), PlainSealer, EmptyCoroutineContext) { 90_000L }
        val partial = full.copy(content = JsonPrimitive(terminal.content.take(2_048)), contentTruncated = true)
        cache.saveTranscript(FakeGateway.URL, null, "current", listOf(rows.first(), full), "current")
        cache.saveTranscript(FakeGateway.URL, null, "current", listOf(rows.first(), partial), "current")
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                assertEquals("/api/sessions/current/messages", request.url.encodedPath)
                json("{}", HttpStatusCode.ServiceUnavailable)
            }
        }
        val chat = ChatSession(FakeGateway.URL, "current", null, gateway.connection, SessionsApi(gateway.client), backgroundScope, cache = cache)
        chat.start()
        val reply = assertIs<ChatMessage.Assistant>(chat.state.first { it.savedCopyAt != null }.messages.single())
        assertEquals(2, CommandLog.entries(reply, commandsOnly = true).single().exitCode)
        val tool = reply.tools.single()
        assertTrue(tool.failed)
        assertFalse(assertNotNull(tool.savedOutput).needsGateway)
        assertEquals("$output\n\nExit code 2", assertIs<FullToolOutput.Ready>(chat.fullToolOutput(tool)).text)
    }

    @Test
    fun cachedPreviewsCannotAskTheNetworkUnderANewLaunchProfile() = runTest {
        val rows = HermesJson.decodeFromString<List<SessionMessage>>("""[$first,$preview]""")
        val cache = OfflineCache(InMemoryOfflineDao(), PlainSealer, EmptyCoroutineContext) { 90_000L }
        cache.saveTranscript(FakeGateway.URL, null, "current", rows, "current")
        val reads = mutableListOf<String>()
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                reads += request.url.encodedPath
                json("{}", HttpStatusCode.ServiceUnavailable)
            }
        }
        val chat = ChatSession(FakeGateway.URL, "current", null, gateway.connection, SessionsApi(gateway.client), backgroundScope, cache = cache)
        chat.start()
        val state = chat.state.first { it.savedCopyAt != null }
        val tool = assertIs<ChatMessage.Assistant>(state.messages.single()).tools.single()
        assertTrue(tool.savedOutput?.needsGateway == true)
        assertIs<FullToolOutput.Unavailable>(chat.fullToolOutput(tool))
        assertTrue(reads.none { it.endsWith("/12") })
    }

    @Test
    fun olderPagesDoNotMixServingProfilesAndOnlyFetchTheSelectedTool() = runTest {
        val latest = (101..160).joinToString(",") { """{"id":$it,"role":"user","content":"prompt $it"}""" }
        val paths = mutableListOf<String>()
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                paths += request.url.encodedPath
                if (paths.last().endsWith("/messages")) assertNull(request.url.parameters["tool_preview_chars"])
                when (paths.size) {
                    1 -> json("""{"session_id":"current","profile":"work","messages":[$latest]}""")
                    2 -> json("""{"session_id":"current","profile":"different","messages":[$first,$preview]}""")
                    3 -> json("""{"session_id":"current","profile":"work","messages":[$first,$preview]}""")
                    else -> json(whole)
                }
            }
        }
        val chat = ChatSession(FakeGateway.URL, "current", null, gateway.connection, SessionsApi(gateway.client), backgroundScope)
        chat.start()
        chat.state.first { it.historyLoaded }
        chat.loadOlder()
        assertTrue(chat.state.value.messages.none { it is ChatMessage.Assistant })
        assertNotNull(chat.state.value.error)
        chat.loadOlder()
        val tool = chat.state.value.messages.filterIsInstance<ChatMessage.Assistant>().single().tools.single()
        assertEquals(3, paths.size)
        assertIs<FullToolOutput.Ready>(chat.fullToolOutput(tool))
        assertEquals("/api/sessions/current/messages/12", paths.last())
    }

    @Test
    fun missingOrForeignPageOwnerNeverTriggersALookup() = runTest {
        for (profile in listOf(null, "work")) {
            var reads = 0
            val gateway = FakeGateway(backgroundScope).apply {
                http = {
                    reads++
                    val owner = if (profile == null) "null" else "\"different\""
                    json("""{"session_id":"current","profile":$owner,"messages":[$first,$preview]}""")
                }
            }
            val (chat, tool) = gateway.open(backgroundScope, profile = profile)
            assertIs<FullToolOutput.Unavailable>(chat.fullToolOutput(tool))
            assertEquals(1, reads)
        }
    }

    @Test
    fun oldGatewaysWholeRowsExpandLocallyAndNotesDoNotMasqueradeAsClipping() = runTest {
        var reads = 0
        val gateway = FakeGateway(backgroundScope).apply {
            http = {
                reads++
                json("""{"session_id":"current","messages":[$first,${whole.substringAfter("\"message\":").dropLast(1)}]}""")
            }
        }
        val (chat, tool) = gateway.open(backgroundScope, profile = null)
        assertTrue(tool.failed)
        assertFalse(assertNotNull(tool.savedOutput).needsGateway)
        assertTrue("omitted" in tool.output.orEmpty() && "MIDDLE" !in tool.output.orEmpty())
        assertEquals("$output\n\nExit code 2", assertIs<FullToolOutput.Ready>(chat.fullToolOutput(tool)).text)
        assertEquals(1, reads)
        val rows = HermesJson.decodeFromString<List<SessionMessage>>("""[$first,$preview]""")
        fun saved(text: String) = (historyToMessages(listOf(rows[0], rows[1].copy(
            content = JsonPrimitive(text), contentTruncated = false,
        )), "current").single() as ChatMessage.Assistant).tools.single()
        assertNull(saved("literal\n… (500 more characters)").savedOutput)
        assertNull(saved("p".repeat(8_000)).savedOutput)
        assertNotNull(saved("p".repeat(8_001)).savedOutput)
        assertNull(ToolActivity("same", "terminal", output = tool.output, completed = true).savedOutput)
    }

    @Test
    fun mismatchesAndIncompleteRepliesNeverReplaceThePreview() = runTest {
        var reply = whole
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                if (request.url.encodedPath.endsWith("/messages")) json("""{"session_id":"current","profile":"work","messages":[$first,$preview]}""")
                else json(reply)
            }
        }
        val (chat, tool) = gateway.open(backgroundScope)
        for (bad in listOf(
            whole.replace("current", "other"), whole.replace("work", "other"), whole.replace("parent", "other"),
            whole.replace("\"id\":12", "\"id\":11"), whole.replace("\"id\":12", "\"id\":12,\"row_id\":99"),
            whole.replace("\"role\":\"tool\"", "\"role\":\"assistant\""), whole.replace("same", "different"),
            whole.replace("\"tool_name\":\"terminal\",", ""),
            whole.replace("\"id\":12", "\"id\":12,\"display_kind\":\"hidden\""),
            whole.replace("terminal", "read_file"), whole.replace("\"id\":12", "\"id\":12,\"content_truncated\":true"),
            whole.replace(terminal.toString(), "null"), whole.replace(terminal.toString(), "\"\""), "{}", "not JSON",
        )) {
            reply = bad
            assertTrue(chat.fullToolOutput(tool) !is FullToolOutput.Ready)
        }
        assertEquals("first preview", tool.output)
    }

    @Test
    fun aChangedStableMessageIdentityIsNotTheSameResultEvenWhenAllNumericIdsMatch() = runTest {
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                if (request.url.encodedPath.endsWith("/messages")) {
                    val row = preview.replace("\"id\":12", "\"id\":12,\"message_uid\":\"original\"")
                    json("""{"session_id":"current","profile":"work","messages":[$first,$row]}""")
                } else json(whole.replace("\"id\":12", "\"id\":12,\"message_uid\":\"replacement\""))
            }
        }
        val (chat, tool) = gateway.open(backgroundScope)
        assertIs<FullToolOutput.Unavailable>(chat.fullToolOutput(tool))
    }

    @Test
    fun launchProfileComesFromThePageAndErrorsStayRetryableWithoutAutomaticRetries() = runTest {
        var reads = 0
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                assertNull(request.url.parameters["profile"])
                when (++reads) {
                    1 -> json("""{"session_id":"current","profile":"work","messages":[$first,$preview]}""")
                    2 -> json(whole.replace("work", "default"))
                    3 -> json("{}", HttpStatusCode.NotFound)
                    4 -> respond("<html>not supported</html>")
                    5 -> json("{}", HttpStatusCode.ServiceUnavailable)
                    else -> json(whole)
                }
            }
        }
        val (chat, tool) = gateway.open(backgroundScope, profile = null)
        assertTrue(chat.fullToolOutput(tool) !is FullToolOutput.Ready)
        assertIs<FullToolOutput.Unavailable>(chat.fullToolOutput(tool))
        assertIs<FullToolOutput.Unavailable>(chat.fullToolOutput(tool))
        assertIs<FullToolOutput.Failed>(chat.fullToolOutput(tool))
        assertEquals(5, reads)
        assertIs<FullToolOutput.Ready>(chat.fullToolOutput(tool))
        assertEquals(6, reads)
    }

    @Test
    fun noLookupForAmbiguousCallsWrongSegmentOrMissingPositiveResultRow() = runTest {
        var reads = 0
        for (row in listOf(preview.replace("\"id\":12", "\"id\":0"), preview.replace("\"id\":12", "\"id\":null"),
            preview.replace("\"id\":12", "\"id\":12,\"row_id\":13"), preview.replace("parent", "other"),
            preview.replace("terminal", "search"), "$preview,$preview",
            preview.replace("\"tool_name\":\"terminal\"", "\"name\":\"search\""),
            "$preview,${preview.replace("same", "unrelated")}",
        )) {
            val gateway = FakeGateway(backgroundScope).apply {
                http = {
                    reads++
                    json("""{"session_id":"current","profile":"work","messages":[$first,$row]}""")
                }
            }
            val (chat, tool) = gateway.open(backgroundScope)
            val before = reads
            assertIs<FullToolOutput.Unavailable>(chat.fullToolOutput(tool))
            assertEquals(before, reads)
        }
    }

    @Test
    fun refusesForeignToolsAndDropsLateResultsAfterSwitchingChats() = runTest {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var reads = 0
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                if (request.url.encodedPath.endsWith("/messages")) json("""{"session_id":"current","profile":"work","messages":[$first,$preview]}""")
                else {
                    reads++
                    started.complete(Unit)
                    release.await()
                    json(whole)
                }
            }
        }
        val (chat, tool) = gateway.open(backgroundScope)
        val (other, _) = gateway.open(backgroundScope)
        assertIs<FullToolOutput.Unavailable>(other.fullToolOutput(tool))
        assertEquals(0, reads)
        val read = async { chat.fullToolOutput(tool) }
        started.await()
        chat.stop()
        release.complete(Unit)
        assertIs<FullToolOutput.Unavailable>(read.await())
    }

    @Test
    fun displayLimitNeverSilentlyReclipsAFullResult() = runTest {
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                if (request.url.encodedPath.endsWith("/messages")) json("""{"session_id":"current","profile":"work","messages":[$first,$preview]}""")
                else json(whole.replace(terminal.toString(), JsonPrimitive("y".repeat(512_001)).toString()))
            }
        }
        val (chat, tool) = gateway.open(backgroundScope)
        assertIs<FullToolOutput.TooLarge>(chat.fullToolOutput(tool))
        assertEquals("first preview", tool.output)
    }

    @Test
    fun oversizeIsExplicitEvenWithNoLengthHeader() = runTest {
        var reads = 0
        val gateway = FakeGateway(backgroundScope).apply {
            http = { request ->
                if (request.url.encodedPath.endsWith("/messages")) {
                    val row = if (reads++ == 0) preview.replace("9000", "9000000") else preview
                    json("""{"session_id":"current","profile":"work","messages":[$first,$row]}""")
                } else {
                    reads++
                    json("x".repeat(2 * 1024 * 1024 + 1))
                }
            }
        }
        repeat(2) {
            val (chat, tool) = gateway.open(backgroundScope)
            assertIs<FullToolOutput.TooLarge>(chat.fullToolOutput(tool))
        }
        assertEquals(3, reads)
    }
}
