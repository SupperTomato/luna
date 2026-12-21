package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.sessions.SessionsApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class SideFiles5Test {

    private val photo = OutgoingAttachment("p1", "shelf.png", "image/png", byteArrayOf(1, 2, 3))
    private val notes = OutgoingAttachment("f1", "notes.txt", "text/plain", "list".encodeToByteArray())

    private val refusal = "invalid params for %s: attachments: Extra inputs are not permitted"

    /** A legacy gateway with a turn running in `stored-1`; [takesFiles] says whether btw and steer know `attachments`. */
    private fun CoroutineScope.gateway(takesFiles: Boolean) = FakeGateway(this, reconnects = false).apply {
        answer = { call ->
            val refused = !takesFiles && "attachments" in call.params
            when (call.method) {
                "session.resume" -> """{"session_id":"rt1","running":true}"""
                "image.attach_bytes" -> """{"attached":true,"path":"/srv/fixture/shelf.png","mime":"image/png"}"""
                "file.attach" -> """{"attached":true,"ref_text":"@file:/srv/fixture/notes.txt"}"""
                "prompt.btw" -> if (refused) call.error(4000, refusal.replace("%s", "prompt.btw")) else """{"task_id":"btw_1"}"""
                "session.steer" -> if (refused) call.error(4000, refusal.replace("%s", "session.steer")) else """{"status":"queued","text":"x"}"""
                "prompt.submit" -> """{"status":"queued"}"""
                else -> "{}"
            }
        }
        http = { json("""{"session_id":"stored-1","messages":[]}""") }
    }

    private suspend fun running(gw: FakeGateway, scope: CoroutineScope): ChatSession {
        gw.start()
        val chat = ChatSession(FakeGateway.URL, "stored-1", "Chat", gw.connection, SessionsApi(gw.client), scope)
        chat.start()
        chat.state.first { it.runtimeSessionId == "rt1" && it.running }
        return chat
    }

    private fun JsonObject.params() = this["params"]!!.jsonObject

    @Test
    fun aCorrectionCarriesItsFilesWhereTheGatewayTakesThem() = runTest(timeout = 5.seconds) {
        val gw = backgroundScope.gateway(takesFiles = true)
        val chat = running(gw, backgroundScope)

        assertEquals(SendOutcome.Sent, chat.steer("this shelf instead", attachments = listOf(photo, notes)))

        val steer = gw.sent("session.steer").single().params()
        assertEquals("@file:/srv/fixture/notes.txt\n\nthis shelf instead", steer["text"]?.jsonPrimitive?.contentOrNull)
        val sent = steer["attachments"]!!.jsonArray.single().jsonObject
        assertEquals("/srv/fixture/shelf.png", sent["path"]?.jsonPrimitive?.contentOrNull)
        assertEquals("image/png", sent["mime"]?.jsonPrimitive?.contentOrNull)
        assertTrue(gw.sent("prompt.submit").isEmpty(), "no new turn")
        // The legacy gateway's queued copy of the picture is taken back, so it doesn't ride with the next prompt.
        assertEquals(listOf("/srv/fixture/shelf.png"), gw.sent("image.detach").map { it.params()["path"]?.jsonPrimitive?.contentOrNull })
        assertEquals(2, chat.state.value.messages.filterIsInstance<ChatMessage.User>().last().attachments.size)
        assertTrue(chat.mayTakeSideFiles)
    }

    @Test
    fun aGatewayThatRefusesFilesInACorrectionQueuesThemAsBeforeAndIsRemembered() = runTest(timeout = 5.seconds) {
        val gw = backgroundScope.gateway(takesFiles = false)
        val chat = running(gw, backgroundScope)

        assertEquals(SendOutcome.Sent, chat.steer("this shelf instead", attachments = listOf(photo)))

        assertEquals(1, gw.sent("session.steer").size)
        val queued = gw.sent("prompt.submit").single().params()
        assertEquals(true, queued["queued"]?.jsonPrimitive?.contentOrNull?.toBoolean())
        assertFalse(chat.mayTakeSideFiles)

        // Next time the files go straight to the queue: no second refused steer.
        assertEquals(SendOutcome.Sent, chat.steer("and this one", attachments = listOf(photo)))
        assertEquals(1, gw.sent("session.steer").size)
        assertEquals(2, gw.sent("prompt.submit").size)
    }

    @Test
    fun aSideQuestionTakesItsFilesWhereTheGatewayDoes() = runTest(timeout = 5.seconds) {
        val gw = backgroundScope.gateway(takesFiles = true)
        val chat = running(gw, backgroundScope)

        assertEquals(SideFiles5Outcome.Sent, chat.askAsideWithFiles("what is on this shelf?", listOf(photo)))

        val btw = gw.sent("prompt.btw").single().params()
        assertEquals("what is on this shelf?", btw["text"]?.jsonPrimitive?.contentOrNull)
        assertEquals(1, btw["attachments"]!!.jsonArray.size)
        val card = chat.state.value.messages.filterIsInstance<ChatMessage.Command>().single()
        assertEquals("btw_1", card.taskId)
    }

    @Test
    fun aSideQuestionWithFilesOnAGatewayThatCantTakeThemLeavesNothingBehind() = runTest(timeout = 5.seconds) {
        val gw = backgroundScope.gateway(takesFiles = false)
        val chat = running(gw, backgroundScope)

        assertEquals(SideFiles5Outcome.Refused, chat.askAsideWithFiles("what is on this shelf?", listOf(notes)))
        // Only references still carry the key, so the files never go where they'd be ignored.
        assertTrue("attachments" in gw.sent("prompt.btw").single().params())
        assertTrue(chat.state.value.messages.none { it is ChatMessage.Command })

        val uploads = gw.sent("file.attach").size
        assertEquals(SideFiles5Outcome.Refused, chat.askAsideWithFiles("again?", listOf(notes)))
        assertEquals(uploads, gw.sent("file.attach").size, "remembered: nothing goes up again")
        assertEquals(1, gw.sent("prompt.btw").size)
    }

    @Test
    fun aPlainSideQuestionIsUnchanged() = runTest(timeout = 5.seconds) {
        val gw = backgroundScope.gateway(takesFiles = false)
        val chat = running(gw, backgroundScope)
        chat.askAside("quick one")
        val btw = gw.sent("prompt.btw").single().params()
        assertNull(btw["attachments"])
        assertIs<ChatMessage.Command>(chat.state.value.messages.last())
    }
}
