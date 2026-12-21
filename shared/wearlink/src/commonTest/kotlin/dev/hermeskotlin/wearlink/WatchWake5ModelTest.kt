package dev.hermeskotlin.wearlink

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchWake5ModelTest {
    @Test
    fun anOlderPhoneOrWatchSeesTheRecognizer() {
        // An older phone's settings carry no choice: the recognizer, as before.
        val old = WearJson.decode<WatchWakeSettings>("""{"on":true,"phrases":["hey luna"]}""".encodeToByteArray())
        assertEquals(WatchWakeSettings(true, listOf("hey luna")), old)
        assertEquals(WatchWakeListenWith.Recognizer, old?.listenWith)
        assertEquals(Listen4KeywordSensitivity.Normal, old?.sensitivity)
        // The defaults aren't written, so an older watch reads the same bytes it always did.
        assertEquals("{}", WearJson.encode(WatchWakeSettings()).decodeToString())
        assertEquals("""{"on":true,"phrases":["hey luna"]}""", WearJson.encode(WatchWakeSettings(true, listOf("hey luna"))).decodeToString())
    }

    @Test
    fun theChoiceAndSensitivityTravelWithTheStatus() {
        val wake = WatchWakeSettings(true, listOf("hey luna"), WatchWakeListenWith.KeywordModel, Listen4KeywordSensitivity.Strict)
        val status = WearJson.decode<PhoneStatus>(WearJson.encode(PhoneStatus(true, true, wake = wake)))
        assertEquals(wake, status?.wake)
    }

    @Test
    fun onlyPinnedFileNamesAreModelChannels() {
        for (file in WatchKeywordModelFiles.files) {
            val path = WatchKeywordModelPaths.file(file.name)
            assertTrue(path.startsWith(WearPaths.PREFIX))
            assertEquals(file.name, WatchKeywordModelPaths.parseFile(path))
        }
        assertNull(WatchKeywordModelPaths.parseFile(WatchKeywordModelPaths.file("../shared_prefs/x.xml")))
        assertNull(WatchKeywordModelPaths.parseFile(WatchKeywordModelPaths.file("other.onnx")))
        assertNull(WatchKeywordModelPaths.parseFile(WearPaths.HISTORY))
        assertTrue(WatchKeywordModelPaths.WANT.startsWith(WearPaths.PREFIX))
        assertFalse(WatchKeywordModelPaths.WANT.startsWith(WatchKeywordModelPaths.FILE_PREFIX))
    }

    @Test
    fun theManifestIsFiveHashedFilesOfAboutSixMegabytes() {
        val files = WatchKeywordModelFiles.files
        assertEquals(5, files.map { it.name }.toSet().size)
        assertTrue(files.all { it.sha256.length == 64 && it.sha256.all { c -> c in '0'..'9' || c in 'a'..'f' } && it.bytes > 0 })
        assertTrue(WatchKeywordModelFiles.totalBytes in 6_000_000L..6_500_000L)
        val want = WearJson.decode<WatchKeywordModelWant>(WearJson.encode(WatchKeywordModelWant(WatchKeywordModelFiles.REVISION, listOf(WatchKeywordModelFiles.TOKENS))))
        assertEquals(listOf(WatchKeywordModelFiles.TOKENS), want?.files)
    }
}
