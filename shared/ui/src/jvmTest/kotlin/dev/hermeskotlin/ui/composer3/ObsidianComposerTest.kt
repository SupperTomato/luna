package dev.hermeskotlin.ui.composer3

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.composer3.Composer3Mode
import dev.hermeskotlin.core.composer3.Composer3SavedPrompt
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.preview.PreviewChatActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The composer's sheets: grouped under headings, and with their actions in reach in a short or narrow window. */
@OptIn(ExperimentalTestApi::class)
class ObsidianComposerTest {

    private val settings = SettingsStore(InMemoryKeyValueStore(), CoroutineScope(Dispatchers.Unconfined))

    private fun chat(actions: PreviewChatActions = PreviewChatActions()) = Composer3Chat(
        GatewayUrl.parse("https://hermes.example"), profile = null, botName = null, actions = actions, settings = settings,
        jobs = null, drafts = null, links = null, sessionsApi = null, scope = CoroutineScope(Dispatchers.Unconfined),
    )

    private val saved get() = settings.settings.value!!.composer3

    @Composable
    private fun Sheets(chat: Composer3Chat, over: @Composable () -> Unit = {}) {
        val app by settings.settings.collectAsState()
        HermesTheme(ColorScheme.Dark) {
            CompositionLocalProvider(LocalComposer3Chat provides chat, LocalAppSettings provides (app ?: AppSettings())) {
                Column {
                    over()
                    Composer3Sheets(chat)
                }
            }
        }
    }

    @Test
    fun aShortWindowOrALargeFontLetsASheetsTitleScrollWithItsList() {
        assertFalse(composer3ShortWindow(760.dp, fontScale = 1f), "a phone")
        assertFalse(composer3ShortWindow(760.dp, fontScale = 1.3f), "a phone at a larger font")
        assertTrue(composer3ShortWindow(350.dp, fontScale = 1f), "the cover screen")
        assertTrue(composer3ShortWindow(760.dp, fontScale = 2f), "a phone at the largest font")
        assertFalse(composer3ShortWindow(0.dp, fontScale = 1f), "not measured yet")
    }

    @Test
    fun anOutlinesHeadingsHangUnderTheirPromptAndStopSteppingIn() {
        assertEquals(0.dp, composer3OutlineIndent(0))
        assertTrue(composer3OutlineIndent(1) > 0.dp)
        assertEquals(listOf(12.dp, 12.dp, 12.dp, 0.dp, 0.dp), (1..5).map { composer3OutlineIndent(it + 1) - composer3OutlineIndent(it) })
    }

    @Test
    fun theToolsAreGroupedAndSchedulingShowsOnlyWithJobs() = runComposeUiTest {
        val chat = chat(PreviewChatActions(text = "Check the backups"))
        chat.toolsOpen = true
        setContent { Sheets(chat) }
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        onNodeWithText("Mode for this chat").assert(heading).assertIsDisplayed()
        onNodeWithText("Prompts").assert(heading).assertIsDisplayed()
        onNodeWithText("Save what’s typed as a prompt").assertIsDisplayed()
        // No jobs to make here, so no heading over nothing.
        onNodeWithText("Scheduled").assertDoesNotExist()
        onNodeWithText("Saved prompts").performClick()
        runOnIdle {
            assertFalse(chat.toolsOpen)
            assertTrue(chat.promptsOpen)
        }
    }

    @Test
    fun aShortNarrowWindowKeepsThePromptsActionsInReach() = runSkikoComposeUiTest(size = Size(320f, 420f)) {
        val chat = chat()
        chat.promptsOpen = true
        setContent { Sheets(chat) }
        onNodeWithText("New prompt").assertIsDisplayed()
        onNodeWithText("Edit").assertIsDisplayed()
        onNodeWithText("Bring back the ready-made prompts").performScrollTo().assertIsDisplayed()
        onNodeWithText("New prompt").assertIsDisplayed()
    }

    @Test
    fun onAPhoneTheTitleStaysWhileThePromptsScroll() = runSkikoComposeUiTest(size = Size(360f, 760f)) {
        val chat = chat()
        chat.promptsOpen = true
        setContent { Sheets(chat) }
        onNodeWithText("Bring back the ready-made prompts").performScrollTo().assertIsDisplayed()
        onNodeWithText("Saved prompts").assertIsDisplayed()
        onNodeWithText("New prompt").assertIsDisplayed()
    }

    @Test
    fun reorderingTurnsOffTheMovesThatGoNowhere() = runComposeUiTest {
        val chat = chat()
        chat.promptsOpen = true
        setContent { Sheets(chat) }
        onNodeWithText("Edit").performClick()
        onAllNodesWithContentDescription("Move up").onFirst().assertIsNotEnabled()
        onAllNodesWithContentDescription("Move up")[1].assertIsEnabled()
        onAllNodesWithContentDescription("Move down").onLast().assertIsNotEnabled()
        onAllNodesWithContentDescription("Move down").onFirst().performClick()
        runOnIdle { assertEquals(listOf("Next actions", "Summarize"), saved.savedPrompts.take(2).map { it.label }) }
        onNodeWithText("Done").performClick()
        onAllNodesWithContentDescription("Move up").assertCountEquals(0)
        onNodeWithText("New prompt").assertIsDisplayed()
    }

    @Test
    fun aPromptTappedAgainAsItsSheetGoesIsUsedOnce() = runComposeUiTest {
        val actions = PreviewChatActions()
        val chat = chat(actions)
        chat.promptsOpen = true
        setContent { Sheets(chat) }
        val tap = onNodeWithText("Summarize").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        runOnIdle {
            tap()
            tap()
        }
        runOnIdle {
            assertFalse(chat.promptsOpen)
            assertEquals(saved.savedPrompts.first().text, actions.composer.text.toString())
        }
    }

    @Test
    fun whatWasTypedInAPromptAndLeftIsGoneTheNextTime() = runComposeUiTest {
        val chat = chat()
        val prompt = saved.savedPrompts.first()
        chat.promptEdit.editing = prompt
        setContent { Sheets(chat) }
        val words = hasSetTextAction() and hasText(prompt.text)
        onNode(words).performTextReplacement("Half a thought")
        onNode(words).assertDoesNotExist()
        onNodeWithText("Cancel").performClick()
        runOnIdle { chat.promptEdit.editing = prompt }
        onNode(words).assertExists()
    }

    @Test
    fun aLongPromptInAShortWindowLeavesSaveInReach() = runSkikoComposeUiTest(size = Size(360f, 420f)) {
        val chat = chat()
        chat.promptEdit.editing = Composer3SavedPrompt("mine", "Mine", List(12) { "line $it" }.joinToString("\n"))
        setContent { Sheets(chat) }
        onNodeWithText("Cancel").assertIsDisplayed()
        // A new prompt has nothing to delete yet.
        onNodeWithText("Delete").assertDoesNotExist()
        onNodeWithText("Show on a new chat").performScrollTo().assertIsOff().performClick()
        onNodeWithText("Show on a new chat").assertIsOn()
        onNodeWithText("Save").assertIsDisplayed().performClick()
        runOnIdle {
            assertEquals("mine", saved.savedPrompts.last().id)
            assertTrue(saved.savedPrompts.last().pinned)
            assertNull(chat.promptEdit.editing)
        }
    }

    @Test
    fun aSavedPromptIsDeletedFromItsOwnRow() = runSkikoComposeUiTest(size = Size(360f, 420f)) {
        val chat = chat()
        chat.promptEdit.editing = saved.savedPrompts.first()
        setContent { Sheets(chat) }
        onNodeWithText("Delete").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        runOnIdle {
            assertTrue(saved.savedPrompts.none { it.label == "Summarize" })
            assertNull(chat.promptEdit.editing)
        }
    }

    @Test
    fun theChatsTextSizeIsUpFrontAndResetStaysInReach() = runSkikoComposeUiTest(size = Size(360f, 760f)) {
        val chat = chat()
        chat.displayOpen = true
        setContent { Sheets(chat) }
        onNodeWithText("Text size").assertIsDisplayed()
        onNodeWithText("Reset to defaults").assertIsDisplayed().assertIsNotEnabled()
        onNodeWithContentDescription("Larger text").performClick()
        runOnIdle { assertEquals(1.15f, saved.displayOverrides.values.single().textScale) }
        onNodeWithText("Reset to defaults").assertIsEnabled().performClick()
        runOnIdle { assertTrue(saved.displayOverrides.isEmpty()) }
    }

    @Test
    fun theModeOverTheFieldGoesBackToAgent() = runComposeUiTest {
        val actions = PreviewChatActions()
        val chat = chat(actions)
        chat.setMode(Composer3Mode.Plan)
        setContent { Sheets(chat) { Composer3AboveField(actions, emptyChat = true) } }
        onNodeWithText("Plan mode").assertIsDisplayed()
        onNodeWithContentDescription("Back to Agent mode").assertHeightIsAtLeast(48.dp).performClick()
        runOnIdle { assertTrue(saved.modes.isEmpty()) }
        onNodeWithText("Plan mode").assertDoesNotExist()
    }

    @Test
    fun anOutlinesRowsAreAThumbTall() = runComposeUiTest {
        val chat = chat()
        chat.messages = listOf(ChatMessage.User("u1", "plan the move"), ChatMessage.Assistant("a1", "## Steps\none\n### Boxes\ntwo"))
        chat.outlineOpen = true
        setContent { Sheets(chat) }
        onNodeWithText("plan the move").assertHeightIsAtLeast(48.dp)
        onNodeWithText("Boxes").assertHeightIsAtLeast(44.dp).performClick()
        runOnIdle { assertFalse(chat.outlineOpen) }
    }

    @Test
    fun forwardingListsBotsUnderTheirHeadingAndReviewsBeforeItGoes() = runComposeUiTest {
        val chat = chat()
        chat.forwarding = ChatMessage.Assistant("a1", "The words to pass on")
        setContent {
            CompositionLocalProvider(LocalBotFaces provides BotFaces(listOf(Bot("nova", displayName = "Nova")))) { Sheets(chat) }
        }
        onNodeWithText("Bots").assertIsDisplayed()
        // Its face and name on screen; said in full, as the heading isn't read with each row.
        onNodeWithContentDescription("Bot: Nova").performClick()
        onNodeWithText("Forward to Nova").assertIsDisplayed()
        onNodeWithText("The words to pass on", substring = true).assertIsDisplayed()
        onNodeWithText("Back").performClick()
        onNodeWithText("Bots").assertIsDisplayed()
        runOnIdle { assertTrue(chat.forwarding != null) }
    }
}
