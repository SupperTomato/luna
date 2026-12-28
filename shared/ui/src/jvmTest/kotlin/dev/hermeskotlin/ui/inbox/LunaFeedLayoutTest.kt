package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.inbox.InboxGroups
import dev.hermeskotlin.core.inbox.InboxLayout
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.core.proactive.ProactiveBrief
import dev.hermeskotlin.core.proactive.ProactiveBriefItem
import dev.hermeskotlin.core.proactive.ProactiveBriefPlan
import dev.hermeskotlin.core.proactive.ProactiveBriefSection
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.preview.PageSamples
import dev.hermeskotlin.ui.preview.PreviewInboxActions
import dev.hermeskotlin.ui.sessions.ScheduledActions
import dev.hermeskotlin.ui.proactive.BriefStateView
import dev.hermeskotlin.ui.proactive.BriefTabState
import dev.hermeskotlin.ui.sessions.ScheduledView
import dev.hermeskotlin.ui.sessions.SidebarFrame
import dev.hermeskotlin.ui.shell.LunaDockPlace
import dev.hermeskotlin.ui.shell.LunaDockReserve
import dev.hermeskotlin.ui.shell.LunaHomeDock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock

@OptIn(ExperimentalTestApi::class)
class LunaFeedLayoutTest {
    @Test
    fun aScriptOnlyFireShowsItsStatusWithoutOfferingAMissingChat() = runComposeUiTest {
        val script = dev.hermeskotlin.core.sessions.SessionSummary(
            id = "cron_output:night:latest", source = "cron_output", title = "FAILED: no output file",
        )
        val jobs = PageSamples.scheduled(open = true).copy(runs = listOf(script))
        setContent {
            Phone {
                ScheduledView(jobs, JobActions { _, _ -> }, selectedId = null, onBack = {}, onOpenRun = { error("No session") })
            }
        }
        onNodeWithText("FAILED: no output file").assertIsDisplayed().assertHasNoClickAction()
    }


    @Test
    fun scriptPreviewShowsTheStatusAndPayloadInsteadOfTheCronHeader() = runComposeUiTest {
        val script = dev.hermeskotlin.core.sessions.SessionSummary(
            id = "cron_output:abc:latest", source = "cron_output",
            title = "COMPLETED · # Cron Job: Patch check **Job ID:** abc **Run Time:** 2026-12-27 11:38:13 **Mode:** no_agent (script) --- Patch verified: 12ab",
        )
        val jobs = PageSamples.scheduled(open = true).copy(runs = listOf(script))
        setContent {
            Phone {
                ScheduledView(jobs, JobActions { _, _ -> }, selectedId = null, onBack = {}, onOpenRun = { error("No session") })
            }
        }
        onNodeWithText("COMPLETED · Patch verified: 12ab").assertIsDisplayed().assertHasNoClickAction()
    }

    @Test
    fun scheduledHeaderDoesNotPromiseAChatForEveryRun() = runComposeUiTest {
        val jobs = PageSamples.scheduled(open = false).let { it.copy(jobs = it.jobs.take(1)) }
        setContent {
            Phone {
                ScheduledView(jobs, JobActions { _, _ -> }, selectedId = null, onBack = {}, onOpenRun = {})
            }
        }
        onNodeWithText("1 job").assertIsDisplayed()
    }

    @Test
    fun scheduledNamesFitAtDefaultScale() = scheduledNamesFit(1f)

    @Test
    fun scheduledNamesFitAt130Percent() = scheduledNamesFit(1.3f)

    private fun scheduledNamesFit(fontScale: Float) = runComposeUiTest {
        val changed = mutableListOf<Pair<String, Boolean>>()
        val jobs = PageSamples.scheduled(open = false)
        setContent {
            Phone(fontScale) {
                ScheduledView(jobs, JobActions { id, paused -> changed += id to paused }, selectedId = null, onBack = {}, onOpenRun = {})
            }
        }
        val names = listOf("Morning server check", "Renew the TLS certificates")
        val ids = names.map { name -> jobs.jobs.first { it.displayName == name }.id }
        for ((id, name) in ids.zip(names)) {
            onNode(hasScrollToIndexAction()).performScrollToKey(id)
            val title = onNodeWithText(name, useUnmergedTree = true)
            title.assertIsDisplayed()
            val layout = title.layout()
            val lastLine = layout.lineCount - 1
            val context = "at $fontScale for $name (size ${layout.size}, constraints ${layout.layoutInput.constraints})"
            assertFalse(layout.isLineEllipsized(lastLine), "Ellipsis $context")
            assertEquals(name.length, layout.getLineEnd(lastLine, visibleEnd = true), "Clipped text $context")
            assertTrue(layout.getLineBottom(lastLine) <= layout.size.height + 1f, "Clipped height $context")
            val rightEdge = (0..lastLine).maxOf(layout::getLineRight)
            assertTrue(rightEdge <= layout.size.width + 1f, "Clipped width $context, right edge $rightEdge")
        }
        // The one that broke says so in its row.
        onNodeWithText("Last run failed", useUnmergedTree = true).assertIsDisplayed()
        // Holding a row offers to pause its job.
        onNode(hasScrollToIndexAction()).performScrollToKey(ids.first())
        onNodeWithText(names.first()).performTouchInput { longClick() }
        onNodeWithText("Pause").performClick()
        runOnIdle { assertEquals(listOf(ids.first() to true), changed) }
    }

    @Test
    fun oneDayKeepsReportsLazyAndTheLastReportReachesTheDock() = runComposeUiTest {
        val at = Clock.System.now().epochSeconds
        val runs = List(200) { InboxRun(job = "sample", run = "report-$it", label = "Sample job", at = at, text = "Sample report $it") }
        val list = LazyListState()
        var dockPlace: LunaDockPlace? = null
        setContent {
            Phone {
                SidebarFrame { footer ->
                    Column(Modifier.fillMaxSize().padding(bottom = LunaDockReserve)) {
                        InboxView(InboxUiState(runs = runs, loading = false, groups = InboxGroups(layout = InboxLayout.List)),
                            PreviewInboxActions, onBack = {}, onOpenSettings = {}, runsList = list, needs = emptyList())
                    }
                    LunaHomeDock(LunaDockPlace.Inbox, 2, { dockPlace = it }, {}, {}, {}, footer.align(Alignment.BottomCenter))
                }
            }
        }
        runOnIdle {
            assertTrue(list.layoutInfo.visibleItemsInfo.any { it.key == runs.first().key })
            assertTrue(list.layoutInfo.visibleItemsInfo.size < 20)
        }
        onNodeWithText("Sample report 150", useUnmergedTree = true).assertDoesNotExist()
        onNode(hasScrollToIndexAction()).performScrollToKey(runs.last().key)
        val last = onNodeWithText(runs.last().text, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val home = onNodeWithContentDescription("Chats").assertIsDisplayed()
        val homeBounds = home.fetchSemanticsNode().boundsInRoot
        val ask = onNodeWithText("Ask or find anything").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(last.bottom < ask.top)
        assertTrue(ask.top - last.bottom < homeBounds.height * 2, "Excess gap above the bar")
        home.performClick()
        runOnIdle { assertEquals(LunaDockPlace.Chats, dockPlace) }
    }

    @Test
    fun foldersKeepTheirOwnLazyKeys() = runComposeUiTest {
        val at = Clock.System.now().epochSeconds
        val runs = List(60) { InboxRun(job = "job-$it", run = "sample", label = "Sample job $it", at = at) }
        val state = InboxUiState(runs = runs, loading = false, groups = InboxGroups(layout = InboxLayout.Folders))
        setContent {
            Phone {
                Column { InboxView(state, PreviewInboxActions, onBack = {}, onOpenSettings = {}, needs = emptyList()) }
            }
        }
        val folder = state.folders.last()
        onNodeWithText(folder.label, useUnmergedTree = true).assertDoesNotExist()
        onNode(hasScrollToIndexAction()).performScrollToKey(folder.filter.key)
        onNodeWithText(folder.label, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun longApprovalCommandsExpandWithoutAnswering() = runComposeUiTest {
        val command = (1..7).joinToString("\n") { "sample line $it" }
        var answers = 0
        setContent {
            Phone {
                LunaNeedsYouCard(
                    LunaNeedsYouItem("sample", "Example chat", null, null, approval = true, command = command),
                    onDeny = { answers++ }, onAllow = { answers++ }, onOpen = { answers++ },
                )
            }
        }
        val commandText = onNodeWithText(command, useUnmergedTree = true)
        assertTrue(commandText.layout().hasVisualOverflow)
        onNodeWithText("Show full command").performClick()
        assertEquals(7, commandText.layout().lineCount)
        assertFalse(commandText.layout().hasVisualOverflow)
        onNodeWithText("Show less").performClick()
        assertTrue(commandText.layout().hasVisualOverflow)
        runOnIdle { assertEquals(0, answers) }
    }

    @Test
    fun todayShowsDecisionsAndAShortPreviewWithTheWholeBriefOneTapAway() = runComposeUiTest {
        val brief = ProactiveBrief(sections = listOf(
            ProactiveBriefSection("today", "Today", (1..4).map { ProactiveBriefItem("Brief item $it") }),
            ProactiveBriefSection("needs", "Needs you", listOf(ProactiveBriefItem("A decision", kind = "decision"))),
        ))
        var preview by mutableStateOf(true)
        setContent {
            Phone {
                BriefStateView(
                    BriefTabState.Ready(CronJob("sample"), brief), ProactiveBriefPlan(), problem = null,
                    onPlan = {}, onCreate = {}, onRetry = {}, onRefresh = {}, onDoIt = { _, _ -> }, onDiscuss = { _, _ -> },
                    onReadAll = { preview = false }.takeIf { preview },
                )
            }
        }
        onNodeWithText("A decision").assertIsDisplayed()
        onNodeWithText("Brief item 3").assertIsDisplayed()
        onNodeWithText("Brief item 4").assertDoesNotExist()
        onNodeWithText("Read the whole brief").performClick()
        onNodeWithText("Brief item 4").assertIsDisplayed()
    }

    @Composable
    private fun Phone(fontScale: Float = 1f, content: @Composable () -> Unit) {
        hermesTheme(AccentPalette.Moonlight)(MoonlightNight) {
            CompositionLocalProvider(LocalDesktopLayout provides false, LocalDensity provides Density(1f, fontScale)) {
                Box(Modifier.size(360.dp, 640.dp)) { content() }
            }
        }
    }

    private fun SemanticsNodeInteraction.layout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    private class JobActions(private val change: (String, Boolean) -> Unit) : ScheduledActions {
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
        override fun setPaused(jobId: String, paused: Boolean) = change(jobId, paused)
    }
}
