package dev.hermeskotlin.ui.push5

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.push4.Push4Settings
import dev.hermeskotlin.core.push5.Push5GatewayGap
import dev.hermeskotlin.core.push5.Push5PendingReply
import dev.hermeskotlin.core.push5.Push5ReplyFailure
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.magpie.magpieSnapshot
import dev.hermeskotlin.ui.settings.Push4PageState
import dev.hermeskotlin.ui.settings.Push4SettingsView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class Push5SnapshotsTest {

    @Test
    fun theSwitchStartsOffAndTurnsOn() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings(pushAnywhere = true))
        setContent {
            HermesTheme(ColorScheme.Light) {
                Push4SettingsView(settings, { settings = it(settings) }, Push4PageState(), GATEWAY, { _, _ -> }, {}, {}, {}, { _, _ -> }, {}, phone = true)
            }
        }
        assertFalse(settings.push4.offlineReplies)
        onNodeWithText("Reply to chats while away").performScrollTo().assertIsOff().performClick()
        assertTrue(settings.push4.offlineReplies)
        // On, before the gateway answered: what to do next, not a fault.
        onNodeWithText("Connect to the gateway with this page open once", substring = true).performScrollTo()
    }

    @Test
    fun aFailedReplySaysWhyAndCanBeDismissed() = runComposeUiTest {
        var dismissed: String? = null
        setContent {
            HermesTheme(ColorScheme.Light) { Column { Push5ReplyNotesView(listOf(FAILED), onDismiss = { dismissed = it }) } }
        }
        onNodeWithText("Reply didn’t arrive").assertExists()
        onNodeWithText("The chat isn’t open on the gateway", substring = true).assertExists()
        onNodeWithText("“Can you move it to Friday?”").assertExists()
        onNodeWithContentDescription("Dismiss").performClick()
        assertEquals("r2", dismissed)
    }

    @Test
    fun snapshots() {
        for (dark in listOf(false, true)) {
            val mode = if (dark) "night" else "dawn"
            magpieSnapshot("push5-notes-$mode", heightDp = 420, dark = dark) {
                Column { Push5ReplyNotesView(listOf(WAITING, FAILED, RESTARTED), onDismiss = {}) }
            }
            magpieSnapshot("push5-notes-cover-$mode", widthDp = 340, heightDp = 350, dark = dark) {
                Column { Push5ReplyNotesView(listOf(WAITING, FAILED), onDismiss = {}) }
            }
            magpieSnapshot("push5-settings-$mode", heightDp = 3000, dark = dark) {
                Push4SettingsView(ON, {}, Push4PageState(), GATEWAY, { _, _ -> }, {}, {}, {}, { _, _ -> }, {}, phone = true, push5Gap = Push5GatewayGap.Injection)
            }
            magpieSnapshot("push5-settings-ready-$mode", heightDp = 3000, dark = dark) {
                Push4SettingsView(ON, {}, Push4PageState(), GATEWAY, { _, _ -> }, {}, {}, {}, { _, _ -> }, {}, phone = true, push5Gap = Push5GatewayGap.None)
            }
        }
    }

    private companion object {
        const val GATEWAY = "https://hermes.fixture.example"
        val ON = AppSettings(pushAnywhere = true, push4 = Push4Settings(offlineAnswers = true, offlineReplies = true))
        val WAITING = Push5PendingReply("r1", GATEWAY, "work", "ses_1", 1_800_000_000, Push5PendingReply.State.Sent, text = "Ship the fixture build tonight")
        val FAILED = Push5PendingReply("r2", GATEWAY, "work", "ses_1", 1_800_000_060, Push5PendingReply.State.Failed, Push5ReplyFailure.NotOpen, text = "Can you move it to Friday?")
        val RESTARTED = Push5PendingReply("r3", GATEWAY, "work", "ses_1", 1_800_000_120, Push5PendingReply.State.Sent)
    }
}
