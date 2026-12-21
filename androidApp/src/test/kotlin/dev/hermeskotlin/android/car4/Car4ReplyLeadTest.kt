package dev.hermeskotlin.android.car4

import android.app.Application
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import dev.hermeskotlin.android.notify.ChatNotifications
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** In the car a long reply is read result first, with the rest after it (upstream #753's lead, ReplyLead.kt). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class Car4ReplyLeadTest {
    private val context = RuntimeEnvironment.getApplication()
    private val posted = context.getSystemService(NotificationManager::class.java)
    private val notifications = ChatNotifications(context)

    @After
    fun reset() = Car4Presence.reset()

    private fun carMessage(): String = NotificationCompat.MessagingStyle
        .extractMessagingStyleFromNotification(posted.activeNotifications.single().notification)!!
        .messages.single().text.toString()

    @Test
    fun aLongReplyIsReadResultFirstInTheCar() {
        Car4Presence.projecting(true)
        val text = "Still checking the route.\n\n" + "Looking at traffic. ".repeat(20) + "\n\nLeave at nine."
        notifications.postReply("chat-1", "Trip plans", text, failed = false)

        val message = carMessage()
        assertTrue(message.startsWith("Leave at nine.\n\n"))
        assertTrue(message.contains("Still checking the route."))
        assertEquals(1, Regex("Leave at nine").findAll(message).count())
    }

    @Test
    fun aShortOrFailedReplyIsReadAsWritten() {
        Car4Presence.projecting(true)
        notifications.postReply("chat-1", "Trip plans", "Checking.\n\nLeave at nine.", failed = false)
        assertEquals("Checking.\n\nLeave at nine.", carMessage())

        val failed = "Could not reach the map.\n\n" + "details ".repeat(40) + "\n\nTry again later."
        notifications.postReply("chat-1", "Trip plans", failed, failed = true)
        assertTrue(carMessage().startsWith("Could not reach the map."))
    }
}
