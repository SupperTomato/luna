package dev.hermeskotlin.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.ui.settings.AppLanguages
import dev.hermeskotlin.ui.truncatesLunaLabel
import java.util.Locale
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The menu, its editor and the wide sidebar's pages: Settings and the search at hand, the rest in order, no name cut. */
@OptIn(ExperimentalTestApi::class)
class ObsidianMenuTest {
    private val systemLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    @Test
    fun settingsAndTheSearchAreInViewBeforeAnyScrolling() = runSkikoComposeUiTest(size = COVER) {
        showMenu(language = "de", fontScale = 1.3f)
        for (name in listOf("Einstellungen", "Alles durchsuchen")) {
            val bounds = onNodeWithText(name).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(bounds.top >= 0.dp && bounds.bottom <= COVER.height.dp, "$name is at $bounds")
        }
    }

    @Test
    fun thePagesKeepTheUsersOrderUnderTheirHeadings() = runSkikoComposeUiTest(size = PHONE) {
        showMenu(AppSettings(lunaMenuOrder = listOf("Inbox", "Magpie"), lunaMenuHidden = listOf("Plugins")))
        val read = listOf(
            "Inbox", "Today", "Chats", "Bots & rooms", "Scheduled",
            "Manage Hermes", "Magpie", "Skills & tools", "Config", "Insights & usage",
        ).map { it to onNodeWithText(it).fetchSemanticsNode().boundsInRoot }
        read.zipWithNext { (before, a), (name, b) ->
            val follows = if (abs(a.center.y - b.center.y) < 8f) b.left > a.left else b.center.y > a.center.y
            assertTrue(follows, "$name isn't after $before")
        }
        onNode(hasText("Manage Hermes") and isHeading()).assertExists()
        onAllNodesWithText("Plugins").assertCountEquals(0)
    }

    @Test
    fun everythingOnTheMenuOpens() = runSkikoComposeUiTest(size = PHONE) {
        val went = mutableListOf<String>()
        showMenu(went = went)
        onNodeWithContentDescription("Sample, account and gateways").performClick()
        onNodeWithText("Find anything").performClick()
        for (name in NAMES) onNodeWithText(name).performClick()
        onNodeWithText("Edit this menu").performClick()
        runOnIdle { assertEquals(listOf("account", "search") + LunaDestination.entries.map { it.name } + "edit", went) }
    }

    @Test
    fun theMenuMarksThePageItOpenedFrom() = runSkikoComposeUiTest(size = PHONE) {
        showMenu(here = LunaDestination.Inbox)
        onNodeWithText("Inbox").assertIsSelected()
        onAllNodes(isSelected()).assertCountEquals(1)
    }

    /** One thumb opens and closes it: the way out is where the bar has Menu, and nothing scrolls it away. */
    @Test
    fun theWayOutStandsWhereMenuWasPressed() {
        for (language in listOf("en", "de")) for (scale in listOf(1f, 1.3f)) runSkikoComposeUiTest(size = Size(360f, 780f)) {
            var open by mutableStateOf(false)
            setContent {
                LunaShellTestTheme(MoonlightNight, null, language, scale) {
                    Box(Modifier.fillMaxSize()) { LunaHomeDock(LunaDockPlace.Chats, 0, {}, {}, {}, { open = true }, Modifier.align(Alignment.BottomCenter)) }
                    LunaMenuSheet(open, lunaMenuShown(null), "Sample", true, 0, {}, {}, {}, {}, { open = false }, here = LunaDestination.Chats)
                }
            }
            waitForIdle()
            val (menu, close) = if (language == "en") "Menu" to "Close the menu" else "Menü" to "Menü schließen"
            val pressed = onNodeWithContentDescription(menu).getUnclippedBoundsInRoot()
            onNodeWithContentDescription(menu).performClick()
            waitForIdle()
            val key = onNodeWithContentDescription(close).assertIsDisplayed().getUnclippedBoundsInRoot()
            val x = (pressed.left + pressed.right) / 2
            val y = (pressed.top + pressed.bottom) / 2
            assertTrue(x in key.left..key.right && y in key.top..key.bottom, "Menu was pressed at $x, $y; the way out is at $key ($language, $scale)")
            onNodeWithContentDescription(close).performClick()
            waitForIdle()
            onNodeWithContentDescription(close).assertDoesNotExist()
        }
    }

    @Test
    fun theInboxSaysHowMuchWaitsThere() = runSkikoComposeUiTest(size = PHONE) {
        showMenu(inboxUnread = 3)
        onNode(hasText("Inbox") and hasText("3 unread")).assertIsDisplayed()
    }

    @Test
    fun noNameIsCutOrBrokenInAnyLanguage() {
        // The sheet's inside on phones 320 and 360 wide.
        for (language in AppLanguages) for (width in listOf(304f, 344f)) {
            runSkikoComposeUiTest(size = Size(width, 2000f)) {
                showMenu(language = language.tag, fontScale = 1.3f)
                assertWordsWhole(language.tag, "The menu in ${language.tag} at $width")
            }
            runSkikoComposeUiTest(size = Size(width, 2000f)) {
                setContent {
                    LunaShellTestTheme(MoonlightNight, null, language.tag) {
                        LunaMenuEditContent(AppSettings(lunaMenuHidden = listOf("Config")), onUpdate = {}, onDone = {})
                    }
                }
                waitForIdle()
                assertWordsWhole(language.tag, "The editor in ${language.tag} at $width")
            }
        }
    }

    @Test
    fun theEditorMovesAPageInsideItsGroupAndHidesIt() = runSkikoComposeUiTest(size = Size(344f, 1600f)) {
        var settings by mutableStateOf(AppSettings())
        setContent {
            LunaShellTestTheme(MoonlightDawn, null, "en", fontScale = 1f) {
                LunaMenuEditContent(settings, onUpdate = { settings = it(settings) }, onDone = {})
            }
        }
        // The first of its group, and the last: what's past them is another group's.
        onNodeWithContentDescription("Move Today up").assertIsNotEnabled()
        onNodeWithContentDescription("Move Scheduled down").assertIsNotEnabled()

        onNodeWithContentDescription("Move Today down").performClick()
        runOnIdle { assertEquals(listOf(LunaDestination.Chats, LunaDestination.Today), lunaMenuShown(settings).take(2)) }
        onNodeWithContentDescription("Move Today up").assertIsEnabled()

        onNodeWithContentDescription("Hide Magpie").performClick()
        runOnIdle { assertFalse(LunaDestination.Magpie in lunaMenuShown(settings)) }
        onNodeWithContentDescription("Show Magpie").performClick()
        runOnIdle { assertTrue(LunaDestination.Magpie in lunaMenuShown(settings)) }
    }

    @Test
    fun theEditorSaysWhySettingsHasNoButtons() = runSkikoComposeUiTest(size = Size(344f, 1600f)) {
        setContent {
            LunaShellTestTheme(MoonlightDawn, null, "en", fontScale = 1f) { LunaMenuEditContent(AppSettings(), onUpdate = {}, onDone = {}) }
        }
        onNodeWithText("The menu keeps Settings").assertIsDisplayed()
        onAllNodesWithContentDescription("Hide Settings").assertCountEquals(0)
        onAllNodesWithContentDescription("Move Settings up").assertCountEquals(0)
    }

    @Test
    fun theWideSidebarsPagesLeaveAShortWindowToTheChats() = runSkikoComposeUiTest(size = SIDEBAR) {
        val picked = mutableListOf<LunaDestination>()
        showNavRows(windowHeight = 500, onPick = { picked += it })
        // The pages have 42% of the window's height between them, and scroll in it.
        assertTrue(onNodeWithTag("pages").getUnclippedBoundsInRoot().bottom <= 211.dp)
        onNodeWithText("Manage Hermes").performScrollTo().performClick()
        onNodeWithText("Magpie").performScrollTo().performClick()
        runOnIdle { assertEquals(listOf(LunaDestination.Magpie), picked) }
    }

    @Test
    fun thePagesToManageHermesFoldAwayUnderTheirHeading() = runSkikoComposeUiTest(size = SIDEBAR) {
        showNavRows(windowHeight = 2000)
        val heading = onNode(hasText("Manage Hermes") and isHeading())
        heading.assert(hasStateDescription("Collapsed"))
        onAllNodesWithText("Magpie").assertCountEquals(0)
        onNodeWithText("Today").assertIsDisplayed()
        heading.performClick()
        heading.assert(hasStateDescription("Expanded"))
        onNodeWithText("Magpie").assertIsDisplayed()
        heading.performClick()
        onAllNodesWithText("Magpie").assertCountEquals(0)
    }

    @Test
    fun aPageToManageHermesIsNeverFoldedAwayWhileItShows() = runSkikoComposeUiTest(size = SIDEBAR) {
        showNavRows(windowHeight = 2000, selected = LunaDestination.Magpie)
        onNodeWithText("Magpie").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun theWideSidebarMarksTheOpenPageAndWhatsNew() = runSkikoComposeUiTest(size = SIDEBAR) {
        showNavRows(windowHeight = 2000, selected = LunaDestination.Today, inboxUnread = 2)
        onNodeWithText("Today").assertIsSelected()
        onNodeWithText("Chats").assertIsNotSelected()
        onNode(hasText("Inbox") and hasContentDescription("2 unread")).assertIsNotSelected()
    }

    private fun ComposeUiTest.showMenu(
        settings: AppSettings = AppSettings(),
        language: String = "en",
        fontScale: Float = 1f,
        inboxUnread: Int = 0,
        went: MutableList<String> = mutableListOf(),
        here: LunaDestination? = null,
    ) {
        setContent {
            LunaShellTestTheme(MoonlightDawn, null, language, fontScale) {
                LunaMenuContent(
                    lunaMenuShown(settings), "Sample", connected = true, inboxUnread = inboxUnread,
                    onPick = { went += it.name }, onAccount = { went += "account" }, onSearch = { went += "search" }, onEdit = { went += "edit" }, here = here, onClose = { went += "close" },
                )
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.showNavRows(
        windowHeight: Int,
        selected: LunaDestination? = null,
        inboxUnread: Int = 0,
        onPick: (LunaDestination) -> Unit = {},
    ) {
        setContent {
            LunaShellTestTheme(MoonlightNight, null, "en", fontScale = 1f) {
                val window = LocalWindowInfo.current
                val sized = remember(window) {
                    object : WindowInfo by window {
                        override val containerSize get() = IntSize(1280, windowHeight)
                    }
                }
                CompositionLocalProvider(LocalDesktopLayout provides true, LocalWindowInfo provides sized) {
                    LunaNavRows(lunaMenuShown(null), selected, inboxUnread, onPick, Modifier.testTag("pages"), rowHeight = 38.dp)
                }
            }
        }
        waitForIdle()
    }

    /** Every text there is shows all of itself, and goes on to another line only between words (Chinese has no spaces). */
    private fun ComposeUiTest.assertWordsWhole(language: String, where: String) {
        val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        val texts = nodes.fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].single().text }
        assertTrue(texts.size > LunaDestination.entries.size, "$where shows only $texts")
        texts.forEachIndexed { i, text ->
            val layouts = mutableListOf<TextLayoutResult>()
            nodes[i].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            val lines = 0 until layout.lineCount
            assertFalse(layout.truncatesLunaLabel(), "$where cuts \"$text\" at ${layout.size}, width=${layout.didOverflowWidth}, height=${layout.didOverflowHeight}")
            if (!language.startsWith("zh")) {
                val turns = lines.drop(1).map { layout.getLineEnd(it - 1, visibleEnd = true) }
                assertTrue(turns.all { text[it].isWhitespace() }, "$where breaks a word of \"$text\"")
            }
        }
    }

    private companion object {
        /** The sheet's inside on a flip phone's cover screen, 340 by 350: the least room the menu gets. */
        val COVER = Size(324f, 308f)
        val PHONE = Size(344f, 900f)
        val SIDEBAR = Size(304f, 800f)

        /** Every destination's English name, in their usual order. */
        val NAMES = listOf(
            "Today", "Chats", "Bots & rooms", "Inbox", "Scheduled",
            "Skills & tools", "Plugins", "Config", "Insights & usage", "Magpie", "Settings",
        )
    }
}
