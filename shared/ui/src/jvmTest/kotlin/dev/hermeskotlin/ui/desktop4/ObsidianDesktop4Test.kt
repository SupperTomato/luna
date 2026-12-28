package dev.hermeskotlin.ui.desktop4

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.desktop4.HostClipboardWays
import dev.hermeskotlin.core.desktop4.Vault4Index
import dev.hermeskotlin.core.desktop4.Vault4Note
import dev.hermeskotlin.core.desktop4.Vault4Scan
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.PureBlack
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import dev.hermeskotlin.designsystem.hermesTheme
import dev.hermeskotlin.ui.LocalWindowControls
import dev.hermeskotlin.ui.WindowControls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The gateway PC's pages over the app: nothing of the app shows or answers through them, and their buttons stay whole
 * and where they were at every width.
 */
@OptIn(ExperimentalTestApi::class)
class ObsidianDesktop4Test {
    private val notes = listOf(
        Vault4Note("/n/Home.md", "Home.md", "# Home\n\nStart with [[Garden plan]]."),
        Vault4Note("/n/Projects/Garden plan.md", "Projects/Garden plan.md", "Beds and paths. Back to [[Home]]."),
    )

    /** [content] in Luna's theme, one pixel to the dp. */
    @Composable
    private fun Luna(scheme: ColorScheme = MoonlightNight, desktop: Boolean = false, content: @Composable () -> Unit) {
        hermesTheme(AccentPalette.Moonlight)(scheme) {
            CompositionLocalProvider(
                LocalLunaMotion provides false,
                LocalDesktopLayout provides desktop,
                LocalDensity provides Density(1f),
                content = content,
            )
        }
    }

    private fun speaking(language: Locale, test: () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(language)
        try {
            test()
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun theAppDoesNotShowThroughAPage() = speaking(Locale.ENGLISH) {
        runDesktopComposeUiTest(width = 1000, height = 640) {
            setContent {
                Luna(PureBlack, desktop = true) {
                    Box(Modifier.fillMaxSize().background(Color.White).testTag("window")) { Desktop4Scaffold("Clipboard") {} }
                }
            }
            waitForIdle()
            val pixels = onNodeWithTag("window").captureToImage().toPixelMap()
            // Beside the page's column and under its last row: true black, as the theme's name promises.
            assertEquals(listOf(Color.Black, Color.Black), listOf(pixels[20, 600], pixels[500, 600]))
        }
    }

    @Test
    fun aClickBesideAPagesColumnDoesNotReachTheApp() = speaking(Locale.ENGLISH) {
        var reached = 0
        runDesktopComposeUiTest(width = 1000, height = 640) {
            setContent {
                Luna(desktop = true) {
                    Box(Modifier.fillMaxSize().testTag("window")) {
                        Box(Modifier.fillMaxSize().clickable { reached++ })
                        Desktop4Scaffold("Clipboard") {}
                    }
                }
            }
            waitForIdle()
            onNodeWithTag("window").performMouseInput { click(Offset(30f, 500f)) }
            waitForIdle()
            assertEquals(0, reached)
        }
    }

    @Test
    fun aShortWindowsHeaderClearsTheSystemsButtons() = speaking(Locale.ENGLISH) {
        for ((start, end) in listOf(84 to 0, 0 to 140)) runDesktopComposeUiTest(width = 600, height = 400) {
            setContent {
                Luna(desktop = true) {
                    CompositionLocalProvider(LocalWindowControls provides WindowControls(start, end, 40)) { Desktop4Scaffold("Clipboard") {} }
                }
            }
            waitForIdle()
            val back = onNodeWithContentDescription("Back").getUnclippedBoundsInRoot()
            val title = onNodeWithText("Clipboard").getUnclippedBoundsInRoot()
            assertTrue(back.left >= start.dp, "Back at $back is under the left ${start}dp")
            assertTrue(title.right <= (600 - end).dp, "The title at $title runs under the right ${end}dp")
        }
    }

    @Test
    fun theClipboardsButtonsStayPutWhileTheWayInIsLookedUp() = speaking(Locale.ENGLISH) {
        var ways by mutableStateOf<HostClipboardWays?>(null)
        runDesktopComposeUiTest(width = 360, height = 900) {
            setContent { Luna { Column { HostClipboardView(ways, "fixture@pc.fixture.example", null, null, null, onTo = {}, onFrom = {}) } } }
            fun top() = onNodeWithText("Send to the gateway PC").getUnclippedBoundsInRoot().top
            waitForIdle()
            val checking = top()
            for (found in listOf(HostClipboardWays(plugin = true, ssh = false), HostClipboardWays(plugin = false, ssh = true), HostClipboardWays(plugin = false, ssh = false))) {
                runOnIdle { ways = found }
                waitForIdle()
                assertEquals(checking, top(), "$found")
            }
            // Without a way in, what one needs is said on the page.
            onNodeWithText("One of these is needed:").assertIsDisplayed()
        }
    }

    @Test
    fun aNotesButtonsKeepTheirWordsWholeOnANarrowPhone() = speaking(Locale.GERMAN) {
        val model = Vault4Model(files = null, scope = CoroutineScope(Dispatchers.Unconfined))
        runBlocking { model.show(Vault4Scan(notes, root = "/home/fixture/Notes")) }
        model.select(0)
        model.startEditing()
        runDesktopComposeUiTest(width = 320, height = 720) {
            setContent { Luna { Vault4Screen(model, onOpenFolder = {}) } }
            waitForIdle()
            for (words in listOf("Speichern", "Umbenennen", "Löschen")) {
                val button = onNodeWithText(words)
                val bounds = button.getUnclippedBoundsInRoot()
                assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp, "\"$words\" at $bounds")
                val layouts = mutableListOf<TextLayoutResult>()
                button.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertEquals(1, layouts.first().lineCount, "\"$words\" is squeezed onto more lines")
            }
        }
    }

    @Test
    fun onAPhoneAnOpenNoteIsThePageAndBackReturnsToTheVault() = speaking(Locale.ENGLISH) {
        val model = Vault4Model(files = null, scope = CoroutineScope(Dispatchers.Unconfined))
        runBlocking { model.show(Vault4Scan(notes, root = "/home/fixture/Notes")) }
        model.tab = Vault4Tab.Notes
        runDesktopComposeUiTest(width = 360, height = 720) {
            setContent { Luna { Vault4Screen(model, onOpenFolder = {}) } }
            waitForIdle()
            onNodeWithText("Garden plan").performClick()
            waitForIdle()
            onNodeWithText("Rename").assertIsDisplayed()
            onNodeWithText("Notes vault").assertDoesNotExist()
            onNodeWithContentDescription("Back").performClick()
            waitForIdle()
            onNodeWithText("Notes vault").assertIsDisplayed()
            runOnIdle { assertNull(model.selected) }
        }
    }

    @Test
    fun aWideWindowKeepsTheVaultBesideTheOpenNote() = speaking(Locale.ENGLISH) {
        val model = Vault4Model(files = null, scope = CoroutineScope(Dispatchers.Unconfined))
        runBlocking { model.show(Vault4Scan(notes, root = "/home/fixture/Notes")) }
        model.select(0)
        runDesktopComposeUiTest(width = 1100, height = 720) {
            setContent { Luna { Vault4Screen(model, onOpenFolder = {}) } }
            waitForIdle()
            onNodeWithText("Notes vault").assertIsDisplayed()
            onNodeWithText("Rename").assertIsDisplayed()
        }
    }

    @Test
    fun anEmptyVaultSaysSoAndOffersAWayOn() = speaking(Locale.ENGLISH) {
        val model = Vault4Model(files = null, scope = CoroutineScope(Dispatchers.Unconfined))
        runBlocking { model.show(Vault4Scan(root = "/home/fixture/Notes")) }
        runDesktopComposeUiTest(width = 360, height = 720) {
            setContent { Luna { Vault4Screen(model, onOpenFolder = {}) } }
            waitForIdle()
            onNodeWithText("No notes yet").assertIsDisplayed()
            onNodeWithText("Change folder").performClick()
            waitForIdle()
            onNodeWithText("Vault folder on the gateway").assertIsDisplayed()
        }
        runDesktopComposeUiTest(width = 360, height = 720) {
            setContent { Luna { Vault4Screen(model, onOpenFolder = {}) } }
            waitForIdle()
            onNodeWithText("New note").performClick()
            runOnIdle { assertEquals(Vault4Ask.New, model.ask) }
        }
    }

    @Test
    fun aSearchThatFindsNoNoteSaysSo() = speaking(Locale.ENGLISH) {
        val search = TextFieldState("harbour")
        runDesktopComposeUiTest(width = 360, height = 600) {
            setContent { Luna { Vault4NoteList(Vault4Index(notes), search, selected = null, onSelect = {}) } }
            waitForIdle()
            onNodeWithText("No matches").assertIsDisplayed()
            runOnIdle { search.edit { replace(0, length, "garden") } }
            waitForIdle()
            onNodeWithText("Garden plan").assertIsDisplayed()
            onNodeWithText("No matches").assertDoesNotExist()
        }
    }
}
