package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.findMarkRanges
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/*
 * Settings search. Every row a page draws tells [settingShown] (or the shared rows built on it) its title and
 * caption. To search, the pages are drawn once more, unseen, with a [LunaSettingsRecorder]: there each row only
 * says its words and page to the recorder and draws nothing. So the index is whatever the pages draw, in the app's
 * language, and a row added to a page later is found without anyone listing it. The pages themselves are found by
 * their names ([lunaSettingsPageSearch]), which no row says.
 */

/** One row as the search knows it: its [page], its title first in [texts], then its caption and value. */
internal class LunaSettingsEntry {
    var page by mutableStateOf<LunaSettingsPage?>(null)
    var texts by mutableStateOf<List<String>>(emptyList())
}

/** The rows the unseen pages said, while they're drawn. */
internal class LunaSettingsRecorder {
    val entries = mutableStateListOf<LunaSettingsEntry>()

    fun add(entry: LunaSettingsEntry) {
        if (entry !in entries) entries.add(entry)
    }

    fun remove(entry: LunaSettingsEntry) {
        entries.remove(entry)
    }

    /** Each row once, as (page, title), the pages in their order. */
    fun rows(): List<Pair<LunaSettingsPage, String>> =
        entries.mapNotNull { entry -> entry.page?.let { page -> entry.texts.firstOrNull()?.let { page to it } } }
}

/** Set while the pages are drawn for the search: rows say their words to it instead of drawing. */
internal val LocalLunaSettingsRecorder = staticCompositionLocalOf<LunaSettingsRecorder?> { null }

/** The page being drawn, for the search's index. */
internal val LocalLunaSettingsPage = staticCompositionLocalOf<LunaSettingsPage?> { null }

/** True (and the row tells the recorder its [texts]) when the pages are being drawn for the search. */
@Composable
internal fun lunaSettingRecorded(texts: Array<out String?>): Boolean {
    val recorder = LocalLunaSettingsRecorder.current ?: return false
    val page = LocalLunaSettingsPage.current
    val entry = remember(recorder) { LunaSettingsEntry() }
    val words = texts.mapNotNull { text -> text?.takeIf { it.isNotBlank() } }
    SideEffect {
        entry.page = page
        entry.texts = words
    }
    DisposableEffect(recorder, entry) {
        recorder.add(entry)
        onDispose { recorder.remove(entry) }
    }
    return true
}

/** A row the search found: its [title], the page it's on, and whether the words were in its title. */
internal data class LunaSettingsHit(val title: String, val page: LunaSettingsPage, val inTitle: Boolean)

/** How well a name and its captions answer the search, the best first. */
private enum class LunaSettingsRank {
    /** The name is what was typed. */
    Name,

    /** The name starts with it. */
    NameStart,

    /** A later word of the name does: "glow" in "Moonlight glow". */
    WordStart,

    /** It's inside one of the name's words: "glow" in "Moonglow". */
    InName,

    /** Every word typed is in the name, apart or in another order. */
    WordsInName,

    /** Some of the words are in the name, the others in a caption. */
    Across,

    /** A caption has it as typed. */
    InCaption,

    /** The captions have every word, apart. */
    WordsInCaption,
}

/** Any run of spaces, the no-break and full-width ones too. */
private val SPACES = Regex("[\\s\\p{Z}]+")

/** The words of [text] as the search compares them: the catalogue's ’ is what a keyboard types as '. */
private fun lunaSearchWords(text: String): List<String> = text.replace('’', '\'').split(SPACES).filter { it.isNotEmpty() }

/** True when a word of this starts with [typed]. */
private fun String.hasWordStart(typed: String): Boolean {
    var at = indexOf(typed, ignoreCase = true)
    while (at > 0 && this[at - 1].isLetterOrDigit()) at = indexOf(typed, at + 1, ignoreCase = true)
    return at >= 0
}

/** How well [name] and its [captions] answer for all of [words]; null when a word is in none of them. */
private fun lunaSettingsRank(words: List<String>, name: String, captions: List<String>): LunaSettingsRank? {
    fun String.has(typed: String) = contains(typed, ignoreCase = true)
    val typed = words.joinToString(" ")
    val said = lunaSearchWords(name).joinToString(" ")
    val rest = captions.map { lunaSearchWords(it).joinToString(" ") }
    return when {
        said.equals(typed, ignoreCase = true) -> LunaSettingsRank.Name
        said.startsWith(typed, ignoreCase = true) -> LunaSettingsRank.NameStart
        said.hasWordStart(typed) -> LunaSettingsRank.WordStart
        said.has(typed) -> LunaSettingsRank.InName
        words.all { said.has(it) } -> LunaSettingsRank.WordsInName
        words.any { word -> !said.has(word) && rest.none { it.has(word) } } -> null
        words.any { said.has(it) } -> LunaSettingsRank.Across
        rest.any { it.has(typed) } -> LunaSettingsRank.InCaption
        else -> LunaSettingsRank.WordsInCaption
    }
}

/**
 * The rows of [entries] that have every word of [query], in their title or their caption: the closest title first,
 * captions last, and the pages' order among rows that answer equally well. A row is listed once per page. Matching
 * ignores case and takes ' for ’, as the old page's filter did.
 */
internal fun lunaSettingsSearch(entries: List<LunaSettingsEntry>, query: String): List<LunaSettingsHit> {
    val words = lunaSearchWords(query)
    if (words.isEmpty()) return emptyList()
    // Each row where its page first says it, at the best it answers.
    val ranks = LinkedHashMap<Pair<String, LunaSettingsPage>, LunaSettingsRank>()
    for (entry in entries) {
        val page = entry.page ?: continue
        val title = entry.texts.firstOrNull() ?: continue
        val rank = lunaSettingsRank(words, title, entry.texts.drop(1)) ?: continue
        val row = title to page
        ranks[row] = minOf(rank, ranks[row] ?: rank)
    }
    return ranks.entries.sortedBy { it.value }.map { (row, rank) ->
        LunaSettingsHit(row.first, row.second, inTitle = rank <= LunaSettingsRank.WordsInName)
    }
}

/**
 * The pages [query] finds among [names], the closest name first. A sub-page answers with its category's name too
 * ("voice dictation"), but not to that alone, which would list every page under it.
 */
internal fun lunaSettingsPageSearch(names: Map<LunaSettingsPage, String>, query: String): List<LunaSettingsPage> {
    val words = lunaSearchWords(query)
    if (words.isEmpty()) return emptyList()
    return names.entries
        .mapNotNull { (page, name) -> lunaSettingsRank(words, name, listOfNotNull(page.category?.let { names[it] }))?.let { page to it } }
        .filter { (_, rank) -> rank <= LunaSettingsRank.Across }
        .sortedBy { (_, rank) -> rank }
        .map { (page, _) -> page }
}

/**
 * Draws [pages] unseen with [recorder] taking their rows. Measured (inside a bounded box, so a page's own scrolling
 * column is happy) but never placed or drawn.
 */
@Composable
internal fun LunaSettingsIndex(recorder: LunaSettingsRecorder, pages: List<LunaSettingsPage>, body: @Composable (LunaSettingsPage) -> Unit) {
    Layout(
        content = {
            CompositionLocalProvider(LocalLunaSettingsRecorder provides recorder) {
                for (page in pages) {
                    key(page) {
                        CompositionLocalProvider(LocalLunaSettingsPage provides page) { Box { body(page) } }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 400.dp.roundToPx()
        val box = Constraints(maxWidth = width, maxHeight = 800.dp.roundToPx())
        measurables.forEach { it.measure(box) }
        layout(0, 0) {}
    }
}

/** A found row's place: its page under the root, "Voice › Dictation". */
@Composable
internal fun lunaSettingsPath(page: LunaSettingsPage): String =
    page.path.drop(1).map { stringResource(it.titleRes) }.joinToString(" › ")

/** [title] with the words of [query] it has in the accent, so a result shows why it's there. */
@Composable
internal fun lunaMarked(title: String, query: String): AnnotatedString {
    val ink = Theme[colors][accentText]
    return remember(title, query, ink) {
        // The two apostrophes are as long as each other, so the places found fit the title as it's written.
        val found = findMarkRanges(title.replace('’', '\''), query.replace('’', '\''))
        buildAnnotatedString {
            append(title)
            for (range in found) addStyle(SpanStyle(color = ink), range.first, range.last + 1)
        }
    }
}

/**
 * What the search found for [query]: the pages of that name, the rows by their title, then the rows only a
 * description answers for. Each says its place, and a tap opens it. A word in their place when nothing matched.
 */
@Composable
internal fun LunaSettingsResults(
    query: String,
    pages: List<LunaSettingsPage>,
    hits: List<LunaSettingsHit>,
    onPage: (LunaSettingsPage) -> Unit,
    onOpen: (LunaSettingsHit) -> Unit,
) {
    if (query.isBlank()) {
        LunaSearchNote(stringResource(Res.string.luna_settings_search_empty))
        return
    }
    if (pages.isEmpty() && hits.isEmpty()) {
        LunaSearchNote(stringResource(Res.string.settings_no_match, query.trim()))
        return
    }
    val (byTitle, byCaption) = hits.partition { it.inTitle }
    LunaStack(spacing = 22.dp) {
        if (pages.isNotEmpty()) {
            LunaGroup(stringResource(Res.string.luna_shell_pages), flat = true) {
                for (page in pages) {
                    LunaLinkRow(stringResource(page.titleRes), page.category?.let { stringResource(it.titleRes) }, page.icon, onClick = { onPage(page) }, found = query)
                }
            }
        }
        // Rows alone need no name; under the pages, one tells them apart.
        if (byTitle.isNotEmpty()) {
            LunaGroup(if (pages.isEmpty()) null else stringResource(Res.string.common_settings), flat = true) { LunaHitRows(byTitle, query, onOpen) }
        }
        if (byCaption.isNotEmpty()) {
            LunaGroup(stringResource(Res.string.obsidian_settings_in_descriptions), flat = true) { LunaHitRows(byCaption, query, onOpen) }
        }
    }
}

/** The rows found, each with its page's icon and place. */
@Composable
private fun LunaHitRows(hits: List<LunaSettingsHit>, query: String, onOpen: (LunaSettingsHit) -> Unit) {
    for (hit in hits) LunaLinkRow(hit.title, lunaSettingsPath(hit.page), hit.page.icon, onClick = { onOpen(hit) }, found = query)
}

/** A word where the first result would stand: what to type, or that nothing matched. */
@Composable
private fun LunaSearchNote(words: String) {
    Text(
        words,
        style = Theme[typography][body],
        color = Theme[colors][textSecondary],
        modifier = Modifier.padding(horizontal = LunaRowInset, vertical = 10.dp),
    )
}
