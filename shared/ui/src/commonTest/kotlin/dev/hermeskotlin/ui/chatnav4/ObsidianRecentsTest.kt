package dev.hermeskotlin.ui.chatnav4

import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.ui.sessions.RowStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The recents switcher's cards under headings: the same chats in the same order, said once why they're there. */
class ObsidianRecentsTest {

    private fun chat(id: String, at: Double) = SessionSummary(id, title = id, lastActive = at)

    private val chats = listOf(chat("rest", 50.0), chat("read", 40.0), chat("run", 30.0), chat("ask", 20.0), chat("old", 10.0))
    private val statuses = mapOf(
        "ask" to RowStatus(waiting = Waiting.Approval),
        "run" to RowStatus(running = true),
        "read" to RowStatus(unread = true),
    )

    @Test
    fun theHeadingsFollowTheSwitchersOrder() {
        val cards = chatNav4Recents(chats, statuses, openId = "old")
        val groups = recentGroups(cards)
        assertEquals(listOf(RecentKind.Waiting, RecentKind.Running, RecentKind.Unread, RecentKind.Recent), groups.map { it.kind })
        // A two-finger swipe goes to the next card, so the cards read top to bottom exactly as the swipe goes.
        assertEquals(cards, groups.flatMap { it.cards })
        assertTrue(groups.all { it.headed })
    }

    @Test
    fun chatsThatAreOnlyRecentNeedNoHeadingUnderThePagesTitle() {
        val group = recentGroups(chatNav4Recents(chats, emptyMap(), openId = null)).single()
        assertEquals(RecentKind.Recent, group.kind)
        assertFalse(group.headed)
    }

    @Test
    fun oneKindThatIsNewsKeepsItsHeading() {
        val group = recentGroups(chatNav4Recents(listOf(chat("ask", 1.0)), statuses, openId = null)).single()
        assertEquals(RecentKind.Waiting, group.kind)
        assertTrue(group.headed)
    }

    @Test
    fun noChatsMakeNoGroups() {
        assertEquals(emptyList<RecentGroup>(), recentGroups(emptyList()))
    }
}
