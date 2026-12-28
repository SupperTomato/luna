package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Info
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.preview.PageSamples
import dev.hermeskotlin.ui.sessions.ScheduledActions
import dev.hermeskotlin.ui.sessions.ScheduledUiState
import dev.hermeskotlin.ui.sessions.ScheduledView
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The workspace pages as a small phone draws them: what lines up, what drops below, and what stays in reach. */
@OptIn(ExperimentalTestApi::class)
class ObsidianWorkspaceLayoutTest {
    private val locale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() { Locale.setDefault(locale) }

    @Test
    fun aPageThatCouldNotLoadSaysWhyAndTriesAgain() = phone {
        var tries = 0
        // The page scrolls, so what's in it mustn't scroll by itself: that can't be measured, and ended the app.
        setPhoneContent { AdminScaffold("Sample page", onBack = {}) { AdminLoadError(AdminNotice(raw = LONG_FACT, error = true), onRetry = { tries++ }) } }
        onNodeWithText("Couldn’t load this page").assertIsDisplayed()
        onNodeWithText(LONG_FACT).assertIsDisplayed()
        onNodeWithText("Try again").assertHasClickAction().performClick()
        runOnIdle { assertEquals(1, tries) }
    }

    @Test
    fun theHubFindsAPartByWhatItDoesAndOpensIt() = phone {
        var opened: AdminSection? = null
        setPhoneContent { AdminHubView("Sample gateway", onBack = {}, onOpen = { opened = it }) }
        onNode(hasSetTextAction()).performTextInput("oauth servers")
        onNodeWithText("Logs").assertDoesNotExist()
        onNodeWithText("MCP servers").assertIsDisplayed().performClick()
        runOnIdle { assertEquals(AdminSection.Mcp, opened) }
        onNode(hasSetTextAction()).performTextClearance()
        onNodeWithText("Logs").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theHubSaysWhenNothingMatches() = phone {
        setPhoneContent { AdminHubView("Sample gateway", onBack = {}, onOpen = {}) }
        onNode(hasSetTextAction()).performTextInput("zzz")
        onNodeWithText("Nothing matches “zzz”.").assertIsDisplayed()
    }

    @Test
    fun theBackArrowsTipStandsOnTheMarginThePanesWordsStartAt() = phone {
        setPhoneContent {
            AdminScaffold("Sample page", onBack = {}) { LunaHermesCard(Modifier.testTag("card")) { AdminValueRow("Version", "1.2.3") } }
        }
        val arrow = onNodeWithContentDescription("Back", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val card = onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        assertEquals(PageCardSide.value, card.left, 0.5f)
        assertEquals(PageGutter.value, bounds("Version").left, 0.5f)
        // The arrow is drawn 72 of its glyph's 256 units in.
        assertEquals(PageGutter.value, arrow.left + arrow.width * 72 / 256, 1f)
    }

    @Test
    fun aRowStandsOnThePagesMarginAndSaysItsStateUnderItsName() = phone {
        var opened = 0
        setPhoneContent { AdminScaffold("Sample page", onBack = {}) { AdminRow("Sample server", LONG_FACT, seed = "sample", onClick = { opened++ }) } }
        assertEquals(PageCardSide.value + AdminWorldWords.value, bounds("Sample server").left, 0.5f)
        assertEquals(bounds("Sample server").left, bounds(LONG_FACT).left, 0.5f)
        assertTrue(bounds(LONG_FACT).top >= bounds("Sample server").bottom)
        onNodeWithText("Sample server").assertHasClickAction().performClick()
        runOnIdle { assertEquals(1, opened) }
    }

    @Test
    fun aQuestionBeforeAChangeRunsItFromItsOwnKeyAlone() = phone {
        var runs = 0
        val confirm = AdminConfirmState()
        setPhoneContent {
            AdminScaffold("Sample page", onBack = {}) { AdminDangerWords("Take it away", onClick = { confirm.ask(AdminAsk("Take the sample away?", LONG_FACT, "Yes, take it", destructive = true) { runs++ }) }) }
            AdminConfirmSheet(confirm)
        }
        onNodeWithText("Take it away").performClick()
        waitUntil { onAllNodesWithText("Take the sample away?").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(LONG_FACT).assertIsDisplayed()
        runOnIdle { assertEquals(0, runs) }
        onNodeWithText("Yes, take it").performClick()
        runOnIdle { assertEquals(1, runs) }
    }

    @Test
    fun aShortFactSitsBesideItsNameAndALongOneUnderIt() = phone {
        setPhoneContent {
            Column {
                AdminValueRow("Version", "1.2.3")
                AdminValueRow("Release notes", LONG_FACT)
            }
        }
        assertTrue(bounds("1.2.3").top < bounds("Version").bottom)
        assertTrue(bounds("1.2.3").left >= bounds("Version").right)
        assertTrue(bounds(LONG_FACT).top >= bounds("Release notes").bottom)
    }

    @Test
    fun aFactKeepsItsPlaceWhenTheLanguageReadsRightToLeft() = phone {
        setPhoneContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { AdminValueRow("Version", "1.2.3") }
        }
        assertTrue(bounds("1.2.3").right <= bounds("Version").left)
    }

    @Test
    fun anItemsControlsDropBelowItsWordsOnlyWhenTheyWouldSqueezeThem() = phone {
        setPhoneContent {
            Column {
                AdminItemRow("One control", LONG_FACT) { IconButton(Glyphs.Pencil, contentDescription = "Edit one", onClick = {}) }
                AdminItemRow("Four controls", "Sample facts") {
                    for (i in 1..3) IconButton(Glyphs.Pencil, contentDescription = "Edit $i", onClick = {})
                    AdminSwitch("Turn on four controls", checked = false, onCheckedChange = {})
                }
            }
        }
        val one = onNodeWithContentDescription("Edit one").fetchSemanticsNode().boundsInRoot
        assertTrue(one.left >= bounds(LONG_FACT).right)
        val below = onNodeWithContentDescription("Turn on four controls").assertIsOff().fetchSemanticsNode().boundsInRoot
        assertTrue(below.top >= bounds("Sample facts").bottom)
        assertTrue(below.right <= PHONE_WIDTH)
    }

    @Test
    fun aNoticesButtonDropsUnderItsWordsWhenThereIsNoRoomBesideThem() = phone {
        setPhoneContent {
            LunaHermesNotice(Glyphs.Info, LONG_FACT, LunaHermesTone.Info) { Button("Open the sample settings", onClick = {}, size = ButtonSize.Small) }
        }
        assertTrue(bounds("Open the sample settings").top >= bounds(LONG_FACT).bottom)
    }

    @Test
    fun jobsAreListedUnderHowOftenTheyRunWithTheFailedOneFirst() = phone {
        setPhoneContent { ScheduledView(PageSamples.scheduled(open = false), NoJobActions, selectedId = null, onBack = {}, onOpenRun = {}) }
        val order = listOf("Daily", "Morning server check", "Now and then", "Renew the TLS certificates").map { bounds(it).top }
        assertEquals(order.sorted(), order)
    }

    @Test
    fun jobsThatAllRunAlikeNeedNoHeading() = phone {
        val jobs = PageSamples.scheduled(open = false).let { it.copy(jobs = it.jobs.take(1)) }
        setPhoneContent { ScheduledView(jobs, NoJobActions, selectedId = null, onBack = {}, onOpenRun = {}) }
        onNodeWithText("Morning server check").assertIsDisplayed()
        onNodeWithText("Daily").assertDoesNotExist()
    }

    @Test
    fun pausingTheTopJobMovesItsRowAndNotTheList() = phone {
        var state by mutableStateOf(ScheduledUiState(jobs = List(12) { CronJob("job-$it", name = "Sample job $it", scheduleDisplay = "0 9 * * *") }, loading = false))
        setPhoneContent { ScheduledView(state, NoJobActions, selectedId = null, onBack = {}, onOpenRun = {}) }
        onNodeWithText("Sample job 0").assertIsDisplayed()
        runOnIdle { state = state.copy(jobs = state.jobs.map { if (it.id == "job-0") it.copy(state = "paused") else it }) }
        // A lazy list follows its first row by key, which here went to the end of the list.
        onNodeWithText("Sample job 1").assertIsDisplayed()
    }

    @Test
    fun aHeldJobOnlyOpensWhileAChangeIsOnItsWay() = phone {
        setPhoneContent { ScheduledView(PageSamples.scheduled(open = false).copy(busy = true), NoJobActions, selectedId = null, onBack = {}, onOpenRun = {}) }
        onNodeWithText("Morning server check").performTouchInput { longClick() }
        onNodeWithText("Open").assertIsDisplayed()
        onNodeWithText("Pause").assertDoesNotExist()
    }

    private fun phone(block: ComposeUiTest.() -> Unit) {
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, 720f), density = SmallPhone) { block() }
    }

    private fun ComposeUiTest.setPhoneContent(content: @Composable () -> Unit) {
        setContent {
            ProvideAppLanguage("en") {
                CompositionLocalProvider(LocalDesktopLayout provides false, LocalDensity provides SmallPhone) {
                    hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) { Column(Modifier.fillMaxSize()) { content() } }
                }
            }
        }
    }

    private fun ComposeUiTest.bounds(text: String): Rect = onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private object NoJobActions : ScheduledActions {
        override fun refresh() = Unit
        override fun newJob() = Unit
        override fun openJob(jobId: String) = Unit
        override fun closeJob() = Unit
        override fun editJob() = Unit
        override fun runNow() = Unit
        override fun togglePaused() = Unit
        override fun askDelete() = Unit
        override fun cancelDelete() = Unit
        override fun deleteJob() = Unit
    }
}

private const val PHONE_WIDTH = 320f

private val SmallPhone = Density(1f, fontScale = 1f)

private const val LONG_FACT = "The sample gateway answered, but this demonstration page needs a newer version than the one it runs."
