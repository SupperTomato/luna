package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the sheets round the list of chats are put together from, on the narrowest phone and up. */
@OptIn(ExperimentalTestApi::class)
class SheetPartsTest {
    @Test
    fun aChatsMenuHasItsThreeTilesOnOneLineAndDeleteUnderEverythingElse() =
        runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
            setContent {
                HermesTheme(ColorScheme.Dark) {
                    ChatActionsSheet(
                        session = SessionSummary("example", title = "Packing list"), onDismiss = {},
                        onTogglePinned = {}, onRename = {}, onToggleArchived = {}, onDelete = {},
                        onExport = {}, onCopyId = {}, onUsage = {},
                    )
                }
            }
            val tops = listOf("Pin", "Rename", "Archive").map { onNodeWithText(it).getUnclippedBoundsInRoot().top }
            assertEquals(1, tops.toSet().size, "One line of tiles: $tops")
            // Where the window is too low for all of them the rows scroll, Delete with them.
            val delete = onNodeWithText("Delete").getUnclippedBoundsInRoot().top
            for (row in listOf("Pin", "Usage and cost", "Export as Markdown", "Copy session ID")) {
                assertTrue(onNodeWithText(row).getUnclippedBoundsInRoot().bottom <= delete, "$row stands over Delete")
            }
        }

    @Test
    fun twoKeysShareALineWhereBothFitAndElseTheLitOneStandsFirst() =
        runSkikoComposeUiTest(size = Size(400f, 640f), density = Density(1f)) {
            var room by mutableStateOf(400.dp)
            setContent {
                HermesTheme(ColorScheme.Dark) {
                    Box(Modifier.width(room)) {
                        SheetKeys(quiet = { Button("Back", onClick = {}, variant = ButtonVariant.Ghost) }) {
                            Button("Use this folder", onClick = {})
                        }
                    }
                }
            }
            fun place(words: String) = onNodeWithText(words).getUnclippedBoundsInRoot()
            // From margin to margin: the lit key has what the quiet one leaves.
            assertEquals(24.dp, place("Back").left)
            assertTrue(place("Back").right < place("Use this folder").left)
            assertEquals(376.dp, place("Use this folder").right)

            room = 200.dp
            waitForIdle()
            assertTrue(place("Use this folder").bottom < place("Back").top)
            for (words in listOf("Use this folder", "Back")) {
                assertEquals(24.dp, place(words).left, words)
                assertEquals(176.dp, place(words).right, words)
            }
        }

    @Test
    fun aRowThatCanBePickedSaysWhetherItIs() = runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
        var picked by mutableStateOf(false)
        setContent {
            HermesTheme(ColorScheme.Dark) {
                PlaceRow("Coder", path = null, onClick = { picked = !picked }, picked = picked) {}
            }
        }
        onNodeWithText("Coder").assertIsOff().performClick()
        onNodeWithText("Coder").assertIsOn()
    }
}
