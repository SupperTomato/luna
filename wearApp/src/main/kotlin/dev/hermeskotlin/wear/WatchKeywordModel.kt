package dev.hermeskotlin.wear

import android.content.Context
import android.os.SystemClock
import dev.hermeskotlin.wearlink.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/*
 * watchwake5: the keyword model on the watch. It comes from the phone, not from the internet: the phone downloaded it
 * with listen4's pinned commit and hashes and checked it, and the watch, which holds no network code of its own (all
 * its traffic goes through Luna on the phone) and is often online only through the phone's Bluetooth, asks the phone for
 * the files it lacks. One download serves both, and the watch checks each file again against the same pins before
 * keeping it ([WatchKeywordModelStore.receive]). It asks only while the keyword model is picked, and its copy is
 * deleted when the recognizer is picked again or the watch's wake phrase is turned off.
 */

/**
 * The model's files on the watch, in [root]/<revision>. A file is kept only when its size and SHA-256 match [files];
 * [ready] once every one is here. [onDeleted] runs before the files go, so whoever has them loaded lets go first.
 */
class WatchKeywordModelStore(
    private val root: File,
    private val files: List<WatchKeywordModelFile> = WatchKeywordModelFiles.files,
    private val revision: String = WatchKeywordModelFiles.REVISION,
    private val onDeleted: () -> Unit = {},
) {
    /** Where the files are. */
    val folder: File get() = File(root, revision)

    private val _ready = MutableStateFlow(complete())

    /** Every file is here and checked. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /** The pinned files not here yet, by name. */
    @Synchronized
    fun missing(): List<String> = files.filterNot { File(folder, it.name).let { f -> f.isFile && f.length() == it.bytes } }.map { it.name }

    /** Anything of the model is on the watch (a part, a whole file, an older revision). */
    @Synchronized
    fun hasFiles(): Boolean = root.listFiles()?.isNotEmpty() == true

    /**
     * Reads [name] from [input] and keeps it only if it's one of the pinned files and its size and SHA-256 match; never
     * more than its pinned size is written. True when it was kept.
     */
    @Synchronized
    fun receive(name: String, input: InputStream): Boolean {
        val pinned = files.firstOrNull { it.name == name } ?: return false
        val dir = folder.apply { mkdirs() }
        val part = File(dir, "$name$PART")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        try {
            part.outputStream().use { out ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > pinned.bytes) break
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                }
            }
        } catch (_: IOException) {
            part.delete()
            return false
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (total != pinned.bytes || hash != pinned.sha256) {
            part.delete()
            return false
        }
        val kept = File(dir, name)
        kept.delete()
        if (!part.renameTo(kept)) {
            part.delete()
            return false
        }
        _ready.value = complete()
        return true
    }

    /** Lets go of the model and deletes every file of it. */
    @Synchronized
    fun delete() {
        runCatching(onDeleted)
        root.deleteRecursively()
        _ready.value = false
    }

    private fun complete(): Boolean = files.all { File(folder, it.name).let { f -> f.isFile && f.length() == it.bytes } }

    private companion object {
        const val PART = ".part"
        const val BUFFER = 64 * 1024
    }
}

/**
 * When the watch asks the phone for the model: each time the phone's wake settings arrive ([follow]) with the keyword
 * model picked and files missing, at most once per [retryMs]; with the recognizer picked, or the wake phrase off, its
 * copy is deleted. [send] is the watch link's message to the phone (null when it went).
 */
class WatchKeywordModelRequests(
    private val store: WatchKeywordModelStore,
    private val send: suspend (path: String, data: ByteArray) -> String?,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val revision: String = WatchKeywordModelFiles.REVISION,
    private val retryMs: Long = RETRY_MS,
) {
    // Statuses can land on two threads at once: at worst the phone is asked twice, and it serves one watch at a time.
    @Volatile private var asked: Long? = null

    suspend fun follow(settings: WatchWakeSettings) {
        if (!settings.on || settings.listenWith != WatchWakeListenWith.KeywordModel) {
            asked = null
            if (store.hasFiles()) store.delete()
            return
        }
        val missing = store.missing()
        if (missing.isEmpty()) return
        val time = now()
        asked?.let { if (time - it < retryMs) return }
        asked = time
        // Not sent (the phone out of reach): asked again at the next status.
        if (send(WatchKeywordModelPaths.WANT, WearJson.encode(WatchKeywordModelWant(revision, missing))) != null) asked = null
    }

    companion object {
        /** How long the watch waits for files before asking again. */
        const val RETRY_MS = 10 * 60_000L
    }
}

/** The watch's keyword model: its files ([store]) and sherpa-onnx's spotter over them ([model]), under [dir]. */
internal class WatchKeywordModels private constructor(private val dir: File) {
    @Volatile private var loaded: WatchSherpaKeywordModel? = null

    val store = WatchKeywordModelStore(File(dir, "watchwake5"), onDeleted = { loaded?.release() })

    val model: Listen4KeywordModel
        get() = loaded ?: synchronized(this) { loaded ?: WatchSherpaKeywordModel(store, File(dir, "watchwake5-keywords")).also { loaded = it } }

    companion object {
        @Volatile private var instance: WatchKeywordModels? = null

        // Only the app's no-backup folder is kept, never a Context.
        fun of(context: Context): WatchKeywordModels =
            instance ?: synchronized(this) { instance ?: WatchKeywordModels(context.applicationContext.noBackupFilesDir).also { instance = it } }
    }
}
