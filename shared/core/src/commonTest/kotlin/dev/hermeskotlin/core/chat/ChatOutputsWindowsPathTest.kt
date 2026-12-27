package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.media.GatewayFile
import kotlin.test.Test
import kotlin.test.assertEquals

/** The files of a chat on a Windows gateway: what replies delivered and what the person sent, by drive or share. */
class ChatOutputsWindowsPathTest {

    @Test
    fun drivePathsAreNotSchemesAndLiteralDeliveriesKeepTheirName() {
        assertEquals(null, GatewayFile.fromLink("x://other.example/file.html"))
        assertEquals(null, GatewayFile.fromLink("//example.org/file.html"))
        val line = ChatMessage.Assistant("a", text = """Done: MEDIA: \\host\share\a%20b.txt""")
        assertEquals(listOf("//host/share/a%20b.txt"), documentsOf(listOf(line)).map { it.file?.path })
    }

    @Test
    fun anExpandedAudioAttachmentKeepsItsPathForPlayback() {
        val ref = """@file:C:\data\voice.ogg"""
        val prompt = listOf(ref, "listen", "--- Attached Context ---", ref, "audio").joinToString("\n")
        val (shown, _) = splitAttachmentRefs(prompt, "key")
        assertEquals("C:/data/voice.ogg", shown.single().gatewayPath)
    }

    private fun sent(vararg paths: String) = ChatMessage.User(
        "u", "see attached",
        attachments = paths.map { ShownAttachment(it, "attachment", AttachmentKind.File, refPath = it) },
    )

    @Test
    fun filesDeliveredFromAWindowsDiskAreListed() {
        val reply = ChatMessage.Assistant("a", text = """Done: MEDIA:C:\out\report.xlsx and MEDIA:\\server\share\notes.txt""")
        assertEquals(
            listOf(
                SessionDocument("report.xlsx", DocumentOrigin.Produced, isImage = false, file = GatewayFile("C:/out/report.xlsx")),
                SessionDocument("notes.txt", DocumentOrigin.Produced, isImage = false, file = GatewayFile("//server/share/notes.txt")),
            ),
            documentsOf(listOf(reply)),
        )
    }

    @Test
    fun aSentFilesWholeWindowsPathIsNotPutInTheChatsFolder() {
        // The gateway names a file it keeps outside the chat's folder by its whole path.
        val messages = listOf(sent("""D:\docs\CV.pdf""", """\\server\share\notes.txt"""))
        assertEquals(
            listOf(GatewayFile("D:/docs/CV.pdf"), GatewayFile("//server/share/notes.txt")),
            documentsOf(messages, cwd = """C:\work""").map { it.file },
        )
    }

    @Test
    fun aStoredPromptsWindowsPathsAreNamedAndFoundOnTheGateway() {
        val prompt = listOf("""@file:`C:\data\voice memo.ogg`""", """@image:C:\data\photo.jpg""", "", "listen").joinToString("\n")
        val (shown, _) = splitAttachmentRefs(prompt, "k")
        // A whole path can be fetched from the gateway, so it has a gatewayPath; how that one is spelled is left open.
        assertEquals(listOf("voice memo.ogg" to true, "photo.jpg" to true), shown.map { it.name to (it.gatewayPath != null) })
    }

    @Test
    fun linuxFilesAreListedAsBeforeAndWebPicturesAreNot() {
        val reply = ChatMessage.Assistant("a", text = "Done: MEDIA:/out/report.xlsx and ![logo](https://example.com/logo.png)")
        assertEquals(
            listOf("/srv/docs/CV.pdf", "/work/attachments/notes.txt", "/out/report.xlsx"),
            documentsOf(listOf(sent("/srv/docs/CV.pdf", "attachments/notes.txt"), reply), cwd = "/work").map { it.file?.path },
        )
    }
}
