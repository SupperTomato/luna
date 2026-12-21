package dev.hermeskotlin.core.replyviews5

import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.media.GatewayFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileMentions5Test {
    private val paths = listOf("/srv/app/notify/handler.kt", "/srv/app/README.md", "/srv/app/a/util.kt", "/srv/app/b/util.kt")

    @Test
    fun aNameMatchingOneFileBecomesALinkTheFileViewerOpens() {
        val out = FileMentions5.link("I fixed handler.kt and README.md.", paths)
        assertEquals("I fixed [handler.kt](file:///srv/app/notify/handler.kt) and [README.md](file:///srv/app/README.md).", out)
        assertEquals("/srv/app/notify/handler.kt", GatewayFile.fromLink("file:///srv/app/notify/handler.kt")?.path)
    }

    @Test
    fun aPathTailAndAWholePathMatchToo() {
        assertEquals("See [a/util.kt](file:///srv/app/a/util.kt)", FileMentions5.link("See a/util.kt", paths))
        assertEquals("[/srv/app/README.md](file:///srv/app/README.md)", FileMentions5.link("/srv/app/README.md", paths))
    }

    @Test
    fun anAmbiguousOrUnknownNameStaysText() {
        assertEquals("both util.kt files", FileMentions5.link("both util.kt files", paths))
        assertEquals("not main.kt", FileMentions5.link("not main.kt", paths))
        assertNull(FileMentions5.match("util.kt", paths))
    }

    @Test
    fun codeLinksAndWebAddressesAreLeftAlone() {
        val text = "`handler.kt` and\n```\nhandler.kt\n```\n[x](https://fixture.example/handler.kt) https://fixture.example/README.md"
        assertEquals(text, FileMentions5.link(text, paths))
    }

    @Test
    fun partOfALongerWordOrPathIsNotAMatch() {
        assertEquals("myhandler.kt other/handler.kt.bak", FileMentions5.link("myhandler.kt other/handler.kt.bak", paths))
    }

    @Test
    fun pathsComeFromTheTurnsFinishedFileCallsOnly() {
        val tools = listOf(
            ToolActivity("1", "read_file", input = """{"path": "/srv/x/a.kt", "offset": 1}""", completed = true),
            ToolActivity("2", "write_file", input = """{"path": "/srv/x/b.kt", "content": "x"}""", completed = true),
            ToolActivity("3", "read_file", input = "/srv/x/c.kt", running = true),
            ToolActivity("4", "read_file", input = "relative/d.kt", completed = true),
            ToolActivity("5", "terminal", input = "cat /srv/x/e.kt", completed = true),
        )
        assertEquals(setOf("/srv/x/a.kt", "/srv/x/b.kt"), FileMentions5.paths(tools).toSet())
    }

    @Test
    fun specialCharactersInAPathAreEscaped() {
        assertEquals("file:///srv/My%20Docs/a%28b%29.md", FileMentions5.destination("/srv/My Docs/a(b).md"))
        assertEquals("/srv/My Docs/a(b).md", GatewayFile.fromLink("file:///srv/My%20Docs/a%28b%29.md")?.path)
    }
}
