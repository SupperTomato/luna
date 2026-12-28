package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.replycards.MemoryRecall
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ReplyMarkdown
import dev.hermeskotlin.designsystem.components.ReplySource
import dev.hermeskotlin.designsystem.components.ReplySourcesSheet
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.replycards.rememberReplyMemoryRecall
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How sure a reply sounds. */
internal enum class Markdown3Confidence { High, Medium, Low }

/** Where a finished reply came from: the links it gave, how sure it sounds, the tools it ran, whether it used memory. */
internal data class Markdown3Provenance(
    val sources: List<ReplySource> = emptyList(),
    val confidence: Markdown3Confidence? = null,
    val tools: List<String> = emptyList(),
    val fromMemory: Boolean = false,
) {
    val isEmpty: Boolean get() = sources.isEmpty() && confidence == null && tools.isEmpty() && !fromMemory
}

/** A line the reply ends or starts with saying how sure it is: `Confidence: high`, `**Confidence** – low`. */
private val CONFIDENCE_LINE = Regex(
    """^\s*(?:[-*>]\s*)?[*_]*confidence(?:\s+level)?[*_]*\s*[:\-–—]\s*[*_]*\s*(high|medium|moderate|low)\b""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
)

/** Words that say the reply isn't sure of itself. */
private val HEDGING = Regex(
    """\b(I'?m not (?:sure|certain)|I am not (?:sure|certain)|I (?:couldn'?t|could not|can'?t|cannot) (?:verify|confirm)|unverified|""" +
        """may be (?:wrong|outdated|inaccurate)|might be (?:wrong|outdated)|I don'?t have (?:live|current|real-time) """ +
        """|as of my (?:last|knowledge)|not (?:fully )?confirmed)""",
    RegexOption.IGNORE_CASE,
)

private val FENCED = Regex("""(?ms)^\s*(`{3,}|~{3,}).*?(?:^\s*\1\s*$|\z)""")
private val INLINE_LINK = Regex("""(?<!!)\[([^\]\n]*)]\((https?://[^)\s]+)\)""")
private val BARE_LINK = Regex("""(?<![(<\[])\bhttps?://[^\s<>()\[\]`]+""")

/** Tool names that look things up on the web. */
private fun isWebTool(name: String): Boolean {
    val n = name.lowercase()
    return n.startsWith("web_") || n.startsWith("browser") || n == "fetch" || n == "search" || "web_search" in n || "web_extract" in n
}

/**
 * Where [reply] (its Markdown) came from, given the [tools] its turn ran: its sources (footnotes first, then links,
 * each address once), an explicit confidence line, else hedging words (low), else two or more sources or a web lookup
 * (high); and whether a memory tool ran. Read from the reply alone: nothing is fetched.
 */
internal fun markdown3Provenance(reply: String, tools: List<String>): Markdown3Provenance {
    if (reply.isBlank()) return Markdown3Provenance()
    val sources = ArrayList<ReplySource>()
    val seen = HashSet<String>()
    ReplyMarkdown.scanFootnotes(reply).values.forEach { source ->
        val url = source.url ?: return@forEach
        if (seen.add(url)) sources += source
    }
    val prose = FENCED.replace(reply, "")
    INLINE_LINK.findAll(prose).forEach { m ->
        val url = m.groupValues[2]
        if (seen.add(url) && ReplyMarkdown.isWebUrl(url)) sources += ReplySource((sources.size + 1).toString(), m.groupValues[1].trim(), url)
    }
    BARE_LINK.findAll(prose).forEach { m ->
        val url = ReplyMarkdown.trimUrl(m.value)
        if (seen.add(url) && ReplyMarkdown.isWebUrl(url)) sources += ReplySource((sources.size + 1).toString(), "", url)
    }
    val ran = tools.filter { it.isNotBlank() }.distinct()
    val explicit = CONFIDENCE_LINE.find(prose)?.groupValues?.get(1)?.lowercase()
    val confidence = when {
        explicit == "high" -> Markdown3Confidence.High
        explicit == "low" -> Markdown3Confidence.Low
        explicit != null -> Markdown3Confidence.Medium
        HEDGING.containsMatchIn(prose) -> Markdown3Confidence.Low
        sources.size >= 2 || ran.any(::isWebTool) -> Markdown3Confidence.High
        else -> null
    }
    return Markdown3Provenance(
        sources = sources,
        confidence = confidence,
        tools = ran,
        fromMemory = ran.any { "memory" in it.lowercase() },
    )
}

/**
 * Under a finished reply (Settings › Chat, Reply chips; off by default) a quiet line on where it came from: how sure it
 * sounds, how many sources it gave, whether memory was in it and the tools that ran ("High confidence, 3 sources, from
 * memory, with web_search"). With sources the line is a key that lists them, and their number has a link's ink. Nothing
 * shows for a reply with none of these.
 */
@Composable
internal fun Markdown3ReplyChips(message: ChatMessage.Assistant, text: String) {
    if (message.streaming || !LocalAppSettings.current.markdown3.replyChips) return
    val toolNames = remember(message.tools) { message.tools.map { it.name } }
    val provenance = remember(text, toolNames) { markdown3Provenance(text, toolNames) }
    // How much memory the turn recalled, kept on the reply (replycards/MemoryCards.kt).
    val recall = rememberReplyMemoryRecall(message)
    if (provenance.isEmpty && recall == null) return
    var listing by remember { mutableStateOf(false) }
    val uris = LocalUriHandler.current
    val count = provenance.sources.size
    val sources = if (count > 0) pluralStringResource(Res.plurals.markdown3_sources_count, count, count) else null
    val words = provenanceWords(provenance, recall, sources)
    if (sources == null) {
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    } else {
        BareKey(onClick = { listing = true }, Modifier.offset(x = -BareKeyAir)) {
            Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
    }
    ReplySourcesSheet(
        visible = listing,
        sources = provenance.sources,
        onDismiss = { listing = false },
        onOpen = { url ->
            listing = false
            if (ReplyMarkdown.isWebUrl(url)) runCatching { uris.openUri(url) }
        },
    )
}

/** What is known of the reply, as one line that starts like a sentence; the [sources] in it are marked. */
@Composable
private fun provenanceWords(provenance: Markdown3Provenance, recall: MemoryRecall.Note?, sources: String?): AnnotatedString {
    val sure = provenance.confidence?.let {
        stringResource(
            when (it) {
                Markdown3Confidence.High -> Res.string.markdown3_confidence_high
                Markdown3Confidence.Medium -> Res.string.markdown3_confidence_medium
                Markdown3Confidence.Low -> Res.string.markdown3_confidence_low
            },
        )
    }
    val recalled = recall?.count ?: 0
    val memory = when {
        recalled > 0 -> pluralStringResource(Res.plurals.moon_composer_reply_memories, recalled, recalled)
        recall != null || provenance.fromMemory -> stringResource(Res.string.moon_composer_reply_memory)
        else -> null
    }
    // A memory tool is what "from memory" says.
    val ran = provenance.tools.filterNot { "memory" in it.lowercase() }
    val tools = when {
        ran.isEmpty() -> null
        ran.size <= TOOLS_NAMED -> stringResource(Res.string.moon_composer_reply_tools, ran.joinToString(", "))
        else -> stringResource(Res.string.moon_composer_reply_tools_more, ran.take(TOOLS_NAMED).joinToString(", "), ran.size - TOOLS_NAMED)
    }
    val marked = SpanStyle(color = Theme[colors][accentText], fontWeight = FontWeight.Medium)
    return buildAnnotatedString {
        listOfNotNull(sure, sources, memory, tools).forEachIndexed { index, part ->
            if (index > 0) append(", ")
            val said = if (index == 0) part.replaceFirstChar { it.titlecase() } else part
            if (part == sources) withStyle(marked) { append(said) } else append(said)
        }
    }
}

/** As many tools as the line names before it only counts them. */
private const val TOOLS_NAMED = 3
