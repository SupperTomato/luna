package dev.hermeskotlin.ui.chat

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.components.LocalCodeBlockAction
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.preview.PreviewChatActions
import dev.hermeskotlin.ui.voice.DictationState
import dev.hermeskotlin.ui.voice.VoiceChatState
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatScrollFoldPerformanceTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(RegisterHostActivity()).around(composeRule)

    @Test
    fun collapsedLargeReasoningBypassesMarkdownBodyUntilOpened() {
        val reasoning = buildString {
            appendLine("```kotlin")
            appendLine("val sampleCount = 36")
            appendLine("```")
            for (i in 1..36) {
                appendLine()
                appendLine("Step $i: Check the scroll position after resizing the viewport.")
            }
        }
        val preview = mutableStateOf<TranscriptPreview?>(null)
        var codeBlocksComposed = 0
        composeRule.setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(
                    LocalOpenTranscriptPreview provides { preview.value = it },
                    LocalTranscriptInlineBudget provides transcriptInlineBudget(700.dp),
                    // A measured but unplaced body still composes its code block's header.
                    LocalCodeBlockAction provides { _, _ -> SideEffect { codeBlocksComposed++ } },
                ) {
                    Box(Modifier.size(360.dp, 700.dp)) {
                        val opened = preview.value
                        if (opened == null) Reasoning(reasoning, streaming = false, messageKey = "large")
                        else opened.content()
                    }
                }
            }
        }

        composeRule.onNodeWithContentDescription("Show details", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(0, codeBlocksComposed, "Collapsed reasoning composed Markdown before the preview was opened")
        val code = composeRule.onNodeWithText("sampleCount", substring = true, useUnmergedTree = true)
        code.assertDoesNotExist()
        composeRule.onNodeWithText("Reasoning").performClick()
        code.assertIsDisplayed()
        assertTrue(preview.value != null, "Large reasoning should open in the preview rather than inline")
        assertTrue(codeBlocksComposed > 0, "The preview must compose the same code block after the tap")
    }

    @Test
    fun scrollingThroughComposerFoldZoneDoesNotRecomposeChatView() {
        val backing = (1..20).map { i ->
            if (i % 2 == 1) ChatMessage.User("u$i", "Check step $i.")
            else ChatMessage.Assistant("a$i", "Step $i is complete.\n\nThe viewport stayed in place.")
        }
        var scans = 0
        val messages = object : AbstractList<ChatMessage>() {
            override val size: Int get() = backing.size
            override fun get(index: Int): ChatMessage = backing[index]
            override fun iterator(): Iterator<ChatMessage> {
                // ChatView calls ScreenViews.calls on each composition. Ignore scans by newly visible rows.
                if (Throwable().stackTrace.any { it.methodName == "calls" && it.className == ScreenViews.Companion::class.java.name }) {
                    scans++
                }
                return backing.iterator()
            }
        }
        val state = ChatState(storedSessionId = "fold", historyLoaded = true, messages = messages)
        composeRule.setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(
                    // At default text size both versions of the composer can fit the same 48 dp minimum.
                    LocalDensity provides Density(LocalDensity.current.density, 2f),
                    LocalAppSettings provides AppSettings(showPet = false),
                ) {
                    ChatView(
                        title = "Fold test", state = state, conversationKey = "fold",
                        picker = ModelPickerState(), connected = true, attachments = emptyList(), attachmentError = null,
                        voiceChat = VoiceChatState(), dictation = DictationState(), suggestions = emptyList(), sprite = null,
                        placeholder = "Message", notice = null, actions = PreviewChatActions(),
                        onOpenSidebar = {}, onNewChat = {}, onOpenMenu = {}, onOpenModels = {}, onAttach = {},
                        onDictate = {}, onVoiceChat = {}, onOpenPets = {}, onViewImage = {}, onNotice = {},
                    )
                }
            }
        }

        val folded = composeRule.onNodeWithContentDescription("Write a message")
        folded.assertIsNotDisplayed()
        assertTrue(scans > 0, "Expected to observe ChatView's initial transcript scan")
        scans = 0
        val list = composeRule.onNode(hasScrollToIndexAction())
        fun drag(step: Float) {
            list.performTouchInput {
                down(center)
                // Cross the 160 dp fold range (480 px at xxhdpi) in small steps.
                repeat(18) {
                    moveTo(center + Offset(0f, step * (it + 1)))
                    advanceEventTime(16)
                }
                up()
            }
            composeRule.waitForIdle()
        }
        drag(35f)
        folded.assertIsDisplayed()
        drag(-35f)
        folded.assertIsNotDisplayed()
        assertEquals(0, scans, "Folding and unfolding the composer recomposed ChatView and rescanned the transcript")
    }

    private class RegisterHostActivity : TestRule {
        override fun apply(base: Statement, description: Description): Statement = object : Statement() {
            override fun evaluate() {
                val app = RuntimeEnvironment.getApplication()
                Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                    ComponentName(app.packageName, ComponentActivity::class.java.name),
                )
                base.evaluate()
            }
        }
    }
}
