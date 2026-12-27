package dev.hermeskotlin.core.chat

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What a reply delivers from a gateway on Windows, named by a drive (`C:\out\a.png`, `C:/out/a.png`) or a share
 * (`\\server\share\a.png`). [ReplyMedia] decides whose file it is and what it's called without asking `GatewayFile`,
 * so a path that reads right as a link can still be wrong here.
 */
class ReplyMediaWindowsPathTest {

    private fun delivered(source: String): ReplyMedia = extractReplyMedia("MEDIA:$source").second.single()

    @Test
    fun aDriveOrSharePathIsTheGatewaysFile() {
        val sources = listOf("""C:\out\report.xlsx""", "C:/out/report.xlsx", """\\server\share\report.xlsx""")
        assertEquals(sources, sources.filter { delivered(it).onGateway })
    }

    @Test
    fun aBackslashPathIsNamedByItsFile() {
        val reply = listOf(
            """![Q3](C:\out\chart.png)""",
            """::preview{file="C:\out\table.html"}""",
            """MEDIA:C:\out\report.xlsx""",
            """MEDIA:\\server\share\notes.txt""",
        ).joinToString("\n")
        val media = extractReplyMedia(reply).second + GeneratedImage("""C:\cache\cat.png""", emptyList()).asMedia()
        assertEquals(listOf("chart.png", "table.html", "report.xlsx", "notes.txt", "cat.png"), media.map { it.name })
    }

    @Test
    fun linuxPathsAndWebAddressesKeepTheirOwnerAndName() {
        fun ownerAndName(source: String) = delivered(source).let { it.onGateway to it.name }
        assertEquals(true to "report.xlsx", ownerAndName("/out/report.xlsx"))
        assertEquals(true to "cat.png", ownerAndName("~/pics/cat.png"))
        assertEquals(true to "notes.txt", ownerAndName("file:///out/notes.txt"))
        assertEquals(false to "plan.pdf", ownerAndName("http://example.com/files/plan.pdf"))
        assertEquals(false to "dog.png", ownerAndName("https://example.com/pics/dog.png?size=2"))
    }
}
