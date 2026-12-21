package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** The words a readable title is built from, in the app's language. */
internal data class ReadableTitleWords5(
    val photo: String = "Photo",
    val video: String = "Video",
    val voice: String = "Voice recording",
    val screenshot: String = "Screenshot",
    val pdf: String = "PDF",
    val archive: String = "Archive",
    val document: String = "Document",
    val file: String = "Shared file",
    val web: String = "Web",
    val pullRequest: String = "PR",
    val post: String = "Post",
)

/**
 * Display only (from a MIT Hermes Android app's SmartSessionTitle, with English words): for a chat whose name is a
 * raw link, a camera or messenger file name, a bare file name, one character or a placeholder ("New chat"), a title
 * built from what's there: the user's actual question, else the site and page of a link, else the kind and date of
 * the file. Null keeps the chat's own name; so does any title the user (or the gateway's titler) gave it, which is
 * one that is neither blank, a placeholder, nor the first line of its first prompt. Nothing is renamed anywhere.
 */
internal fun readableChatTitle5(session: SessionSummary, words: ReadableTitleWords5 = ReadableTitleWords5()): String? {
    val title = session.title?.trim().orEmpty()
    val previewLines = session.preview.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
    val firstLine = previewLines.firstOrNull().orEmpty()
    // A name of its own (not a fallback to the first prompt, not a placeholder) is kept as it is.
    if (title.isNotEmpty() && !isPlaceholderTitle(title) && title != firstLine) return null
    val shown = title.ifEmpty { firstLine }
    if (shown.isEmpty() || !isCrypticTitle(shown)) return null
    // The user's own words, when the prompt has a line that says something.
    topicOf(previewLines)?.takeIf { it != shown }?.let { return it }
    return when {
        looksLikeLink(shown) -> readableLink(shown, words)
        CAMERA_OR_MESSENGER.matches(shown) || BARE_FILE.matches(shown) -> readableFile(shown, words)
        else -> null
    }
}

/** [session]'s name as the chat list shows it: [readableChatTitle5] while that option is on, else its own name. */
@Composable
internal fun chatListTitle5(session: SessionSummary): String {
    val on = chatList5Prefs().readableTitles
    if (!on) return session.displayTitle
    val words = ReadableTitleWords5(
        photo = stringResource(Res.string.projects5_title_photo),
        video = stringResource(Res.string.projects5_title_video),
        voice = stringResource(Res.string.projects5_title_voice),
        screenshot = stringResource(Res.string.projects5_title_screenshot),
        pdf = stringResource(Res.string.projects5_title_pdf),
        archive = stringResource(Res.string.projects5_title_archive),
        document = stringResource(Res.string.projects5_title_document),
        file = stringResource(Res.string.projects5_title_file),
        web = stringResource(Res.string.projects5_title_web),
        pullRequest = stringResource(Res.string.projects5_title_pr),
        post = stringResource(Res.string.projects5_title_post),
    )
    return remember(session.title, session.preview, words) {
        runCatching { readableChatTitle5(session, words) }.getOrNull()
    } ?: session.displayTitle
}

private val PLACEHOLDERS = setOf("", "chat", "new chat", "untitled", "untitled session", "session", "new session", "hermes", "?", "-", "—")

internal fun isPlaceholderTitle(title: String): Boolean {
    val t = title.trim().lowercase()
    return t in PLACEHOLDERS || t.none { it.isLetterOrDigit() }
}

private val CAMERA_OR_MESSENGER = Regex(
    """^(?:IMG|VID|DOC|PTT|AUD|STK|PXL|DSC|Screenshot|Screen[_ ]Recording|WhatsApp[_\s]+(?:Image|Video|Audio|Document)|image|photo|file)[-_.\s0-9a-zA-Z]*$""",
    RegexOption.IGNORE_CASE,
)

private val BARE_FILE = Regex(
    """^[\w\-.,()\s]+\.(?:pdf|docx?|xlsx?|pptx?|csv|rar|zip|7z|jpe?g|png|webp|gif|heic|tiff?|ogg|opus|m4a|mp3|wav|mp4|mov|mkv|txt)$""",
    RegexOption.IGNORE_CASE,
)

private fun looksLikeLink(text: String): Boolean {
    val lower = text.lowercase()
    return (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) && text.none { it.isWhitespace() }
}

/** Whether a name says nothing to a person: a placeholder, a raw link, a machine or bare file name, a character or two. */
internal fun isCrypticTitle(title: String): Boolean {
    val t = title.trim()
    if (isPlaceholderTitle(t)) return true
    if (looksLikeLink(t)) return true
    if (t.startsWith("@file:") || t.startsWith("@image:") || t.startsWith("@folder:")) return true
    if (CAMERA_OR_MESSENGER.matches(t) || BARE_FILE.matches(t)) return true
    return t.length <= 3 && t.count { it.isLetter() } <= 1
}

/** The first line of the prompt that says something: not a link, a file reference or a file name, at most 52 characters. */
private fun topicOf(lines: List<String>): String? {
    val line = lines.asSequence()
        .map { it.replace(Regex("""@(?:file|image|folder):\S+"""), "").replace(Regex("""\s+"""), " ").trim() }
        .map { it.replace(Regex("""^[#*>`\-\s]+"""), "").trim() }
        .firstOrNull { it.length >= 4 && it.any(Char::isLetter) && !isCrypticTitle(it) && !it.startsWith("{") && !it.startsWith("[") }
        ?: return null
    val sentence = line.split(Regex("""(?<=[.!?])\s""")).first().trim()
    val shown = sentence.replaceFirstChar { it.uppercaseChar() }
    return if (shown.length <= 52) shown else cutAtWord(shown, 50)
}

private fun cutAtWord(text: String, max: Int): String {
    if (text.length <= max) return text
    val cut = text.take(max)
    val space = cut.lastIndexOf(' ')
    return (if (space > max / 2) cut.take(space) else cut).trimEnd(',', ';', ':', ' ') + "…"
}

/** A link as its site and page: "GitHub · luna (PR #12)", "Example · Docs / Getting started", "Web · example.org". */
private fun readableLink(link: String, words: ReadableTitleWords5): String {
    val withScheme = if (link.startsWith("www.", ignoreCase = true)) "https://$link" else link
    val afterScheme = withScheme.substringAfter("://")
    val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
        .substringBefore(':').lowercase().removePrefix("www.")
    val path = afterScheme.substringAfter('/', "").substringBefore('?').substringBefore('#')
    val parts = path.split('/').filter { it.isNotBlank() }
    if (host.isEmpty()) return words.web
    return when {
        host == "github.com" && parts.size >= 2 -> {
            val extra = when {
                parts.size >= 4 && parts[2] == "pull" -> " (${words.pullRequest} #${parts[3]})"
                parts.size >= 4 && parts[2] == "issues" -> " (#${parts[3]})"
                else -> ""
            }
            "GitHub · ${parts[1]}$extra"
        }
        host == "x.com" || host == "twitter.com" -> if (parts.isNotEmpty() && parts[0] != "i") "X · ${words.post} @${parts[0]}" else "X"
        host == "youtu.be" || host.endsWith("youtube.com") -> "YouTube"
        else -> {
            val brand = host.substringBefore('.').replace('-', ' ').replaceFirstChar { it.uppercaseChar() }
            val slugs = parts.filter { it.length > 1 && !it.all(Char::isDigit) }.takeLast(2).map(::slugWords)
            if (slugs.isNotEmpty()) cutAtWord("$brand · ${slugs.joinToString(" / ")}", 46) else "${words.web} · $host"
        }
    }
}

private fun slugWords(slug: String): String =
    slug.substringBeforeLast('.').replace('-', ' ').replace('_', ' ').split(' ').filter { it.isNotBlank() }
        .joinToString(" ").replaceFirstChar { it.uppercaseChar() }

/** A file name as what it is and when: "Photo · 2026-12-20", or a readable name's own words: "Spec sheet (PDF)". */
private fun readableFile(name: String, words: ReadableTitleWords5): String {
    val file = name.trim().substringAfterLast('/').substringAfterLast('\\')
    val ext = file.substringAfterLast('.', "").lowercase()
    val lower = file.lowercase()
    val date = dateIn(file)?.let { " · $it" }.orEmpty()
    val kind = when {
        lower.startsWith("screenshot") || lower.startsWith("screen_recording") || lower.startsWith("screen recording") -> words.screenshot
        ext in AUDIO || lower.startsWith("ptt") || lower.startsWith("aud") -> words.voice
        ext in VIDEO || lower.startsWith("vid") -> words.video
        ext in IMAGES || lower.startsWith("img") || lower.startsWith("pxl") || lower.startsWith("dsc") || lower.startsWith("photo") || lower.startsWith("image") -> words.photo
        ext == "pdf" -> words.pdf
        ext in ARCHIVES -> words.archive
        ext in DOCS -> words.document
        else -> words.file
    }
    if (CAMERA_OR_MESSENGER.matches(file)) return "$kind$date"
    // A person's own file name: its words, with the kind beside them.
    val stem = file.substringBeforeLast('.', file).replace('_', ' ').replace('-', ' ').replace(Regex("""\s+"""), " ").trim()
    if (stem.length < 3 || stem.none(Char::isLetter)) return "$kind$date"
    return cutAtWord("${stem.replaceFirstChar { it.uppercaseChar() }} ($kind)", 46)
}

/** A date in a file name (`20261220`, `2026-12-20`), as `2026-12-20`; null when it has none. */
private fun dateIn(name: String): String? {
    val m = Regex("""(20\d{2})[-_.]?(\d{2})[-_.]?(\d{2})""").find(name) ?: return null
    val month = m.groupValues[2].toInt()
    val day = m.groupValues[3].toInt()
    if (month !in 1..12 || day !in 1..31) return null
    return "${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}"
}

private val AUDIO = setOf("ogg", "opus", "m4a", "mp3", "wav", "aac")
private val VIDEO = setOf("mp4", "mov", "mkv", "webm", "3gp")
private val IMAGES = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "tif", "tiff")
private val ARCHIVES = setOf("rar", "zip", "7z")
private val DOCS = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "txt")
