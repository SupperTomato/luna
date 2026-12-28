package dev.hermeskotlin.android.notify

import android.app.Application
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import dev.hermeskotlin.android.car4.Car4Presence
import dev.hermeskotlin.core.bots.Bot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class ReplyLead86Test {
    private val opening = "Still investigating. " + "work ".repeat(50)
    private val result = "All 12 tests passed."
    private val offer = "Let me know if you want me to open a PR."

    private fun String.message() = leadFirst(toPlainText(), 2_000)

    @Test
    fun aResultBeforeAClosingOfferMovesToTheFrontOnce() {
        val text = "$opening\n\n$result\n\n$offer"
        assertEquals("$result\n\n$opening\n\n$offer", text.message())
    }

    @Test
    fun anEarlierRunKeepsItsOwnIdenticalResult() {
        val firstRun = "$opening\n\n$result\n\nRerunning on another device."
        val text = "$firstRun\n\n$result\n\n$offer"
        assertEquals("$result\n\n$firstRun\n\n$offer", text.message())
    }

    @Test
    fun movingAFormattedResultLeavesTheDetailsAndQuotedWordsAlone() {
        val summary = "修复 (C++)：12/12 🎉"
        val rest = "Details: café — résumé…\n\nWould you like me to share «$summary»?"
        val text = "$opening\n\n**$summary**\n$rest"
        assertEquals("$summary\n\n$opening\n\n$rest", text.message())
    }

    @Test
    fun paddingAndWindowsLineEndingsLeaveOneParagraphBreak() {
        val text = "$opening\r\n\r\n  $result  \r\n\r\n$offer"
        assertEquals("$result\n\n$opening\r\n\r\n$offer", text.message())
    }

    @Test
    fun aReplyAlreadyLeadingWithTheResultStaysAsWritten() {
        val text = "$result\n\n$opening\n\n$result\n\n$offer"
        assertEquals(text, text.message())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class ReplyLeadMessagingStyle86Test {
    @After
    fun reset() = Car4Presence.reset()

    @Test
    fun bothTheBotAndTheCarReadTheResultOnlyOnce() {
        val context = RuntimeEnvironment.getApplication()
        val notifications = ChatNotifications(context)
        val opening = "Checking the route. " + "Looking at traffic. ".repeat(20)
        val offer = "Would you like me to set a reminder?"
        val text = "$opening\n\nLeave at nine.\n\n$offer"
        val expected = "Leave at nine.\n\n$opening\n\n$offer"
        notifications.postBotMessage(Bot("planner"), null, "bot-chat", text)
        Car4Presence.projecting(true)
        notifications.postReply("chat-1", "Trip plans", text, failed = false)

        val posted = context.getSystemService(NotificationManager::class.java)
        val messages = posted.activeNotifications.map {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it.notification)!!
                .messages.single().text.toString()
        }
        assertEquals(listOf(expected, expected), messages)
    }
}
