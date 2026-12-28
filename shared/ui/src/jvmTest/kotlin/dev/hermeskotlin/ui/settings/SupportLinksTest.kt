package dev.hermeskotlin.ui.settings

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Settings › Support and the licence on About against the repository, so what changes in one place changes in the other. */
class SupportLinksTest {

    @Test
    fun theProjectLinkIsLunas() {
        assertEquals("https://github.com/SupperTomato/luna", REPO_URL)
    }

    @Test
    fun theReadmeLinksTheProject() {
        val readme = File("../../README.md").readText()
        assertTrue(REPO_URL in readme, "README.md doesn't link $REPO_URL")
    }

    @Test
    fun theAppCarriesTheLicenceAsTheRepositoryHasIt() {
        assertEquals(File("../../LICENSE").readText().trim(), LUNA_LICENCE.trim())
    }
}
