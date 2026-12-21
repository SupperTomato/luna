package dev.hermeskotlin.core.projects5

import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chats3.ProjectBrief
import dev.hermeskotlin.core.chats3.projectBriefInstruction
import dev.hermeskotlin.core.chats3.withProjectPinboard
import dev.hermeskotlin.core.gateway.GatewayUrl
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectPins5Test {
    private val gateway = GatewayUrl.parse("https://hermes.fixture.example")
    private val folder = "/home/sample/projects/orchard"

    /** The gateway's files in memory: path → text, and the uploads made. */
    private class FakeIo : ProjectPins5Io {
        val files = linkedMapOf<String, String>()
        val uploads = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        var unsupported = false
        var failWrites: String? = null

        override suspend fun read(url: GatewayUrl, profile: String?, path: String): String? {
            if (unsupported) throw ProjectPins5Unsupported()
            return files[path]
        }

        override suspend fun write(url: GatewayUrl, profile: String?, path: String, text: String): String? {
            failWrites?.let { return it }
            files[path] = text
            return null
        }

        override suspend fun upload(url: GatewayUrl, folder: String, file: OutgoingAttachment): String? {
            uploads += "$folder/${file.name}"
            return null
        }

        override suspend fun delete(url: GatewayUrl, path: String) {
            deleted += path
        }
    }

    private fun TestScope.boards(io: FakeIo, clock: () -> Long = { 1_000L }) = ProjectPinboards5(io, backgroundScope, clock)

    @Test
    fun nothingIsWrittenUntilSomethingIsPinned() = runTest {
        val io = FakeIo()
        val read = boards(io).load(gateway, null, folder)
        assertEquals(ProjectPinsRead5.Board(ProjectPinboard5()), read)
        assertTrue(io.files.isEmpty())
    }

    @Test
    fun aNoteGoesIntoTheIndexAndTheFolderIsKeptOutOfGit() = runTest {
        val io = FakeIo()
        val pins = boards(io)
        assertNull(pins.addNote(gateway, null, "$folder/", "Style", "Use metric units."))
        val index = io.files["$folder/.luna/pinned/index.json"]
        assertNotNull(index)
        assertEquals("$folder/.luna/.gitignore", io.files.keys.first())
        assertTrue(io.files.getValue("$folder/.luna/.gitignore").lines().contains("*"))
        val board = parseProjectPinboard(index)
        assertEquals(listOf("Style"), board.pins.map { it.title })
        assertEquals("Use metric units.", board.pins.single().text)
    }

    @Test
    fun twoDevicesAddingBothKeepTheirPins() = runTest {
        val io = FakeIo()
        val phone = boards(io)
        val desk = boards(io)
        // The desk read the board before the phone pinned anything.
        desk.load(gateway, null, folder)
        assertNull(phone.addNote(gateway, null, folder, "", "From the phone"))
        assertNull(desk.addLink(gateway, null, folder, "Docs", "https://docs.fixture.example/guide", "The guide"))
        val board = parseProjectPinboard(io.files.getValue(ProjectPinboards5.indexPath(folder)))
        assertEquals(listOf(ProjectPin5.NOTE, ProjectPin5.LINK), board.pins.map { it.kind })
    }

    @Test
    fun theLaterEditOfOnePinWins() = runTest {
        val io = FakeIo()
        var clock = 1_000L
        val phone = boards(io) { clock }
        val desk = boards(io) { clock }
        phone.addNote(gateway, null, folder, "Plan", "first")
        val id = parseProjectPinboard(io.files.getValue(ProjectPinboards5.indexPath(folder))).pins.single().id
        clock = 2_000L
        assertNull(desk.edit(gateway, null, folder, id, "Plan", "from the desk", ""))
        clock = 3_000L
        assertNull(phone.edit(gateway, null, folder, id, "Plan", "from the phone", ""))
        val pin = parseProjectPinboard(io.files.getValue(ProjectPinboards5.indexPath(folder))).pins.single()
        assertEquals("from the phone", pin.text)
        assertEquals(3_000L, pin.updatedAt)
        // The desk sees it on its next read.
        desk.load(gateway, null, folder)
        assertEquals("from the phone", desk.cached(gateway, folder)?.pins?.single()?.text)
    }

    @Test
    fun editingAPinRemovedElsewhereSaysSo() = runTest {
        val io = FakeIo()
        val pins = boards(io)
        pins.addNote(gateway, null, folder, "", "gone soon")
        val id = parseProjectPinboard(io.files.getValue(ProjectPinboards5.indexPath(folder))).pins.single().id
        boards(io).remove(gateway, null, folder, id)
        assertEquals("This pin was removed on another device.", pins.edit(gateway, null, folder, id, "", "again", ""))
    }

    @Test
    fun aFileIsCopiedInAndItsCopyGoesWithIt() = runTest {
        val io = FakeIo()
        val pins = boards(io)
        val file = OutgoingAttachment("a1", "../Spec sheet.pdf", "application/pdf", byteArrayOf(1, 2, 3))
        assertNull(pins.addFile(gateway, null, folder, file, "The client's spec"))
        val upload = io.uploads.single()
        assertTrue(upload.startsWith("$folder/.luna/pinned/files/"), upload)
        assertTrue(upload.endsWith("-Spec sheet.pdf"), upload)
        val pin = parseProjectPinboard(io.files.getValue(ProjectPinboards5.indexPath(folder))).pins.single()
        assertEquals(upload, pin.path)
        assertEquals(3L, pin.size)
        assertNull(pins.remove(gateway, null, folder, pin.id))
        assertEquals(listOf(upload), io.deleted)
    }

    @Test
    fun linksMustBeWebAddresses() = runTest {
        val pins = boards(FakeIo())
        assertNotNull(pins.addLink(gateway, null, folder, "", "ftp://files.fixture.example", ""))
        assertNotNull(pins.addLink(gateway, null, folder, "", "https://", ""))
        assertNotNull(pins.addLink(gateway, null, folder, "", "javascript:alert(1)", ""))
        assertNull(pins.addLink(gateway, null, folder, "", " https://fixture.example/a?b=c ", ""))
        assertEquals(null, ProjectPinboards5.cleanLink("https://" + "a".repeat(ProjectPinboards5.MAX_URL)))
    }

    @Test
    fun anOldGatewayIsSaidSoAndAFailedSaveKeepsTheBoard() = runTest {
        val io = FakeIo().apply { unsupported = true }
        assertEquals(ProjectPinsRead5.Unsupported, boards(io).load(gateway, null, folder))
        val failing = FakeIo().apply { failWrites = "File is not writable" }
        val pins = boards(failing)
        assertEquals("File is not writable", pins.addNote(gateway, null, folder, "", "x"))
        assertTrue(failing.files.isEmpty())
    }

    @Test
    fun whatAChatIsToldKeepsToTheBudget() {
        val notes = (1..3).map { ProjectPin5("n$it", ProjectPin5.NOTE, "Note $it", text = "x".repeat(900)) }
        val file = ProjectPin5("f", ProjectPin5.FILE, "brief.pdf", path = "$folder/.luna/pinned/files/1-brief.pdf", line = "The brief")
        val link = ProjectPin5("l", ProjectPin5.LINK, "", url = "https://fixture.example/board")
        val told = projectPinsInstruction(ProjectPinboard5(pins = notes + file + link), folder)!!
        assertTrue(told.startsWith(PROJECT_PINS_PREFACE))
        // Two whole notes (1,800), the third cut to the 200 left.
        assertEquals(2 * 900 + 200, Regex("x{100,}").findAll(told).sumOf { it.value.length })
        assertTrue("the whole note is in $folder/.luna/pinned/index.json" in told)
        assertTrue("- brief.pdf: $folder/.luna/pinned/files/1-brief.pdf — The brief" in told)
        assertTrue("- https://fixture.example/board" in told)
        assertNull(projectPinsInstruction(ProjectPinboard5(), folder))
    }

    @Test
    fun aNotePastTheBudgetIsOnlyNamed() {
        val notes = listOf(
            ProjectPin5("a", ProjectPin5.NOTE, "Big", text = "y".repeat(1990)),
            ProjectPin5("b", ProjectPin5.NOTE, "Small", text = "zzz"),
            ProjectPin5("c", ProjectPin5.NOTE, "Later", text = "w".repeat(500)),
        )
        val told = projectPinsInstruction(ProjectPinboard5(pins = notes), folder)!!
        assertEquals(3, told.count { it == 'z' })
        assertFalse('w' in told.substringAfter("## Later"))
        assertTrue("## Later\n(not included here: read it in" in told)
    }

    @Test
    fun theBoardRidesWithTheBriefAndAloneWithoutOne() {
        val board = "pins here"
        assertEquals(null, withProjectPinboard(null, null))
        val alone = withProjectPinboard(null, board)!!
        assertEquals(board, projectBriefInstruction(alone))
        val both = projectBriefInstruction(withProjectPinboard(ProjectBrief(instructions = "Be brief."), board))!!
        assertTrue(both.contains("Be brief.") && both.endsWith(board))
    }

    @Test
    fun chatsUseTheLastReadAndReadAgainInTheBackground() = runTest {
        val io = FakeIo()
        var clock = 0L
        val pins = boards(io) { clock }
        // Nothing read yet: nothing to tell, and a read starts.
        assertNull(pins.instructionFor(gateway, null, folder))
        boards(io).addNote(gateway, null, folder, "", "Shared note")
        runCurrent()
        // The background read ran before the note was added; a stale cache reads again.
        clock = ProjectPinboards5.STALE_MS + 1
        pins.instructionFor(gateway, null, folder)
        runCurrent()
        assertTrue(pins.instructionFor(gateway, null, folder)!!.contains("Shared note"))
        assertNull(pins.instructionFor(gateway, null, null))
    }

    @Test
    fun aBrokenIndexReadsAsAnEmptyBoard() {
        assertEquals(ProjectPinboard5(), parseProjectPinboard("{not json"))
        val odd = parseProjectPinboard("""{"pins":[{"id":"a","kind":"note","text":"ok"},{"id":"b","kind":"video"},{"id":"","kind":"note"}]}""")
        assertEquals(listOf("a"), odd.pins.map { it.id })
    }
}
