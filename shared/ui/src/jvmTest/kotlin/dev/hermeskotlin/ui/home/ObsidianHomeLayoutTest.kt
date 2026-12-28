package dev.hermeskotlin.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.chat.Waiting
import dev.hermeskotlin.core.projects.Project
import dev.hermeskotlin.core.sessions.ChatFolders
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.ui.sessions.ChatListLensState
import dev.hermeskotlin.ui.sessions.ChatSourceGroup
import dev.hermeskotlin.ui.sessions.LunaHomeSample
import dev.hermeskotlin.ui.sessions.RowStatus
import dev.hermeskotlin.ui.sessions.rememberChatListLens
import dev.hermeskotlin.ui.shell.LunaDockReserve
import dev.hermeskotlin.ui.shell.LunaShellTestTheme
import dev.hermeskotlin.ui.truncatesLunaLabel
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** Home's top, what goes on now, the pinned chats and the list's own sheet, as phones of several widths and languages show them. */
@OptIn(ExperimentalTestApi::class)
class ObsidianHomeLayoutTest {
    private val systemLocale = Locale.getDefault()
    private val phone = Size(360f, 640f)
    private val chats = listOf(
        SessionSummary("garden", title = "Garden notes #weekend", pinned = true),
        SessionSummary("trip", title = "Trip ideas", source = "telegram"),
    )
    private val projects = listOf(
        Project("orbit", "Orbit", "/samples/orbit", 3),
        Project("garden", "Garden", "/samples/garden", 12),
    )

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    // --- The top and what goes on now ---

    @Test
    fun whatIsSaidUnderTheGreetingStaysClearOfTheMoon() {
        for (width in listOf(320, 360, 412)) for (language in listOf("en", "de", "fr", "hu")) for (fontScale in listOf(1f, 1.3f)) {
            runSkikoComposeUiTest(size = Size(width.toFloat(), 800f)) {
                val moon = MoonPhase.ofAge(10.5)
                show(language, fontScale) {
                    Box(Modifier.padding(horizontal = LunaListSide)) {
                        LunaHomeHero(LunaWhereabouts("Sample", connected = true), LunaHomeHello(LunaGreeting.Evening, moon), onWhere = {})
                    }
                }
                val line = onNodeWithText("%", substring = true).assertIsDisplayed().getUnclippedBoundsInRoot()
                // The Moon shows 186 dp of itself from the window's side.
                val light = (width - 186).dp
                val least = LunaListSide + LunaGutter + 150.dp
                assertTrue(line.right <= maxOf(light, least) + 1.dp, "At $width dp in $language, text at $fontScale, the line ends at ${line.right}, the Moon starts at $light")
                assertWordsFit("$width dp in $language, text at $fontScale")
            }
        }
    }

    @Test
    fun theCardSaysWhatWaitsAndOpensIt() = runSkikoComposeUiTest(size = Size(320f, 480f)) {
        val opened = mutableListOf<String>()
        show(fontScale = 1.3f) { Now(waiting = 1, working = 1, onOpen = { opened += it.id }) }
        onNodeWithText("Review").assertIsDisplayed().performClick()
        onNodeWithText("Working 0").assertIsDisplayed().performClick()
        runOnIdle { assertEquals(listOf("waiting-0", "working-0"), opened) }
    }

    @Test
    fun whatTheCardHasNoRoomForIsCountedAndATapAway() = runSkikoComposeUiTest(size = phone) {
        val more = mutableListOf<Boolean>()
        var caughtUp = 0
        show { Now(waiting = 6, working = 3, catchUp = 2, onCatchUp = { caughtUp++ }, onMore = { more += it }) }
        onNodeWithText("3 more waiting").assertIsDisplayed().performClick()
        onNodeWithText("2 more working").assertIsDisplayed().performClick()
        onNodeWithText("Catch up on 2 chats").assertIsDisplayed().performClick()
        runOnIdle {
            assertEquals(listOf(true, false), more)
            assertEquals(1, caughtUp)
        }
    }

    @Test
    fun aCardWithNothingOnItIsNotThere() = runSkikoComposeUiTest(size = phone) {
        show { Now(waiting = 0, working = 0) }
        onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun aPhoneOpensWithChatsInSightAboveTheBar() {
        for (scheme in listOf(MoonlightNight, MoonlightDawn)) runSkikoComposeUiTest(size = Size(360f, 800f)) {
            setContent {
                LunaShellTestTheme(scheme, contrast = null, language = "en", fontScale = 1f) { LunaHomeSample(chats, projects = projects) }
            }
            val row = onNodeWithText("Trip ideas", substring = true).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(row.bottom < 800.dp - LunaDockReserve, "The first chat ends at ${row.bottom}, under the bar")
        }
    }

    // --- The pinned chats ---

    @Test
    fun aRowOfPinnedChatsTooLongForThePhoneIsPlainlyCut() {
        for (width in listOf(320, 360, 393, 412, 480)) runSkikoComposeUiTest(size = Size(width.toFloat(), 240f)) {
            show { Pins(9) }
            val pins = onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.positionInRoot.x to it.size.width }
            val (left, wide) = pins.last { it.first < width }
            val seen = (width - left) / wide
            assertTrue(seen in 0.3f..0.75f, "At $width dp the last pinned chat in sight shows $seen of itself")
        }
    }

    @Test
    fun aFewPinnedChatsAllShow() = runSkikoComposeUiTest(size = Size(360f, 240f)) {
        val opened = mutableListOf<String>()
        show { Pins(4, onOpen = { opened += it.id }) }
        for (i in 0 until 4) onNodeWithText("Pin $i").assertIsDisplayed().performClick()
        runOnIdle { assertEquals(List(4) { "pin-$it" }, opened) }
    }

    // --- The list's own sheet ---

    @Test
    fun theSheetNamesEachWayToNarrowTheList() = runSkikoComposeUiTest(size = phone) {
        show { More(projects = LunaProjects(projects, picked = null, onPick = {}), views = { Chip("Fleet", selected = false, onClick = {}) }) }
        for (heading in listOf("Projects", "Source", "Tags", "More views")) {
            onNodeWithText(heading).performScrollTo().assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        }
        onNodeWithText("Fleet").performScrollTo().assertIsDisplayed()
        assertWordsFit("360 dp")
    }

    @Test
    fun aPickedSourceStandsUnderTheListsHeadingUntilItIsLetGo() = runSkikoComposeUiTest(size = phone) {
        lateinit var lens: ChatListLensState
        var sheet by mutableStateOf(true)
        show {
            lens = rememberChatListLens("sample")
            if (sheet) More(lens) else LunaListPicks(emptyList(), lens, chats, projects = null)
        }
        onNodeWithText("Telegram").performScrollTo().performClick()
        runOnIdle {
            assertEquals(ChatSourceGroup.Platform("telegram"), lens.lens.source)
            sheet = false
        }
        onNodeWithText("Telegram").assertIsSelected().performClick()
        runOnIdle { assertNull(lens.lens.source) }
        onNodeWithText("Telegram").assertDoesNotExist()
    }

    @Test
    fun whatTheListIsNarrowedToIsLetGoOneByOne() = runSkikoComposeUiTest(size = phone) {
        val cleared = mutableListOf<String>()
        show {
            val lens = rememberChatListLens("sample")
            LunaListPicks(listOf(LunaPick("By title") { cleared += "order" }, LunaPick("Sample model") { cleared += "model" }), lens, chats, projects = null)
        }
        onNodeWithText("Sample model").assertIsDisplayed().performClick()
        onNodeWithText("By title").assertIsDisplayed().performClick()
        runOnIdle { assertEquals(listOf("model", "order"), cleared) }
    }

    @Test
    fun aFoldersOptionsOpenFromItsChip() = runSkikoComposeUiTest(size = phone) {
        val folders = ChatFolders(InMemoryKeyValueStore())
        runBlocking { folders.addFolder("sample", "Errands") }
        show {
            val scope = rememberCoroutineScope()
            More(remember { ChatListLensState("sample", folders, scope) })
        }
        onNodeWithText("Folders").performScrollTo().assertIsDisplayed()
        onNodeWithText("Errands").performScrollTo().performTouchInput { longClick() }
        onNodeWithText("Folder \u201CErrands\u201D").assertIsDisplayed()
    }

    @Test
    fun aProjectIsPickedOnTheSheet() = runSkikoComposeUiTest(size = phone) {
        val picked = mutableListOf<Project?>()
        show { More(projects = LunaProjects(projects, picked = projects.first(), onPick = { picked += it })) }
        onNodeWithText("Garden", substring = true).performClick()
        onNodeWithText("All projects").performClick()
        runOnIdle { assertEquals(listOf(projects.last(), null), picked) }
    }

    @Test
    fun moreProjectsThanAGlanceTakesInAreOneTapAway() = runSkikoComposeUiTest(size = Size(360f, 1200f)) {
        val many = List(14) { Project("p$it", "Sample $it", "/samples/$it", 0) }
        show { More(projects = LunaProjects(many, picked = null, onPick = {})) }
        onNodeWithText("Sample 13").assertDoesNotExist()
        onNodeWithText("5 more").performScrollTo().performClick()
        onNodeWithText("Sample 13").performScrollTo().assertIsDisplayed()
        onNodeWithText("5 more").assertDoesNotExist()
    }

    @Test
    fun thePickedProjectsOptionsStandBesideIt() = runSkikoComposeUiTest(size = phone) {
        val asked = mutableListOf<String>()
        show {
            LunaListPicks(
                emptyList(), rememberChatListLens("sample"), chats,
                LunaProjects(projects, picked = projects.first(), onPick = { asked += "all" }, onOptions = { project, _ -> asked += project.label }),
            )
        }
        onNodeWithContentDescription("Orbit options").performClick()
        onNodeWithText("Orbit", substring = true).performClick()
        runOnIdle { assertEquals(listOf("Orbit", "all"), asked) }
    }

    @Test
    fun theFirstProjectIsMadeOnTheSheet() = runSkikoComposeUiTest(size = phone) {
        val asked = mutableListOf<String>()
        show { More(projects = LunaProjects(emptyList(), picked = null, onPick = {}, onNew = { asked += "new" }, onArchived = { asked += "archived" })) }
        onNodeWithText("New project").performClick()
        onNodeWithText("Archived projects").performClick()
        runOnIdle { assertEquals(listOf("new", "archived"), asked) }
    }

    @Test
    fun theListsOneKeySaysWhatItIsForAndWhereItStands() = runSkikoComposeUiTest(size = phone) {
        var at: Rect? = null
        show { LunaSectionLabel("Today", tools = { LunaListKey(changed = true, onClick = { at = it }) }) }
        onNodeWithText("Today").assertIsDisplayed()
        val key = onNodeWithContentDescription("Sort and filter").assertIsDisplayed()
        val bounds = key.getUnclippedBoundsInRoot()
        assertTrue(bounds.right - bounds.left >= 48.dp && bounds.bottom - bounds.top >= 48.dp, "The key takes taps in $bounds")
        key.performClick()
        runOnIdle { assertTrue((at?.width ?: 0f) > 0f) }
    }

    // --- The list ---

    @Test
    fun anEmptyFilterLeadsBackToEveryChat() {
        val kinds = LunaHomeEmptyKind.entries - LunaHomeEmptyKind.FirstRun - LunaHomeEmptyKind.Offline
        for (kind in kinds) runSkikoComposeUiTest(size = phone) {
            var asked = 0
            show { LunaHomeEmpty(kind, onAction = { asked++ }) }
            onNodeWithText("Show all chats").performClick()
            runOnIdle { assertEquals(1, asked) }
        }
    }

    private fun ComposeUiTest.show(
        language: String = "en",
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        content: @Composable () -> Unit,
    ) = setContent {
        LunaShellTestTheme(MoonlightNight, contrast = null, language, fontScale) {
            CompositionLocalProvider(LocalLayoutDirection provides direction, content = content)
        }
    }

    /** Home's card over so many chats that wait and that Hermes works in. */
    @Composable
    private fun Now(
        waiting: Int,
        working: Int,
        catchUp: Int = 0,
        onCatchUp: () -> Unit = {},
        onMore: (Boolean) -> Unit = {},
        onOpen: (SessionSummary) -> Unit = {},
    ) {
        val waits = List(waiting) { SessionSummary("waiting-$it", title = "Waiting $it") }
        val works = List(working) { SessionSummary("working-$it", title = "Working $it") }
        val statuses = waits.associate { it.id to RowStatus(waiting = Waiting.Approval) } + works.associate { it.id to RowStatus(running = true) }
        Box(Modifier.padding(horizontal = LunaListSide)) {
            LunaNowCard(waits, works, statuses, onOpen, onActions = {}, catchUp = catchUp, onCatchUp = onCatchUp, onMore = onMore)
        }
    }

    @Composable
    private fun Pins(count: Int, onOpen: (SessionSummary) -> Unit = {}) {
        val pinned = List(count) { SessionSummary("pin-$it", title = "Pin $it", pinned = true) }
        Box(Modifier.padding(horizontal = LunaListSide)) { LunaPinnedWorlds(pinned, emptyMap(), selectedId = null, onOpen, onActions = {}) }
    }

    /** The sheet's groups past its filters and order, over [chats] from two sources with a tag in one title. */
    @Composable
    private fun More(
        lens: ChatListLensState = rememberChatListLens("sample"),
        projects: LunaProjects? = null,
        views: (@Composable () -> Unit)? = null,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = LunaGutter)) { LunaListMore(lens, chats, projects, views = views) }
    }

    /** No word in the window is cut off, or cut short with "…". */
    private fun ComposeUiTest.assertWordsFit(place: String) {
        val words = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(words.isNotEmpty(), "No words at $place")
        runOnIdle {
            for (node in words) {
                val layouts = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                val layout = layouts.single()
                assertFalse(
                    layout.truncatesLunaLabel(),
                    "“${layout.layoutInput.text}” is cut off at $place",
                )
            }
        }
    }
}
