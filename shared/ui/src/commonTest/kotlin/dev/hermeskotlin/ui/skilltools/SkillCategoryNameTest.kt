package dev.hermeskotlin.ui.skilltools

import kotlin.test.Test
import kotlin.test.assertEquals

/** A skill's category is a folder's name; the page heads its rows with it as one would write it. */
class SkillCategoryNameTest {
    @Test
    fun aFolderNameReadsAsWords() {
        assertEquals("Creative", partName("creative"))
        assertEquals("Software development", partName("software-development"))
        assertEquals("Smart home", partName("smart_home"))
        assertEquals("Other", partName(" other "))
        assertEquals("", partName(""))
    }

    @Test
    fun whatIsShortForSomethingKeepsItsCapitals() {
        assertEquals("Autonomous AI agents", partName("autonomous-ai-agents"))
        assertEquals("DevOps", partName("devops"))
        assertEquals("MLOps", partName("mlops"))
        assertEquals("GitHub", partName("github"))
        assertEquals("iOS apps", partName("ios-apps"))
        assertEquals("Email", partName("email"))
    }
}
