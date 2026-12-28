package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chatextras4.ChatReplays
import dev.hermeskotlin.designsystem.HermesTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** Share replay: one key saves the format that is picked, and waits while there is nothing to save. */
@OptIn(ExperimentalTestApi::class)
class ReplaySheetTest {
    private val replay = ChatReplays.build(
        "A fixture chat", null, "fixture-model",
        listOf(ChatMessage.User("u1", "Where is the report?"), ChatMessage.Assistant("a1", "In the fixture folder.")),
    )

    @Test
    fun theFormatPickedIsTheOneThatIsSaved() = runComposeUiTest {
        val saved = mutableListOf<String>()
        setContent {
            HermesTheme(ColorScheme.Dark) {
                Column {
                    ReplaySheetView(
                        safe = true, onSafe = {}, replay = replay, card = null, notice = null,
                        onHtml = { saved += "page" }, onMarkdown = { saved += "markdown" }, onJson = { saved += "json" }, onCard = { saved += "picture" },
                    )
                }
            }
        }
        onNodeWithText("Web page").assertIsSelected()
        onNodeWithText("Save").assertIsEnabled().performClick()
        onNodeWithText("Markdown").performScrollTo().performClick()
        onNodeWithText("Web page").assertIsNotSelected()
        onNodeWithText("Save").performClick()
        runOnIdle { assertEquals(listOf("page", "markdown"), saved) }
        // The picture couldn't be drawn, so there is none to save.
        onNodeWithText("Picture card").performScrollTo().performClick()
        onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun aChatThatCouldNotBeReadHasNothingToSave() = runComposeUiTest {
        setContent {
            HermesTheme(ColorScheme.Dark) { Column { ReplaySheetView(true, {}, null, null, null, {}, {}, {}, {}) } }
        }
        onNodeWithText("Save").assertIsNotEnabled()
    }
}
