package dev.hermeskotlin.core.projects5

import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.files.FilesManagerApi
import dev.hermeskotlin.core.files.FilesOpResult
import dev.hermeskotlin.core.files.GatewayFolders
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.network.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * One thing pinned to a project's board: a [NOTE] (its [text]), a [LINK] (its [url]) or a [FILE] (copied into the
 * board's folder at [path], [size] bytes). [line] is a one-line description for a link or a file. Times are epoch ms.
 * Ported from hermes-conduit's ProjectPin (MIT), kept as files by the app instead of by a host plugin.
 */
@Serializable
data class ProjectPin5(
    val id: String,
    val kind: String,
    val title: String = "",
    val text: String? = null,
    val url: String? = null,
    val line: String? = null,
    val path: String? = null,
    val size: Long? = null,
    @SerialName("pinned_at") val pinnedAt: Long = 0,
    @SerialName("updated_at") val updatedAt: Long = 0,
) {
    /** The name a row shows: its title, else a note's first words, a link's address or a file's name. */
    val shownTitle: String
        get() = title.trim().ifEmpty {
            when (kind) {
                NOTE -> text.orEmpty().trim().lineSequence().firstOrNull().orEmpty().take(60)
                LINK -> url.orEmpty()
                else -> path?.substringAfterLast('/').orEmpty()
            }
        }.ifEmpty { id }

    /** What a row says under the title: a note's words on one line, else the line, else a link's address. */
    val subtitle: String?
        get() {
            val words = when (kind) {
                NOTE -> text?.split(WHITESPACE)?.filter { it.isNotEmpty() }?.joinToString(" ")
                else -> line?.takeIf { it.isNotBlank() } ?: url
            }
            return words?.takeIf { it.isNotBlank() && it != shownTitle }
        }

    companion object {
        const val NOTE = "note"
        const val LINK = "link"
        const val FILE = "file"
        private val WHITESPACE = Regex("\\s+")
    }
}

/** A project's board as `.luna/pinned/index.json` holds it. */
@Serializable
data class ProjectPinboard5(
    val version: Int = 1,
    @SerialName("updated_at") val updatedAt: Long = 0,
    val pins: List<ProjectPin5> = emptyList(),
)

/** How reading a board went. */
sealed interface ProjectPinsRead5 {
    data class Board(val board: ProjectPinboard5) : ProjectPinsRead5

    /** The gateway has no `GET /api/fs/read-text` (older than the spot editor's routes). */
    data object Unsupported : ProjectPinsRead5

    data class Failed(val message: String) : ProjectPinsRead5
}

/** The gateway file calls the board needs; [ProjectPins5Gateway] in the app, a fake in tests. */
interface ProjectPins5Io {
    /** The file's text; null when there is no such file. Throws [ProjectPins5Unsupported] on a gateway without the route. */
    suspend fun read(url: GatewayUrl, profile: String?, path: String): String?

    /** Writes [text] over [path], making its folder first. Answers why it couldn't, or null. */
    suspend fun write(url: GatewayUrl, profile: String?, path: String, text: String): String?

    /** Copies [file] into [folder] under its own name. Answers why it couldn't, or null. */
    suspend fun upload(url: GatewayUrl, folder: String, file: OutgoingAttachment): String?

    suspend fun delete(url: GatewayUrl, path: String)
}

class ProjectPins5Unsupported : Exception("This gateway can't read files for the pinboard.")

/** [ProjectPins5Io] over the gateway's own file routes (read-text, write-text, mkdir, upload-stream, delete). */
class ProjectPins5Gateway(private val media: MediaApi, private val files: FilesManagerApi) : ProjectPins5Io {
    override suspend fun read(url: GatewayUrl, profile: String?, path: String): String? =
        when (val read = media.readText(url, path, profile)) {
            is ApiResult.Success -> read.value.text
            is ApiResult.Failed -> when {
                // FastAPI's own answer for a route it doesn't have is a bare "Not Found"; a missing file says more.
                read.status == 404 && read.message.trim().equals("Not Found", ignoreCase = true) -> throw ProjectPins5Unsupported()
                read.status == 404 -> null
                else -> error(read.message.ifBlank { "HTTP ${read.status}" })
            }
            is ApiResult.Unavailable -> error(read.message)
            else -> error(read.toString())
        }

    override suspend fun write(url: GatewayUrl, profile: String?, path: String, text: String): String? {
        val parent = path.substringBeforeLast('/', "")
        if (parent.isNotEmpty()) {
            (files.makeFolder(url, parent) as? FilesOpResult.Failed)?.let { return it.message }
        }
        return when (val written = media.writeText(url, path, text, profile)) {
            is ApiResult.Success -> null
            is ApiResult.Failed -> written.message.ifBlank { "HTTP ${written.status}" }
            is ApiResult.Unavailable -> written.message
            else -> written.toString()
        }
    }

    override suspend fun upload(url: GatewayUrl, folder: String, file: OutgoingAttachment): String? =
        when (val done = files.upload(url, folder, file, overwrite = false)) {
            FilesOpResult.Done -> null
            is FilesOpResult.Failed -> done.message
            is FilesOpResult.NotSupported -> done.detail ?: "This gateway can't take files."
            else -> done.toString()
        }

    override suspend fun delete(url: GatewayUrl, path: String) {
        files.delete(url, path, recursive = false)
    }
}

/**
 * Every project's pinboard, kept on the gateway's computer in the project's folder so every device shares one board:
 * `<folder>/.luna/pinned/index.json` lists the pins (a note's text is in it), files pinned are copied into
 * `<folder>/.luna/pinned/files/`, and `<folder>/.luna/.gitignore` (`*`) keeps the whole `.luna` folder out of git
 * without touching the repository's own files. Nothing is written until something is pinned.
 *
 * Each change reads the board again and applies only itself, so two devices adding pins both keep theirs; two edits
 * of the same pin: the later save wins, and the other device sees it the next time it reads the board (its project's
 * Pinned page, or a new chat there). [instructionFor] is what a chat in the folder is told ([projectPinsInstruction]),
 * from the last read, which it refreshes in the background when it is older than [STALE_MS].
 */
class ProjectPinboards5(
    private val io: ProjectPins5Io,
    private val scope: CoroutineScope,
    private val now: () -> Long,
) {
    private data class Key(val gateway: String, val folder: String)

    private class Cached(val board: ProjectPinboard5, val readAt: Long)

    private val cache = MutableStateFlow<Map<Key, Cached>>(emptyMap())
    private val refreshing = MutableStateFlow<Set<Key>>(emptySet())
    private val lock = Mutex()
    private val _boards = MutableStateFlow<Map<String, ProjectPinboard5>>(emptyMap())

    /** The boards read so far, by `gateway|folder`; the Pinned page draws from it. */
    val boards: StateFlow<Map<String, ProjectPinboard5>> = _boards.asStateFlow()

    /** What a chat in [folder] is told now, from the last read; reads the board again in the background when stale. */
    fun instructionFor(url: GatewayUrl, profile: String?, folder: String?): String? {
        val dir = folder?.let(::pinsFolderKey) ?: return null
        val key = Key(url.value, dir)
        val cached = synchronizedGet(key)
        if (cached == null || now() - cached.readAt > STALE_MS) prefetch(url, profile, dir)
        return projectPinsInstruction(cached?.board, dir)
    }

    /** Reads [folder]'s board in the background, once at a time, so a chat about to start there has it. */
    fun prefetch(url: GatewayUrl, profile: String?, folder: String) {
        val key = Key(url.value, pinsFolderKey(folder))
        while (true) {
            val held = refreshing.value
            if (key in held) return
            if (refreshing.compareAndSet(held, held + key)) break
        }
        scope.launch {
            try {
                load(url, profile, key.folder)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A failed read keeps what was known; the next chat asks again.
            } finally {
                refreshing.update { it - key }
            }
        }
    }

    /** Reads [folder]'s board from the gateway. */
    suspend fun load(url: GatewayUrl, profile: String?, folder: String): ProjectPinsRead5 {
        val dir = pinsFolderKey(folder)
        return try {
            val board = readBoard(url, profile, dir)
            remember(Key(url.value, dir), board)
            ProjectPinsRead5.Board(board)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ProjectPins5Unsupported) {
            ProjectPinsRead5.Unsupported
        } catch (e: Exception) {
            ProjectPinsRead5.Failed(e.message.orEmpty())
        }
    }

    /** Pins a note: [title] (may be blank) and [text]. Answers why it couldn't, or null. */
    suspend fun addNote(url: GatewayUrl, profile: String?, folder: String, title: String, text: String): String? {
        val body = text.trim()
        if (body.isEmpty() || body.length > MAX_NOTE) return "A note needs some text, at most $MAX_NOTE characters."
        return change(url, profile, folder) { board, at ->
            board.copy(pins = board.pins + ProjectPin5(newId(), ProjectPin5.NOTE, cleanTitle(title), text = body, pinnedAt = at, updatedAt = at))
        }
    }

    /** Pins a web link; [url] must be http(s). Answers why it couldn't, or null. */
    suspend fun addLink(url: GatewayUrl, profile: String?, folder: String, title: String, link: String, line: String): String? {
        val address = cleanLink(link) ?: return "A link needs a web address starting with http:// or https://."
        return change(url, profile, folder) { board, at ->
            board.copy(pins = board.pins + ProjectPin5(newId(), ProjectPin5.LINK, cleanTitle(title), url = address, line = cleanLine(line), pinnedAt = at, updatedAt = at))
        }
    }

    /** Copies [file] into the board's folder and pins it. Answers why it couldn't, or null. */
    suspend fun addFile(url: GatewayUrl, profile: String?, folder: String, file: OutgoingAttachment, line: String = ""): String? {
        if (file.size > MAX_FILE_BYTES) return "Files up to ${MAX_FILE_BYTES / (1024 * 1024)} MB can be pinned."
        val dir = pinsFolderKey(folder)
        val id = newId()
        val stored = "${id.take(8)}-${safeFileName(file.name)}"
        val named = OutgoingAttachment(file.id, stored, file.mimeType, file.bytes, file.thumbnail, file.source)
        io.upload(url, filesDir(dir), named)?.let { return it }
        val path = GatewayFolders.join(filesDir(dir), stored)
        val failed = change(url, profile, dir) { board, at ->
            board.copy(pins = board.pins + ProjectPin5(id, ProjectPin5.FILE, cleanTitle(file.name), line = cleanLine(line), path = path, size = file.size, pinnedAt = at, updatedAt = at))
        }
        // The board didn't take it: the copy would be left with nothing pointing at it.
        if (failed != null) runCatching { io.delete(url, path) }
        return failed
    }

    /** Changes a note's or link's words; a file's title and line. A pin gone meanwhile (removed elsewhere) is said so. */
    suspend fun edit(url: GatewayUrl, profile: String?, folder: String, id: String, title: String, body: String, line: String): String? {
        var problem: String? = null
        val failed = change(url, profile, folder) { board, at ->
            val pin = board.pins.firstOrNull { it.id == id }
            if (pin == null) {
                problem = "This pin was removed on another device."
                return@change null
            }
            val edited = when (pin.kind) {
                ProjectPin5.NOTE -> body.trim().takeIf { it.isNotEmpty() && it.length <= MAX_NOTE }?.let { pin.copy(title = cleanTitle(title), text = it) }
                ProjectPin5.LINK -> cleanLink(body)?.let { pin.copy(title = cleanTitle(title), url = it, line = cleanLine(line)) }
                else -> pin.copy(title = cleanTitle(title), line = cleanLine(line))
            }
            if (edited == null) {
                problem = if (pin.kind == ProjectPin5.LINK) "A link needs a web address starting with http:// or https://." else "A note needs some text."
                return@change null
            }
            board.copy(pins = board.pins.map { if (it.id == id) edited.copy(updatedAt = at) else it })
        }
        return problem ?: failed
    }

    /** Takes a pin off the board; a file pin's copy goes too. */
    suspend fun remove(url: GatewayUrl, profile: String?, folder: String, id: String): String? {
        var removed: ProjectPin5? = null
        val failed = change(url, profile, folder) { board, _ ->
            removed = board.pins.firstOrNull { it.id == id } ?: return@change null
            board.copy(pins = board.pins.filterNot { it.id == id })
        }
        if (failed == null) removed?.path?.takeIf { removed?.kind == ProjectPin5.FILE }?.let { runCatching { io.delete(url, it) } }
        return failed
    }

    /** The board as last read, or null before any read. */
    fun cached(url: GatewayUrl, folder: String): ProjectPinboard5? = synchronizedGet(Key(url.value, pinsFolderKey(folder)))?.board

    /**
     * Reads the board again, applies [apply] (null: nothing to change) and writes it back, so a change made on another
     * device meanwhile is kept. The first write also puts `.luna/.gitignore` in place.
     */
    private suspend fun change(
        url: GatewayUrl,
        profile: String?,
        folder: String,
        apply: (ProjectPinboard5, Long) -> ProjectPinboard5?,
    ): String? = lock.withLock {
        val dir = pinsFolderKey(folder)
        try {
            val current = readBoard(url, profile, dir)
            val at = now()
            val changed = apply(current, at) ?: run {
                remember(Key(url.value, dir), current)
                return@withLock null
            }
            val next = changed.copy(updatedAt = at)
            if (io.read(url, profile, gitignorePath(dir)) == null) {
                io.write(url, profile, gitignorePath(dir), GITIGNORE)?.let { return@withLock it }
            }
            io.write(url, profile, indexPath(dir), BOARD_JSON.encodeToString(ProjectPinboard5.serializer(), next))?.let { return@withLock it }
            remember(Key(url.value, dir), next)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProjectPins5Unsupported) {
            e.message
        } catch (e: Exception) {
            e.message ?: "The pinboard couldn't be saved."
        }
    }

    private suspend fun readBoard(url: GatewayUrl, profile: String?, dir: String): ProjectPinboard5 {
        val text = io.read(url, profile, indexPath(dir)) ?: return ProjectPinboard5()
        return parseProjectPinboard(text)
    }

    private fun remember(key: Key, board: ProjectPinboard5) {
        cache.update { it + (key to Cached(board, now())) }
        _boards.update { it + ("${key.gateway}|${key.folder}" to board) }
    }

    private fun synchronizedGet(key: Key): Cached? = cache.value[key]

    @OptIn(ExperimentalUuidApi::class)
    private fun newId(): String = Uuid.random().toHexString().take(16)

    companion object {
        /** How long a board read for chats is used before it is read again. */
        const val STALE_MS = 2 * 60_000L

        /** Conduit's limits, in characters and bytes. */
        const val MAX_NOTE = 8000
        const val MAX_TITLE = 120
        const val MAX_LINE = 200
        const val MAX_URL = 2048
        const val MAX_FILE_BYTES = 25L * 1024 * 1024

        /** Keeps everything in `.luna`, this file too, out of git. */
        const val GITIGNORE = "# Luna's project pinboard: kept on this computer, out of git.\n*\n"

        fun boardKey(url: GatewayUrl, folder: String): String = "${url.value}|${pinsFolderKey(folder)}"

        fun indexPath(folder: String): String = GatewayFolders.join(pinnedDir(folder), "index.json")

        fun pinnedDir(folder: String): String = GatewayFolders.join(GatewayFolders.join(pinsFolderKey(folder), ".luna"), "pinned")

        fun filesDir(folder: String): String = GatewayFolders.join(pinnedDir(folder), "files")

        fun gitignorePath(folder: String): String = GatewayFolders.join(GatewayFolders.join(pinsFolderKey(folder), ".luna"), ".gitignore")

        internal fun cleanTitle(title: String) = title.trim().replace(Regex("\\s+"), " ").take(MAX_TITLE)

        internal fun cleanLine(line: String) = line.trim().replace(Regex("\\s+"), " ").take(MAX_LINE).takeIf { it.isNotEmpty() }

        /** [link] trimmed when it's an http(s) address with a host, at most [MAX_URL] characters; else null. */
        fun cleanLink(link: String): String? {
            val address = link.trim()
            if (address.isEmpty() || address.length > MAX_URL || address.any { it.isWhitespace() }) return null
            val scheme = address.substringBefore("://", "").lowercase()
            if (scheme != "http" && scheme != "https") return null
            val host = address.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
            return address.takeIf { host.isNotEmpty() && host != ":" && !host.startsWith(":") }
        }

        /** A file's name as the board stores it: no folders, no control characters, not hidden, at most 120 characters. */
        fun safeFileName(name: String): String {
            val base = name.substringAfterLast('/').substringAfterLast('\\')
                .filter { it >= ' ' && it != '\u007f' && it != ':' && it != '*' && it != '?' && it != '"' && it != '<' && it != '>' && it != '|' }
                .trim().trimStart('.')
            return base.takeLast(120).ifEmpty { "file" }
        }
    }
}

/** Folders as boards are keyed: trailing slashes off, so `/repo/` and `/repo` are one board. */
fun pinsFolderKey(folder: String): String = folder.trim().trimEnd('/').ifEmpty { "/" }

private val BOARD_JSON = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    prettyPrint = true
}

/** The board in [text]; an unreadable or unknown file reads as an empty board rather than failing the page. */
fun parseProjectPinboard(text: String): ProjectPinboard5 =
    runCatching { BOARD_JSON.decodeFromString(ProjectPinboard5.serializer(), text) }.getOrNull()
        ?.let { board -> board.copy(pins = board.pins.filter { it.id.isNotBlank() && it.kind in KINDS }) }
        ?: ProjectPinboard5()

private val KINDS = setOf(ProjectPin5.NOTE, ProjectPin5.LINK, ProjectPin5.FILE)

/** How many characters of notes a new chat is told at most (conduit's budget). */
const val PROJECT_PINS_NOTE_BUDGET = 2000

/** How many links and files a new chat is told of at most, each. */
const val PROJECT_PINS_MAX_LINES = 30

/** Tells the model where the board comes from, so it uses it instead of answering it. */
const val PROJECT_PINS_PREFACE =
    "[The project's pinboard, kept by the user in Luna for every chat in this project. Use it as background; don't reply to it.]"

/**
 * What a chat in [folder] is told of [board]: each note's text, up to [PROJECT_PINS_NOTE_BUDGET] characters in all
 * (past that a note is cut, or only named, with where to read it whole), then a line per file (its place on the
 * gateway's computer) and per link. Null for an empty board.
 */
fun projectPinsInstruction(board: ProjectPinboard5?, folder: String): String? {
    val pins = board?.pins.orEmpty()
    if (pins.isEmpty()) return null
    val index = ProjectPinboards5.indexPath(folder)
    val notes = pins.filter { it.kind == ProjectPin5.NOTE && !it.text.isNullOrBlank() }
    val files = pins.filter { it.kind == ProjectPin5.FILE && it.path != null }
    val links = pins.filter { it.kind == ProjectPin5.LINK && it.url != null }
    val out = StringBuilder(PROJECT_PINS_PREFACE)
    if (notes.isNotEmpty()) {
        out.append("\n\nPinned notes:")
        var left = PROJECT_PINS_NOTE_BUDGET
        notes.forEach { note ->
            val text = note.text.orEmpty().trim()
            out.append("\n\n## ").append(note.shownTitle)
            when {
                text.length <= left -> {
                    out.append('\n').append(text)
                    left -= text.length
                }
                left >= MIN_CUT -> {
                    out.append('\n').append(text.take(left).trimEnd()).append("… (cut short: the whole note is in ").append(index).append(')')
                    left = 0
                }
                else -> out.append("\n(not included here: read it in ").append(index).append(')')
            }
        }
    }
    if (files.isNotEmpty()) {
        out.append("\n\nPinned files:")
        files.take(PROJECT_PINS_MAX_LINES).forEach { file ->
            out.append("\n- ").append(file.shownTitle).append(": ").append(file.path)
            file.line?.let { out.append(" — ").append(it) }
        }
        if (files.size > PROJECT_PINS_MAX_LINES) out.append("\n- … and ${files.size - PROJECT_PINS_MAX_LINES} more in ${ProjectPinboards5.filesDir(folder)}")
    }
    if (links.isNotEmpty()) {
        out.append("\n\nPinned links:")
        links.take(PROJECT_PINS_MAX_LINES).forEach { link ->
            out.append("\n- ")
            if (link.title.isNotBlank()) out.append(link.title).append(": ")
            out.append(link.url)
            link.line?.let { out.append(" — ").append(it) }
        }
        if (links.size > PROJECT_PINS_MAX_LINES) out.append("\n- … and ${links.size - PROJECT_PINS_MAX_LINES} more in $index")
    }
    return out.toString()
}

/** The fewest characters a note is cut to rather than only named. */
private const val MIN_CUT = 120
