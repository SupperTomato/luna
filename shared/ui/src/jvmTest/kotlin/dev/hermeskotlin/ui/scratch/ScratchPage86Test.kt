package dev.hermeskotlin.ui.scratch

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.auth.AuthUser
import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.scratch.*
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.hermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ScratchPage86Test {
    private class Copies : ScratchStorage {
        var local = ScratchDraft()
        var requests = 0
        override suspend fun local(chat: ScratchChat) = local
        override suspend fun write(chat: ScratchChat, before: ScratchDraft, after: ScratchDraft): Boolean {
            assertEquals(local, before)
            local = after
            return true
        }
        override suspend fun check(chat: ScratchChat): ScratchReply {
            requests++
            return ScratchCopy("Another draft", "initial")
        }
        override suspend fun save(chat: ScratchChat, text: String, revision: String): ScratchReply {
            assertEquals("initial", revision)
            requests++
            return ScratchCopy("Changed again", "changed", conflict = true)
        }
        override suspend fun delete(chat: ScratchChat, revision: String): ScratchReply {
            assertEquals("changed", revision)
            requests++
            return ScratchCopy(null, "deleted")
        }
    }

    /** The page of a chat's note kept in [notes], as the app opens it. */
    private fun ComposeUiTest.show(notes: Copies, scheme: ColorScheme) {
        val chat = checkNotNull(ScratchChat.bind(GatewayUrl.parse("https://gateway.example"),
            AuthUser(userId = "a", provider = "stub"), "default", "s", SignInGate.epochs.value, false))
        setContent {
            hermesTheme(AccentPalette.Moonlight)(scheme) {
                val scope = rememberCoroutineScope()
                val editor = remember { ScratchEditor(scope, notes, chat) { true } }
                LaunchedEffect(editor) { editor.open() }
                ScratchPage(editor, chat.gateway.host, chat.profile, {})
            }
        }
        waitForIdle()
    }

    @Test
    fun anEmptyNoteIsOnlyTheLineOneWritesOn() = runSkikoComposeUiTest(size = Size(360f, 640f)) {
        val notes = Copies()
        show(notes, ColorScheme.Dark)
        onNodeWithText("Write it down").assertIsDisplayed()
        // There may be a copy to fetch all the same: its key is in the head.
        onNodeWithContentDescription("Check gateway").assertIsDisplayed()
        onNodeWithText("Check gateway").assertDoesNotExist()
        onNodeWithText("Gateway copy").assertDoesNotExist()

        onNode(hasSetTextAction()).performTextInput("Draft on device")
        waitForIdle()
        onNodeWithText("Write it down").assertDoesNotExist()
        onNodeWithContentDescription("Check gateway").assertDoesNotExist()
        onNodeWithText("Gateway copy").assertExists()
        onNodeWithText("Check gateway").assertExists()
        assertEquals(0, notes.requests)
    }

    @Test
    fun narrowEditorAndShortWindowKeepBothCopiesAndConfirmBeforeTransfer() {
        for (size in listOf(Size(360f, 640f), Size(640f, 360f))) {
            for (scheme in listOf(ColorScheme.Light, ColorScheme.Dark)) runSkikoComposeUiTest(size = size) {
                val notes = Copies()
                show(notes, scheme)
                fun tap(label: String) {
                    onNodeWithText(label).performScrollTo().assertIsDisplayed().performClick()
                    waitForIdle()
                }
                onNode(hasSetTextAction()).performScrollTo().performTextInput("Draft on device")
                waitForIdle()
                assertEquals("Draft on device", notes.local.text)
                assertEquals(0, notes.requests)
                onNodeWithText("Upload my note").assertDoesNotExist()
                tap("Check gateway")
                onNodeWithText("Another draft").assertExists()
                tap("Upload my note")
                tap("Cancel")
                assertEquals(1, notes.requests)
                tap("Upload my note")
                tap("Upload my note")
                assertEquals("Draft on device", notes.local.text)
                onNodeWithText("Changed again").assertExists()
                tap("Use gateway copy")
                tap("Use gateway copy")
                assertEquals("Changed again", notes.local.text)
                tap("Delete gateway copy")
                tap("Delete gateway copy")
                assertEquals(3, notes.requests)
                assertEquals("Changed again", notes.local.text)
                tap("Delete on this device")
                tap("Delete on this device")
                assertEquals("", notes.local.text)
            }
        }
    }
}
