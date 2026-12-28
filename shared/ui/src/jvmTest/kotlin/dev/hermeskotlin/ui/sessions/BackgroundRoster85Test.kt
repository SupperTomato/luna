package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.chat.BackgroundEntry
import dev.hermeskotlin.core.chat.BackgroundPhase
import dev.hermeskotlin.core.chat.BackgroundRoster
import dev.hermeskotlin.core.chat.BackgroundWork
import dev.hermeskotlin.core.chat.SubagentRow
import dev.hermeskotlin.core.chat.SubagentStatus
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.ui.ProvideAppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class BackgroundRoster85Test {
    private val tip = SessionSummary("tip", title = "Reference pages", lineageIds = listOf("older", "tip"))
    private val child = SubagentRow(key = "child", goal = "Check headings", status = SubagentStatus.Queued)
    private val parent = SubagentRow(key = "root", goal = "Check links", status = SubagentStatus.Running, children = listOf(child))
    private val roster = BackgroundRoster(BackgroundPhase.Ready, mapOf(
        "older" to BackgroundEntry(BackgroundWork(subagents = 1), listOf(parent)),
        "tip" to BackgroundEntry(BackgroundWork(processes = 2)),
        "unlisted" to BackgroundEntry(BackgroundWork(processes = 1)),
    ))

    @Test
    fun backgroundOnlyMatchesRunningWithoutChangingTurnOrUnreadState() {
        val status = RowStatus(unread = true, background = roster.forSession(tip).work)
        assertTrue(AttentionFilter.Running.keeps(status))
        assertFalse(status.running)
        assertTrue(status.newReply)
        assertEquals(RowTone.Background, rowTone(status, draft = false))
    }

    @Test
    fun hidingTheSidebarClearsOnlyBackgroundWorkFromTheLastRowMarks() {
        val work = BackgroundWork(processes = 2)
        val statuses = mapOf(
            "background" to RowStatus(background = work),
            "reply" to RowStatus(unread = true, background = work),
            "turn" to RowStatus(running = true),
        )
        assertEquals(mapOf("reply" to RowStatus(unread = true), "turn" to RowStatus(running = true)), statuses.withoutBackground())
    }

    @Test
    fun opensScopedConversationFromTheRosterAndExposesNestedStatusAndRefreshAt360dp() {
        for (scheme in listOf(ColorScheme.Light, ColorScheme.Dark)) {
            runSkikoComposeUiTest(size = Size(360f, 720f), density = Density(1f)) {
                val current = mutableStateOf(roster)
                val opened = mutableListOf<String>()
                var refreshed = 0
                setContent {
                    ProvideAppLanguage("en") {
                        CompositionLocalProvider(LocalDesktopLayout provides false) {
                            HermesTheme(scheme) {
                                BackgroundWorkEntry(current.value, listOf(tip), onRefresh = { refreshed++ }, onOpen = { opened += it.id })
                            }
                        }
                    }
                }
                onNodeWithText("Background work").performClick()
                waitUntil { onAllNodesWithText("Check links").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithText("Check links").assertIsDisplayed()
                onNodeWithContentDescription("Running").assertExists()
                onNodeWithText("1 subagent, 2 shell processes").assertIsDisplayed()
                onNodeWithText("Check headings").assertIsDisplayed()
                onNodeWithText("Waiting to start", substring = true).assertExists()
                onNodeWithText("unlisted").assertExists()
                val refresh = onNodeWithContentDescription("Refresh background work").assertIsDisplayed()
                val bounds = refresh.getUnclippedBoundsInRoot()
                assertTrue(bounds.right - bounds.left >= 48.dp && bounds.bottom - bounds.top >= 48.dp && bounds.right <= 360.dp)
                refresh.performClick()
                runOnIdle { assertEquals(2, refreshed) }
                onNodeWithText("Reference pages").performClick()
                runOnIdle { assertEquals(listOf("tip"), opened) }
                onNodeWithText("Background work").performClick()
                runOnIdle { current.value = BackgroundRoster(BackgroundPhase.Stale) }
                onNodeWithText("Check headings").assertDoesNotExist()
                onNodeWithText("Refresh to check what’s still running.").assertExists()
                runOnIdle { current.value = BackgroundRoster(BackgroundPhase.Ready) }
                onNodeWithText("No background work in this profile.").assertExists()
                runOnIdle { current.value = BackgroundRoster(BackgroundPhase.Failed) }
                onNodeWithText("Couldn’t check background work. Try refreshing.").assertExists()
                runOnIdle { current.value = BackgroundRoster(BackgroundPhase.Unsupported) }
                onNodeWithText("This gateway can only show background work for the open chat.").assertExists()
                runOnIdle { current.value = BackgroundRoster(BackgroundPhase.Disabled) }
                onNodeWithText("Background work").assertDoesNotExist()
            }
        }
    }
}
