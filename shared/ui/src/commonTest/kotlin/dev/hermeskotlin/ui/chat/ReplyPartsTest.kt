package dev.hermeskotlin.ui.chat

import dev.hermeskotlin.designsystem.icons.FileDiff
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.core.chat.ToolActivity
import kotlin.test.Test
import kotlin.test.assertEquals

class ReplyPartsTest {

    @Test
    fun toolOffsetsTrackRecordedStartsIncludingParallelCallsAndGaps() {
        val tools = listOf(
            ToolActivity("1", "terminal", durationSeconds = 3.0, startedAt = 100.0),
            ToolActivity("2", "read_file", startedAt = 100.2),
            ToolActivity("3", "patch"),
            ToolActivity("4", "read_file", startedAt = 106.04),
        )

        assertEquals(listOf("+0.0s", "+0.2s", null, "+6.0s"), toolTimelineOffsets(tools))
    }

    @Test
    fun toolOffsetsStayHiddenWhenTheFirstCallHasNoReliableStart() {
        val tools = listOf(
            ToolActivity("replayed", "terminal"),
            ToolActivity("live", "read_file", startedAt = 106.0),
        )

        assertEquals(listOf(null, null), toolTimelineOffsets(tools))
    }

    @Test
    fun longToolOffsetsKeepTheTimeColumnCompact() {
        val tools = listOf(
            ToolActivity("first", "terminal", startedAt = 100.0),
            ToolActivity("later", "patch", startedAt = 176.0),
            ToolActivity("last", "read_file", startedAt = 3825.4),
        )
        assertEquals(listOf("+0.0s", "+1m 16s", "+1h 2m"), toolTimelineOffsets(tools))
    }

    @Test
    fun toolsGetTheIconOfTheirKind() {
        assertEquals(Glyphs.SquareTerminal, toolIcon("terminal"))
        assertEquals(Glyphs.FileDiff, toolIcon("patch"))
        assertEquals(Glyphs.Globe, toolIcon("browser_navigate"))
        assertEquals(Glyphs.Wrench, toolIcon("some_plugin_tool"))
    }

    @Test
    fun theLineUnderAReplyWrapsBetweenItsFactsAndNeverInsideOne() {
        assertEquals(
            "Opus\u00A05.5, took\u00A014.5s, 18.4k\u00A0tokens\u00A0in, 612\u00A0out",
            factsLine(listOf("Opus 5.5", "took 14.5s", "18.4k tokens in, 612 out")),
        )
        // Nor at the slash of a rate, where a line may break too.
        assertEquals("48\u00A0tok/\uFEFFs", factsLine(listOf("48 tok/s")))
        assertEquals("", factsLine(emptyList()))
    }
}
