package dev.hermeskotlin.wear

import dev.hermeskotlin.wearlink.*
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The keyword model's hand-over to the watch (watchwake5): each file checked against its pin, asked for while picked. */
class WatchKeywordModelTest {
    private val root: File = Files.createTempDirectory("watchwake5").toFile()
    private val encoder = ByteArray(20_000) { (it * 31 + 7).toByte() }
    private val tokens = "▁HEY 1\n▁LU 2\nNA 3\n".encodeToByteArray()
    private val files = listOf(
        WatchKeywordModelFile("encoder.onnx", encoder.size.toLong(), sha256(encoder)),
        WatchKeywordModelFile("tokens.txt", tokens.size.toLong(), sha256(tokens)),
    )
    private var released = 0
    private fun store() = WatchKeywordModelStore(root, files, "rev-1") { released++ }

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun theModelIsReadyOnceEveryFileArrivedWithItsPinnedHash() {
        val store = store()
        assertFalse(store.ready.value)
        assertEquals(listOf("encoder.onnx", "tokens.txt"), store.missing())
        assertTrue(store.receive("tokens.txt", ByteArrayInputStream(tokens)))
        assertFalse(store.ready.value)
        assertEquals(listOf("encoder.onnx"), store.missing())
        assertTrue(store.receive("encoder.onnx", ByteArrayInputStream(encoder)))
        assertTrue(store.ready.value)
        assertTrue(store.missing().isEmpty())
        assertTrue(encoder.contentEquals(File(store.folder, "encoder.onnx").readBytes()))
        // Kept between launches.
        assertTrue(store().ready.value)
    }

    @Test
    fun aFileThatDoesntMatchItsPinIsNeverKept() {
        val store = store()
        val tampered = encoder.copyOf().also { it[100] = (it[100] + 1).toByte() }
        assertFalse(store.receive("encoder.onnx", ByteArrayInputStream(tampered)))
        // Short, long, or not one of the pinned files at all.
        assertFalse(store.receive("encoder.onnx", ByteArrayInputStream(encoder.copyOf(encoder.size - 1))))
        assertFalse(store.receive("encoder.onnx", ByteArrayInputStream(encoder + byteArrayOf(1))))
        assertFalse(store.receive("../evil.onnx", ByteArrayInputStream(encoder)))
        assertFalse(store.receive("other.bin", ByteArrayInputStream(encoder)))
        assertEquals(listOf("encoder.onnx", "tokens.txt"), store.missing())
        assertTrue(store.folder.listFiles().orEmpty().isEmpty(), "left behind: ${store.folder.listFiles()?.map { it.name }}")
        assertFalse(File(root.parentFile, "evil.onnx").exists())
    }

    @Test
    fun aBrokenTransferLeavesNothingAndAnOlderGoodFileStays() {
        val store = store()
        assertTrue(store.receive("tokens.txt", ByteArrayInputStream(tokens)))
        val broken = object : InputStream() {
            var n = 0
            override fun read(): Int = if (n++ < 100) 1 else throw IOException("gone")
        }
        assertFalse(store.receive("encoder.onnx", broken))
        assertFalse(store.receive("tokens.txt", ByteArrayInputStream("x".encodeToByteArray())))
        assertEquals(listOf("encoder.onnx"), store.missing())
        assertTrue(tokens.contentEquals(File(store.folder, "tokens.txt").readBytes()))
    }

    @Test
    fun deletingLetsTheModelGoFirst() {
        val store = store()
        store.receive("tokens.txt", ByteArrayInputStream(tokens))
        store.receive("encoder.onnx", ByteArrayInputStream(encoder))
        assertTrue(store.hasFiles())
        store.delete()
        assertEquals(1, released)
        assertFalse(store.ready.value)
        assertFalse(store.hasFiles())
        assertFalse(root.exists())
    }

    private val keyword = WatchWakeSettings(true, listOf("hey luna"), WatchWakeListenWith.KeywordModel)

    private class Phone(var delivers: Boolean = true) {
        val asked = mutableListOf<Pair<String, WatchKeywordModelWant?>>()
        suspend fun send(path: String, data: ByteArray): String? {
            asked += path to WearJson.decode<WatchKeywordModelWant>(data)
            return if (delivers) null else "out of reach"
        }
    }

    @Test
    fun pickedTheWatchAsksThePhoneForWhatItLacksAndNotTooOften() = runTest {
        val store = store()
        val phone = Phone()
        var time = 0L
        val requests = WatchKeywordModelRequests(store, phone::send, now = { time }, revision = "rev-1", retryMs = 600_000)
        requests.follow(keyword)
        assertEquals(listOf<Pair<String, WatchKeywordModelWant?>>(WatchKeywordModelPaths.WANT to WatchKeywordModelWant("rev-1", listOf("encoder.onnx", "tokens.txt"))), phone.asked.toList())
        // Statuses keep coming; it asks again only after a while, for what's still missing.
        time = 60_000
        requests.follow(keyword)
        assertEquals(1, phone.asked.size)
        store.receive("tokens.txt", ByteArrayInputStream(tokens))
        time = 700_000
        requests.follow(keyword)
        assertEquals(listOf("encoder.onnx"), phone.asked.last().second?.files)
        // All here: nothing more to ask.
        store.receive("encoder.onnx", ByteArrayInputStream(encoder))
        time = 2_000_000
        requests.follow(keyword)
        assertEquals(2, phone.asked.size)
    }

    @Test
    fun aRequestThatDidntGoIsTriedAtTheNextStatus() = runTest {
        val phone = Phone(delivers = false)
        val requests = WatchKeywordModelRequests(store(), phone::send, now = { 0L }, revision = "rev-1")
        requests.follow(keyword)
        phone.delivers = true
        requests.follow(keyword)
        assertEquals(2, phone.asked.size)
    }

    @Test
    fun theRecognizerAsksForNothingAndTheWatchsCopyIsDeleted() = runTest {
        val store = store()
        store.receive("tokens.txt", ByteArrayInputStream(tokens))
        val phone = Phone()
        val requests = WatchKeywordModelRequests(store, phone::send, now = { 0L }, revision = "rev-1")
        // An older phone (no choice sent) is the recognizer as well.
        requests.follow(WatchWakeSettings(true, listOf("hey luna")))
        assertTrue(phone.asked.isEmpty())
        assertFalse(store.hasFiles())
        // Picked, but the watch's wake phrase is off: nothing is asked for either.
        requests.follow(keyword.copy(on = false))
        assertTrue(phone.asked.isEmpty())
        assertNull(phone.asked.firstOrNull())
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
