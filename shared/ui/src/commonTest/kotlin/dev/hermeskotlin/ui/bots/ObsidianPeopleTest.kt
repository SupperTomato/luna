package dev.hermeskotlin.ui.bots

import dev.hermeskotlin.core.bots.Bot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the bots' and rooms' rows, menus and pick lists work out before drawing. */
class ObsidianPeopleTest {

    @Test
    fun aMenuKeepsItsOrderAndDropsGroupsWithNothingToOffer() {
        val groups = menuGroups(
            listOf(null, null),
            listOf("Pin", null, "Hide"),
            emptyList(),
            listOf("Delete"),
        )
        assertEquals(listOf(listOf("Pin", "Hide"), listOf("Delete")), groups)
        assertTrue(menuGroups<String>(listOf(null), emptyList()).isEmpty())
    }

    @Test
    fun namesTwoBotsShareAreFoundWhateverTheirCase() {
        val bots = listOf(
            Bot("research", displayName = "Research"),
            Bot("research-2", displayName = "research"),
            Bot("writing", displayName = "Writing"),
        )
        assertEquals(setOf("research"), sharedLabels(bots))
        assertTrue(sharedLabels(bots.take(1)).isEmpty())
    }

    @Test
    fun aPickRowSaysWhatTheBotIsForOnOneLine() {
        val bot = Bot("research", displayName = "Research", description = "  Reads papers\n and checks   claims ")
        assertEquals("Reads papers and checks claims", pickLine(bot, shared = emptySet()))
    }

    @Test
    fun aPickRowLeavesOutARoleThatOnlyRepeatsTheName() {
        assertNull(pickLine(Bot("research", displayName = "Research", description = "research"), shared = emptySet()))
        assertNull(pickLine(Bot("research", displayName = "Research", description = "   "), shared = emptySet()))
        assertNull(pickLine(Bot("research", displayName = "Research"), shared = emptySet()))
    }

    @Test
    fun aPickRowTellsBotsWithOneNameApartByTheirProfile() {
        val shared = setOf("research")
        assertEquals("@research-2", pickLine(Bot("research-2", displayName = "Research"), shared))
        assertEquals(
            "@research-2 \u00B7 Reads papers",
            pickLine(Bot("research-2", displayName = "Research", description = "Reads papers"), shared),
        )
        assertNull(pickLine(Bot("writing", displayName = "Writing"), shared))
    }
}
