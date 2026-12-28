package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.Bookmark
import dev.hermeskotlin.designsystem.icons.Code
import dev.hermeskotlin.designsystem.icons.FileDown
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Forward
import dev.hermeskotlin.designsystem.icons.GitBranch
import dev.hermeskotlin.designsystem.icons.GitCompare
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.MessageSquareReply
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.Plug
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.SmilePlus
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.Volume2
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.ReplyReaction
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.sessions.RowMenuItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A reply's More menu: its commands in named groups once there are many, every one still there and in reach. */
@OptIn(ExperimentalTestApi::class)
class ObsidianReplyMenuTest {
    private var ran = ""

    private fun item(label: String, icon: ImageVector) = RowMenuItem(label, icon) { ran = label }

    /** In the order the chat hands them over, which mixes what they're for. */
    private fun many() = listOf(
        item("Reply", Glyphs.MessageSquareReply),
        item("Compare messages", Glyphs.GitCompare),
        item("Comment", Glyphs.MessageSquare),
        item("Branch from here", Glyphs.GitBranch),
        item("Regenerate", Glyphs.RefreshCw),
        item("Read aloud", Glyphs.Volume2),
        item("Save message", Glyphs.Bookmark),
        item("Pin in chat", Glyphs.Pin),
        item("Save as PDF", Glyphs.FileDown),
        item("Save as Word", Glyphs.FileText),
        item("Open in canvas", Glyphs.SquarePen),
        item("Code blocks (2)", Glyphs.Code),
        item("Forward…", Glyphs.Forward),
        item("Remind me about this", Glyphs.AlarmClock),
        item("Add reaction…", Glyphs.SmilePlus),
        item("Something new", Glyphs.Plug),
    )

    @Test
    fun everyCommandLandsInOneGroupInTheOrderItCame() {
        val groups = replyMenuGroups(many())
        assertEquals(many().map { it.label }.toSet(), groups.flatMap { it.second }.map { it.label }.toSet())
        assertEquals(many().size, groups.sumOf { it.second.size })
        assertEquals(
            listOf(
                ReplyMenuGroup.React to listOf("Add reaction…"),
                ReplyMenuGroup.Respond to listOf("Reply", "Comment", "Branch from here", "Regenerate"),
                ReplyMenuGroup.Read to listOf("Compare messages", "Read aloud", "Code blocks (2)"),
                ReplyMenuGroup.Keep to listOf("Save message", "Pin in chat", "Forward…", "Remind me about this"),
                ReplyMenuGroup.Export to listOf("Save as PDF", "Save as Word", "Open in canvas"),
                // A command this menu hasn't met is never dropped: it goes last.
                ReplyMenuGroup.Other to listOf("Something new"),
            ),
            groups.map { (group, items) -> group to items.map { it.label } },
        )
        assertEquals(emptyList(), replyMenuGroups(emptyList()))
    }

    @Test
    fun theMostUsedCommandsComeFirstAndWhatDestroysComesLast() {
        assertEquals(listOf("Reply", "Regenerate", "Read aloud"), replyMenuFirst(many()).map { it.label })
        assertEquals(emptyList(), replyMenuFirst(listOf(item("Save message", Glyphs.Bookmark))))
        // Whatever its icon says it is about.
        val destroys = RowMenuItem("Remove this branch", Glyphs.GitBranch, destructive = true) {}
        val (group, items) = replyMenuGroups(listOf(destroys) + many()).last()
        assertEquals(ReplyMenuGroup.Other, group)
        assertEquals(listOf("Something new", "Remove this branch"), items.map { it.label })
    }

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun aLongMenuNamesItsGroupsAndEveryCommandCanBeReachedAndRun() {
        for (desktop in listOf(false, true)) runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f)) {
            var open by mutableStateOf(false)
            var reacted: ReplyReaction? = null
            setContent {
                HermesTheme(if (desktop) ColorScheme.Light else ColorScheme.Dark) {
                    CompositionLocalProvider(LocalDesktopLayout provides desktop) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                            ReplyMoreMenu(
                                many(), "More", labelled = false, open = open, onOpenChange = { open = it },
                                onReact = { reacted = it }, selectedReaction = ReplyReaction.Verify.emoji,
                            )
                        }
                    }
                }
            }
            onNodeWithContentDescription("More").performClick()
            onNodeWithText("Got it").assertIsDisplayed()
            onNodeWithText("Verify").assertIsSelected()
            var above = onNodeWithText("Got it").getUnclippedBoundsInRoot().top
            for (heading in listOf("Respond or retry", "Read and compare", "Keep and share", "Export and edit")) {
                val at = onNodeWithText(heading).assert(isHeading).getUnclippedBoundsInRoot()
                assertTrue(at.top > above, "$heading comes after the groups before it")
                above = at.top
            }
            onNodeWithText("Got it").performClick()
            runOnIdle { assertEquals(ReplyReaction.Acknowledge, reacted) }
            for (label in many().map { it.label }) {
                runOnIdle { open = true }
                onNodeWithText(label).performScrollTo().assertIsDisplayed().performClick()
                runOnIdle { assertEquals(label, ran, "desktop=$desktop") }
            }
        }
    }

    @Test
    fun aShortMenuNeedsNoHeadingsAndADestructiveCommandStillRuns() = runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
        var open by mutableStateOf(false)
        val items = listOf(
            item("Reply", Glyphs.MessageSquareReply), item("Regenerate", Glyphs.RefreshCw),
            RowMenuItem("Delete", Glyphs.Trash2, destructive = true) { ran = "Delete" },
        )
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalDesktopLayout provides false) {
                    ReplyMoreMenu(items, "More", labelled = false, open = open, onOpenChange = { open = it }, onReact = null, selectedReaction = null)
                }
            }
        }
        onNodeWithContentDescription("More").performClick()
        for (item in items) onNodeWithText(item.label).assertIsDisplayed()
        for (heading in listOf("React", "Respond or retry", "Keep and share")) onNodeWithText(heading).assertDoesNotExist()
        onNodeWithText("Delete").performClick()
        runOnIdle { assertEquals("Delete", ran) }
    }
}
