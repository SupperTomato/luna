package dev.hermeskotlin.ui.bots

import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.bots.BotProblem
import dev.hermeskotlin.core.bots.BotTrouble
import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.cron.CronJob
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a bot's small moon says of it, and how the page's quiet line counts them. */
class BotNowTest {
    private val bot = Bot("writer")

    @Test
    fun whatNeedsTheUserIsMarkedBeforeWhatWorks() {
        assertEquals(FaceMark.Active, BotNow(bot, working = true).mark)
        assertEquals(FaceMark.Active, BotNow(bot, thinking = true).mark)
        assertEquals(FaceMark.Attention, BotNow(bot, thinking = true, waiting = Waiting.Approval).mark)
        assertEquals(FaceMark.Attention, BotNow(bot, working = true, trouble = BotTrouble(BotProblem.Quota, "402", BotTrouble.Source.Turn)).mark)
        assertEquals(FaceMark.Attention, BotNow(bot, failingRoutine = CronJob(id = "digest")).mark)
    }

    @Test
    fun aBotAtRestHasNoMarkWithNewsOrWithout() {
        assertNull(BotNow(bot).mark)
        assertNull(BotNow(bot, selected = true, unread = true, opening = true, hidden = true).mark)
    }

    @Test
    fun everyBotIsCountedOnce() {
        assertEquals(BotTally(waiting = 1, working = 1, resting = 2), botTally(listOf(null, FaceMark.Attention, FaceMark.Active, null)))
        assertEquals(BotTally(0, 0, 0), botTally(emptyList()))
    }
}
