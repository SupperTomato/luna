package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.chat.DocumentOrigin
import dev.hermeskotlin.core.chat.LibraryContents
import dev.hermeskotlin.core.chat.LibraryItem
import dev.hermeskotlin.core.chat.SessionDocument
import dev.hermeskotlin.core.files4.ChatFiles4History
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.PureBlack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The chat's Files page on a narrow phone: which chat a file came from, and looking further back for more. */
@OptIn(ExperimentalTestApi::class)
class ObsidianChatFilesTest {
    @Test
    fun theLibraryKeepsItsOrderUnderEachChat() {
        val chats = libraryByChat(ITEMS)
        assertEquals(listOf("s1" to "Garden plan", "s2" to "Trip to the coast"), chats.map { it.sessionId to it.title })
        assertEquals(ITEMS, chats.flatMap { it.items })
        assertEquals(emptyList(), libraryByChat(emptyList()))
    }

    @Test
    fun twoChatsWithTheSameTitleStayApart() {
        val chats = libraryByChat(listOf(item("s1", "Notes", "/srv/a.md"), item("s2", "Notes", "/srv/b.md")))
        assertEquals(listOf("s1", "s2"), chats.map { it.sessionId })
    }

    @Test
    fun aChatIsHeadedOnceAndOpensApartFromItsFiles() = runDesktopComposeUiTest(width = 360, height = 640) {
        val opened = mutableListOf<String>()
        setContent {
            HermesTheme(PureBlack) {
                LibraryList(
                    LibraryContents(ITEMS, chatsRead = 2, chatsSkipped = 0),
                    onOpen = { opened += it.path },
                    onOpenLink = { opened += it },
                    onOpenChat = { id, title -> opened += "$id $title" },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        onNode(isHeading() and hasContentDescription("Garden plan, 2")).assertIsDisplayed()
        onNode(isHeading() and hasContentDescription("Trip to the coast, 1")).assertIsDisplayed()
        onNodeWithContentDescription("Open the chat “Garden plan”").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText("beds.pdf").performClick()
        onNodeWithText("example.com/tides").performClick()
        assertEquals(listOf("s1 Garden plan", "/srv/notes/beds.pdf", "https://www.example.com/tides"), opened)
    }

    @Test
    fun aLongChatTitleLeavesItsButtonOnScreen() = runDesktopComposeUiTest(width = 320, height = 480) {
        val title = "Everything we worked out about the greenhouse, the pond and the back fence"
        setContent {
            HermesTheme(PureBlack) {
                LibraryList(
                    LibraryContents(listOf(item("s1", title, "/srv/notes/fence.md")), chatsRead = 1, chatsSkipped = 0),
                    onOpen = {}, onOpenLink = {}, onOpenChat = { _, _ -> }, modifier = Modifier.fillMaxSize(),
                )
            }
        }
        val heading = onNodeWithContentDescription("$title, 1").getUnclippedBoundsInRoot()
        val button = onNodeWithContentDescription("Open the chat “$title”").getUnclippedBoundsInRoot()
        assertTrue(heading.right <= button.left && button.right <= 320.dp, "The title $heading must end before its button $button")
    }

    @Test
    fun aChatWithNoFilesYetCanStillLookFurtherBack() = runDesktopComposeUiTest(width = 360, height = 640) {
        var reads = 0
        setContent {
            HermesTheme(PureBlack) {
                val scope = rememberCoroutineScope()
                val older = remember {
                    ChatFiles4OlderState(
                        ChatFiles4History(cwd = null) { _, _ ->
                            reads++
                            emptyList()
                        },
                        scope,
                    )
                }
                ThisChatFiles(emptyList(), cwd = null, onOpen = {}, modifier = Modifier.fillMaxSize(), older = older)
            }
        }
        onNodeWithText("No files yet").assertIsDisplayed()
        assertEquals(0, reads, "Nothing is read before the tap")
        onNodeWithText("Look further back").assertIsDisplayed().assertHeightIsAtLeast(44.dp).performClick()
        waitForIdle()
        assertEquals(1, reads)
        onNodeWithText("That’s every file in this chat.").assertIsDisplayed()
    }

    private companion object {
        fun item(session: String, title: String, path: String) = LibraryItem(
            session, title, at = null,
            document = SessionDocument(path.substringAfterLast('/'), DocumentOrigin.Produced, isImage = false, file = GatewayFile(path)),
        )

        val ITEMS = listOf(
            item("s1", "Garden plan", "/srv/notes/beds.pdf"),
            LibraryItem("s1", "Garden plan", at = null, link = "https://www.example.com/tides"),
            item("s2", "Trip to the coast", "/srv/notes/packing.csv"),
        )
    }
}
