package dev.hermeskotlin.ui.admin

import dev.hermeskotlin.core.admin.MaintenanceApi
import dev.hermeskotlin.core.admin.OpsArea
import dev.hermeskotlin.core.admin.OpsCatalog
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.ui.sessions.JobGroup
import dev.hermeskotlin.ui.sessions.inParts
import dev.hermeskotlin.ui.sessions.jobGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How the workspace pages sort long lists into short ones, and what their find fields match. */
class ObsidianWorkspaceTest {
    @Test
    fun aFindFieldMatchesEveryTypedWordInAnyOrder() {
        val words = arrayOf("Sample servers", "Sign in and choose the tools")
        assertTrue(workspaceFinds("", *words))
        assertTrue(workspaceFinds("   ", *words))
        assertTrue(workspaceFinds("SERVERS", *words))
        assertTrue(workspaceFinds("tools  sample", *words))
        assertFalse(workspaceFinds("tools printer", *words))
        // The catalogue writes ’ where a keyboard gives ', and a row may have no description.
        assertTrue(workspaceFinds("l'ordinateur", null, "Les dossiers de l’ordinateur"))
        assertFalse(workspaceFinds("sample", null))
    }

    @Test
    fun groupsKeepTheirOrderAndTheOrderTheirItemsCameIn() {
        val grouped = listOf("b2", "a2", "b1", "a1").inGroups(listOf('a', 'b', 'c')) { it.first() }
        assertEquals(listOf('a' to listOf("a2", "a1"), 'b' to listOf("b2", "b1")), grouped)
        assertEquals(emptyList(), emptyList<String>().inGroups(listOf('a')) { it.first() })
    }

    @Test
    fun theHubListsEveryPartOnceUntilSomethingIsTyped() {
        val parts = hub("").flatMap { it.second }
        assertEquals(AdminSection.entries.toSet(), parts.toSet())
        assertEquals(AdminSection.entries.size, parts.size)
    }

    @Test
    fun theHubLeavesOutHiddenPartsEvenWhenTheyAreLookedFor() {
        val hidden = setOf(AdminSection.Containers)
        assertFalse(AdminSection.Containers in hub("", hidden).flatMap { it.second })
        assertEquals(emptyList(), hub("containers", hidden))
    }

    @Test
    fun theHubKeepsOnlyTheGroupsWithSomethingFound() {
        assertEquals(listOf(AdminSection.Webhooks), hub("webhooks").single().second)
        assertEquals(emptyList(), hub("no such part"))
        // A group's own name shows all of it.
        val (name, parts) = AdminHubGroups.first { AdminSection.Mcp in it.second }
        val found = adminHubMatches("sample group", emptySet(), groupWords = { if (it == name) "Sample group" else "" }, words = { listOf(it.name) })
        assertEquals(listOf(name to parts), found)
    }

    @Test
    fun everyPartOfTheHubHasItsOwnMark() {
        assertEquals(AdminSection.entries.size, AdminSection.entries.map { it.icon }.distinct().size)
    }

    @Test
    fun everyOperationAreaStaysReachableInOneGroup() {
        val grouped = OpsCatalog.areas.inGroups(OpsGroup.entries) { it.first.group }
        assertEquals(OpsCatalog.areas.map { it.first }.toSet(), grouped.flatMap { (_, areas) -> areas.map { it.first } }.toSet())
        assertEquals(OpsCatalog.areas.sumOf { it.second.size }, grouped.sumOf { (_, areas) -> areas.sumOf { it.second.size } })
        assertEquals(OpsGroup.entries.toSet(), OpsArea.entries.map { it.group }.toSet())
        assertEquals(OpsArea.entries.size, OpsArea.entries.map { it.icon }.distinct().size, "Each area has its own icon")
    }

    @Test
    fun whatAnActionPrintsIsUnderTheRowItWasStartedFrom() {
        val rows = mapOf(
            MaintenanceApi.ACTION_UPDATE to MaintenanceTask.Update,
            MaintenanceApi.ACTION_RESTART to MaintenanceTask.Restart,
            MaintenanceApi.ACTION_DOCTOR to MaintenanceTask.Doctor,
            MaintenanceApi.ACTION_AUDIT to MaintenanceTask.Audit,
            MaintenanceApi.ACTION_BACKUP to MaintenanceTask.Backup,
            MaintenanceApi.ACTION_PROMPT_SIZE to MaintenanceTask.PromptSize,
            MaintenanceApi.ACTION_DUMP to MaintenanceTask.Dump,
            MaintenanceApi.ACTION_CONFIG_MIGRATE to MaintenanceTask.ConfigMigrate,
        )
        for ((action, row) in rows) assertEquals(row, maintenanceTaskOf(action), action)
        // One a newer gateway names differently is no row's: the page gives it a part of its own.
        assertNull(maintenanceTaskOf("sample-action"))
    }

    @Test
    fun aJobIsInThePartThatSaysHowOftenItRuns() {
        fun partOf(schedule: String) = CronJob("sample", scheduleDisplay = schedule).jobGroup
        assertEquals(JobGroup.Often, partOf("every 30m"))
        assertEquals(JobGroup.Often, partOf("0 */2 * * *"))
        assertEquals(JobGroup.Daily, partOf("0 9 * * *"))
        assertEquals(JobGroup.Daily, partOf("0 9,18 * * 1-5"))
        assertEquals(JobGroup.Daily, partOf("every 24h"))
        assertEquals(JobGroup.Sometimes, partOf("0 3 * * 0"))
        assertEquals(JobGroup.Sometimes, partOf("0 8 1 * *"))
        // A schedule only the gateway can read still has a place.
        assertEquals(JobGroup.Sometimes, partOf("when the tide turns"))
        assertEquals(JobGroup.Finished, daily("sample", state = "completed").jobGroup)
        // Pausing a job, or a run of it that failed, doesn't take its row to another part.
        assertEquals(JobGroup.Daily, daily("sample", state = "paused", lastStatus = "error").jobGroup)
    }

    @Test
    fun inAPartTheBrokenJobsComeFirstAndThePausedOnesLast() {
        val jobs = listOf(
            daily("on-1"),
            daily("off", state = "paused"),
            daily("failed-1", lastStatus = "error"),
            daily("done", state = "completed"),
            CronJob("often", scheduleDisplay = "every 30m"),
            daily("on-2"),
            daily("failed-2", lastStatus = "error"),
        )
        assertEquals(
            listOf(
                JobGroup.Often to listOf("often"),
                JobGroup.Daily to listOf("failed-1", "failed-2", "on-1", "on-2", "off"),
                JobGroup.Finished to listOf("done"),
            ),
            jobs.inParts().map { (part, items) -> part to items.map { it.id } },
        )
    }

    private fun daily(id: String, state: String = "scheduled", lastStatus: String? = null) =
        CronJob(id, scheduleDisplay = "0 9 * * *", state = state, lastStatus = lastStatus)

    private fun hub(query: String, hidden: Set<AdminSection> = emptySet()) =
        adminHubMatches(query, hidden, groupWords = { "" }, words = { listOf(it.name) })
}
