package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.sessions.SessionsApi
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationTimeline85Test {
    @Test
    fun jumpsByRepresentativeNotCursorWithoutBackfillingOrReplacingTheLiveTail() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val requests = mutableListOf<String>()
        gateway.http = { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("work", request.url.parameters["profile"])
            val path = request.url.encodedPath.removePrefix("/api/sessions/chat%20one/")
            val query = request.url.parameters
            requests += path
            when (path) {
                "messages" -> json(TAIL)
                "timeline" -> {
                    assertEquals("500", query["limit"])
                    if (requests.size == 2) {
                        assertNull(query["after_row_id"])
                        json(INDEX)
                    } else {
                        assertEquals("12", query["after_row_id"])
                        json(NEXT)
                    }
                }
                "messages/around" -> {
                    assertEquals("9001", query["row_id"])
                    assertEquals("120", query["limit"])
                    assertNull(query["tool_preview_chars"])
                    json(WINDOW)
                }
                else -> error(path)
            }
        }
        val chat = ChatSession(FakeGateway.URL, "chat one", null, gateway.connection, SessionsApi(gateway.client), backgroundScope, profile = "work")
        chat.start()
        runCurrent()
        val live = chat.state.value
        assertTrue(live.historyLoaded && live.olderMessages)
        assertEquals(listOf("messages"), requests)
        val timeline = chat.timeline
        assertNull(timeline.state.value)
        timeline.open()
        timeline.open()
        runCurrent()
        val first = assertNotNull(timeline.state.value)
        assertEquals(12L, first.nextCursor)
        assertEquals("Before compression", first.entries.single().preview)
        assertEquals(listOf("messages", "timeline"), requests)
        timeline.more()
        timeline.more()
        runCurrent()
        val all = assertNotNull(timeline.state.value)
        assertNull(all.nextCursor)
        assertEquals(listOf(9001L, 74L), all.entries.map { it.rowId })
        assertFalse(all.loading)
        timeline.jump(9001)
        timeline.jump(9001)
        runCurrent()
        val page = assertNotNull(timeline.state.value?.window)
        timeline.jump(9001) // A second delivery of the tap already brought this row into view.
        runCurrent()
        assertSame(page, timeline.state.value?.window)
        assertEquals("row-9001", page.anchorKey)
        assertTrue(page.hasNewer)
        assertFalse(page.hasOlder)
        assertEquals(listOf("row-9001", "row-54"), page.messages.map { it.key })
        val prompt = assertIs<ChatMessage.User>(page.messages.first())
        assertEquals("Before compression", prompt.text)
        assertNull(prompt.rowId, "a compacted prompt is an anchor, not a rewind target")
        val reply = assertIs<ChatMessage.Assistant>(page.messages.last())
        assertEquals("Old reply", reply.text)
        assertEquals("terminal", reply.tools.single().name)
        assertSame(live, chat.state.value)
        timeline.close()
        assertNull(timeline.state.value)
        assertSame(live, chat.state.value)
        assertEquals(listOf("messages", "timeline", "timeline", "messages/around"), requests)
        assertTrue(gateway.sent.isEmpty())
    }

    @Test
    fun indexedUserRowsKeepTheirAnchorWhenRenderedAsEvents() = runTest {
        val gateway = FakeGateway(backgroundScope)
        var window = WINDOW
        gateway.http = { request -> json(if (request.url.encodedPath.endsWith("/timeline")) INDEX else window) }
        val timeline = ChatSession(FakeGateway.URL, "child", null, gateway.connection, SessionsApi(gateway.client), backgroundScope).timeline
        timeline.open()
        runCurrent()
        for (text in listOf("Message from 🤖 Rook (@rook): Ready", "Message from Anna: Ready", "[Cron delivery: Daily]\\nReady")) {
            // A following label normally folds together with a routine under the label’s key.
            window = WINDOW.replace("Before compression", text).replace(
                "{\"id\":54", "{\"id\":53,\"role\":\"user\",\"display_kind\":\"model_switch\",\"content\":\"Changed\"},{\"id\":54",
            ).replace("\"returned\":4", "\"returned\":5")
            timeline.jump(9001)
            runCurrent()
            val page = assertNotNull(timeline.state.value?.window, text)
            assertEquals("row-9001", page.anchorKey)
            val anchor = assertIs<ChatMessage.Event>(page.messages.first())
            assertEquals(page.anchorKey, anchor.key)
            if (text.startsWith("Message")) assertEquals("Ready", assertIs<TranscriptEvent.FromBot>(anchor.event).body)
            else assertEquals("Ready", assertIs<TranscriptEvent.Routine>(anchor.event).body)
            assertEquals("row-53", page.messages[1].key)
            assertEquals("Old reply", assertIs<ChatMessage.Assistant>(page.messages.last()).text)
            timeline.back()
        }
    }

    @Test
    fun missingRoutesAreNotMissingPromptsOrPermissionToReadTheWholeChat() = runTest {
        val gateway = FakeGateway(backgroundScope)
        var status = HttpStatusCode.NotFound
        var body = """{"detail":"No such API endpoint: timeline"}"""
        val paths = mutableListOf<String>()
        gateway.http = { request ->
            assertNull(request.url.parameters["profile"])
            paths += request.url.encodedPath.substringAfterLast('/')
            json(body, status)
        }
        val chat = ChatSession(FakeGateway.URL, "child", null, gateway.connection, SessionsApi(gateway.client), backgroundScope)
        val timeline = chat.timeline
        timeline.open()
        runCurrent()
        assertEquals(TimelineProblem.Unsupported, timeline.state.value?.problem)
        body = """{"detail":"Session not found"}"""
        timeline.retry()
        runCurrent()
        assertEquals(TimelineProblem.Missing, timeline.state.value?.problem)
        body = INDEX
        status = HttpStatusCode.OK
        timeline.retry()
        runCurrent()
        status = HttpStatusCode.NotFound
        body = """{"detail":"Prompt not found"}"""
        timeline.jump(9001)
        runCurrent()
        val failed = assertNotNull(timeline.state.value)
        assertEquals(TimelineProblem.Missing, failed.problem)
        assertFalse(failed.loading)
        assertEquals(9001L, failed.entries.single().rowId)
        assertNull(failed.window)
        body = WINDOW
        status = HttpStatusCode.OK
        timeline.retry()
        runCurrent()
        assertNotNull(timeline.state.value?.window)
        assertEquals(listOf("timeline", "timeline", "timeline", "around", "around"), paths)
    }

    @Test
    fun rejectsForeignOwnersStalledCursorsAndWrongOrHiddenAnchors() = runTest {
        val gateway = FakeGateway(backgroundScope)
        var response = INDEX
        gateway.http = { json(response) }
        val chat = ChatSession(FakeGateway.URL, "child", null, gateway.connection, SessionsApi(gateway.client), backgroundScope)
        val timeline = chat.timeline
        timeline.open()
        runCurrent()
        timeline.jump(42) // A row the prompt index did not name is not an address.
        timeline.more() // Replaying page one cannot advance the index.
        runCurrent()
        assertEquals(TimelineProblem.Invalid, timeline.state.value?.problem)
        for (bad in listOf(
            WINDOW.replace("child", "other"), WINDOW.replace("work", "other"), WINDOW.replace("9001", "12"),
            WINDOW.replace("\"role\":\"user\"", "\"role\":\"assistant\""),
            WINDOW.replace("Before compression", "Message from Anna: Ready").replace("\"compacted\":true", "\"display_kind\":\"hidden\""),
            WINDOW.replace("\"compacted\":true", "\"display_kind\":\"hidden\""),
            WINDOW.replace("\"id\":54", "\"id\":9001"),
            WINDOW.replace("\"row_id\":9001", "\"row_id\":12"),
        )) {
            response = bad
            timeline.jump(9001)
            runCurrent()
            val result = assertNotNull(timeline.state.value)
            assertNull(result.window)
            assertEquals(TimelineProblem.Invalid, result.problem)
            assertEquals(9001L, result.entries.single().rowId)
        }
        for (bad in listOf(INDEX.replace("child", "other"), INDEX.replace("9001", "0"), "{}")) {
            response = bad
            timeline.close()
            timeline.open()
            runCurrent()
            assertTrue(timeline.state.value!!.entries.isEmpty())
            assertEquals(TimelineProblem.Invalid, timeline.state.value?.problem)
        }
    }

    @Test
    fun pendingWindowIsCancelledOnCloseAndOwnerSwitchEvenWithTheSameStoredId() = runTest {
        val gateway = FakeGateway(backgroundScope)
        var pending = CompletableDeferred<String>()
        gateway.http = { request ->
            val profile = request.url.parameters["profile"]!!
            when (request.url.encodedPath.substringAfterLast('/')) {
                "timeline" -> json(INDEX.replace("work", profile))
                "around" -> json(pending.await())
                else -> json(TAIL.replace("work", profile))
            }
        }
        val host = ChatHost(gateway.connection, SessionsApi(gateway.client), backgroundScope)
        val first = host.open(FakeGateway.URL, "child", null, "work").timeline
        runCurrent()
        repeat(2) { turn ->
            first.open()
            runCurrent()
            first.jump(9001)
            runCurrent()
            assertTrue(first.state.value!!.loading)
            if (turn == 0) first.close() else host.open(FakeGateway.URL, "child", null, "home")
            pending.complete(WINDOW)
            runCurrent()
            assertNull(first.state.value)
            pending = CompletableDeferred()
        }
        val home = assertNotNull(host.session.value).timeline
        assertNull(home.state.value)
        home.open()
        runCurrent()
        assertEquals(9001L, home.state.value!!.entries.single().rowId)
        host.invalidateOwner()
        home.open() // A stale menu callback cannot reopen it for the next account.
        runCurrent()
        assertNull(home.state.value)
    }

    @Test
    fun onlyUnsupportedAroundFallsBackAndAChangedLaunchProfileDropsTheVisit() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val chat = ChatSession(FakeGateway.URL, "child", null, gateway.connection, SessionsApi(gateway.client), backgroundScope)
        val timeline = chat.timeline
        var status = HttpStatusCode.OK
        gateway.http = { request ->
            if (request.url.encodedPath.endsWith("/timeline")) json(INDEX)
            else json("""{"detail":"Not Found"}""", status)
        }
        timeline.open()
        runCurrent()
        for ((code, expected) in listOf(
            HttpStatusCode.Unauthorized to TimelineProblem.SignIn,
            HttpStatusCode.Forbidden to TimelineProblem.Refused,
            HttpStatusCode.ServiceUnavailable to TimelineProblem.Unavailable,
            HttpStatusCode.NotFound to TimelineProblem.Unsupported,
        )) {
            status = code
            timeline.jump(9001)
            runCurrent()
            assertEquals(expected, timeline.state.value?.problem)
            assertNull(timeline.state.value?.window)
        }
        timeline.historyOwner("child", "home")
        assertNull(timeline.state.value)
        timeline.open()
        runCurrent()
        assertEquals(TimelineProblem.Invalid, timeline.state.value?.problem)
        assertTrue(timeline.state.value!!.entries.isEmpty())
    }

    @Test
    fun theWindowDoesNotFollowOrSwallowAStreamingReply() = runTest {
        val gateway = FakeGateway(backgroundScope)
        gateway.http = { request -> json(when (request.url.encodedPath.substringAfterLast('/')) {
            "messages" -> TAIL
            "timeline" -> INDEX
            "around" -> WINDOW
            else -> error("Unexpected read")
        }) }
        gateway.answer = { if (it.method == "session.resume") """{"session_id":"runtime","running":false}""" else "{}" }
        val chat = ChatSession(FakeGateway.URL, "child", null, gateway.start(), SessionsApi(gateway.client), backgroundScope, profile = "work")
        chat.start()
        chat.state.first { it.historyLoaded && it.runtimeSessionId == "runtime" }
        val timeline = chat.timeline
        timeline.open()
        runCurrent()
        timeline.jump(9001)
        runCurrent()
        val historical = assertNotNull(timeline.state.value?.window)
        gateway.socket.push(event("message.start", "runtime"))
        gateway.socket.push(event("message.delta", "runtime", """{"text":"New reply"}"""))
        runCurrent()
        assertSame(historical, timeline.state.value?.window)
        timeline.close()
        assertTrue(chat.state.value.running)
        assertEquals("New reply", assertIs<ChatMessage.Assistant>(chat.state.value.messages.last()).text)
        assertTrue(chat.state.value.messages.none { it.key == "row-9001" })
        assertTrue(gateway.sent("session.history").isEmpty())
    }

    private companion object {
        val TAIL = (10001..10060).joinToString(prefix = """{"session_id":"child","profile":"work","messages":[""", postfix = "]}") {
            val role = if (it % 2 == 1) "user" else "assistant"
            """{"id":$it,"role":"$role","content":"Recent $it"}"""
        }
        const val INDEX = """{"session_id":"child","profile":"work","entries":[{"row_id":9001,"preview":"Before compression","timestamp":100.5}],
            "pagination":{"limit":500,"returned":1,"after_row_id":0,"total":2,"has_more":true,"next_cursor":12}}"""
        const val NEXT = """{"session_id":"child","profile":"work","entries":[{"row_id":74,"preview":"Later"}],
            "pagination":{"limit":500,"returned":1,"after_row_id":12,"total":2,"has_more":false,"next_cursor":74}}"""
        const val WINDOW = """{"session_id":"child","profile":"work","messages":[
            {"id":9001,"role":"user","session_id":"parent","compacted":true,"content":"raw","display_content":"Before compression"},
            {"id":54,"role":"assistant","tool_calls":[{"id":"c","function":{"name":"terminal","arguments":"{}"}}]},
            {"id":55,"role":"tool","tool_call_id":"c","content":"done"},
            {"id":56,"role":"assistant","content":"Old reply"}],
            "pagination":{"row_id":9001,"limit":120,"returned":4,"offset":0,"order":"oldest","total":1000,"has_older":false,"has_newer":true}}"""
    }
}
