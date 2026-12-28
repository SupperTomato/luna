package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.SendCheck
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.preview.PreviewChatActions
import dev.hermeskotlin.ui.voice.DictationState
import dev.hermeskotlin.ui.voice.VoiceChatState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class ComparisonChat85Test {
    @Test
    fun compareFromMoreWorksOfflineAndDoesNotSurviveAnOwnerSwitch() {
        for (scheme in listOf(ColorScheme.Light, ColorScheme.Dark)) runDesktopComposeUiTest(width = 360, height = 640) {
            val actions = PreviewChatActions("Unsent draft")
            var owner by mutableStateOf(Triple("gateway", "one", "chat"))
            val state = ChatState(
                storedSessionId = "chat", historyLoaded = true, savedCopyAt = 1,
                messages = listOf(
                    ChatMessage.User("row-1", "First version", sentText = "Not shown"),
                    ChatMessage.User("row-2", "Hidden follow-up", hidden = true),
                    ChatMessage.Assistant("row-3", "Second version", reasoning = "Private reasoning"),
                ),
            )
            setContent { OfflineChat(scheme, state, owner, actions) }
            onNodeWithContentDescription("More").performClick()
            onNodeWithText("Compare messages").assertIsDisplayed().performClick()
            // The transcript behind the sheet still measures the collapsed reasoning text.
            val inSheet = hasAnyAncestor(hasAnyDescendant(hasText("Compare messages")))
            onNode(hasText("Second version") and inSheet).assertIsDisplayed()
            onNodeWithText("Hidden follow-up", substring = true).assertDoesNotExist()
            onNodeWithText("Not shown", substring = true).assertDoesNotExist()
            onNode(hasText("Private reasoning", substring = true) and inSheet).assertDoesNotExist()
            onNodeWithText("You, message 1").performClick()
            onNodeWithText("− First version").assertIsDisplayed()
            onNodeWithText("+ Second version").assertIsDisplayed()
            runOnIdle {
                assertEquals("Unsent draft", actions.composer.text.toString())
                owner = Triple("gateway", "two", "chat")
            }
            onNodeWithText("+ Second version").assertDoesNotExist()
            onNodeWithText("Compare messages").assertDoesNotExist()
        }
    }

    @Test
    fun promptMenuSkipsNonTextAndHandlesAChangedTranscript() = runDesktopComposeUiTest(width = 360, height = 640) {
        val actions = PreviewChatActions()
        val prompt = ChatMessage.User("row-1", "Original")
        var state by mutableStateOf(ChatState(
            storedSessionId = "chat", historyLoaded = true, savedCopyAt = 1,
            messages = listOf(prompt, ChatMessage.User("image", "[Image attached: /report.png]")),
        ))
        setContent { OfflineChat(ColorScheme.Light, state, Triple("gateway", "one", "chat"), actions) }
        onNodeWithText("Original").performMouseInput { rightClick(center) }
        onNodeWithText("Compare messages").performClick()
        onNodeWithText("No other text message is loaded.").assertIsDisplayed()
        runOnIdle { state = state.copy(messages = listOf(prompt, ChatMessage.Assistant("row-3", "Original"))) }
        onNodeWithText("Reply, message 2").performClick()
        onNodeWithText("The text is identical.").assertIsDisplayed()
        runOnIdle { state = state.copy(messages = listOf(prompt)) }
        onNodeWithText("This message is no longer available.").assertIsDisplayed()
        onNodeWithText("Back").performClick()
        onNodeWithText("No other text message is loaded.").assertIsDisplayed()
        onNodeWithText("Close").performClick()
        onNodeWithText("Compare messages").assertDoesNotExist()
    }

    @Test
    fun comparisonNeverFallsBackToPrivateOrUnsettledContent() {
        val prompt = ChatMessage.User("u", "<memory-context>private</memory-context>\n<luna-computer>linked</luna-computer>\nAsk", sentText = "wire")
        assertEquals("Ask", prompt.comparisonText())
        assertNull(prompt.copy(pending = true).comparisonText())
        assertNull(prompt.copy(hidden = true).comparisonText())
        assertNull(prompt.copy(queued = true).comparisonText())
        assertNull(prompt.copy(check = SendCheck.Unknown).comparisonText())
        assertNull(prompt.copy(text = "[Image attached: /report.png]").comparisonText())
        val reply = ChatMessage.Assistant("a", "Answer\nMEDIA:/report.png\n::blocks{id=\"7f3a09bc\"}", reasoning = "thoughts")
        assertEquals("Answer", reply.comparisonText())
        assertNull(reply.copy(streaming = true).comparisonText())
        assertNull(reply.copy(silentBackground = true).comparisonText())
        assertNull(reply.copy(text = "NO_REPLY").comparisonText())
        assertNull(reply.copy(text = "MEDIA:/report.png").comparisonText())
        assertNull(reply.copy(text = "").comparisonText())
        assertNull(ChatMessage.Notice("n", "notice").comparisonText())
    }

    @Composable
    private fun OfflineChat(scheme: ColorScheme, state: ChatState, owner: Triple<String, String, String>, actions: PreviewChatActions) {
        HermesTheme(scheme) {
            CompositionLocalProvider(LocalDesktopLayout provides false) {
                ChatView(
                    title = "Conversation", state = state, conversationKey = owner, picker = ModelPickerState(), connected = false,
                    attachments = emptyList(), attachmentError = null, voiceChat = VoiceChatState(),
                    dictation = DictationState(), suggestions = emptyList(), sprite = null,
                    placeholder = "Message", notice = null, actions = actions,
                    onOpenSidebar = {}, onNewChat = null, onOpenMenu = null, onOpenModels = {},
                    onAttach = {}, onDictate = {}, onVoiceChat = {}, onOpenPets = {}, onViewImage = {}, onNotice = {},
                )
            }
        }
    }
}
