package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.capabilities.HubSkill
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HubPickTest {

    private val featured = listOf(skill("grafana"), skill("smart-disks"), skill("wiki"))
    private val official = listOf(skill("arxiv"), skill("github-pr"))

    @Test
    fun theFeaturedSkillsThatAreMissingTakeTurnsByTheDay() {
        val installed = setOf("grafana")
        fun on(day: Long) = assertNotNull(hubPick(featured, official, installed, day))
        assertEquals(listOf("smart-disks", "wiki", "smart-disks"), listOf(20_000L, 20_001L, 20_002L).map { on(it).skill.name })
        assertTrue(on(20_000).featured)
        // A clock set before 1970 counts its days below zero.
        assertEquals("wiki", on(-1).skill.name)
    }

    @Test
    fun anOfficialOneStandsInOnceEveryFeaturedOneIsInstalled() {
        val pick = assertNotNull(hubPick(featured, official, featured.map { it.installKey }.toSet(), day = 1))
        assertEquals("github-pr", pick.skill.name)
        assertFalse(pick.featured)
    }

    @Test
    fun aSkillThatSaysNothingOfItselfIsNotPicked() {
        assertNull(hubPick(listOf(HubSkill("quiet")), emptyList(), emptySet(), day = 0))
        assertNull(hubPick(emptyList(), emptyList(), emptySet(), day = 0))
    }

    @Test
    fun theMakerIsTheShortestNameOneCanGive() {
        assertEquals("Hermes", hubMaker(HubSkill("arxiv", source = "official", identifier = "official/research/arxiv")))
        assertEquals("acme", hubMaker(HubSkill("grafana", source = "skills-sh", identifier = "skills-sh/acme/skills/grafana", repo = "acme/skills")))
        assertEquals("acme", hubMaker(HubSkill("grafana", source = "github", identifier = "acme/skills/grafana")))
        assertEquals("acme", hubMaker(HubSkill("grafana", source = "url", identifier = "https://github.com/acme/skills")))
        assertEquals("example.com", hubMaker(HubSkill("notes", source = "url", identifier = "https://example.com/notes/SKILL.md")))
        assertEquals("clawhub", hubMaker(HubSkill("notes", source = "clawhub", identifier = "notes")))
        assertEquals("", hubMaker(HubSkill("notes")))
    }

    private fun skill(name: String) = HubSkill(name, description = "What $name does", identifier = name)
}
