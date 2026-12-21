package dev.hermeskotlin.core.wear

import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.core.voice.handsfree.HandsFreeModelPack
import dev.hermeskotlin.core.voice.handsfree.HandsFreePackSpec
import dev.hermeskotlin.core.voice.handsfree.HandsFreePackState
import dev.hermeskotlin.core.voice.listen4.Listen4Packs
import dev.hermeskotlin.wearlink.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchWake5PhoneTest {
    private val root: File = Files.createTempDirectory("watchwake5").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val a = ByteArray(3_000) { (it * 5).toByte() }
    private val b = ByteArray(700) { (it * 11).toByte() }
    private val files = listOf(WatchKeywordModelFile("a.onnx", a.size.toLong(), "0".repeat(64)), WatchKeywordModelFile("b.txt", b.size.toLong(), "1".repeat(64)))
    private val picked = AppSettings(watchWakePhrase = true, watchWakeListenWith = Listen4WakeEngineChoice.KeywordModel)

    private class Outbox(var delivers: Boolean = true) : WatchOutbox {
        val streamed = mutableListOf<Triple<String, String, Int>>()

        override suspend fun send(node: String, path: String, data: ByteArray) = true

        override suspend fun stream(node: String, path: String, data: ByteArray): Boolean {
            synchronized(streamed) { streamed += Triple(node, path, data.size) }
            return delivers
        }
    }

    private class Pack(state: HandsFreePackState, override val folder: String) : HandsFreeModelPack {
        override val spec = HandsFreePackSpec("keyword-spotter", "rev", emptyList()) { "" }
        override val state = MutableStateFlow(state)

        override fun metered() = false

        override fun freeBytes() = 1L shl 33

        override fun download() = Unit

        override fun cancel() = Unit

        override suspend fun delete() = Unit
    }

    @AfterTest
    fun cleanUp() {
        scope.cancel()
        root.deleteRecursively()
    }

    private fun installed(): Pack {
        File(root, "a.onnx").writeBytes(a)
        File(root, "b.txt").writeBytes(b)
        return Pack(HandsFreePackState.Installed, root.absolutePath)
    }

    private fun want(vararg names: String, revision: String = "rev") = WearJson.encode(WatchKeywordModelWant(revision, names.toList()))

    private fun sender(settings: AppSettings?, pack: HandsFreeModelPack?, outbox: Outbox) =
        WatchWake5ModelSender({ settings }, { pack }, outbox, scope, files, "rev", downloadWaitMs = 5_000)

    @Test
    fun theWatchsManifestIsThePhonesPinnedPack() {
        // The watch checks what it gets against its own copy of the pins: it must be the phone's pack, file by file.
        val phone = Listen4Packs.keywords
        assertEquals(phone.revision, WatchKeywordModelFiles.REVISION)
        assertEquals(phone.files.map { Triple(it.path, it.bytes, it.hash) }, WatchKeywordModelFiles.files.map { Triple(it.name, it.bytes, it.sha256) })
        assertTrue(phone.files.all { it.sha256 })
    }

    @Test
    fun theWatchListensWithTheRecognizerUntilTheKeywordModelIsPicked() {
        val phrases = { _: AppSettings -> listOf("hey luna") }
        val off = watchWake5Settings(AppSettings(), phrases)
        assertEquals(WatchWakeSettings(), off)
        assertEquals(WatchWakeListenWith.Recognizer, watchWake5Settings(AppSettings(watchWakePhrase = true), phrases).listenWith)
        // Picked while the watch's wake phrase is off: still nothing.
        assertEquals(WatchWakeSettings(), watchWake5Settings(picked.copy(watchWakePhrase = false), phrases))
        val on = watchWake5Settings(picked.copy(listen4 = Listen4Settings(keywordSensitivity = Listen4KeywordSensitivity.Strict)), phrases)
        assertEquals(WatchWakeSettings(true, listOf("hey luna"), WatchWakeListenWith.KeywordModel, Listen4KeywordSensitivity.Strict), on)
        assertEquals(Listen4WakeEngineChoice.Recognizer, AppSettings().watchWakeListenWith)
    }

    @Test
    fun sendsEachAskedFileDownItsOwnChannel(): Unit = runBlocking {
        val outbox = Outbox()
        withTimeout(5_000) { sender(picked, installed(), outbox).onWant("watch-1", want())!!.join() }
        assertEquals(
            listOf(Triple("watch-1", WatchKeywordModelPaths.file("a.onnx"), a.size), Triple("watch-1", WatchKeywordModelPaths.file("b.txt"), b.size)),
            outbox.streamed,
        )
        // Only what's missing, and never a name outside the pins.
        val again = Outbox()
        withTimeout(5_000) { sender(picked, installed(), again).onWant("watch-1", want("b.txt", "../secrets"))!!.join() }
        assertEquals(listOf("b.txt"), again.streamed.map { it.second.removePrefix(WatchKeywordModelPaths.FILE_PREFIX) })
    }

    @Test
    fun sendsNothingUnlessPickedInstalledAndTheSameRevision(): Unit = runBlocking {
        val outbox = Outbox()
        assertNull(sender(AppSettings(watchWakePhrase = true), installed(), outbox).onWant("w", want()))
        assertNull(sender(picked.copy(watchWakePhrase = false), installed(), outbox).onWant("w", want()))
        assertNull(sender(null, installed(), outbox).onWant("w", want()))
        assertNull(sender(picked, installed(), outbox).onWant("w", want(revision = "older")))
        assertNull(sender(picked, installed(), outbox).onWant("w", "not json".encodeToByteArray()))
        assertNull(sender(picked, installed(), outbox).onWant("w", want("other.bin")))
        withTimeout(5_000) { sender(picked, null, outbox).onWant("w", want())?.join() }
        withTimeout(5_000) { sender(picked, Pack(HandsFreePackState.NotInstalled, root.absolutePath), outbox).onWant("w", want())?.join() }
        // A file of the wrong size on the phone isn't sent.
        File(root, "a.onnx").writeBytes(ByteArray(10))
        File(root, "b.txt").writeBytes(b)
        withTimeout(5_000) { sender(picked, Pack(HandsFreePackState.Installed, root.absolutePath), outbox).onWant("w", want())?.join() }
        assertEquals(emptyList(), outbox.streamed)
    }

    @Test
    fun aRequestDuringThePhonesDownloadIsAnsweredOnceItsDone(): Unit = runBlocking {
        val outbox = Outbox()
        val pack = installed().apply { state.value = HandsFreePackState.Downloading(10, 100) }
        val sender = sender(picked, pack, outbox)
        val job = sender.onWant("watch-1", want())!!
        // One request per watch at a time.
        assertNull(sender.onWant("watch-1", want()))
        delay(200)
        assertEquals(emptyList(), synchronized(outbox.streamed) { outbox.streamed.toList() })
        pack.state.value = HandsFreePackState.Installed
        withTimeout(5_000) { job.join() }
        assertEquals(2, outbox.streamed.size)
    }

    @Test
    fun outOfReachItStopsAndTheWatchAsksAgain(): Unit = runBlocking {
        val outbox = Outbox(delivers = false)
        withTimeout(5_000) { sender(picked, installed(), outbox).onWant("w", want())!!.join() }
        assertEquals(1, outbox.streamed.size)
    }
}
