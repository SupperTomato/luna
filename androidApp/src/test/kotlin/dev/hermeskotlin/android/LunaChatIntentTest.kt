package dev.hermeskotlin.android

import android.app.Application
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.core.chat.ChatLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class LunaChatIntentTest {
    @Test
    fun storedHandoffKeepsNamedLaunchAndUnspecifiedProfilesDistinct() {
        val context = RuntimeEnvironment.getApplication()
        for (profile in listOf("work", "", null)) {
            val intent = context.lunaChatIntent(ChatLink("chat", title = null, profile = profile))
            assertEquals(LunaActivity::class.java.name, intent.component?.className)
            assertEquals("chat", intent.getStringExtra(ChatNotifications.EXTRA_OPEN_SESSION))
            assertEquals(profile, intent.getStringExtra(ChatNotifications.EXTRA_OPEN_PROFILE))
        }
        val empty = context.lunaChatIntent(null)
        assertFalse(empty.hasExtra(ChatNotifications.EXTRA_OPEN_SESSION))
        assertFalse(empty.hasExtra(ChatNotifications.EXTRA_OPEN_PROFILE))
    }
}
