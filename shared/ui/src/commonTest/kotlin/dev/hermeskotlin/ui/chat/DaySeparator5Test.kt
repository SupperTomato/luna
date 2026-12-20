package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.chat.ChatMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DaySeparator5Test {

    /** Days of 1,000 seconds, so the tests don't hang on the machine's time zone. */
    private val dayOf: (Double) -> Long = { (it / 1_000).toLong() }

    private fun user(key: String, at: Double?) = ChatMessage.User(key, "q $key", timestamp = at)
    private fun reply(key: String, at: Double?) = ChatMessage.Assistant(key, "a $key", timestamp = at)

    private fun headings(messages: List<ChatMessage>) = messages.indices.map { daySeparator5Day(messages, it, dayOf) }

    @Test
    fun aChatOfOneDayShowsNoHeading() {
        val chat = listOf(user("1", 1_100.0), reply("2", 1_200.0), user("3", 1_900.0), reply("4", null))
        assertEquals(listOf<Long?>(null, null, null, null), headings(chat))
    }

    @Test
    fun eachDayStartsWithItsHeadingOnlyAtItsFirstDatedRow() {
        val chat = listOf(
            user("1", 1_100.0), reply("2", 1_300.0),
            ChatMessage.Notice("n", "Compressed"),
            user("3", 3_050.0), reply("4", 3_400.0),
            user("5", 4_010.0), reply("6", null),
        )
        assertEquals(listOf(1L, null, null, 3L, null, 4L, null), headings(chat))
    }

    @Test
    fun undatedRowsNeverGetOneAndAnEmptyChatIsFine() {
        assertNull(daySeparator5Day(emptyList(), 0, dayOf))
        val chat = listOf(ChatMessage.Notice("n", "x"), user("1", 1_100.0), user("2", 2_100.0))
        assertEquals(listOf(null, 1L, 2L), headings(chat))
        assertNull(daySeparator5Day(listOf(user("1", -5.0), user("2", 2_100.0)), 0, dayOf))
    }
}
