package dev.hermeskotlin.ui.chatnav4

import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.ui.sessions.RowStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class ChatNav4CatchUpTest {
    private fun chat(id: String, at: Double, archived: Boolean = false) = SessionSummary(id, title = "Chat $id", lastActive = at, archived = archived)

    private val rows = listOf(chat("a", 10.0), chat("b", 30.0), chat("c", 20.0), chat("d", 40.0), chat("x", 50.0, archived = true))
    private val statuses = mapOf(
        "a" to RowStatus(unread = true),
        "b" to RowStatus(unread = true),
        "c" to RowStatus(waiting = Waiting.Question),
        // Running: its reply isn't one to catch up on yet.
        "d" to RowStatus(unread = true, running = true),
        "x" to RowStatus(unread = true),
    )

    @Test
    fun dealsWaitingChatsFirstThenUnreadNewestFirst() {
        val deck = CatchUpDeck.deal(rows, statuses)
        assertEquals(listOf("c", "b", "a"), deck.cards.map { it.id })
        assertEquals("c", deck.top?.id)
        assertEquals(3, deck.left)
    }

    @Test
    fun eachVerdictMovesToTheNextCardUntilNoneAreLeft() {
        var deck = CatchUpDeck.deal(rows, statuses)
        deck = deck.decide(CatchUpVerdict.Read)
        assertEquals("b", deck.top?.id)
        deck = deck.decide(CatchUpVerdict.Kept).decide(CatchUpVerdict.Read)
        assertNull(deck.top)
        assertEquals(0, deck.left)
        // Nothing left to decide: nothing changes.
        assertSame(deck, deck.decide(CatchUpVerdict.Read))
    }

    @Test
    fun undoBringsTheLastCardBackWithWhatWasDone() {
        val deck = CatchUpDeck.deal(rows, statuses).decide(CatchUpVerdict.Read).decide(CatchUpVerdict.Kept)
        val (back, last) = deck.undo()
        assertEquals("b", back.top?.id)
        assertEquals("b" to CatchUpVerdict.Kept, last?.let { it.first.id to it.second })
        val (first, read) = back.undo()
        assertEquals("c", first.top?.id)
        assertEquals(CatchUpVerdict.Read, read?.second)
        assertNull(first.undo().second)
    }

    @Test
    fun nothingToCatchUpOnIsAnEmptyDeck() {
        assertEquals(0, CatchUpDeck.deal(rows, emptyMap()).left)
    }

    @Test
    fun anyChatCanBeDealtWithAndTheOthersStayLeft() {
        val dealt = CatchUpDeck.deal(rows, statuses)
        val deck = dealt.decide(CatchUpVerdict.Read, dealt.cards.last())
        assertEquals(CatchUpVerdict.Read, deck.verdict(dealt.cards.last()))
        assertEquals(listOf("c", "b"), deck.open.map { it.id })
        // Changed its mind about the same chat: the later word counts, and only once.
        val kept = deck.decide(CatchUpVerdict.Kept, dealt.cards.last())
        assertEquals(CatchUpVerdict.Kept, kept.verdict(dealt.cards.last()))
        assertEquals(1, kept.done.size)
    }

    @Test
    fun allReadLeavesOutTheOnesKept() {
        val dealt = CatchUpDeck.deal(rows, statuses)
        val deck = dealt.decide(CatchUpVerdict.Kept, dealt.cards[1]).readAll()
        assertEquals(0, deck.left)
        assertEquals(listOf("c" to CatchUpVerdict.Read, "b" to CatchUpVerdict.Kept, "a" to CatchUpVerdict.Read), deck.cards.map { it.id to deck.verdict(it) })
        // Read together, they are the last things done, so as many undos bring them back.
        assertEquals(listOf("c", "a"), deck.undo().first.undo().first.open.map { it.id })
    }

    @Test
    fun aLetterSaysTheFirstTwoSentences() {
        assertEquals("All 3 disks are fine. The pool took 1.5 hours.", firstSentences("All 3 disks are fine.\nThe pool took 1.5 hours. Nothing else to do."))
        assertEquals("Ready? Tell me when", firstSentences("  Ready?   Tell me when "))
        assertEquals("1. Milk 2. Bread! Then home.", firstSentences("1. Milk 2. Bread! Then home. Bye."))
        assertEquals("\u597D\u4E86\u3002\u8D70\u5427\uFF01", firstSentences("\u597D\u4E86\u3002\u8D70\u5427\uFF01\u518D\u89C1\u3002"))
        assertEquals("", firstSentences(" \n "))
    }
}
