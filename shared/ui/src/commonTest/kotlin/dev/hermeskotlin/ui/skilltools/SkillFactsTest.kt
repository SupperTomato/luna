package dev.hermeskotlin.ui.skilltools

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SkillFactsTest {

    @Test
    fun theListsAreFoundAtAnyDepthAndInEachShape() {
        val facts = skillFacts(
            """
            ---
            name: paper-search
            description: "Finds papers: by title, by author"
            platforms: [macos, linux]
            allowed-tools: Bash(git log) Read
            prerequisites:
              commands: ["curl", 'jq']
              env_vars:
                - PAPERS_TOKEN # optional
            metadata:
              hermes:
                tags: [Research]
                requires_toolsets:
                - web
                - terminal
                requires_tools: [web_search]
            ---
            # Paper search
            """.trimIndent(),
        )
        assertEquals(listOf("macOS", "Linux"), facts.systems)
        assertEquals(listOf("web", "terminal"), facts.toolsets)
        assertEquals(listOf("web_search", "Bash(git log)", "Read"), facts.tools)
        assertEquals(listOf("curl", "jq"), facts.programs)
        assertEquals(listOf("PAPERS_TOKEN"), facts.keys)
    }

    @Test
    fun aKeyWrittenAsAnEntryOfItsOwnGivesItsNameOnly() {
        val facts = skillFacts(
            """
            ---
            required_environment_variables:
              - name: MAPS_API_KEY
                prompt: Maps key
                help: From the account page
              - name: ROUTES_API_KEY
            platforms: linux
            ---
            Text
            """.trimIndent(),
        )
        assertEquals(listOf("MAPS_API_KEY", "ROUTES_API_KEY"), facts.keys)
        assertEquals(listOf("Linux"), facts.systems)
    }

    @Test
    fun aTextWithoutThoseLinesNamesNothing() {
        assertTrue(skillFacts("# Notes\n\nplatforms: [macos]").none)
        assertTrue(skillFacts("---\nplatforms: [macos]\nnever closed").none)
        assertTrue(skillFacts("").none)
    }

    @Test
    fun theReadingLeavesOutTheLinesAndAHeadlineThatOnlyRepeatsTheName() {
        val markdown = "---\nname: paper-search\n---\n\n# Paper Search\n\nStart with the title.\n\n# Then\n\nThe author."
        assertEquals("Start with the title.\n\n# Then\n\nThe author.", skillReading(markdown, "paper-search"))
        assertEquals("# How to search\n\nStart.", skillReading("# How to search\n\nStart.", "paper-search"))
        assertEquals("", skillReading("---\nname: a\n---\n", "a"))
    }
}
