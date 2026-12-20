package dev.hermeskotlin.core.agents4

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Hermes refuses a skill whose description doesn't fit its skill index (60 characters unless a profile widens it):
 * the first Luna skill's 142-character description made "Add the skill" fail on every gateway left at the default.
 */
class LunaSkillDescriptionTest {
    private val description = LunaSkill.TEXT.lineSequence()
        .first { it.startsWith("description: ") }
        .removePrefix("description: ")
        .trim()
        .removeSurrounding("\"")

    @Test
    fun theDescriptionFitsTheGatewaysSkillIndex() {
        assertTrue(description.length <= 60, "${description.length} characters: $description")
    }

    @Test
    fun theDescriptionIsOneTriggerFirstSentenceWithoutItsCategory() {
        assertTrue(description.startsWith("Use when "), description)
        assertTrue(description.endsWith("."), description)
        assertFalse(description.dropLast(1).contains('.'), description)
        assertFalse(description.contains(LunaSkill.CATEGORY, ignoreCase = true), description)
    }
}
