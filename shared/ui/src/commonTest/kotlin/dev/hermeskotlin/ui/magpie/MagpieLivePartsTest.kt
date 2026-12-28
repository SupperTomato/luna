package dev.hermeskotlin.ui.magpie

import dev.hermeskotlin.core.magpie.LIVE_PHASES
import dev.hermeskotlin.core.magpie.LiveChat
import dev.hermeskotlin.core.magpie.LiveFlight
import dev.hermeskotlin.core.magpie.LiveLoopChat
import dev.hermeskotlin.core.magpie.LiveReply
import dev.hermeskotlin.core.magpie.LiveRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the Live tab works out before it is drawn: the requests that ended, the chats at work, and a request's moon. */
class MagpieLivePartsTest {

    private fun request(id: String, ms: Long = 1_000) = LiveRequest(id = id, elapsedMs = ms, model = "Model $id")

    /** A reading [second] seconds into the hour with these requests of Hermes's under way. */
    private fun reading(second: Int, vararg inflight: LiveRequest) =
        LiveReply(fetchedAt = "2026-12-16T18:0${second / 60}:${(second % 60).toString().padStart(2, '0')}Z", hermes = LiveFlight(inflight.size, inflight.toList()))

    @Test
    fun whatIsNoLongerUnderWaySinksIntoTheLedgerNewestFirst() {
        val first = reading(0, request("a", 40_000), request("b", 9_000))
        val second = reading(5, request("b", 14_000), request("c", 2_000))
        val third = reading(10, request("c", 7_000))

        assertEquals(emptyList(), liveDone(emptyList(), null, first))
        val once = liveDone(emptyList(), first, second)
        assertEquals(listOf("a"), once.map { it.request.id })
        assertEquals(40_000L, once.single().ms)
        val twice = liveDone(once, second, third)
        assertEquals(listOf("b", "a"), twice.map { it.request.id })
        assertTrue(twice[0].at > twice[1].at)
    }

    @Test
    fun nothingIsSaidOfRequestsNobodyWatchedEnd() {
        val before = reading(0, request("a"), request(""))
        // Two minutes on: it ended somewhere in between.
        assertEquals(emptyList(), liveDone(emptyList(), before, reading(120)))
        // The same reading again, and one without an id to know it by.
        assertEquals(emptyList(), liveDone(emptyList(), before, before))
        assertEquals(listOf("a"), liveDone(emptyList(), before, reading(5)).map { it.request.id })
    }

    @Test
    fun theLedgerKeepsTheNewest() {
        val kept = (1..12).map { LiveDone(request("k$it"), 1_000, 0) }
        val done = liveDone(kept, reading(0, request("a")), reading(2))
        assertEquals(12, done.size)
        assertEquals("a", done.first().request.id)
        assertEquals("k11", done.last().request.id)
    }

    @Test
    fun aLoopingChatComesFirstAndOnlyOnce() {
        val chats = listOf(LiveChat(chat = "c1", title = "One"), LiveChat(chat = "c2", title = "Two"))
        val lines = liveChatLines(chats, listOf(LiveLoopChat(chat = "c2", loops = 1), LiveLoopChat(chat = "c9", loops = 2)))
        assertEquals(listOf("c2", null, "c1"), lines.map { it.chat?.chat })
        assertEquals(listOf("c2", "c9", null), lines.map { it.loop?.chat })
        assertNull(liveChatLines(listOf(LiveChat(title = "No id")), listOf(LiveLoopChat(loops = 1))).first().chat)
    }

    @Test
    fun theMoonOfARequestWaxesTowardItsAnswer() {
        assertTrue(livePhaseLit("waiting") < livePhaseLit("thinking"))
        assertTrue(livePhaseLit("thinking") < livePhaseLit("answering"))
        assertTrue(LIVE_PHASES.all { livePhaseLit(it) in 0.1f..0.9f })
    }
}
