package dev.hermeskotlin.ui.settings

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Settings › Support against the README, so a link or a name changed in one place is changed in the other. */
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
    fun theReadmeNamesEveryoneTheAppDoes() {
        val readme = File("../../README.md").readText()
        val missing = (Credits.maintainers + Credits.contributors).filter { "(${Credits.profile(it)})" !in readme }
        assertTrue(missing.isEmpty(), "README.md doesn't name $missing")
    }

    @Test
    fun everyoneIsNamedOnce() {
        val everyone = Credits.maintainers + Credits.contributors
        assertEquals(everyone.distinctBy { it.lowercase() }, everyone)
        assertTrue(Credits.contributors.none { it in Credits.maintainers }, "a maintainer is also under Contributors")
        assertTrue(everyone.all { Regex("[A-Za-z0-9-]+").matches(it) }, "not a GitHub login: ${everyone.filterNot { Regex("[A-Za-z0-9-]+").matches(it) }}")
    }
}
