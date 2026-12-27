package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.TranscriptEvent
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.components.LocalCodeBlockAction
import dev.hermeskotlin.designsystem.components.LocalReplyFenceRenderers
import dev.hermeskotlin.ui.preview.PreviewChatActions
import dev.hermeskotlin.ui.replycards.rememberReplyCardsFenceRenderers
import dev.hermeskotlin.ui.voice.DictationState
import dev.hermeskotlin.ui.voice.VoiceChatState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TranscriptPreviewTest {
    @Test
    fun shortReasoningExpandsInTheChat() = runComposeUiTest {
        setContent { TranscriptPreviewFixture(true, listOf(ChatMessage.Assistant("reply", reasoning = "Short reasoning output."))) }
        onNodeWithText("Reasoning").performClick()
        onNodeWithText("Short reasoning output.").assertIsDisplayed()
        onNodeWithContentDescription("Close").assertDoesNotExist()
    }

    @Test
    fun onlyClearlyTallProseSkipsMeasurement() {
        fun skips(text: String, width: Dp = 328.dp, height: TextUnit = 19.sp, size: TextUnit = 13.5.sp) =
            obviouslyExceedsInlineBudget(text, transcriptInlineBudget(700.dp), width, height, size, Density(2f))

        val steps = (1..36).joinToString("\r\n\r\n") { "Step $it." }
        assertTrue(skips("```kotlin\r\nval count = 36\r\n```\r\n$steps", width = 0.dp))
        assertTrue(skips("layout ".repeat(400)))
        assertFalse(skips("layout ".repeat(400), width = 760.dp))
        assertFalse(skips(steps.replace("\r\n\r\n", "\r\n")))
        assertFalse(skips("Years:\n" + (1990..2025).joinToString("\n") { "$it. x" }))
        assertTrue(skips((1..36).joinToString("\n") { "$it. Check" }))
        assertFalse(skips("````markdown\n```\n$steps\n```\n````"))
        assertFalse(skips("~~~json\n${"x".repeat(4000)}\n~~~"))
        assertFalse(skips("Example:\n\n    ${"x".repeat(4000)}"))
        assertFalse(skips("[Note](https://example.org/(a)/${"part/".repeat(800)})"))
        assertFalse(skips("<details>\n$steps\n</details>"))
        assertFalse(skips("$$\n${"+ x\n".repeat(40)}$$"))
        assertFalse(skips("\\[${"x + ".repeat(3000)}y\\]"))
        assertFalse(skips(steps, height = 1.4.em))
        assertFalse(skips(steps, size = 1.em))
    }

    @Test
    fun theSameHtmlFenceFitsAsACardButNeedsAPreviewAsCode() {
        val page = buildString {
            appendLine("Page outline.\n\n```html")
            appendLine("<html><head><title>Outline</title></head><body>")
            repeat(40) { appendLine("<p>Row $it</p>") }
            appendLine("</body></html>")
            append("```")
        }
        for (cards in listOf(true, false)) runComposeUiTest {
            var previewOpened = false
            setContent {
                HermesTheme(ColorScheme.Dark) {
                    CompositionLocalProvider(
                        LocalOpenTranscriptPreview provides { previewOpened = true },
                        LocalTranscriptInlineBudget provides transcriptInlineBudget(700.dp),
                        LocalTranscriptContentWidth provides 328.dp,
                        LocalReplyFenceRenderers provides rememberReplyCardsFenceRenderers(on = cards),
                    ) {
                        Box(Modifier.size(328.dp, 700.dp)) { Reasoning(page, streaming = false) }
                    }
                }
            }
            onNodeWithText("Reasoning").performClick()
            runOnIdle { assertEquals(!cards, previewOpened) }
            if (cards) onNodeWithText("Outline").assertIsDisplayed()
        }
    }

    @Test
    fun growingReasoningStaysInlineUntilCollapsedThenReleasesItsBody() = runComposeUiTest {
        val text = mutableStateOf("```kotlin\nval count = 36\n```")
        val preview = mutableStateOf<TranscriptPreview?>(null)
        var mountedBlocks = 0
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(
                    LocalOpenTranscriptPreview provides { preview.value = it },
                    LocalTranscriptInlineBudget provides transcriptInlineBudget(700.dp),
                    LocalCodeBlockAction provides { _, _ ->
                        DisposableEffect(Unit) {
                            mountedBlocks++
                            onDispose { mountedBlocks-- }
                        }
                    },
                ) {
                    Box(Modifier.size(360.dp, 700.dp)) {
                        val opened = preview.value
                        if (opened == null) Reasoning(text.value, streaming = false, messageKey = "steps")
                        else opened.content()
                    }
                }
            }
        }
        onNodeWithText("Reasoning").performClick()
        runOnIdle { text.value += (1..36).joinToString("") { "\n\nStep $it." } }
        onNodeWithContentDescription("Collapse", useUnmergedTree = true).assertIsDisplayed()
        runOnIdle { assertEquals(1, mountedBlocks) }
        onNodeWithText("Reasoning").performClick()
        onNodeWithContentDescription("Show details", useUnmergedTree = true).assertIsDisplayed()
        runOnIdle { assertEquals(0, mountedBlocks) }
        onNodeWithText("Reasoning").performClick()
        runOnIdle {
            assertTrue(preview.value != null)
            assertEquals(1, mountedBlocks)
        }
    }

    @Test
    fun longReasoningOpensInTheDesktopRail() = runComposeUiTest {
        val pane = mutableStateOf(850.dp)
        val messages = listOf(ChatMessage.Assistant("reply", reasoning = longOutput))
        setContent { TranscriptPreviewFixture(true, messages, pane.value) }
        onNodeWithText("Reasoning").performClick()
        val divider = onNodeWithContentDescription("Details panel width")
        divider.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(410f)) }
        fun width() = divider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        assertEquals(410f, width())
        runOnIdle { pane.value = 620.dp }
        assertEquals(260f, width())
        runOnIdle { pane.value = 850.dp }
        assertEquals(410f, width())
        onNodeWithContentDescription("Close").assertIsDisplayed().performClick()
        onNodeWithText("Transcript preview fixture").assertIsDisplayed()
    }

    @Test
    fun longRoutineStaysCollapsedUntilTheDesktopPreviewOpens() = runComposeUiTest {
        val routine = ChatMessage.Event("routine", TranscriptEvent.Routine(null, longOutput, result = true))
        setContent { TranscriptPreviewFixture(true, listOf(routine)) }
        onNodeWithText("A routine ran").performClick()
        onNodeWithContentDescription("Close").assertIsDisplayed().performClick()
        onNodeWithText("A routine ran").assertIsDisplayed()
    }

    @Test
    fun gatewayFileLinksStillOpenFromTheDesktopPreview() = runComposeUiTest {
        val body = "[Open report](file:///workspace/report.md#L12)\n\n$longOutput"
        val routine = ChatMessage.Event("routine", TranscriptEvent.Routine(null, body, result = true))
        var opened: GatewayFile? = null
        setContent { TranscriptPreviewFixture(true, listOf(routine), onOpenFile = { opened = it }) }
        onNodeWithText("A routine ran").performClick()
        val reports = onAllNodesWithText("Open report", useUnmergedTree = true)
        val railLink = reports.fetchSemanticsNodes().withIndex().maxBy { it.value.boundsInRoot.left }.index
        reports[railLink].assertIsDisplayed().performMouseInput {
            click(Offset(8f, center.y))
        }
        runOnIdle { assertEquals(GatewayFile("/workspace/report.md", 12), opened) }
    }

    @Test
    fun manySystemMessagesOpenInTheDesktopRail() = runComposeUiTest {
        val events = List(18) { TranscriptEvent.Process("Process ${it + 1}", "", failed = false) }
        val system = ChatMessage.Event("system", TranscriptEvent.SystemMessages(events, "process-1"))
        setContent { TranscriptPreviewFixture(true, listOf(system)) }
        onNodeWithText("System messages", substring = true).performClick()
        onNodeWithContentDescription("Close").assertIsDisplayed().performClick()
        onNodeWithText("System messages", substring = true).assertIsDisplayed()
    }

    @Test
    fun theCutoffUsesMeasuredBodyHeightAndIncludesTheBoundary() {
        for ((bodyHeight, expectedPreview) in listOf(168.dp to false, 169.dp to true)) runComposeUiTest {
            var previewOpened = false
            setContent {
                HermesTheme(ColorScheme.Dark) {
                    CompositionLocalProvider(
                        LocalOpenTranscriptPreview provides { previewOpened = true },
                        LocalTranscriptInlineBudget provides transcriptInlineBudget(500.dp),
                    ) {
                        Box(Modifier.size(360.dp, 500.dp)) {
                            AdaptiveTranscriptDisclosure(icon = {}, label = "Measured details") {
                                Box(Modifier.size(50.dp, bodyHeight))
                            }
                        }
                    }
                }
            }
            onNodeWithText("Measured details").performClick()
            runOnIdle { kotlin.test.assertEquals(expectedPreview, previewOpened) }
        }
    }

    private val longOutput = (1..20).joinToString("\n\n") { "Detail $it. The report includes a comparison and a validation result." }
}

@Composable
private fun TranscriptPreviewFixture(
    desktop: Boolean,
    messages: List<ChatMessage>,
    width: Dp = if (desktop) 850.dp else 360.dp,
    onOpenFile: (GatewayFile) -> Unit = {},
) {
    HermesTheme(ColorScheme.Dark) {
        CompositionLocalProvider(LocalDesktopLayout provides desktop) {
            Box(Modifier.size(width, 600.dp)) {
                ChatView(
                    title = "Transcript preview fixture",
                    state = ChatState(storedSessionId = "chat", historyLoaded = true, messages = messages),
                    picker = ModelPickerState(), connected = true, attachments = emptyList(), attachmentError = null,
                    voiceChat = VoiceChatState(), dictation = DictationState(), suggestions = emptyList(), sprite = null,
                    placeholder = "Message", notice = null, actions = PreviewChatActions(), readUpTo = null, onReadLatest = null,
                    onOpenSidebar = {}, onNewChat = null, onOpenMenu = null, onOpenModels = {},
                    onAttach = {}, onDictate = {}, onVoiceChat = {}, onOpenPets = {}, onViewImage = {}, onOpenFile = onOpenFile, onNotice = {},
                )
            }
        }
    }
}
