package dev.hermeskotlin.ui.magpie

import dev.hermeskotlin.core.magpie.ChatsChat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The last day of the chats, out of the slots their activity is counted in. */
class MagpieChatsPartsTest {

    /** A slot as the plugin writes it: which quarter of an hour of the day, requests, cost, failures. */
    private fun slot(at: Int, requests: Int, errors: Int = 0) = listOf(at.toDouble(), requests.toDouble(), 0.0, errors.toDouble())

    private val trip = ChatsChat(id = "trip", activity = listOf(slot(0, 2), slot(3, 3, errors = 1), slot(95, 4)))
    private val parser = ChatsChat(id = "parser", activity = listOf(slot(1, 9), slot(40, 1)))

    @Test
    fun quartersOfAnHourAddUpToTheirHour() {
        val hours = chatsHours(listOf(trip, parser), slotSeconds = 900)
        assertEquals(24, hours.size)
        assertEquals(14L, hours[0].requests)
        assertEquals(1L, hours[0].errors)
        assertEquals(1L, hours[10].requests)
        assertEquals(4L, hours[23].requests)
        assertEquals(0L, hours[5].requests)
    }

    @Test
    fun anHourNamesItsChatsTheBusiestFirst() {
        val hours = chatsHours(listOf(trip, parser), slotSeconds = 900)
        assertEquals(listOf("parser" to 9L, "trip" to 5L), hours[0].chats.map { (chat, n) -> chat.id to n })
        assertTrue(hours[5].chats.isEmpty())
    }

    @Test
    fun slotsOutsideTheDayAreLeftOut() {
        val strayed = ChatsChat(id = "strayed", activity = listOf(slot(-1, 5), slot(96, 5)))
        assertTrue(chatsHours(listOf(strayed), slotSeconds = 900).all { it.requests == 0L })
    }

    @Test
    fun chatsNoRequestCarriesAreCountedOnlyWhenTheyWereActiveThatDay() {
        val start = 1_000_000_000_000L
        val lately = ChatsChat(id = "lately", lastAt = "2001-09-09T03:00:00Z")
        val before = ChatsChat(id = "before", lastAt = "2001-09-08T03:00:00Z")
        val never = ChatsChat(id = "never")
        assertEquals(1, chatsUntagged(listOf(lately, before, never, trip.copy(lastAt = "2001-09-09T03:00:00Z")), start))
    }

    @Test
    fun anAmountNobodyBilledIsMarkedAsRough() {
        assertEquals("$0.42", chatsAmount(0.42, estimate = false))
        assertEquals("≈$0.42", chatsAmount(0.42, estimate = true))
    }
}
