package dev.hermeskotlin.core.proactive

import dev.hermeskotlin.core.sessions.SessionMessage
import dev.hermeskotlin.core.sessions.SessionSummary
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class ProactivePluginCardTest {
    private val prompt = SessionMessage(id = 1, role = "user", content = JsonPrimitive("Build status"))
    private val rows = listOf(
        prompt,
        SessionMessage(id = 2, role = "assistant", content = JsonPrimitive("Build passed.")),
        prompt.copy(id = 3, displayKind = "plugin_card"),
    )

    @Test
    fun aPluginCardIsNotAnOwnerLineEvenWhenItsTextMatchesThePrompt() {
        assertEquals(listOf("1" to true, "2" to false), proactiveLines(rows).map { it.id to it.owner })
    }

    @Test
    fun aPluginCardDoesNotStartAnUnansweredTurn() {
        val turns = proactiveTurns(SessionSummary("test-chat"), null, rows)
        assertEquals(listOf("Build status" to "done"), turns.map { it.title to it.status })
    }
}
