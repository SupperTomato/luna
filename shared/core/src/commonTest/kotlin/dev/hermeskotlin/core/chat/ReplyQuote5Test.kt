package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.sessions.SessionsApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class ReplyQuote5Test {

    private val quote = ReplyQuote5("assistant", "The fixture.example build finished in 4 minutes.", rowId = 41, pasted = "> The fixture.example build finished…\n\n")

    @Test
    fun boundsFollowTheGateway() {
        assertNull(ReplyQuote5("bot", "words", rowId = 1).normalized())
        assertNull(ReplyQuote5("user", "   ", rowId = 1).normalized())
        assertNull(ReplyQuote5("user", "words").normalized(), "a quote names its message")
        assertNull(ReplyQuote5("user", "words", rowId = 0).normalized())
        val long = ReplyQuote5(" Assistant ", "x".repeat(2_500), messageId = "m".repeat(300)).normalized()!!
        assertEquals("assistant", long.author)
        assertEquals(2_000, long.excerpt.length)
        assertEquals(256, long.messageId!!.length)
        // Never half a surrogate pair at the cut.
        val emoji = ReplyQuote5("user", "a".repeat(1_999) + "\uD83D\uDE00", rowId = 3).normalized()!!
        assertFalse(emoji.excerpt.last().isHighSurrogate())
    }

    @Test
    fun theWireShapeLeavesThePastedFormOut() {
        val wire = quote.toJson()
        assertEquals(setOf("author", "excerpt", "row_id"), wire.keys)
        assertEquals(41L, wire["row_id"]?.jsonPrimitive?.longOrNull)
    }

    @Test
    fun aStoredRowsQuoteIsReadFromItsDisplayMetadata() {
        val stored = buildJsonObject {
            put("reply_to", buildJsonObject { put("author", "user"); put("excerpt", "Earlier words"); put("row_id", 7) })
        }
        assertEquals(ReplyQuote5("user", "Earlier words", rowId = 7), replyQuote5Of(stored))
        // Older backends keep display_metadata as a string holding the object.
        assertEquals(ReplyQuote5("user", "Earlier words", rowId = 7), replyQuote5Of(JsonPrimitive(stored.toString())))
        assertNull(replyQuote5Of(Json.parseToJsonElement("""{"reply_to":{"author":"user","excerpt":"x"}}""")))
        assertNull(replyQuote5Of(Json.parseToJsonElement("""{"reply_to":"nope"}""")))
        assertNull(replyQuote5Of(null))
    }

    @Test
    fun onlyARefusalOfTheKeyCountsAsAnOlderGateway() {
        assertTrue(refusedUnknownParam5(RpcException(4000, "invalid params for prompt.submit: reply_to: Extra inputs are not permitted"), "reply_to"))
        assertFalse(refusedUnknownParam5(RpcException(4000, "invalid params for prompt.submit: queued: bad"), "reply_to"))
        assertFalse(refusedUnknownParam5(RpcException(4009, "session busy"), "reply_to"))
        assertTrue(refusedUnknownParam5(RpcException(4001, "invalid params", "invalid_params"), "reply_to"))
    }

    private fun CoroutineScope.gateway(refuses: Boolean) = FakeGateway(this, reconnects = false).apply {
        answer = { call ->
            when (call.method) {
                "session.create" -> """{"session_id":"rt-q","stored_session_id":"stored-q"}"""
                "prompt.submit" -> if (refuses && "reply_to" in call.params) {
                    call.error(4000, "invalid params for prompt.submit: reply_to: Extra inputs are not permitted")
                } else """{"status":"streaming"}"""
                else -> "{}"
            }
        }
        http = { json("""{"session_id":"stored-q","messages":[]}""") }
    }

    private fun chat(gw: FakeGateway, scope: CoroutineScope) = ChatSession(
        FakeGateway.URL, initialStoredId = null, initialTitle = "New chat", connection = gw.connection,
        sessions = SessionsApi(gw.client), scope = scope,
    )

    private fun JsonObject.text() = this["params"]!!.jsonObject["text"]?.jsonPrimitive?.contentOrNull

    @Test
    fun aGatewayThatTakesReplyToGetsTheQuoteApartFromTheText() = runTest(timeout = 5.seconds) {
        val gw = backgroundScope.gateway(refuses = false).apply { start() }
        val chat = chat(gw, backgroundScope).apply { start() }

        assertEquals(SendOutcome.Sent, chat.submit("Why so slow?", replyTo = quote))

        val sent = gw.sent("prompt.submit").single()
        assertTrue(sent.text()!!.endsWith("Why so slow?") && !sent.text()!!.contains("fixture.example"))
        val reply = sent["params"]!!.jsonObject["reply_to"]!!.jsonObject
        assertEquals("assistant", reply["author"]?.jsonPrimitive?.contentOrNull)
        assertEquals(41L, reply["row_id"]?.jsonPrimitive?.longOrNull)
        val bubble = chat.state.value.messages.filterIsInstance<ChatMessage.User>().single()
        assertEquals("Why so slow?", bubble.text)
        assertNotNull(bubble.replyQuote)
    }

    @Test
    fun anOlderGatewayGetsTheQuotePastedOnceAndNeverReplyToAgain() = runTest(timeout = 5.seconds) {
        val gw = backgroundScope.gateway(refuses = true).apply { start() }
        val chat = chat(gw, backgroundScope).apply { start() }

        assertEquals(SendOutcome.Sent, chat.submit("Why so slow?", replyTo = quote))
        val first = gw.sent("prompt.submit")
        assertEquals(2, first.size, "refused, then sent again without it")
        assertNull(first[1]["params"]!!.jsonObject["reply_to"])
        assertTrue(first[1].text()!!.endsWith(quote.pasted + "Why so slow?"))

        assertEquals(SendOutcome.Sent, chat.submit("And now?", replyTo = quote))
        val all = gw.sent("prompt.submit")
        assertEquals(3, all.size, "the socket's refusal is remembered")
        assertNull(all[2]["params"]!!.jsonObject["reply_to"])
        assertTrue(all[2].text()!!.endsWith(quote.pasted + "And now?"))
    }

    @Test
    fun aPromptWithoutAQuoteIsSentAsBefore() = runTest(timeout = 5.seconds) {
        val gw = backgroundScope.gateway(refuses = false).apply { start() }
        val chat = chat(gw, backgroundScope).apply { start() }
        assertEquals(SendOutcome.Sent, chat.submit("Plain"))
        val sent = gw.sent("prompt.submit").single()
        assertNull(sent["params"]!!.jsonObject["reply_to"])
        assertTrue(sent.text()!!.endsWith("Plain"))
    }
}
