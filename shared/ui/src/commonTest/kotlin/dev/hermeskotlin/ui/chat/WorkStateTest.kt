package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.core.chat.BackgroundProcess
import dev.hermeskotlin.core.chat.SubagentStatus
import dev.hermeskotlin.designsystem.components.PhaseTone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a step is worded as, and the moon each state of a piece of work wears. */
class WorkStateTest {

    @Test
    fun aToolIsWordedAsTheKindOfWorkItDoes() {
        assertEquals(StepWork.Run, stepWork("terminal"))
        assertEquals(StepWork.Run, stepWork("execute_code"))
        assertEquals(StepWork.Read, stepWork("read_file"))
        assertEquals(StepWork.Edit, stepWork("patch"))
        assertEquals(StepWork.Search, stepWork("session_search"))
        assertEquals(StepWork.ReadPage, stepWork("web_extract"))
        assertEquals(StepWork.Delegate, stepWork("delegate_task"))
    }

    @Test
    fun openingAPageIsNotTheSameAsUsingTheBrowserOnIt() {
        assertEquals(StepWork.OpenPage, stepWork("browser_navigate"))
        assertEquals(StepWork.UseBrowser, stepWork("browser_click"))
        assertEquals(StepWork.UseBrowser, stepWork("browser_type"))
    }

    @Test
    fun aToolNobodyHasWordsForIsSaidByItsName() {
        assertEquals(StepWork.Other, stepWork("weather_station"))
        assertEquals(StepWork.Other, stepWork(""))
    }

    @Test
    fun onlyWhatWaitsForTheUserIsCopperAndOnlyWhatRunsIsHalf() {
        for (state in WorkState.entries) {
            val mark = state.mark()
            assertEquals(state == WorkState.NeedsYou, mark.tone == PhaseTone.NeedsYou, "$state")
            assertEquals(state == WorkState.UnderWay, mark.tone == PhaseTone.Working, "$state")
            assertEquals(state == WorkState.UnderWay, mark.lit == 0.5f, "$state")
        }
    }

    @Test
    fun aSubagentThatStoppedShortIsNotShownAsDone() {
        assertEquals(1f, SubagentStatus.Done.workState().mark().lit)
        for (status in listOf(SubagentStatus.Failed, SubagentStatus.Interrupted, SubagentStatus.Queued)) {
            assertEquals(0f, status.workState().mark().lit, "$status")
        }
        assertTrue(SubagentStatus.entries.filter { it.live }.all { it.workState() == WorkState.Waiting || it.workState() == WorkState.UnderWay })
    }

    @Test
    fun aProcessIsShownAsDoneOnlyWhenItEndedWell() {
        fun ended(exitCode: Int?) = BackgroundProcess(
            id = "proc_1", command = "fixture build", cwd = null, pid = null, running = false, uptimeSeconds = null, exitCode = exitCode, output = "",
        )
        assertEquals(WorkState.Done, ended(0).workState())
        assertEquals(WorkState.Failed, ended(2).workState())
        assertEquals(WorkState.Failed, ended(-15).workState())
        assertEquals(WorkState.Unknown, ended(null).workState())
        assertEquals(WorkState.UnderWay, ended(null).copy(running = true).workState())
    }
}
