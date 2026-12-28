package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.sessions.RowMenuItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class LiveComparisonUi86Test {
    @Test fun bothPicksTheCostAndTheSeparateResultsAreReachableAtPhoneWidth() {
        for (scheme in listOf(ColorScheme.Light, ColorScheme.Dark)) {
            val testScope = TestScope()
            val f = ComparisonFixture(testScope, authority = false)
            val start = testScope.launch { f.start() }
            try {
                runDesktopComposeUiTest(width = 360, height = 640) {
                    waitUntil(timeoutMillis = 5_000) {
                        testScope.runCurrent()
                        start.isCompleted
                    }
                    setContent {
                        HermesTheme(scheme) {
                            CompositionLocalProvider(LocalDesktopLayout provides false) {
                                f.host.panel?.let { LiveComparisonDialog(it, f.host::close) }
                            }
                        }
                    }
                    onNodeWithText("Review").assertIsNotEnabled()
                    onNodeWithText("Choose model A").performScrollTo().performClick()
                    val model = displayModelName("studio/small")
                    onAllNodesWithText("one")[0].performClick()
                    onNodeWithText(model).performClick()
                    onNodeWithText("Choose model B").performScrollTo().performClick()
                    onAllNodesWithText("two")[0].performClick()
                    onNodeWithText(model).performClick()
                    val review = onNodeWithText("Review").getUnclippedBoundsInRoot()
                    onNodeWithText("Review").performClick()
                    onNodeWithText("extra charges", substring = true).performScrollTo().assertIsDisplayed()
                    onNodeWithText("one/studio/small").performScrollTo().assertIsDisplayed()
                    onNodeWithText("two/studio/small").performScrollTo().assertIsDisplayed()
                    // A second tap where Review was falls on the way back, not on the key that costs money.
                    assertTrue(onNodeWithText("Send").getUnclippedBoundsInRoot().bottom <= review.top + 1.dp)
                    onNodeWithText("Back").performClick()
                    assertTrue(f.socket.calls("prompt.submit").isEmpty())
                    onNodeWithText("Review").performClick()
                    onNodeWithText("Send").performClick()
                    runOnIdle {
                        f.scope.runCurrent()
                        f.socket.event("h2", """{"status":"error","error":"not for display"}""")
                        f.socket.event("h1", """{"status":"complete","text":"One reply","usage":{"model":"actual"}}""")
                        f.scope.runCurrent()
                    }
                    onNodeWithText("Reported model: actual").performScrollTo().assertIsDisplayed()
                    onNodeWithText("One reply").performScrollTo().assertIsDisplayed()
                    onNodeWithText("not for display", substring = true).assertDoesNotExist()
                    onNodeWithText("Retry").performScrollTo().performClick()
                    onNodeWithText("one new request to this model", substring = true).performScrollTo().assertIsDisplayed()
                    onNodeWithText("Back").performClick()
                    onNodeWithText("Close").performClick()
                    onNodeWithText("One reply").assertDoesNotExist()
                    assertEquals(2, f.socket.calls("prompt.submit").size)
                }
            } finally {
                f.stop()
                testScope.backgroundScope.cancel()
                testScope.cancel()
            }
        }
    }

    @Test fun bothEntryPointsScrollOnShortPhonesAndUseOnlyVisibleText() {
        val picker = object : AttachmentPicker {
            override val canRecordVideo = true
            override val canScanDocument = true
            override fun pickPhotos() = error("No attachment")
            override fun takePhoto() = error("No camera")
            override fun pickFiles() = error("No file")
        }
        for (fromDraft in listOf(true, false)) runDesktopComposeUiTest(width = 640, height = 300) {
            val draft = TextFieldState("Unsent draft")
            val prompt = ChatMessage.User("u", "<memory-context>private</memory-context>\nVisible", sentText = "hidden")
            var copied: String? = null
            val open: (String) -> Unit = { copied = it }
            setContent {
                HermesTheme(ColorScheme.Dark) {
                    CompositionLocalProvider(LocalDesktopLayout provides false, LocalLiveComparison provides open) {
                        if (fromDraft) {
                            AttachSheet(visible = true, onDismiss = {}, picker = picker,
                                more = comparisonTools(open) { draft.text.toString() })
                        } else {
                            val item = checkNotNull(liveComparisonItem(prompt))
                            check(liveComparisonItem(prompt.copy(hidden = true)) == null)
                            check(liveComparisonItem(prompt.copy(pending = true)) == null)
                            LunaPromptActions({}, List(7) { RowMenuItem("Item $it", item.icon) {} } + item)
                        }
                    }
                }
            }
            onNodeWithText("Compare two models").performScrollTo().assertIsDisplayed().performClick()
            runOnIdle {
                assertEquals(if (fromDraft) "Unsent draft" else "Visible", copied)
                assertEquals("Unsent draft", draft.text.toString())
            }
        }
    }
}
