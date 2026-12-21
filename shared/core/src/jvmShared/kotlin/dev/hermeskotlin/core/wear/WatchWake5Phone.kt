package dev.hermeskotlin.core.wear

import dev.hermeskotlin.core.settings.*
import dev.hermeskotlin.core.voice.handsfree.HandsFreeModelPack
import dev.hermeskotlin.core.voice.handsfree.HandsFreePackState
import dev.hermeskotlin.wearlink.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/*
 * watchwake5, the phone's side: Settings › Voice › Voice chat › Wake phrase on the watch › Watch listens with
 * ([AppSettings.watchWakeListenWith], the recognizer until the keyword model is picked) goes to the watch with its other
 * wake settings, and the keyword model's files go to the watch when it asks for them, from this phone's own copy
 * (listen4's pack, downloaded and checked against its pinned hashes when picked). Nothing is downloaded or sent before
 * the keyword model is picked for the watch.
 */

/** The watch's wake settings as sent with each status: talkwatch4's switch and phrases, and what listens for them. */
fun watchWake5Settings(settings: AppSettings, phrases: (AppSettings) -> List<String>): WatchWakeSettings {
    val on = settings.watchWakePhrase
    return WatchWakeSettings(
        on = on,
        phrases = if (on) phrases(settings) else emptyList(),
        listenWith = if (on && settings.watchWakeListenWith == Listen4WakeEngineChoice.KeywordModel) WatchWakeListenWith.KeywordModel else WatchWakeListenWith.Recognizer,
        // How readily it wakes follows the phone's own (Settings › Voice › Wake phrase › How readily it wakes).
        sensitivity = settings.listen4.keywordSensitivity,
    )
}

/**
 * Sends the keyword model's files to the watch that asked ([WatchKeywordModelPaths.WANT]), each down its own channel,
 * only while the keyword model is picked for the watch and from this phone's installed pack ([pack]): a request
 * while it's still downloading is answered once it's done. One watch is served at a time; the watch checks every file's
 * size and SHA-256 itself before using it.
 */
class WatchWake5ModelSender(
    private val settings: () -> AppSettings?,
    private val pack: () -> HandsFreeModelPack?,
    private val outbox: WatchOutbox,
    private val scope: CoroutineScope,
    private val files: List<WatchKeywordModelFile> = WatchKeywordModelFiles.files,
    private val revision: String = WatchKeywordModelFiles.REVISION,
    private val downloadWaitMs: Long = DOWNLOAD_WAIT_MS,
) {
    private val sending = Mutex()
    private val serving = HashSet<String>()

    /** The watch [node] asked for the model ([data]: a [WatchKeywordModelWant]); the job sending it, if any. */
    fun onWant(node: String, data: ByteArray): Job? {
        val want = WearJson.decode<WatchKeywordModelWant>(data) ?: return null
        if (want.revision != revision || !wanted()) return null
        val names = want.files.ifEmpty { files.map { it.name } }.filter { name -> files.any { it.name == name } }.distinct()
        if (names.isEmpty()) return null
        synchronized(serving) { if (!serving.add(node)) return null }
        return scope.launch {
            try {
                send(node, names)
            } finally {
                synchronized(serving) { serving.remove(node) }
            }
        }
    }

    private suspend fun send(node: String, names: List<String>) {
        val pack = pack() ?: return
        // Picked a moment ago: the phone is still downloading it, so it goes once that's done.
        val state = withTimeoutOrNull(downloadWaitMs) { pack.state.first { it !is HandsFreePackState.Downloading } } ?: return
        if (state != HandsFreePackState.Installed || !wanted()) return
        sending.withLock {
            for (name in names) {
                if (!wanted()) return
                val pinned = files.first { it.name == name }
                val bytes = withContext(Dispatchers.IO) {
                    File(pack.folder, name).takeIf { it.isFile && it.length() == pinned.bytes }?.readBytes()
                } ?: return
                val sent = try {
                    outbox.stream(node, WatchKeywordModelPaths.file(name), bytes)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                // Out of reach: the watch asks again later for what it still lacks.
                if (!sent) return
            }
        }
    }

    private fun wanted(): Boolean = settings()?.let { it.watchWakePhrase && it.watchWakeListenWith == Listen4WakeEngineChoice.KeywordModel } == true

    companion object {
        /** How long a request waits for the phone's own download. */
        const val DOWNLOAD_WAIT_MS = 30 * 60_000L
    }
}
