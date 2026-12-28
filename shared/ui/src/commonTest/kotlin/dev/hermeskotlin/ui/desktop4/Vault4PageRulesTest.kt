package dev.hermeskotlin.ui.desktop4

import kotlin.test.Test
import kotlin.test.assertEquals

/** How the vault's list is lettered and what of a note's text its page leaves out. */
class Vault4PageRulesTest {

    @Test
    fun aLetterIsSaidOnceByTheFirstNameUnderIt() {
        assertEquals(listOf("#", "", "A", "", "B", "É"), vault4IndexLetters(listOf("2026 plans", "~drafts", "Apples", "almonds", "Bread", "Étude")))
        assertEquals(emptyList(), vault4IndexLetters(emptyList()))
    }

    @Test
    fun aTitleThatOnlyRepeatsTheNotesNameIsLeftOut() {
        assertEquals("Beds and paths.", vault4WithoutTitle("# Garden plan\n\nBeds and paths.", "Garden plan"))
        // Another heading, or a first line that is no heading, stays.
        assertEquals("# Beds\n\nTwo of them.", vault4WithoutTitle("# Beds\n\nTwo of them.", "Garden plan"))
        assertEquals("Garden plan\nBeds.", vault4WithoutTitle("Garden plan\nBeds.", "Garden plan"))
    }
}
