package dev.hermeskotlin.android.widget

import android.app.Application
import android.view.View
import android.widget.FrameLayout
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.core.chat.AppLink
import dev.hermeskotlin.core.chat.ChatLinks
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.widgets4.Widgets4Snapshot
import dev.hermeskotlin.core.widgets4.widgets4Chats
import dev.hermeskotlin.core.widgets4.widgets4Now
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class WidgetRowIntent85Test {
    private val context = RuntimeEnvironment.getApplication()
    private val home = "https://home.test"
    private val other = "https://other.test"
    private val notices = ChatNotifications(context, currentGateway = { other })

    private fun chats(gateway: String?) = widgets4Chats(
        listOf(SessionSummary("a/b")), setOf("a/b"), 1.0, 1, chatScope = gateway?.let { notices.conversationScope(it) },
    )

    private fun row(snapshot: Widgets4Snapshot): View {
        val saved = assertNotNull(Widgets4Snapshot.decode(snapshot.encode()))
        val views = Widgets4.views(context, saved.kind, saved, stale = true, locked = false)
        return views.apply(context, FrameLayout(context)).findViewById(R.id.w4_row1)
    }

    @Test
    fun aRowStillDisplayedByTheLauncherKeepsItsOriginalGatewayAndLaunchProfile() {
        for (now in listOf(false, true)) {
            fun widget(owner: String) = if (now) widgets4Now(chats(owner), null, null, 1) else chats(owner)
            val before = row(widget(home))
            row(widget(other))
            before.performClick()
            val tap = shadowOf(context).nextStartedActivity
            assertTrue(notices.owns(tap, home))
            assertFalse(notices.owns(tap))
            val links = ChatLinks()
            links.follow(assertNotNull(AppLink.parse(assertNotNull(tap.dataString))))
            assertEquals("a/b", links.pending.value?.storedSessionId)
            assertEquals("", links.pending.value?.profile)
        }
    }

    @Test
    fun aSnapshotWithoutAGatewayCannotOpenAChatOnAnotherOne() {
        row(chats(null)).performClick()
        val tap = shadowOf(context).nextStartedActivity
        assertNull(tap.data)
        assertFalse(tap.hasExtra(ChatNotifications.EXTRA_OPEN_SESSION))
    }
}
