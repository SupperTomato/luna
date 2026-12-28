package dev.hermeskotlin.ui.chats3

import dev.hermeskotlin.core.sessions.ChatFolderBook
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.ui.sessions.ChatListLens
import dev.hermeskotlin.ui.sessions.SessionDateBucket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Chats3UiTest {

    @Test
    fun tagsAreCountedMostFirstAndFilterTheList() {
        val chats = listOf(
            SessionSummary("a", title = "Router #home #net"),
            SessionSummary("b", title = "Taxes #home"),
            SessionSummary("c", title = "No tags"),
        )
        assertEquals(listOf("home" to 2, "net" to 1), chats3TagCounts(chats))
        val lens = ChatListLens(tag = "home")
        assertTrue(lens.active)
        assertEquals(listOf("a", "b"), chats.filter { lens.keeps(it, ChatFolderBook()) }.map { it.id })
        assertFalse(ChatListLens().active)
    }

    @Test
    fun aChatOfAnotherProfileOpensInThatProfile() {
        val here = mutableListOf<String>()
        val elsewhere = mutableListOf<Pair<String, String>>()
        val opener = Chats3Opener("default", openHere = { here += it.id }, openInProfile = { bot, id, _ -> elsewhere += bot.name to id })
        opener.open("default", SessionSummary("s1"))
        opener.open(null, SessionSummary("s2"))
        opener.open("coder", SessionSummary("s3"))
        assertEquals(listOf("s1", "s2"), here)
        assertEquals(listOf("coder" to "s3"), elsewhere)
    }

    @Test
    fun chatsStandUnderTheirDaysAndKeepTheirOrder() {
        val now = 1_750_000_000_000L
        fun chat(id: String, daysAgo: Int?) = SessionSummary(id, lastActive = daysAgo?.let { (now - it * 86_400_000L) / 1000.0 })
        // Whole days off and none of them yesterday, so it holds in every time zone.
        val days = byDay(listOf(chat("old", 40), chat("now", 0), chat("week", 3), chat("never", null), chat("again", 0)), now) { it }
        assertEquals(
            listOf(
                SessionDateBucket.Today to listOf("now", "again"),
                SessionDateBucket.Previous7Days to listOf("week"),
                SessionDateBucket.Older to listOf("old", "never"),
            ),
            days.map { (day, chats) -> day to chats.map { it.id } },
        )
    }
}
