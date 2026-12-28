package dev.hermeskotlin.ui.chat

import kotlin.test.Test
import kotlin.test.assertEquals

/** Where a path is cut for a narrow row: the folders give way, the name stays. */
class ObsidianPathTest {
    @Test
    fun theFoldersKeepTheirLastSlashAndTheNameStandsAlone() {
        assertEquals("shared/ui/" to "DiffView.kt", splitPath("shared/ui/DiffView.kt"))
        assertEquals("/srv/app/" to "notes.md", splitPath("/srv/app/notes.md"))
        assertEquals("C:\\work\\" to "plan.txt", splitPath("C:\\work\\plan.txt"))
    }

    @Test
    fun aBareNameHasNoFolders() {
        assertEquals("" to "README.md", splitPath("README.md"))
        assertEquals("" to "", splitPath(""))
    }

    @Test
    fun aFoldersOwnTrailingSlashStaysWithItsName() {
        assertEquals("" to "src/", splitPath("src/"))
        assertEquals("app/" to "src/", splitPath("app/src/"))
        assertEquals("/" to "etc", splitPath("/etc"))
        assertEquals("" to "/", splitPath("/"))
    }

    @Test
    fun theTwoPartsAlwaysMakeThePath() {
        for (path in listOf("a/b/c.kt", "a//b", "/", "a/", "", "x\\y/z")) {
            val (folders, name) = splitPath(path)
            assertEquals(path, folders + name)
        }
    }
}
