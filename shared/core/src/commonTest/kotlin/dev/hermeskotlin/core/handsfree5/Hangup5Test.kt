package dev.hermeskotlin.core.handsfree5

import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.SendOutcome
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.isCall
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.voice.speakableSoFar
import dev.hermeskotlin.core.voice.speakableText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Hangup5Test {
    @Test
    fun theMarkerIsFoundAloneOrAtALinesEnd() {
        for (reply in listOf("Bye, talk soon!\n::hangup", "Au revoir ! ::hangup", "Bye!\n\n::hangup{}\n", "Bye.\n  ::hangup  ")) {
            assertTrue(hangup5In(reply), reply)
            assertFalse(withoutHangup5(reply).contains("::hangup"), reply)
        }
        // Not a marker: mid-line, part of a word, or absent.
        for (reply in listOf("a::hangup_later", "Use ::hangup to end", "Talk soon!")) assertFalse(hangup5In(reply), reply)
        assertEquals("a::hangup_later", withoutHangup5("a::hangup_later"))
    }

    @Test
    fun itIsNeverSaidNotEvenWhileItStreamsIn() {
        assertEquals("Bye, talk soon!", speakableText("Bye, talk soon!\n::hangup"))
        val full = "Bye, talk soon!\n::hangup"
        var last = ""
        for (end in 1..full.length) {
            val now = speakableSoFar(full.substring(0, end), complete = false)
            assertFalse(now.contains("::"), "piece ${full.substring(0, end)} voiced '$now'")
            // What can be voiced only ever grows as the reply does.
            assertTrue(now.startsWith(last), "'$now' doesn't continue '$last'")
            last = now
        }
        assertEquals("Bye, talk soon!", speakableSoFar(full, complete = true).trim())
        // A reply that only looked like one for a moment is voiced in full once it isn't.
        assertEquals("See ::hang gliding", speakableSoFar("See ::hang gliding", complete = true))
    }

    @Test
    fun theModelOnlyTextKeepsTheContextFirstAndTheInstructionLast() {
        assertNull(hangup5ApiText(null, "Hello", null))
        assertEquals("[ctx]Hello", hangup5ApiText("[ctx]", "Hello", null))
        assertEquals("Hello\n\n$HANGUP5_INSTRUCTION", hangup5ApiText(null, "Hello", HANGUP5_INSTRUCTION))
        assertEquals("[ctx]Hello\n\nnote", hangup5ApiText("[ctx]", "Hello", "note"))
    }

    @Test
    fun onlyAnArmedTurnWhoseGoodbyePlayedToItsEndEndsTheChat() {
        val turn = Hangup5Turn()
        val reply = { _: Int -> "Have a good evening!\n::hangup" }
        // Not armed (the switch off, or no instruction went out).
        assertFalse(turn.endsAfter(reply, running = false))
        turn.armed(4)
        // Still running: a marker mid-turn ends nothing yet.
        assertFalse(turn.endsAfter(reply, running = true))
        assertTrue(turn.endsAfter(reply, running = false))
        // Skip over the goodbye keeps the chat.
        turn.skipped()
        assertFalse(turn.endsAfter(reply, running = false))
        // A new listen forgets the last turn.
        turn.armed(6)
        turn.newTurn()
        assertFalse(turn.endsAfter(reply, running = false))
        // A reply without the marker never ends it, and one that throws is taken as none.
        turn.armed(8)
        assertFalse(turn.endsAfter({ "Sure, here you go." }, running = false))
        assertFalse(turn.endsAfter({ error("odd reply") }, running = false))
    }

    @Test
    fun offByDefault() = assertFalse(Handsfree5Settings().goodbyeEnds)

    @Test
    fun aSpokenTurnCarriesTheInstructionAsModelOnlyTextOnTheSessionAuthority() = runTest {
        val (chat, gateway) = chat(authority = true)
        assertTrue(chat.spokenInstructionsCarried)
        chat.spokenTurnInstruction = HANGUP5_INSTRUCTION
        assertEquals(SendOutcome.Sent, chat.submit("That's all for now, thanks", voiceTurn = true))
        val prompt = gateway.sent("prompt.submit").single()
        // The row keeps the words said; only the model reads the instruction.
        assertEquals("That's all for now, thanks", prompt.param("text"))
        assertEquals("That's all for now, thanks\n\n$HANGUP5_INSTRUCTION", prompt.param("api_text"))
        // Used once.
        assertNull(chat.spokenTurnInstruction)
    }

    @Test
    fun aTypedTurnNeverCarriesIt() = runTest {
        val (chat, gateway) = chat(authority = true)
        chat.spokenTurnInstruction = HANGUP5_INSTRUCTION
        assertEquals(SendOutcome.Sent, chat.submit("Typed words"))
        assertNull(gateway.sent("prompt.submit").single().param("api_text"))
    }

    @Test
    fun aGatewayWithoutSessionAuthoritySaysSoAndNeverGetsItInTheRow() = runTest {
        val (chat, gateway) = chat(authority = false)
        assertFalse(chat.spokenInstructionsCarried)
        chat.spokenTurnInstruction = HANGUP5_INSTRUCTION
        chat.submit("Bye now", voiceTurn = true)
        val prompt = gateway.sent("prompt.submit").single()
        assertEquals("Bye now", prompt.param("text"))
        assertNull(prompt.param("api_text"))
    }

    private suspend fun kotlinx.coroutines.test.TestScope.chat(authority: Boolean): Pair<ChatSession, FakeGateway> {
        val gateway = FakeGateway(backgroundScope, reconnects = false).apply {
            ready = {
                if (authority) """{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{"session_authority":true}}}"""
                else FakeGateway.QUIET_READY
            }
            answer = { call ->
                when (call.method) {
                    "session.resume" -> call.reply("""{"session_id":"$SID","running":false,"revision":1,"execution_generation":1}""")
                    "prompt.submit" -> call.reply(if (authority) """{"admission_id":"a1","status":"queued"}""" else """{"status":"streaming"}""")
                    else -> call.reply("{}")
                }
            }
            http = { request ->
                require(request.url.encodedPath == "/api/sessions/$SID/messages") { "unexpected ${request.url}" }
                json("""{"session_id":"$SID","messages":[]}""")
            }
            start()
        }
        val chat = ChatSession(FakeGateway.URL, SID, "Fixture chat", gateway.connection, SessionsApi(gateway.client), backgroundScope)
        chat.start()
        chat.state.first { it.runtimeSessionId == SID && it.historyLoaded }
        return chat to gateway
    }

    private companion object {
        const val SID = "stored-fixture"
    }
}
