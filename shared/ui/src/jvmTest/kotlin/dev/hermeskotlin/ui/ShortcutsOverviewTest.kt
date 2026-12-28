package dev.hermeskotlin.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.hermesTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The shortcuts overview: what its field finds, how its parts share the panel, and that each line is in view. */
@OptIn(ExperimentalTestApi::class)
class ShortcutsOverviewTest {
    private val composer = ShortcutPart("Composer", listOf(ShortcutLine("Send", "Enter"), ShortcutLine("New line", "Shift+Enter")))
    private val chats = ShortcutPart("Chats", listOf(ShortcutLine("New chat", "Ctrl+N"), ShortcutLine("Zoom in, out and back", "Ctrl+= / Ctrl+- / Ctrl+0")))
    private val app = ShortcutPart("App", listOf(ShortcutLine("Settings", "Ctrl+,"), ShortcutLine("Quick entry", "Chosen by your desktop", said = true)))
    private val parts = listOf(composer, chats, app)

    private fun found(typed: String) = shortcutsFound(typed, parts).flatMap { it.lines }.map { it.what }

    @Composable
    private fun Desktop(scheme: ColorScheme = MoonlightNight, fontScale: Float = 1f, content: @Composable () -> Unit) {
        hermesTheme(AccentPalette.Moonlight)(scheme) {
            CompositionLocalProvider(LocalDesktopLayout provides true, LocalDensity provides Density(1f, fontScale), content = content)
        }
    }

    private fun english(test: () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            test()
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun aShortcutIsFoundByWhatItDoesByItsKeysOrByItsPart() {
        assertEquals(parts, shortcutsFound("  ", parts))
        assertEquals(listOf("New line", "New chat"), found("new"))
        assertEquals(listOf("New line"), found("composer new"))
        assertEquals(listOf("Send", "New line"), found("enter"))
        // A letter on a key is that key; one on none is part of a word.
        assertEquals(listOf("New chat"), found("Ctrl+N"))
        assertEquals(listOf("New chat"), found("n ctrl"))
        assertEquals(listOf("Quick entry"), found("q"))
        assertEquals(listOf("Quick entry"), found("your desktop"))
        assertEquals(emptyList(), found("ctrl+q"))
        // A part that has nothing to show goes with its lines.
        assertEquals(listOf("App"), shortcutsFound("settings", parts).map { it.name })
    }

    @Test
    fun eachKeyOfACombinationHasACapOfItsOwn() {
        assertEquals(listOf(listOf("Ctrl", "Shift", "F")), keyCombinations("Ctrl+Shift+F"))
        assertEquals(listOf(listOf("Ctrl", "="), listOf("Ctrl", "-"), listOf("Ctrl", "0")), keyCombinations("Ctrl+= / Ctrl+- / Ctrl+0"))
        assertEquals(listOf(listOf("⇧", "⌘", "N")), keyCombinations("⇧⌘N"))
        assertEquals(emptyList(), keyCombinations(" "))
    }

    @Test
    fun thePartsStandWholeInColumnsThatEndAboutLevel() {
        fun part(name: String, lines: Int) = ShortcutPart(name, List(lines) { ShortcutLine("$name $it", "Enter") })
        val short = part("Composer", 7)
        val long = part("Chats", 15)
        val last = part("App", 8)
        assertEquals(listOf(listOf(short, last), listOf(long)), shortcutColumns(listOf(short, long, last), 2))
        assertEquals(listOf(listOf(short, long, last)), shortcutColumns(listOf(short, long, last), 1))
    }

    @Test
    fun aWideWindowSetsThePartsInTwoColumnsAndANarrowOneUnderEachOther() {
        for ((width, beside) in listOf(880 to true, 600 to false, 340 to false)) runDesktopComposeUiTest(width = width, height = 900) {
            setContent { Desktop { ShortcutsOverview(parts, onClose = {}) } }
            waitForIdle()
            val first = onNodeWithText("Composer").getUnclippedBoundsInRoot()
            val second = onNodeWithText("Chats").getUnclippedBoundsInRoot()
            if (beside) assertTrue(second.top == first.top && second.left >= 440.dp, "@ $width: $first and $second")
            else assertTrue(second.top >= first.bottom && second.left == first.left, "@ $width: $first and $second")
        }
    }

    @Test
    fun everyNameAndKeyIsInViewInANarrowWindowAndInLargeText() {
        for (scheme in listOf(MoonlightNight, MoonlightDawn)) for (fontScale in listOf(1f, 1.3f)) runDesktopComposeUiTest(width = 340, height = 900) {
            setContent { Desktop(scheme, fontScale) { ShortcutsOverview(parts, onClose = {}) } }
            waitForIdle()
            for (words in listOf("Send", "New line", "Zoom in, out and back", "Quick entry", "Shift", "N", "0", "Chosen by your desktop")) {
                val bounds = onNodeWithText(words, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertTrue(bounds.left >= 24.dp && bounds.right <= 316.dp, "@ ${fontScale}x: \"$words\" at $bounds")
            }
        }
    }

    @Test
    fun theFieldLeavesWhatItFindsAndSaysWhenThereIsNothing() = english {
        runDesktopComposeUiTest(width = 880, height = 900) {
            setContent { Desktop { ShortcutsOverview(parts, onClose = {}) } }
            onNode(hasSetTextAction()).performTextInput("new")
            waitForIdle()
            onNodeWithText("New chat").assertIsDisplayed()
            onAllNodesWithText("Settings").assertCountEquals(0)
            onAllNodesWithText("App").assertCountEquals(0)
            onNode(hasSetTextAction()).performTextReplacement("teleport")
            waitForIdle()
            onNodeWithText("Nothing matches").assertIsDisplayed()
            onAllNodesWithText("New chat").assertCountEquals(0)
        }
    }

    @Test
    fun theOverviewHangsFromTheWindowsTopAndCloses() = english {
        var closed = 0
        runDesktopComposeUiTest(width = 900, height = 600) {
            setContent { Desktop { ShortcutsDialog(visible = true, quickEntry = false, onDismiss = { closed++ }) } }
            waitForIdle()
            val title = onNodeWithText("Keyboard shortcuts").getUnclippedBoundsInRoot()
            assertTrue(title.top in 32.dp..80.dp, "The title is at ${title.top}")
            onNodeWithContentDescription("Close").performClick()
            waitForIdle()
            assertEquals(1, closed)
        }
    }
}
