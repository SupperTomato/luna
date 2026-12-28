package dev.hermeskotlin.ui.admin

import dev.hermeskotlin.core.admin.DoctorArea
import dev.hermeskotlin.core.admin.DoctorCheck
import dev.hermeskotlin.core.admin.DoctorReport
import dev.hermeskotlin.core.admin.DoctorSection
import dev.hermeskotlin.core.admin.DoctorStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the admin pages read out of what the gateway's own tools print. */
class AdminReadingTest {
    @Test
    fun aLogLineHasTheLevelItSaysAndATracebackThatOfItsError() {
        val lines = logLines(
            listOf(
                "starting up",
                "2026-12-20 09:00:00 DEBUG sample.pool: 2 idle",
                "2026-12-20 09:00:01 INFO sample.server: ready",
                "2026-12-20 09:00:02 WARN sample.server: slow answer",
                "2026-12-20 09:00:03 ERROR sample.server: the tool failed",
                "Traceback (most recent call last):",
                "  File \"sample.py\", line 3, in run",
                "2026-12-20 09:00:04 INFO sample.server: ready",
            ),
        )
        assertEquals(
            listOf(LogLevel.Info, LogLevel.Debug, LogLevel.Info, LogLevel.Warning, LogLevel.Error, LogLevel.Error, LogLevel.Error, LogLevel.Info),
            lines.map { it.level },
        )
        assertEquals("ERROR", lines[4].words.substring(lines[4].word!!))
        // What only goes with the line before it has no word of its own to colour.
        assertNull(lines[5].word)
    }

    @Test
    fun aLevelsNameFarIntoALineIsPartOfWhatWasLogged() {
        val said = "2026-12-20 09:00:01 sample.server: the reply that was sent to the chat had the word ERROR in it"
        val line = logLines(listOf(said)).single()
        assertEquals(LogLevel.Info, line.level)
        assertNull(line.word)
        // Nor is it one inside another word.
        assertEquals(LogLevel.Info, logLines(listOf("INFORMED sample")).single().level)
        assertNull(logLines(listOf("INFORMED sample")).single().word)
    }

    @Test
    fun onlyThePortsThatAreOpenOnTheComputerAreShownEachOnce() {
        assertEquals(listOf("8080"), docker5HostPorts("0.0.0.0:8080->80/tcp, [::]:8080->80/tcp"))
        assertEquals(listOf("8443", "9000-9002"), docker5HostPorts("0.0.0.0:8443->443/tcp, 80/tcp, 0.0.0.0:9000-9002->9000-9002/tcp"))
        assertEquals(emptyList(), docker5HostPorts("5432/tcp"))
        assertEquals(emptyList(), docker5HostPorts(""))
    }

    @Test
    fun doctorsFailuresComeBeforeItsWarningsAndWhatIsFineIsLeftOut() {
        val stale = DoctorCheck(DoctorStatus.Warn, "Sample lock file is stale")
        val library = DoctorCheck(DoctorStatus.Fail, "agent-browser Chromium exits 127", "(libsample.so.2: cannot open shared object file)")
        val findings = doctorFindings(
            DoctorReport(
                sections = listOf(
                    DoctorSection("External Tools", listOf(DoctorCheck(DoctorStatus.Ok, "git", "(2.45)"), library)),
                    DoctorSection("Session Database", listOf(stale, DoctorCheck(DoctorStatus.Ok, "sample.db"))),
                ),
                issues = emptyList(), passed = false, fixed = 0,
            ),
        )
        assertEquals(listOf(library, stale), findings.map { it.second })
        assertEquals(DoctorArea.Browser, findings.first().first)
    }
}
