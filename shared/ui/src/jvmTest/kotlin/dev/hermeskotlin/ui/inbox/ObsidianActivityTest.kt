package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.chat.ClarifyQuestion
import dev.hermeskotlin.core.chat.InputRequest
import dev.hermeskotlin.core.inbox.InboxGroups
import dev.hermeskotlin.core.inbox.InboxLayout
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.core.proactive.ProactiveBriefItem
import dev.hermeskotlin.core.proactive.ProactivePanel
import dev.hermeskotlin.core.push4.Push4OutsideApproval
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.preview.PreviewInboxActions
import dev.hermeskotlin.ui.proactive.TodayDay
import dev.hermeskotlin.ui.proactive.TodayOverviewView
import dev.hermeskotlin.ui.proactive.TodayTab
import dev.hermeskotlin.ui.proactive.TodayThing
import dev.hermeskotlin.ui.proactive.TodayToolGroups
import dev.hermeskotlin.ui.proactive.TodayWords
import dev.hermeskotlin.ui.proactive.panelRows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock

/** The Inbox and Today as one feed: what waits comes first and stays in reach, and every page keeps a labelled way in. */
@OptIn(ExperimentalTestApi::class)
class ObsidianActivityTest {
    private val now = Clock.System.now().epochSeconds
    private val ask = Push4OutsideApproval("ask", Push4OutsideApproval.SCRIPT, title = "sample --apply", detail = "Apply the sample change")

    private fun reports(count: Int) =
        List(count) { InboxRun(job = "sample", run = "report-$it", label = "Sample job", at = now, text = "Sample report $it") }

    private fun list(runs: List<InboxRun>, outside: List<Push4OutsideApproval> = emptyList()) =
        InboxUiState(runs = runs, loading = false, groups = InboxGroups(layout = InboxLayout.List), outside = outside)

    // What fills the Inbox

    @Test
    fun theInboxSaysWhyItHasNoReportsAndShowsThemWhateverElseIsWrong() {
        val idle = InboxUiState(loading = false)
        val problem = Words.Raw("sample problem")
        assertEquals(InboxReports.Loading, inboxReports(InboxUiState()))
        assertEquals(InboxReports.LoadFailed, inboxReports(idle.copy(error = problem)))
        assertEquals(InboxReports.Blocked, inboxReports(idle.copy(block = InboxBlock.PushOff)))
        assertEquals(InboxReports.None, inboxReports(idle))
        val troubled = InboxUiState(runs = reports(1), error = problem, block = InboxBlock.PushOff)
        assertEquals(InboxReports.Folders, inboxReports(troubled.copy(groups = InboxGroups(layout = InboxLayout.Folders))))
        assertEquals(InboxReports.Runs, inboxReports(troubled.copy(groups = InboxGroups(layout = InboxLayout.List))))
    }

    @Test
    fun aRequestOverAnEmptyInboxShowsItsCommandInsteadOfAllClear() = runComposeUiTest {
        val answers = mutableListOf<Pair<String, Boolean>>()
        val actions = object : InboxActions by PreviewInboxActions {
            override fun answerOutside(request: Push4OutsideApproval, allow: Boolean) {
                answers += request.id to allow
            }
        }
        setContent { Phone { Inbox(list(emptyList(), outside = listOf(ask)), actions) } }
        onNodeWithText("One thing needs you").assertIsDisplayed()
        onNodeWithText(ask.title).assertIsDisplayed()
        onNodeWithText("All clear").assertDoesNotExist()
        onNodeWithText("Allow once").performClick()
        runOnIdle { assertEquals(listOf(ask.id to true), answers) }
    }

    @Test
    fun anEmptyInboxOffersToChooseJobs() = runComposeUiTest {
        var chosen = 0
        val actions = object : InboxActions by PreviewInboxActions {
            override fun chooseJobs() {
                chosen++
            }
        }
        setContent { Phone { Inbox(InboxUiState(loading = false), actions) } }
        onNodeWithText("All clear").assertIsDisplayed()
        onNodeWithText("Choose jobs").performScrollTo().performClick()
        runOnIdle { assertEquals(1, chosen) }
    }

    @Test
    fun aBlockedEmptyInboxLeadsToSettingsInsteadOfAllClear() = runComposeUiTest {
        var settings = 0
        setContent { Phone { Inbox(InboxUiState(loading = false, block = InboxBlock.PushOff), onOpenSettings = { settings++ }) } }
        onNodeWithText("Nothing here yet").assertIsDisplayed()
        onNodeWithText("All clear").assertDoesNotExist()
        onNodeWithText("Open Settings").performScrollTo().performClick()
        runOnIdle { assertEquals(1, settings) }
    }

    // What waits stays in reach

    @Test
    fun aRequestThatArrivesWhileTheListIsAtItsTopIsInView() = runComposeUiTest {
        var outside by mutableStateOf(emptyList<Push4OutsideApproval>())
        val runs = reports(40)
        setContent { Phone { Inbox(list(runs, outside)) } }
        onNodeWithText(runs.first().text, useUnmergedTree = true).assertIsDisplayed()
        runOnIdle { outside = listOf(ask) }
        onNodeWithText(ask.title).assertIsDisplayed()
    }

    @Test
    fun whatWaitsIsOneTapAwayFromFurtherDown() = runComposeUiTest {
        val runs = reports(60)
        setContent { Phone { Inbox(list(runs, listOf(ask))) } }
        onNodeWithText(ask.title).assertIsDisplayed()
        onNodeWithContentDescription("Needs you, 1").assertDoesNotExist()
        onNode(hasScrollToIndexAction()).performScrollToKey(runs.last().key)
        onNodeWithContentDescription("Needs you, 1").assertIsDisplayed().performClick()
        onNodeWithText(ask.title).assertIsDisplayed()
        onNodeWithContentDescription("Needs you, 1").assertDoesNotExist()
    }

    @Test
    fun denyingAndAllowingWeighTheSame() = runComposeUiTest {
        val answers = mutableListOf<String>()
        setContent {
            Phone {
                LunaNeedsYouCard(
                    LunaNeedsYouItem("sample", "Example chat", null, null, approval = true, command = "sample --apply"),
                    onDeny = { answers += "deny" }, onAllow = { answers += "allow" }, onOpen = null,
                )
            }
        }
        val deny = onNodeWithText("Deny").fetchSemanticsNode().boundsInRoot
        val allow = onNodeWithText("Allow once").fetchSemanticsNode().boundsInRoot
        assertEquals(deny.width, allow.width, absoluteTolerance = 1f)
        assertTrue(deny.height >= 48f && allow.height >= 48f, "Answers of ${deny.height} and ${allow.height}")
        onNodeWithText("Deny").performClick()
        onNodeWithText("Allow once").performClick()
        runOnIdle { assertEquals(listOf("deny", "allow"), answers) }
    }

    @Test
    fun aRequestThatWasAnsweredLeavesThePageAndTheLineUnderItsName() = runComposeUiTest {
        var outside by mutableStateOf(listOf(ask))
        setContent { Phone { Inbox(list(reports(2), outside)) } }
        onNodeWithText("One thing needs you").assertIsDisplayed()
        runOnIdle { outside = emptyList() }
        onNodeWithText(ask.title).assertDoesNotExist()
        onNodeWithText("2 new reports").assertIsDisplayed()
    }

    @Test
    fun aQuestionIsAnsweredOnItsPaneWithAChoiceOrInOnesOwnWords() = runComposeUiTest {
        val answers = mutableListOf<List<String>>()
        showQuestion(ClarifyQuestion(qid = null, question = "Which sample?", choices = listOf("The first", "The second"))) { answers.add(it) }
        onNodeWithText("Which sample?").assertIsDisplayed()
        onNodeWithText("The second").performClick()
        onNodeWithText("Type an answer").performClick()
        onNodeWithText("Send").assertIsNotEnabled()
        onNode(hasSetTextAction()).performTextInput("Neither")
        onNodeWithText("Send").performClick()
        runOnIdle { assertEquals(listOf(listOf("The second"), listOf("Neither")), answers) }
    }

    @Test
    fun aQuestionWithSeveralAnswersSendsThemTogetherInItsOwnOrder() = runComposeUiTest {
        val answers = mutableListOf<List<String>>()
        showQuestion(ClarifyQuestion(qid = null, question = "Which samples?", choices = listOf("One", "Two", "Three"), multiSelect = true)) { answers.add(it) }
        onNodeWithText("Three").performClick()
        onNodeWithText("One").performClick()
        runOnIdle { assertTrue(answers.isEmpty()) }
        onNodeWithText("Send").performClick()
        runOnIdle { assertEquals(listOf(listOf("One", "Three")), answers) }
    }

    // Several reports at once

    @Test
    fun severalReportsArePickedAndMarkedReadTogether() = runComposeUiTest {
        val marked = mutableListOf<Pair<String, Boolean>>()
        val opened = mutableListOf<String>()
        val actions = object : InboxActions by PreviewInboxActions {
            override fun open(run: InboxRun) {
                opened += run.key
            }

            override fun setRead(run: InboxRun, read: Boolean) {
                marked += run.key to read
            }
        }
        val runs = reports(3)
        setContent { Phone { Inbox(list(runs), actions) } }
        onNodeWithContentDescription("Inbox options").performClick()
        onNodeWithText("Select several").performScrollTo().performClick()
        onNodeWithText("Mark read").assertIsNotEnabled()
        onNodeWithText(runs.first().text).performClick()
        onNodeWithText(runs.last().text).performClick()
        onNodeWithText("2 selected").assertIsDisplayed()
        onNodeWithText("Mark read").performClick()
        runOnIdle {
            assertEquals(listOf(runs.first().key to true, runs.last().key to true), marked)
            assertTrue(opened.isEmpty(), "A tap opened $opened")
        }
        onNodeWithText("2 selected").assertDoesNotExist()
    }

    // Rows

    @Test
    fun aFailedReportSaysSoInWords() = runComposeUiTest {
        val failed = InboxRun(job = "sample", run = "report", label = "Sample job", status = InboxRun.FAILED, at = now, text = "Sample output")
        setContent { Phone { Inbox(list(listOf(failed))) } }
        onNodeWithText("Failed: ", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun aFolderKeepsItsWholeNameOnANarrowPhoneAt150Percent() = runComposeUiTest {
        val name = "Renew the TLS certificates"
        val run = InboxRun(job = "tls", run = "report", label = name, at = now, text = "Sample report")
        val state = InboxUiState(runs = listOf(run), loading = false, groups = InboxGroups(layout = InboxLayout.Folders))
        setContent { Phone(widthDp = 320, fontScale = 1.5f) { Inbox(state) } }
        val title = onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed()
        val layout = title.layout()
        assertFalse(layout.hasVisualOverflow, "Cut to ${layout.size} by ${layout.layoutInput.constraints}")
        assertEquals(name.length, layout.getLineEnd(layout.lineCount - 1, visibleEnd = true))
        onNodeWithText("1 report", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun aFeedGroupsByLocalDayInTheOrderItComes() {
        val times = listOf(now, now, now - 2 * DAY, now - 4 * DAY, now - 4 * DAY)
        val days = lunaFeedDays(times) { it }
        assertEquals(listOf(2, 1, 2), days.map { it.second.size })
        assertEquals(times, days.flatMap { it.second })
        assertEquals(days.size, days.distinctBy { it.first }.size)
    }

    // A labelled way into every page

    @Test
    fun theInboxsOtherPagesAreNamedInItsOptions() = runComposeUiTest {
        val opened = mutableListOf<String>()
        val actions = object : InboxActions by PreviewInboxActions {
            override fun chooseJobs() {
                opened += "jobs"
            }

            override fun openGroups() {
                opened += "groups"
            }
        }
        setContent { Phone { Inbox(list(reports(3)), actions) } }
        onNodeWithContentDescription("Inbox options").performClick()
        onNodeWithText("Choose jobs").assertIsDisplayed()
        onNodeWithText("Folders and groups").performClick()
        runOnIdle { assertEquals(listOf("groups"), opened) }
    }

    @Test
    fun everyPageOfTodayIsInOneGroup() {
        val tabs = TodayToolGroups.flatMap { it.tabs }
        assertEquals(TodayTab.entries.toSet(), tabs.toSet())
        assertEquals(TodayTab.entries.size, tabs.size)
    }

    @Test
    fun todaysRowsOpenTheirOwnPage() = runComposeUiTest {
        val opened = mutableListOf<TodayTab>()
        setContent { Phone { TodayOverviewView(TodayDay(minute = 600), onOpen = { opened += it }, brief = {}) } }
        onNodeWithText("Planning").performScrollTo().assertIsDisplayed()
        onNodeWithText("Goals").performScrollTo().performClick()
        onNodeWithText("Panels").performScrollTo().performClick()
        runOnIdle { assertEquals(listOf(TodayTab.Goals, TodayTab.Panels), opened) }
    }

    @Test
    fun whatHermesDidTodayOpensWhereItIsRead() = runComposeUiTest {
        val reports = mutableListOf<String>()
        val pages = mutableListOf<TodayTab>()
        val done = listOf(
            TodayThing("report", 440, "Sample job", "Sample report", report = "default/sample/report"),
            TodayThing("brief", 420, "Sample brief", report = "default/brief/report", isBrief = true),
        )
        setContent { Phone { TodayOverviewView(TodayDay(minute = 600, done = done), onOpen = { pages += it }, brief = {}, onOpenReport = { reports += it }) } }
        onNodeWithText("Sample job").performScrollTo().performClick()
        onNodeWithText("Sample brief").performScrollTo().performClick()
        runOnIdle {
            assertEquals(listOf("default/sample/report"), reports)
            assertEquals(listOf(TodayTab.Brief), pages)
        }
    }

    @Test
    fun todaySaysHowMuchIsLeftAndWhatComesNext() = runComposeUiTest {
        val item = ProactiveBriefItem("Sample meeting", time = "14:00")
        val meeting = TodayThing("item", 840, item.title, item = item)
        // A job runs without the user, so it isn't one of the things left.
        var day by mutableStateOf(TodayDay(minute = 600, ahead = listOf(meeting, TodayThing("job", 1_200, "Sample job"))))
        setContent { Phone { TodayWords(day) } }
        onNodeWithText("One thing left. Next is Sample meeting at ", substring = true).assertIsDisplayed()
        runOnIdle { day = TodayDay(minute = 900, gone = listOf(meeting)) }
        onNodeWithText("Nothing left for today.").assertIsDisplayed()
        runOnIdle { day = TodayDay(minute = 900) }
        onNodeWithText("Nothing is planned for the rest of the day.").assertIsDisplayed()
    }

    @Test
    fun panelsKeepTheirOrderAsNumbersPairUp() {
        val panels = listOf("stat", "stat", "list", "stat", "table", "stat", "stat", "stat").mapIndexed { i, kind -> ProactivePanel("panel-$i", "Panel $i", kind) }
        val rows = panelRows(panels, columns = 2)
        assertEquals(panels, rows.flatten())
        assertEquals(listOf(2, 1, 1, 1, 2, 1), rows.map { it.size })
        assertEquals(panels.map { listOf(it) }, panelRows(panels, columns = 1))
    }

    @Composable
    private fun Inbox(state: InboxUiState, actions: InboxActions = PreviewInboxActions, onOpenSettings: () -> Unit = {}) {
        Column { InboxView(state, actions, onBack = {}, onOpenSettings = onOpenSettings, needs = emptyList()) }
    }

    /** One question of a chat on its pane, as the top of the Inbox has it. */
    private fun ComposeUiTest.showQuestion(question: ClarifyQuestion, onAnswer: (List<String>) -> Unit) = setContent {
        val item = LunaNeedsYouItem(
            "sample", "Example chat", "chat", null, approval = false, detail = question.question, ask = InputRequest.Clarify("sample", listOf(question)),
        )
        Phone { LunaNeedsYouCard(item, onDeny = {}, onAllow = {}, onOpen = {}, onAnswer = onAnswer) }
    }

    @Composable
    private fun Phone(widthDp: Int = 360, fontScale: Float = 1f, content: @Composable () -> Unit) {
        hermesTheme(AccentPalette.Moonlight)(MoonlightNight) {
            CompositionLocalProvider(LocalDesktopLayout provides false, LocalDensity provides Density(1f, fontScale)) {
                Box(Modifier.size(widthDp.dp, 640.dp)) { content() }
            }
        }
    }

    private fun SemanticsNodeInteraction.layout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    private companion object {
        const val DAY = 86_400L
    }
}
